package com.lena.study.ui.screens

import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.lena.study.R
import com.lena.study.core.ChatMsg
import com.lena.study.core.RecallRating
import com.lena.study.core.SfxManager
import com.lena.study.core.VoicePresetCatalog
import com.lena.study.core.WordDetailsHelper
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.MainTab
import com.lena.study.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar
import java.util.Locale

private fun formatRateLabel(rate: Float): String =
    String.format(Locale.US, "%.2fx", rate).removeSuffix("0").removeSuffix(".")

private fun greetingPrefix(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..10 -> "早安"
        in 11..13 -> "中午好"
        in 14..17 -> "下午好"
        in 18..22 -> "晚上好"
        else -> "夜深了"
    }
}

private enum class ChatSubMode(val label: String) {
    WORDS("聊词"),
    VOICE("语音对话"),
}

private data class ChatTimelineNote(
    val id: Long,
    val afterMsgIdx: Int,
    val isSelf: Boolean,
    val text: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    vm: LenaViewModel,
    ui: LenaUiState,
    onJumpTab: (MainTab) -> Unit,
    onRequestAudioPermission: ((Boolean) -> Unit) -> Unit,
    isPageActive: Boolean = true,
) {
    var chatSubModeName by rememberSaveable { mutableStateOf(ChatSubMode.WORDS.name) }
    val initialSubIdx = ChatSubMode.entries.indexOfFirst { it.name == chatSubModeName }.coerceAtLeast(0)
    val subPagerState = rememberPagerState(
        initialPage = initialSubIdx,
        pageCount = { ChatSubMode.entries.size },
    )
    val chatSubMode = ChatSubMode.entries[subPagerState.currentPage]
    val subScope = rememberCoroutineScope()
    LaunchedEffect(subPagerState.currentPage) {
        chatSubModeName = ChatSubMode.entries[subPagerState.currentPage].name
    }
    var showVoiceConfigDialog by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val chat = ui.state.chat
    val dark = when (ui.state.settings.theme) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val canvasBg = if (dark) WxBgDark else WxBgLight
    val selfBubbleBg = if (dark) WxBubbleSelfDark else WxBubbleSelfLight
    val selfBubbleFg = if (dark) Color(0xFFF0F8F3) else Color(0xFF142014)
    val wxGreen = if (dark) WxGreenDark else WxGreenLight

    val listState = rememberLazyListState()
    val sessionKey = "${ui.state.settings.book}:${ui.state.chat.day}"
    var inputText by rememberSaveable(sessionKey) { mutableStateOf("") }
    var extraNotes by remember(sessionKey) { mutableStateOf<List<ChatTimelineNote>>(emptyList()) }
    var nextNoteId by remember(sessionKey) { mutableLongStateOf(1L) }
    var revisitQueue by remember(sessionKey) { mutableStateOf<List<ChatMsg>>(emptyList()) }
    var revisitIdx by remember(sessionKey) { mutableIntStateOf(0) }
    var challengeWord by rememberSaveable(sessionKey) { mutableStateOf<String?>(null) }
    var blindRevealedId by remember(sessionKey) { mutableStateOf<String?>(null) }
    var lastAnswerAtMs by remember { mutableLongStateOf(0L) }

    fun appendNote(isSelf: Boolean, text: String) {
        val anchor = (chat.idx).coerceAtMost(chat.msgs.size)
        extraNotes = extraNotes + ChatTimelineNote(id = nextNoteId++, afterMsgIdx = anchor, isSelf = isSelf, text = text)
    }

    // 离线跟读录音对比（纯原生 MediaRecorder + MediaPlayer，不上传任何音频）
    var shadowBarVisible by remember { mutableStateOf(false) }
    var isRecording by remember { mutableStateOf(false) }
    var hasRecording by remember { mutableStateOf(false) }
    var isPlayingSelf by remember { mutableStateOf(false) }
    val recFile = remember(context) { File(context.cacheDir, "lena_shadow_rec.m4a") }
    var recorderRef by remember { mutableStateOf<MediaRecorder?>(null) }
    var playerRef by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopShadowRecorder() {
        recorderRef?.let { rec ->
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        recorderRef = null
        isRecording = false
        hasRecording = recFile.exists() && recFile.length() > 512L
    }

    fun stopShadowPlayer() {
        playerRef?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        playerRef = null
        isPlayingSelf = false
    }

    fun startShadowRecording() {
        stopShadowRecorder()
        stopShadowPlayer()
        vm.stopTts()
        var created: MediaRecorder? = null
        runCatching {
            if (recFile.exists()) recFile.delete()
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
            rec.setMaxDuration(30_000)
            rec.setMaxFileSize(512L * 1024L)
            rec.setOutputFile(recFile.absolutePath)
            rec.prepare()
            rec.start()
            recorderRef = rec
            isRecording = true
            hasRecording = false
        }.onFailure {
            runCatching { created?.release() }
            recorderRef = null
            isRecording = false
            vm.showToast("无法启动录音，请检查麦克风权限")
        }
    }

    fun playSelfRecording() {
        if (!recFile.exists() || recFile.length() <= 512L) {
            vm.showToast("还没有录音，先点“开始跟读”录一句")
            return
        }
        stopShadowRecorder()
        stopShadowPlayer()
        vm.stopTts()
        var created: MediaPlayer? = null
        runCatching {
            val mp = MediaPlayer()
            created = mp
            mp.setDataSource(recFile.absolutePath)
            mp.setOnCompletionListener {
                stopShadowPlayer()
            }
            mp.setOnErrorListener { _, _, _ ->
                stopShadowPlayer()
                true
            }
            mp.prepare()
            mp.start()
            playerRef = mp
            isPlayingSelf = true
        }.onFailure {
            runCatching { created?.release() }
            playerRef = null
            isPlayingSelf = false
            vm.showToast("回放失败，请重新录制")
        }
    }

    val currentMsg = chat.msgs.getOrNull(chat.idx)

    LaunchedEffect(currentMsg?.id) {
        stopShadowRecorder()
        stopShadowPlayer()
        runCatching { recFile.delete() }
        hasRecording = false
    }

    LaunchedEffect(shadowBarVisible) {
        if (!shadowBarVisible) {
            stopShadowRecorder()
            stopShadowPlayer()
            runCatching { recFile.delete() }
            hasRecording = false
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            delay(30_000L)
            if (isRecording) {
                stopShadowRecorder()
                vm.showToast("单次跟读已达 30 秒上限，已自动保存")
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                stopShadowRecorder()
                stopShadowPlayer()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            stopShadowRecorder()
            stopShadowPlayer()
            runCatching { recFile.delete() }
        }
    }

    val remaining = (chat.msgs.size - chat.idx).coerceAtLeast(0)
    val visibleMsgs = remember(chat.msgs, chat.idx) {
        chat.msgs.take((chat.idx + 1).coerceAtMost(chat.msgs.size))
    }

    LaunchedEffect(chatSubMode) {
        if (chatSubMode != ChatSubMode.WORDS) {
            stopShadowRecorder()
            stopShadowPlayer()
        }
        vm.stopTts()
    }

    BackHandler(enabled = isPageActive && (showVoiceConfigDialog || chatSubMode == ChatSubMode.VOICE || shadowBarVisible)) {
        when {
            showVoiceConfigDialog -> showVoiceConfigDialog = false
            chatSubMode == ChatSubMode.VOICE -> subScope.launch { subPagerState.animateScrollToPage(ChatSubMode.WORDS.ordinal) }
            shadowBarVisible -> shadowBarVisible = false
        }
    }

    LaunchedEffect(chat.idx, ui.state.settings.blindChat, chatSubMode) {
        if (chatSubMode == ChatSubMode.WORDS && currentMsg != null && ui.state.settings.blindChat) {
            vm.speak(currentMsg.en.ifBlank { currentMsg.w })
        }
    }

    LaunchedEffect(visibleMsgs.size, chat.idx, extraNotes.size) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg),
    ) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(
                        model = "file:///android_asset/art/story/lena-avatar.webp",
                        contentDescription = "Lena",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                    Column {
                        Text("Lena", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (chatSubMode == ChatSubMode.VOICE) {
                                if (ui.voiceConfig.isConfigured()) "语音对练 · ${ui.voiceTurns.size}/20 轮" else "语音对练 · 未配置"
                            } else {
                                if (remaining > 0) "在线 · 今天还有 $remaining 条" else "在线 · 今日已完成"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            actions = {
                val curRate = ui.state.settings.speechRate
                TextButton(
                    onClick = {
                        val nextRate = when {
                            curRate < 0.85f -> 1.0f
                            curRate < 1.1f -> 1.15f
                            else -> 0.8f
                        }
                        vm.updateSettings { it.copy(speechRate = nextRate) }
                        vm.showToast("朗读语速已切为 ${formatRateLabel(nextRate)}")
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(formatRateLabel(curRate), style = MaterialTheme.typography.labelMedium)
                }
                if (chatSubMode == ChatSubMode.WORDS) {
                    FilterChip(
                        selected = ui.state.settings.blindChat,
                        onClick = {
                            vm.updateSettings { it.copy(blindChat = !it.blindChat) }
                        },
                        label = { Text("盲听") },
                        modifier = Modifier.padding(end = 10.dp),
                    )
                } else {
                    TextButton(
                        onClick = { showVoiceConfigDialog = true },
                        modifier = Modifier.padding(end = 6.dp),
                    ) { Text("配置") }
                }
            },
        )
        // 聊词 | 语音对话 二级切换（与 Web 版 #chat / #voice 同属聊天板块一致）
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChatSubMode.entries.forEach { mode ->
                    FilterChip(
                        selected = chatSubMode == mode,
                        onClick = { subScope.launch { subPagerState.animateScrollToPage(mode.ordinal) } },
                        label = { Text(mode.label) },
                    )
                }
                Spacer(Modifier.weight(1f))
                val activePreset = VoicePresetCatalog.find(ui.nativePrefs.voicePresetId)
                if (activePreset != null && chatSubMode == ChatSubMode.WORDS) {
                    Text(
                        text = activePreset.name.substringBefore(" ·"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        HorizontalPager(
            state = subPagerState,
            beyondViewportPageCount = 0,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { page ->
            if (ChatSubMode.entries[page] == ChatSubMode.VOICE) {
                VoiceChatPane(
                    vm = vm,
                    ui = ui,
                    canvasBg = canvasBg,
                    selfBubbleBg = selfBubbleBg,
                    selfBubbleFg = selfBubbleFg,
                    showConfigDialog = showVoiceConfigDialog,
                    onShowConfigDialogChange = { showVoiceConfigDialog = it },
                    onRequestAudioPermission = onRequestAudioPermission,
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "greeting") {
                val greet = remember { greetingPrefix() }
                LenaBubble {
                    Text(
                        if (chat.msgs.isNotEmpty()) {
                            "$greet，挑了 ${chat.msgs.size} 个词发你，像平时聊天那样点下面回复就好，也可以直接发英文词或短语问我。"
                        } else {
                            "$greet，这会儿没有待练的词，有不认识的英文词或短语直接发给我就行，或者去复习巩固已学词。"
                        },
                    )
                }
            }

            // 按插入位置交错展示聊天题目与自由查词/造句消息，保证时间线不乱序
            val notesByAnchor = extraNotes.groupBy { it.afterMsgIdx.coerceIn(0, visibleMsgs.size) }
            notesByAnchor[0].orEmpty().forEach { note ->
                item(key = "note_${note.id}") {
                    if (note.isSelf) SelfBubble(bg = selfBubbleBg, fg = selfBubbleFg, text = note.text)
                    else LenaBubble { Text(note.text) }
                }
            }

            visibleMsgs.forEachIndexed { idx, msg ->
                item(key = "chat_msg_${msg.id}") {
                val isCurrent = idx == chat.idx
                val isBlindHidden = isCurrent && ui.state.settings.blindChat && blindRevealedId != msg.id
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LenaBubble {
                        if (isBlindHidden) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.clickable { blindRevealedId = msg.id },
                            ) {
                                Text("盲听模式：先听发音选释义", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                                Text("点击此处显示英文句子，或点下方重播。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { vm.speak(msg.en.ifBlank { msg.w }) }) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_volume),
                                            contentDescription = "朗读",
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text("播报")
                                    }
                                    OutlinedButton(onClick = { shadowBarVisible = !shadowBarVisible }) {
                                        Text(if (shadowBarVisible) "收起跟读" else "跟读")
                                    }
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (msg.en.isNotBlank()) {
                                    Text(
                                        text = msg.en,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif),
                                        modifier = Modifier.clickable {
                                            vm.openWordModal(msg.w, contextEn = msg.en, contextZh = msg.exampleZh)
                                        },
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "「${msg.w}」在这里是什么意思？",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                vm.openWordModal(msg.w, contextEn = msg.en.ifBlank { null }, contextZh = msg.exampleZh)
                                            },
                                    )
                                    if (ui.state.settings.sound) {
                                        FilledTonalButton(
                                            onClick = { vm.speak(msg.en.ifBlank { msg.w }) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        ) {
                                            Text("朗读", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                    if (isCurrent) {
                                        OutlinedButton(
                                            onClick = { shadowBarVisible = !shadowBarVisible },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        ) {
                                            Text(if (shadowBarVisible) "收起跟读" else "跟读", style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (msg.picked != null) {
                        val pickedText = msg.opts.getOrElse(msg.picked) { "?" }
                        SelfBubble(bg = selfBubbleBg, fg = selfBubbleFg, text = pickedText)

                        val right = msg.picked == msg.correct
                        val info = remember(msg.w, msg.zh, ui.lookup, ui.details) {
                            WordDetailsHelper.getWordInfo(msg.w, ui.lookup, ui.details, msg.zh)
                        }
                        var expanded by remember(msg.id) { mutableStateOf(false) }

                        LenaBubble {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (right) "对，就是「${msg.zh}」。" else "这个词是「${msg.zh}」，「$pickedText」是别的意思。",
                                    fontWeight = FontWeight.Medium,
                                )
                                if (!msg.exampleZh.isNullOrBlank()) {
                                    Text(msg.exampleZh, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (info.senses.size > 1 || info.phrases.isNotEmpty()) {
                                    TextButton(
                                        onClick = { expanded = !expanded },
                                        contentPadding = PaddingValues(0.dp),
                                    ) {
                                        Text(if (expanded) "收起多义与搭配" else "展开多义与搭配（${info.senses.size} 义 · ${info.phrases.size} 搭配）")
                                    }
                                    if (expanded) {
                                        info.senses.take(4).forEach { (pos, zh) ->
                                            Text("${if (pos.isNotBlank()) "$pos " else ""}$zh", style = MaterialTheme.typography.bodySmall)
                                        }
                                        info.phrases.take(4).forEach { (en, zh) ->
                                            Text(
                                                text = "$en — $zh",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.clickable { vm.speak(en) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                }
                notesByAnchor[idx + 1].orEmpty().forEach { note ->
                    item(key = "note_${note.id}") {
                        if (note.isSelf) SelfBubble(bg = selfBubbleBg, fg = selfBubbleFg, text = note.text)
                        else LenaBubble { Text(note.text) }
                    }
                }
            }

            val activeRevisit = revisitQueue.getOrNull(revisitIdx)
            if (currentMsg == null && activeRevisit != null) {
                item(key = "revisit_${revisitIdx}_${activeRevisit.w}") {
                    LenaBubble {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "错词复盘（${revisitIdx + 1}/${revisitQueue.size}）：「${activeRevisit.w}」还记得是什么意思吗？",
                                fontWeight = FontWeight.Medium,
                            )
                            if (activeRevisit.en.isNotBlank()) {
                                Text(activeRevisit.en, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif))
                            }
                        }
                    }
                }
            } else if (currentMsg == null) {
                item(key = "done_actions") {
                    val lastAnswered = chat.msgs.lastOrNull()
                    val misses = chat.msgs.take(chat.idx).filter { it.picked != null && it.picked != it.correct }
                    LenaBubble {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                if (chat.msgs.isNotEmpty()) "今天的这组都聊完啦，随时可以停，或者挑个轻松的事接着玩。"
                                else "可以点下面拉一组新词，或去复习巩固。",
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (misses.isNotEmpty()) {
                                    Button(onClick = {
                                        revisitQueue = misses
                                        revisitIdx = 0
                                    }) { Text("再聊 ${misses.size} 个错词") }
                                }
                                if (misses.isEmpty()) {
                                    Button(onClick = {
                                        challengeWord = null
                                        val added = vm.addMoreChat(5)
                                        if (added == 0) vm.showToast("当前词书新词已全部排完，去复习或小游戏吧")
                                    }) { Text("再聊 5 个词") }
                                } else {
                                    OutlinedButton(onClick = {
                                        challengeWord = null
                                        val added = vm.addMoreChat(5)
                                        if (added == 0) vm.showToast("当前词书新词已全部排完，去复习或小游戏吧")
                                    }) { Text("再聊 5 个词") }
                                }
                                OutlinedButton(onClick = { onJumpTab(MainTab.REVIEW) }) { Text("去复习") }
                            }
                            if (lastAnswered != null) {
                                OutlinedButton(onClick = {
                                    challengeWord = lastAnswered.w
                                    appendNote(false, "随便写一句包含「${lastAnswered.w}」的英文短句发给我，长短不限。")
                                }) {
                                    Text("用 ${lastAnswered.w} 造个短句")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 离线跟读对比栏（可随时收起）
        if (shadowBarVisible && currentMsg != null) {
            Surface(tonalElevation = 3.dp, color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (isRecording) "正在录音…" else "跟读对比",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        enabled = !isRecording,
                        onClick = { vm.speak(currentMsg.en.ifBlank { currentMsg.w }) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_volume), contentDescription = "听原声", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("原声", style = MaterialTheme.typography.labelMedium)
                    }
                    Button(
                        onClick = {
                            if (isRecording) {
                                stopShadowRecorder()
                            } else {
                                onRequestAudioPermission { granted ->
                                    if (granted) startShadowRecording()
                                    else vm.showToast("需要麦克风权限才能进行离线跟读录音")
                                }
                            }
                        },
                        colors = if (isRecording) {
                            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            painter = painterResource(if (isRecording) R.drawable.ic_stop else R.drawable.ic_mic),
                            contentDescription = if (isRecording) "停止录音" else "开始录音",
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isRecording) "停止" else "录音", style = MaterialTheme.typography.labelMedium)
                    }
                    if (hasRecording && !isRecording) {
                        FilledTonalButton(
                            onClick = {
                                if (isPlayingSelf) stopShadowPlayer() else playSelfRecording()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "回放我的跟读",
                                modifier = Modifier.size(16.dp),
                            )
                            Text(if (isPlayingSelf) "停止" else "回放", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // 底部快速四选一选项区（支持正常出题与「再聊错词」复盘，均含 380ms 连点保护 + SRS 写入）
        val revisitItem = if (currentMsg == null) revisitQueue.getOrNull(revisitIdx) else null
        if (currentMsg != null) {
            Surface(tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    currentMsg.opts.chunked(2).forEachIndexed { rowIdx, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            row.forEachIndexed { colIdx, opt ->
                                val optIndex = rowIdx * 2 + colIdx
                                OutlinedButton(
                                    onClick = {
                                        val now = System.currentTimeMillis()
                                        if (now - lastAnswerAtMs < 380L) return@OutlinedButton
                                        lastAnswerAtMs = now
                                        stopShadowRecorder()
                                        stopShadowPlayer()
                                        blindRevealedId = null
                                        val right = vm.answerCurrentChat(optIndex, currentMsg.id)
                                        haptic.performHapticFeedback(
                                            if (right) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress,
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                ) {
                                    Text(opt, maxLines = 2, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        } else if (revisitItem != null) {
            Surface(tonalElevation = 2.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    revisitItem.opts.chunked(2).forEachIndexed { rowIdx, row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            row.forEachIndexed { colIdx, opt ->
                                val optIndex = rowIdx * 2 + colIdx
                                OutlinedButton(
                                    onClick = {
                                        val now = System.currentTimeMillis()
                                        if (now - lastAnswerAtMs < 380L) return@OutlinedButton
                                        lastAnswerAtMs = now
                                        val right = optIndex == revisitItem.correct
                                        vm.rateWord(
                                            revisitItem.w,
                                            if (right) RecallRating.HARD else RecallRating.AGAIN,
                                            softLapse = true,
                                        )
                                        vm.playSfx(if (right) SfxManager.Kind.GOOD else SfxManager.Kind.BAD)
                                        haptic.performHapticFeedback(
                                            if (right) HapticFeedbackType.TextHandleMove else HapticFeedbackType.LongPress,
                                        )
                                        appendNote(true, opt)
                                        appendNote(
                                            false,
                                            if (right) "记住啦！「${revisitItem.w}」就是「${revisitItem.zh}」，已加固复习安排。"
                                            else "还是「${revisitItem.zh}」，已安排进近期复习再见一面。",
                                        )
                                        if (revisitIdx + 1 >= revisitQueue.size) {
                                            revisitQueue = emptyList()
                                            revisitIdx = 0
                                        } else {
                                            revisitIdx++
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                ) {
                                    Text(opt, maxLines = 2, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 微信式底部输入栏
        Surface(tonalElevation = 4.dp, modifier = Modifier.imePadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = {
                        Text(
                            if (challengeWord != null) "用 $challengeWord 写一句英文…"
                            else "输入英文词/短语问 Lena…",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                )
                Button(
                    enabled = inputText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = wxGreen),
                    onClick = {
                        val raw = inputText.trim()
                        inputText = ""
                        handleChatSubmit(
                            raw = raw,
                            challengeWord = challengeWord,
                            currentMsg = currentMsg,
                            ui = ui,
                            vm = vm,
                            onClearChallenge = { challengeWord = null },
                            onAppend = { isSelf, msg -> appendNote(isSelf, msg) },
                        )
                    },
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "发送", modifier = Modifier.size(18.dp))
                }
            }
        }
                }
            }
        }
    }
}

private fun handleChatSubmit(
    raw: String,
    challengeWord: String?,
    currentMsg: ChatMsg?,
    ui: LenaUiState,
    vm: LenaViewModel,
    onClearChallenge: () -> Unit,
    onAppend: (Boolean, String) -> Unit,
) {
    // 1. 造句挑战
    if (challengeWord != null && Regex("[A-Za-z]").containsMatchIn(raw) && raw.contains(' ')) {
        val tokens = Regex("[a-z]+(?:[-'][a-z]+)*").findAll(raw.lowercase()).map { it.value }.toList()
        val hit = tokens.any { tok ->
            tok == challengeWord.lowercase() || ui.forms[tok]?.equals(challengeWord, ignoreCase = true) == true
        }
        onAppend(true, raw)
        onClearChallenge()
        onAppend(
            false,
            if (hit) "成功用到了「$challengeWord」（或其词形变化）！试着大声念一遍，随手造句最容易形成长期记忆。"
            else "句子不错，不过还没看到「$challengeWord」（或词形变化），现在也可以直接发词查义。",
        )
        return
    }

    // 2. 匹配当前题中文选项直接作答（精确优先，部分匹配仅在唯一命中时提交）
    if (currentMsg != null) {
        val exactIdx = currentMsg.opts.indexOfFirst { it == raw }
        if (exactIdx >= 0) {
            vm.answerCurrentChat(exactIdx, currentMsg.id)
            return
        }
        if (raw.length >= 2) {
            val partial = currentMsg.opts.indices.filter { currentMsg.opts[it].contains(raw) }
            if (partial.size == 1) {
                vm.answerCurrentChat(partial.first(), currentMsg.id)
                return
            } else if (partial.size > 1) {
                onAppend(true, raw)
                onAppend(false, "「$raw」同时匹配了多个选项，请直接点下方完整选项确认。")
                return
            }
        }
    }

    // 3. 英文查词/短语直接弹统一词卡（含多词短语优先精确匹配 -> 候选列表，避免退化成只查首词）
    if (Regex("^[A-Za-z][A-Za-z\\s'-]{0,40}$").matches(raw)) {
        onAppend(true, raw)
        val trimmed = raw.trim()
        val lowerQuery = trimmed.lowercase()
        if (trimmed.contains(' ')) {
            val exactMatches = mutableListOf<Triple<String, String, String>>()
            val fuzzyMatches = mutableListOf<Triple<String, String, String>>()
            for ((head, detail) in ui.details) {
                for (pair in detail.p) {
                    val en = pair.getOrNull(0)?.trim().orEmpty()
                    val zh = pair.getOrNull(1)?.trim().orEmpty()
                    if (en.isEmpty() || zh.isEmpty()) continue
                    val enLower = en.lowercase()
                    if (enLower == lowerQuery) {
                        exactMatches.add(Triple(head, en, zh))
                    } else if (enLower.contains(lowerQuery) && fuzzyMatches.size < 4) {
                        fuzzyMatches.add(Triple(head, en, zh))
                    }
                }
                if (exactMatches.isNotEmpty() && fuzzyMatches.size >= 4) break
            }
            if (exactMatches.isNotEmpty()) {
                val (head, en, zh) = exactMatches.first()
                onAppend(false, "短语「$en」：$zh（关联词：$head，已打开词卡）")
                vm.openWordModal(head)
                return
            }
            if (fuzzyMatches.isNotEmpty()) {
                val lines = fuzzyMatches.joinToString("\n") { (_, en, zh) -> "• $en — $zh" }
                onAppend(false, "找到相关短语：\n$lines")
                vm.openWordModal(fuzzyMatches.first().first)
                return
            }
        }
        val firstToken = trimmed.split(Regex("\\s+")).first()
        val resolved = WordDetailsHelper.resolveWord(trimmed, ui.forms, ui.lookup)
            ?: WordDetailsHelper.resolveWord(firstToken, ui.forms, ui.lookup)
            ?: trimmed
        val info = WordDetailsHelper.getWordInfo(resolved, ui.lookup, ui.details)
        if (info.senses.isNotEmpty()) {
            val summary = info.senses.take(2).joinToString("；") { (p, z) -> "${if (p.isNotBlank()) "$p " else ""}$z" }
            val fallbackHint = if (trimmed.contains(' ') && !resolved.equals(trimmed, ignoreCase = true)) {
                "未收录短语「$trimmed」，先为你查核心词 $resolved："
            } else "$resolved："
            onAppend(false, "$fallbackHint$summary（已为你打开完整词卡）")
            vm.openWordModal(resolved)
        } else {
            onAppend(false, "词典里暂时没查到「$raw」，可以试试输入单词原形。")
        }
        return
    }

    onAppend(true, raw)
    onAppend(false, "收到啦。发我任意英文单词可以直接查释义和搭配，或者点下方选项继续今天这组词。")
}

@Composable
private fun LenaBubble(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        AsyncImage(
            model = "file:///android_asset/art/story/lena-avatar.webp",
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.widthIn(max = 290.dp),
        ) {
            Box(modifier = Modifier.padding(12.dp)) { content() }
        }
    }
}

@Composable
private fun SelfBubble(bg: Color, fg: Color, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = bg,
            modifier = Modifier.widthIn(max = 260.dp),
        ) {
            Text(
                text = text,
                color = fg,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            )
        }
    }
}
