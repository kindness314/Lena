package com.lena.study.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.lena.study.R
import com.lena.study.core.*
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.SecureDialogOverlayGuard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private val VOICE_QUICK_STARTERS = listOf(
    "日常闲聊" to "Hi! Let's have a casual English chat about my day.",
    "咖啡点单" to "Can we roleplay ordering coffee at a cafe in English?",
    "职场面试" to "Let's practice a short English job interview together.",
    "旅行问路" to "Let's practice asking for directions while traveling.",
)

@OptIn(ExperimentalLayoutApi::class)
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
    var inputModeIsText by rememberSaveable { mutableStateOf(false) }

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
        } else {
            // 未自动发送时切到输入栏，方便直接查看/修改草稿并发送
            inputModeIsText = true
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
                vm.showToast("本机未安装语音识别服务，请在设置中填写转写模型或切换打字输入")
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
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "系统语音识别网络不可用，可在设置中切用 API 转写"
                        else -> "本机语音识别未成功（代码 $error），可重试或在设置中切用 API 转写"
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
            vm.showToast("启动本机语音识别失败：${err.message ?: "请在设置中切用 API 转写"}")
        }
    }

    fun startVoiceTurnRecording(asHold: Boolean) {
        if (!isConfigured) {
            onShowConfigDialogChange(true)
            return
        }
        if (isBusy || turnLimitReached) return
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

    // 录音时长保护上限（60s）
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
                cancelVoiceRecorder()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            cancelVoiceRecorder()
            runCatching { voiceRecFile.delete() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        // 极简顶部状态栏
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (isConfigured) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                        ),
                )
                Column(modifier = Modifier.weight(1f)) {
                    val title = if (isConfigured) {
                        ui.voiceConfig.chatModel.ifBlank { "AI 英语对话" }
                    } else {
                        "AI 英语对话"
                    }
                    val subtitle = if (isConfigured) {
                        val host = voiceOriginOf(ui.voiceConfig.baseUrl)
                            .removePrefix("https://")
                            .removePrefix("http://")
                        val verified = if (ui.voiceChatVerified) " · 已测试" else ""
                        "$host$verified"
                    } else {
                        "未连接接口"
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isConfigured && ui.voiceTurns.isNotEmpty()) {
                    IconButton(
                        enabled = !isBusy && !voiceRecording,
                        onClick = { vm.clearVoiceConversation() },
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "新对话")
                    }
                }
                IconButton(
                    enabled = !isBusy && !voiceRecording,
                    onClick = { onShowConfigDialogChange(true) },
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "语音设置")
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        LaunchedEffect(isConfigured, ui.state.settings.book) {
            if (isConfigured) vm.ensureVoiceTargetWords()
        }

        if (isConfigured && ui.voiceTargetWords.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item(key = "target_label") {
                    Text(
                        text = "目标词 ${ui.voiceHitWords.size}/${ui.voiceTargetWords.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(ui.voiceTargetWords, key = { "vt_$it" }) { w ->
                    val hit = w.lowercase() in ui.voiceHitWords
                    FilterChip(
                        selected = hit,
                        onClick = {
                            vm.addToInbox(w, source = "voice")
                            vm.openWordModal(w)
                        },
                        label = { Text(if (hit) "✓ $w" else w, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }

        if (!isConfigured) {
            // 未配置接口：居中干净引导卡
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                ElevatedCard(
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.widthIn(max = 360.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(56.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_mic),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        Text(
                            text = "随时与 AI 聊英语",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "连接任意 OpenAI 兼容接口后即可直接开口或打字对话，AI 回复支持自动朗读与点词查释义。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { onShowConfigDialogChange(true) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("配置 AI 接口")
                        }
                    }
                }
            }
        } else {
            // 对话流区域
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (ui.voiceTurns.isEmpty()) {
                    item(key = "voice_welcome") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 28.dp, bottom = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "直接开口说英语吧",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "按住下方说话，或选一个话题立刻开聊",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                            ) {
                                VOICE_QUICK_STARTERS.forEach { (label, prompt) ->
                                    AssistChip(
                                        enabled = !isBusy && !voiceRecording,
                                        onClick = { vm.sendVoiceChat(prompt, autoPlayReply = true) },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                }

                itemsIndexed(ui.voiceTurns, key = { idx, _ -> "vturn_$idx" }) { idx, (userText, replyText) ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // 用户英文气泡
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Surface(
                                shape = RoundedCornerShape(topStart = 14.dp, topEnd = 4.dp, bottomStart = 14.dp, bottomEnd = 14.dp),
                                color = selfBubbleBg,
                                modifier = Modifier.widthIn(max = 296.dp),
                            ) {
                                Text(
                                    text = userText,
                                    color = selfBubbleFg,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif),
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                                )
                            }
                        }
                        // AI 回复气泡（支持点词查释义 + 朗读）
                        Surface(
                            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomStart = 14.dp, bottomEnd = 14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth(0.92f),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                ClickableVoiceSentence(
                                    sentence = replyText,
                                    contextZh = null,
                                    ui = ui,
                                    vm = vm,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (idx == 0) "点词可查释义" else "#${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    TextButton(
                                        enabled = !isBusy && !voiceRecording,
                                        onClick = { vm.playVoiceReply(replyText) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(30.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_volume),
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("朗读", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                if (turnLimitReached) {
                    item(key = "turn_limit") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            OutlinedButton(
                                enabled = !isBusy && !voiceRecording,
                                onClick = { vm.clearVoiceConversation() },
                            ) {
                                Text("本轮已满 $VOICE_TURN_LIMIT 轮 · 开始新对话")
                            }
                        }
                    }
                }
            }

            // 微信式精简底部交互栏
            val isRoutineIdleStatus = ui.voiceStatusText.startsWith("已应用") ||
                ui.voiceStatusText.startsWith("已更新") ||
                ui.voiceStatusText.startsWith("已清除") ||
                ui.voiceStatusText.startsWith("已开始") ||
                ui.voiceStatusText.startsWith("已完成") ||
                ui.voiceStatusText.startsWith("收到") ||
                ui.voiceStatusText.startsWith("转写完成") ||
                ui.voiceStatusText.startsWith("正在播放")
            val showActiveBanner = voiceRecording ||
                livePartialTranscript.isNotBlank() ||
                ui.voiceBusyLabel != null ||
                (ui.voiceStatusText.isNotBlank() && !isRoutineIdleStatus)

            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.imePadding(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (showActiveBanner) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            when {
                                livePartialTranscript.isNotBlank() -> {
                                    Text(
                                        text = livePartialTranscript,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                voiceRecording -> {
                                    Text(
                                        text = if (voiceSlideCancelArmed) "松开取消录音"
                                        else if (voiceHoldMode) "正在听你说英文 · 上滑取消"
                                        else "正在听你说英文…",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (voiceSlideCancelArmed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                ui.voiceBusyLabel != null -> {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                    Text(
                                        text = ui.voiceBusyLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                else -> {
                                    Text(
                                        text = ui.voiceStatusText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            if (voiceRecording && !voiceHoldMode) {
                                TextButton(
                                    onClick = { cancelVoiceRecorder("已取消录音") },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp),
                                ) {
                                    Text("取消", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // 语音 / 打字一键切换
                        IconButton(
                            enabled = !voiceRecording,
                            onClick = { inputModeIsText = !inputModeIsText },
                        ) {
                            Icon(
                                painter = painterResource(if (inputModeIsText) R.drawable.ic_mic else R.drawable.ic_keyboard),
                                contentDescription = if (inputModeIsText) "切换语音说话" else "切换键盘输入",
                            )
                        }

                        if (!inputModeIsText) {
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
                                    .height(46.dp)
                                    .clip(RoundedCornerShape(23.dp))
                                    .background(if (!isBusy && !turnLimitReached) holdBg else MaterialTheme.colorScheme.surfaceVariant)
                                    .pointerInput(cancelThresholdPx) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            if (!latestConfigured) {
                                                latestOpenConfig()
                                                return@awaitEachGesture
                                            }
                                            if (latestBusy || latestLimitReached) return@awaitEachGesture
                                            if (latestRecording && !latestHoldMode) {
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
                                    turnLimitReached -> "已达本轮上限，请开始新对话"
                                    voiceSlideCancelArmed -> "松开取消录音"
                                    voiceRecording && voiceHoldMode -> "松开发送 · 上滑取消"
                                    voiceRecording -> "点此结束并发送"
                                    isBusy -> ui.voiceBusyLabel ?: "处理中…"
                                    else -> "按住说话 / 点击录音"
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(if (voiceRecording) R.drawable.ic_stop else R.drawable.ic_mic),
                                        contentDescription = null,
                                        tint = if (!isBusy && !turnLimitReached) holdFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = label,
                                        color = if (!isBusy && !turnLimitReached) holdFg else MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { if (it.length <= VOICE_DRAFT_LIMIT) draft = it },
                                enabled = !isBusy && !turnLimitReached,
                                placeholder = {
                                    Text(
                                        if (turnLimitReached) "本轮已满，请点右上角新对话" else "输入英文和 AI 聊天…",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                maxLines = 4,
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier.weight(1f),
                            )
                            FilledIconButton(
                                enabled = !isBusy && !voiceRecording && !turnLimitReached && draft.isNotBlank(),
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
                    }
                }
            }
        }
    }

    if (showConfigDialog) {
        VoiceProviderConfigDialog(
            vm = vm,
            ui = ui,
            hint = hint,
            onHintChange = { if (it.length <= VOICE_HINT_LIMIT) hint = it },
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
    hint: String,
    onHintChange: (String) -> Unit,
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

    Dialog(
        onDismissRequest = { if (!testing) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            securePolicy = SecureFlagPolicy.SecureOn,
        ),
    ) {
        SecureDialogOverlayGuard()
        val dialogView = LocalView.current
        DisposableEffect(dialogView) {
            val dlgWindow = (dialogView.parent as? DialogWindowProvider)?.window
            dlgWindow?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            onDispose {
                dlgWindow?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f)
                .imePadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 固定顶部标题栏
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "语音对话设置",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "配置 OpenAI 兼容接口与语音交互方式",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(enabled = !testing, onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                // 可滚动分组卡片内容区
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // 卡片 1：AI 接口连接
                    OutlinedCard(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "1. AI 接口连接",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            OutlinedTextField(
                                value = baseUrl,
                                onValueChange = {
                                    baseUrl = it
                                    verifiedOk = false
                                },
                                singleLine = true,
                                label = { Text("API 地址（HTTP / HTTPS）") },
                                placeholder = { Text("https://api.openai.com/v1") },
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
                                label = { Text("访问令牌（API Key，本地代理可留空）") },
                                placeholder = {
                                    Text(
                                        when {
                                            ui.voiceHasSavedToken -> "已本机加密保存，留空继续沿用"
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
                            if (ui.voiceHasSavedToken || ui.voiceHasTokenInMemory) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = if (ui.voiceHasSavedToken) "令牌已加密保存" else "令牌仅保存在内存",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    TextButton(
                                        onClick = {
                                            vm.clearSavedVoiceToken()
                                            tokenInput = ""
                                            verifiedOk = false
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier.height(28.dp),
                                    ) {
                                        Text("清除令牌", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                                    }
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    enabled = !testing && baseUrl.isNotBlank() && chatModel.isNotBlank(),
                                    onClick = {
                                        testing = true
                                        verifiedOk = false
                                        feedback = "正在测试连接…"
                                        feedbackIsError = false
                                        scope.launch {
                                            try {
                                                val res = vm.verifyVoiceProviderChat(currentDraftConfig(), tokenInput)
                                                res.onSuccess {
                                                    verifiedOk = true
                                                    feedback = "连接测试通过"
                                                    feedbackIsError = false
                                                }.onFailure { err ->
                                                    verifiedOk = false
                                                    feedback = "连接失败：${err.message ?: "请检查网络或配置"}"
                                                    feedbackIsError = true
                                                }
                                            } catch (ce: kotlinx.coroutines.CancellationException) {
                                                verifiedOk = false
                                                feedback = "测试已取消"
                                                feedbackIsError = true
                                                throw ce
                                            } finally {
                                                testing = false
                                            }
                                        }
                                    },
                                ) {
                                    Text(if (testing) "测试中…" else "测试连接")
                                }
                                feedback?.let { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (feedbackIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    // 卡片 2：语音与交互（按需联动展开对应配置）
                    OutlinedCard(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "2. 语音与交互",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("说完自动发给 AI", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "关闭后先填进输入框，确认再发",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(checked = autoSendAfterStt, onCheckedChange = { autoSendAfterStt = it })
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            // 语音转文字（仅选中 API 转写时就地展开模型与提示词）
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("语音转文字", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = sttSource != "provider",
                                        onClick = { sttSource = "device" },
                                        label = { Text("本机识别（免费）") },
                                    )
                                    FilterChip(
                                        selected = sttSource == "provider",
                                        onClick = {
                                            if (ui.nativePrefs.strictOfflineVoice) {
                                                vm.showToast("离线隐私模式已开启，禁止切换为 API 转写")
                                            } else {
                                                sttSource = "provider"
                                            }
                                        },
                                        label = { Text("API 转写") },
                                    )
                                }
                                if (sttSource == "provider") {
                                    OutlinedTextField(
                                        value = sttModel,
                                        onValueChange = { sttModel = it },
                                        singleLine = true,
                                        label = { Text("转写模型") },
                                        placeholder = { Text("whisper-1") },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("whisper-1", "gpt-4o-transcribe").forEach { m ->
                                            AssistChip(
                                                onClick = { sttModel = m },
                                                label = { Text(m, style = MaterialTheme.typography.labelSmall) },
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = hint,
                                        onValueChange = onHintChange,
                                        singleLine = true,
                                        label = { Text("转写提示词（可选，如话题词/人名）") },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            // AI 回复朗读（仅选中 API 合成时就地展开模型与音色）
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("AI 回复朗读", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = replyTtsSource != "provider",
                                        onClick = { replyTtsSource = "local" },
                                        label = { Text("本地音色（免费）") },
                                    )
                                    FilterChip(
                                        selected = replyTtsSource == "provider",
                                        onClick = {
                                            if (ui.nativePrefs.strictOfflineVoice) {
                                                vm.showToast("离线隐私模式已开启，禁止切换为 API 合成")
                                            } else {
                                                replyTtsSource = "provider"
                                            }
                                        },
                                        label = { Text("API 合成") },
                                    )
                                }
                                if (replyTtsSource == "provider") {
                                    OutlinedTextField(
                                        value = ttsModel,
                                        onValueChange = { ttsModel = it },
                                        singleLine = true,
                                        label = { Text("语音合成模型") },
                                        placeholder = { Text("tts-1") },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    OutlinedTextField(
                                        value = voice,
                                        onValueChange = { voice = it },
                                        singleLine = true,
                                        label = { Text("音色标识（voice）") },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        listOf("ling", "nearl", "mlynar", "kaltsit", "lemuen", "alloy", "nova", "shimmer", "onyx", "coral", "sage").forEach { v ->
                                            FilterChip(
                                                selected = voice.equals(v, ignoreCase = true),
                                                onClick = { voice = v },
                                                label = { Text(v, style = MaterialTheme.typography.labelSmall) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 卡片 3：安全与缓存
                    OutlinedCard(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "3. 安全与缓存",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("本机加密保存令牌", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "Keystore AES-256-GCM 加密，不进备份；关闭后仅存内存",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(checked = persistToken, onCheckedChange = { persistToken = it })
                            }
                            if (ui.voiceCachedTokens != null || ui.voiceAudioStats.entries > 0) {
                                val statsText = buildList {
                                    ui.voiceCachedTokens?.let { add("提示词缓存命中 $it tokens") }
                                    if (ui.voiceAudioStats.entries > 0) {
                                        val mb = String.format(Locale.US, "%.1f MB", ui.voiceAudioStats.bytes / (1024.0 * 1024.0))
                                        add("语音缓存 ${ui.voiceAudioStats.entries} 条（$mb，命中 ${ui.voiceAudioStats.hits} 次）")
                                    }
                                }.joinToString(" · ")
                                Text(
                                    text = statsText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = { showPrivacyDetails = !showPrivacyDetails },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp),
                            ) {
                                Text(
                                    text = if (showPrivacyDetails) "收起数据与隐私说明 ▲" else "查看数据与隐私说明 ▼",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                            if (showPrivacyDetails) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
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
                    }
                }

                // 固定底部操作栏
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        enabled = !testing,
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消")
                    }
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
                        modifier = Modifier.weight(1.4f),
                    ) {
                        Text("保存并应用")
                    }
                }
            }
        }
    }
}
