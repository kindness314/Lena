package com.lena.study.core

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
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
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlin.coroutines.coroutineContext

const val STORY_PACK_RELEASE_BASE =
    "https://github.com/kindness314/lena-cet6/releases/download/story-art-packs"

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

    companion object {
        private val ALLOWED_EXTS = setOf("webp", "png", "jpg", "jpeg", "json")
        private const val MAX_PACK_FILES = 1200
        private const val MAX_SINGLE_FILE_BYTES = 12L * 1024L * 1024L
    }

    fun packUrlForBook(book: String): String = "$STORY_PACK_RELEASE_BASE/lena-story-pack-${book.lowercase()}.zip"

    private fun bookDir(book: String): File = File(rootDir, book.lowercase())

    /**
     * 优先从已下载的本地图包解析图片文件；未命中时无缝回退到 APK 内置 assets/art/story/。
     */
    fun resolveStoryArtModel(book: String, relativePath: String): Any {
        val clean = relativePath.trimStart('/')
        if (clean.contains("..")) return "file:///android_asset/art/story/$clean"
        val bookFile = File(bookDir(book), clean)
        if (bookFile.exists() && bookFile.isFile) return bookFile
        val sharedFile = File(bookDir("shared"), clean)
        if (sharedFile.exists() && sharedFile.isFile) return sharedFile
        return "file:///android_asset/art/story/$clean"
    }

    fun currentPackState(book: String): StoryPackInstallState {
        val dir = bookDir(book)
        if (!dir.exists()) return StoryPackInstallState.NotInstalled
        val files = dir.walkTopDown().filter { it.isFile }.toList()
        val images = files.count { it.extension.lowercase() in setOf("webp", "png", "jpg", "jpeg") }
        if (images == 0) return StoryPackInstallState.NotInstalled
        val bytes = files.sumOf { it.length() }
        return StoryPackInstallState.Ready(imageCount = images, diskBytes = bytes)
    }

    fun loadDownloadedManifest(book: String): StoryPackManifest? {
        val file = File(bookDir(book), "cg_manifest.json")
        if (!file.exists()) return null
        return runCatching {
            json.decodeFromString<StoryPackManifest>(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    fun deletePack(book: String): Boolean {
        return runCatching {
            val dir = bookDir(book)
            if (dir.exists()) dir.deleteRecursively() else true
        }.getOrDefault(false)
    }

    suspend fun downloadAndInstallPack(
        book: String,
        customUrl: String,
        onProgress: (StoryPackInstallState) -> Unit,
    ): Result<StoryPackInstallState.Ready> = withContext(Dispatchers.IO) {
        val tmpZip = File(appContext.cacheDir, "story_pack_${book}_${UUID.randomUUID()}.zip.tmp")
        runCatching {
            val cleanUrl = customUrl.trim().ifEmpty { packUrlForBook(book) }
            require(cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")) {
                "图包下载地址必须以 http:// 或 https:// 开头"
            }
            onProgress(StoryPackInstallState.Downloading(0L, 0L))
            var currentUrl = cleanUrl
            var hops = 0
            var conn: HttpURLConnection? = null
            try {
                while (true) {
                    coroutineContext.ensureActive()
                    conn?.disconnect()
                    val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20_000
                        readTimeout = 45_000
                        instanceFollowRedirects = false
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "LenaStudy/2.6 (Android)")
                    }
                    conn = c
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
                val activeConn = conn!!
                val total = activeConn.contentLengthLong.coerceAtLeast(0L)
                var downloaded = 0L
                var lastEmit = 0L
                FileOutputStream(tmpZip).use { fos ->
                    activeConn.inputStream.use { ins ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = ins.read(buf)
                            if (n <= 0) break
                            fos.write(buf, 0, n)
                            downloaded += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 200L) {
                                lastEmit = now
                                onProgress(StoryPackInstallState.Downloading(downloaded, total))
                            }
                        }
                    }
                    fos.flush()
                }
            } finally {
                conn?.disconnect()
            }

            FileInputStream(tmpZip).use { fis ->
                extractZipAtomic(book, fis, onProgress)
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }.also {
            runCatching { tmpZip.delete() }
        }
    }

    suspend fun installFromZipStream(
        book: String,
        inputStream: InputStream,
        onProgress: (StoryPackInstallState) -> Unit,
    ): Result<StoryPackInstallState.Ready> = withContext(Dispatchers.IO) {
        runCatching {
            extractZipAtomic(book, inputStream, onProgress)
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }
    }

    private suspend fun extractZipAtomic(
        book: String,
        rawStream: InputStream,
        onProgress: (StoryPackInstallState) -> Unit,
    ): StoryPackInstallState.Ready {
        val staging = File(rootDir, "${book.lowercase()}_staging_${UUID.randomUUID()}")
        staging.mkdirs()
        try {
            val canonicalStaging = staging.canonicalFile
            var extractedImages = 0
            var totalFiles = 0
            var totalBytes = 0L

            onProgress(StoryPackInstallState.Extracting("正在解析图包…"))
            ZipInputStream(BufferedInputStream(rawStream, 64 * 1024)).use { zis ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val norm = entry.name.replace('\\', '/').trimStart('/')
                    if (norm.isEmpty() || norm.contains("..") || norm.startsWith("__MACOSX/")) continue
                    val ext = norm.substringAfterLast('.', "").lowercase()
                    if (ext !in ALLOWED_EXTS) continue
                    if (++totalFiles > MAX_PACK_FILES) error("图包内文件数超过上限（$MAX_PACK_FILES）")

                    val target = File(staging, norm).canonicalFile
                    if (!target.path.startsWith(canonicalStaging.path + File.separator)) {
                        error("检测到非法路径条目：$norm")
                    }
                    target.parentFile?.mkdirs()
                    onProgress(StoryPackInstallState.Extracting("正在解压 ${target.name} …"))
                    var fileBytes = 0L
                    FileOutputStream(target).use { fos ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = zis.read(buf)
                            if (n <= 0) break
                            fileBytes += n
                            if (fileBytes > MAX_SINGLE_FILE_BYTES) error("单张图片过大，已中断解压")
                            fos.write(buf, 0, n)
                        }
                        fos.flush()
                    }
                    totalBytes += fileBytes
                    if (ext != "json") extractedImages++
                }
            }
            if (extractedImages == 0) {
                error("压缩包中未发现有效图片资源（支持 .webp / .png / .jpg）")
            }

            val dest = bookDir(book)
            val backup = File(rootDir, "${book.lowercase()}_old_${UUID.randomUUID()}")
            if (dest.exists() && !dest.renameTo(backup)) {
                dest.deleteRecursively()
            }
            if (!staging.renameTo(dest)) {
                if (backup.exists()) backup.renameTo(dest)
                error("无法保存图包目录，请检查手机剩余空间")
            }
            runCatching { if (backup.exists()) backup.deleteRecursively() }
            return StoryPackInstallState.Ready(imageCount = extractedImages, diskBytes = totalBytes)
        } catch (err: Throwable) {
            runCatching { staging.deleteRecursively() }
            throw err
        }
    }
}
