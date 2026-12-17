package com.lena.study.core

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class PartialRollbackException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)

sealed class LoadResult<out T> {
    data object Missing : LoadResult<Nothing>()
    data class Ok<T>(val value: T, val recoveredFromBackup: Boolean = false) : LoadResult<T>()
    data class Corrupted(val reason: String, val preservedPath: String? = null) : LoadResult<Nothing>()
}

class StateRepository(private val filesDir: File) {
    constructor(context: Context) : this(context.filesDir)

    private val json = sharedJson

    // 专用单线程串行磁盘写队列（含防抖定时调度）：避免主线程卡顿，同时严格保证读/修复与写入顺序互斥
    private val ioExecutor: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "lena-state-io").apply { isDaemon = true }
    }

    private val debounceLock = Any()
    private val fileLock = Any()
    private val pendingShareSaveSeq = AtomicLong(0L)
    private val dismissedShareIds = ConcurrentHashMap.newKeySet<String>()
    private var pendingState: AppState? = null
    private var pendingStateFuture: ScheduledFuture<*>? = null

    // 损坏文件写入保护锁：损坏存档被用户明确恢复或重置前，拒绝任何自动覆写
    private val writeProtectedFiles = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    var onWriteError: ((String) -> Unit)? = null

    private val preImportActiveFile = File(filesDir, "lena_pre_import_active_v1.txt")
    private val preImportDirRoot = File(filesDir, "pre_import_snapshots")
    private val corruptDir = File(filesDir, "corrupt_backups")
    private val stateFile = File(filesDir, "lena_state_v1.json")
    private val campaignFile = File(filesDir, "lena_campaign_v2.json")
    private val wordleFile = File(filesDir, "lena_wordle_daily_v1.json")
    private val prefsFile = File(filesDir, "lena_native_prefs_v1.json")
    private val importedFile = File(filesDir, "lena_imported_articles_v1.json")
    private val wordContextsFile = File(filesDir, "lena_word_contexts_v1.json")
    private val preImportStateFile = File(filesDir, "lena_state_pre_import.json")
    private val preImportCampaignFile = File(filesDir, "lena_campaign_pre_import.json")
    private val preImportPrefsFile = File(filesDir, "lena_prefs_pre_import.json")
    private val preImportImportsFile = File(filesDir, "lena_imports_pre_import.json")
    private val preImportContextsFile = File(filesDir, "lena_contexts_pre_import.json")
    private val voiceConfigFile = File(filesDir, "lena_voice_config_v1.json")
    private val pendingShareFile = File(filesDir, "lena_pending_share_v1.json")

    init {
        val managedPrefixes = setOf(
            stateFile.name,
            campaignFile.name,
            wordleFile.name,
            prefsFile.name,
            importedFile.name,
            wordContextsFile.name,
            preImportStateFile.name,
            preImportCampaignFile.name,
            preImportPrefsFile.name,
            preImportImportsFile.name,
            preImportContextsFile.name,
            voiceConfigFile.name,
            pendingShareFile.name,
        )
        runOnIo {
            runCatching {
                filesDir.listFiles { f ->
                    f.isFile && f.name.endsWith(".tmp") && managedPrefixes.any { prefix -> f.name.startsWith("$prefix.") }
                }?.forEach { stale ->
                    runCatching { stale.delete() }
                }
            }
        }
    }

    private fun bakFileOf(file: File): File = File(file.parentFile, "${file.name}.bak")

    fun clearAllCorruptProtections() {
        writeProtectedFiles.clear()
    }

    private fun writeAtomic(file: File, content: String, rotateBak: Boolean = true) = synchronized(fileLock) {
        val parent = file.parentFile ?: filesDir
        if (!parent.exists()) parent.mkdirs()

        // 仅在旧主文件未被标记损坏且非空时才轮换为 .bak，防止损坏主文件覆盖完好的 .bak
        if (rotateBak && file.exists() && file.length() > 0L && !writeProtectedFiles.contains(file.name)) {
            runCatching {
                Files.copy(file.toPath(), bakFileOf(file).toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }

        val tmp = File(parent, "${file.name}.${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(tmp).use { fos ->
                val writer = BufferedWriter(OutputStreamWriter(fos, Charsets.UTF_8), 32 * 1024)
                writer.write(content)
                writer.flush()
                runCatching { fos.fd.sync() }
            }
            try {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (err: Throwable) {
            runCatching { tmp.delete() }
            throw err
        }
    }

    private fun enqueueWrite(
        file: File,
        label: String,
        rotateBak: Boolean = true,
        encode: () -> String,
    ) {
        if (writeProtectedFiles.contains(file.name)) return
        ioExecutor.execute {
            if (writeProtectedFiles.contains(file.name)) return@execute
            runCatching {
                val encoded = encode()
                writeAtomic(file, encoded, rotateBak = rotateBak)
            }.onFailure { err ->
                onWriteError?.invoke("保存${label}失败：${err.message ?: "存储不可用"}")
            }
        }
    }

    fun runOnIo(block: () -> Unit) {
        ioExecutor.execute {
            runCatching(block)
        }
    }

    /** 合并短时间内的连续状态写盘（如快速翻剧情/答题），配合 onStop 强制 flush 兼顾性能与安全。 */
    fun saveStateDebounced(state: AppState, delayMs: Long = 400L) {
        if (writeProtectedFiles.contains(stateFile.name)) return
        synchronized(debounceLock) {
            pendingState = state
            pendingStateFuture?.cancel(false)
            pendingStateFuture = ioExecutor.schedule(
                {
                    val toWrite = synchronized(debounceLock) {
                        val s = pendingState
                        pendingState = null
                        pendingStateFuture = null
                        s
                    } ?: return@schedule
                    if (writeProtectedFiles.contains(stateFile.name)) return@schedule
                    runCatching {
                        writeAtomic(stateFile, json.encodeToString(toWrite))
                    }.onFailure { err ->
                        onWriteError?.invoke("保存学习记录失败：${err.message ?: "存储不可用"}")
                    }
                },
                delayMs.coerceAtLeast(0L),
                TimeUnit.MILLISECONDS,
            )
        }
    }

    /** 立即冲刷所有待合并写盘任务并等待写盘完成（用于 onStop / 导出备份前；限时 600ms 防主线程 ANR）。 */
    fun flushPendingWrites() {
        val toWrite = synchronized(debounceLock) {
            pendingStateFuture?.cancel(false)
            pendingStateFuture = null
            val s = pendingState
            pendingState = null
            s
        }
        runCatching {
            ioExecutor.submit {
                if (toWrite != null && !writeProtectedFiles.contains(stateFile.name)) {
                    runCatching {
                        writeAtomic(stateFile, json.encodeToString(toWrite))
                    }.onFailure { err ->
                        onWriteError?.invoke("保存学习记录失败：${err.message ?: "存储不可用"}")
                    }
                }
            }.get(600L, TimeUnit.MILLISECONDS)
        }
    }

    private fun writeSync(file: File, encode: () -> String, forceUnprotect: Boolean = false): Result<Unit> = runCatching {
        if (file == stateFile) {
            synchronized(debounceLock) {
                pendingStateFuture?.cancel(false)
                pendingStateFuture = null
                pendingState = null
            }
        }
        val future = ioExecutor.submit<Unit> {
            if (forceUnprotect) {
                writeProtectedFiles.remove(file.name)
            } else if (writeProtectedFiles.contains(file.name)) {
                throw IllegalStateException("存档处于损坏保护锁定状态，已拒绝覆盖")
            }
            writeAtomic(file, encode(), rotateBak = !forceUnprotect)
        }
        future.get()
    }

    private fun preserveCorruptCopyLocked(file: File): String? {
        return runCatching {
            if (!corruptDir.exists()) corruptDir.mkdirs()
            val prefix = "${file.name}."
            val suffix = ".corrupt"
            val corruptCopy = File(corruptDir, "$prefix${System.currentTimeMillis()}-${UUID.randomUUID().toString().take(6)}$suffix")
            Files.copy(file.toPath(), corruptCopy.toPath(), StandardCopyOption.REPLACE_EXISTING)
            // 每个主档最多保留最近 2 份 .corrupt 副本，按文件名中的时间戳降序清理
            val ordered = corruptDir.listFiles { f ->
                f.isFile && f.name.startsWith(prefix) && f.name.endsWith(suffix)
            }?.sortedByDescending { it.name }.orEmpty()
            if (ordered.size > MAX_CORRUPT_COPIES) {
                for (stale in ordered.drop(MAX_CORRUPT_COPIES)) {
                    runCatching { stale.delete() }
                }
            }
            corruptCopy.absolutePath
        }.getOrNull()
    }

    private fun readBoundedUtf8Locked(file: File, maxBytes: Long = MAX_BACKUP_BYTES.toLong()): String {
        val len = file.length()
        require(len in 0L..maxBytes) { "本地存档体积超过安全上限" }
        return file.readText(Charsets.UTF_8)
    }

    private fun <T> loadWithRecoveryInternal(
        file: File,
        validateRaw: (String) -> Unit,
        decode: (String) -> T,
        sanitize: (T) -> T,
        maxBytes: Long = MAX_BACKUP_BYTES.toLong(),
    ): LoadResult<T> = synchronized(fileLock) {
        if (!file.exists()) {
            val bak = bakFileOf(file)
            if (bak.exists()) {
                val fromBak = runCatching {
                    val raw = readBoundedUtf8Locked(bak, maxBytes)
                    validateJsonStructureBounds(raw)
                    validateRaw(raw)
                    sanitize(decode(raw))
                }.getOrNull()
                if (fromBak != null) {
                    runCatching { Files.copy(bak.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING) }
                    return@synchronized LoadResult.Ok(fromBak, recoveredFromBackup = true)
                }
            }
            return@synchronized LoadResult.Missing
        }

        val primary = runCatching {
            val raw = readBoundedUtf8Locked(file, maxBytes)
            validateJsonStructureBounds(raw)
            validateRaw(raw)
            sanitize(decode(raw))
        }
        if (primary.isSuccess) return@synchronized LoadResult.Ok(primary.getOrThrow())

        // 主文件损坏：原样留存 .corrupt 副本（最多 2 份），绝不让损坏主文件去污染 .bak
        val preserved = preserveCorruptCopyLocked(file)

        val bak = bakFileOf(file)
        if (bak.exists()) {
            val fromBak = runCatching {
                val raw = readBoundedUtf8Locked(bak, maxBytes)
                validateJsonStructureBounds(raw)
                validateRaw(raw)
                sanitize(decode(raw))
            }.getOrNull()
            if (fromBak != null) {
                // 立即用完好的 .bak 修复主文件，确保后续写盘轮换不会拿损坏文件覆盖 .bak
                runCatching { Files.copy(bak.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING) }
                return@synchronized LoadResult.Ok(fromBak, recoveredFromBackup = true)
            }
        }
        writeProtectedFiles.add(file.name)
        LoadResult.Corrupted(
            reason = primary.exceptionOrNull()?.message ?: "本地存档格式损坏",
            preservedPath = preserved,
        )
    }

    private inline fun <reified T> loadWithRecovery(
        file: File,
        noinline validateRaw: (String) -> Unit = {},
        noinline sanitize: (T) -> T = { it },
        maxBytes: Long = MAX_BACKUP_BYTES.toLong(),
    ): LoadResult<T> = loadWithRecoveryInternal(
        file = file,
        validateRaw = validateRaw,
        decode = { raw -> json.decodeFromString<T>(raw) },
        sanitize = sanitize,
        maxBytes = maxBytes,
    )

    fun loadStateResult(): LoadResult<AppState> = loadWithRecovery(
        file = stateFile,
        validateRaw = { raw -> validateCoreStateJson(raw) },
        sanitize = { sanitizeAppState(it).first },
    )

    fun loadState(): AppState = when (val res = loadStateResult()) {
        is LoadResult.Ok -> res.value
        else -> AppState()
    }

    fun saveState(state: AppState) {
        synchronized(debounceLock) {
            pendingStateFuture?.cancel(false)
            pendingStateFuture = null
            pendingState = null
        }
        enqueueWrite(stateFile, "学习记录") { json.encodeToString(state) }
    }

    fun saveStateSync(state: AppState, forceUnprotect: Boolean = false): Result<Unit> =
        writeSync(stateFile, { json.encodeToString(state) }, forceUnprotect = forceUnprotect)

    fun loadCampaignResult(): LoadResult<BookCampaign> = loadWithRecovery(
        file = campaignFile,
        validateRaw = { raw ->
            val obj = json.parseToJsonElement(raw) as? JsonObject ?: error("剧情存档根节点无效")
            require(obj["version"] != null) { "剧情存档缺少 version 字段" }
        },
        sanitize = { sanitizeBookCampaign(it) },
    )

    fun loadCampaign(): BookCampaign = when (val res = loadCampaignResult()) {
        is LoadResult.Ok -> res.value
        else -> BookCampaign()
    }

    fun saveCampaign(campaign: BookCampaign) {
        enqueueWrite(campaignFile, "剧情进度") { json.encodeToString(campaign) }
    }

    fun saveCampaignSync(campaign: BookCampaign, forceUnprotect: Boolean = false): Result<Unit> =
        writeSync(campaignFile, { json.encodeToString(campaign) }, forceUnprotect = forceUnprotect)

    fun loadDailyWordle(): DailyWordleRecord = when (val res = loadWithRecovery<DailyWordleRecord>(wordleFile)) {
        is LoadResult.Ok -> res.value
        else -> DailyWordleRecord()
    }

    fun saveDailyWordle(record: DailyWordleRecord) {
        val wasProtected = writeProtectedFiles.remove(wordleFile.name)
        enqueueWrite(wordleFile, "每日猜词记录", rotateBak = !wasProtected) { json.encodeToString(record) }
    }

    fun saveDailyWordleSync(record: DailyWordleRecord, forceUnprotect: Boolean = false): Result<Unit> =
        writeSync(wordleFile, { json.encodeToString(record) }, forceUnprotect = forceUnprotect)

    fun loadNativePrefs(): NativePrefs = when (val res = loadWithRecovery<NativePrefs>(prefsFile)) {
        is LoadResult.Ok -> res.value
        else -> NativePrefs()
    }

    fun saveNativePrefs(prefs: NativePrefs) {
        val wasProtected = writeProtectedFiles.remove(prefsFile.name)
        enqueueWrite(prefsFile, "本地偏好", rotateBak = !wasProtected) { json.encodeToString(prefs) }
    }

    fun saveNativePrefsSync(prefs: NativePrefs, forceUnprotect: Boolean = false): Result<Unit> =
        writeSync(prefsFile, { json.encodeToString(prefs) }, forceUnprotect = forceUnprotect)

    fun loadImportedArticlesResult(): LoadResult<List<ImportedArticle>> = loadWithRecovery(
        file = importedFile,
        validateRaw = { raw ->
            require(json.parseToJsonElement(raw) is JsonArray) { "自导入文章列表格式损坏" }
        },
        sanitize = { list -> sanitizeImportedArticlesList(list) },
        maxBytes = MAX_LOCAL_IMPORTS_BYTES.toLong(),
    )

    fun loadImportedArticles(): List<ImportedArticle> = when (val res = loadImportedArticlesResult()) {
        is LoadResult.Ok -> res.value
        else -> emptyList()
    }

    /** 校验自导入文章库序列化后的真实 UTF-8 字节数不超过本机可读上限（16 MiB），杜绝写盘成功但重启拒读。 */
    fun checkImportedArticlesByteBudget(articles: List<ImportedArticle>): Result<Int> = runCatching {
        val encoded = json.encodeToString(articles)
        val bytes = utf8ByteLength(encoded)
        require(bytes <= MAX_LOCAL_IMPORTS_BYTES) {
            "本机自导入文章总容量已达 ${MAX_LOCAL_IMPORTS_BYTES / (1024 * 1024)} MB 上限，请先删除几篇旧文章再导入"
        }
        bytes
    }

    fun saveImportedArticles(articles: List<ImportedArticle>): Boolean {
        val encoded = json.encodeToString(articles)
        if (utf8ByteLength(encoded) > MAX_LOCAL_IMPORTS_BYTES) {
            onWriteError?.invoke("自导入文章总容量超过 ${MAX_LOCAL_IMPORTS_BYTES / (1024 * 1024)} MB 上限，未写入")
            return false
        }
        val wasProtected = writeProtectedFiles.remove(importedFile.name)
        enqueueWrite(importedFile, "自导入文章", rotateBak = !wasProtected) { encoded }
        return true
    }

    fun trySaveImportedArticles(articles: List<ImportedArticle>): Result<Unit> = runCatching {
        val encoded = json.encodeToString(articles)
        val bytes = utf8ByteLength(encoded)
        require(bytes <= MAX_LOCAL_IMPORTS_BYTES) {
            "本机自导入文章总容量已达 ${MAX_LOCAL_IMPORTS_BYTES / (1024 * 1024)} MB 上限，请先删除几篇旧文章再导入"
        }
        val wasProtected = writeProtectedFiles.remove(importedFile.name)
        enqueueWrite(importedFile, "自导入文章", rotateBak = !wasProtected) { encoded }
    }

    fun saveImportedArticlesSync(articles: List<ImportedArticle>, forceUnprotect: Boolean = false): Result<Unit> = runCatching {
        val encoded = json.encodeToString(articles)
        require(utf8ByteLength(encoded) <= MAX_LOCAL_IMPORTS_BYTES) {
            "自导入文章总容量超过 ${MAX_LOCAL_IMPORTS_BYTES / (1024 * 1024)} MB 上限"
        }
        writeSync(importedFile, { encoded }, forceUnprotect = forceUnprotect).getOrThrow()
    }

    /** 语音供应商配置独立持久化，绝不写入学习记录备份与云备份，也不包含明文令牌。 */
    fun loadVoiceConfig(): VoiceConfig = when (val res = loadWithRecovery<VoiceConfig>(voiceConfigFile)) {
        is LoadResult.Ok -> res.value
        else -> VoiceConfig()
    }

    fun saveVoiceConfig(config: VoiceConfig) {
        val wasProtected = writeProtectedFiles.remove(voiceConfigFile.name)
        enqueueWrite(voiceConfigFile, "语音供应商配置", rotateBak = !wasProtected) { json.encodeToString(config) }
    }

    private fun resolveActiveSnapshotDirLocked(): File? {
        if (!preImportActiveFile.exists()) return null
        val genName = runCatching { preImportActiveFile.readText(Charsets.UTF_8).trim() }.getOrNull().orEmpty()
        if (genName.isEmpty() || genName.contains('/') || genName.contains('\\') || genName.contains("..")) return null
        val dir = File(preImportDirRoot, genName)
        return dir.takeIf { it.isDirectory && File(it, "state.json").exists() }
    }

    fun hasPreImportSnapshot(): Boolean = synchronized(fileLock) {
        if (preImportActiveFile.exists()) {
            resolveActiveSnapshotDirLocked() != null
        } else {
            preImportStateFile.exists()
        }
    }

    data class PreImportSnapshot(
        val state: AppState,
        val campaign: BookCampaign?,
        val nativePrefs: NativePrefs?,
        val importedArticles: List<ImportedArticle>?,
        val wordContexts: Map<String, List<SavedWordContext>>?,
        val dailyWordle: DailyWordleRecord? = null,
    )

    /** 原子代际目录保存导入前快照：写入显式清单 manifest.json 后再原子切换 active 指针，杜绝混用代际或静默部分恢复。 */
    fun savePreImportSnapshot(
        state: AppState,
        campaign: BookCampaign,
        nativePrefs: NativePrefs,
        importedArticles: List<ImportedArticle>? = null,
        wordContexts: Map<String, List<SavedWordContext>>? = null,
        dailyWordle: DailyWordleRecord? = null,
    ): Result<Unit> = runCatching {
        synchronized(fileLock) {
            if (!preImportDirRoot.exists()) preImportDirRoot.mkdirs()
            val genName = "gen_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
            val genDir = File(preImportDirRoot, genName)
            check(genDir.mkdirs() || genDir.isDirectory) { "无法创建导入前快照目录" }
            try {
                val writtenFiles = mutableListOf("state.json", "campaign.json", "prefs.json")
                writeAtomic(File(genDir, "state.json"), json.encodeToString(state), rotateBak = false)
                writeAtomic(File(genDir, "campaign.json"), json.encodeToString(campaign), rotateBak = false)
                writeAtomic(File(genDir, "prefs.json"), json.encodeToString(nativePrefs), rotateBak = false)
                if (importedArticles != null) {
                    writtenFiles.add("imports.json")
                    writeAtomic(File(genDir, "imports.json"), json.encodeToString(importedArticles), rotateBak = false)
                }
                if (wordContexts != null) {
                    writtenFiles.add("contexts.json")
                    writeAtomic(File(genDir, "contexts.json"), json.encodeToString(wordContexts), rotateBak = false)
                }
                if (dailyWordle != null) {
                    writtenFiles.add("wordle.json")
                    writeAtomic(File(genDir, "wordle.json"), json.encodeToString(dailyWordle), rotateBak = false)
                }
                val manifest = JsonObject(
                    mapOf(
                        "v" to JsonPrimitive(2),
                        "files" to JsonArray(writtenFiles.map { JsonPrimitive(it) }),
                    ),
                )
                writeAtomic(File(genDir, "manifest.json"), json.encodeToString(JsonObject.serializer(), manifest), rotateBak = false)
                writeAtomic(preImportActiveFile, genName, rotateBak = false)
            } catch (err: Throwable) {
                runCatching { genDir.deleteRecursively() }
                throw err
            }
            // 清理旧代际目录，仅保留最新一份已提交快照
            preImportDirRoot.listFiles()?.forEach { old ->
                if (old.isDirectory && old.name != genName) runCatching { old.deleteRecursively() }
            }
        }
    }

    private fun <T> readDeclaredSnapshotMember(
        activeDir: File,
        declaredFiles: Set<String>,
        name: String,
        maxBytes: Long = MAX_BACKUP_BYTES.toLong(),
        decode: (String) -> T,
    ): T? {
        if (name !in declaredFiles) return null
        val f = File(activeDir, name)
        require(f.exists()) { "导入前快照成员 $name 缺失，已中止恢复以防数据混杂" }
        val raw = readBoundedUtf8Locked(f, maxBytes)
        validateJsonStructureBounds(raw)
        return decode(raw)
    }

    fun loadPreImportSnapshotFull(): Result<PreImportSnapshot> = runCatching {
        synchronized(fileLock) {
            val hasActivePointer = preImportActiveFile.exists()
            val activeDir = if (hasActivePointer) {
                resolveActiveSnapshotDirLocked()
                    ?: throw IllegalStateException("导入前快照指针或目录损坏，已中止恢复以防误恢复旧代际数据")
            } else {
                null
            }
            if (activeDir != null) {
                val manifestFile = File(activeDir, "manifest.json")
                require(manifestFile.exists()) { "导入前快照清单缺失，已中止恢复以防混合代际数据" }
                val mRaw = readBoundedUtf8Locked(manifestFile)
                validateJsonStructureBounds(mRaw)
                val mObj = json.parseToJsonElement(mRaw).jsonObject
                val mVer = mObj["v"]?.jsonPrimitive?.intOrNull
                require(mVer == 2) { "导入前快照清单版本不受支持（v$mVer）" }
                val arr = (mObj["files"] as? JsonArray)
                    ?: throw IllegalStateException("导入前快照清单格式损坏")
                val declaredFiles = arr.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }.toSet()
                require(setOf("state.json", "campaign.json", "prefs.json").all { it in declaredFiles }) {
                    "导入前快照清单缺少核心成员，已中止恢复"
                }
                val stFile = File(activeDir, "state.json")
                require(stFile.exists()) { "导入前快照核心文件缺失" }
                val stateRaw = readBoundedUtf8Locked(stFile)
                validateCoreStateJson(stateRaw)
                val st = sanitizeAppState(json.decodeFromString<AppState>(stateRaw)).first

                val camp = readDeclaredSnapshotMember(activeDir, declaredFiles, "campaign.json") { raw ->
                    val cObj = json.parseToJsonElement(raw).jsonObject
                    require(cObj["version"]?.jsonPrimitive?.intOrNull == 2 && cObj["books"] is JsonObject) {
                        "导入前快照剧情结构损坏"
                    }
                    sanitizeBookCampaign(json.decodeFromString<BookCampaign>(raw))
                }
                val prefs = readDeclaredSnapshotMember(activeDir, declaredFiles, "prefs.json") { raw ->
                    require(json.parseToJsonElement(raw) is JsonObject) { "导入前快照偏好格式损坏" }
                    json.decodeFromString<NativePrefs>(raw)
                }
                val imports = readDeclaredSnapshotMember(activeDir, declaredFiles, "imports.json", MAX_LOCAL_IMPORTS_BYTES.toLong()) { raw ->
                    require(json.parseToJsonElement(raw) is JsonArray) { "导入前快照文章列表格式损坏" }
                    sanitizeImportedArticlesList(json.decodeFromString<List<ImportedArticle>>(raw))
                }
                val contexts = readDeclaredSnapshotMember(activeDir, declaredFiles, "contexts.json") { raw ->
                    require(json.parseToJsonElement(raw) is JsonObject) { "导入前快照原句结构损坏" }
                    sanitizeWordContexts(json.decodeFromString<Map<String, List<SavedWordContext>>>(raw))
                }
                val wordle = readDeclaredSnapshotMember(activeDir, declaredFiles, "wordle.json") { raw ->
                    require(json.parseToJsonElement(raw) is JsonObject) { "导入前快照每日猜词格式损坏" }
                    json.decodeFromString<DailyWordleRecord>(raw)
                }
                PreImportSnapshot(st, camp, prefs, imports, contexts, wordle)
            } else {
                // 兼容历史旧版（无 active 指针）散文件快照
                require(preImportStateFile.exists()) { "没有可回退的导入前快照" }
                val stateRaw = readBoundedUtf8Locked(preImportStateFile)
                validateCoreStateJson(stateRaw)
                val st = sanitizeAppState(json.decodeFromString<AppState>(stateRaw)).first
                val camp = if (preImportCampaignFile.exists()) {
                    val raw = readBoundedUtf8Locked(preImportCampaignFile)
                    validateJsonStructureBounds(raw)
                    val cObj = json.parseToJsonElement(raw).jsonObject
                    require(cObj["version"]?.jsonPrimitive?.intOrNull == 2 && cObj["books"] is JsonObject) {
                        "旧版快照剧情结构损坏"
                    }
                    sanitizeBookCampaign(json.decodeFromString<BookCampaign>(raw))
                } else null
                val prefs = if (preImportPrefsFile.exists()) {
                    val raw = readBoundedUtf8Locked(preImportPrefsFile)
                    validateJsonStructureBounds(raw)
                    require(json.parseToJsonElement(raw) is JsonObject) { "旧版快照偏好格式损坏" }
                    json.decodeFromString<NativePrefs>(raw)
                } else null
                val imports = if (preImportImportsFile.exists()) {
                    val raw = readBoundedUtf8Locked(preImportImportsFile, MAX_LOCAL_IMPORTS_BYTES.toLong())
                    validateJsonStructureBounds(raw)
                    require(json.parseToJsonElement(raw) is JsonArray) { "旧版快照文章列表格式损坏" }
                    sanitizeImportedArticlesList(json.decodeFromString<List<ImportedArticle>>(raw))
                } else null
                val contexts = if (preImportContextsFile.exists()) {
                    val raw = readBoundedUtf8Locked(preImportContextsFile)
                    validateJsonStructureBounds(raw)
                    require(json.parseToJsonElement(raw) is JsonObject) { "旧版快照原句结构损坏" }
                    sanitizeWordContexts(json.decodeFromString<Map<String, List<SavedWordContext>>>(raw))
                } else null
                PreImportSnapshot(st, camp, prefs, imports, contexts, null)
            }
        }
    }

    fun loadPreImportSnapshot(): Result<Triple<AppState, BookCampaign?, NativePrefs?>> =
        loadPreImportSnapshotFull().map { Triple(it.state, it.campaign, it.nativePrefs) }

    /** 事务式提交工作区状态（学习记录、剧情、偏好、每日猜词、自导入文章与阅读原句），失败时严格校验每项回滚结果绝不吞错。 */
    fun commitWorkspaceTransaction(
        state: AppState,
        campaign: BookCampaign?,
        nativePrefs: NativePrefs,
        rollbackState: AppState,
        rollbackCampaign: BookCampaign,
        rollbackPrefs: NativePrefs,
        importedArticles: List<ImportedArticle>? = null,
        wordContexts: Map<String, List<SavedWordContext>>? = null,
        rollbackImports: List<ImportedArticle>? = null,
        rollbackContexts: Map<String, List<SavedWordContext>>? = null,
        dailyWordle: DailyWordleRecord? = null,
        rollbackDailyWordle: DailyWordleRecord? = null,
    ): Result<Unit> = runCatching {
        if (importedArticles != null) {
            checkImportedArticlesByteBudget(importedArticles).getOrThrow()
        }
        try {
            saveStateSync(state, forceUnprotect = true).getOrThrow()
            if (campaign != null) saveCampaignSync(campaign, forceUnprotect = true).getOrThrow()
            saveNativePrefsSync(nativePrefs, forceUnprotect = true).getOrThrow()
            if (importedArticles != null) saveImportedArticlesSync(importedArticles, forceUnprotect = true).getOrThrow()
            if (wordContexts != null) saveWordContextsSync(wordContexts, forceUnprotect = true).getOrThrow()
            if (dailyWordle != null) saveDailyWordleSync(dailyWordle, forceUnprotect = true).getOrThrow()
        } catch (err: Throwable) {
            val rollbackErrors = mutableListOf<String>()
            if (saveStateSync(rollbackState, forceUnprotect = true).isFailure) rollbackErrors.add("学习记录")
            if (saveCampaignSync(rollbackCampaign, forceUnprotect = true).isFailure) rollbackErrors.add("剧情进度")
            if (saveNativePrefsSync(rollbackPrefs, forceUnprotect = true).isFailure) rollbackErrors.add("本地偏好")
            if (rollbackImports != null && saveImportedArticlesSync(rollbackImports, forceUnprotect = true).isFailure) rollbackErrors.add("自导入文章")
            if (rollbackContexts != null && saveWordContextsSync(rollbackContexts, forceUnprotect = true).isFailure) rollbackErrors.add("原句收藏")
            if (rollbackDailyWordle != null && saveDailyWordleSync(rollbackDailyWordle, forceUnprotect = true).isFailure) rollbackErrors.add("每日猜词")
            if (rollbackErrors.isNotEmpty()) {
                throw PartialRollbackException("写入失败且部分回滚未成功（${rollbackErrors.joinToString("、")}），请使用「回退上次导入」恢复", err)
            }
            throw err
        }
    }

    fun loadWordContexts(): Map<String, List<SavedWordContext>> = when (
        val res = loadWithRecovery<Map<String, List<SavedWordContext>>>(
            file = wordContextsFile,
            sanitize = { sanitizeWordContexts(it) },
        )
    ) {
        is LoadResult.Ok -> res.value
        else -> emptyMap()
    }

    fun saveWordContexts(contexts: Map<String, List<SavedWordContext>>) {
        val wasProtected = writeProtectedFiles.remove(wordContextsFile.name)
        enqueueWrite(wordContextsFile, "阅读原句收藏", rotateBak = !wasProtected) { json.encodeToString(sanitizeWordContexts(contexts)) }
    }

    fun saveWordContextsSync(contexts: Map<String, List<SavedWordContext>>, forceUnprotect: Boolean = false): Result<Unit> {
        val clean = sanitizeWordContexts(contexts)
        return writeSync(wordContextsFile, { json.encodeToString(clean) }, forceUnprotect = forceUnprotect)
    }

    /** 导出与 Web 版 Lena v2.1 互通的 JSON 备份（含自导入文章、Wordle 足迹与 N2 阅读原句上下文，支持按隐私开关排除私密导入内容）。 */
    fun exportBackupJson(
        state: AppState,
        campaign: BookCampaign,
        nativePrefs: NativePrefs = NativePrefs(),
        importedArticles: List<ImportedArticle> = emptyList(),
        wordContexts: Map<String, List<SavedWordContext>> = emptyMap(),
        dailyWordle: DailyWordleRecord = DailyWordleRecord(),
        includePrivateImports: Boolean = true,
    ): String {
        val mergedPrefs = mergeNativePrefsIntoWebJson(state.prefs, nativePrefs, dailyWordle)
        val cleanImports = if (includePrivateImports) {
            importedArticles.filter { it.id.isNotBlank() && it.paragraphs.isNotEmpty() }.take(MAX_IMPORT_ARTICLES)
        } else {
            emptyList()
        }
        val filteredContexts = if (includePrivateImports) {
            sanitizeWordContexts(wordContexts)
        } else {
            val out = LinkedHashMap<String, List<SavedWordContext>>()
            for ((k, list) in sanitizeWordContexts(wordContexts)) {
                val kept = list.filterNot { it.isUserImported || it.sourceId.startsWith("user_") || it.sourceId.startsWith("own") }
                if (kept.isNotEmpty()) out[k] = kept
            }
            out
        }
        val safeReads = if (includePrivateImports) {
            state.reads
        } else {
            state.reads.filterKeys { k -> !k.startsWith("user_") && !k.startsWith("own") }
        }
        val backup = WorkspaceBackup(
            v = 1,
            words = state.words,
            chat = json.encodeToJsonElement(state.chat),
            storySeen = state.storySeen,
            storySceneId = state.storySceneId,
            bookChats = state.bookChats,
            gameQueue = state.gameQueue,
            inbox = state.inbox,
            goals = state.goals,
            settings = state.settings,
            reads = safeReads,
            tasks = state.tasks,
            visitDays = state.visitDays,
            log = state.log,
            story = state.story,
            prefs = mergedPrefs,
            campaign = json.encodeToJsonElement(sanitizeBookCampaign(campaign)),
            imports = cleanImports.takeIf { it.isNotEmpty() }?.let { json.encodeToJsonElement(it) },
            contexts = filteredContexts.takeIf { it.isNotEmpty() }?.let { json.encodeToJsonElement(it) },
        )
        // 省略顶层 null 可选字段（如空的 imports/contexts），避免旧版 Web 解析为清空指令
        val compactObj = JsonObject(json.encodeToJsonElement(backup).jsonObject.filterValues { it !is JsonNull })
        val encoded = json.encodeToString(compactObj)
        val totalBytes = utf8ByteLength(encoded)
        if (totalBytes > MAX_BACKUP_BYTES) {
            val mb = String.format(java.util.Locale.US, "%.1f", totalBytes / (1024.0 * 1024.0))
            throw IllegalStateException(
                if (includePrivateImports) {
                    "备份体积（$mb MB）超过 6 MB 双端互通上限，请关闭「包含自导入文章」或清理部分导入文章后再导出"
                } else {
                    "备份体积（$mb MB）超过 6 MB 双端互通上限，请先清理部分历史记录后再导出"
                },
            )
        }
        return encoded
    }

    fun inspectAndParseBackup(raw: String, currentCampaign: BookCampaign = BookCampaign()): Result<Pair<BackupPreview, ParsedBackup>> = runCatching {
        val parsed = parseBackupFull(raw, currentCampaign)
        val routes = parsed.campaign?.books?.values?.sumOf { it.completed.size } ?: 0
        val preview = BackupPreview(
            wordCount = parsed.state.words.size,
            book = parsed.state.settings.book,
            completedRoutes = routes,
            readCount = parsed.state.reads.keys.count { !it.startsWith("gal:") },
            goalCount = parsed.state.goals.size,
            warnings = parsed.warnings,
        )
        preview to parsed
    }

    fun inspectBackupJson(raw: String, currentCampaign: BookCampaign = BookCampaign()): Result<BackupPreview> =
        inspectAndParseBackup(raw, currentCampaign).map { it.first }

    data class ParsedBackup(
        val state: AppState,
        val campaign: BookCampaign?,
        val imports: List<ImportedArticle>?,
        val contexts: Map<String, List<SavedWordContext>>?,
        val warnings: List<String>,
    )

    fun parseBackupFull(raw: String, currentCampaign: BookCampaign = BookCampaign()): ParsedBackup {
        require(utf8ByteLength(raw) <= MAX_BACKUP_BYTES) { "备份文件超过 6 MB 上限" }

        val root = validateCoreStateJson(raw)
        val backup = sharedJson.decodeFromJsonElement<WorkspaceBackup>(root)
        val (state, camp, baseWarnings) = sanitizeParsedWorkspaceBackup(root, backup, currentCampaign)
        val warnings = baseWarnings.toMutableList()
        val rawImportsEl = root["imports"]
        val cleanImports: List<ImportedArticle>? = if (rawImportsEl != null && rawImportsEl !is JsonNull) {
            val arr = rawImportsEl as? JsonArray
            if (arr == null) {
                warnings.add("备份中的自导入文章格式异常，已保留本机自导入文章")
                null
            } else {
                val decoded = arr.mapNotNull { el ->
                    runCatching { sharedJson.decodeFromJsonElement<ImportedArticle>(el) }.getOrNull()
                }
                sanitizeImportedArticlesList(decoded)
            }
        } else null
        val rawContextsEl = root["contexts"]
        val cleanContexts: Map<String, List<SavedWordContext>>? = if (rawContextsEl != null && rawContextsEl !is JsonNull) {
            val obj = rawContextsEl as? JsonObject
            if (obj == null) {
                warnings.add("备份中的阅读原句格式异常，已保留本机原句收藏")
                null
            } else {
                val decoded = LinkedHashMap<String, List<SavedWordContext>>()
                for ((k, v) in obj) {
                    val items = (v as? JsonArray)?.mapNotNull { el ->
                        runCatching { sharedJson.decodeFromJsonElement<SavedWordContext>(el) }.getOrNull()
                    } ?: continue
                    if (items.isNotEmpty()) decoded[k] = items
                }
                sanitizeWordContexts(decoded)
            }
        } else null
        return ParsedBackup(state, camp, cleanImports, cleanContexts, warnings)
    }

    fun parseBackupJson(raw: String, currentCampaign: BookCampaign = BookCampaign()): Pair<AppState, BookCampaign?> {
        val (state, camp, _) = parseBackupStrict(raw, currentCampaign)
        return state to camp
    }

    fun nextPendingShareSeq(): Long = pendingShareSaveSeq.incrementAndGet()

    /**
     * 在单线程 FIFO ioExecutor 上串行落盘待确认分享草稿：
     * - 独立保存序号防止旧分享覆盖新分享，且不被其他草稿的 clear 误伤；
     * - dismissedShareIds 阻止已取消草稿的迟到写入复活；
     * - 返回 Result<Boolean>（true 表示实际写入磁盘，false 表示已过期/已取消而跳过）。
     */
    fun savePendingShareSync(id: String, title: String, rawBody: String, seq: Long = nextPendingShareSeq()): Result<Boolean> = runCatching {
        val payload = JsonObject(
            mapOf(
                "id" to JsonPrimitive(id.take(64)),
                "title" to JsonPrimitive(title.take(80)),
                "rawBody" to JsonPrimitive(rawBody.take(60_000)),
            ),
        )
        val encoded = json.encodeToString(JsonObject.serializer(), payload)
        var written = false
        ioExecutor.submit(
            Runnable {
                synchronized(fileLock) {
                    if (id !in dismissedShareIds && seq >= pendingShareSaveSeq.get()) {
                        writeAtomic(pendingShareFile, encoded, rotateBak = false)
                        written = true
                    }
                }
            },
        ).get(5, TimeUnit.SECONDS)
        written
    }

    fun loadPendingShare(): Triple<String, String, String>? = synchronized(fileLock) {
        if (!pendingShareFile.exists()) return@synchronized null
        if (pendingShareFile.length() <= 0L || pendingShareFile.length() > 256 * 1024L) {
            runCatching { pendingShareFile.delete() }
            return@synchronized null
        }
        runCatching {
            val raw = pendingShareFile.readText(Charsets.UTF_8)
            val obj = json.parseToJsonElement(raw).jsonObject
            val id = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty().take(64)
                .ifBlank { UUID.randomUUID().toString() }
            val title = (obj["title"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty().take(80)
            val body = (obj["rawBody"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty().take(60_000)
            if (body.isBlank()) {
                runCatching { pendingShareFile.delete() }
                null
            } else {
                Triple(id, title, body)
            }
        }.getOrElse {
            runCatching { pendingShareFile.delete() }
            null
        }
    }

    fun clearPendingShare(expectedId: String? = null) {
        if (expectedId != null) {
            if (dismissedShareIds.size > 64) dismissedShareIds.clear()
            dismissedShareIds.add(expectedId)
        }
        val snapshotSaveSeq = pendingShareSaveSeq.get()
        runOnIo {
            synchronized(fileLock) {
                if (!pendingShareFile.exists()) return@synchronized
                if (expectedId != null) {
                    val curId = runCatching {
                        val obj = json.parseToJsonElement(pendingShareFile.readText(Charsets.UTF_8)).jsonObject
                        (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                    }.getOrNull()
                    if (curId != null && curId != expectedId) return@synchronized
                } else if (pendingShareSaveSeq.get() > snapshotSaveSeq) {
                    return@synchronized
                }
                runCatching { pendingShareFile.delete() }
            }
        }
    }

    companion object {
        private const val MAX_CORRUPT_COPIES = 2
        const val MAX_LOCAL_IMPORTS_BYTES = 16 * 1024 * 1024
        private val sharedJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        }
        private val ISO_DAY_RE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        private val PRIVATE_IMPORT_ID_RE = Regex("^(?:user_|own)[A-Za-z0-9_-]{0,58}$")
        private val MAX_BRANCH_PER_DEPTH = intArrayOf(1, 4, 2, 1, 3)
        private const val MAX_EPOCH_MS = 4_102_444_800_000L // 2100-01-01T00:00:00Z
        private const val MAX_COUNTER = 1_000_000
        private const val MAX_WORDS = 30_000
        private const val MAX_READS = 5_000
        private const val MAX_TASKS = 5_000
        private const val MAX_CHAT_MSGS = 200
        private const val MAX_MSG_OPTS = 8
        private const val MAX_JOURNAL_ENTRIES = 30_000
        private const val MAX_JSON_PARSE_DEPTH = 24
        private const val MAX_JSON_STRUCT_TOKENS = 1_200_000
        private const val MAX_JSON_DEPTH = 6
        private const val MAX_JSON_NODES = 600
        private const val MAX_JSON_BYTES = 64 * 1024
        private const val MAX_IMPORT_ARTICLE_CHARS = MAX_IMPORT_CHARS
        private const val MAX_IMPORT_ARTICLE_PARAS = 400
        private val WHITESPACE_RE = Regex("\\s+")

        /**
         * 零分配 O(N) 线性预检 JSON 嵌套深度与结构节点总数，在调用递归型 `parseToJsonElement` /
         * `decodeFromString` 之前拦截超深 `[[[...`（防 ART/JVM StackOverflowError）与超密 `[0,0,...]` 内存放大攻击。
         */
        fun validateJsonStructureBounds(
            raw: String,
            maxDepth: Int = MAX_JSON_PARSE_DEPTH,
            maxTokens: Int = MAX_JSON_STRUCT_TOKENS,
        ) {
            var inString = false
            var escaped = false
            var depth = 0
            var tokens = 0
            val n = raw.length
            var i = 0
            while (i < n) {
                val c = raw[i]
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (c == '\\') {
                        escaped = true
                    } else if (c == '"') {
                        inString = false
                    }
                } else {
                    when (c) {
                        '"' -> inString = true
                        '{', '[' -> {
                            depth++
                            if (depth > maxDepth) {
                                throw IllegalArgumentException("备份或存档 JSON 嵌套层级过深，已拒绝解析")
                            }
                            if (++tokens > maxTokens) {
                                throw IllegalArgumentException("备份或存档 JSON 结构节点过多，已拒绝解析")
                            }
                        }
                        '}', ']' -> {
                            if (depth > 0) depth--
                        }
                        ',', ':' -> {
                            if (++tokens > maxTokens) {
                                throw IllegalArgumentException("备份或存档 JSON 结构节点过多，已拒绝解析")
                            }
                        }
                    }
                }
                i++
            }
        }

        /** 零拷贝计算 UTF-8 字节长度，避免为校验 6 MB 备份上限额外分配 6 MB ByteArray。 */
        private fun utf8ByteLength(s: String): Int {
            var bytes = 0
            var i = 0
            val n = s.length
            while (i < n) {
                val c = s[i].code
                bytes += when {
                    c < 0x80 -> 1
                    c < 0x800 -> 2
                    c in 0xD800..0xDBFF && i + 1 < n && s[i + 1].code in 0xDC00..0xDFFF -> {
                        i++
                        4
                    }
                    else -> 3
                }
                i++
            }
            return bytes
        }

        /**
         * 迭代式校验与裁剪任意 JsonElement（用于 story/prefs），严防深层嵌套触发 JVM/ART StackOverflowError
         * 或超宽数组在压栈阶段放大内存。超出深度/节点/体积预算的脏子树安全丢弃为 null。
         */
        fun sanitizeBoundedJsonElement(root: JsonElement?): JsonElement? {
            if (root == null) return null
            val stack = ArrayDeque<Pair<JsonElement, Int>>()
            stack.addLast(root to 0)
            var nodes = 0
            var estBytes = 0
            while (stack.isNotEmpty()) {
                val (cur, depth) = stack.removeLast()
                if (depth > MAX_JSON_DEPTH) return null
                if (++nodes > MAX_JSON_NODES) return null
                when (cur) {
                    is JsonPrimitive -> {
                        estBytes += cur.content.length + 4
                        if (estBytes > MAX_JSON_BYTES) return null
                    }
                    is JsonArray -> {
                        if (cur.size > MAX_JSON_NODES - nodes) return null
                        estBytes += 2
                        if (estBytes > MAX_JSON_BYTES) return null
                        for (child in cur) stack.addLast(child to (depth + 1))
                    }
                    is JsonObject -> {
                        if (cur.size > MAX_JSON_NODES - nodes) return null
                        estBytes += 2
                        if (estBytes > MAX_JSON_BYTES) return null
                        for ((k, v) in cur) {
                            estBytes += k.length + 4
                            if (estBytes > MAX_JSON_BYTES) return null
                            stack.addLast(v to (depth + 1))
                        }
                    }
                }
            }
            return root
        }

        fun sanitizeImportedArticlesList(raw: List<ImportedArticle>): List<ImportedArticle> {
            val seenIds = HashSet<String>()
            val out = mutableListOf<ImportedArticle>()
            for ((idx, art) in raw.withIndex()) {
                if (out.size >= MAX_IMPORT_ARTICLES) break
                val rawId = art.id.trim()
                val safeId = if (PRIVATE_IMPORT_ID_RE.matches(rawId)) rawId else "user_imp_$idx"
                if (!seenIds.add(safeId)) continue
                val cleanTitle = art.title.trim().replace(Regex("\\s+"), " ").take(80).ifEmpty { "导入文章" }
                val paras = mutableListOf<String>()
                var totalChars = 0
                for (p in art.paragraphs) {
                    if (paras.size >= MAX_IMPORT_ARTICLE_PARAS) break
                    val t = p.trim()
                    if (t.isEmpty()) continue
                    val remain = MAX_IMPORT_ARTICLE_CHARS - totalChars
                    if (remain <= 0) break
                    val clipped = t.take(remain)
                    paras.add(clipped)
                    totalChars += clipped.length
                }
                if (paras.isEmpty()) continue
                val cleanZh = if (art.paragraphsZh.isNotEmpty()) {
                    paras.indices.map { pIdx -> safeTakeChars(art.paragraphsZh.getOrNull(pIdx)?.trim().orEmpty(), 4000) }
                        .takeIf { list -> list.any { it.isNotEmpty() } }
                        .orEmpty()
                } else emptyList()
                out.add(
                    art.copy(
                        id = safeId,
                        title = cleanTitle,
                        createdAt = art.createdAt.coerceIn(0L, MAX_EPOCH_MS),
                        paragraphs = paras,
                        paragraphsZh = cleanZh,
                    ),
                )
            }
            return out
        }

        private fun safeTakeChars(raw: String, maxChars: Int): String {
            if (raw.length <= maxChars) return raw
            var cut = maxChars
            if (cut > 0 && Character.isHighSurrogate(raw[cut - 1])) cut--
            return raw.substring(0, cut)
        }

        // 与 Web src/core/book-campaign.ts:22 完全一致的旧版 v1 剧情选择 ID 映射表
        private val LEGACY_V1_CHOICES = listOf(
            listOf("unseal"),
            listOf("ferry", "gate", "school", "clinic"),
            listOf("publish", "protect"),
            listOf("testify"),
            listOf("commons", "charter", "retreat"),
        )

        /**
         * 按 Web `WorkspacePrefs` + Android `NativePrefs` 双端白名单结构化校验 `prefs`，
         * 允许合法大容量映射（`readerProgress` ≤ 5000、`wordleDaily` ≤ 800、`arcadeBest` ≤ 200），
         * 不再因超过 600 节点将合法 Web 备份偏好整块清零。
         */
        fun sanitizeWebPrefsJson(root: JsonElement?): JsonObject? {
            val obj = root as? JsonObject ?: return null
            val out = LinkedHashMap<String, JsonElement>()
            var unknownCount = 0

            for ((rawKey, value) in obj) {
                val key = rawKey.trim()
                if (key.isEmpty() || key.length > 64) continue
                when (key) {
                    "readerProgress" -> {
                        val m = value as? JsonObject ?: continue
                        val clean = LinkedHashMap<String, JsonElement>()
                        for ((rk, rv) in m) {
                            if (clean.size >= 5_000) break
                            val ck = rk.trim()
                            val v = runCatching { rv.jsonPrimitive.floatOrNull }.getOrNull()
                            if (ck.isNotEmpty() && ck.length <= 64 && v != null && v.isFinite() && v in 0f..100f) {
                                clean[ck] = JsonPrimitive(kotlin.math.round(v).toInt().coerceIn(0, 100))
                            }
                        }
                        if (clean.isNotEmpty()) out[key] = JsonObject(clean)
                    }
                    "wordleDaily" -> {
                        val m = value as? JsonObject ?: continue
                        val clean = LinkedHashMap<String, JsonElement>()
                        for ((dk, dv) in m) {
                            if (clean.size >= 800) break
                            val ck = dk.trim()
                            val flag = runCatching { dv.jsonPrimitive.booleanOrNull }.getOrNull()
                            if (ck.isNotEmpty() && ck.length <= 48 && flag == true) {
                                clean[ck] = JsonPrimitive(true)
                            }
                        }
                        if (clean.isNotEmpty()) out[key] = JsonObject(clean)
                    }
                    "arcadeBest" -> {
                        val m = value as? JsonObject ?: continue
                        val clean = LinkedHashMap<String, JsonElement>()
                        for ((ak, av) in m) {
                            if (clean.size >= 200) break
                            val ck = ak.trim()
                            val score = runCatching { av.jsonPrimitive.intOrNull }.getOrNull()
                            if (ck.isNotEmpty() && ck.length <= 48 && score != null && score >= 0) {
                                clean[ck] = JsonPrimitive(score.coerceAtMost(MAX_COUNTER))
                            }
                        }
                        if (clean.isNotEmpty()) out[key] = JsonObject(clean)
                    }
                    "galWardrobe" -> {
                        val m = value as? JsonObject ?: continue
                        val clean = LinkedHashMap<String, JsonElement>()
                        for ((wk, wv) in m) {
                            if (clean.size >= 32) break
                            val ck = wk.trim()
                            if (ck == "pinnedId" && wv is JsonNull) {
                                clean[ck] = JsonNull
                                continue
                            }
                            val s = (wv as? JsonPrimitive)?.takeIf { it.isString }?.content
                            if (ck.isNotEmpty() && ck.length <= 32 && s != null && s.length <= 64) {
                                clean[ck] = JsonPrimitive(s)
                            }
                        }
                        if (clean.isNotEmpty()) out[key] = JsonObject(clean)
                    }
                    "readerPrefs" -> {
                        val m = value as? JsonObject ?: continue
                        val sz = runCatching { m["size"]?.jsonPrimitive?.floatOrNull }.getOrNull()
                            ?.takeIf { it.isFinite() }
                        val ld = runCatching { m["leading"]?.jsonPrimitive?.floatOrNull }.getOrNull()
                            ?.takeIf { it.isFinite() }
                        val clean = LinkedHashMap<String, JsonElement>()
                        if (sz != null) clean["size"] = JsonPrimitive(sz.toInt().coerceIn(0, 24))
                        if (ld != null) clean["leading"] = JsonPrimitive(ld.coerceIn(0f, 2.2f))
                        if (clean.isNotEmpty()) out[key] = JsonObject(clean)
                    }
                    "readerLast", "galOutfit" -> {
                        val s = (value as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()
                        if (!s.isNullOrEmpty() && s.length <= 64) out[key] = JsonPrimitive(s)
                    }
                    "reviewStyle" -> {
                        val s = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                        if (s == "flashcard" || s == "quiz") out[key] = JsonPrimitive(s)
                    }
                    "galArtStyle" -> {
                        val s = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                        if (s == "anime" || s == "classic" || s == "live2d") out[key] = JsonPrimitive(s)
                    }
                    "galCastMode", "galAnimeCast", "galAnimeCastMode" -> {
                        val s = (value as? JsonPrimitive)?.takeIf { it.isString }?.content
                        if (s == "auto" || s == "lena") out[key] = JsonPrimitive(s)
                    }
                    "galSprite", "galAnimeSprite", "galHideSprite", "galAnimeHideSprite", "galShowZh" -> {
                        val b = runCatching { value.jsonPrimitive.booleanOrNull }.getOrNull()
                        if (b != null) out[key] = JsonPrimitive(b)
                    }
                    "galBoxOpacity" -> {
                        val f = runCatching { value.jsonPrimitive.floatOrNull }.getOrNull()
                        if (f != null && f.isFinite()) out[key] = JsonPrimitive(f.coerceIn(0.15f, 0.90f))
                    }
                    "readerFontSize" -> {
                        val v = runCatching { value.jsonPrimitive.intOrNull }.getOrNull()
                        if (v != null) out[key] = JsonPrimitive(v.coerceIn(15, 24))
                    }
                    "readerLineScale" -> {
                        val f = runCatching { value.jsonPrimitive.floatOrNull }.getOrNull()
                        if (f != null && f.isFinite()) out[key] = JsonPrimitive(f.coerceIn(1.4f, 2.0f))
                    }
                    else -> {
                        if (unknownCount < 32) {
                            val safeUnknown = sanitizeBoundedJsonElement(value)
                            if (safeUnknown != null) {
                                out[key] = safeUnknown
                                unknownCount++
                            }
                        }
                    }
                }
            }
            return JsonObject(out)
        }

        private fun validateCoreStateJson(raw: String): JsonObject {
            validateJsonStructureBounds(raw)
            val rootEl = runCatching { sharedJson.parseToJsonElement(raw) }.getOrElse {
                throw IllegalArgumentException("文件不是合法的 JSON 格式")
            }
            val root = rootEl as? JsonObject
                ?: throw IllegalArgumentException("备份根节点必须是 JSON 对象")

            val version = root["v"]?.let { el ->
                runCatching { el.jsonPrimitive.intOrNull }.getOrNull()
            } ?: throw IllegalArgumentException("缺少版本号字段 v（请确认选择了 Lena 备份文件）")
            require(version == 1) { "不支持的备份版本 v$version" }

            require(root["words"] is JsonObject) { "缺少有效的学习记录字段 words" }
            val chatObj = root["chat"] as? JsonObject
                ?: throw IllegalArgumentException("缺少有效的聊天记录字段 chat")
            require(chatObj["msgs"] is JsonArray) { "chat 缺少有效的消息数组 msgs" }
            val settingsObj = root["settings"] as? JsonObject
                ?: throw IllegalArgumentException("缺少有效的设置字段 settings")
            require(runCatching { settingsObj["quota"]?.jsonPrimitive?.intOrNull }.getOrNull() != null) {
                "settings 缺少有效的每日目标字段 quota"
            }
            require(root["goals"] is JsonArray) { "缺少有效的目标数组 goals" }
            return root
        }

        private fun decodeChatSessionTolerant(chatEl: JsonElement?): Pair<ChatSession, Int> {
            val chatObj = chatEl as? JsonObject ?: return ChatSession() to 0
            val day = (chatObj["day"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
            val idx = runCatching { chatObj["idx"]?.jsonPrimitive?.intOrNull }.getOrNull() ?: 0
            val rawMsgs = chatObj["msgs"] as? JsonArray ?: return ChatSession(day = day, idx = 0) to 0
            val decodedMsgs = mutableListOf<ChatMsg>()
            for (el in rawMsgs) {
                if (decodedMsgs.size >= MAX_CHAT_MSGS) break
                val msg = runCatching { sharedJson.decodeFromJsonElement<ChatMsg>(el) }.getOrNull() ?: continue
                decodedMsgs.add(msg)
            }
            return ChatSession(day = day, msgs = decodedMsgs, idx = idx) to rawMsgs.size
        }

        private fun sanitizeParsedWorkspaceBackup(
            root: JsonObject,
            backup: WorkspaceBackup,
            currentCampaign: BookCampaign,
        ): Triple<AppState, BookCampaign?, List<String>> {
            val (decodedChat, rawMsgCount) = decodeChatSessionTolerant(root["chat"] ?: backup.chat)
            val rawState = AppState(
                v = 1,
                words = backup.words,
                chat = decodedChat,
                storySeen = backup.storySeen,
                storySceneId = backup.storySceneId,
                bookChats = backup.bookChats,
                gameQueue = backup.gameQueue,
                inbox = backup.inbox,
                goals = backup.goals,
                settings = backup.settings,
                reads = backup.reads,
                tasks = backup.tasks,
                visitDays = backup.visitDays,
                log = backup.log,
                story = backup.story,
                prefs = backup.prefs,
            )
            val (cleanState, warnings) = sanitizeAppState(rawState)
            // 若原备份包含聊天消息，但清洗后全部失效，则拒绝该损坏备份
            if (rawMsgCount > 0 && cleanState.chat.msgs.isEmpty()) {
                throw IllegalArgumentException("备份中的聊天消息结构均已损坏，已拒绝导入")
            }
            val mutableWarnings = warnings.toMutableList()

            val rawCampEl = root["campaign"]
            val rawCampObj = rawCampEl as? JsonObject
            val camp: BookCampaign? = if (rawCampObj != null) {
                val cVer = runCatching { rawCampObj["version"]?.jsonPrimitive?.intOrNull }.getOrNull()
                when (cVer) {
                    2 -> {
                        val decodedCamp = runCatching { sharedJson.decodeFromJsonElement<BookCampaign>(rawCampObj) }.getOrNull()
                        if (decodedCamp != null) {
                            sanitizeBookCampaign(decodedCamp)
                        } else {
                            mutableWarnings.add("备份中的剧情存档格式异常，已保留本机剧情进度")
                            null
                        }
                    }
                    1 -> {
                        val migrated = migrateLegacyCampaignV1(currentCampaign, rawCampObj)
                        mutableWarnings.add("检测到旧版 v1 剧情存档，已按 Web 规范迁移六级路线进度")
                        migrated
                    }
                    else -> {
                        mutableWarnings.add("未识别的剧情存档版本（v${cVer ?: "?"}），已保留本机剧情进度")
                        null
                    }
                }
            } else if (rawCampEl != null && rawCampEl !is JsonNull) {
                mutableWarnings.add("备份中的剧情存档格式异常，已保留本机剧情进度")
                null
            } else null

            return Triple(cleanState, camp, mutableWarnings)
        }

        fun parseBackupStrict(
            raw: String,
            currentCampaign: BookCampaign = BookCampaign(),
        ): Triple<AppState, BookCampaign?, List<String>> {
            require(utf8ByteLength(raw) <= MAX_BACKUP_BYTES) { "备份文件超过 6 MB 上限" }

            val root = validateCoreStateJson(raw)
            val backup = sharedJson.decodeFromJsonElement<WorkspaceBackup>(root)
            return sanitizeParsedWorkspaceBackup(root, backup, currentCampaign)
        }

        fun sanitizeWordState(ws: WordState): WordState {
            val cleanBox = ws.box.coerceIn(0, SrsEngine.INTERVALS.lastIndex)
            val cleanS = ws.s?.takeIf { it.isFinite() && it > 0.0 }?.coerceIn(0.5, 365.0)
            val cleanD = ws.d?.takeIf { it.isFinite() }?.coerceIn(1.0, 10.0)
            return WordState(
                box = cleanBox,
                due = ws.due.coerceIn(0L, MAX_EPOCH_MS),
                seen = ws.seen.coerceIn(0, MAX_COUNTER),
                wrong = ws.wrong.coerceIn(0, MAX_COUNTER),
                s = cleanS,
                d = cleanD,
                lapses = ws.lapses?.coerceIn(0, MAX_COUNTER),
                last = ws.last?.coerceIn(0L, MAX_EPOCH_MS),
            )
        }

        fun sanitizeChatSession(session: ChatSession): ChatSession {
            val usedIds = HashSet<String>()
            val nextSuffix = HashMap<String, Int>()
            val cleanMsgs = mutableListOf<ChatMsg>()
            for ((idx, msg) in session.msgs.withIndex()) {
                if (cleanMsgs.size >= MAX_CHAT_MSGS) break
                val w = msg.w.trim().take(80)
                val opts = msg.opts.take(MAX_MSG_OPTS).map { it.trim().take(200) }.filter { it.isNotEmpty() }
                if (w.isEmpty() || opts.size < 2) continue
                val baseId = msg.id.trim().take(120).ifEmpty { "msg_${idx}_$w" }
                var uniqueId = baseId
                if (!usedIds.add(uniqueId)) {
                    var suffix = nextSuffix[baseId] ?: 1
                    while (!usedIds.add("${baseId}_$suffix")) {
                        suffix++
                    }
                    uniqueId = "${baseId}_$suffix"
                    nextSuffix[baseId] = suffix + 1
                }
                val cleanCorrect = msg.correct.coerceIn(0, opts.lastIndex)
                val cleanPicked = msg.picked?.takeIf { it in opts.indices }
                cleanMsgs.add(
                    msg.copy(
                        id = uniqueId,
                        w = w,
                        en = msg.en.trim().take(500),
                        zh = msg.zh.trim().take(300),
                        exampleZh = msg.exampleZh?.trim()?.take(500),
                        opts = opts,
                        correct = cleanCorrect,
                        picked = cleanPicked,
                    ),
                )
            }
            val cleanIdx = session.idx.coerceIn(0, cleanMsgs.size)
            val cleanDay = if (ISO_DAY_RE.matches(session.day)) session.day else ""
            return ChatSession(day = cleanDay, msgs = cleanMsgs, idx = cleanIdx)
        }

        fun sanitizeAppState(st: AppState): Pair<AppState, List<String>> {
            val warnings = mutableListOf<String>()
            val cleanWords = LinkedHashMap<String, WordState>()
            for ((k, v) in st.words) {
                if (cleanWords.size >= MAX_WORDS) break
                val key = k.trim()
                if (key.isEmpty() || key.length > 80) continue
                cleanWords[key] = sanitizeWordState(v)
            }

            val cleanChat = sanitizeChatSession(st.chat)
            val cleanBookChats = st.bookChats
                .filterKeys { it in BOOK_IDS }
                .mapValues { (_, snap) ->
                    BookChatSnapshot(
                        chat = sanitizeChatSession(snap.chat),
                        storySeen = snap.storySeen.coerceAtLeast(0),
                    )
                }

            val cleanBook = st.settings.book.takeIf { it in BOOK_IDS } ?: "cet6"
            if (cleanBook != st.settings.book) {
                warnings.add("未识别的词书「${st.settings.book}」已回退为六级")
            }
            val cleanQuota = st.settings.quota.coerceIn(5, 30)
            val cleanNewCap = st.settings.newCap.coerceIn(1, cleanQuota)
            val cleanRate = st.settings.speechRate
                .takeIf { it.isFinite() }
                ?.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE) ?: 1.0f
            val cleanAccent = if (st.settings.accent == "gb") "gb" else "us"
            val cleanTheme = st.settings.theme.takeIf { it in setOf("auto", "light", "dark") } ?: "auto"

            val cleanGoals = st.goals
                .filter { it.name.isNotBlank() && ISO_DAY_RE.matches(it.date.take(10)) }
                .map { g -> g.copy(id = g.id.trim().take(64), name = g.name.trim().take(80), date = g.date.take(10)) }
                .distinctBy { it.id.ifBlank { "${it.name}:${it.date}" } }
                .take(200)

            val cleanReads = LinkedHashMap<String, Int>()
            for ((k, v) in st.reads) {
                if (cleanReads.size >= MAX_READS) break
                val key = k.trim()
                if (key.isEmpty() || key.length > 96) continue
                cleanReads[key] = v.coerceIn(0, MAX_COUNTER)
            }

            val cleanTasks = LinkedHashMap<String, Boolean>()
            for ((k, v) in st.tasks) {
                if (cleanTasks.size >= MAX_TASKS) break
                if (ISO_DAY_RE.matches(k)) cleanTasks[k] = v
            }
            val cleanVisitDays = st.visitDays
                .filter { ISO_DAY_RE.matches(it) }
                .distinct()
                .sorted()
                .takeLast(400)
            val cleanLog = st.log.mapNotNull { elem ->
                val row = elem as? JsonArray ?: return@mapNotNull null
                if (row.size != 4) return@mapNotNull null
                val p0 = row[0] as? JsonPrimitive ?: return@mapNotNull null
                val p1 = row[1] as? JsonPrimitive ?: return@mapNotNull null
                val p2 = row[2] as? JsonPrimitive ?: return@mapNotNull null
                val p3 = row[3] as? JsonPrimitive ?: return@mapNotNull null
                if (!p0.isString) return@mapNotNull null
                val w = p0.content.trim()
                val ts = p1.longOrNull ?: return@mapNotNull null
                val rating = p2.intOrNull ?: return@mapNotNull null
                val intervalDays = p3.content.toDoubleOrNull() ?: return@mapNotNull null
                if (w.isEmpty() || w.length > 80 || ts < 0L || ts > MAX_EPOCH_MS || rating !in 0..3 || !intervalDays.isFinite() || intervalDays < 0.0) {
                    return@mapNotNull null
                }
                val safeDays = (kotlin.math.round(intervalDays * 10.0) / 10.0).coerceIn(0.0, 3650.0)
                JsonArray(listOf(JsonPrimitive(w), JsonPrimitive(ts), JsonPrimitive(rating), JsonPrimitive(safeDays)))
            }.let { list -> if (list.size > 5_000) list.takeLast(5_000) else list }

            val cleanQueue = st.gameQueue
                .map { it.trim() }
                .filter { it.isNotEmpty() && it.length <= 80 }
                .distinct()
                .takeLast(200)

            val validInboxSources = setOf("read", "chat", "voice", "game", "manual")
            val seenInbox = HashSet<String>()
            val cleanInbox = st.inbox.mapNotNull { item ->
                val w = item.w.trim().take(80)
                if (w.isEmpty() || !seenInbox.add(w)) return@mapNotNull null
                val src = item.source?.trim()?.takeIf { it in validInboxSources }
                InboxItem(
                    w = w,
                    addedAt = item.addedAt.coerceIn(0L, MAX_EPOCH_MS),
                    source = src,
                    ctxEn = item.ctxEn?.trim()?.take(500)?.ifEmpty { null },
                    ctxZh = item.ctxZh?.trim()?.take(500)?.ifEmpty { null },
                )
            }.takeLast(SharedSpec.INBOX_MAX)

            val safeStory = sanitizeBoundedJsonElement(st.story)
            val safePrefs = sanitizeWebPrefsJson(st.prefs)
            if (st.story != null && safeStory == null) {
                warnings.add("备份中的番外进度结构异常，已自动忽略")
            }
            if (st.prefs != null && safePrefs == null) {
                warnings.add("备份中的扩展偏好结构异常，已自动忽略")
            }

            val cleaned = AppState(
                v = 1,
                words = cleanWords,
                chat = cleanChat,
                storySeen = st.storySeen.coerceIn(0, MAX_COUNTER),
                storySceneId = st.storySceneId.trim().take(120),
                bookChats = cleanBookChats,
                gameQueue = cleanQueue,
                inbox = cleanInbox,
                goals = cleanGoals,
                settings = st.settings.copy(
                    quota = cleanQuota,
                    newCap = cleanNewCap,
                    speechRate = cleanRate,
                    accent = cleanAccent,
                    theme = cleanTheme,
                    book = cleanBook,
                ),
                reads = cleanReads,
                tasks = cleanTasks,
                visitDays = cleanVisitDays,
                log = cleanLog,
                story = safeStory,
                prefs = safePrefs,
            )
            return cleaned to warnings
        }

        fun sanitizePath(raw: List<Int>): List<Int> {
            val out = mutableListOf<Int>()
            for (idx in raw) {
                val depth = out.size
                if (depth >= MAX_BRANCH_PER_DEPTH.size) break
                val maxBranches = MAX_BRANCH_PER_DEPTH[depth]
                if (idx !in 0 until maxBranches) break
                out.add(idx)
            }
            return out
        }

        fun sanitizeBookCampaign(camp: BookCampaign): BookCampaign {
            val cleanBooks = camp.books
                .filterKeys { it in BOOK_IDS }
                .mapValues { (_, save) ->
                    val cleanPath = sanitizePath(save.path)
                    // 保留全部合法多分支分叉节点（最多 13 个，不截断）
                    val cleanForks = save.forks
                        .map { sanitizePath(it) }
                        .filter { p -> p.size < MAX_BRANCH_PER_DEPTH.size && MAX_BRANCH_PER_DEPTH[p.size] > 1 }
                        .distinct()
                    val cleanCompleted = save.completed
                        .map { sanitizePath(it) }
                        .filter { it.size == MAX_BRANCH_PER_DEPTH.size }
                        .distinct()
                    val cleanReadChapters = save.readChapters
                        .filter { it in 0..MAX_BRANCH_PER_DEPTH.size }
                        .distinct()
                        .sorted()
                    BookRouteSave(
                        path = cleanPath,
                        forks = cleanForks,
                        completed = cleanCompleted,
                        readChapters = cleanReadChapters,
                    )
                }
            return BookCampaign(
                version = 2,
                translation = camp.translation,
                books = cleanBooks,
                journal = sanitizeJournal(camp.journal),
            )
        }

        /**
         * 与 Web `src/core/book-campaign.ts` 完全一致的任务簿三元组协议 `[wordId, attempts, correct]`：
         * - 使用 Long 防溢出，不截断词数上限；
         * - 同时自动兼容迁移旧版 Android 写入的 `[word, 0|1, epochMs]` 格式。
         */
        fun sanitizeJournal(raw: List<List<JsonPrimitive>>): List<List<JsonPrimitive>> {
            val agg = LinkedHashMap<String, Pair<Long, Long>>()
            val cap = MAX_COUNTER.toLong()
            fun satAdd(a: Long, b: Long): Long = if (a >= cap - b) cap else (a + b).coerceIn(0L, cap)
            for (row in raw) {
                if (row.size != 3) continue
                val id = row[0].content.trim()
                if (id.isEmpty() || id.length > 80) continue
                if (!agg.containsKey(id) && agg.size >= MAX_JOURNAL_ENTRIES) continue
                val n1 = row[1].longOrNull ?: continue
                val n2 = row[2].longOrNull ?: continue
                if (n2 >= 1_000_000_000_000L && (n1 == 0L || n1 == 1L)) {
                    val prev = agg[id] ?: (0L to 0L)
                    agg[id] = satAdd(prev.first, 1L) to satAdd(prev.second, n1)
                } else {
                    if (n1 < 1L || n2 < 0L || n2 > n1) continue
                    val clamped1 = n1.coerceAtMost(cap)
                    val clamped2 = n2.coerceAtMost(clamped1)
                    val prev = agg[id]
                    if (prev == null) agg[id] = clamped1 to clamped2
                    else {
                        val nextA = satAdd(prev.first, clamped1)
                        val nextC = satAdd(prev.second, clamped2).coerceAtMost(nextA)
                        agg[id] = nextA to nextC
                    }
                }
            }
            return agg.entries.map { (id, pair) ->
                listOf(JsonPrimitive(id), JsonPrimitive(pair.first), JsonPrimitive(pair.second))
            }
        }

        fun sanitizeWordContexts(raw: Map<String, List<SavedWordContext>>): Map<String, List<SavedWordContext>> {
            val byLower = LinkedHashMap<String, Pair<String, MutableList<SavedWordContext>>>()
            for ((rawWord, list) in raw) {
                val word = rawWord.trim()
                if (word.isEmpty() || word.length > 80) continue
                val lower = word.lowercase()
                val bucket = byLower.getOrPut(lower) { word to mutableListOf() }.second
                for (item in list) {
                    val sent = item.sentence.trim().replace(WHITESPACE_RE, " ").take(280)
                    val srcId = item.sourceId.trim().take(96)
                    if (sent.length < 4 || srcId.isEmpty()) continue
                    val srcType = when (item.sourceType) {
                        "read", "feed", "story" -> item.sourceType
                        else -> "read"
                    }
                    bucket.add(
                        SavedWordContext(
                            sentence = sent,
                            surface = item.surface?.trim()?.takeIf { it.isNotEmpty() }?.take(64),
                            sourceType = srcType,
                            sourceId = srcId,
                            sourceTitle = item.sourceTitle?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                            addedAt = item.addedAt.coerceIn(0L, MAX_EPOCH_MS),
                            isUserImported = item.isUserImported ||
                                item.sourceType == "imported" ||
                                srcId.startsWith("user_") ||
                                srcId.startsWith("own"),
                        ),
                    )
                }
            }
            val cleaned = byLower.values.mapNotNull { (word, list) ->
                val seen = HashSet<String>()
                val deduped = list.sortedByDescending { it.addedAt }.filter { e ->
                    seen.add(e.sentence.lowercase())
                }.take(3)
                if (deduped.isEmpty()) null else Triple(word, deduped, deduped.maxOf { it.addedAt })
            }
            val capped = if (cleaned.size > 1_000) {
                cleaned.sortedByDescending { it.third }.take(1_000)
            } else cleaned
            val out = LinkedHashMap<String, List<SavedWordContext>>(capped.size)
            for ((w, list, _) in capped) out[w] = list
            return out
        }

        fun mergeNativePrefsIntoWebJson(
            existing: JsonElement?,
            np: NativePrefs,
            dailyWordle: DailyWordleRecord = DailyWordleRecord(),
        ): JsonObject {
            val base = (existing as? JsonObject)?.toMutableMap() ?: mutableMapOf()
            base["reviewStyle"] = JsonPrimitive(np.reviewStyle)
            base["galArtStyle"] = JsonPrimitive(np.galArtStyle)
            base["galCastMode"] = JsonPrimitive(np.galCastMode)
            base["galOutfit"] = JsonPrimitive(np.galPinnedOutfit)
            base["galHideSprite"] = JsonPrimitive(np.galHideSprite)
            base["galAnimeCastMode"] = JsonPrimitive(np.galAnimeCastMode)
            base["galAnimeHideSprite"] = JsonPrimitive(np.galAnimeHideSprite)
            base["galShowZh"] = JsonPrimitive(np.galShowZh)
            base["galBoxOpacity"] = JsonPrimitive(np.galBoxOpacity.takeIf { it.isFinite() }?.coerceIn(0.15f, 0.90f) ?: 0.56f)
            val safeFontSize = np.readerFontSize.coerceIn(15, 24)
            val safeLineScale = np.readerLineScale.takeIf { it.isFinite() }?.coerceIn(1.4f, 2.0f) ?: 1.6f
            base["readerFontSize"] = JsonPrimitive(safeFontSize)
            base["readerLineScale"] = JsonPrimitive(safeLineScale)
            // 同步写入 Web 标准 prefs 档位索引（0=紧凑/小, 1=标准, 2=宽松/大），避免 Web 导入把字号像素截断为 2
            val webSizeTier = when {
                safeFontSize <= 16 -> 0
                safeFontSize <= 19 -> 1
                else -> 2
            }
            val webLeadingTier = when {
                safeLineScale < 1.60f -> 0
                safeLineScale < 1.78f -> 1
                else -> 2
            }
            base["readerPrefs"] = JsonObject(
                mapOf(
                    "size" to JsonPrimitive(webSizeTier),
                    "leading" to JsonPrimitive(webLeadingTier),
                ),
            )
            base["galSprite"] = JsonPrimitive(!np.galHideSprite)
            base["galAnimeSprite"] = JsonPrimitive(!np.galAnimeHideSprite)
            base["galAnimeCast"] = JsonPrimitive(np.galAnimeCastMode)
            if (np.arcadeBest.isNotEmpty()) {
                base["arcadeBest"] = JsonObject(np.arcadeBest.mapValues { (_, v) -> JsonPrimitive(v) })
            }
            if (dailyWordle.completedKeys.isNotEmpty()) {
                val existingWordle = (base["wordleDaily"] as? JsonObject)?.toMutableMap() ?: mutableMapOf()
                for (k in dailyWordle.completedKeys.take(800)) {
                    val ck = k.trim()
                    if (ck.isNotEmpty() && ck.length <= 48) existingWordle[ck] = JsonPrimitive(true)
                }
                if (existingWordle.isNotEmpty()) base["wordleDaily"] = JsonObject(existingWordle)
            }
            return JsonObject(base)
        }

        fun extractWordleDailyKeys(webPrefs: JsonElement?): Set<String> {
            val obj = (webPrefs as? JsonObject)?.get("wordleDaily") as? JsonObject ?: return emptySet()
            val out = LinkedHashSet<String>()
            for ((k, v) in obj) {
                if (out.size >= 800) break
                val ck = k.trim()
                val flag = runCatching { v.jsonPrimitive.booleanOrNull }.getOrNull()
                if (ck.isNotEmpty() && ck.length <= 48 && flag == true) out.add(ck)
            }
            return out
        }

        fun applyWebPrefsToNative(webPrefs: JsonElement?, current: NativePrefs): NativePrefs {
            val obj = webPrefs as? JsonObject ?: return current
            val bestMap = (obj["arcadeBest"] as? JsonObject)?.entries?.take(200)?.mapNotNull { (k, v) ->
                val cleanKey = k.trim()
                val score = runCatching { v.jsonPrimitive.intOrNull }.getOrNull()
                if (cleanKey.isNotEmpty() && cleanKey.length <= 48 && score != null && score >= 0) {
                    cleanKey to score.coerceAtMost(MAX_COUNTER)
                } else null
            }?.toMap()
            val readerPrefsObj = obj["readerPrefs"] as? JsonObject
            val webFontSize = runCatching { readerPrefsObj?.get("size")?.jsonPrimitive?.intOrNull }.getOrNull()?.let { raw ->
                when (raw) {
                    0 -> 16
                    1 -> 18
                    2 -> 21
                    in 15..24 -> raw
                    else -> null
                }
            }
            val webLineScale = runCatching { readerPrefsObj?.get("leading")?.jsonPrimitive?.floatOrNull }.getOrNull()?.let { raw ->
                if (!raw.isFinite()) null
                else when {
                    raw == 0f -> 1.55f
                    raw == 1f -> 1.65f
                    raw == 2f -> 1.85f
                    raw in 1.4f..2.0f -> raw
                    else -> null
                }
            }
            val webHideClassic = runCatching { obj["galSprite"]?.jsonPrimitive?.booleanOrNull }.getOrNull()?.let { !it }
            val webHideAnime = runCatching { obj["galAnimeSprite"]?.jsonPrimitive?.booleanOrNull }.getOrNull()?.let { !it }
            val webAnimeCast = runCatching { obj["galAnimeCast"]?.jsonPrimitive?.content }.getOrNull()
                ?.takeIf { it == "auto" || it == "lena" }
            return current.copy(
                reviewStyle = runCatching { obj["reviewStyle"]?.jsonPrimitive?.content }.getOrNull()
                    ?.takeIf { it == "flashcard" || it == "quiz" } ?: current.reviewStyle,
                galArtStyle = runCatching { obj["galArtStyle"]?.jsonPrimitive?.content }.getOrNull()
                    ?.takeIf { it == "anime" || it == "classic" || it == "live2d" } ?: current.galArtStyle,
                galCastMode = runCatching { obj["galCastMode"]?.jsonPrimitive?.content }.getOrNull()
                    ?.takeIf { it == "auto" || it == "lena" } ?: current.galCastMode,
                galPinnedOutfit = (obj["galOutfit"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                    ?.trim()?.takeIf { it.isNotBlank() && it.length <= 64 } ?: current.galPinnedOutfit,
                galHideSprite = runCatching { obj["galHideSprite"]?.jsonPrimitive?.booleanOrNull }.getOrNull()
                    ?: webHideClassic
                    ?: current.galHideSprite,
                galAnimeCastMode = runCatching { obj["galAnimeCastMode"]?.jsonPrimitive?.content }.getOrNull()
                    ?.takeIf { it == "auto" || it == "lena" }
                    ?: webAnimeCast
                    ?: current.galAnimeCastMode,
                galAnimeHideSprite = runCatching { obj["galAnimeHideSprite"]?.jsonPrimitive?.booleanOrNull }.getOrNull()
                    ?: webHideAnime
                    ?: current.galAnimeHideSprite,
                galShowZh = runCatching { obj["galShowZh"]?.jsonPrimitive?.booleanOrNull }.getOrNull()
                    ?: current.galShowZh,
                galBoxOpacity = runCatching { obj["galBoxOpacity"]?.jsonPrimitive?.floatOrNull }.getOrNull()
                    ?.takeIf { it.isFinite() }?.coerceIn(0.15f, 0.90f) ?: current.galBoxOpacity,
                readerFontSize = (runCatching { obj["readerFontSize"]?.jsonPrimitive?.intOrNull }.getOrNull() ?: webFontSize)
                    ?.coerceIn(15, 24) ?: current.readerFontSize,
                readerLineScale = (runCatching { obj["readerLineScale"]?.jsonPrimitive?.floatOrNull }.getOrNull() ?: webLineScale)
                    ?.takeIf { it.isFinite() }?.coerceIn(1.4f, 2.0f) ?: current.readerLineScale,
                arcadeBest = if (bestMap != null) {
                    val merged = current.arcadeBest.toMutableMap()
                    for ((k, v) in bestMap) {
                        merged[k] = maxOf(merged[k] ?: 0, v)
                    }
                    merged
                } else current.arcadeBest,
            )
        }

        /** 对齐 Web `src/core/book-campaign.ts:117-128`，基于当前本机剧情存档迁移 v1 六级路线，不破坏其他词书剧情。 */
        private fun migrateLegacyCampaignV1(current: BookCampaign, rawObj: JsonObject): BookCampaign {
            val base = sanitizeBookCampaign(current)
            val choicesArr = rawObj["choices"] as? JsonArray ?: return base
            val path = mutableListOf<Int>()
            val forks = mutableListOf<List<Int>>()
            for (el in choicesArr) {
                val id = runCatching { el.jsonPrimitive.content }.getOrNull() ?: break
                val depth = path.size
                val level = LEGACY_V1_CHOICES.getOrNull(depth) ?: break
                val idx = level.indexOf(id)
                if (idx < 0) break
                if (MAX_BRANCH_PER_DEPTH[depth] > 1) forks.add(path.toList())
                path.add(idx)
            }
            val prevCet6 = base.books["cet6"] ?: BookRouteSave()
            val nextCompleted = if (path.size == 5 && !prevCet6.completed.contains(path)) {
                prevCet6.completed + listOf(path)
            } else prevCet6.completed
            val nextSave = prevCet6.copy(
                path = path,
                forks = (prevCet6.forks + forks).distinct(),
                completed = nextCompleted,
            )
            val rawJournal = (rawObj["journal"] as? JsonArray)?.mapNotNull { rowEl ->
                (rowEl as? JsonArray)?.mapNotNull { cell -> cell as? JsonPrimitive }
            }.orEmpty()
            val mergedJournal = if (rawJournal.isNotEmpty()) sanitizeJournal(rawJournal) else base.journal
            return base.copy(
                version = 2,
                books = base.books + ("cet6" to nextSave),
                journal = mergedJournal,
            )
        }
    }
}
