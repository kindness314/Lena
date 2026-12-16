package com.lena.study.core

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.coroutines.coroutineContext

const val KOKORO_OFFICIAL_URL =
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/kokoro-int8-multi-lang-v1_0.tar.bz2"

const val KOKORO_OFFICIAL_SHA256 =
    "72c347230107ef8a31098ec4d468a605244beef5f1ed00db97efa13518800653"

const val KOKORO_MODEL_ESTIMATED_MB = 126
private const val KOKORO_MAX_DOWNLOAD_BYTES = 256L * 1024L * 1024L
private const val KOKORO_MAX_EXTRACTED_BYTES = 512L * 1024L * 1024L
private const val KOKORO_MAX_TAR_ENTRIES = 256

sealed class KokoroInstallState {
    data object NotInstalled : KokoroInstallState()
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val label: String = "正在下载离线神经语音包…",
    ) : KokoroInstallState()

    data class Extracting(val currentFile: String = "") : KokoroInstallState()
    data class Ready(val diskBytes: Long, val speakerCount: Int = 28) : KokoroInstallState()
    data class Failed(val reason: String) : KokoroInstallState()
}

/**
 * 将 Kokoro 输出的单声道 [-1f, 1f] Float PCM 样本编码为标准 16-bit WAV 字节流（纯 Kotlin，可单测）。
 */
fun encodeMonoPcm16Wav(samples: FloatArray, sampleRate: Int): ByteArray {
    require(sampleRate in 8000..192_000) { "Invalid sampleRate: $sampleRate" }
    require(samples.size <= 16_000_000) { "WAV sample count exceeds safety limit: ${samples.size}" }
    val dataBytes = samples.size * 2
    val totalChunkSize = 36 + dataBytes
    val out = ByteArrayOutputStream(44 + dataBytes)
    fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
    fun writeIntLE(v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 24) and 0xFF)
    }
    fun writeShortLE(v: Int) {
        out.write(v and 0xFF)
        out.write((v ushr 8) and 0xFF)
    }

    writeAscii("RIFF")
    writeIntLE(totalChunkSize)
    writeAscii("WAVE")
    writeAscii("fmt ")
    writeIntLE(16) // PCM fmt chunk size
    writeShortLE(1) // PCM format
    writeShortLE(1) // mono
    writeIntLE(sampleRate)
    writeIntLE(sampleRate * 2) // byteRate
    writeShortLE(2) // blockAlign
    writeShortLE(16) // bitsPerSample
    writeAscii("data")
    writeIntLE(dataBytes)

    val buf = ByteArray(4096)
    var pos = 0
    for (f in samples) {
        val clamped = f.coerceIn(-1.0f, 1.0f)
        val pcm = (clamped * 32767.0f).toInt().coerceIn(-32768, 32767)
        buf[pos++] = (pcm and 0xFF).toByte()
        buf[pos++] = ((pcm ushr 8) and 0xFF).toByte()
        if (pos == buf.size) {
            out.write(buf, 0, pos)
            pos = 0
        }
    }
    if (pos > 0) out.write(buf, 0, pos)
    return out.toByteArray()
}

/**
 * Sherpa-ONNX Kokoro INT8 离线神经语音引擎与模型包管理器。
 * 仅提取英文核心模型文件（model.int8.onnx / voices.bin / tokens.txt / lexicon-us-en.txt / lexicon-gb-en.txt），
 * 存放于私有目录 filesDir/tts_kokoro（已从云备份与换机迁移中排除）。
 */
class KokoroTtsEngine(context: Context) {
    private val appContext = context.applicationContext
    private val modelDir = File(appContext.filesDir, "tts_kokoro")
    private val stagingRoot = File(appContext.filesDir, "tts_kokoro_staging")
    private val installMutex = Mutex()

    private val engineLock = ReentrantLock()
    @Volatile
    private var pendingRelease = false
    @Volatile
    private var offlineTts: OfflineTts? = null
    @Volatile
    private var loadedModelPath: String? = null

    companion object {
        private val ALLOWED_BASENAMES = setOf(
            "model.int8.onnx",
            "model.onnx",
            "voices.bin",
            "tokens.txt",
            "lexicon-us-en.txt",
            "lexicon-gb-en.txt",
        )
    }

