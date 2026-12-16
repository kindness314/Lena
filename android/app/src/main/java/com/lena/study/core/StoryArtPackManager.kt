package com.lena.study.core

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

const val STORY_PACK_RELEASE_BASE =
    "https://github.com/kindness314/Lena/releases/download/story-art-packs"

/** 官方 Release 图包固定 SHA-256 清单（切镜像只换 URL，不放松哈希校验）。 */
val STORY_PACK_OFFICIAL_SHA256: Map<String, String> = mapOf(
    "zk" to "32acccc7979efe586ef0464bdad353f89618804cf5e0c30618bfb75235597302",
    "gk" to "22ae26880b7121517674fb20b75c64870817ab1faae03f61e99c4e96bf597b1b",
    "cet4" to "19b79aaa388e119bce7e663149cc0f72973ef8b2217bacd8f40991aff60469c7",
    "cet6" to "e68a7b4b82b5ee7fbdd601e9527aa7077a9a340a383eb8e4ca7117a2db9cfb37",
    "ielts" to "e4774b3b1ab9620dc6d40122ade6dda331d51774eb35a3fc0e31b0adb3928fc6",
    "toefl" to "d761ddd210f5bfea31b2f53872399d5240814e638a1de84696deb18f6af8bb42",
)

@Serializable
data class StoryPackManifest(
    val book: String = "",
    val version: Int = 1,
    val cgs: List<StoryCgManifestItem> = emptyList(),
)

@Serializable
data class StoryCgManifestItem(
    val id: String,
    val chapterIdx: Int = -1, // -1 表示跨章通用场景/角色图；0..5 表示所属主线章节
    val missionIdx: Int = -1,
    val beatHint: Int = -1, // >= 0 表示强锚定关键节拍；-1 表示按语义动态匹配
    val kind: String = "cg", // "cg" | "scene" | "char"
    val titleZh: String = "",
    val titleEn: String = "",
    val captionZh: String = "",
    val filePath: String = "",
    val unlockHint: String = "",
    val keywords: List<String> = emptyList(),
    val speakers: List<String> = emptyList(),
    val moods: List<String> = emptyList(),
)

sealed class StoryPackInstallState {
    data object NotInstalled : StoryPackInstallState()
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : StoryPackInstallState()
    data class Extracting(val currentFile: String = "") : StoryPackInstallState()
    data class Ready(val imageCount: Int, val diskBytes: Long) : StoryPackInstallState()
    data class Failed(val reason: String) : StoryPackInstallState()
}

/**
 * 按词书可选下载的剧情 CG 与扩充立绘/背景图包管理器。
 * 解压至 filesDir/story_packs/<book>/（已从云备份排除），并自动合并包内 cg_manifest.json。
 */
class StoryArtPackManager(context: Context) {
    private val appContext = context.applicationContext
    private val rootDir = File(appContext.filesDir, "story_packs")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val packFileIndex = ConcurrentHashMap<String, Set<String>>()
    private val packGenerations = ConcurrentHashMap<String, AtomicLong>()
    private val packMutex = Mutex()

    init {
        runCatching {
            if (rootDir.exists() && rootDir.isDirectory) {
                rootDir.listFiles()?.forEach { child ->
                    if (child.isDirectory && (child.name.contains("_staging_") || child.name.contains("_old_"))) {
                        runCatching { child.deleteRecursively() }
                    }
                }
            }
        }
    }

    private fun generationOf(safeKey: String): AtomicLong =
        packGenerations.computeIfAbsent(safeKey) { AtomicLong(0L) }

