package com.lena.study.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.lena.study.R
import com.lena.study.core.*
import com.lena.study.ui.SecureDialogOverlayGuard
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private val FALLBACK_SHADOW_LINES = listOf(
    "Could we go over that point one more time before the meeting starts?" to "开会前我们能把那一点再过一遍吗？",
    "I took the early train so I would have time for a quiet coffee." to "我搭了早班车，好留点时间安静喝杯咖啡。",
    "Even a five-minute conversation in English makes a real difference." to "哪怕只是五分钟的英文对话，日积月累也很有帮助。",
    "The rain cleared up just as we stepped out of the library." to "我们刚走出图书馆，雨就停了。",
)

@Composable
fun VoiceChatPane(
    vm: LenaViewModel,
    ui: LenaUiState,
    canvasBg: Color,
    selfBubbleBg: Color,
    selfBubbleFg: Color,
    showConfigDialog: Boolean,
    onShowConfigDialogChange: (Boolean) -> Unit,
    onRequestAudioPermission: ((Boolean) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val cancelThresholdPx = with(density) { 64.dp.toPx() }
    val listState = rememberLazyListState()

    val isConfigured = ui.voiceConfig.isConfigured()
    val isBusy = ui.voiceBusyLabel != null
    val turnLimitReached = ui.voiceTurns.size >= VOICE_TURN_LIMIT

    var draft by rememberSaveable { mutableStateOf("") }
    var hint by rememberSaveable { mutableStateOf("") }
    var showHintField by rememberSaveable { mutableStateOf(false) }
    var showShadowWarmup by rememberSaveable { mutableStateOf(!isConfigured) }

    // 离线跟读热身例句池
    val shadowPool = remember(ui.sentences, ui.chatExamples) {
        val fromBook = buildList {
            for (list in ui.sentences.values) {
                for (pair in list) {
                    val en = pair.getOrNull(0)?.trim().orEmpty()
                    val zh = pair.getOrNull(1)?.trim().orEmpty()
                    if (en.length in 24..140) add(en to zh)
                    if (size >= 40) break
                }
                if (size >= 40) break
            }
            if (isEmpty()) {
                for (list in ui.chatExamples.values) {
                    for (ex in list) {
                        if (ex.en.length in 20..140) add(ex.en to ex.zh)
                        if (size >= 40) break
                    }
                    if (size >= 40) break
                }
            }
        }
        fromBook.ifEmpty { FALLBACK_SHADOW_LINES }
    }
    var shadowIdx by rememberSaveable { mutableIntStateOf(0) }
    val currentShadow = shadowPool[shadowIdx % shadowPool.size]

    // 离线跟读录音与回放
    var shadowRecording by remember { mutableStateOf(false) }
    var shadowHasClip by remember { mutableStateOf(false) }
    var shadowPlaying by remember { mutableStateOf(false) }
    val shadowFile = remember(context) { File(context.cacheDir, "lena_voice_warmup.m4a") }
    var shadowRecorderRef by remember { mutableStateOf<MediaRecorder?>(null) }
    var shadowPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    // 语音对话录音与本机语音转文字（SpeechRecognizer / 供应商 Whisper 双轨）
    var voiceRecording by remember { mutableStateOf(false) }
    var voiceHoldMode by remember { mutableStateOf(false) }
    var voiceSlideCancelArmed by remember { mutableStateOf(false) }
    var providerRecSessionGen by remember { mutableLongStateOf(0L) }
    var livePartialTranscript by remember { mutableStateOf("") }
    val voiceRecFile = remember(context) { File(context.cacheDir, "lena_voice_turn.m4a") }
    var voiceRecorderRef by remember { mutableStateOf<MediaRecorder?>(null) }
    var speechRecognizerRef by remember { mutableStateOf<SpeechRecognizer?>(null) }
    val useDeviceStt = ui.voiceConfig.sttSource != "provider" || ui.voiceConfig.sttModel.isBlank()

    fun stopShadowRecorder() {
        shadowRecorderRef?.let { r ->
            runCatching { r.stop() }
            runCatching { r.release() }
        }
        shadowRecorderRef = null
        shadowRecording = false
        shadowHasClip = shadowFile.exists() && shadowFile.length() > 512L
    }

    fun stopShadowPlayer() {
        shadowPlayerRef?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        shadowPlayerRef = null
        shadowPlaying = false
    }

    var voiceScreenActive by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        onDispose { voiceScreenActive = false }
    }

    fun handleTranscribedText(recognized: String, allowAutoSend: Boolean = true) {
        if (!voiceScreenActive) return
        val clean = recognized.trim()
        if (clean.isEmpty()) return
        val combined = listOf(draft.trim(), clean).filter { it.isNotEmpty() }.joinToString(" ")
        if (combined.length > VOICE_DRAFT_LIMIT) {
            vm.showToast("草稿已超过 $VOICE_DRAFT_LIMIT 字上限，请先发送或缩短后再说")
            return
        }
        draft = combined
        // 实时读取 ViewModel 最新开关，避免转写期间关闭「说完自动发AI」仍按旧闭包自动上传
        if (allowAutoSend && vm.isAutoSendAfterSttEnabled()) {
            vm.sendVoiceChat(combined, autoPlayReply = true, onSent = { draft = "" })
        }
    }

    fun destroyDeviceRecognizer() {
        speechRecognizerRef?.let { sr ->
            runCatching { sr.cancel() }
            runCatching { sr.destroy() }
        }
        speechRecognizerRef = null
        livePartialTranscript = ""
    }

    fun cancelVoiceRecorder(reason: String? = null) {
        destroyDeviceRecognizer()
        voiceRecorderRef?.let { r ->
            runCatching { r.stop() }
            runCatching { r.release() }
        }
        voiceRecorderRef = null
        voiceRecording = false
        voiceHoldMode = false
        voiceSlideCancelArmed = false
        runCatching { voiceRecFile.delete() }
        if (reason != null) vm.showToast(reason)
    }

    fun finishVoiceRecorderAndTranscribe() {
        val sr = speechRecognizerRef
        if (sr != null) {
            // 本机 SpeechRecognizer 停止收音并等待 onResults 回调
            voiceRecording = false
            voiceHoldMode = false
            voiceSlideCancelArmed = false
            runCatching { sr.stopListening() }
            return
        }
        val rec = voiceRecorderRef ?: return
        runCatching { rec.stop() }
        runCatching { rec.release() }
        voiceRecorderRef = null
        voiceRecording = false
        voiceHoldMode = false
        voiceSlideCancelArmed = false
        if (!voiceRecFile.exists() || voiceRecFile.length() < 512L) {
            runCatching { voiceRecFile.delete() }
            vm.showToast("没有录到清晰音频，请按住稍长一点重试")
            return
        }
        val capturedGen = providerRecSessionGen
        if (capturedGen != vm.currentVoiceSessionGen()) {
            runCatching { voiceRecFile.delete() }
            vm.showToast("语音会话或隐私设置已变更，已丢弃旧录音")
            return
        }
        vm.transcribeVoiceFile(voiceRecFile, hint, expectedSessionGen = capturedGen) { text ->
            handleTranscribedText(text)
        }
    }

    fun startMediaRecorder(target: File, onReady: (MediaRecorder) -> Unit, onFail: (Throwable) -> Unit) {
        var created: MediaRecorder? = null
        runCatching {
            if (target.exists()) target.delete()
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            created = rec
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioSamplingRate(22050)
            rec.setAudioEncodingBitRate(48000)
            rec.setOutputFile(target.absolutePath)
            rec.prepare()
            rec.start()
            onReady(rec)
        }.onFailure { err ->
            runCatching { created?.release() }
            onFail(err)
        }
    }

    fun startShadowRecording() {
        cancelVoiceRecorder()
        stopShadowRecorder()
        stopShadowPlayer()
        vm.stopTts()
        startMediaRecorder(
            target = shadowFile,
            onReady = { rec ->
                shadowRecorderRef = rec
                shadowRecording = true
                shadowHasClip = false
            },
            onFail = { err ->
                vm.showToast("无法启动录音：${err.message ?: "请检查麦克风权限"}")
            },
        )
    }

    fun playShadowClip() {
        if (!shadowFile.exists() || shadowFile.length() <= 512L) {
            vm.showToast("请先点「录一句对照」录下你的跟读")
            return
        }
        stopShadowRecorder()
        stopShadowPlayer()
        vm.stopTts()
        var created: MediaPlayer? = null
        runCatching {
            val mp = MediaPlayer()
            created = mp
            mp.setDataSource(shadowFile.absolutePath)
            mp.setOnCompletionListener { stopShadowPlayer() }
            mp.setOnErrorListener { _, _, _ ->
                stopShadowPlayer()
                true
            }
            mp.prepare()
            mp.start()
            shadowPlayerRef = mp
            shadowPlaying = true
        }.onFailure {
            runCatching { created?.release() }
            stopShadowPlayer()
            vm.showToast("回放失败，请重新录制")
        }
    }

    fun startDeviceSpeechRecognition(asHold: Boolean) {
        val strictOffline = ui.nativePrefs.strictOfflineVoice
        if (strictOffline) {
            val onDeviceOk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            if (!onDeviceOk) {
                vm.showToast("已开启离线隐私模式，当前系统不支持纯端侧离线语音识别，请直接输入英文")
                return
            }
        } else if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            if (ui.voiceConfig.sttModel.isNotBlank()) {
                vm.showToast("本机无系统语音识别服务，已自动切用供应商转写")
                val startedGen = vm.currentVoiceSessionGen()
                startMediaRecorder(
                    target = voiceRecFile,
                    onReady = { rec ->
                        providerRecSessionGen = startedGen
                        voiceRecorderRef = rec
                        voiceRecording = true
                        voiceHoldMode = asHold
                        voiceSlideCancelArmed = false
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onFail = { err -> vm.showToast("无法启动麦克风：${err.message ?: "请检查权限"}") },
                )
            } else {
                vm.showToast("本机未安装语音识别服务，请在「供应商」填写转写模型或直接输入英文")
            }
            return
        }
        destroyDeviceRecognizer()
        val recognizer = if (strictOffline && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
        val recSessionGen = vm.currentVoiceSessionGen()
        speechRecognizerRef = recognizer
        livePartialTranscript = ""
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                if (recSessionGen != vm.currentVoiceSessionGen() || speechRecognizerRef !== recognizer) return
                voiceRecording = false
                voiceHoldMode = false
            }

            override fun onError(error: Int) {
                if (recSessionGen != vm.currentVoiceSessionGen() || speechRecognizerRef !== recognizer) {
                    runCatching { recognizer.destroy() }
                    return
                }
                val partial = livePartialTranscript.trim()
                destroyDeviceRecognizer()
                voiceRecording = false
                voiceHoldMode = false
                voiceSlideCancelArmed = false
                if (partial.isNotEmpty()) {
                    // 识别异常中断时仅回填草稿，绝不把残句自动发给 AI
                    handleTranscribedText(partial, allowAutoSend = false)
                    vm.showToast("识别中断，已将听到的内容回填草稿")
                } else if (error != SpeechRecognizer.ERROR_CLIENT) {
                    val hintMsg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "没听清英文，请靠近麦克风重试"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "系统语音识别网络不可用，可切用供应商转写"
                        else -> "本机语音识别未成功（代码 $error），可重试或切换供应商转写"
                    }
                    vm.showToast(hintMsg)
                }
            }

            override fun onResults(results: Bundle?) {
                if (recSessionGen != vm.currentVoiceSessionGen() || speechRecognizerRef !== recognizer) {
                    runCatching { recognizer.destroy() }
                    return
                }
                val finalText = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                val partialFallback = livePartialTranscript.trim()
                destroyDeviceRecognizer()
                voiceRecording = false
                voiceHoldMode = false
                voiceSlideCancelArmed = false
                if (finalText.isNotEmpty()) {
                    handleTranscribedText(finalText, allowAutoSend = true)
                } else if (partialFallback.isNotEmpty()) {
                    handleTranscribedText(partialFallback, allowAutoSend = false)
                    vm.showToast("识别结果不完整，已回填草稿请确认后发送")
                } else {
                    vm.showToast("未识别到英文内容，请重试")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (recSessionGen != vm.currentVoiceSessionGen() || speechRecognizerRef !== recognizer) return
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotEmpty()) livePartialTranscript = partial
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            val langTag = if (ui.state.settings.accent == "gb") "en-GB" else "en-US"
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (ui.nativePrefs.strictOfflineVoice) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
        runCatching {
            recognizer.startListening(intent)
            voiceRecording = true
            voiceHoldMode = asHold
            voiceSlideCancelArmed = false
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }.onFailure { err ->
            destroyDeviceRecognizer()
            vm.showToast("启动本机语音识别失败：${err.message ?: "请切换供应商转写"}")
        }
    }

    fun startVoiceTurnRecording(asHold: Boolean) {
        if (!isConfigured) {
            onShowConfigDialogChange(true)
            return
        }
        if (isBusy || turnLimitReached) return
        stopShadowRecorder()
        stopShadowPlayer()
        cancelVoiceRecorder()
        vm.stopTts()
        val alreadyHasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        onRequestAudioPermission { granted ->
            if (!granted) {
                vm.showToast("需要麦克风权限才能进行语音对话录音")
                return@onRequestAudioPermission
            }
            if (asHold && !alreadyHasPermission) {
                // 首次按住触发系统权限弹窗时手指已离开按钮，严禁在授权回调里自动开启长按录音造成漏录/卡死
                vm.showToast("麦克风权限已授予，请重新按住或点击说话")
                return@onRequestAudioPermission
            }
            if (useDeviceStt) {
                startDeviceSpeechRecognition(asHold)
            } else if (ui.nativePrefs.strictOfflineVoice) {
                vm.showToast("已开启离线隐私模式，禁止上传录音到外部语音供应商，请切回本机识别或手动输入")
            } else {
                val startedGen = vm.currentVoiceSessionGen()
                startMediaRecorder(
                    target = voiceRecFile,
                    onReady = { rec ->
                        providerRecSessionGen = startedGen
                        voiceRecorderRef = rec
                        voiceRecording = true
                        voiceHoldMode = asHold
                        voiceSlideCancelArmed = false
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onFail = { err ->
                        vm.showToast("无法启动麦克风：${err.message ?: "请检查权限"}")
                    },
                )
            }
        }
    }

    // 录音时长保护上限（热身 30s，对话 60s）
    LaunchedEffect(shadowRecording) {
        if (shadowRecording) {
            delay(30_000L)
            if (shadowRecording) {
                stopShadowRecorder()
                vm.showToast("跟读录音已达 30 秒上限，已自动保存")
            }
        }
    }
    LaunchedEffect(voiceRecording) {
        if (voiceRecording) {
            delay(VOICE_RECORDING_SECONDS * 1000L)
            if (voiceRecording) {
                vm.showToast("已达 $VOICE_RECORDING_SECONDS 秒上限，正在自动转写…")
                finishVoiceRecorderAndTranscribe()
            }
        }
    }

    LaunchedEffect(ui.voiceTurns.size) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                stopShadowRecorder()
                stopShadowPlayer()
                cancelVoiceRecorder()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stopShadowRecorder()
            stopShadowPlayer()
            cancelVoiceRecorder()
            runCatching { shadowFile.delete() }
            runCatching { voiceRecFile.delete() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        // 顶部状态与供应商入口栏
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val providerTitle = if (isConfigured) {
                        val origin = voiceOriginOf(ui.voiceConfig.baseUrl)
                        val verifiedTag = if (ui.voiceChatVerified) "已测试" else "未测试"
                        "$origin · $verifiedTag"
                    } else {
                        "未配置语音供应商（可先离线跟读热身）"
                    }
                    Text(
                        text = providerTitle,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    val detailLine = buildString {
                        if (isConfigured) {
                            append("模型 ${ui.voiceConfig.chatModel} · 音色 ${vm.activeVoiceForDialog()}")
                            if (ui.voiceHasSavedToken) append(" · 令牌已加密保存")
                            else if (ui.voiceHasTokenInMemory) append(" · 令牌仅存内存")
                        } else {
                            append("支持任意 HTTP/HTTPS 的 OpenAI 兼容接口")
                        }
                    }
                    Text(
                        text = detailLine,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (ui.voiceTurns.isNotEmpty()) {
                    TextButton(
                        enabled = !isBusy && !voiceRecording,
                        onClick = { vm.clearVoiceConversation() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) { Text("新对话") }
                }
                OutlinedButton(
                    onClick = { onShowConfigDialogChange(true) },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("供应商")
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 离线跟读热身卡片（未配 API 始终可见，已配 API 可折叠）
            item(key = "warmup") {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "离线跟读热身（零门槛，无需 API）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (isConfigured) {
                                TextButton(
                                    onClick = { showShadowWarmup = !showShadowWarmup },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Text(if (showShadowWarmup) "收起" else "展开")
                                }
                            }
                        }
                        if (showShadowWarmup || !isConfigured) {
                            ClickableVoiceSentence(
                                sentence = currentShadow.first,
                                contextZh = currentShadow.second.ifBlank { null },
                                ui = ui,
                                vm = vm,
                            )
                            if (currentShadow.second.isNotBlank()) {
                                Text(
                                    text = currentShadow.second,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = { vm.speak(currentShadow.first) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Icon(painterResource(R.drawable.ic_volume), contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("示范")
                                }
                                Button(
                                    onClick = {
                                        if (shadowRecording) {
                                            stopShadowRecorder()
                                        } else {
                                            onRequestAudioPermission { granted ->
                                                if (granted) startShadowRecording()
                                                else vm.showToast("需要麦克风权限才能录跟读对比")
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Text(if (shadowRecording) "停止" else "录一句对照")
                                }
                                if (shadowHasClip && !shadowRecording) {
                                    FilledTonalButton(
                                        onClick = { if (shadowPlaying) stopShadowPlayer() else playShadowClip() },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Text(if (shadowPlaying) "停" else "回放")
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        stopShadowRecorder()
                                        stopShadowPlayer()
                                        shadowIdx++
                                        shadowHasClip = false
                                    },
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "换一句")
                                }
                            }
                        }
                    }
                }
            }

            if (isConfigured && ui.voiceTurns.isEmpty()) {
                item(key = "voice_welcome") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("Lena · 语音口语伙伴", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "长按下方「按住说话」（上滑取消），或直接输入英文发给我。回复中的任意英文单词都可以点击查释义并加入词单。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            itemsIndexed(ui.voiceTurns, key = { idx, _ -> "vturn_$idx" }) { idx, (userText, replyText) ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // 用户英文气泡
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Surface(
                            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 4.dp, bottomStart = 12.dp, bottomEnd = 12.dp),
                            color = selfBubbleBg,
                            modifier = Modifier.widthIn(max = 290.dp),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                Text(
                                    text = userText,
                                    color = selfBubbleFg,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif),
                                )
                            }
                        }
                    }
                    // Lena 回复气泡（支持点词查词卡 + 播放供应商语音）
                    Surface(
                        shape = RoundedCornerShape(topStart = 4.dp, topEnd = 12.dp, bottomStart = 12.dp, bottomEnd = 12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth(0.92f),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Lena · 第 ${idx + 1}/$VOICE_TURN_LIMIT 轮",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                FilledTonalButton(
                                    enabled = !isBusy && !voiceRecording,
                                    onClick = { vm.playVoiceReply(replyText) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Icon(painterResource(R.drawable.ic_volume), contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("播放回复", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            ClickableVoiceSentence(
                                sentence = replyText,
                                contextZh = null,
                                ui = ui,
                                vm = vm,
                            )
                        }
                    }
                }
            }

            if (ui.voiceCachedTokens != null || ui.voiceAudioStats.entries > 0) {
                item(key = "voice_stats") {
                    val parts = buildList {
                        ui.voiceCachedTokens?.let { add("提示词缓存命中 $it tokens") }
                        if (ui.voiceAudioStats.entries > 0) {
                            val mb = String.format(Locale.US, "%.1f MB", ui.voiceAudioStats.bytes / (1024.0 * 1024.0))
                            add("回复语音缓存 ${ui.voiceAudioStats.entries} 条（$mb，命中 ${ui.voiceAudioStats.hits} 次）")
                        }
                    }
                    Text(
                        text = parts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }

        // 底部口语输入与按住说话坞站
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.imePadding()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (livePartialTranscript.isNotBlank()) {
                    Text(
                        text = "实时听写：$livePartialTranscript",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                    )
                } else if (ui.voiceBusyLabel != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(ui.voiceBusyLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                } else if (ui.voiceStatusText.isNotBlank()) {
                    Text(
                        text = ui.voiceStatusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }

                // 一键切换：语音转文字源 / 转写后自动发 AI / AI 回复播报源
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = useDeviceStt,
                        onClick = {
                            if (useDeviceStt && ui.nativePrefs.strictOfflineVoice) {
                                vm.showToast("离线隐私模式已开启，禁止切换为供应商转写")
                                return@FilterChip
                            }
                            val next = if (useDeviceStt) "provider" else "device"
                            vm.updateVoiceModePrefs { it.copy(sttSource = next) }
                        },
                        label = { Text(if (useDeviceStt) "转字:本机" else "转字:供应商", style = MaterialTheme.typography.labelSmall) },
                    )
                    FilterChip(
                        selected = ui.voiceConfig.autoSendAfterStt,
                        onClick = {
                            vm.updateVoiceModePrefs { it.copy(autoSendAfterStt = !it.autoSendAfterStt) }
                        },
                        label = { Text(if (ui.voiceConfig.autoSendAfterStt) "说完自动发AI" else "先改草稿", style = MaterialTheme.typography.labelSmall) },
                    )
                    FilterChip(
                        selected = ui.voiceConfig.replyTtsSource != "provider",
                        onClick = {
                            if (ui.voiceConfig.replyTtsSource != "provider" && ui.nativePrefs.strictOfflineVoice) {
                                vm.showToast("离线隐私模式已开启，禁止切换为供应商播报")
                                return@FilterChip
                            }
                            val next = if (ui.voiceConfig.replyTtsSource == "provider") "local" else "provider"
                            vm.updateVoiceModePrefs { it.copy(replyTtsSource = next) }
                        },
                        label = { Text(if (ui.voiceConfig.replyTtsSource == "provider") "播报:供应商" else "播报:本地音色", style = MaterialTheme.typography.labelSmall) },
                    )
                }

                if (showHintField) {
                    OutlinedTextField(
                        value = hint,
                        onValueChange = { if (it.length <= VOICE_HINT_LIMIT) hint = it },
                        singleLine = true,
                        label = { Text("转写提示词（可选，如话题词/人名）") },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodySmall,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { if (it.length <= VOICE_DRAFT_LIMIT) draft = it },
                        enabled = isConfigured && !isBusy && !turnLimitReached,
                        placeholder = {
                            Text(
                                when {
                                    !isConfigured -> "请先点右上角「供应商」配置接口"
                                    turnLimitReached -> "已达 $VOICE_TURN_LIMIT 轮，点「新对话」继续"
                                    else -> "录音自动转写或直接输入英文…"
                                },
                            )
                        },
                        maxLines = 3,
                        modifier = Modifier.weight(1f),
                    )
                    FilledIconButton(
                        enabled = isConfigured && !isBusy && !voiceRecording && !turnLimitReached && draft.isNotBlank(),
                        onClick = {
                            val text = draft.trim()
                            vm.sendVoiceChat(text, autoPlayReply = true) {
                                draft = ""
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "发送英文")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // 按住说话 / 短按切换录音按钮（上滑 >= 64dp 取消）
                    val holdBg = when {
                        voiceSlideCancelArmed -> MaterialTheme.colorScheme.errorContainer
                        voiceRecording -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    }
                    val holdFg = when {
                        voiceSlideCancelArmed -> MaterialTheme.colorScheme.onErrorContainer
                        voiceRecording -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    val latestConfigured by rememberUpdatedState(isConfigured)
                    val latestBusy by rememberUpdatedState(isBusy)
                    val latestLimitReached by rememberUpdatedState(turnLimitReached)
                    val latestRecording by rememberUpdatedState(voiceRecording)
                    val latestHoldMode by rememberUpdatedState(voiceHoldMode)
                    val latestStartRecording by rememberUpdatedState { asHold: Boolean -> startVoiceTurnRecording(asHold) }
                    val latestFinishRecording by rememberUpdatedState { finishVoiceRecorderAndTranscribe() }
                    val latestCancelRecording by rememberUpdatedState { reason: String? -> cancelVoiceRecorder(reason) }
                    val latestOpenConfig by rememberUpdatedState { onShowConfigDialogChange(true) }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isConfigured && !isBusy && !turnLimitReached) holdBg else MaterialTheme.colorScheme.surfaceVariant)
                            .pointerInput(cancelThresholdPx) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    if (!latestConfigured) {
                                        latestOpenConfig()
                                        return@awaitEachGesture
                                    }
                                    if (latestBusy || latestLimitReached) return@awaitEachGesture
                                    if (latestRecording && !latestHoldMode) {
                                        // 处于点按录音模式，再次点按即结束并转写
                                        latestFinishRecording()
                                        return@awaitEachGesture
                                    }
                                    val startY = down.position.y
                                    val startTime = System.currentTimeMillis()
                                    latestStartRecording(true)
                                    var canceled = false
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) {
                                            val heldMs = System.currentTimeMillis() - startTime
                                            if (canceled || voiceSlideCancels(startY, change.position.y, cancelThresholdPx)) {
                                                latestCancelRecording("已取消录音")
                                            } else if (heldMs >= 320L) {
                                                latestFinishRecording()
                                            } else {
                                                // 短按转为「点击结束并转写」模式
                                                voiceHoldMode = false
                                                voiceSlideCancelArmed = false
                                            }
                                            break
                                        }
                                        val shouldCancel = voiceSlideCancels(startY, change.position.y, cancelThresholdPx)
                                        voiceSlideCancelArmed = shouldCancel
                                        if (shouldCancel) canceled = true
                                    }
                                }
                            },
                    ) {
                        val label = when {
                            !isConfigured -> "点击配置供应商后开始语音对话"
                            voiceSlideCancelArmed -> "松开取消本次录音"
                            voiceRecording && voiceHoldMode -> "正在录音 · 松开转写 · 上滑取消"
                            voiceRecording -> "正在录音 · 再次点击结束并转写"
                            else -> "按住说话 / 点击录音（最长 ${VOICE_RECORDING_SECONDS}s）"
                        }
                        Text(
                            text = label,
                            color = if (isConfigured && !isBusy && !turnLimitReached) holdFg else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    TextButton(
                        onClick = { showHintField = !showHintField },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(if (showHintField) "隐藏提示" else "转写提示", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    if (showConfigDialog) {
        VoiceProviderConfigDialog(
            vm = vm,
            ui = ui,
            onDismiss = { onShowConfigDialogChange(false) },
        )
    }
}

@Composable
private fun ClickableVoiceSentence(
    sentence: String,
    contextZh: String?,
    ui: LenaUiState,
    vm: LenaViewModel,
) {
    val accent = MaterialTheme.colorScheme.primary
    val fg = MaterialTheme.colorScheme.onSurface
    val tokens = remember(sentence, ui.targets, ui.forms, ui.lookup) {
        WordDetailsHelper.annotateText(sentence, ui.forms, ui.lookup, ui.targets)
    }
    val annotated = remember(tokens, accent, fg, sentence, contextZh) {
        buildAnnotatedString {
            tokens.forEach { tok ->
                if (tok.lemma != null) {
                    val style = SpanStyle(
                        color = if (tok.isTarget) accent else fg,
                        textDecoration = if (tok.isTarget) TextDecoration.Underline else TextDecoration.None,
                        fontWeight = if (tok.isTarget) FontWeight.Medium else FontWeight.Normal,
                    )
                    withLink(
                        LinkAnnotation.Clickable(
                            tag = "VOICE_WORD",
                            styles = TextLinkStyles(style = style),
                            linkInteractionListener = {
                                vm.openWordModal(
                                    word = tok.lemma,
                                    surface = tok.text,
                                    contextEn = sentence,
                                    contextZh = contextZh,
                                )
                            },
                        ),
                    ) {
                        append(tok.text)
                    }
                } else {
                    append(tok.text)
                }
            }
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceProviderConfigDialog(
    vm: LenaViewModel,
    ui: LenaUiState,
    onDismiss: () -> Unit,
) {
    val cfg = ui.voiceConfig
    var baseUrl by remember { mutableStateOf(cfg.baseUrl) }
    var tokenInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }
    var persistToken by remember { mutableStateOf(cfg.persistToken) }
    var chatModel by remember { mutableStateOf(cfg.chatModel.ifBlank { "gpt-4o-mini" }) }
    var sttModel by remember { mutableStateOf(cfg.sttModel) }
    var ttsModel by remember { mutableStateOf(cfg.ttsModel) }
    var voice by remember { mutableStateOf(cfg.voice.ifBlank { "alloy" }) }
    var sttSource by remember { mutableStateOf(cfg.sttSource) }
    var autoSendAfterStt by remember { mutableStateOf(cfg.autoSendAfterStt) }
    var replyTtsSource by remember { mutableStateOf(cfg.replyTtsSource) }
    var testing by remember { mutableStateOf(false) }
    var verifiedOk by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }
    var showPrivacyDetails by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun currentDraftConfig(): VoiceConfig = VoiceConfig(
        baseUrl = baseUrl.trim(),
        chatModel = chatModel.trim(),
        sttModel = sttModel.trim(),
        ttsModel = ttsModel.trim(),
        voice = voice.trim(),
        persistToken = persistToken,
        sttSource = sttSource,
        autoSendAfterStt = autoSendAfterStt,
        replyTtsSource = replyTtsSource,
    )

    fun Context.findHostActivity(): Activity? {
        var cur: Context? = this
        while (cur is ContextWrapper) {
            if (cur is Activity) return cur
            cur = cur.baseContext
        }
        return cur as? Activity
    }

    val hostContext = LocalContext.current
    DisposableEffect(hostContext) {
        val actWindow = hostContext.findHostActivity()?.window
        val hadSecure = actWindow != null && (actWindow.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        actWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            if (!hadSecure) {
                actWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!testing) onDismiss() },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        title = { Text("配置语音对话供应商") },
        text = {
            SecureDialogOverlayGuard()
            val dialogView = LocalView.current
            DisposableEffect(dialogView) {
                val dlgWindow = (dialogView.parent as? DialogWindowProvider)?.window
                dlgWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                onDispose {
                    dlgWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        verifiedOk = false
                    },
                    singleLine = true,
                    label = { Text("API 基础地址（支持 HTTP / HTTPS）") },
                    placeholder = { Text("https://api.openai.com/v1 或 http://192.168.1.5:8000/v1") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = {
                        tokenInput = it
                        verifiedOk = false
                    },
                    singleLine = true,
                    visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                    ),
                    label = { Text("访问令牌（Bearer Key，本地服务可留空）") },
                    placeholder = {
                        Text(
                            when {
                                ui.voiceHasSavedToken -> "已在本机加密保存，留空继续沿用"
                                ui.voiceHasTokenInMemory -> "当前会话已有令牌，留空继续沿用"
                                else -> "sk-..."
                            },
                        )
                    },
                    trailingIcon = {
                        TextButton(onClick = { showToken = !showToken }) {
                            Text(if (showToken) "隐藏" else "显示", style = MaterialTheme.typography.labelSmall)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("本机加密保存令牌（默认开）", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = "使用 Android Keystore AES-256-GCM 加密，不进学习备份与云备份。关闭则仅存内存并在退出后清除。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = persistToken, onCheckedChange = { persistToken = it })
                }
                if (ui.voiceHasSavedToken || ui.voiceHasTokenInMemory) {
                    TextButton(
                        onClick = {
                            vm.clearSavedVoiceToken()
                            tokenInput = ""
                            verifiedOk = false
                        },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) {
                        Text("清除已保存的访问令牌", color = MaterialTheme.colorScheme.error)
                    }
                }
                OutlinedTextField(
                    value = chatModel,
                    onValueChange = {
                        chatModel = it
                        verifiedOk = false
                    },
                    singleLine = true,
                    label = { Text("对话模型") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = sttModel,
                    onValueChange = { sttModel = it },
                    singleLine = true,
                    label = { Text("语音转写模型（可选，走本机识别可留空）") },
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("whisper-1", "gpt-4o-transcribe").forEach { m ->
                        AssistChip(
                            onClick = {
                                sttModel = m
                                sttSource = "provider"
                            },
                            label = { Text(m, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                OutlinedTextField(
                    value = ttsModel,
                    onValueChange = { ttsModel = it },
                    singleLine = true,
                    label = { Text("语音合成模型（可选，用本地 Kokoro 可留空）") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = voice,
                    onValueChange = { voice = it },
                    singleLine = true,
                    label = { Text("语音对话音色标识（voice）") },
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("ling", "nearl", "mlynar", "kaltsit", "lemuen", "alloy", "nova", "shimmer", "onyx", "coral", "sage").forEach { v ->
                        FilterChip(
                            selected = voice.equals(v, ignoreCase = true),
                            onClick = { voice = v },
                            label = { Text(v, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        enabled = !testing && baseUrl.isNotBlank() && chatModel.isNotBlank(),
                        onClick = {
                            testing = true
                            verifiedOk = false
                            feedback = "正在测试对话接口（发送 Reply with OK.）…"
                            feedbackIsError = false
                            scope.launch {
                                try {
                                    val res = vm.verifyVoiceProviderChat(currentDraftConfig(), tokenInput)
                                    res.onSuccess {
                                        verifiedOk = true
                                        feedback = "对话接口测试通过。"
                                        feedbackIsError = false
                                    }.onFailure { err ->
                                        verifiedOk = false
                                        feedback = "测试失败：${err.message ?: "请检查网络或配置"}"
                                        feedbackIsError = true
                                    }
                                } catch (ce: kotlinx.coroutines.CancellationException) {
                                    verifiedOk = false
                                    feedback = "测试已取消。"
                                    feedbackIsError = true
                                    throw ce
                                } finally {
                                    testing = false
                                }
                            }
                        },
                    ) {
                        Text(if (testing) "测试中…" else "测试对话接口")
                    }
                    TextButton(onClick = { showPrivacyDetails = !showPrivacyDetails }) {
                        Text(if (showPrivacyDetails) "收起隐私说明" else "数据隐私说明")
                    }
                }

                feedback?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (feedbackIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }

                if (showPrivacyDetails) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    ) {
                        Text(
                            text = "录音与口语消息仅直接发送至你填写的供应商地址；访问令牌通过 Android Keystore AES-256-GCM 加密保存在应用私有目录，不会写入导出的学习备份 JSON，也已排除在 Android 云备份和换机迁移之外；关闭保存开关后立即清除本机密文。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !testing,
                onClick = {
                    val res = vm.applyVoiceProviderConfig(currentDraftConfig(), tokenInput, verifiedOk)
                    res.onSuccess { msg ->
                        vm.showToast(msg)
                        onDismiss()
                    }.onFailure { err ->
                        feedback = err.message ?: "无法应用配置"
                        feedbackIsError = true
                    }
                },
            ) { Text("保存并应用") }
        },
        dismissButton = {
            TextButton(enabled = !testing, onClick = onDismiss) { Text("取消") }
        },
    )
}