    private fun findModelFile(dir: File): File? {
        val int8 = File(dir, "model.int8.onnx")
        if (int8.exists() && int8.length() > 10_000_000L) return int8
        val fp32 = File(dir, "model.onnx")
        if (fp32.exists() && fp32.length() > 10_000_000L) return fp32
        return null
    }

    fun isModelReady(): Boolean {
        val model = findModelFile(modelDir) ?: return false
        val voices = File(modelDir, "voices.bin")
        val tokens = File(modelDir, "tokens.txt")
        val lexUs = File(modelDir, "lexicon-us-en.txt")
        val lexGb = File(modelDir, "lexicon-gb-en.txt")
        return model.exists() &&
            voices.exists() && voices.length() > 1_000_000L &&
            tokens.exists() && tokens.length() > 100L &&
            ((lexUs.exists() && lexUs.length() > 1000L) || (lexGb.exists() && lexGb.length() > 1000L))
    }

    fun installedDiskBytes(): Long {
        if (!modelDir.exists()) return 0L
        return modelDir.listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L
    }

    fun currentInstallState(): KokoroInstallState {
        return if (isModelReady()) {
            KokoroInstallState.Ready(diskBytes = installedDiskBytes(), speakerCount = VoicePresetCatalog.kokoroSpeakers.size)
        } else {
            KokoroInstallState.NotInstalled
        }
    }

    suspend fun deleteModel(): Boolean = withContext(Dispatchers.IO) {
        installMutex.withLock {
            engineLock.lock()
            try {
                releaseEngineLocked()
                runCatching {
                    appContext.cacheDir.listFiles { f -> f.isFile && f.name.startsWith("kokoro_") && f.name.endsWith(".tmp") }
                        ?.forEach { runCatching { it.delete() } }
                }
                runCatching { stagingRoot.deleteRecursively() }
                runCatching {
                    if (modelDir.exists()) modelDir.deleteRecursively() else true
                }.getOrDefault(false)
            } finally {
                engineLock.unlock()
            }
        }
    }

    /** 从网络 URL（官方 GitHub 或用户自定义镜像地址）下载并解压 Kokoro 离线模型包。 */
    suspend fun downloadAndInstall(
        urlStr: String = KOKORO_OFFICIAL_URL,
        onProgress: (KokoroInstallState) -> Unit,
    ): Result<KokoroInstallState.Ready> = withContext(Dispatchers.IO) {
        installMutex.withLock {
            val downloadTmp = File(appContext.cacheDir, "kokoro_dl_${UUID.randomUUID()}.tar.bz2.tmp")
            val runStaging = File(stagingRoot, "run_${UUID.randomUUID()}")
            try {
                runCatching {
                val cleanUrl = urlStr.trim().ifEmpty { KOKORO_OFFICIAL_URL }
                onProgress(KokoroInstallState.Downloading(0L, KOKORO_MODEL_ESTIMATED_MB * 1024L * 1024L, "正在连接模型下载源…"))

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
                            label = "模型下载地址",
                            connectTimeoutMs = 20_000,
                            readTimeoutMs = 45_000,
                            userAgent = "LenaStudy/2.4 (Android)",
                        )
                        activeConnRef.set(c)
                        val code = c.responseCode
                        if (code in 300..399) {
                            val loc = c.getHeaderField("Location") ?: error("重定向缺少目标地址")
                            if (++hops > 6) error("重定向次数过多")
                            currentUrl = URL(URL(currentUrl), loc).toString()
                            continue
                        }
                        if (code !in 200..299) {
                            error("下载失败（HTTP $code），可尝试切换镜像地址或从本机导入模型包")
                        }
                        break
                    }
                    val activeConn = activeConnRef.get()!!
                    val declaredLen = activeConn.contentLengthLong
                    if (declaredLen > KOKORO_MAX_DOWNLOAD_BYTES) {
                        error("模型包体积超过 256 MB 安全上限，已中止下载。")
                    }
                    val total = declaredLen.takeIf { it > 0L } ?: (KOKORO_MODEL_ESTIMATED_MB * 1024L * 1024L)
                    var downloaded = 0L
                    var lastEmitAt = 0L
                    val sha256 = MessageDigest.getInstance("SHA-256")
                    FileOutputStream(downloadTmp).use { fos ->
                        activeConn.inputStream.use { ins ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = ins.read(buf)
                                if (n <= 0) break
                                downloaded += n
                                if (downloaded > KOKORO_MAX_DOWNLOAD_BYTES) {
                                    error("模型包体积超过 256 MB 安全上限，已中止下载。")
                                }
                                fos.write(buf, 0, n)
                                sha256.update(buf, 0, n)
                                val now = System.currentTimeMillis()
                                if (now - lastEmitAt >= 200L) {
                                    lastEmitAt = now
                                    onProgress(KokoroInstallState.Downloading(downloaded, total))
                                }
                            }
                        }
                        fos.flush()
                    }
                    val actualHex = sha256.digest().joinToString("") { "%02x".format(it) }
                    if (!actualHex.equals(KOKORO_OFFICIAL_SHA256, ignoreCase = true)) {
                        error("模型包 SHA-256 校验失败，已拒绝安装（文件可能损坏或镜像内容不一致）。")
                    }
                    onProgress(KokoroInstallState.Downloading(downloaded, downloaded, "完整性校验通过，准备解压…"))
                } finally {
                    cancelHandle?.dispose()
                    runCatching { activeConnRef.getAndSet(null)?.disconnect() }
                }

