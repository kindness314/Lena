package com.lena.study.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.lena.study.R
import com.lena.study.core.*
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.MainTab
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ArcadeMode(val label: String) {
    BLITZ("词海连消"),
    SCRAMBLE("字母拼图"),
    AGENT("短语特工"),
    WORDLE("猜词破译"),
}

/** 优先抽取用户手动加入小游戏队列的词，同时避开今日尚未在聊天里露面的词（防剧透）。 */
private fun prioritizedGamePool(
    ui: LenaUiState,
    vm: LenaViewModel,
    exclude: Set<String> = emptySet(),
): List<Word> {
    val pendingChat = vm.pendingChatWords()
    val byWord = ui.words.associateBy { it.w }
    val queued = ui.state.gameQueue
        .mapNotNull { byWord[it] }
        .filter { it.w !in exclude }
    val queuedSet = queued.map { it.w }.toSet()
    val rest = ui.words
        .filter { it.w !in queuedSet && it.w !in exclude && it.w !in pendingChat }
        .shuffled()
    val combined = queued + rest
    return if (combined.size >= 8) combined else (combined + ui.words.filter { it.w !in exclude }.shuffled()).distinctBy { it.w }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    vm: LenaViewModel,
    ui: LenaUiState,
    onJumpTab: (MainTab) -> Unit,
    isPageActive: Boolean = true,
) {
    var modeName by rememberSaveable { mutableStateOf(ArcadeMode.BLITZ.name) }
    val initialIdx = ArcadeMode.entries.indexOfFirst { it.name == modeName }.coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = initialIdx,
        pageCount = { ArcadeMode.entries.size },
    )
    val mode = ArcadeMode.entries[pagerState.currentPage]
    val scope = rememberCoroutineScope()
    val queueCount = ui.state.gameQueue.size

    LaunchedEffect(pagerState.currentPage) {
        modeName = ArcadeMode.entries[pagerState.currentPage].name
    }

    BackHandler(enabled = isPageActive && mode != ArcadeMode.BLITZ) {
        scope.launch { pagerState.animateScrollToPage(ArcadeMode.BLITZ.ordinal) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            title = {
                Column {
                    Text("词汇游乐场", fontWeight = FontWeight.SemiBold)
                    if (queueCount > 0) {
                        Text(
                            text = "小游戏词单待巩固 $queueCount 个词",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
        )

        SecondaryTabRow(
            selectedTabIndex = pagerState.currentPage,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            ArcadeMode.entries.forEach { m ->
                Tab(
                    selected = mode == m,
                    onClick = { scope.launch { pagerState.animateScrollToPage(m.ordinal) } },
                    text = { Text(m.label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 0,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { page ->
            when (ArcadeMode.entries[page]) {
                ArcadeMode.WORDLE -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) { WordlePane(vm, ui) }
                ArcadeMode.SCRAMBLE -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) { LetterScramblePane(vm, ui) }
                ArcadeMode.BLITZ -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                ) { WordBlitzPane(vm, ui, onJumpTab) }
                ArcadeMode.AGENT -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                ) { PhraseAgentPane(vm, ui) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordBlitzPane(vm: LenaViewModel, ui: LenaUiState, onJumpTab: (MainTab) -> Unit) {
    val haptic = LocalHapticFeedback.current
    var seed by remember { mutableIntStateOf(0) }
    var timeTenths by remember(seed) { mutableIntStateOf(SharedSpec.BLITZ_TOTAL_SEC * 10) }
    val timeLeft = (timeTenths + 9) / 10
    var running by remember(seed) { mutableStateOf(false) }
    var finished by remember(seed) { mutableStateOf(false) }
    var score by remember(seed) { mutableIntStateOf(0) }
    var streak by remember(seed) { mutableIntStateOf(0) }
    var wave by remember(seed) { mutableIntStateOf(1) }
    var selectedEnId by remember(seed) { mutableStateOf<String?>(null) }
    var selectedZhId by remember(seed) { mutableStateOf<String?>(null) }
    var matchedIds by remember(seed) { mutableStateOf<Set<String>>(emptySet()) }
    var newRecord by remember(seed) { mutableStateOf(false) }
    val seenWaveWords = remember(seed) { mutableSetOf<String>() }
    val missedWords = remember(seed) { mutableStateListOf<Word>() }
    val mistakenWordKeys = remember(seed) { mutableSetOf<String>() }
    val recordedWords = remember(seed) { mutableSetOf<String>() }
    var toast by remember(seed) { mutableStateOf("点击任意一对英汉（含高频短语）立即开始 ${SharedSpec.BLITZ_TOTAL_SEC} 秒连消") }

    // 切后台时自动暂停倒计时，绑定 seed 防止第二局仍持有第一局闭包
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, seed) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && running && !finished) {
                running = false
                toast = "已自动暂停，点击任意词卡继续连消"
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val bestScore = ui.nativePrefs.arcadeBest["blitz"] ?: 0

    // 每局预计算一次词池，避免每波全量过滤并打乱词书
    val sessionPool = remember(seed, ui.words) { prioritizedGamePool(ui, vm) }
    val pairs = remember(seed, wave, sessionPool) {
        val sample = sessionPool.filter { it.w !in seenWaveWords }.take(16)
            .ifEmpty { sessionPool.take(16) }
        val built = GameEngine.buildBlitzPairs(sample, ui.details).take(SharedSpec.BLITZ_WAVE_PAIRS)
        built.forEach { seenWaveWords.add(it.word.w) }
        built
    }
    val shuffledZh = remember(pairs) { pairs.shuffled() }

    LaunchedEffect(running, finished) {
        while (running && !finished) {
            delay(200L)
            timeTenths = (timeTenths - 2).coerceAtLeast(0)
            if (timeTenths == 0) {
                finished = true
                running = false
                missedWords.forEach { w ->
                    if (recordedWords.add(w.w)) {
                        vm.rateWord(w.w, RecallRating.AGAIN, softLapse = true)
                    }
                }
                newRecord = vm.updateHighScore("blitz", score)
                vm.playSfx(SfxManager.Kind.WIN)
            }
        }
    }

    fun tryMatch(enId: String?, zhId: String?) {
        if (enId == null || zhId == null) return
        if (!running) running = true
        if (enId == zhId) {
            val pair = pairs.firstOrNull { it.id == enId }
            matchedIds = matchedIds + enId
            streak++
            val mult = GameEngine.comboMultiplier(streak)
            score += 10 * mult
            val bonusTenths = (SharedSpec.BLITZ_COMBO_BONUS_SEC * 10).toInt()
            if (streak >= SharedSpec.BLITZ_COMBO_BONUS_MIN_STREAK) {
                timeTenths = (timeTenths + bonusTenths).coerceAtMost(SharedSpec.BLITZ_TOTAL_SEC * 10)
            }
            toast = if (streak >= SharedSpec.BLITZ_COMBO_BONUS_MIN_STREAK) {
                "连击 ×$mult · +${10 * mult} 分 · 回时 +${SharedSpec.BLITZ_COMBO_BONUS_SEC}s"
            } else {
                "连击 ×$mult · +${10 * mult} 分"
            }
            vm.playSfx(if (streak >= SharedSpec.BLITZ_COMBO_BONUS_MIN_STREAK) SfxManager.Kind.COMBO else SfxManager.Kind.GOOD, streak)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (pair != null && recordedWords.add(pair.word.w)) {
                val rating = if (pair.word.w in mistakenWordKeys) RecallRating.HARD else RecallRating.GOOD
                vm.rateWord(pair.word.w, rating)
            }
            selectedEnId = null
            selectedZhId = null
            if (matchedIds.size >= pairs.size) {
                wave++
                timeTenths = (timeTenths + SharedSpec.BLITZ_CLEAR_BONUS_SEC * 10).coerceAtMost(SharedSpec.BLITZ_TOTAL_SEC * 10)
                toast = "清盘！奖励 +${SharedSpec.BLITZ_CLEAR_BONUS_SEC} 秒，进入第 $wave 波"
                matchedIds = emptySet()
            }
        } else {
            val wrongPair = pairs.firstOrNull { it.id == enId }
            if (wrongPair != null) {
                mistakenWordKeys.add(wrongPair.word.w)
                if (missedWords.none { it.w == wrongPair.word.w }) missedWords.add(wrongPair.word)
                toast = "${wrongPair.en} 的意思是「${wrongPair.zh}」"
            } else {
                toast = "配对不对，再试一次"
            }
            streak = 0
            vm.playSfx(SfxManager.Kind.BAD)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            selectedEnId = null
            selectedZhId = null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("得分 $score", fontWeight = FontWeight.Bold)
                    Text("最高 ${maxOf(bestScore, score)}", color = MaterialTheme.colorScheme.primary)
                    Text("倒计时 ${timeLeft}s", fontWeight = FontWeight.Bold)
                    Text("第 $wave 波 · ×${GameEngine.comboMultiplier(streak)}")
                }
                LinearProgressIndicator(progress = { timeLeft / 60f }, modifier = Modifier.fillMaxWidth())
            }
        }

        Text(toast, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (finished) {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (newRecord) "本局得分 $score（新纪录）" else "本局得分 $score",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("共闯到第 $wave 波 · 历史最高 ${maxOf(bestScore, score)} · 所有匹配词已同步进复习系统。")
                    if (missedWords.isNotEmpty()) {
                        Text("本局失误词（点击查看词卡）：", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            missedWords.forEach { w ->
                                SuggestionChip(onClick = { vm.openWordModal(w.w) }, label = { Text("${w.w} · ${GameEngine.cleanZh(w.zh)}") })
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { seed++ }) { Text("再来一局") }
                        OutlinedButton(onClick = { onJumpTab(MainTab.REVIEW) }) { Text("去复习") }
                    }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pairs.forEach { p ->
                        val matched = p.id in matchedIds
                        val selected = selectedEnId == p.id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                matched -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                selected -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surface
                            },
                            tonalElevation = if (matched) 0.dp else 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable(enabled = !matched) {
                                    vm.playSfx(SfxManager.Kind.TAP)
                                    selectedEnId = p.id
                                    tryMatch(p.id, selectedZhId)
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = if (matched) "" else p.en,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    shuffledZh.forEach { p ->
                        val matched = p.id in matchedIds
                        val selected = selectedZhId == p.id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                matched -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                selected -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surface
                            },
                            tonalElevation = if (matched) 0.dp else 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable(enabled = !matched) {
                                    vm.playSfx(SfxManager.Kind.TAP)
                                    selectedZhId = p.id
                                    tryMatch(selectedEnId, p.id)
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = if (matched) "" else p.zh,
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LetterScramblePane(vm: LenaViewModel, ui: LenaUiState) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var seed by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    val usedWords = remember(ui.state.settings.book) { mutableSetOf<String>() }
    val bestStreak = ui.nativePrefs.arcadeBest["scramble"] ?: 0

    val word = remember(seed, ui.words) {
        val pool = prioritizedGamePool(ui, vm, exclude = usedWords)
            .filter { it.w.length in 3..14 && Regex("^[a-zA-Z]+$").matches(it.w) }
        val picked = pool.firstOrNull()
            ?: ui.words.filter { it.w.length in 3..14 && Regex("^[a-zA-Z]+$").matches(it.w) }.randomOrNull()
        picked?.also { usedWords.add(it.w) }
    } ?: return

    val target = word.w.lowercase()
    val slots = remember(seed, word.w) {
        mutableStateListOf<Pair<Char?, Boolean>>().apply {
            repeat(target.length) { add(null to false) }
        }
    }
    var solved by remember(seed, word.w) { mutableStateOf(false) }
    var usedHint by remember(seed, word.w) { mutableStateOf(false) }
    var hadWrongOrder by remember(seed, word.w) { mutableStateOf(false) }
    var toast by remember(seed, word.w) { mutableStateOf("直接用下方键盘拼出英文单词，点已填格位可清除") }

    fun checkAnswer(fromSubmit: Boolean) {
        if (solved) return
        val missing = slots.count { it.first == null }
        if (missing > 0) {
            if (fromSubmit) {
                toast = "还差 $missing 个字母未填"
                vm.playSfx(SfxManager.Kind.BAD)
            }
            return
        }
        val built = slots.mapNotNull { it.first }.joinToString("")
        if (built == target) {
            solved = true
            streak++
            vm.updateHighScore("scramble", streak)
            toast = "拼对了！${word.w} · 当前连胜 $streak"
            vm.playSfx(if (streak >= 3) SfxManager.Kind.COMBO else SfxManager.Kind.GOOD, streak)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            vm.rateWord(word.w, if (usedHint || hadWrongOrder) RecallRating.HARD else RecallRating.GOOD)
            vm.speak(word.w)
        } else {
            hadWrongOrder = true
            toast = "拼写有误，按退格或点上方字母修改，也可点「提示一位」"
            vm.playSfx(SfxManager.Kind.BAD)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    fun typeLetter(ch: Char) {
        if (solved) return
        val idx = slots.indexOfFirst { it.first == null }
        if (idx < 0) return
        vm.playSfx(SfxManager.Kind.TAP)
        slots[idx] = ch.lowercaseChar() to false
        checkAnswer(fromSubmit = false)
    }

    fun backspace() {
        if (solved) return
        for (i in slots.lastIndex downTo 0) {
            if (!slots[i].second && slots[i].first != null) {
                vm.playSfx(SfxManager.Kind.TAP)
                slots[i] = null to false
                break
            }
        }
    }

    fun revealOneHint() {
        if (solved) return
        val targetIdx = (0 until target.length).firstOrNull { i -> !slots[i].second && slots[i].first != target[i] }
            ?: return
        usedHint = true
        vm.playSfx(SfxManager.Kind.TAP)
        slots[targetIdx] = target[targetIdx] to true
        checkAnswer(fromSubmit = false)
    }

    val kbRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val availW = maxWidth
        val availH = maxHeight
        val fontScale = density.fontScale.coerceAtLeast(1f)
        // 键盘高度、间距与字号严格对标猜词破译（WordlePane）
        val baseKeyH = when {
            availH >= 520.dp -> 40.dp
            availH >= 430.dp -> 37.dp
            else -> 34.dp
        }
        val keyH = baseKeyH * fontScale.coerceAtMost(1.25f)
        val outerGap = if (availH >= 480.dp) 8.dp else 5.dp
        val actionKeyFontSp = with(density) { (11.5.dp * fontScale.coerceAtMost(1.12f)).toSp() }
        val letterKeyFontSp = with(density) { (14.dp * fontScale.coerceAtMost(1.15f)).toSp() }
        val stackButtons = fontScale >= 1.35f || availW < 310.dp
        val cardInnerW = (availW - 32.dp).coerceAtLeast(180.dp)
        val maxSlotsPerRow = ((cardInnerW + 5.dp) / 31.dp).toInt().coerceIn(5, 10)
        val slotRowCount = if (target.length > maxSlotsPerRow) 2 else 1
        val actionBtnCount = if (solved) 2 else if (ui.state.settings.sound) 3 else 2
        val estActionH = if (stackButtons) {
            (44.dp * fontScale.coerceAtMost(1.35f)) * actionBtnCount + 6.dp * (actionBtnCount - 1)
        } else {
            44.dp * fontScale.coerceAtMost(1.35f)
        }
        val estKbH = if (solved) 0.dp else (keyH * 3 + 8.dp)
        // 按最坏情况（2 行中文释义 + 2 行提示 + 卡片内边距与槽位行高）估算，避免临界高度裁切
        val estCardMinH = (168.dp + 46.dp * slotRowCount) * fontScale.coerceAtMost(1.35f)
        val estTopBarH = 38.dp * fontScale.coerceAtMost(1.35f)
        val useWholeScroll = availH < (estTopBarH + estCardMinH + estActionH + estKbH + outerGap * 4)

        val outerMod = if (useWholeScroll) {
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        } else {
            Modifier.fillMaxSize()
        }

        Column(
            modifier = outerMod,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(outerGap),
        ) {
            // 顶栏状态胶囊，对标猜词破译
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = "连胜 $streak · ${word.pos.ifBlank { "词" }} · ${target.length}字母",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = "最高连胜 ${maxOf(bestStreak, streak)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            // 中部释义 + 拼写槽位区：弹性居中；极端临界高度下中部自身也可兜底滚动，永不裁切
            val centerMod = if (useWholeScroll) {
                Modifier.fillMaxWidth().padding(vertical = 4.dp)
            } else {
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
            }
            Box(modifier = centerMod, contentAlignment = Alignment.Center) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = GameEngine.cleanZh(word.zh),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = toast,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // 按卡片实际内容宽度与词长自适应单排或均衡双排（如 14 字母排为 7+7），避免窄屏挤压或溢出
                        val slotGap = if (target.length >= 9 && slotRowCount == 1) 4.dp else 6.dp
                        val rowsIndices = if (slotRowCount == 2) {
                            val firstCount = (target.length + 1) / 2
                            listOf(0 until firstCount, firstCount until target.length)
                        } else {
                            listOf(target.indices)
                        }
                        val widestRowLen = rowsIndices.maxOf { it.count() }
                        val maxSlotW = (cardInnerW - slotGap * (widestRowLen - 1)) / widestRowLen.toFloat()
                        val slotW = minOf(40.dp, maxSlotW).coerceAtLeast(24.dp)
                        val slotH = (slotW * 1.12f).coerceIn(30.dp, 44.dp)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            rowsIndices.forEach { range ->
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(slotGap, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    for (i in range) {
                                        val (ch, locked) = slots[i]
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = when {
                                                solved -> MaterialTheme.colorScheme.secondary
                                                locked -> MaterialTheme.colorScheme.primaryContainer
                                                else -> MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            border = if (!solved && !locked && ch != null) {
                                                androidx.compose.foundation.BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                            } else {
                                                null
                                            },
                                            modifier = Modifier
                                                .width(slotW)
                                                .height(slotH)
                                                .clickable(enabled = !solved && !locked && ch != null) {
                                                    vm.playSfx(SfxManager.Kind.TAP)
                                                    slots[i] = null to false
                                                },
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = ch?.lowercaseChar()?.toString().orEmpty(),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = letterKeyFontSp,
                                                    color = when {
                                                        solved -> MaterialTheme.colorScheme.onSecondary
                                                        locked -> MaterialTheme.colorScheme.onPrimaryContainer
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 整齐等宽操作按钮栏
            if (!solved) {
                val btnPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                if (stackButtons) {
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (ui.state.settings.sound) {
                            OutlinedButton(
                                onClick = { vm.speak(word.w) },
                                contentPadding = btnPadding,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(painterResource(R.drawable.ic_volume), contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("听发音", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedButton(onClick = { revealOneHint() }, contentPadding = btnPadding, modifier = Modifier.fillMaxWidth()) {
                            Text("提示一位", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                for (i in target.indices) {
                                    slots[i] = target[i] to true
                                }
                                solved = true
                                streak = 0
                                toast = "答案是 ${word.w}（已记入复习）"
                                vm.playSfx(SfxManager.Kind.BAD)
                                vm.rateWord(word.w, RecallRating.AGAIN, softLapse = true)
                                vm.speak(word.w)
                            },
                            contentPadding = btnPadding,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("看答案", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (ui.state.settings.sound) {
                            OutlinedButton(
                                onClick = { vm.speak(word.w) },
                                contentPadding = btnPadding,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(painterResource(R.drawable.ic_volume), contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("听发音", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        OutlinedButton(
                            onClick = { revealOneHint() },
                            contentPadding = btnPadding,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("提示一位", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = {
                                for (i in target.indices) {
                                    slots[i] = target[i] to true
                                }
                                solved = true
                                streak = 0
                                toast = "答案是 ${word.w}（已记入复习）"
                                vm.playSfx(SfxManager.Kind.BAD)
                                vm.rateWord(word.w, RecallRating.AGAIN, softLapse = true)
                                vm.speak(word.w)
                            },
                            contentPadding = btnPadding,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("看答案", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // 全宽 10 列 QWERTY 键盘，规格与猜词破译完全一致
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    kbRows.forEachIndexed { rowIdx, row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (rowIdx == 2) {
                                FilledTonalButton(
                                    onClick = { checkAnswer(fromSubmit = true) },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.weight(1.5f).height(keyH),
                                ) {
                                    Text(
                                        text = "提交",
                                        fontSize = actionKeyFontSp,
                                        lineHeight = actionKeyFontSp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            row.forEach { ch ->
                                FilledTonalButton(
                                    onClick = { typeLetter(ch) },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.weight(1f).height(keyH),
                                ) {
                                    Text(
                                        text = ch.lowercaseChar().toString(),
                                        fontSize = letterKeyFontSp,
                                        lineHeight = letterKeyFontSp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            if (rowIdx == 2) {
                                FilledTonalButton(
                                    onClick = { backspace() },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.weight(1.3f).height(keyH),
                                ) {
                                    Text(
                                        text = "退格",
                                        fontSize = actionKeyFontSp,
                                        lineHeight = actionKeyFontSp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (stackButtons) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { seed++ },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("下一个词", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    OutlinedButton(
                        onClick = { vm.openWordModal(word.w) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("看词卡", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { seed++ },
                        modifier = Modifier.weight(1f),
                    ) { Text("下一个词", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    OutlinedButton(
                        onClick = { vm.openWordModal(word.w) },
                        modifier = Modifier.weight(1f),
                    ) { Text("看词卡", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhraseAgentPane(vm: LenaViewModel, ui: LenaUiState) {
    val haptic = LocalHapticFeedback.current
    var seed by remember { mutableIntStateOf(0) }
    var hearts by remember(seed) { mutableIntStateOf(3) }
    var score by remember(seed) { mutableIntStateOf(0) }
    var qKey by remember(seed) { mutableIntStateOf(0) }
    var picked by remember(seed, qKey) { mutableStateOf<Int?>(null) }
    var showResult by remember(seed) { mutableStateOf(false) }
    var newRecord by remember(seed) { mutableStateOf(false) }
    val seenWords = remember(seed) { mutableSetOf<String>() }
    val missedWords = remember(seed) { mutableStateListOf<Word>() }
    val bestScore = ui.nativePrefs.arcadeBest["agent"] ?: 0

    // 每局预计算一次有序题池，避免每换一题全量过滤并打乱整本词书
    val orderedPool = remember(seed, ui.words) {
        val pool = prioritizedGamePool(ui, vm)
        val (phrasePool, fallbackPool) = pool.partition { GameEngine.hasValidPhrases(it, ui.details) }
        phrasePool + fallbackPool
    }
    val question = remember(seed, qKey, orderedPool) {
        orderedPool.firstNotNullOfOrNull { w ->
            if (w.w in seenWords) null
            else GameEngine.buildAgentQuestion(w, ui.words, ui.sentences, ui.details)
        }?.also { seenWords.add(it.word.w) }
    }
    if (question == null) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("当前词书暂未匹配到新的短语填空题", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Button(onClick = { seenWords.clear(); seed++ }) { Text("重置题池再出勤") }
            }
        }
        return
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { i ->
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(if (i < hearts) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                        )
                    }
                }
                Text("得分 $score · 最高 ${maxOf(bestScore, score)} · ${GameEngine.agentRank(score)}", fontWeight = FontWeight.SemiBold)
            }

            if (showResult) {
                Text(
                    text = if (newRecord) "任务结束 · 新纪录 $score 分" else "任务结束 · 最终段位 ${GameEngine.agentRank(score)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text("本局共答对 $score 题 · 历史最高 ${maxOf(bestScore, score)} 分。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (missedWords.isNotEmpty()) {
                    Text("失误复盘（点击打开词卡）：", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        missedWords.forEach { w ->
                            SuggestionChip(onClick = { vm.openWordModal(w.w) }, label = { Text("${w.w} · ${GameEngine.cleanZh(w.zh)}") })
                        }
                    }
                }
                Button(onClick = { seed++ }) { Text("重新出勤") }
            } else {
                val badgeText = when (question.kind) {
                    "phrase-sentence" -> "句中短语填空"
                    "phrase" -> "短语释义速配"
                    else -> "真实语境例句"
                }
                Text(badgeText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (question.kind == "phrase") {
                    Text(
                        text = question.clueZh,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (picked != null) question.answer else "________",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif),
                        color = if (picked != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "${question.before}${if (picked != null) question.answer else "____"}${question.after}",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
                    )
                    Text(question.clueZh, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                question.options.forEachIndexed { idx, opt ->
                    val isRight = idx == question.correctIndex
                    val isPicked = picked == idx
                    OutlinedButton(
                        enabled = picked == null,
                        onClick = {
                            picked = idx
                            if (isRight) {
                                score++
                                if (vm.updateHighScore("agent", score)) newRecord = true
                                vm.playSfx(if (score >= 3) SfxManager.Kind.COMBO else SfxManager.Kind.GOOD, score)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.rateWord(question.word.w, RecallRating.GOOD)
                            } else {
                                hearts = (hearts - 1).coerceAtLeast(0)
                                if (missedWords.none { it.w == question.word.w }) missedWords.add(question.word)
                                vm.playSfx(SfxManager.Kind.BAD)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                vm.rateWord(question.word.w, RecallRating.AGAIN, softLapse = true)
                            }
                            vm.speak("${question.before}${question.answer}${question.after}")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = when {
                                picked != null && isRight -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                isPicked && !isRight -> MaterialTheme.colorScheme.error.copy(alpha = 0.18f)
                                else -> Color.Transparent
                            },
                        ),
                    ) {
                        Text(opt, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (picked != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            if (hearts > 0) qKey++
                            else showResult = true
                        }) { Text(if (hearts > 0) "下一题" else "查看战绩") }
                        OutlinedButton(onClick = { vm.openWordModal(question.word.w) }) { Text("看词卡") }
                    }
                }
            }
        }
    }
}

@Composable
private fun WordlePane(vm: LenaViewModel, ui: LenaUiState) {
    val haptic = LocalHapticFeedback.current
    val book = ui.state.settings.book
    val today = SrsEngine.localDay()
    val dailyKey = "$book:$today"
    val dailyCompleted = dailyKey in ui.dailyWordle.completedKeys

    var dailyMode by remember(book) { mutableStateOf(!dailyCompleted) }
    var roundKey by remember { mutableIntStateOf(0) }
    var winStreak by remember(book) { mutableIntStateOf(0) }
    val usedFreeWords = remember(book) { mutableSetOf<String>() }
    val bestStreak = ui.nativePrefs.arcadeBest["wordle"] ?: 0

    // 绑定会话固定日期，避免跨零点把昨天的每日题错写到新日期
    val sessionDailyKey = remember(book, roundKey, dailyMode) { dailyKey }
    val word = remember(dailyMode, sessionDailyKey, roundKey, ui.words) {
        val seed = if (dailyMode && !dailyCompleted) "daily-wordle:$sessionDailyKey" else null
        val exclude = if (seed == null) usedFreeWords + vm.pendingChatWords() else emptySet()
        GameEngine.pickWordleCandidate(ui.words, exclude, seed)?.also {
            if (seed == null) usedFreeWords.add(it.w)
        }
    } ?: return

    val target = word.w.lowercase()
    val len = target.length
    val guesses = remember(word.w, roundKey) { mutableStateListOf<String>() }
    val marks = remember(word.w, roundKey) { mutableStateListOf<List<WordleMark>>() }
    var current by remember(word.w, roundKey) { mutableStateOf("") }
    var done by remember(word.w, roundKey) { mutableStateOf(false) }
    var won by remember(word.w, roundKey) { mutableStateOf(false) }
    var showZh by remember(word.w, roundKey) { mutableStateOf(false) }
    var toast by remember(word.w, roundKey) { mutableStateOf("猜一个 $len 个字母的英文词：绿=全对 · 黄=字母对位置错 · 灰=不含") }

    // 实时计算 26 个键盘按键的最高状态色（CORRECT > PRESENT > ABSENT）
    val keyRank = remember(guesses.size, marks.size) {
        val map = mutableMapOf<Char, WordleMark>()
        fun priority(m: WordleMark): Int = when (m) {
            WordleMark.CORRECT -> 3
            WordleMark.PRESENT -> 2
            WordleMark.ABSENT -> 1
        }
        guesses.forEachIndexed { r, g ->
            val rowM = marks.getOrNull(r) ?: return@forEachIndexed
            g.forEachIndexed { c, ch ->
                val m = rowM.getOrNull(c) ?: return@forEachIndexed
                val prev = map[ch]
                if (prev == null || priority(m) > priority(prev)) {
                    map[ch] = m
                }
            }
        }
        map.toMap()
    }

    val kbRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

    fun submit() {
        if (done) return
        if (current.length < len) {
            toast = "需要填满 $len 个字母再提交"
            return
        }
        if (!GameEngine.isValidEnglishGuess(current, target, ui.lookup, ui.forms, ui.words)) {
            toast = "「$current」不在词典里，请输入真实英文词"
            vm.playSfx(SfxManager.Kind.BAD)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            return
        }
        val eval = GameEngine.evaluateWordleGuess(current, target)
        guesses.add(current)
        marks.add(eval)
        if (current == target) {
            won = true
            done = true
            winStreak++
            vm.updateHighScore("wordle", winStreak)
            vm.playSfx(SfxManager.Kind.WIN)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (dailyMode) vm.markDailyWordleDone(sessionDailyKey)
            val strongRecall = guesses.size <= SharedSpec.WORDLE_GOOD_MAX_ATTEMPTS && !showZh
            vm.rateWord(word.w, if (strongRecall) RecallRating.GOOD else RecallRating.HARD)
            vm.speak(word.w)
            toast = "破译成功！答案正是 ${word.w} · 连胜 $winStreak"
        } else if (guesses.size >= 6) {
            done = true
            winStreak = 0
            vm.playSfx(SfxManager.Kind.BAD)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (dailyMode) vm.markDailyWordleDone(sessionDailyKey)
            vm.rateWord(word.w, RecallRating.AGAIN, softLapse = true)
            vm.speak(word.w)
            toast = "机会用完，答案是 ${word.w}"
        } else {
            vm.playSfx(SfxManager.Kind.TAP)
            toast = "还有 ${6 - guesses.size} 次机会"
        }
        current = ""
    }

    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val availW = maxWidth
        val availH = maxHeight
        val fontScale = density.fontScale.coerceAtLeast(1f)
        val baseKeyH = when {
            availH >= 520.dp -> 40.dp
            availH >= 430.dp -> 37.dp
            else -> 34.dp
        }
        val keyH = baseKeyH * fontScale.coerceAtMost(1.25f)
        val rowGap = if (availH >= 500.dp) 5.dp else 4.dp
        val colGap = 4.dp
        val outerGap = if (availH >= 480.dp) 6.dp else 4.dp

        // 仅当极端矮屏或超大系统字体导致「顶栏 + 6×26dp 字格 + 底栏」超出整屏时退回整屏滚动，防格区塌缩或键盘裁剪
        val stackDoneButtons = fontScale >= 1.35f || availW < 320.dp
        val estHeaderH = (34.dp + (if (showZh) 26.dp else 0.dp) + 22.dp) * fontScale
        val estBottomH = if (done) {
            if (stackDoneButtons) (48.dp * fontScale.coerceAtMost(1.6f) * 2 + 8.dp) else (48.dp * fontScale.coerceAtMost(1.35f))
        } else {
            (keyH * 3 + 8.dp)
        }
        val estTotalMinH = estHeaderH + estBottomH + outerGap * (if (showZh) 4 else 3) + rowGap * 5 + 156.dp
        val useWholeScroll = availH < estTotalMinH

        // 固定 10 列键盘的按键文字按物理 dp 锁定字号，避免 200% 大字体下「提交/退格」换行裁剪
        val actionKeyFontSp = with(density) { 11.5.dp.toSp() }
        val letterKeyFontSp = with(density) { 14.dp.toSp() }

        val outerColMod = if (useWholeScroll) {
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        } else {
            Modifier.fillMaxSize()
        }

        Column(
            modifier = outerColMod,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(outerGap),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(enabled = !dailyCompleted) {
                                dailyMode = !dailyMode
                                roundKey++
                            },
                    ) {
                        Text(
                            text = when {
                                dailyMode -> "每日挑战 · ${len}字母"
                                dailyCompleted -> "今日挑战已完成 · 自由刷词 · 最高连胜 ${maxOf(bestStreak, winStreak)}"
                                else -> "自由刷词 · 最高连胜 ${maxOf(bestStreak, winStreak)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (showZh) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { showZh = !showZh },
                ) {
                    Text(
                        text = if (showZh) "隐藏提示" else "中文提示",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (showZh) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }

            if (showZh) {
                Text(
                    text = GameEngine.cleanZh(word.zh),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                text = toast,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )

            if (useWholeScroll) {
                val maxTileW = (availW - colGap * (len - 1)) / len.toFloat()
                val tileSize = minOf(36.dp, maxTileW).coerceAtLeast(26.dp)
                WordleBoard(
                    len = len,
                    guesses = guesses,
                    current = current,
                    marks = marks,
                    tileSize = tileSize,
                    rowGap = rowGap,
                    colGap = colGap,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                )
            } else {
                // 由 Compose 按顶栏与底部键盘的实际测量高度分配精确剩余空间
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    val gridAvailH = (maxHeight - rowGap * 5).coerceAtLeast(0.dp)
                    val needsGridScroll = gridAvailH < 156.dp
                    val maxTileH = if (needsGridScroll) 30.dp else gridAvailH / 6f
                    val maxTileW = (maxWidth - colGap * (len - 1)) / len.toFloat()
                    val tileSize = minOf(maxTileH, maxTileW, 48.dp).coerceAtLeast(26.dp)
                    val gridMod = if (needsGridScroll) {
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    } else {
                        Modifier.fillMaxWidth()
                    }
                    WordleBoard(
                        len = len,
                        guesses = guesses,
                        current = current,
                        marks = marks,
                        tileSize = tileSize,
                        rowGap = rowGap,
                        colGap = colGap,
                        modifier = gridMod,
                    )
                }
            }

            if (done) {
                if (stackDoneButtons) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                dailyMode = false
                                roundKey++
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = if (won) "继续自由刷词" else "再猜一词",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = { vm.openWordModal(word.w) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("查看词卡", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                dailyMode = false
                                roundKey++
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = if (won) "继续自由刷词" else "再猜一词",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = { vm.openWordModal(word.w) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("查看词卡", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    kbRows.forEachIndexed { idx, row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (idx == 2) {
                                FilledTonalButton(
                                    onClick = { submit() },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.weight(1.5f).height(keyH),
                                ) {
                                    Text(
                                        text = "提交",
                                        fontSize = actionKeyFontSp,
                                        lineHeight = actionKeyFontSp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                            val correctBg = if (isDarkSurface) Color(0xFF2E9A62) else Color(0xFF1F7A4D)
                            val presentBg = if (isDarkSurface) Color(0xFFC08312) else Color(0xFF966200)
                            val absentBg = if (isDarkSurface) Color(0xFF52505A) else Color(0xFF6B6770)
                            row.forEach { ch ->
                                val km = keyRank[ch]
                                val keyColors = when (km) {
                                    WordleMark.CORRECT -> ButtonDefaults.filledTonalButtonColors(
                                        containerColor = correctBg,
                                        contentColor = Color.White,
                                    )
                                    WordleMark.PRESENT -> ButtonDefaults.filledTonalButtonColors(
                                        containerColor = presentBg,
                                        contentColor = Color.White,
                                    )
                                    WordleMark.ABSENT -> ButtonDefaults.filledTonalButtonColors(
                                        containerColor = absentBg,
                                        contentColor = Color.White,
                                    )
                                    null -> ButtonDefaults.filledTonalButtonColors()
                                }
                                val keyDesc = when (km) {
                                    WordleMark.CORRECT -> "字母 ${ch.lowercaseChar()}，位置正确"
                                    WordleMark.PRESENT -> "字母 ${ch.lowercaseChar()}，存在但位置错"
                                    WordleMark.ABSENT -> "字母 ${ch.lowercaseChar()}，不在单词中"
                                    null -> "字母 ${ch.lowercaseChar()}"
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (current.length < len) {
                                            vm.playSfx(SfxManager.Kind.TAP)
                                            current += ch
                                        }
                                    },
                                    colors = keyColors,
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(keyH)
                                        .semantics { contentDescription = keyDesc },
                                ) {
                                    Text(
                                        text = ch.lowercaseChar().toString(),
                                        fontSize = letterKeyFontSp,
                                        lineHeight = letterKeyFontSp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            if (idx == 2) {
                                FilledTonalButton(
                                    onClick = { if (current.isNotEmpty()) current = current.dropLast(1) },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.weight(1.3f).height(keyH),
                                ) {
                                    Text(
                                        text = "退格",
                                        fontSize = actionKeyFontSp,
                                        lineHeight = actionKeyFontSp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WordleBoard(
    len: Int,
    guesses: List<String>,
    current: String,
    marks: List<List<WordleMark>>,
    tileSize: androidx.compose.ui.unit.Dp,
    rowGap: androidx.compose.ui.unit.Dp,
    colGap: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val isDarkSurface = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val tileCorrectBg = if (isDarkSurface) Color(0xFF2E9A62) else Color(0xFF1F7A4D)
    val tilePresentBg = if (isDarkSurface) Color(0xFFC08312) else Color(0xFF966200)
    val tileAbsentBg = if (isDarkSurface) Color(0xFF52505A) else Color(0xFF6B6770)
    val tileFontSp = with(density) { (tileSize * 0.44f).coerceIn(12.dp, 20.dp).toSp() }
    val hintFontSp = with(density) { (tileSize * 0.2f).coerceIn(7.dp, 9.dp).toSp() }
    Column(
        verticalArrangement = Arrangement.spacedBy(rowGap),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        for (r in 0 until 6) {
            val rowWord = when {
                r < guesses.size -> guesses[r]
                r == guesses.size -> current
                else -> ""
            }
            val rowMarks = marks.getOrNull(r)
            Row(
                horizontalArrangement = Arrangement.spacedBy(colGap, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (c in 0 until len) {
                    val ch = rowWord.getOrNull(c)?.lowercaseChar()?.toString().orEmpty()
                    val m = rowMarks?.getOrNull(c)
                    val bg = when (m) {
                        WordleMark.CORRECT -> tileCorrectBg
                        WordleMark.PRESENT -> tilePresentBg
                        WordleMark.ABSENT -> tileAbsentBg
                        null -> MaterialTheme.colorScheme.surface
                    }
                    val stateDesc = when (m) {
                        WordleMark.CORRECT -> "位置正确"
                        WordleMark.PRESENT -> "存在但位置错误"
                        WordleMark.ABSENT -> "不在单词中"
                        null -> if (ch.isNotEmpty()) "待提交" else "空"
                    }
                    val symbolHint = when (m) {
                        WordleMark.CORRECT -> "✓"
                        WordleMark.PRESENT -> "•"
                        WordleMark.ABSENT -> "×"
                        null -> ""
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(tileSize)
                            .clip(RoundedCornerShape(7.dp))
                            .background(bg)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(7.dp))
                            .semantics {
                                contentDescription = "第 ${r + 1} 行第 ${c + 1} 格，${ch.ifEmpty { "空" }}，$stateDesc"
                            },
                    ) {
                        Text(
                            text = ch,
                            fontSize = tileFontSp,
                            lineHeight = tileFontSp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            color = if (m != null) Color.White else MaterialTheme.colorScheme.onSurface,
                        )
                        if (symbolHint.isNotEmpty()) {
                            Text(
                                text = symbolHint,
                                fontSize = hintFontSp,
                                lineHeight = hintFontSp,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 2.dp, top = 0.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
