package com.lena.study.core

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * 原生双轨英语朗读引擎：
 * 1. 优先从本地磁盘缓存（cacheDir/audio/）播放标准美/英英文 MP3（听过一次永久离线秒播）；
 * 2. 缓存未命中且允许在线音频时：单词/短语拉取标准真人词典发音，整句拉取标准自然人声合成并写入缓存；
 * 3. 无网或关闭在线音频时：无缝回退到 Android 系统 TextToSpeech（自动择优本地高质量英文语音）；
 * 4. 两条链路统一响应用户可调语速（0.6x–1.3x）与美/英口音，新朗读自动打断旧朗读不叠音。
 */
class TtsManager(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val cacheDir = File(appContext.cacheDir, "audio").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val generation = AtomicLong(0L)

    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    @Volatile
    private var ttsReady: Boolean = false

    private val playerLock = Any()
    private var mediaPlayer: MediaPlayer? = null

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ttsReady = false
            return
        }
        ttsReady = true
        applySystemVoice("us")
    }

    private fun applySystemVoice(accent: String) {
        val engine = tts ?: return
        val locale = if (accent == "gb") Locale.UK else Locale.US
        val res = engine.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            engine.setLanguage(if (accent == "gb") Locale.US else Locale.UK)
        }
        // 在系统已安装语音中优先挑高质量、无需联网的本地英文语音
        runCatching {
            val voices: Set<Voice> = engine.voices ?: return
            val targetLang = locale.language
            val targetCountry = locale.country
            val best = voices
                .filter { it.locale?.language.equals(targetLang, ignoreCase = true) }
                .sortedWith(
                    compareByDescending<Voice> { it.locale?.country.equals(targetCountry, ignoreCase = true) }
                        .thenByDescending { !it.isNetworkConnectionRequired }
                        .thenByDescending { it.quality },
                )
                .firstOrNull()
            if (best != null) engine.voice = best
        }
    }

    fun speak(
        text: String,
        enabled: Boolean = true,
        rate: Float = 1.0f,
        accent: String = "us",
        onlineAudio: Boolean = true,
    ) {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (!enabled || clean.isEmpty()) return
        val safeRate = rate.coerceIn(0.6f, 1.35f)
        val gen = generation.incrementAndGet()
        stopInternal()

        val cacheFile = cacheFileFor(clean, accent)
        if (cacheFile.exists() && cacheFile.length() >= 512L) {
            playFileOrFallback(cacheFile, clean, safeRate, accent, gen)
            return
        }

        if (!onlineAudio) {
            speakSystem(clean, safeRate, accent, gen)
            return
        }

        scope.launch {
            val downloaded = fetchStandardAudio(clean, accent, cacheFile)
            if (generation.get() != gen) return@launch
            if (downloaded && cacheFile.exists() && cacheFile.length() >= 512L) {
                playFileOrFallback(cacheFile, clean, safeRate, accent, gen)
            } else {
                speakSystem(clean, safeRate, accent, gen)
            }
        }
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
            val ok = downloadMp3(urlStr, target)
            if (ok) {
                trimCacheIfNeeded()
                return true
            }
        }
        return false
    }

    private fun downloadMp3(urlStr: String, target: File): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 3500
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) LenaStudy/2.0")
            }
            if (conn.responseCode != 200) return false
            val ct = conn.contentType.orEmpty().lowercase()
            if (!ct.contains("audio") && !ct.contains("mpeg") && !ct.contains("octet-stream")) return false
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.size < 512) return false
            val tmp = File(target.parentFile, "${target.name}.tmp")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
            }
            true
        } catch (_: Throwable) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    private fun playFileOrFallback(file: File, fallbackText: String, rate: Float, accent: String, gen: Long) {
        if (generation.get() != gen) return
        val started = runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                setDataSource(file.absolutePath)
                setOnCompletionListener { finished ->
                    synchronized(playerLock) {
                        if (mediaPlayer === finished) mediaPlayer = null
                    }
                    runCatching { finished.release() }
                }
                setOnErrorListener { errored, _, _ ->
                    synchronized(playerLock) {
                        if (mediaPlayer === errored) mediaPlayer = null
                    }
                    runCatching { errored.release() }
                    if (generation.get() == gen) speakSystem(fallbackText, rate, accent, gen)
                    true
                }
                prepare()
                runCatching {
                    playbackParams = playbackParams.setSpeed(rate)
                }
                start()
            }
            synchronized(playerLock) {
                if (generation.get() != gen) {
                    runCatching { mp.stop(); mp.release() }
                } else {
                    mediaPlayer?.let { prev -> runCatching { prev.stop(); prev.release() } }
                    mediaPlayer = mp
                }
            }
            true
        }.getOrDefault(false)

        if (!started) {
            file.delete()
            speakSystem(fallbackText, rate, accent, gen)
        }
    }

    private fun speakSystem(text: String, rate: Float, accent: String, gen: Long) {
        if (generation.get() != gen || !ttsReady) return
        val engine = tts ?: return
        applySystemVoice(accent)
        engine.setSpeechRate(rate)
        engine.stop()
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lena_$gen")
    }

    private fun cacheFileFor(text: String, accent: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${accent}:${text.lowercase()}".toByteArray(Charsets.UTF_8))
        val hex = digest.take(12).joinToString("") { "%02x".format(it) }
        return File(cacheDir, "$hex.mp3")
    }

    private fun trimCacheIfNeeded() {
        val files = cacheDir.listFiles()?.filter { it.extension == "mp3" } ?: return
        if (files.size <= 1200) return
        files.sortedBy { it.lastModified() }.take(files.size - 1000).forEach { it.delete() }
    }

    private fun stopInternal() {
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
    }

    fun stop() {
        generation.incrementAndGet()
        stopInternal()
    }

    fun shutdown() {
        generation.incrementAndGet()
        stopInternal()
        ttsReady = false
        runCatching { tts?.shutdown() }
        tts = null
    }
}