                FileInputStream(downloadTmp).use { fis ->
                    extractAndCommitTarBz2(fis, runStaging, onProgress)
                }
                KokoroInstallState.Ready(installedDiskBytes(), VoicePresetCatalog.kokoroSpeakers.size)
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }
            } finally {
                runCatching { downloadTmp.delete() }
                runCatching { runStaging.deleteRecursively() }
            }
        }
    }

    /** 从用户本机已下载的 kokoro-int8-multi-lang-v1_0.tar.bz2 文件直接导入解压（强制校验官方 SHA-256 与体积上限）。 */
    suspend fun installFromTarBz2Stream(
        inputStream: InputStream,
        onProgress: (KokoroInstallState) -> Unit,
    ): Result<KokoroInstallState.Ready> = withContext(Dispatchers.IO) {
        installMutex.withLock {
            val localTmp = File(appContext.cacheDir, "kokoro_local_${UUID.randomUUID()}.tar.bz2.tmp")
            val runStaging = File(stagingRoot, "run_${UUID.randomUUID()}")
            try {
                runCatching {
                    onProgress(KokoroInstallState.Extracting("正在校验本机模型包完整性…"))
                    val sha256 = MessageDigest.getInstance("SHA-256")
                    var totalRead = 0L
                    FileOutputStream(localTmp).use { fos ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = inputStream.read(buf)
                            if (n <= 0) break
                            totalRead += n
                            if (totalRead > KOKORO_MAX_DOWNLOAD_BYTES) {
                                error("本机模型包超过 256 MB 安全上限，已中止导入。")
                            }
                            fos.write(buf, 0, n)
                            sha256.update(buf, 0, n)
                        }
                        fos.flush()
                    }
                    val actualHex = sha256.digest().joinToString("") { "%02x".format(it) }
                    if (!actualHex.equals(KOKORO_OFFICIAL_SHA256, ignoreCase = true)) {
                        error("本机模型包 SHA-256 校验未通过，请确认导入的是官方原版 kokoro-int8-multi-lang-v1_0.tar.bz2。")
                    }
                    FileInputStream(localTmp).use { fis ->
                        extractAndCommitTarBz2(fis, runStaging, onProgress)
                    }
                    KokoroInstallState.Ready(installedDiskBytes(), VoicePresetCatalog.kokoroSpeakers.size)
                }.onFailure { err ->
                    runCatching { runStaging.deleteRecursively() }
                    if (err is CancellationException) throw err
                }
            } finally {
                runCatching { localTmp.delete() }
                runCatching { runStaging.deleteRecursively() }
            }
        }
    }

    private suspend fun extractAndCommitTarBz2(
        rawStream: InputStream,
        stagingDir: File,
        onProgress: (KokoroInstallState) -> Unit,
    ) {
        if (stagingDir.exists()) stagingDir.deleteRecursively()
        stagingDir.mkdirs()

        onProgress(KokoroInstallState.Extracting("正在解析模型压缩包…"))
        val boundedCompressed = BoundedInputStream(
            BufferedInputStream(rawStream, 64 * 1024),
            KOKORO_MAX_DOWNLOAD_BYTES,
            "模型压缩包体积超过 256 MB 安全上限，已中止安装。",
        )
        boundedCompressed.use { bis ->
            BZip2CompressorInputStream(bis, false).use { rawBzIn ->
                val boundedDecompressed = BoundedInputStream(
                    rawBzIn,
                    KOKORO_MAX_EXTRACTED_BYTES,
                    "模型包解压体积超过 512 MB 安全上限，已中止安装。",
                )
                TarArchiveInputStream(boundedDecompressed).use { tarIn ->
                    val buf = ByteArray(32 * 1024)
                    var extractedTotal = 0L
                    var entryCount = 0
                    while (true) {
                        coroutineContext.ensureActive()
                        val entry = tarIn.nextEntry ?: break
                        if (++entryCount > KOKORO_MAX_TAR_ENTRIES) {
                            error("模型包条目数超过 $KOKORO_MAX_TAR_ENTRIES 上限，已中止安装。")
                        }
                        if (entry.isDirectory || !entry.isFile) continue
                        val baseName = entry.name.substringAfterLast('/').substringAfterLast('\\')
                        if (baseName !in ALLOWED_BASENAMES) continue
                        onProgress(KokoroInstallState.Extracting("正在解压 $baseName …"))
                        val outFile = File(stagingDir, baseName)
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                coroutineContext.ensureActive()
                                val n = tarIn.read(buf)
                                if (n <= 0) break
                                extractedTotal += n
                                if (extractedTotal > KOKORO_MAX_EXTRACTED_BYTES) {
                                    error("模型包解压体积超过 512 MB 安全上限，已中止安装。")
                                }
                                fos.write(buf, 0, n)
                            }
                            fos.flush()
                        }
                    }
                }
            }
        }

        val stagedModel = findModelFile(stagingDir)
            ?: error("压缩包内未找到有效的 Kokoro 模型文件（model.int8.onnx / model.onnx）")
        val stagedVoices = File(stagingDir, "voices.bin")
        val stagedTokens = File(stagingDir, "tokens.txt")
        val hasLexicon = File(stagingDir, "lexicon-us-en.txt").exists() || File(stagingDir, "lexicon-gb-en.txt").exists()
        if (!stagedVoices.exists() || stagedVoices.length() < 1_000_000L || !stagedTokens.exists() || !hasLexicon) {
            error("模型包内容不完整，请确认选择的是 kokoro-int8-multi-lang-v1_0.tar.bz2")
        }

        // 在同一 engineLock 临界区内释放旧模型并原子替换目录，彻底消除 JNI 加载/读取半替换目录的并发竞态
        engineLock.lock()
        try {
            releaseEngineLocked()
            val oldBackup = File(appContext.filesDir, "tts_kokoro_old")
            if (oldBackup.exists()) oldBackup.deleteRecursively()
            if (modelDir.exists()) {
                if (!modelDir.renameTo(oldBackup)) {
                    modelDir.deleteRecursively()
                }
            }
            if (!stagingDir.renameTo(modelDir)) {
                if (oldBackup.exists()) oldBackup.renameTo(modelDir)
                error("无法写入模型目录，请检查手机剩余存储空间")
            }
            runCatching { if (oldBackup.exists()) oldBackup.deleteRecursively() }
            check(File(modelDir, stagedModel.name).exists()) { "模型目录校验失败" }
        } finally {
            engineLock.unlock()
        }
    }

    private fun ensureLoadedLocked(): OfflineTts? {
        if (!isModelReady()) return null
        val modelFile = findModelFile(modelDir) ?: return null
        val existing = offlineTts
        if (existing != null && loadedModelPath == modelFile.absolutePath) {
            return existing
        }
        runCatching { existing?.free() }
        offlineTts = null
        loadedModelPath = null

        val lexicons = listOf("lexicon-us-en.txt", "lexicon-gb-en.txt")
            .map { File(modelDir, it) }
            .filter { it.exists() && it.length() > 1000L }
            .joinToString(",") { it.absolutePath }
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
        val kokoroCfg = OfflineTtsKokoroModelConfig(
            model = modelFile.absolutePath,
            voices = File(modelDir, "voices.bin").absolutePath,
            tokens = File(modelDir, "tokens.txt").absolutePath,
            lexicon = lexicons,
            dataDir = "",
        )
        val cfg = OfflineTtsConfig(
            model = OfflineTtsModelConfig(
                kokoro = kokoroCfg,
                numThreads = threads,
                debug = false,
                provider = "cpu",
            ),
            maxNumSentences = 1,
        )
        val created = OfflineTts(assetManager = null, config = cfg)
        offlineTts = created
        loadedModelPath = modelFile.absolutePath
        return created
    }

    /** 后台静默预热模型，避免首次点击试听时产生冷加载卡顿。 */
    fun warmup(): Boolean {
        if (!isModelReady()) return false
        engineLock.lock()
        return try {
            pendingRelease = false
            runCatching { ensureLoadedLocked() != null }.getOrDefault(false)
        } finally {
            if (pendingRelease) releaseEngineLocked()
            engineLock.unlock()
        }
    }

    /**
     * 流式合成并支持即时打断：
     * - 进入锁前后二次校验 shouldContinue()，连点切换时 0 ms 跳过所有过期请求；
     * - 通过 generateWithCallback 分块回调，一旦切音色立刻返回 0 中断 C++ 推理；
     * - 完整生成后原子写入 WAV 缓存，下次重复播放 0 ms 瞬播。
     */
    fun synthesizeStreaming(
        text: String,
        sid: Int,
        speed: Float,
        targetWav: File,
        shouldContinue: () -> Boolean,
        onChunk: (samples: FloatArray, sampleRate: Int) -> Boolean,
    ): Boolean {
        val clean = text.trim().replace(Regex("\\s+"), " ").take(600)
        if (clean.isEmpty() || !shouldContinue()) return false
        val safeSpeed = speed.coerceIn(0.6f, 1.5f)
        var aborted = false
        var streamedAny = false
        engineLock.lock()
        val generated = try {
            pendingRelease = false
            if (!shouldContinue()) return false
            runCatching {
                val tts = ensureLoadedLocked() ?: return false
                if (!shouldContinue()) return false
                val sr = tts.sampleRate().takeIf { it > 0 } ?: 24000
                val maxSid = (tts.numSpeakers() - 1).coerceAtLeast(0)
                val safeSid = sid.coerceIn(0, maxSid)
                tts.generateWithCallback(text = clean, sid = safeSid, speed = safeSpeed) { chunk ->
                    if (!shouldContinue()) {
                        aborted = true
                        0
                    } else if (chunk.isNotEmpty()) {
                        streamedAny = true
                        if (onChunk(chunk, sr)) 1 else {
                            aborted = true
                            0
                        }
                    } else {
                        1
                    }
                }
            }.getOrNull()
        } finally {
            if (pendingRelease) releaseEngineLocked()
            engineLock.unlock()
        } ?: return false

        if (aborted || !shouldContinue()) return false
        if (generated.samples.isNotEmpty() && generated.sampleRate > 0) {
            writeWavAtomic(generated.samples, generated.sampleRate, targetWav)
            return true
        }
        return streamedAny
    }

    private fun writeWavAtomic(samples: FloatArray, sampleRate: Int, targetWav: File): Boolean {
        val wavBytes = runCatching { encodeMonoPcm16Wav(samples, sampleRate) }.getOrNull() ?: return false
        if (wavBytes.size < 128) return false
        val tmp = File(targetWav.parentFile, "${targetWav.name}.${UUID.randomUUID()}.tmp")
        return try {
            FileOutputStream(tmp).use { fos ->
                fos.write(wavBytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            try {
                Files.move(tmp.toPath(), targetWav.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(tmp.toPath(), targetWav.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            true
        } catch (_: Throwable) {
            runCatching { tmp.delete() }
            false
        }
    }

    /** 整句合成写入 WAV（兼容非流式调用场景）。 */
    fun synthesizeToWav(
        text: String,
        sid: Int,
        speed: Float,
        targetWav: File,
    ): Boolean = synthesizeStreaming(
        text = text,
        sid = sid,
        speed = speed,
        targetWav = targetWav,
        shouldContinue = { true },
        onChunk = { _, _ -> true },
    )

    private fun releaseEngineLocked() {
        runCatching { offlineTts?.free() }
        offlineTts = null
        loadedModelPath = null
        pendingRelease = false
    }

    /** 非阻塞释放：若推理/预热正持锁，则打延迟标记待其结束立即释放，绝不阻塞主线程。 */
    fun tryReleaseEngine() {
        if (engineLock.tryLock()) {
            try {
                releaseEngineLocked()
            } finally {
                engineLock.unlock()
            }
        } else {
            pendingRelease = true
        }
    }

    fun releaseEngine() {
        engineLock.lock()
        try {
            releaseEngineLocked()
        } finally {
            engineLock.unlock()
        }
    }
}
