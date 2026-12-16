package com.lena.study.core

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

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
    private var pendingState: AppState? = null
    private var pendingStateFuture: ScheduledFuture<*>? = null

    // 损坏文件写入保护锁：损坏存档被用户明确恢复或重置前，拒绝任何自动覆写
    private val writeProtectedFiles = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    var onWriteError: ((String) -> Unit)? = null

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
    private val voiceConfigFile = File(filesDir, "lena_voice_config_v1.json")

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
                fos.write(content.toByteArray(Charsets.UTF_8))
                fos.flush()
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

    private fun enqueueWrite(file: File, label: String, encode: () -> String) {
        if (writeProtectedFiles.contains(file.name)) return
        ioExecutor.execute {
            if (writeProtectedFiles.contains(file.name)) return@execute
            runCatching {
                val encoded = encode()
                writeAtomic(file, encoded)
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

    /** 立即冲刷所有待合并写盘任务并等待写盘完成（用于 onStop / 导出备份前；限时 2.5s 防主线程 ANR）。 */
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
            }.get(2500L, TimeUnit.MILLISECONDS)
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
            if (forceUnprotect) writeProtectedFiles.remove(file.name)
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

    private fun <T> loadWithRecoveryInternal(
        file: File,
        validateRaw: (String) -> Unit,
        decode: (String) -> T,
        sanitize: (T) -> T,
    ): LoadResult<T> = synchronized(fileLock) {
        if (!file.exists()) {
            val bak = bakFileOf(file)
            if (bak.exists()) {
                val fromBak = runCatching {
                    val raw = bak.readText(Charsets.UTF_8)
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
            val raw = file.readText(Charsets.UTF_8)
            validateRaw(raw)
            sanitize(decode(raw))
        }
        if (primary.isSuccess) return@synchronized LoadResult.Ok(primary.getOrThrow())

        // 主文件损坏：原样留存 .corrupt 副本（最多 2 份），绝不让损坏主文件去污染 .bak
        val preserved = preserveCorruptCopyLocked(file)

        val bak = bakFileOf(file)
        if (bak.exists()) {
            val fromBak = runCatching {
                val raw = bak.readText(Charsets.UTF_8)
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
    ): LoadResult<T> = loadWithRecoveryInternal(
        file = file,
        validateRaw = validateRaw,
        decode = { raw -> json.decodeFromString<T>(raw) },
        sanitize = sanitize,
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
        enqueueWrite(wordleFile, "每日猜词记录") { json.encodeToString(record) }
    }

    fun loadNativePrefs(): NativePrefs = when (val res = loadWithRecovery<NativePrefs>(prefsFile)) {
        is LoadResult.Ok -> res.value
        else -> NativePrefs()
    }

    fun saveNativePrefs(prefs: NativePrefs) {
        enqueueWrite(prefsFile, "本地偏好") { json.encodeToString(prefs) }
    }

    fun saveNativePrefsSync(prefs: NativePrefs, forceUnprotect: Boolean = false): Result<Unit> =
        writeSync(prefsFile, { json.encodeToString(prefs) }, forceUnprotect = forceUnprotect)

    fun loadImportedArticlesResult(): LoadResult<List<ImportedArticle>> = loadWithRecovery(
        file = importedFile,
        validateRaw = { raw ->
            require(json.parseToJsonElement(raw) is JsonArray) { "自导入文章列表格式损坏" }
        },
        sanitize = { list -> list.take(MAX_IMPORT_ARTICLES) },
    )

    fun loadImportedArticles(): List<ImportedArticle> = when (val res = loadImportedArticlesResult()) {
        is LoadResult.Ok -> res.value
        else -> emptyList()
    }

    fun saveImportedArticles(articles: List<ImportedArticle>) {
        enqueueWrite(importedFile, "自导入文章") { json.encodeToString(articles) }
    }

    /** 语音供应商配置独立持久化，绝不写入学习记录备份与云备份，也不包含明文令牌。 */
    fun loadVoiceConfig(): VoiceConfig = when (val res = loadWithRecovery<VoiceConfig>(voiceConfigFile)) {
        is LoadResult.Ok -> res.value
        else -> VoiceConfig()
    }

    fun saveVoiceConfig(config: VoiceConfig) {
        writeProtectedFiles.remove(voiceConfigFile.name)
        enqueueWrite(voiceConfigFile, "语音供应商配置") { json.encodeToString(config) }
    }

    fun hasPreImportSnapshot(): Boolean = preImportStateFile.exists()

    fun savePreImportSnapshot(state: AppState, campaign: BookCampaign, nativePrefs: NativePrefs): Result<Unit> = runCatching {
        writeSync(preImportStateFile, { json.encodeToString(state) }, forceUnprotect = true).getOrThrow()
        writeSync(preImportCampaignFile, { json.encodeToString(campaign) }, forceUnprotect = true).getOrThrow()
        writeSync(preImportPrefsFile, { json.encodeToString(nativePrefs) }, forceUnprotect = true).getOrThrow()
    }

    fun loadPreImportSnapshot(): Result<Triple<AppState, BookCampaign?, NativePrefs?>> = runCatching {
        require(preImportStateFile.exists()) { "没有可回退的导入前快照" }
        val st = sanitizeAppState(json.decodeFromString<AppState>(preImportStateFile.readText(Charsets.UTF_8))).first
        val camp = if (preImportCampaignFile.exists()) {
            runCatching { sanitizeBookCampaign(json.decodeFromString<BookCampaign>(preImportCampaignFile.readText(Charsets.UTF_8))) }.getOrNull()
        } else null
        val prefs = if (preImportPrefsFile.exists()) {
            runCatching { json.decodeFromString<NativePrefs>(preImportPrefsFile.readText(Charsets.UTF_8)) }.getOrNull()
        } else null
        Triple(st, camp, prefs)
    }

    /** 事务式提交三份状态（学习记录、剧情、偏好），任一落盘失败自动用导入前快照回滚磁盘。 */
    fun commitWorkspaceTransaction(
        state: AppState,
        campaign: BookCampaign?,
        nativePrefs: NativePrefs,
        rollbackState: AppState,
        rollbackCampaign: BookCampaign,
        rollbackPrefs: NativePrefs,
    ): Result<Unit> = runCatching {
        try {
            saveStateSync(state, forceUnprotect = true).getOrThrow()
            if (campaign != null) saveCampaignSync(campaign, forceUnprotect = true).getOrThrow()
            saveNativePrefsSync(nativePrefs, forceUnprotect = true).getOrThrow()
        } catch (err: Throwable) {
            runCatching { saveStateSync(rollbackState, forceUnprotect = true) }
            runCatching { saveCampaignSync(rollbackCampaign, forceUnprotect = true) }
            runCatching { saveNativePrefsSync(rollbackPrefs, forceUnprotect = true) }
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
        val clean = sanitizeWordContexts(contexts)
        enqueueWrite(wordContextsFile, "阅读原句收藏") { json.encodeToString(clean) }
    }

    fun saveWordContextsSync(contexts: Map<String, List<SavedWordContext>>, forceUnprotect: Boolean = false): Result<Unit> {
        val clean = sanitizeWordContexts(contexts)
        return writeSync(wordContextsFile, { json.encodeToString(clean) }, forceUnprotect = forceUnprotect)
    }

    /** 导出与 Web 版 Lena v2.1 互通的 JSON 备份（含自导入文章与 N2 阅读原句上下文）。 */
    fun exportBackupJson(
        state: AppState,
        campaign: BookCampaign,
        nativePrefs: NativePrefs = NativePrefs(),
        importedArticles: List<ImportedArticle> = emptyList(),
        wordContexts: Map<String, List<SavedWordContext>> = emptyMap(),
    ): String {
        val mergedPrefs = mergeNativePrefsIntoWebJson(state.prefs, nativePrefs)
        val cleanImports = importedArticles.filter { it.id.isNotBlank() && it.paragraphs.isNotEmpty() }.take(MAX_IMPORT_ARTICLES)
        val cleanContexts = sanitizeWordContexts(wordContexts)
        val backup = WorkspaceBackup(
            v = 1,
            words = state.words,
            chat = state.chat,
            storySeen = state.storySeen,
            storySceneId = state.storySceneId,
            bookChats = state.bookChats,
            gameQueue = state.gameQueue,
            goals = state.goals,
            settings = state.settings,
            reads = state.reads,
            tasks = state.tasks,
            visitDays = state.visitDays,
            log = state.log,
            story = state.story,
            prefs = mergedPrefs,
            campaign = sanitizeBookCampaign(campaign),
            imports = cleanImports.takeIf { it.isNotEmpty() },
            contexts = cleanContexts.takeIf { it.isNotEmpty() },
        )
        return json.encodeToString(backup)
    }

    fun inspectBackupJson(raw: String, currentCampaign: BookCampaign = BookCampaign()): Result<BackupPreview> = runCatching {
        val (state, camp, warnings) = parseBackupStrict(raw, currentCampaign)
        val routes = camp?.books?.values?.sumOf { it.completed.size } ?: 0
        BackupPreview(
            wordCount = state.words.size,
            book = state.settings.book,
            completedRoutes = routes,
            readCount = state.reads.keys.count { !it.startsWith("gal:") },
            goalCount = state.goals.size,
            warnings = warnings,
        )
    }

    data class ParsedBackup(
        val state: AppState,
        val campaign: BookCampaign?,
        val imports: List<ImportedArticle>?,
        val contexts: Map<String, List<SavedWordContext>>?,
        val warnings: List<String>,
    )

    fun parseBackupFull(raw: String, currentCampaign: BookCampaign = BookCampaign()): ParsedBackup {
        val (state, camp, warnings) = parseBackupStrict(raw, currentCampaign)
        val backup = sharedJson.decodeFromString<WorkspaceBackup>(raw)
        val cleanImports = backup.imports?.mapNotNull { art ->
            val id = art.id.trim()
            val paras = art.paragraphs.map { it.trim() }.filter { it.isNotEmpty() }
            if (id.isEmpty() || paras.isEmpty()) null
            else art.copy(id = id, title = art.title.trim().ifEmpty { "导入文章" }, paragraphs = paras)
        }?.take(MAX_IMPORT_ARTICLES)
        val cleanContexts = backup.contexts?.let { sanitizeWordContexts(it) }
        return ParsedBackup(state, camp, cleanImports, cleanContexts, warnings)
    }

    fun parseBackupJson(raw: String, currentCampaign: BookCampaign = BookCampaign()): Pair<AppState, BookCampaign?> {
        val (state, camp, _) = parseBackupStrict(raw, currentCampaign)
        return state to camp
    }

    companion object {
        private const val MAX_CORRUPT_COPIES = 2
        private val sharedJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            encodeDefaults = true
        }
        private val ISO_DAY_RE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
        private val MAX_BRANCH_PER_DEPTH = intArrayOf(1, 4, 2, 1, 3)

        // 与 Web src/core/book-campaign.ts:22 完全一致的旧版 v1 剧情选择 ID 映射表
        private val LEGACY_V1_CHOICES = listOf(
            listOf("unseal"),
            listOf("ferry", "gate", "school", "clinic"),
            listOf("publish", "protect"),
            listOf("testify"),
            listOf("commons", "charter", "retreat"),
        )

        private fun validateCoreStateJson(raw: String): JsonObject {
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

        fun parseBackupStrict(
            raw: String,
            currentCampaign: BookCampaign = BookCampaign(),
        ): Triple<AppState, BookCampaign?, List<String>> {
            val bytes = raw.toByteArray(Charsets.UTF_8).size
            require(bytes <= MAX_BACKUP_BYTES) { "备份文件超过 6 MB 上限" }

            val root = validateCoreStateJson(raw)
            val backup = sharedJson.decodeFromString<WorkspaceBackup>(raw)
            val rawState = AppState(
                v = 1,
                words = backup.words,
                chat = backup.chat,
                storySeen = backup.storySeen,
                storySceneId = backup.storySceneId,
                bookChats = backup.bookChats,
                gameQueue = backup.gameQueue,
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
            if (backup.chat.msgs.isNotEmpty() && cleanState.chat.msgs.isEmpty()) {
                throw IllegalArgumentException("备份中的聊天消息结构均已损坏，已拒绝导入")
            }
            val mutableWarnings = warnings.toMutableList()

            val rawCampObj = root["campaign"] as? JsonObject
            val camp: BookCampaign? = if (rawCampObj != null) {
                val cVer = runCatching { rawCampObj["version"]?.jsonPrimitive?.intOrNull }.getOrNull()
                when (cVer) {
                    2 -> backup.campaign?.let { sanitizeBookCampaign(it) }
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
            } else null

            return Triple(cleanState, camp, mutableWarnings)
        }

        fun sanitizeWordState(ws: WordState): WordState {
            val cleanBox = ws.box.coerceIn(0, SrsEngine.INTERVALS.lastIndex)
            val cleanS = ws.s?.takeIf { it.isFinite() && it > 0.0 }?.coerceIn(0.5, 240.0)
            val cleanD = ws.d?.takeIf { it.isFinite() }?.coerceIn(1.0, 10.0)
            return WordState(
                box = cleanBox,
                due = ws.due.coerceAtLeast(0L),
                seen = ws.seen.coerceAtLeast(0),
                wrong = ws.wrong.coerceAtLeast(0),
                s = cleanS,
                d = cleanD,
                lapses = ws.lapses?.coerceAtLeast(0),
                last = ws.last?.coerceAtLeast(0L),
            )
        }

        fun sanitizeChatSession(session: ChatSession): ChatSession {
            val usedIds = mutableSetOf<String>()
            val cleanMsgs = mutableListOf<ChatMsg>()
            session.msgs.forEachIndexed { idx, msg ->
                val w = msg.w.trim()
                val opts = msg.opts.map { it.trim() }.filter { it.isNotEmpty() }
                if (w.isEmpty() || opts.size < 2) return@forEachIndexed
                val baseId = msg.id.trim().ifEmpty { "msg_${idx}_$w" }
                var uniqueId = baseId
                var suffix = 1
                while (!usedIds.add(uniqueId)) {
                    uniqueId = "${baseId}_$suffix"
                    suffix++
                }
                val cleanCorrect = msg.correct.coerceIn(0, opts.lastIndex)
                val cleanPicked = msg.picked?.takeIf { it in opts.indices }
                cleanMsgs.add(
                    msg.copy(
                        id = uniqueId,
                        w = w,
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
            val cleanWords = st.words
                .filterKeys { it.isNotBlank() }
                .mapValues { (_, v) -> sanitizeWordState(v) }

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
                .distinctBy { it.id.ifBlank { "${it.name}:${it.date}" } }
                .take(50)

            val cleanReads = st.reads
                .filterKeys { it.isNotBlank() }
                .mapValues { (_, v) -> v.coerceAtLeast(0) }

            val cleanTasks = st.tasks.filterKeys { ISO_DAY_RE.matches(it) }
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
                if (w.isEmpty() || w.length > 80 || ts < 0L || rating !in 0..3 || !intervalDays.isFinite() || intervalDays < 0.0) {
                    return@mapNotNull null
                }
                val safeDays = (kotlin.math.round(intervalDays * 10.0) / 10.0).coerceIn(0.0, 3650.0)
                JsonArray(listOf(JsonPrimitive(w), JsonPrimitive(ts), JsonPrimitive(rating), JsonPrimitive(safeDays)))
            }.let { list -> if (list.size > 5_000) list.takeLast(5_000) else list }

            val cleanQueue = st.gameQueue
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .takeLast(200)

            val cleaned = AppState(
                v = 1,
                words = cleanWords,
                chat = cleanChat,
                storySeen = st.storySeen.coerceAtLeast(0),
                storySceneId = st.storySceneId,
                bookChats = cleanBookChats,
                gameQueue = cleanQueue,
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
                story = st.story,
                prefs = st.prefs,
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
            for (row in raw) {
                if (row.size != 3) continue
                val id = row[0].content.trim()
                if (id.isEmpty()) continue
                val n1 = row[1].longOrNull ?: continue
                val n2 = row[2].longOrNull ?: continue
                if (n2 >= 1_000_000_000_000L && (n1 == 0L || n1 == 1L)) {
                    val prev = agg[id] ?: (0L to 0L)
                    agg[id] = (prev.first + 1L) to (prev.second + n1)
                } else {
                    if (n1 < 1L || n2 < 0L || n2 > n1) continue
                    val prev = agg[id]
                    if (prev == null) agg[id] = n1 to n2
                    else agg[id] = (prev.first + n1) to (prev.second + n2)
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
                    val sent = item.sentence.trim().replace(Regex("\\s+"), " ").take(280)
                    val srcId = item.sourceId.trim().take(120)
                    if (sent.length < 4 || srcId.isEmpty()) continue
                    val srcType = when (item.sourceType) {
                        "read", "feed", "story" -> item.sourceType
                        else -> "read"
                    }
                    bucket.add(
                        SavedWordContext(
                            sentence = sent,
                            surface = item.surface?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                            sourceType = srcType,
                            sourceId = srcId,
                            sourceTitle = item.sourceTitle?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                            addedAt = item.addedAt.coerceAtLeast(0L),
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

        fun mergeNativePrefsIntoWebJson(existing: JsonElement?, np: NativePrefs): JsonObject {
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
            base["readerFontSize"] = JsonPrimitive(np.readerFontSize)
            base["readerLineScale"] = JsonPrimitive(np.readerLineScale)
            // 同步写入 Web 标准 prefs 键名，保障 Android → Web 备份还原偏好互通
            base["readerPrefs"] = JsonObject(
                mapOf(
                    "size" to JsonPrimitive(np.readerFontSize.coerceIn(15, 24)),
                    "leading" to JsonPrimitive(np.readerLineScale.coerceIn(1.4f, 2.2f)),
                ),
            )
            base["galSprite"] = JsonPrimitive(!np.galHideSprite)
            base["galAnimeSprite"] = JsonPrimitive(!np.galAnimeHideSprite)
            base["galAnimeCast"] = JsonPrimitive(np.galAnimeCastMode)
            if (np.arcadeBest.isNotEmpty()) {
                base["arcadeBest"] = JsonObject(np.arcadeBest.mapValues { (_, v) -> JsonPrimitive(v) })
            }
            return JsonObject(base)
        }

        fun applyWebPrefsToNative(webPrefs: JsonElement?, current: NativePrefs): NativePrefs {
            val obj = webPrefs as? JsonObject ?: return current
            val bestMap = (obj["arcadeBest"] as? JsonObject)?.mapNotNull { (k, v) ->
                val score = runCatching { v.jsonPrimitive.intOrNull }.getOrNull()
                if (score != null && score >= 0) k to score else null
            }?.toMap()
            val readerPrefsObj = obj["readerPrefs"] as? JsonObject
            val webFontSize = runCatching { readerPrefsObj?.get("size")?.jsonPrimitive?.intOrNull }.getOrNull()
            val webLineScale = runCatching { readerPrefsObj?.get("leading")?.jsonPrimitive?.floatOrNull }.getOrNull()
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
                galPinnedOutfit = runCatching { obj["galOutfit"]?.jsonPrimitive?.content }.getOrNull()
                    ?.takeIf { it.isNotBlank() } ?: current.galPinnedOutfit,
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
                    ?.coerceIn(1.4f, 2.0f) ?: current.readerLineScale,
                arcadeBest = if (bestMap != null) current.arcadeBest + bestMap else current.arcadeBest,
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
