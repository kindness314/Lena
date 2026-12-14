package com.lena.study.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

data class ProviderTtsRequest(
    val config: VoiceConfig,
    val token: String,
    val voiceName: String,
)

/**
 * 原生多轨英语朗读引擎：
 * 1) 可选用户自配供应商 `/audio/speech` 全局朗读（带本地缓存，失败自动回退离线声线）
 * 2) 内置 16 种离线风格声线预设（含 5 位角色气质声线 + 智能系统多发音人匹配 + 精准音高/语速调校）
 * 3) 标准默认模式（有道/百度标准人声 + 离线回退）
 * 4) 统一音频焦点管理、三态初始化与严格离线隐私保护。
 */
class TtsManager(
    context: Context,
    private val kokoro: KokoroTtsEngine? = null,
) : TextToSpeech.OnInitListener {
    private enum class InitState { PENDING, READY, FAILED }

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val cacheDir = File(appContext.cacheDir, "audio").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val generation = AtomicLong(0L)
    private val completions = ConcurrentHashMap<Long, CompletableDeferred<Boolean>>()
    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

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
        val preset: VoicePreset?,
        val systemVoiceName: String,
    )

    @Volatile
    private var pendingOffline: PendingUtterance? = null

    private val playerLock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var streamingTrack: AudioTrack? = null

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
        applySystemVoice("us", preset = null, strictOffline = false, explicitVoiceName = "")
        val pending = pendingOffline
        pendingOffline = null
        if (pending != null && generation.get() == pending.gen) {
            speakSystem(
                text = pending.text,
                rate = pending.rate,
                accent = pending.accent,
                gen = pending.gen,
                strictOffline = pending.strictOffline,
                preset = pending.preset,
                systemVoiceName = pending.systemVoiceName,
            )
        }
    }

    fun availableEnglishVoices(): List<SystemVoiceInfo> {
        if (initState != InitState.READY) return emptyList()
        val engine = tts ?: return emptyList()
        return runCatching {
            (engine.voices ?: emptySet())
                .filter { it.locale?.language.equals("en", ignoreCase = true) }
                .map { v -> v.toInfo() }
                .sortedWith(
                    compareByDescending<SystemVoiceInfo> { !it.isNetworkRequired }
                        .thenByDescending { it.quality }
                        .thenBy { it.localeTag }
                        .thenBy { it.name },
                )
        }.getOrDefault(emptyList())
    }

    private fun Voice.toInfo(): SystemVoiceInfo = SystemVoiceInfo(
        name = name,
        localeTag = locale?.toLanguageTag().orEmpty(),
        country = locale?.country.orEmpty(),
        isNetworkRequired = isNetworkConnectionRequired,
        quality = quality,
        features = features ?: emptySet(),
    )

    private fun completeGen(gen: Long, success: Boolean) {
        completions.remove(gen)?.complete(success)
        if (generation.get() == gen) {
            _isSpeaking.value = false
        }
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

    private fun localeFor(accent: String, preset: VoicePreset?): Locale {
        if (preset != null) {
            return when (preset.preferredLocale) {
                "en-GB" -> Locale.UK
                "en-AU" -> Locale("en", "AU")
                else -> Locale.US
            }
        }
        return if (accent == "gb") Locale.UK else Locale.US
    }

    private fun applySystemVoice(
        accent: String,
        preset: VoicePreset?,
        strictOffline: Boolean,
        explicitVoiceName: String,
    ): Boolean {
        val engine = tts ?: return false
        val targetLocale = localeFor(accent, preset)
        val res = engine.setLanguage(targetLocale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallback = if (targetLocale == Locale.UK) Locale.US else Locale.UK
            engine.setLanguage(fallback)
        }
        return runCatching {
            val voices: Set<Voice> = engine.voices ?: return !strictOffline
            val infos = voices.map { it.toInfo() }
            val chosenInfo = VoicePresetCatalog.selectBestSystemVoice(
                voices = infos,
                accent = accent,
                preset = preset,
                strictOffline = strictOffline,
                explicitVoiceName = explicitVoiceName,
            )
            val chosenVoice = chosenInfo?.let { info -> voices.firstOrNull { it.name == info.name } }
            if (chosenVoice != null) {
                val setCode = engine.setVoice(chosenVoice)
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
        presetId: String = VoicePresetCatalog.AUTO_PRESET_ID,
        systemVoiceName: String = "",
        providerTts: ProviderTtsRequest? = null,
        kokoroEnabled: Boolean = true,
        kokoroSpeakerId: Int = -1,
    ): CompletableDeferred<Boolean> {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (!enabled || clean.isEmpty()) return CompletableDeferred(false)
        val safeRate = rate.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE)
        val preset = VoicePresetCatalog.find(presetId)
        val gen = generation.incrementAndGet()
        stopInternal()
        _isSpeaking.value = true
        val deferred = CompletableDeferred<Boolean>()
        completions[gen] = deferred
        val strictOffline = forceOffline || !onlineAudio

        scope.launch {
            if (generation.get() != gen) {
                completeGen(gen, false)
                return@launch
            }

            // 1) 若启用了全局自定义语音供应商（且非强制离线文档），优先走供应商 /audio/speech + 本地缓存
            if (!forceOffline && providerTts != null && providerTts.config.isConfigured()) {
                val providerCacheKey = "provider:${providerTts.config.baseUrl}:${providerTts.config.ttsModel}:${providerTts.voiceName}:$clean"
                val providerFile = cacheFileForKey(providerCacheKey, "mp3")
                val ready = if (providerFile.exists() && providerFile.length() >= 256L) {
                    true
                } else {
                    fetchProviderAudio(clean, providerTts, providerFile)
                }
                if (generation.get() != gen) {
                    completeGen(gen, false)
                    return@launch
                }
                if (ready && providerFile.exists() && providerFile.length() >= 256L) {
                    playFileOrFallback(
                        file = providerFile,
                        fallbackText = clean,
                        rate = safeRate,
                        accent = accent,
                        gen = gen,
                        strictOffline = strictOffline,
                        preset = preset,
                        systemVoiceName = systemVoiceName,
                    )
                    return@launch
                }
            }

            // 2) 本地 Sherpa-ONNX Kokoro 离线神经多音色引擎（100% 离线，支持流式首块即播 + 连点即时打断）
            val neuralEngine = kokoro
            if (kokoroEnabled && neuralEngine != null && neuralEngine.isModelReady()) {
                val sid = VoicePresetCatalog.resolveKokoroSid(presetId, accent, kokoroSpeakerId)
                val neuralSpeed = (safeRate * (preset?.kokoroRateMultiplier ?: 1.0f)).coerceIn(0.65f, 1.45f)
                val speedBucket = Math.round(neuralSpeed * 20f)
                val wavFile = cacheFileForKey("kokoro_v1:$sid:$speedBucket:$clean", "wav")
                if (wavFile.exists() && wavFile.length() >= 256L) {
                    playFileOrFallback(
                        file = wavFile,
                        fallbackText = clean,
                        rate = 1.0f,
                        accent = accent,
                        gen = gen,
                        strictOffline = strictOffline,
                        preset = preset,
                        systemVoiceName = systemVoiceName,
                    )
                    return@launch
                }
                val ok = speakKokoroStreaming(
                    engine = neuralEngine,
                    text = clean,
                    sid = sid,
                    speed = neuralSpeed,
                    wavFile = wavFile,
                    gen = gen,
                )
                if (ok) {
                    trimCacheIfNeeded()
                    return@launch
                }
                if (generation.get() != gen) {
                    completeGen(gen, false)
                    return@launch
                }
            }

            // 3) 若未安装 Kokoro 且选中了声线预设或系统发音人，走本机多发音人 + 风格调校引擎
            if (preset != null || systemVoiceName.isNotBlank()) {
                speakSystem(clean, safeRate, accent, gen, strictOffline = strictOffline, preset = preset, systemVoiceName = systemVoiceName)
                return@launch
            }

            // 4) 默认标准人声模式（有道/百度双轨缓存 + 离线回退）
            val cacheFile = cacheFileForKey("${accent}:${clean.lowercase()}", "mp3")
            if (!forceOffline && cacheFile.exists() && cacheFile.length() >= 512L) {
                playFileOrFallback(cacheFile, clean, safeRate, accent, gen, strictOffline, preset = null, systemVoiceName = "")
                return@launch
            }
            if (strictOffline) {
                speakSystem(clean, safeRate, accent, gen, strictOffline = true, preset = null, systemVoiceName = "")
                return@launch
            }
            val downloaded = fetchStandardAudio(clean, accent, cacheFile)
            if (generation.get() != gen) {
                completeGen(gen, false)
                return@launch
            }
            if (downloaded && cacheFile.exists() && cacheFile.length() >= 512L) {
                playFileOrFallback(cacheFile, clean, safeRate, accent, gen, strictOffline = false, preset = null, systemVoiceName = "")
            } else {
                speakSystem(clean, safeRate, accent, gen, strictOffline = false, preset = null, systemVoiceName = "")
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
        presetId: String = VoicePresetCatalog.AUTO_PRESET_ID,
        systemVoiceName: String = "",
        providerTts: ProviderTtsRequest? = null,
        kokoroEnabled: Boolean = true,
        kokoroSpeakerId: Int = -1,
    ) {
        speakWithHandle(
            text = text,
            enabled = enabled,
            rate = rate,
            accent = accent,
            onlineAudio = onlineAudio,
            forceOffline = forceOffline,
            presetId = presetId,
            systemVoiceName = systemVoiceName,
            providerTts = providerTts,
            kokoroEnabled = kokoroEnabled,
            kokoroSpeakerId = kokoroSpeakerId,
        )
    }

    /** 播放内存中的音频字节（供「语音对话」播放供应商合成回复，复用统一音频焦点与打断机制）。 */
    fun playAudioBytes(bytes: ByteArray, rate: Float = 1.0f): CompletableDeferred<Boolean> {
        if (bytes.isEmpty()) return CompletableDeferred(false)
        val gen = generation.incrementAndGet()
        stopInternal()
        _isSpeaking.value = true
        val deferred = CompletableDeferred<Boolean>()
        completions[gen] = deferred
        val safeRate = rate.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE)
        scope.launch {
            if (generation.get() != gen) {
                completeGen(gen, false)
                return@launch
            }
            val tmpFile = File(cacheDir, "voice_reply_play.mp3")
            val written = runCatching {
                tmpFile.writeBytes(bytes)
                true
            }.getOrDefault(false)
            if (!written || generation.get() != gen) {
                completeGen(gen, false)
                return@launch
            }
            playTempOnly(tmpFile, safeRate, gen)
        }
        return deferred
    }

    private fun playTempOnly(file: File, rate: Float, gen: Long) {
        var localMp: MediaPlayer? = null
        val ok = try {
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
                completeGen(gen, false)
                true
            }
            mp.prepare()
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
        if (!ok) completeGen(gen, false)
    }

    private suspend fun fetchProviderAudio(text: String, req: ProviderTtsRequest, target: File): Boolean {
        val tmp = File(target.parentFile, "${target.name}.${UUID.randomUUID()}.tmp")
        return try {
            val client = VoiceClient(req.config, req.token)
            val clip = client.speech(text, voiceOverride = req.voiceName)
            if (clip.bytes.size < 256) return false
            tmp.writeBytes(clip.bytes)
            if (!tmp.renameTo(target)) {
                target.writeBytes(clip.bytes)
                tmp.delete()
            }
            trimCacheIfNeeded()
            true
        } catch (_: Throwable) {
            runCatching { tmp.delete() }
            false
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
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) LenaStudy/2.3")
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
        preset: VoicePreset?,
        systemVoiceName: String,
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
                    speakSystem(fallbackText, rate, accent, gen, strictOffline, preset, systemVoiceName)
                } else {
                    completeGen(gen, false)
                }
                true
            }
            mp.prepare()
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
                speakSystem(fallbackText, rate, accent, gen, strictOffline, preset, systemVoiceName)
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
        preset: VoicePreset?,
        systemVoiceName: String,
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
                pendingOffline = PendingUtterance(text, rate, accent, gen, strictOffline, preset, systemVoiceName)
                return
            }
            InitState.READY -> Unit
        }
        val engine = tts ?: run {
            completeGen(gen, false)
            return
        }
        val hasVoice = applySystemVoice(accent, preset, strictOffline, systemVoiceName)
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
            val effectivePitch = (preset?.pitch ?: 1.0f).coerceIn(0.6f, 1.4f)
            val effectiveRate = (rate * (preset?.rateMultiplier ?: 1.0f)).coerceIn(0.55f, 1.6f)
            engine.setPitch(effectivePitch)
            engine.setSpeechRate(effectiveRate)
            engine.stop()
            val code = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lena_$gen")
            if (code != TextToSpeech.SUCCESS) {
                if (generation.get() == gen) abandonFocus()
                completeGen(gen, false)
            }
        }
    }

    private fun cacheFileForKey(key: String, ext: String = "mp3"): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
        val hex = digest.take(12).joinToString("") { "%02x".format(Locale.US, it) }
        return File(cacheDir, "$hex.$ext")
    }

    private fun isCachedAudioFile(file: File): Boolean =
        (file.extension == "mp3" || file.extension == "wav") && file.name != "voice_reply_play.mp3"

    private fun trimCacheIfNeeded() {
        val files = cacheDir.listFiles()?.filter { isCachedAudioFile(it) } ?: return
        val maxFiles = 600
        val maxBytes = 40L * 1024L * 1024L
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
        val files = cacheDir.listFiles()?.filter { it.extension == "mp3" || it.extension == "wav" } ?: return 0 to 0L
        return files.size to files.sumOf { it.length() }
    }

    fun clearAudioCache(): Int {
        val files = cacheDir.listFiles()?.filter { it.extension == "mp3" || it.extension == "wav" } ?: return 0
        var deleted = 0
        for (f in files) {
            if (f.delete()) deleted++
        }
        return deleted
    }

    private fun speakKokoroStreaming(
        engine: KokoroTtsEngine,
        text: String,
        sid: Int,
        speed: Float,
        wavFile: File,
        gen: Long,
    ): Boolean {
        var localTrack: AudioTrack? = null
        var playedSamples = 0
        var trackSampleRate = 24000
        var streamedSuccess = false
        try {
            streamedSuccess = engine.synthesizeStreaming(
                text = text,
                sid = sid,
                speed = speed,
                targetWav = wavFile,
                shouldContinue = { generation.get() == gen },
                onChunk = { samples, sampleRate ->
                    if (generation.get() != gen) return@synthesizeStreaming false
                    val track = localTrack ?: run {
                        trackSampleRate = sampleRate
                        val minBuf = AudioTrack.getMinBufferSize(
                            sampleRate,
                            AudioFormat.CHANNEL_OUT_MONO,
                            AudioFormat.ENCODING_PCM_16BIT,
                        ).coerceAtLeast(4096)
                        val created = AudioTrack.Builder()
                            .setAudioAttributes(speechAttributes)
                            .setAudioFormat(
                                AudioFormat.Builder()
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                    .setSampleRate(sampleRate)
                                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                    .build(),
                            )
                            .setBufferSizeInBytes(minBuf * 2)
                            .setTransferMode(AudioTrack.MODE_STREAM)
                            .build()
                        val committed = synchronized(playerLock) {
                            if (generation.get() == gen && requestFocus()) {
                                mediaPlayer?.let { prev ->
                                    runCatching {
                                        if (prev.isPlaying) prev.stop()
                                        prev.release()
                                    }
                                }
                                mediaPlayer = null
                                streamingTrack = created
                                created.play()
                                true
                            } else {
                                false
                            }
                        }
                        if (!committed) {
                            runCatching { created.release() }
                            return@synthesizeStreaming false
                        }
                        localTrack = created
                        created
                    }

                    val pcm = ShortArray(samples.size) { i ->
                        (samples[i].coerceIn(-1.0f, 1.0f) * 32767.0f).toInt().coerceIn(-32768, 32767).toShort()
                    }
                    var offset = 0
                    while (offset < pcm.size && generation.get() == gen) {
                        val written = track.write(pcm, offset, pcm.size - offset, AudioTrack.WRITE_BLOCKING)
                        if (written <= 0) return@synthesizeStreaming false
                        offset += written
                        playedSamples += written
                    }
                    generation.get() == gen
                },
            )
            // 等待硬件缓冲尾音播完（仅当未被新请求打断时）
            val track = localTrack
            if (streamedSuccess && track != null && generation.get() == gen && playedSamples > 0) {
                runCatching {
                    track.stop()
                    val deadline = System.currentTimeMillis() + 6_000L
                    while (generation.get() == gen && System.currentTimeMillis() < deadline) {
                        val head = runCatching { track.playbackHeadPosition }.getOrDefault(playedSamples)
                        if (head >= playedSamples - (trackSampleRate / 25)) break
                        Thread.sleep(25L)
                    }
                }
            }
        } catch (_: Throwable) {
            streamedSuccess = false
        } finally {
            val track = localTrack
            if (track != null) {
                synchronized(playerLock) {
                    if (streamingTrack === track) {
                        streamingTrack = null
                    }
                }
                runCatching {
                    if (generation.get() != gen) {
                        track.pause()
                        track.flush()
                    }
                    track.stop()
                }
                runCatching { track.release() }
            }
            if (generation.get() == gen) {
                abandonFocus()
                if (streamedSuccess) completeGen(gen, true)
            }
        }
        return streamedSuccess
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
            // 仅 pause+flush+stop 立即静音并唤醒 write 阻塞，release 交由流式协程 finally 安全释放
            streamingTrack?.let { tr ->
                runCatching {
                    tr.pause()
                    tr.flush()
                    tr.stop()
                }
            }
        }
        runCatching { tts?.stop() }
        abandonFocus()
        _isSpeaking.value = false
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
