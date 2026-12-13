package com.lena.study.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

/**
 * 原生双轨英语朗读引擎（三态初始化 + 严格焦点归属 + Deferred 直接返回 + 严格离线隐私保护）。
 */
class TtsManager(context: Context) : TextToSpeech.OnInitListener {
    private enum class InitState { PENDING, READY, FAILED }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val cacheDir = File(appContext.cacheDir, "audio").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val generation = AtomicLong(0L)
    private val completions = ConcurrentHashMap<Long, CompletableDeferred<Boolean>>()

    @Volatile
    var onOfflineUnavailable: ((String) -> Unit)? = null

    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    @Volatile
    private var initState: InitState = InitState.PENDING

    private data class PendingUtterance(
        val text: String,
        val rate: Float,
        val accent: String,
        val gen: Long,
        val strictOffline: Boolean,
    )

    @Volatile
    private var pendingOffline: PendingUtterance? = null

    private val playerLock = Any()
    private var mediaPlayer: MediaPlayer? = null

    private val speechAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focusRequest: AudioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(speechAttributes)
        .setOnAudioFocusChangeListener { change ->
            if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                stop()
            }
        }
        .build()

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            initState = InitState.FAILED
            pendingOffline?.let { completeGen(it.gen, false) }
            pendingOffline = null
            return
        }
        initState = InitState.READY
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) {
                val gen = utteranceId?.removePrefix("lena_")?.toLongOrNull() ?: return
                if (generation.get() == gen) abandonFocus()
                completeGen(gen, true)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val gen = utteranceId?.removePrefix("lena_")?.toLongOrNull() ?: return
                if (generation.get() == gen) abandonFocus()
                completeGen(gen, false)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                val gen = utteranceId?.removePrefix("lena_")?.toLongOrNull() ?: return
                if (generation.get() == gen) abandonFocus()
                completeGen(gen, false)
            }
        })
        applySystemVoice("us", strictOffline = false)
        val pending = pendingOffline
        pendingOffline = null
        if (pending != null && generation.get() == pending.gen) {
            speakSystem(pending.text, pending.rate, pending.accent, pending.gen, pending.strictOffline)
        }
    }

    private fun completeGen(gen: Long, success: Boolean) {
        completions.remove(gen)?.complete(success)
    }

    private fun failAllPendingCompletions() {
        val keys = completions.keys.toList()
        for (k in keys) {
            completions.remove(k)?.complete(false)
        }
    }

    private fun requestFocus(): Boolean {
        val res = runCatching { audioManager?.requestAudioFocus(focusRequest) }.getOrNull()
        return res == null || res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        runCatching { audioManager?.abandonAudioFocusRequest(focusRequest) }
    }

    private fun applySystemVoice(accent: String, strictOffline: Boolean): Boolean {
        val engine = tts ?: return false
        val locale = if (accent == "gb") Locale.UK else Locale.US
        val res = engine.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(if (accent == "gb") Locale.US else Locale.UK)
        }
        return runCatching {
            val voices: Set<Voice> = engine.voices ?: return !strictOffline
            val targetLang = locale.language
            val targetCountry = locale.country
            val langVoices = voices.filter { it.locale?.language.equals(targetLang, ignoreCase = true) }
            val candidates = if (strictOffline) {
                langVoices.filter { !it.isNetworkConnectionRequired }
            } else {
                langVoices
            }
            val best = candidates
                .sortedWith(
                    compareByDescending<Voice> { it.locale?.country.equals(targetCountry, ignoreCase = true) }
                        .thenByDescending { !it.isNetworkConnectionRequired }
                        .thenByDescending { it.quality },
                )
                .firstOrNull()
            if (best != null) {
                val setCode = engine.setVoice(best)
                val activeVoice = engine.voice
                if (strictOffline) {
                    setCode == TextToSpeech.SUCCESS && (activeVoice == null || !activeVoice.isNetworkConnectionRequired)
                } else {
                    true
                }
            } else {
                !strictOffline
            }
        }.getOrDefault(!strictOffline)
    }

    fun speakWithHandle(
        text: String,
        enabled: Boolean = true,
        rate: Float = 1.0f,
        accent: String = "us",
        onlineAudio: Boolean = true,
        forceOffline: Boolean = false,
    ): CompletableDeferred<Boolean> {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (!enabled || clean.isEmpty()) return CompletableDeferred(false)
        val safeRate = rate.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE)
        val gen = generation.incrementAndGet()
        stopInternal()
        val deferred = CompletableDeferred<Boolean>()
        completions[gen] = deferred
        val strictOffline = forceOffline || !onlineAudio

        scope.launch {
            if (generation.get() != gen) {
                completeGen(gen, false)
                return@launch
            }
            val cacheFile = cacheFileFor(clean, accent)
            if (!forceOffline && cacheFile.exists() && cacheFile.length() >= 512L) {
                playFileOrFallback(cacheFile, clean, safeRate, accent, gen, strictOffline)
                return@launch
            }
            if (strictOffline) {
                speakSystem(clean, safeRate, accent, gen, strictOffline = true)
                return@launch
            }
            val downloaded = fetchStandardAudio(clean, accent, cacheFile)
            if (generation.get() != gen) {
                completeGen(gen, false)
                return@launch
            }
            if (downloaded && cacheFile.exists() && cacheFile.length() >= 512L) {
                playFileOrFallback(cacheFile, clean, safeRate, accent, gen, strictOffline = false)
            } else {
                speakSystem(clean, safeRate, accent, gen, strictOffline = false)
            }
        }
        return deferred
    }

    fun speak(
        text: String,
        enabled: Boolean = true,
        rate: Float = 1.0f,
        accent: String = "us",
        onlineAudio: Boolean = true,
        forceOffline: Boolean = false,
    ) {
        speakWithHandle(text, enabled, rate, accent, onlineAudio, forceOffline)
    }

    private fun isShortPhrase(text: String): Boolean {
        val words = text.split(' ').filter { it.isNotBlank() }
        return words.size <= 3 && text.length <= 36 && !Regex("[.!?。！？,;:()]").containsMatchIn(text)
    }

    private fun fetchStandardAudio(text: String, accent: String, target: File): Boolean {
        val urls = buildList {
            val encoded = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
            if (isShortPhrase(text)) {
                val type = if (accent == "gb") 1 else 2
                add("https://dict.youdao.com/dictvoice?audio=$encoded&type=$type")
            }
            val lan = if (accent == "gb") "uk" else "en"
            add("https://fanyi.baidu.com/gettts?lan=$lan&text=$encoded&spd=3&source=web")
        }
        for (urlStr in urls) {
            if (downloadMp3(urlStr, target)) {
                trimCacheIfNeeded()
                return true
            }
        }
        return false
    }

    private fun downloadMp3(urlStr: String, target: File): Boolean {
        var conn: HttpURLConnection? = null
        val tmp = File(target.parentFile, "${target.name}.${UUID.randomUUID()}.tmp")
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 3500
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) LenaStudy/2.2")
            }
            if (conn.responseCode != 200) return false
            val ct = conn.contentType.orEmpty().lowercase()
            if (!ct.contains("audio") && !ct.contains("mpeg") && !ct.contains("octet-stream")) return false
            val maxAudioBytes = 1_500_000
            val baos = ByteArrayOutputStream()
            conn.inputStream.use { ins ->
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val r = ins.read(buf)
                    if (r <= 0) break
                    total += r
                    if (total > maxAudioBytes) return false
                    baos.write(buf, 0, r)
                }
            }
            val bytes = baos.toByteArray()
            if (bytes.size < 512) return false
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
            true
        } catch (_: Throwable) {
            runCatching { tmp.delete() }
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun playFileOrFallback(
        file: File,
        fallbackText: String,
        rate: Float,
        accent: String,
        gen: Long,
        strictOffline: Boolean,
    ) {
        if (generation.get() != gen) {
            completeGen(gen, false)
            return
        }
        var localMp: MediaPlayer? = null
        val started = try {
            val mp = MediaPlayer()
            localMp = mp
            mp.setAudioAttributes(speechAttributes)
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener { finished ->
                synchronized(playerLock) {
                    if (mediaPlayer === finished) {
                        mediaPlayer = null
                        if (generation.get() == gen) abandonFocus()
                    }
                }
                runCatching { finished.release() }
                completeGen(gen, true)
            }
            mp.setOnErrorListener { errored, _, _ ->
                synchronized(playerLock) {
                    if (mediaPlayer === errored) {
                        mediaPlayer = null
                        if (generation.get() == gen) abandonFocus()
                    }
                }
                runCatching { errored.release() }
                if (generation.get() == gen) {
                    speakSystem(fallbackText, rate, accent, gen, strictOffline)
                } else {
                    completeGen(gen, false)
                }
                true
            }
            mp.prepare()
            // 锁内校验 generation 后再申请焦点并启动，彻底杜绝旧请求抢播与误放新请求焦点
            var committed = false
            synchronized(playerLock) {
                if (generation.get() == gen && requestFocus()) {
                    mediaPlayer?.let { prev ->
                        runCatching {
                            if (prev.isPlaying) prev.stop()
                            prev.release()
                        }
                    }
                    mediaPlayer = mp
                    mp.start()
                    if (abs(rate - 1.0f) > 0.02f) {
                        runCatching { mp.playbackParams = mp.playbackParams.setSpeed(rate) }
                    }
                    committed = true
                }
            }
            if (!committed) {
                runCatching { mp.release() }
                completeGen(gen, false)
                return
            }
            true
        } catch (_: Throwable) {
            runCatching { localMp?.release() }
            if (generation.get() == gen) abandonFocus()
            false
        }

        if (!started) {
            runCatching { file.delete() }
            if (generation.get() == gen) {
                speakSystem(fallbackText, rate, accent, gen, strictOffline)
            } else {
                completeGen(gen, false)
            }
        }
    }

    private fun speakSystem(
        text: String,
        rate: Float,
        accent: String,
        gen: Long,
        strictOffline: Boolean,
    ) {
        if (generation.get() != gen) {
            completeGen(gen, false)
            return
        }
        when (initState) {
            InitState.FAILED -> {
                onOfflineUnavailable?.invoke("本机系统语音引擎初始化失败，无法离线朗读")
                completeGen(gen, false)
                return
            }
            InitState.PENDING -> {
                pendingOffline = PendingUtterance(text, rate, accent, gen, strictOffline)
                return
            }
            InitState.READY -> Unit
        }
        val engine = tts ?: run {
            completeGen(gen, false)
            return
        }
        val hasVoice = applySystemVoice(accent, strictOffline)
        if (!hasVoice && strictOffline) {
            onOfflineUnavailable?.invoke("本机未安装英文离线语音包，请在系统设置中下载英语离线语音")
            completeGen(gen, false)
            return
        }
        synchronized(playerLock) {
            if (generation.get() != gen) {
                completeGen(gen, false)
                return
            }
            if (!requestFocus()) {
                completeGen(gen, false)
                return
            }
            engine.setSpeechRate(rate)
            engine.stop()
            val code = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lena_$gen")
            if (code != TextToSpeech.SUCCESS) {
                if (generation.get() == gen) abandonFocus()
                completeGen(gen, false)
            }
        }
    }

    private fun cacheFileFor(text: String, accent: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${accent}:${text.lowercase()}".toByteArray(Charsets.UTF_8))
        val hex = digest.take(12).joinToString("") { "%02x".format(Locale.US, it) }
        return File(cacheDir, "$hex.mp3")
    }

    private fun trimCacheIfNeeded() {
        val files = cacheDir.listFiles()?.filter { it.extension == "mp3" } ?: return
        val maxFiles = 600
        val maxBytes = 25L * 1024L * 1024L
        var totalBytes = files.sumOf { it.length() }
        if (files.size <= maxFiles && totalBytes <= maxBytes) return
        val sorted = files.sortedBy { it.lastModified() }
        var remainingCount = files.size
        for (f in sorted) {
            if (remainingCount <= maxFiles - 50 && totalBytes <= maxBytes * 8 / 10) break
            val len = f.length()
            if (f.delete()) {
                remainingCount--
                totalBytes -= len
            }
        }
    }

    fun audioCacheStats(): Pair<Int, Long> {
        val files = cacheDir.listFiles()?.filter { it.extension == "mp3" } ?: return 0 to 0L
        return files.size to files.sumOf { it.length() }
    }

    fun clearAudioCache(): Int {
        val files = cacheDir.listFiles()?.filter { it.extension == "mp3" } ?: return 0
        var deleted = 0
        for (f in files) {
            if (f.delete()) deleted++
        }
        return deleted
    }

    private fun stopInternal() {
        pendingOffline = null
        synchronized(playerLock) {
            mediaPlayer?.let { mp ->
                runCatching {
                    if (mp.isPlaying) mp.stop()
                    mp.release()
                }
            }
            mediaPlayer = null
        }
        runCatching { tts?.stop() }
        abandonFocus()
        failAllPendingCompletions()
    }

    fun stop() {
        generation.incrementAndGet()
        stopInternal()
    }

    fun shutdown() {
        generation.incrementAndGet()
        stopInternal()
        initState = InitState.FAILED
        runCatching { tts?.shutdown() }
        tts = null
        scope.cancel()
    }
}
