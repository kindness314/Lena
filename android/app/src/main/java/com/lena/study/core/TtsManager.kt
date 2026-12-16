package com.lena.study.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.os.Bundle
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
    private val completions = ConcurrentHashMap<Long, CompletableDeferred<Boolean>>()
    private val playerLock = Any()
    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()
    private val _speechMouthLevel = MutableStateFlow(0f)
    val speechMouthLevel: StateFlow<Float> = _speechMouthLevel.asStateFlow()

    // 与 playerLock 共享同一把锁，彻底杜绝播放控制与代际/口型状态间的锁顺序反转死锁
    private val lipSyncGate = Live2dSpeechLipSync.GenerationLipSyncGate(_isSpeaking, _speechMouthLevel, lock = playerLock)

    private fun currentGen(): Long = lipSyncGate.currentGen()

    private fun publishSpeechMouth(gen: Long, level: Float, jobToken: Long = 0L) {
        lipSyncGate.publishMouthIfCurrent(gen, level, jobToken)
    }

    @Volatile
    var onOfflineUnavailable: ((String) -> Unit)? = null

    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    @Volatile
    private var initState: InitState = InitState.PENDING
    @Volatile
    private var isShutdown: Boolean = false
    private val cacheTrimLock = Any()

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

    private var mediaPlayer: MediaPlayer? = null
    private var mediaPlayerTempFile: File? = null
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
            val dropped = synchronized(playerLock) {
                initState = InitState.FAILED
                pendingOffline.also { pendingOffline = null }
            }
            dropped?.let { completeGen(it.gen, false) }
            return
        }
        val pending = synchronized(playerLock) {
            if (isShutdown) return
            val engine = tts ?: return
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    val gen = utteranceId?.removePrefix("lena_")?.toLongOrNull() ?: return
                    val drv = lipSyncGate.systemDriverIfCurrent(gen) ?: return
                    drv.markStarted(System.nanoTime())
                    startSystemTimelineDriver(gen, drv)
                }

                override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                    val gen = utteranceId?.removePrefix("lena_")?.toLongOrNull() ?: return
                    val drv = lipSyncGate.systemDriverIfCurrent(gen) ?: return
                    val nowNs = System.nanoTime()
                    if (drv.onWordBoundary(start, end, nowNs)) {
                        publishSpeechMouth(gen, drv.sample(nowNs))
                    }
                }

                override fun onDone(utteranceId: String?) {
                    val gen = utteranceId?.removePrefix("lena_")?.toLongOrNull() ?: return
                    completeGen(gen, true)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    val gen = utteranceId?.removePrefix("lena_")?.toLongOrNull() ?: return
                    completeGen(gen, false)
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    val gen = utteranceId?.removePrefix("lena_")?.toLongOrNull() ?: return
                    completeGen(gen, false)
                }
            })
            applySystemVoice("us", preset = null, strictOffline = false, explicitVoiceName = "")
            initState = InitState.READY
            pendingOffline.also { pendingOffline = null }
        }
        if (pending != null && currentGen() == pending.gen) {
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
        val (deferred, effectiveSuccess) = synchronized(playerLock) {
            val closedCurrent = lipSyncGate.completeIfCurrent(gen) {
                abandonFocus()
            }
            completions.remove(gen) to (success && closedCurrent)
        }
        deferred?.complete(effectiveSuccess)
    }

    private fun extractWavRmsEnvelope(file: File, stepMs: Int = 40): FloatArray? = runCatching {
        if (!file.exists() || file.length() !in 44L..(16L * 1024L * 1024L)) return null
        val bytes = file.readBytes()
        if (bytes.size < 44) return null
        if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() || bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()) {
            return null
        }
        fun le16(off: Int): Int = (bytes[off].toInt() and 0xFF) or ((bytes[off + 1].toInt() and 0xFF) shl 8)
        fun le32U(off: Int): Long = (bytes[off].toLong() and 0xFFL) or
            ((bytes[off + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[off + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[off + 3].toLong() and 0xFFL) shl 24)
        var channels = 1
        var sampleRate = 24000
        var bitsPerSample = 16
        var dataOffset = -1
        var dataSize = 0
        var pos = 12L
        val totalLen = bytes.size.toLong()
        while (pos + 8L <= totalLen) {
            val posInt = pos.toInt()
            val id = String(bytes, posInt, 4, Charsets.US_ASCII)
            val chunkSize = le32U(posInt + 4)
            val body = pos + 8L
            if (id == "fmt " && body + 16L <= totalLen) {
                val bodyInt = body.toInt()
                channels = le16(bodyInt + 2).coerceIn(1, 8)
                sampleRate = le32U(bodyInt + 4).coerceIn(8000L, 192_000L).toInt()
                bitsPerSample = le16(bodyInt + 14)
            } else if (id == "data") {
                dataOffset = body.toInt()
                dataSize = minOf(chunkSize, totalLen - body).toInt()
                break
            }
            val padded = chunkSize + (chunkSize and 1L)
            if (padded < 0L || body + padded <= pos || body + padded > totalLen) break
            pos = body + padded
        }
        if (dataOffset < 0 || bitsPerSample != 16 || dataSize < 4) return null
        val frameBytes = channels * 2
        val totalFrames = dataSize / frameBytes
        val stepFrames = ((sampleRate.toLong() * stepMs.toLong()) / 1000L).coerceAtLeast(64L).toInt()
        val numSteps = ((totalFrames + stepFrames - 1) / stepFrames).coerceIn(1, 60_000)
        val env = FloatArray(numSteps)
        for (idx in 0 until numSteps) {
            val fStart = idx * stepFrames
            val fEnd = minOf(totalFrames, fStart + stepFrames)
            var sumSq = 0.0
            val count = (fEnd - fStart).coerceAtLeast(1)
            for (f in fStart until fEnd) {
                val off = dataOffset + f * frameBytes
                val sample = ((bytes[off].toInt() and 0xFF) or (bytes[off + 1].toInt() shl 8)).toFloat() / 32768f
                sumSq += (sample * sample).toDouble()
            }
            val rms = kotlin.math.sqrt(sumSq / count).toFloat()
            env[idx] = if (rms < 0.012f) 0f else ((rms - 0.012f) * 5.6f).coerceIn(0f, 1f)
        }
        env
    }.getOrNull()

    private fun abandonFocusIfCurrent(gen: Long) {
        lipSyncGate.runIfSessionActive(gen) { abandonFocus() }
    }

    private fun startMediaPlayerLipSync(mp: MediaPlayer, file: File, text: String, rate: Float, gen: Long) {
        val wavEnv = if (file.extension.equals("wav", ignoreCase = true)) extractWavRmsEnvelope(file, 40) else null
        val durationSec = runCatching { mp.duration / 1000f }.getOrDefault(0f)
        val timeline = if (wavEnv == null) Live2dSpeechLipSync.buildTimeline(text, rate, durationSec) else emptyList()
        lipSyncGate.installJobIfCurrent(gen, guard = { mediaPlayer === mp }) { jobToken ->
            scope.launch {
                while (lipSyncGate.isSessionActive(gen)) {
                    val posMs = synchronized(playerLock) {
                        if (mediaPlayer === mp) runCatching { if (mp.isPlaying) mp.currentPosition else -1 }.getOrDefault(-1) else -1
                    }
                    if (posMs < 0) break
                    val level = if (wavEnv != null) {
                        val idx = (posMs / 40).coerceIn(0, wavEnv.lastIndex)
                        wavEnv[idx]
                    } else {
                        Live2dSpeechLipSync.sampleTimeline(timeline, posMs / 1000f)
                    }
                    publishSpeechMouth(gen, level, jobToken)
                    kotlinx.coroutines.delay(25L)
                }
                publishSpeechMouth(gen, 0f, jobToken)
            }
        }
    }

    private fun startSystemTimelineDriver(gen: Long, driver: Live2dSpeechLipSync.HybridSpeechDriver) {
        lipSyncGate.installJobIfCurrent(gen, guard = { lipSyncGate.systemDriverIfCurrent(gen) === driver }) { jobToken ->
            scope.launch {
                while (lipSyncGate.isSessionActive(gen)) {
                    publishSpeechMouth(gen, driver.sample(System.nanoTime()), jobToken)
                    kotlinx.coroutines.delay(25L)
                }
                publishSpeechMouth(gen, 0f, jobToken)
            }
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
                    setCode == TextToSpeech.SUCCESS &&
                        !chosenVoice.isNetworkConnectionRequired &&
                        activeVoice != null &&
                        !activeVoice.isNetworkConnectionRequired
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
        val clean = text.trim().replace(Regex("\\s+"), " ").take(600)
        if (!enabled || clean.isEmpty()) return CompletableDeferred(false)
        val safeRate = rate.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE)
        val preset = VoicePresetCatalog.find(presetId)
        val (gen, deferred) = beginPlaybackSessionWithHandle(speaking = true) ?: return CompletableDeferred(false)
        val strictOffline = forceOffline || !onlineAudio

        scope.launch {
            if (currentGen() != gen) {
                completeGen(gen, false)
                return@launch
            }

            // 1) 若启用了全局自定义语音供应商（且非严格离线模式），优先走供应商 /audio/speech + 本地缓存
            if (!strictOffline && providerTts != null && providerTts.config.isConfigured()) {
                val providerCacheKey = "provider:${providerTts.config.baseUrl}:${providerTts.config.ttsModel}:${providerTts.voiceName}:$clean"
                val providerFile = cacheFileForKey(providerCacheKey, "mp3")
                val ready = if (providerFile.exists() && providerFile.length() >= 256L) {
                    true
                } else {
                    fetchProviderAudio(clean, providerTts, providerFile)
                }
                if (currentGen() != gen) {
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
                if (currentGen() != gen) {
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
            val downloaded = fetchStandardAudio(clean, accent, cacheFile, gen)
            if (currentGen() != gen) {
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
        val (gen, deferred) = beginPlaybackSessionWithHandle(speaking = true) ?: return CompletableDeferred(false)
        val safeRate = rate.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE)
        scope.launch {
            if (currentGen() != gen) {
                completeGen(gen, false)
                return@launch
            }
            val tmpFile = File(cacheDir, "voice_reply_${UUID.randomUUID()}.mp3")
            val written = runCatching {
                tmpFile.writeBytes(bytes)
                true
            }.getOrDefault(false)
            if (!written || currentGen() != gen) {
                runCatching { tmpFile.delete() }
                completeGen(gen, false)
                return@launch
            }
            playTempOnly(tmpFile, safeRate, gen, deleteAfter = true)
        }
        return deferred
    }

    private fun playTempOnly(file: File, rate: Float, gen: Long, deleteAfter: Boolean = false) {
        var localMp: MediaPlayer? = null
        val ok = try {
            val mp = MediaPlayer()
            localMp = mp
            mp.setAudioAttributes(speechAttributes)
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener { finished ->
                val tempToDelete = synchronized(playerLock) {
                    if (mediaPlayer === finished) {
                        mediaPlayer = null
                        mediaPlayerTempFile.also { mediaPlayerTempFile = null }
                    } else null
                }
                runCatching { finished.release() }
                if (deleteAfter) runCatching { (tempToDelete ?: file).delete() }
                completeGen(gen, true)
            }
            mp.setOnErrorListener { errored, _, _ ->
                val tempToDelete = synchronized(playerLock) {
                    if (mediaPlayer === errored) {
                        mediaPlayer = null
                        mediaPlayerTempFile.also { mediaPlayerTempFile = null }
                    } else null
                }
                runCatching { errored.release() }
                if (deleteAfter) runCatching { (tempToDelete ?: file).delete() }
                completeGen(gen, false)
                true
            }
            if (currentGen() != gen) {
                runCatching { mp.release() }
                if (deleteAfter) runCatching { file.delete() }
                completeGen(gen, false)
                return
            }
            mp.prepare()
            var committed = false
            synchronized(playerLock) {
                if (currentGen() == gen && requestFocus()) {
                    mediaPlayer?.let { prev ->
                        runCatching {
                            if (prev.isPlaying) prev.stop()
                            prev.release()
                        }
                    }
                    mediaPlayerTempFile?.let { staleTmp -> runCatching { staleTmp.delete() } }
                    mediaPlayer = mp
                    mediaPlayerTempFile = if (deleteAfter) file else null
                    mp.start()
                    if (abs(rate - 1.0f) > 0.02f) {
                        runCatching { mp.playbackParams = mp.playbackParams.setSpeed(rate) }
                    }
                    committed = true
                }
            }
            if (!committed) {
                runCatching { mp.release() }
                if (deleteAfter) runCatching { file.delete() }
                completeGen(gen, false)
                return
            }
            true
        } catch (_: Throwable) {
            runCatching { localMp?.release() }
            if (deleteAfter) runCatching { file.delete() }
            abandonFocusIfCurrent(gen)
            false
        }
        if (!ok) completeGen(gen, false)
    }

    private suspend fun fetchProviderAudio(text: String, req: ProviderTtsRequest, target: File): Boolean {
        val tmp = File(target.parentFile, "${target.name}.${UUID.randomUUID()}.tmp")
        return try {
            val client = VoiceClient(req.config, req.token)
            val clip = client.speech(text, voiceOverride = req.voiceName)
            if (clip.bytes.size < 256 || !hasValidAudioMagic(clip.bytes)) return false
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

    private fun fetchStandardAudio(text: String, accent: String, target: File, gen: Long): Boolean {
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
            if (currentGen() != gen) return false
            if (downloadMp3(urlStr, target, gen)) {
                trimCacheIfNeeded()
                return true
            }
        }
        return false
    }

    private fun downloadMp3(urlStr: String, target: File, gen: Long): Boolean {
        var conn: HttpURLConnection? = null
        val tmp = File(target.parentFile, "${target.name}.${UUID.randomUUID()}.tmp")
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 3500
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) LenaStudy/2.3")
            }
            if (conn.responseCode != 200) return false
            val ct = conn.contentType.orEmpty().lowercase()
            if (!ct.contains("audio") && !ct.contains("mpeg") && !ct.contains("octet-stream")) return false
            val maxAudioBytes = 1_500_000
            val declaredLen = conn.contentLengthLong
            if (declaredLen > maxAudioBytes.toLong()) return false
            val baos = ByteArrayOutputStream()
            conn.inputStream.use { ins ->
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    if (currentGen() != gen) return false
                    val r = ins.read(buf)
                    if (r <= 0) break
                    total += r
                    if (total > maxAudioBytes) return false
                    baos.write(buf, 0, r)
                }
            }
            val bytes = baos.toByteArray()
            if (bytes.size < 512 || !hasValidAudioMagic(bytes)) return false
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
        if (currentGen() != gen) {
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
                    }
                }
                runCatching { finished.release() }
                completeGen(gen, true)
            }
            mp.setOnErrorListener { errored, _, _ ->
                synchronized(playerLock) {
                    if (mediaPlayer === errored) {
                        mediaPlayer = null
                    }
                }
                runCatching { errored.release() }
                if (currentGen() == gen) {
                    speakSystem(fallbackText, rate, accent, gen, strictOffline, preset, systemVoiceName)
                } else {
                    completeGen(gen, false)
                }
                true
            }
            if (currentGen() != gen) {
                runCatching { mp.release() }
                completeGen(gen, false)
                return
            }
            mp.prepare()
            var committed = false
            synchronized(playerLock) {
                if (currentGen() == gen && requestFocus()) {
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
            startMediaPlayerLipSync(mp, file, fallbackText, rate, gen)
            true
        } catch (_: Throwable) {
            runCatching { localMp?.release() }
            abandonFocusIfCurrent(gen)
            false
        }

        if (!started) {
            runCatching { file.delete() }
            if (currentGen() == gen) {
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
        if (currentGen() != gen) {
            completeGen(gen, false)
            return
        }
        val stateSnapshot = synchronized(playerLock) {
            if (isShutdown || currentGen() != gen) return@synchronized null
            if (initState == InitState.PENDING) {
                pendingOffline = PendingUtterance(text, rate, accent, gen, strictOffline, preset, systemVoiceName)
            }
            initState
        }
        if (stateSnapshot == null) {
            completeGen(gen, false)
            return
        }
        when (stateSnapshot) {
            InitState.FAILED -> {
                onOfflineUnavailable?.invoke("本机系统语音引擎初始化失败，无法离线朗读")
                completeGen(gen, false)
                return
            }
            InitState.PENDING -> return
            InitState.READY -> Unit
        }
        val engine = tts ?: run {
            completeGen(gen, false)
            return
        }
        var offlineMissing = false
        synchronized(playerLock) {
            if (currentGen() != gen) {
                completeGen(gen, false)
                return
            }
            val hasVoice = applySystemVoice(accent, preset, strictOffline, systemVoiceName)
            if (!hasVoice && strictOffline) {
                offlineMissing = true
            } else {
                if (!requestFocus()) {
                    completeGen(gen, false)
                    return
                }
                val effectivePitch = (preset?.pitch ?: 1.0f).coerceIn(0.6f, 1.4f)
                val effectiveRate = (rate * (preset?.rateMultiplier ?: 1.0f)).coerceIn(0.55f, 1.6f)
                if (!lipSyncGate.setSystemDriverIfCurrent(gen, Live2dSpeechLipSync.HybridSpeechDriver(text, effectiveRate))) {
                    completeGen(gen, false)
                    return
                }
                engine.setPitch(effectivePitch)
                engine.setSpeechRate(effectiveRate)
                engine.stop()
                val speakParams = if (strictOffline) {
                    Bundle().apply {
                        putString(TextToSpeech.Engine.KEY_FEATURE_NETWORK_SYNTHESIS, "false")
                    }
                } else {
                    null
                }
                val code = engine.speak(text, TextToSpeech.QUEUE_FLUSH, speakParams, "lena_$gen")
                if (code != TextToSpeech.SUCCESS) {
                    completeGen(gen, false)
                }
            }
        }
        if (offlineMissing) {
            onOfflineUnavailable?.invoke("本机未安装英文离线语音包，请在系统设置中下载英语离线语音")
            completeGen(gen, false)
        }
    }

    private fun cacheFileForKey(key: String, ext: String = "mp3"): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
        val hex = digest.take(12).joinToString("") { "%02x".format(Locale.US, it) }
        return File(cacheDir, "$hex.$ext")
    }

    private fun isCachedAudioFile(file: File): Boolean =
        (file.extension == "mp3" || file.extension == "wav") && !file.name.startsWith("voice_reply_")

    private fun trimCacheIfNeeded() {
        synchronized(cacheTrimLock) {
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
        val rmsFrames = java.util.Collections.synchronizedList(ArrayList<Float>())
        var chunkSamplesPerFrame = 960
        var rmsAcc: Live2dSpeechLipSync.StreamingRmsAccumulator? = null
        try {
            streamedSuccess = engine.synthesizeStreaming(
                text = text,
                sid = sid,
                speed = speed,
                targetWav = wavFile,
                shouldContinue = { currentGen() == gen },
                onChunk = { samples, sampleRate ->
                    if (currentGen() != gen) return@synthesizeStreaming false
                    val track = localTrack ?: run {
                        trackSampleRate = sampleRate
                        chunkSamplesPerFrame = (sampleRate * 40 / 1000).coerceAtLeast(128)
                        rmsAcc = Live2dSpeechLipSync.StreamingRmsAccumulator(chunkSamplesPerFrame)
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
                            if (currentGen() == gen && requestFocus()) {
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
                        lipSyncGate.installJobIfCurrent(gen, guard = { streamingTrack === created }) { jobToken ->
                            scope.launch {
                                while (lipSyncGate.isSessionActive(gen)) {
                                    val head = synchronized(playerLock) {
                                        if (streamingTrack === created) runCatching { created.playbackHeadPosition }.getOrDefault(-1) else -1
                                    }
                                    if (head < 0) break
                                    val frameIdx = head / chunkSamplesPerFrame
                                    val level = synchronized(rmsFrames) {
                                        if (frameIdx in 0 until rmsFrames.size) rmsFrames[frameIdx] else 0f
                                    }
                                    publishSpeechMouth(gen, level, jobToken)
                                    kotlinx.coroutines.delay(25L)
                                }
                                publishSpeechMouth(gen, 0f, jobToken)
                            }
                        }
                        created
                    }

                    // 跨流式音频块连续累计精确 40ms PCM 窗口，彻底消除任意分块边界带来的口型时间漂移
                    rmsAcc?.let { acc ->
                        synchronized(rmsFrames) { acc.append(samples, rmsFrames) }
                    }

                    val pcm = ShortArray(samples.size) { i ->
                        (samples[i].coerceIn(-1.0f, 1.0f) * 32767.0f).toInt().coerceIn(-32768, 32767).toShort()
                    }
                    var offset = 0
                    while (offset < pcm.size && currentGen() == gen) {
                        val written = track.write(pcm, offset, pcm.size - offset, AudioTrack.WRITE_BLOCKING)
                        if (written <= 0) return@synthesizeStreaming false
                        offset += written
                        playedSamples += written
                    }
                    currentGen() == gen
                },
            )
            // 流式合成结束时统一冲刷最后不足一窗的尾部样本
            rmsAcc?.let { acc ->
                synchronized(rmsFrames) { acc.flush(rmsFrames) }
            }
            // 等待硬件缓冲尾音播完（仅当未被新请求打断时）
            val track = localTrack
            if (streamedSuccess && track != null && currentGen() == gen && playedSamples > 0) {
                runCatching {
                    track.stop()
                    val deadline = System.currentTimeMillis() + 6_000L
                    var lastHead = -1
                    var stagnantTicks = 0
                    while (currentGen() == gen && System.currentTimeMillis() < deadline) {
                        val playState = runCatching { track.playState }.getOrDefault(AudioTrack.PLAYSTATE_STOPPED)
                        val head = runCatching { track.playbackHeadPosition }.getOrDefault(playedSamples)
                        if (head >= playedSamples - (trackSampleRate / 25)) break
                        if (playState == AudioTrack.PLAYSTATE_STOPPED && (head == 0 || head == lastHead)) {
                            if (++stagnantTicks >= 3) break
                        } else {
                            stagnantTicks = 0
                        }
                        lastHead = head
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
                    if (currentGen() != gen) {
                        track.pause()
                        track.flush()
                    }
                    track.stop()
                }
                runCatching { track.release() }
            }
            if (streamedSuccess) {
                completeGen(gen, true)
            } else {
                abandonFocusIfCurrent(gen)
            }
        }
        return streamedSuccess
    }

    private fun beginPlaybackSessionWithHandle(speaking: Boolean): Pair<Long, CompletableDeferred<Boolean>>? =
        synchronized(playerLock) {
            if (isShutdown) return@synchronized null
            val gen = beginPlaybackSession(speaking = speaking)
            val deferred = CompletableDeferred<Boolean>()
            completions[gen] = deferred
            gen to deferred
        }

    /** 原子化推进代际并停止旧播放，确保并发 speak / playAudioBytes / stop / shutdown 严格单调无乱序回退。 */
    private fun beginPlaybackSession(speaking: Boolean): Long =
        lipSyncGate.beginNewGeneration(speaking = speaking) {
            pendingOffline = null
            synchronized(playerLock) {
                mediaPlayer?.let { mp ->
                    runCatching {
                        if (mp.isPlaying) mp.stop()
                        mp.release()
                    }
                }
                mediaPlayer = null
                mediaPlayerTempFile?.let { tmp -> runCatching { tmp.delete() } }
                mediaPlayerTempFile = null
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
            failAllPendingCompletions()
        }

    fun stop() {
        beginPlaybackSession(speaking = false)
    }

    fun shutdown() {
        synchronized(playerLock) {
            isShutdown = true
            initState = InitState.FAILED
            pendingOffline = null
        }
        beginPlaybackSession(speaking = false)
        val engine = synchronized(playerLock) {
            tts.also { tts = null }
        }
        runCatching { engine?.shutdown() }
        scope.cancel()
    }
}
