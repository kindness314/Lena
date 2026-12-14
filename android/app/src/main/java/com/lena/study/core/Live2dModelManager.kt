package com.lena.study.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes
import java.util.UUID
import java.util.zip.ZipInputStream

enum class Live2dWeatherKind {
    NONE,
    RAIN,
    MIST,
    DUST,
    DUSK,
}

@Serializable
data class Live2dModelEntry(
    val id: String,
    val name: String,
    val modelJsonRelPath: String,
    val targetRole: String = "lena", // "lena" | "all"
    val hasMoc3: Boolean = true,
    val diskBytes: Long = 0L,
)

@Serializable
private data class Live2dCatalogMeta(
    val activeModelId: String? = null,
    val models: List<Live2dModelEntry> = emptyList(),
)

private sealed interface FileCheckResult<out T> {
    data object Missing : FileCheckResult<Nothing>
    data class Valid<T>(val value: T) : FileCheckResult<T>
    data object Corrupt : FileCheckResult<Nothing>
    data object IoError : FileCheckResult<Nothing>
}

private sealed interface FileStatResult {
    data object Missing : FileStatResult
    data class Regular(val size: Long) : FileStatResult
    data object IoError : FileStatResult
}

object Live2dSceneClassifier {
    /**
     * 按纯无人物二次元底图文件名自动匹配 Galgame 实时场景天气/光影粒子层：
     * - RAIN：雨夜南埠站、大雨街巷、雨夜玄关；
     * - MIST：晨雾渔港、阴天围墙长街、车站广场、船舱走道；
     * - DUST：教室、走廊、美术室、档案馆、调度室、温馨餐桌、礼堂、会议室、听证室、诊所、库房；
     * - DUSK：晚霞盐滩、落日船舷、红栏杆桥、临水木栈道、树影河道、咖啡馆、商铺街、校园操场、日间玄关。
     */
    fun classifyWeather(backdropFile: String): Live2dWeatherKind {
        val name = backdropFile.substringAfterLast('/').lowercase()
        return when {
            name.contains("rain") || name == "bg_letters_entry_night.webp" || name == "night.webp" ->
                Live2dWeatherKind.RAIN
            name.contains("harbor_mist") || name.contains("upper-road") || name == "station.webp" || name.contains("ship-corridor") ->
                Live2dWeatherKind.MIST
            name.contains("coast-dusk") || name.contains("ship-sunset") || name == "bridge.webp" ||
                name.contains("lake-park") || name.contains("bell-river") || name.contains("cafe") ||
                name.contains("shop") || name.contains("riverside") || name.contains("school-yard") ||
                name.contains("moon-school") || name == "bg_letters_entry_day.webp" || name == "day.webp" ->
                Live2dWeatherKind.DUSK
            name.isNotBlank() ->
                Live2dWeatherKind.DUST
            else ->
                Live2dWeatherKind.NONE
        }
    }
}

/**
 * Live2D Pro 官方 Cubism `.moc3` 模型包管理器（Core B）：
 * - 合规与安全设计：
 *   1. 公开仓库不夹带 Live2D 闭源二进制 `live2dcubismcore.min.js`，需通过独立入口 `importCubismCoreJs` 显式导入；
 *   2. 模型 `.zip` 严禁自动提取/覆盖任何可执行 `.js` 文件，且仅允许安全模型资产后缀；
 *   3. 严格计数全部 ZIP 条目（含被忽略条目）防 ZIP 炸弹、严格 canonical path 防 Zip-Slip、并发目录锁保护持久化一致性。
 */
