package com.lena.study.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    vm: LenaViewModel,
    ui: LenaUiState,
    onJumpTab: (MainTab) -> Unit,
) {
    var mode by remember { mutableStateOf(ArcadeMode.BLITZ) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            title = { Text("词汇游乐场", fontWeight = FontWeight.SemiBold) },
        )

        SecondaryTabRow(
            selectedTabIndex = ArcadeMode.entries.indexOf(mode),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            ArcadeMode.entries.forEach { m ->
                Tab(
                    selected = mode == m,
                    onClick = { mode = m },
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

@Composable
private fun WordBlitzPane(vm: LenaViewModel, ui: LenaUiState, onJumpTab: (MainTab) -> Unit) {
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
    var toast by remember(seed) { mutableStateOf("点击任意一对英汉（含高频短语）立即开始 60 秒连消") }

    val pairs = remember(seed, wave, ui.words) {
        val sample = ui.words.shuffled().take(12)
        GameEngine.buildBlitzPairs(sample, ui.details).take(5)
    }
    val shuffledZh = remember(pairs) { pairs.shuffled() }

    LaunchedEffect(running, finished) {
        while (running && !finished) {
            delay(1000L)
            timeLeft = (timeLeft - 1).coerceAtLeast(0)
            if (timeLeft == 0) {
                finished = true
                running = false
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
            if (pair != null) vm.rateWord(pair.word.w, RecallRating.GOOD)
            selectedEnId = null
            selectedZhId = null
            if (matchedIds.size >= pairs.size) {
                wave++
                matchedIds = emptySet()
            }
        } else {
            streak = 0
            toast = "配对不对，再试一次"
            selectedEnId = null
            selectedZhId = null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("得分 $score", fontWeight = FontWeight.Bold)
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
                    Text("本局得分 $score", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("共闯到第 $wave 波，所有匹配词已同步进复习系统。")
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
    var seed by remember { mutableIntStateOf(0) }
    val word = remember(seed, ui.words) {
        ui.words.filter { it.w.length in 4..10 && Regex("^[a-zA-Z]+$").matches(it.w) }.randomOrNull()
    } ?: return
    val target = word.w.lowercase()
    val tiles = remember(seed, word.w) { GameEngine.scrambleWord(target) }
    val chosenIndices = remember(seed, word.w) { mutableStateListOf<Int>() }
    var solved by remember(seed, word.w) { mutableStateOf(false) }
    var toast by remember(seed, word.w) { mutableStateOf("按顺序点字母拼出单词") }

    val built = chosenIndices.map { tiles[it] }.joinToString("")

    LaunchedEffect(built) {
        if (!solved && built.length == target.length) {
            if (built == target) {
                solved = true
                toast = "拼对了！${word.w}"
                vm.rateWord(word.w, RecallRating.GOOD)
                vm.speak(word.w)
            } else {
                toast = "顺序差一点，点上方已放字母可退回"
            }
        }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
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
                        onClick = { chosenIndices.add(idx) },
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
                        Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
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
                        toast = "答案是 ${word.w}（已记入复习）"
                        vm.rateWord(word.w, RecallRating.AGAIN, softLapse = true)
                        vm.speak(word.w)
                    }) { Text("看答案") }
                } else {
                    Button(onClick = { seed++ }) { Text("下一个词") }
                }
            }
        }
    }
}

@Composable
private fun PhraseAgentPane(vm: LenaViewModel, ui: LenaUiState) {
    var seed by remember { mutableIntStateOf(0) }
    var hearts by remember(seed) { mutableIntStateOf(3) }
    var score by remember(seed) { mutableIntStateOf(0) }
    var qKey by remember(seed) { mutableIntStateOf(0) }
    var picked by remember(seed, qKey) { mutableStateOf<Int?>(null) }

    val question = remember(seed, qKey, ui.words) {
        ui.words.shuffled().firstNotNullOfOrNull { w ->
            GameEngine.buildAgentQuestion(w, ui.words, ui.sentences, ui.details)
        }
    } ?: return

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
                Text("得分 $score · ${GameEngine.agentRank(score)}", fontWeight = FontWeight.SemiBold)
            }

            if (hearts <= 0) {
                Text("任务结束 · 最终段位 ${GameEngine.agentRank(score)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                                vm.rateWord(question.word.w, RecallRating.GOOD)
                            } else {
                                hearts--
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
                        Button(onClick = { qKey++ }) { Text(if (hearts > 0) "下一题" else "查看战绩") }
                        OutlinedButton(onClick = { vm.openWordModal(question.word.w) }) { Text("看词卡") }
                    }
                }
            }
        }
    }
}

@Composable
private fun WordlePane(vm: LenaViewModel, ui: LenaUiState) {
    val book = ui.state.settings.book
    val today = SrsEngine.localDay()
    val dailyKey = "$book:$today"
    val dailyCompleted = dailyKey in ui.dailyWordle.completedKeys

    var dailyMode by remember(book) { mutableStateOf(!dailyCompleted) }
    var roundKey by remember { mutableIntStateOf(0) }

    val word = remember(dailyMode, roundKey, ui.words) {
        val seed = if (dailyMode && !dailyCompleted) "daily-wordle:$dailyKey" else null
        GameEngine.pickWordleCandidate(ui.words, emptySet(), seed)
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

    val kbRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

    fun submit() {
        if (done) return
        if (current.length < len) {
            toast = "需要填满 $len 个字母再提交"
            return
        }
        if (!GameEngine.isValidEnglishGuess(current, target, ui.lookup, ui.forms, ui.words)) {
            toast = "「$current」不在词典里，请输入真实英文词"
            return
        }
        val eval = GameEngine.evaluateWordleGuess(current, target)
        guesses.add(current)
        marks.add(eval)
        if (current == target) {
            won = true
            done = true
            if (dailyMode) vm.markDailyWordleDone(dailyKey)
            vm.rateWord(word.w, RecallRating.GOOD)
            vm.speak(word.w)
            toast = "破译成功！答案正是 ${word.w}"
        } else if (guesses.size >= 6) {
            done = true
            if (dailyMode) vm.markDailyWordleDone(dailyKey)
            vm.rateWord(word.w, RecallRating.AGAIN, softLapse = true)
            vm.speak(word.w)
            toast = "机会用完，答案是 ${word.w}"
        } else {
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
                label = { Text(if (dailyMode) "每日挑战 · $len 字母" else "自由刷词 · $len 字母") },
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
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(bg)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp)),
                        ) {
                            Text(
                                text = ch,
                                fontWeight = FontWeight.Bold,
                                color = if (m != null) Color.White else MaterialTheme.colorScheme.onSurface,
                            )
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
                            FilledTonalButton(
                                onClick = { if (current.length < len) current += ch },
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier.weight(1f).height(42.dp),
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