    companion object {
        private val ALLOWED_IMAGE_EXTS = setOf("webp", "png", "jpg", "jpeg")
        private val VALID_PACK_KEYS = setOf("zk", "gk", "cet4", "cet6", "ielts", "toefl", "shared")
        private const val MAX_PACK_FILES = 1200
        private const val MAX_SINGLE_FILE_BYTES = 12L * 1024L * 1024L
        private const val MAX_MANIFEST_BYTES = 512L * 1024L
        private const val MAX_MANIFEST_CGS = 200
        private const val MAX_MANIFEST_KEYWORDS = 24
        private const val MAX_MANIFEST_KEYWORD_LEN = 40
        private const val MAX_TOTAL_PACK_BYTES = 128L * 1024L * 1024L

        private fun hasValidImageMagic(file: File): Boolean {
            val head = ByteArray(12)
            val n = runCatching { FileInputStream(file).use { it.read(head) } }.getOrDefault(0)
            if (n < 4) return false
            val b0 = head[0].toInt() and 0xFF
            val b1 = head[1].toInt() and 0xFF
            val b2 = head[2].toInt() and 0xFF
            val b3 = head[3].toInt() and 0xFF
            // PNG: 89 50 4E 47
            if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) return true
            // JPEG: FF D8 FF
            if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) return true
            // WEBP: RIFF....WEBP
            if (n >= 12 && b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
                head[8] == 'W'.code.toByte() && head[9] == 'E'.code.toByte() &&
                head[10] == 'B'.code.toByte() && head[11] == 'P'.code.toByte()
            ) return true
            return false
        }
    }

    private fun normalizedPackKeyOrNull(book: String): String? {
        val key = book.trim().lowercase().let { if (it == "cet6_full") "cet6" else it }
        return if (key in VALID_PACK_KEYS) key else null
    }

    private fun requireValidPackKey(book: String): String =
        normalizedPackKeyOrNull(book) ?: throw IllegalArgumentException("不支持的词书图包标识：$book")

    fun packUrlForBook(book: String): String = "$STORY_PACK_RELEASE_BASE/lena-story-pack-${requireValidPackKey(book)}.zip"

    private fun bookDirForSafeKey(safeKey: String): File = File(rootDir, safeKey)

    private fun getOrBuildPackIndex(safeKey: String): Set<String> {
        packFileIndex[safeKey]?.let { return it }
        val genBefore = generationOf(safeKey).get()
        val dir = bookDirForSafeKey(safeKey)
        if (!dir.exists() || !dir.isDirectory) {
            if (generationOf(safeKey).get() == genBefore) {
                packFileIndex[safeKey] = emptySet()
            }
            return emptySet()
        }
        val built = runCatching {
            val canonRoot = dir.canonicalFile
            val rootPrefix = canonRoot.path + File.separator
            dir.walkTopDown()
                .filter { it.isFile }
                .mapNotNull { f ->
                    val cp = f.canonicalPath
                    if (!cp.startsWith(rootPrefix)) return@mapNotNull null
                    cp.substring(rootPrefix.length).replace('\\', '/')
                }
                .toHashSet()
        }.getOrDefault(emptySet())
        if (generationOf(safeKey).get() == genBefore) {
            packFileIndex[safeKey] = built
        }
        return built
    }

    /**
     * 优先从已下载的本地图包解析图片文件；未命中时无缝回退到 APK 内置 assets/art/story/。
     * 通过内存索引表避免 Compose 帧渲染在主线程频繁触发 canonicalFile / exists 系统调用。
     */
    fun resolveStoryArtModel(book: String, relativePath: String): Any {
        val clean = relativePath.replace('\\', '/').trimStart('/')
        if (clean.isEmpty() || clean.contains("..") || clean.any { it.code < 0x20 }) {
            return "file:///android_asset/art/story/lena-avatar.webp"
        }
        val safeKey = normalizedPackKeyOrNull(book)
        if (safeKey != null && clean in getOrBuildPackIndex(safeKey)) {
            return File(bookDirForSafeKey(safeKey), clean)
        }
        if (clean in getOrBuildPackIndex("shared")) {
            return File(bookDirForSafeKey("shared"), clean)
        }
        return "file:///android_asset/art/story/$clean"
    }

    fun currentPackState(book: String): StoryPackInstallState {
        val safeKey = normalizedPackKeyOrNull(book) ?: return StoryPackInstallState.NotInstalled
        if (!packFileIndex.containsKey("shared")) getOrBuildPackIndex("shared")
        val genBefore = generationOf(safeKey).get()
        val dir = bookDirForSafeKey(safeKey)
        if (!dir.exists()) {
            if (generationOf(safeKey).get() == genBefore) packFileIndex[safeKey] = emptySet()
            return StoryPackInstallState.NotInstalled
        }
        val canonRoot = runCatching { dir.canonicalFile }.getOrNull()
        val rootPrefix = canonRoot?.path?.plus(File.separator)
        val indexed = HashSet<String>()
        val files = dir.walkTopDown().filter { it.isFile }.toList()
        if (rootPrefix != null) {
            for (f in files) {
                val cp = runCatching { f.canonicalPath }.getOrNull() ?: continue
                if (cp.startsWith(rootPrefix)) {
                    indexed.add(cp.substring(rootPrefix.length).replace('\\', '/'))
                }
            }
        }
        if (generationOf(safeKey).get() == genBefore) {
            packFileIndex[safeKey] = indexed
        }
        val images = files.count { it.extension.lowercase() in setOf("webp", "png", "jpg", "jpeg") }
        if (images == 0) return StoryPackInstallState.NotInstalled
        val bytes = files.sumOf { it.length() }
        return StoryPackInstallState.Ready(imageCount = images, diskBytes = bytes)
    }

    fun loadDownloadedManifest(book: String): StoryPackManifest? {
        val safeKey = normalizedPackKeyOrNull(book) ?: return null
        val file = File(bookDirForSafeKey(safeKey), "cg_manifest.json")
        if (!file.exists() || !file.isFile || file.length() > MAX_MANIFEST_BYTES) return null
        return runCatching {
            sanitizeManifest(json.decodeFromString<StoryPackManifest>(file.readText(Charsets.UTF_8)))
        }.getOrNull()
    }

    private fun cleanManifestText(raw: String, maxLen: Int): String =
        raw.filterNot { it.code < 0x20 || it.code == 0x7F }.trim().take(maxLen)

    private fun sanitizeManifest(raw: StoryPackManifest): StoryPackManifest = raw.copy(
        book = cleanManifestText(raw.book, 32),
        cgs = raw.cgs.take(MAX_MANIFEST_CGS).map { item ->
            item.copy(
                id = cleanManifestText(item.id, 64),
                kind = cleanManifestText(item.kind, 16).ifEmpty { "cg" },
                titleZh = cleanManifestText(item.titleZh, 80),
                titleEn = cleanManifestText(item.titleEn, 120),
                captionZh = cleanManifestText(item.captionZh, 200),
                filePath = item.filePath.replace('\\', '/').trimStart('/').filterNot { it.code < 0x20 || it.code == 0x7F }.take(180),
                unlockHint = cleanManifestText(item.unlockHint, 120),
                keywords = item.keywords
                    .map { cleanManifestText(it, MAX_MANIFEST_KEYWORD_LEN) }
                    .filter { it.isNotEmpty() }
                    .take(MAX_MANIFEST_KEYWORDS),
                speakers = item.speakers.map { cleanManifestText(it, 32) }.filter { it.isNotEmpty() }.take(12),
                moods = item.moods.map { cleanManifestText(it, 24) }.filter { it.isNotEmpty() }.take(12),
            )
        },
    )

    suspend fun deletePack(book: String): Boolean = withContext(Dispatchers.IO) {
        val safeKey = normalizedPackKeyOrNull(book) ?: return@withContext false
        packMutex.withLock {
            generationOf(safeKey).incrementAndGet()
            packFileIndex.remove(safeKey)
            val ok = runCatching {
                val dir = bookDirForSafeKey(safeKey)
                if (dir.exists()) dir.deleteRecursively() else true
            }.getOrDefault(false)
            generationOf(safeKey).incrementAndGet()
            packFileIndex.remove(safeKey)
            ok
        }
    }

    suspend fun downloadAndInstallPack(
        book: String,
        customUrl: String,
        onProgress: (StoryPackInstallState) -> Unit,
    ): Result<StoryPackInstallState.Ready> = withContext(Dispatchers.IO) {
        packMutex.withLock {
            val safeKey = normalizedPackKeyOrNull(book)
                ?: return@withLock Result.failure(IllegalArgumentException("不支持的词书图包标识：$book"))
            val expectedSha = STORY_PACK_OFFICIAL_SHA256[safeKey]
                ?: return@withLock Result.failure(
                    IllegalStateException("未找到该词书的官方 SHA-256 校验清单（$safeKey），已中止下载。"),
                )
            val tmpZip = File(appContext.cacheDir, "story_pack_${safeKey}_${UUID.randomUUID()}.zip.tmp")
            try {
                runCatching {
                    val cleanUrl = customUrl.trim().ifEmpty { packUrlForBook(safeKey) }
                    onProgress(StoryPackInstallState.Downloading(0L, 0L))
                    var currentUrl = cleanUrl
                    var hops = 0
                    val activeConnRef = AtomicReference<HttpURLConnection?>(null)
                    val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                        if (cause != null) runCatching { activeConnRef.get()?.disconnect() }
                    }
                    try {
                        while (true) {
                            coroutineContext.ensureActive()
                            activeConnRef.getAndSet(null)?.disconnect()
                            val c = openPinnedPublicHttpsConnection(
                                rawUrl = currentUrl,
                                label = "图包下载地址",
                                connectTimeoutMs = 20_000,
                                readTimeoutMs = 45_000,
                                userAgent = "LenaStudy/2.7 (Android)",
                            )
                            activeConnRef.set(c)
                            val code = c.responseCode
                            if (code in 300..399) {
                                val loc = c.getHeaderField("Location") ?: error("重定向缺少目标地址")
                                if (++hops > 6) error("重定向次数过多")
                                currentUrl = URL(URL(currentUrl), loc).toString()
                                continue
                            }
                            if (code == 404) {
                                error("该词书的扩展图包暂未上架远程 Release（HTTP 404），可先体验内置 CG 或通过本机 .zip 导入")
                            }
                            if (code !in 200..299) {
                                error("图包下载失败（HTTP $code），可切换镜像地址或导入本机 .zip")
                            }
                            break
                        }
                        val activeConn = activeConnRef.get()!!
                        val total = activeConn.contentLengthLong.coerceAtLeast(0L)
                        if (total > MAX_TOTAL_PACK_BYTES) {
                            error("图包体积超过 128 MB 安全上限，已中止下载")
                        }
                        var downloaded = 0L
                        var lastEmit = 0L
                        val sha256 = MessageDigest.getInstance("SHA-256")
                        FileOutputStream(tmpZip).use { fos ->
                            activeConn.inputStream.use { ins ->
                                val buf = ByteArray(32 * 1024)
                                while (true) {
                                    coroutineContext.ensureActive()
                                    val n = ins.read(buf)
                                    if (n <= 0) break
                                    downloaded += n
                                    if (downloaded > MAX_TOTAL_PACK_BYTES) {
                                        error("图包体积超过 128 MB 安全上限，已中止下载")
                                    }
                                    fos.write(buf, 0, n)
                                    sha256.update(buf, 0, n)
                                    val now = System.currentTimeMillis()
                                    if (now - lastEmit >= 200L) {
                                        lastEmit = now
                                        onProgress(StoryPackInstallState.Downloading(downloaded, total))
                                    }
                                }
                            }
                            fos.flush()
                        }
                        val actualHex = sha256.digest().joinToString("") { "%02x".format(it) }
                        if (!actualHex.equals(expectedSha, ignoreCase = true)) {
                            error("图包 SHA-256 校验失败，已中止安装（文件可能损坏或镜像内容不一致）。")
                        }
                    } finally {
                        cancelHandle?.dispose()
                        runCatching { activeConnRef.getAndSet(null)?.disconnect() }
                    }

                    FileInputStream(tmpZip).use { fis ->
                        extractZipAtomic(book, fis, onProgress)
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                }
            } finally {
                runCatching { tmpZip.delete() }
            }
        }
    }

    suspend fun installFromZipStream(
        book: String,
        inputStream: InputStream,
        onProgress: (StoryPackInstallState) -> Unit,
    ): Result<StoryPackInstallState.Ready> = withContext(Dispatchers.IO) {
        packMutex.withLock {
            val safeKey = normalizedPackKeyOrNull(book)
                ?: return@withLock Result.failure(IllegalArgumentException("不支持的词书图包标识：$book"))
            val expectedSha = STORY_PACK_OFFICIAL_SHA256[safeKey]
                ?: return@withLock Result.failure(
                    IllegalStateException("未找到该词书的官方 SHA-256 校验清单（$safeKey），已中止导入。"),
                )
            val localTmp = File(appContext.cacheDir, "story_pack_local_${safeKey}_${UUID.randomUUID()}.zip.tmp")
            try {
                runCatching {
                    onProgress(StoryPackInstallState.Extracting("正在校验官方图包 SHA-256…"))
                    val sha256 = MessageDigest.getInstance("SHA-256")
                    var copied = 0L
                    FileOutputStream(localTmp).use { fos ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = inputStream.read(buf)
                            if (n <= 0) break
                            copied += n
                            if (copied > MAX_TOTAL_PACK_BYTES) {
                                error("所选图包体积超过 128 MB 安全上限，已中止导入")
                            }
                            fos.write(buf, 0, n)
                            sha256.update(buf, 0, n)
                        }
                        fos.flush()
                    }
                    val actualHex = sha256.digest().joinToString("") { "%02x".format(it) }
                    if (!actualHex.equals(expectedSha, ignoreCase = true)) {
                        error("所选图包未通过官方 SHA-256 校验（文件可能损坏、归属词书不对或已被篡改），已拒绝导入。")
                    }
                    FileInputStream(localTmp).use { fis ->
                        extractZipAtomic(safeKey, fis, onProgress)
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                }
            } finally {
                runCatching { localTmp.delete() }
            }
        }
    }

    private suspend fun extractZipAtomic(
        book: String,
        rawStream: InputStream,
        onProgress: (StoryPackInstallState) -> Unit,
    ): StoryPackInstallState.Ready {
        val safeKey = requireValidPackKey(book)
        val staging = File(rootDir, "${safeKey}_staging_${UUID.randomUUID()}")
        staging.mkdirs()
        try {
            val canonicalStaging = staging.canonicalFile
            var extractedImages = 0
            var totalFiles = 0
            var totalBytes = 0L

            onProgress(StoryPackInstallState.Extracting("正在解析图包…"))
            val boundedRaw = BoundedInputStream(
                BufferedInputStream(rawStream, 64 * 1024),
                MAX_TOTAL_PACK_BYTES,
                "图包压缩流超过 128 MB 安全上限，已中止安装",
            )
            ZipInputStream(boundedRaw).use { zis ->
                val buf = ByteArray(32 * 1024)
                suspend fun drainEntry(out: FileOutputStream?, singleLimit: Long) {
                    var fileBytes = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = zis.read(buf)
                        if (n <= 0) break
                        fileBytes += n
                        if (out != null && fileBytes > singleLimit) error("单个文件体积超过上限，已中断解压")
                        totalBytes += n
                        if (totalBytes > MAX_TOTAL_PACK_BYTES) {
                            error("图包解压总体积超过 128 MB 安全上限，已中止安装")
                        }
                        out?.write(buf, 0, n)
                    }
                }
                while (true) {
                    coroutineContext.ensureActive()
                    val entry = zis.nextEntry ?: break
                    // 所有条目（含目录与被忽略条目）均计入条目数与解压总字节预算，杜绝 ZIP 炸弹绕过
                    if (++totalFiles > MAX_PACK_FILES) error("图包内条目数超过上限（$MAX_PACK_FILES）")
                    if (entry.isDirectory) {
                        drainEntry(null, MAX_SINGLE_FILE_BYTES)
                        zis.closeEntry()
                        continue
                    }
                    val norm = entry.name.replace('\\', '/').trimStart('/')
                    if (norm.isEmpty() || norm.contains("..") || norm.startsWith("__MACOSX/")) {
                        drainEntry(null, MAX_SINGLE_FILE_BYTES)
                        zis.closeEntry()
                        continue
                    }
                    val ext = norm.substringAfterLast('.', "").lowercase()
                    val isRootManifest = norm == "cg_manifest.json"
                    if (!isRootManifest && ext !in ALLOWED_IMAGE_EXTS) {
                        drainEntry(null, MAX_SINGLE_FILE_BYTES)
                        zis.closeEntry()
                        continue
                    }

                    val target = File(staging, norm).canonicalFile
                    if (!target.path.startsWith(canonicalStaging.path + File.separator)) {
                        error("检测到非法路径条目：$norm")
                    }
                    target.parentFile?.mkdirs()
                    onProgress(StoryPackInstallState.Extracting("正在解压 ${target.name} …"))
                    val singleLimit = if (isRootManifest) MAX_MANIFEST_BYTES else MAX_SINGLE_FILE_BYTES
                    FileOutputStream(target).use { fos ->
                        drainEntry(fos, singleLimit)
                        fos.flush()
                    }
                    if (!isRootManifest) {
                        if (!hasValidImageMagic(target)) {
                            error("图包包含无效图片文件（魔数校验未通过）：${target.name}")
                        }
                        extractedImages++
                    }
                    zis.closeEntry()
                }
            }
            if (extractedImages == 0) {
                error("压缩包中未发现有效图片资源（支持 .webp / .png / .jpg）")
            }

            // 替换正式目录前强制校验根目录 cg_manifest.json 完整性、规模与词书归属，防止缺清单/错书/坏包覆盖旧包
            val manifestFile = File(staging, "cg_manifest.json")
            if (!manifestFile.exists() || !manifestFile.isFile) {
                error("图包缺少根目录清单 cg_manifest.json，已中止安装")
            }
            if (manifestFile.length() > MAX_MANIFEST_BYTES) {
                error("图包清单 cg_manifest.json 超过 512 KB 上限，已中止安装")
            }
            val rawParsed = runCatching {
                json.decodeFromString<StoryPackManifest>(manifestFile.readText(Charsets.UTF_8))
            }.getOrElse { error("图包清单 cg_manifest.json 格式损坏，已中止安装") }
            if (rawParsed.cgs.size > MAX_MANIFEST_CGS) {
                error("图包清单条目超过 $MAX_MANIFEST_CGS 上限，已中止安装")
            }
            val parsed = sanitizeManifest(rawParsed)
            val manifestBook = parsed.book.trim().lowercase().let { if (it == "cet6_full") "cet6" else it }
            if (manifestBook.isEmpty()) {
                error("图包清单缺少词书归属标识，已中止安装")
            }
            if (manifestBook != safeKey) {
                val expectedLabel = BOOK_LABELS[safeKey] ?: safeKey
                val actualLabel = BOOK_LABELS[manifestBook] ?: manifestBook
                error("图包归属不匹配：当前词书为「$expectedLabel」，所选图包属于「$actualLabel」")
            }
            val missingCount = parsed.cgs.count { item ->
                val rel = item.filePath.replace('\\', '/').trimStart('/')
                val relExt = rel.substringAfterLast('.', "").lowercase()
                if (rel.isEmpty() || rel.contains("..") || rel.any { it.code < 0x20 } || relExt !in ALLOWED_IMAGE_EXTS) {
                    return@count true
                }
                val f = File(staging, rel).canonicalFile
                !f.path.startsWith(canonicalStaging.path + File.separator) || !f.isFile || f.length() <= 0L
            }
            if (parsed.cgs.isNotEmpty() && missingCount > 0) {
                error("图包清单中有 $missingCount 张图片缺失、非图片格式或为空，已中止安装")
            }

            val dest = bookDirForSafeKey(safeKey)
            val backup = File(rootDir, "${safeKey}_old_${UUID.randomUUID()}")
            val hadExisting = dest.exists()
            generationOf(safeKey).incrementAndGet()
            packFileIndex.remove(safeKey)
            if (hadExisting && !dest.renameTo(backup)) {
                error("无法备份当前图包目录，已保留原图包未覆盖")
            }
            if (!staging.renameTo(dest)) {
                if (hadExisting && backup.exists()) {
                    val restored = backup.renameTo(dest)
                    if (!restored) {
                        error("无法保存新图包且恢复旧图包失败，请重试下载")
                    }
                }
                error("无法保存图包目录，请检查手机剩余空间")
            }
            if (hadExisting) {
                runCatching { if (backup.exists()) backup.deleteRecursively() }
            }
            generationOf(safeKey).incrementAndGet()
            packFileIndex.remove(safeKey)
            getOrBuildPackIndex(safeKey)
            return StoryPackInstallState.Ready(imageCount = extractedImages, diskBytes = totalBytes)
        } catch (err: Throwable) {
            runCatching { staging.deleteRecursively() }
            throw err
        }
    }
}