class Live2dModelManager internal constructor(private val rootDir: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, "live2d_pro"))

    private val modelsDir = File(rootDir, "models")
    private val coreFile = File(rootDir, "core/live2dcubismcore.min.js")
    private val metaFile = File(rootDir, "catalog.json")
    private val catalogLock = Any()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _models = MutableStateFlow<List<Live2dModelEntry>>(emptyList())
    val models: StateFlow<List<Live2dModelEntry>> = _models.asStateFlow()

    private val _activeModelId = MutableStateFlow<String?>(null)
    val activeModelId: StateFlow<String?> = _activeModelId.asStateFlow()

    private val _hasCubismCore = MutableStateFlow(false)
    val hasCubismCore: StateFlow<Boolean> = _hasCubismCore.asStateFlow()

    private val _coreRevision = MutableStateFlow(0)
    val coreRevision: StateFlow<Int> = _coreRevision.asStateFlow()

    // 若磁盘恢复曾失败，禁止任何后续写操作删除唯一有效的 .bak 备份
    private var coreRecoveryBlocked = false
    private var catalogRecoveryBlocked = false

    init {
        refreshFromDisk()
    }

    fun refreshFromDisk() {
        synchronized(catalogLock) {
            // 1) Core JS 恢复与校验（严格区分 Missing / Corrupt / IoError，瞬时 I/O 异常绝不拿旧 .bak 覆盖主文件）
            refreshCoreLocked()
            // 2) Catalog 索引加载与恢复（单一事实源）
            refreshCatalogLocked()
        }
    }

    private fun refreshCoreLocked() {
        val coreBak = File(coreFile.parentFile, "${coreFile.name}.bak")
        val primary = checkCoreFile(coreFile)
        val bak = checkCoreFile(coreBak)
        when {
            primary is FileCheckResult.IoError || bak is FileCheckResult.IoError -> {
                // 任一侧瞬时不可读：保留主文件与备份，进入写保护，待可读后再判定
                coreRecoveryBlocked = true
            }
            primary is FileCheckResult.Valid -> {
                if (coreBak.exists()) coreBak.delete()
                coreRecoveryBlocked = false
                _hasCubismCore.value = true
            }
            bak is FileCheckResult.Valid -> {
                val promoted = promoteValidatedBackup(coreBak, coreFile) { f -> checkCoreFile(f) is FileCheckResult.Valid }
                coreRecoveryBlocked = !promoted
                _hasCubismCore.value = true
            }
            else -> {
                // 主文件与备份均为缺失或已确认损坏（无任何有效/IoError 备份）：标记未就绪并允许用户重新导入合法 Core 自愈
                coreRecoveryBlocked = false
                _hasCubismCore.value = false
            }
        }
    }

    private fun refreshCatalogLocked() {
        val metaBak = File(metaFile.parentFile, "${metaFile.name}.bak")
        val primary = readCatalogStrict(metaFile)
        val bak = readCatalogStrict(metaBak)

        val resolvedMeta: Live2dCatalogMeta? = when {
            primary is FileCheckResult.IoError || bak is FileCheckResult.IoError -> {
                // 主索引或备份任一侧发生瞬时 I/O 异常：绝不删除、提升或覆盖任一文件，进入写保护
                catalogRecoveryBlocked = true
                null
            }
            primary is FileCheckResult.Valid -> {
                if (metaBak.exists()) metaBak.delete()
                catalogRecoveryBlocked = false
                primary.value
            }
            (primary is FileCheckResult.Missing || primary is FileCheckResult.Corrupt) && bak is FileCheckResult.Valid -> {
                // 仅当主索引确认缺失或结构损坏、且备份有效时，才将已解析的唯一有效 metaBak 提升为 metaFile
                val promoted = promoteValidatedBackup(metaBak, metaFile) { f -> readCatalogStrict(f) is FileCheckResult.Valid }
                catalogRecoveryBlocked = !promoted
                bak.value
            }
            primary is FileCheckResult.Missing && bak is FileCheckResult.Missing -> {
                catalogRecoveryBlocked = false
                Live2dCatalogMeta()
            }
            else -> {
                // 磁盘上存在已损坏索引且无有效备份：保留现有内存状态并阻断写覆盖
                catalogRecoveryBlocked = true
                null
            }
        }

        if (resolvedMeta != null) {
            var assetIoError = false
            val valid = resolvedMeta.models.filter { entry ->
                val dir = modelDir(entry.id)
                when (statRegularFile(File(dir, entry.modelJsonRelPath))) {
                    is FileStatResult.Regular -> true
                    FileStatResult.Missing -> false
                    FileStatResult.IoError -> {
                        // 元数据访问不确定：保留条目并置写保护，严禁将不完整列表写回磁盘
                        assetIoError = true
                        true
                    }
                }
            }
            if (assetIoError) catalogRecoveryBlocked = true
            val active = resolvedMeta.activeModelId?.takeIf { id -> valid.any { it.id == id } }
            _models.value = valid
            _activeModelId.value = active
        }
    }

    /**
     * 任何目录变更前调用：若此前因瞬时读取失败处于写保护态，必须先重新从磁盘恢复并加载完整索引到内存后再执行合并变更。
     */
    private fun ensureCatalogReadyForMutationLocked() {
        if (catalogRecoveryBlocked) {
            refreshCatalogLocked()
            check(!catalogRecoveryBlocked) { "模型索引恢复未完成，已保留磁盘备份并拒绝覆盖写入" }
        }
    }

    fun coreJsFile(): File? = synchronized(catalogLock) {
        val coreBak = File(coreFile.parentFile, "${coreFile.name}.bak")
        when {
            checkCoreFile(coreFile) is FileCheckResult.Valid -> coreFile
            coreRecoveryBlocked && checkCoreFile(coreBak) is FileCheckResult.Valid -> coreBak
            else -> null
        }
    }

    fun modelDir(modelId: String): File = File(modelsDir, sanitizeId(modelId))

    fun activeModelForSpeaker(speakerName: String?, castMode: String): Live2dModelEntry? {
        if (!_hasCubismCore.value) return null
        val activeId = _activeModelId.value ?: return null
        val entry = _models.value.firstOrNull { it.id == activeId } ?: return null
        if (entry.targetRole == "all") return entry
        if (castMode == "lena") return entry
        if (castMode != "auto") return null
        val spk = speakerName?.trim().orEmpty()
        return if (spk.isEmpty() || spk.equals("Lena", ignoreCase = true) || spk.equals("Ning", ignoreCase = true)) {
            entry
        } else {
            null
        }
    }

    fun setActiveModel(modelId: String?): Result<Unit> = runCatching {
        synchronized(catalogLock) {
            ensureCatalogReadyForMutationLocked()
            val prevActive = _activeModelId.value
            val validId = modelId?.takeIf { id -> _models.value.any { it.id == id } }
            _activeModelId.value = validId
            try {
                saveMetaLocked()
            } catch (e: Throwable) {
                _activeModelId.value = prevActive
                throw e
            }
        }
    }

    fun updateTargetRole(modelId: String, targetRole: String): Result<Unit> = runCatching {
        synchronized(catalogLock) {
            ensureCatalogReadyForMutationLocked()
            val prevModels = _models.value
            val normalized = if (targetRole == "all") "all" else "lena"
            _models.value = prevModels.map { if (it.id == modelId) it.copy(targetRole = normalized) else it }
            try {
                saveMetaLocked()
            } catch (e: Throwable) {
                _models.value = prevModels
                throw e
            }
        }
    }

    fun deleteModel(modelId: String): Result<Unit> = runCatching {
        synchronized(catalogLock) {
            ensureCatalogReadyForMutationLocked()
            val prevModels = _models.value
            val prevActive = _activeModelId.value
            val nextModels = prevModels.filterNot { it.id == modelId }
            val nextActive = if (prevActive == modelId) nextModels.firstOrNull()?.id else prevActive
            _models.value = nextModels
            _activeModelId.value = nextActive
            try {
                saveMetaLocked()
            } catch (e: Throwable) {
                _models.value = prevModels
                _activeModelId.value = prevActive
                throw e
            }
            val dir = modelDir(modelId)
            if (dir.exists()) {
                val deleted = dir.deleteRecursively()
                check(deleted || !dir.exists()) { "模型目录删除未完全清理，将在下次重启忽略" }
            }
        }
    }

    fun importCubismCoreJs(input: InputStream): Result<Unit> = runCatching {
        val bytes = readWithLimit(input, MAX_CORE_JS_BYTES, "live2dcubismcore.min.js 超过 3 MB 上限")
        require(bytes.size >= MIN_CORE_JS_BYTES) {
            "文件体积过小（需 >= ${MIN_CORE_JS_BYTES / 1024} KB），请选择官方 Live2D Cubism SDK for Web 中的 live2dcubismcore.min.js"
        }
        val fullText = bytes.decodeToString()
        require(
            fullText.contains("Live2DCubismCore") &&
                (fullText.contains("csmGetVersion") || fullText.contains("fromArrayBuffer")),
        ) {
            "所选文件不是有效的官方 Live2D Cubism Core 脚本"
        }
        synchronized(catalogLock) {
            if (coreRecoveryBlocked) {
                refreshCoreLocked()
                check(!coreRecoveryBlocked) { "Cubism Core 备份恢复未完成，已保留有效备份并拒绝覆盖" }
            }
            coreFile.parentFile?.mkdirs()
            val tmp = File(coreFile.parentFile, "core_${UUID.randomUUID().toString().take(8)}.tmp")
            try {
                FileOutputStream(tmp).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                    fos.fd.sync()
                }
            } catch (e: Throwable) {
                runCatching { if (tmp.exists()) tmp.delete() }
                throw e
            }
            atomicReplaceFile(tmp, coreFile) { f -> checkCoreFile(f) }
            _hasCubismCore.value = true
            _coreRevision.value = _coreRevision.value + 1
        }
    }

    fun importModelZip(input: InputStream, displayName: String, targetRole: String = "lena"): Result<Live2dModelEntry> = runCatching {
        val cleanName = displayName
            .removeSuffix(".zip")
            .removeSuffix(".ZIP")
            .trim()
            .ifBlank { "Live2D 模型" }
            .take(36)
        val uniqueSuffix = UUID.randomUUID().toString().replace("-", "").take(12)
        val modelId = "m_${uniqueSuffix}_${sanitizeId(cleanName).take(16)}"
        val staging = File(modelsDir, "$modelId.staging")
        val target = modelDir(modelId)
        staging.deleteRecursively()
        staging.mkdirs()

        var totalBytes = 0L
        var rawEntryCount = 0
        var modelJsonRel: String? = null
        var foundMoc3 = false

        try {
            val canonicalRoot = staging.canonicalFile
            ZipInputStream(input.buffered()).use { zis ->
                val buf = ByteArray(16_384)
                fun drainEntry(out: FileOutputStream?) {
                    while (true) {
                        val read = zis.read(buf)
                        if (read <= 0) break
                        totalBytes += read
                        require(totalBytes <= MAX_MODEL_ZIP_BYTES) {
                            "Live2D 模型包解压超过 80 MB 上限"
                        }
                        out?.write(buf, 0, read)
                    }
                }

                while (true) {
                    val ze = zis.nextEntry ?: break
                    // 所有条目（含隐藏/被忽略项与目录项）均计入条数和解压字节预算，彻底堵死 ZIP 炸弹绕过
                    rawEntryCount++
                    require(rawEntryCount <= MAX_ZIP_ENTRIES) { "模型包条目超过 $MAX_ZIP_ENTRIES 上限" }

                    val rawName = ze.name.replace('\\', '/').trimStart('/')
                    if (rawName.isBlank() || rawName.startsWith("__MACOSX/") || rawName.endsWith("/.DS_Store")) {
                        drainEntry(null)
                        zis.closeEntry()
                        continue
                    }

                    val outFile = File(canonicalRoot, rawName).canonicalFile
                    require(outFile.path.startsWith(canonicalRoot.path + File.separator)) {
                        "检测到非法压缩包路径：$rawName"
                    }
                    if (ze.isDirectory) {
                        drainEntry(null)
                        outFile.mkdirs()
                    } else {
                        val lower = rawName.lowercase()
                        // 安全白名单：模型包严禁解压任何可执行脚本（.js/.html/.htm/.mjs），杜绝覆盖 Cubism Core
                        val allowed = ALLOWED_MODEL_EXTS.any { lower.endsWith(it) }
                        if (!allowed) {
                            drainEntry(null)
                            zis.closeEntry()
                            continue
                        }

                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos ->
                            drainEntry(fos)
                        }
                        if (lower.endsWith(".model3.json") && modelJsonRel == null) {
                            modelJsonRel = rawName
                        } else if (lower.endsWith(".moc3")) {
                            foundMoc3 = true
                        }
                    }
                    zis.closeEntry()
                }
            }

            val finalModelJson = requireNotNull(modelJsonRel) {
                "压缩包中未找到 .model3.json，请导入标准 Live2D Cubism 4/5 模型包"
            }
            require(foundMoc3) { "压缩包中未找到 .moc3 骨骼文件" }

            val entry = Live2dModelEntry(
                id = modelId,
                name = cleanName,
                modelJsonRelPath = finalModelJson,
                targetRole = if (targetRole == "all") "all" else "lena",
                hasMoc3 = true,
                diskBytes = totalBytes,
            )

            synchronized(catalogLock) {
                ensureCatalogReadyForMutationLocked()
                check(!target.exists()) { "模型目录冲突，请重试导入" }
                target.parentFile?.mkdirs()
                if (!staging.renameTo(target)) {
                    staging.copyRecursively(target, overwrite = false)
                    staging.deleteRecursively()
                }
                val prevModels = _models.value
                val prevActive = _activeModelId.value
                _models.value = prevModels + entry
                _activeModelId.value = entry.id
                try {
                    saveMetaLocked()
                } catch (writeErr: Throwable) {
                    _models.value = prevModels
                    _activeModelId.value = prevActive
                    target.deleteRecursively()
                    throw writeErr
                }
            }
            entry
        } catch (t: Throwable) {
            staging.deleteRecursively()
            throw t
        }
    }

    private fun saveMetaLocked() {
        check(!catalogRecoveryBlocked) { "模型索引尚未完成恢复，已拒绝写入覆盖" }
        rootDir.mkdirs()
        val payload = json.encodeToString(
            Live2dCatalogMeta(
                activeModelId = _activeModelId.value,
                models = _models.value,
            ),
        )
        val tmp = File(rootDir, "catalog_${UUID.randomUUID().toString().take(8)}.tmp")
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(payload.toByteArray(Charsets.UTF_8))
                fos.flush()
                fos.fd.sync()
            }
        } catch (e: Throwable) {
            runCatching { if (tmp.exists()) tmp.delete() }
            throw e
        }
        atomicReplaceFile(tmp, metaFile) { f -> readCatalogStrict(f) }
    }

    /**
     * 通过 NIO `Files.readAttributes` 精确区分 `NoSuchFileException`（真正不存在）与其他元数据/权限 I/O 异常，
     * 避免 `File.exists() == false` 或 `File.length() == 0` 将瞬时访问失败误判为缺失或损坏。
     */
    private fun statRegularFile(file: File): FileStatResult = try {
        val attrs = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
        if (!attrs.isRegularFile) FileStatResult.IoError else FileStatResult.Regular(attrs.size())
    } catch (_: NoSuchFileException) {
        FileStatResult.Missing
    } catch (_: Exception) {
        FileStatResult.IoError
    }

    /**
     * 严格读取并区分目录 JSON 状态：
     * - Missing：内核明确返回 NoSuchFileException；
     * - IoError：元数据访问、文件读取或非序列化异常，严禁用旧备份覆盖；
     * - Corrupt：读取成功且明确为 JSON 语法/结构/反序列化错误（如 `{}`）；
     * - Valid：合法完整目录对象（允许合法空数组 `{"models":[]}`）。
     */
    private fun readCatalogStrict(file: File): FileCheckResult<Live2dCatalogMeta> {
        when (statRegularFile(file)) {
            FileStatResult.Missing -> return FileCheckResult.Missing
            FileStatResult.IoError -> return FileCheckResult.IoError
            is FileStatResult.Regular -> Unit
        }
        val text = try {
            String(Files.readAllBytes(file.toPath()), Charsets.UTF_8)
        } catch (_: NoSuchFileException) {
            return FileCheckResult.Missing
        } catch (_: Exception) {
            return FileCheckResult.IoError
        }
        return try {
            val elem = json.parseToJsonElement(text)
            val obj = elem as? JsonObject ?: return FileCheckResult.Corrupt
            if (obj["models"] !is JsonArray) return FileCheckResult.Corrupt
            FileCheckResult.Valid(json.decodeFromJsonElement<Live2dCatalogMeta>(obj))
        } catch (_: SerializationException) {
            FileCheckResult.Corrupt
        } catch (_: IllegalArgumentException) {
            FileCheckResult.Corrupt
        } catch (_: Exception) {
            FileCheckResult.IoError
        }
    }

    private fun checkCoreFile(file: File): FileCheckResult<Unit> {
        val size = when (val st = statRegularFile(file)) {
            FileStatResult.Missing -> return FileCheckResult.Missing
            FileStatResult.IoError -> return FileCheckResult.IoError
            is FileStatResult.Regular -> st.size
        }
        if (size !in MIN_CORE_JS_BYTES..MAX_CORE_JS_BYTES) return FileCheckResult.Corrupt
        val text = try {
            String(Files.readAllBytes(file.toPath()), Charsets.UTF_8)
        } catch (_: NoSuchFileException) {
            return FileCheckResult.Missing
        } catch (_: Exception) {
            return FileCheckResult.IoError
        }
        return if (
            text.contains("Live2DCubismCore") &&
            (text.contains("csmGetVersion") || text.contains("fromArrayBuffer"))
        ) {
            FileCheckResult.Valid(Unit)
        } else {
            FileCheckResult.Corrupt
        }
    }

    /**
     * 同目录原子替换 + 损坏目标安全回滚：
     * 1) `tmp` 与 `dest` 严格位于同一目录并已完成 `fd.sync()`，严禁向正式 `dest` 直接流式覆写；
     * 2) 仅当旧 `dest` 自身有效（或不存在有效 `.bak`）且两侧均非瞬时读取异常时才允许替换；
     * 3) 将旧 `dest` 备份为 `.bak`，再将 `tmp` 原子 rename 为 `dest`（仅在替换成功后才清理 `.bak`）；
     * 4) 任何异常均清理 `.tmp`/`.bak.tmp`/`.restore.tmp` 并按需无条件从 `.bak` 还原。
     */
    private fun atomicReplaceFile(tmp: File, dest: File, checkFile: (File) -> FileCheckResult<*>) {
        val parent = dest.parentFile ?: run {
            runCatching { if (tmp.exists()) tmp.delete() }
            error("目标目录不存在")
        }
        val bak = File(parent, "${dest.name}.bak")
        val bakTmp = File(parent, "${dest.name}.bak.tmp")
        val restoreTmp = File(parent, "${dest.name}.restore.tmp")
        var hasValidBak = false
        try {
            val destState = checkFile(dest)
            val bakState = checkFile(bak)
            check(destState !is FileCheckResult.IoError && bakState !is FileCheckResult.IoError) {
                "主文件或备份瞬时不可读，已拒绝修改 ${dest.name}"
            }
            check(!(destState !is FileCheckResult.Valid && bakState is FileCheckResult.Valid)) {
                "正式文件无效且存在唯一有效备份 ${bak.name}，已拒绝覆盖"
            }
            if (bakState !is FileCheckResult.Missing) check(bak.delete()) { "无法清理过期备份 ${bak.name}" }
            if (destState !is FileCheckResult.Missing) {
                if (dest.renameTo(bak)) {
                    hasValidBak = true
                } else {
                    FileOutputStream(bakTmp).use { fos ->
                        dest.inputStream().use { ins -> ins.copyTo(fos) }
                        fos.flush()
                        fos.fd.sync()
                    }
                    check(bakTmp.renameTo(bak)) { "无法创建原子备份 ${bak.name}" }
                    hasValidBak = true
                    check(dest.delete()) { "无法移除待替换旧文件 ${dest.name}" }
                }
            }
            check(tmp.renameTo(dest)) { "原子替换 ${dest.name} 失败" }
            if (hasValidBak && bak.exists()) bak.delete()
        } catch (e: Throwable) {
            runCatching { if (tmp.exists()) tmp.delete() }
            runCatching { if (bakTmp.exists()) bakTmp.delete() }
            if (hasValidBak && bak.exists()) {
                // 无论 dest 是否存在或部分写入，均清除并从有效 .bak 恢复
                runCatching { if (dest.exists()) dest.delete() }
                if (!bak.renameTo(dest)) {
                    runCatching {
                        FileOutputStream(restoreTmp).use { fos ->
                            bak.inputStream().use { ins -> ins.copyTo(fos) }
                            fos.flush()
                            fos.fd.sync()
                        }
                        if (restoreTmp.renameTo(dest)) bak.delete()
                    }
                    runCatching { if (restoreTmp.exists()) restoreTmp.delete() }
                }
            }
            throw e
        }
    }

    private fun promoteValidatedBackup(bak: File, dest: File, isValid: (File) -> Boolean): Boolean {
        val parent = dest.parentFile ?: return false
        if (dest.exists() && !dest.delete()) return false
        if (bak.renameTo(dest)) {
            return isValid(dest)
        }
        val restoreTmp = File(parent, "${dest.name}.restore.tmp")
        val restored = runCatching {
            FileOutputStream(restoreTmp).use { fos ->
                bak.inputStream().use { ins -> ins.copyTo(fos) }
                fos.flush()
                fos.fd.sync()
            }
            restoreTmp.renameTo(dest) && isValid(dest)
        }.getOrDefault(false)
        return if (restored) {
            bak.delete()
            true
        } else {
            runCatching { if (restoreTmp.exists()) restoreTmp.delete() }
            false
        }
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "model" }

    private fun readWithLimit(input: InputStream, limit: Int, msg: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16_384)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            require(total <= limit) { msg }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    companion object {
        private const val MAX_MODEL_ZIP_BYTES = 80L * 1024L * 1024L
        private const val MAX_ZIP_ENTRIES = 600
        private const val MIN_CORE_JS_BYTES = 10_000
        private const val MAX_CORE_JS_BYTES = 3 * 1024 * 1024
        private val ALLOWED_MODEL_EXTS = listOf(
            ".model3.json",
            ".moc3",
            ".json",
            ".png",
            ".webp",
            ".jpg",
            ".jpeg",
            ".physics3.json",
            ".motion3.json",
            ".exp3.json",
            ".pose3.json",
            ".cdi3.json",
            ".userdata3.json",
        )
    }
}
