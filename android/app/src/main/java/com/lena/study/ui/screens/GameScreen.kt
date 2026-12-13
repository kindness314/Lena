package com.lena.study.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
) {
    var modeName by rememberSaveable { mutableStateOf(ArcadeMode.BLITZ.name) }
    val mode = ArcadeMode.entries.firstOrNull { it.name == modeName } ?: ArcadeMode.BLITZ
    val queueCount = ui.state.gameQueue.size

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
            selectedTabIndex = ArcadeMode.entries.indexOf(mode),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            ArcadeMode.entries.forEach { m ->
                Tab(
                    selected = mode == m,
                    onClick = { modeName = m.name },
                    text = { Text(m.label, maxLines = 1, style = MaterialTheme.typography.labelMedium) },
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
        ) {
            when (mode) {
                ArcadeMode.BLITZ -> WordBlitzPane(vm, ui, onJumpTab)
                ArcadeMode.SCRAMBLE -> LetterScramblePane(vm, ui)
                ArcadeMode.AGENT -> PhraseAgentPane(vm, ui)
                ArcadeMode.WORDLE -> WordlePane(vm, ui)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordBlitzPane(vm: LenaViewModel, ui: LenaUiState, onJumpTab: (MainTab) -> Unit) {
    val haptic = LocalHapticFeedback.current
    var seed by remember { mutableIntStateOf(0) }
    var timeLeft by remember(seed) { mutableIntStateOf(60) }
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
    var toast by remember(seed) { mutableStateOf("点击任意一对英汉（含高频短语）立即开始 60 秒连消") }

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

    val pairs = remember(seed, wave, ui.words) {
        val sample = prioritizedGamePool(ui, vm, exclude = seenWaveWords).take(14)
        val built = GameEngine.buildBlitzPairs(sample, ui.details).take(5)
        built.forEach { seenWaveWords.add(it.word.w) }
        built
    }
    val shuffledZh = remember(pairs) { pairs.shuffled() }

    LaunchedEffect(running, finished) {
        while (running && !finished) {
            delay(1000L)
            timeLeft = (timeLeft - 1).coerceAtLeast(0)
            if (timeLeft == 0) {
                finished = true
                running = false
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
            if (streak % 4 == 0) timeLeft = (timeLeft + 2).coerceAtMost(60)
            toast = "连击 ×$mult · +${10 * mult} 分"
            vm.playSfx(if (streak >= 3) SfxManager.Kind.COMBO else SfxManager.Kind.GOOD, streak)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            if (pair != null) {
                val rating = if (pair.word.w in mistakenWordKeys) RecallRating.HARD else RecallRating.GOOD
                vm.rateWord(pair.word.w, rating)
            }
            selectedEnId = null
            selectedZhId = null
            if (matchedIds.size >= pairs.size) {
                wave++
                matchedIds = emptySet()
            }
        } else {
            val wrongPair = pairs.firstOrNull { it.id == enId }
            if (wrongPair != null) {
                mistakenWordKeys.add(wrongPair.word.w)
                if (missedWords.none { it.w == wrongPair.word.w }) missedWords.add(wrongPair.word)
            }
            streak = 0
            toast = "配对不对，再试一次"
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LetterScramblePane(vm: LenaViewModel, ui: LenaUiState) {
    val haptic = LocalHapticFeedback.current
    var seed by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    val usedWords = remember(ui.state.settings.book) { mutableSetOf<String>() }
    val bestStreak = ui.nativePrefs.arcadeBest["scramble"] ?: 0

    val word = remember(seed, ui.words) {
        val pool = prioritizedGamePool(ui, vm, exclude = usedWords)
            .filter { it.w.length in 4..10 && Regex("^[a-zA-Z]+$").matches(it.w) }
        val picked = pool.firstOrNull()
            ?: ui.words.filter { it.w.length in 4..10 && Regex("^[a-zA-Z]+$").matches(it.w) }.randomOrNull()
        picked?.also { usedWords.add(it.w) }
    } ?: return

    val target = word.w.lowercase()
    val tiles = remember(seed, word.w) { GameEngine.scrambleWord(target) }
    val chosenIndices = remember(seed, word.w) { mutableStateListOf<Int>() }
    var solved by remember(seed, word.w) { mutableStateOf(false) }
    var hadWrongOrder by remember(seed, word.w) { mutableStateOf(false) }
    var toast by remember(seed, word.w) { mutableStateOf("按顺序点字母拼出单词") }

    val built = chosenIndices.map { tiles[it] }.joinToString("")

    LaunchedEffect(built) {
        if (!solved && built.length == target.length) {
            if (built == target) {
                solved = true
                streak++
                vm.updateHighScore("scramble", streak)
                toast = "拼对了！${word.w} · 当前连胜 $streak"
                vm.playSfx(if (streak >= 3) SfxManager.Kind.COMBO else SfxManager.Kind.GOOD, streak)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                vm.rateWord(word.w, if (hadWrongOrder) RecallRating.HARD else RecallRating.GOOD)
                vm.speak(word.w)
            } else {
                hadWrongOrder = true
                toast = "顺序差一点，点上方已放字母可退回"
                vm.playSfx(SfxManager.Kind.BAD)
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("连胜 $streak", style = MaterialTheme.typography.labelLarge)
                Text("最高连胜 ${maxOf(bestStreak, streak)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Text(GameEngine.cleanZh(word.zh), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(toast, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (i in target.indices) {
                    val tileIdx = chosenIndices.getOrNull(i)
                    val ch = tileIdx?.let { tiles[it].uppercaseChar().toString() } ?: ""
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (solved) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(40.dp)
                            .clickable(enabled = !solved && tileIdx != null) {
                                vm.playSfx(SfxManager.Kind.TAP)
                                chosenIndices.removeAt(i)
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = ch,
                                fontWeight = FontWeight.Bold,
                                color = if (solved) Color.White else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tiles.forEachIndexed { idx, ch ->
                    val used = idx in chosenIndices
                    FilledTonalButton(
                        enabled = !used && !solved,
                        onClick = {
                            vm.playSfx(SfxManager.Kind.TAP)
                            chosenIndices.add(idx)
                        },
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Text(ch.uppercaseChar().toString(), fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ui.state.settings.sound) {
                    OutlinedButton(onClick = { vm.speak(word.w) }) {
                        Icon(painterResource(R.drawable.ic_volume), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("听发音")
                    }
                }
                if (!solved) {
                    OutlinedButton(onClick = {
                        chosenIndices.clear()
                        for (c in target) {
                            val ti = tiles.indices.first { tiles[it] == c && it !in chosenIndices }
                            chosenIndices.add(ti)
                        }
                        solved = true
                        streak = 0
                        toast = "答案是 ${word.w}（已记入复习）"
                        vm.playSfx(SfxManager.Kind.BAD)
                        vm.rateWord(word.w, RecallRating.AGAIN, softLapse = true)
                        vm.speak(word.w)
                    }) { Text("看答案") }
                } else {
                    Button(onClick = { seed++ }) { Text("下一个词") }
                    OutlinedButton(onClick = { vm.openWordModal(word.w) }) { Text("看词卡") }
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

    val question = remember(seed, qKey, ui.words) {
        val pool = prioritizedGamePool(ui, vm, exclude = seenWords)
        pool.firstNotNullOfOrNull { w ->
            GameEngine.buildAgentQuestion(w, ui.words, ui.sentences, ui.details)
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
                Text(
                    text = "${question.before}${if (picked != null) question.answer else "____"}${question.after}",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
                )
                Text(question.clueZh, color = MaterialTheme.colorScheme.onSurfaceVariant)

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
            vm.rateWord(word.w, RecallRating.GOOD)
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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            SuggestionChip(
                onClick = {
                    if (!dailyCompleted) {
                        dailyMode = !dailyMode
                        roundKey++
                    }
                },
                label = { Text(if (dailyMode) "每日挑战 · $len 字母" else "自由刷词 · 最高连胜 ${maxOf(bestStreak, winStreak)}") },
            )
            OutlinedButton(onClick = { showZh = !showZh }) { Text(if (showZh) "隐藏提示" else "中文提示") }
        }

        if (showZh) {
            Text(GameEngine.cleanZh(word.zh), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        }
        Text(toast, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            for (r in 0 until 6) {
                val rowWord = when {
                    r < guesses.size -> guesses[r]
                    r == guesses.size -> current
                    else -> ""
                }
                val rowMarks = marks.getOrNull(r)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                ) {
                    for (c in 0 until len) {
                        val ch = rowWord.getOrNull(c)?.uppercaseChar()?.toString().orEmpty()
                        val m = rowMarks?.getOrNull(c)
                        val bg = when (m) {
                            WordleMark.CORRECT -> Color(0xFF1F7A4D)
                            WordleMark.PRESENT -> Color(0xFF966200)
                            WordleMark.ABSENT -> Color(0xFF6B6770)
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
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(bg)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                .semantics {
                                    contentDescription = "第 ${r + 1} 行第 ${c + 1} 格，${ch.ifEmpty { "空" }}，$stateDesc"
                                },
                        ) {
                            Text(
                                text = ch,
                                fontWeight = FontWeight.Bold,
                                color = if (m != null) Color.White else MaterialTheme.colorScheme.onSurface,
                            )
                            if (symbolHint.isNotEmpty()) {
                                Text(
                                    text = symbolHint,
                                    fontSize = 9.sp,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(end = 3.dp, top = 1.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        if (done) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    dailyMode = false
                    roundKey++
                }) { Text(if (won) "继续自由刷词" else "再猜一词") }
                OutlinedButton(onClick = { vm.openWordModal(word.w) }) { Text("查看词卡") }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
                kbRows.forEachIndexed { idx, row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        if (idx == 2) {
                            FilledTonalButton(
                                onClick = { submit() },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.weight(1.5f).height(42.dp),
                            ) { Text("提交", style = MaterialTheme.typography.labelSmall) }
                        }
                        row.forEach { ch ->
                            val km = keyRank[ch]
                            val keyColors = when (km) {
                                WordleMark.CORRECT -> ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color(0xFF1F7A4D),
                                    contentColor = Color.White,
                                )
                                WordleMark.PRESENT -> ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color(0xFF966200),
                                    contentColor = Color.White,
                                )
                                WordleMark.ABSENT -> ButtonDefaults.filledTonalButtonColors(
                                    containerColor = Color(0xFF6B6770),
                                    contentColor = Color.White,
                                )
                                null -> ButtonDefaults.filledTonalButtonColors()
                            }
                            val keyDesc = when (km) {
                                WordleMark.CORRECT -> "字母 ${ch.uppercaseChar()}，位置正确"
                                WordleMark.PRESENT -> "字母 ${ch.uppercaseChar()}，存在但位置错"
                                WordleMark.ABSENT -> "字母 ${ch.uppercaseChar()}，不在单词中"
                                null -> "字母 ${ch.uppercaseChar()}"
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
                                    .height(42.dp)
                                    .semantics { contentDescription = keyDesc },
                            ) { Text(ch.uppercaseChar().toString(), fontWeight = FontWeight.SemiBold) }
                        }
                        if (idx == 2) {
                            FilledTonalButton(
                                onClick = { if (current.isNotEmpty()) current = current.dropLast(1) },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.weight(1.3f).height(42.dp),
                            ) { Text("退格", style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            }
        }
    }
}
