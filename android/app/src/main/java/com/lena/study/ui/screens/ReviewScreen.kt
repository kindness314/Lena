package com.lena.study.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lena.study.core.*
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.MainTab

private enum class ReviewQueueMode(val label: String) {
    DUE("到期必刷"),
    MISTAKES("错词攻坚"),
    RECENT("今日巩固"),
}

private data class ReviewItem(val word: Word, val isRetry: Boolean = false)

private data class ReviewUndo(
    val word: String,
    val prev: WordState?,
    val prevPos: Int,
    val requeuedAt: Int?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    vm: LenaViewModel,
    ui: LenaUiState,
    onJumpTab: (MainTab) -> Unit,
) {
    var mode by remember { mutableStateOf(ReviewQueueMode.DUE) }
    var audioOnly by remember { mutableStateOf(false) }
    var roundKey by remember { mutableIntStateOf(0) }

    val dueList = remember(ui.words, ui.state.words, roundKey) { vm.dueWords() }
    val mistakeList = remember(ui.words, ui.state.words, roundKey) { vm.mistakeWords() }
    val recentList = remember(ui.words, ui.state.words, roundKey) { vm.recentWords() }

    val sourceList = when (mode) {
        ReviewQueueMode.DUE -> dueList.take(SrsEngine.REVIEW_BATCH)
        ReviewQueueMode.MISTAKES -> mistakeList.take(SrsEngine.REVIEW_BATCH)
        ReviewQueueMode.RECENT -> recentList.take(SrsEngine.REVIEW_BATCH)
    }

    val queue = remember(mode, roundKey, ui.state.settings.book) {
        mutableStateListOf<ReviewItem>().apply { addAll(sourceList.map { ReviewItem(it) }) }
    }
    var pos by remember(mode, roundKey, ui.state.settings.book) { mutableIntStateOf(0) }
    var revealed by remember(mode, roundKey, pos) { mutableStateOf(false) }
    var showHint by remember(mode, roundKey, pos) { mutableStateOf(false) }
    var lastUndo by remember(mode, roundKey, ui.state.settings.book) { mutableStateOf<ReviewUndo?>(null) }
    var missedCount by remember(mode, roundKey, ui.state.settings.book) { mutableIntStateOf(0) }

    val currentItem = queue.getOrNull(pos)

    LaunchedEffect(pos, audioOnly, mode, roundKey) {
        if (audioOnly && currentItem != null) {
            vm.speak(currentItem.word.w)
        }
    }

    fun undoLast() {
        val u = lastUndo ?: return
        lastUndo = null
        vm.restoreWordState(u.word, u.prev)
        if (u.requeuedAt != null && u.requeuedAt < queue.size && queue[u.requeuedAt].isRetry) {
            queue.removeAt(u.requeuedAt)
        }
        pos = u.prevPos
        revealed = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            title = {
                Column {
                    Text("复习", fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (dueList.isNotEmpty()) "${dueList.size} 个词到期" else mode.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            actions = {
                if (lastUndo != null) {
                    IconButton(onClick = { undoLast() }) {
                        Icon(Icons.Rounded.Undo, contentDescription = "撤销上一题")
                    }
                }
                FilterChip(
                    selected = audioOnly,
                    onClick = { audioOnly = !audioOnly },
                    label = { Text("听音闪卡") },
                    modifier = Modifier.padding(end = 10.dp),
                )
            },
        )
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mode == ReviewQueueMode.DUE,
                    onClick = { mode = ReviewQueueMode.DUE; roundKey++ },
                    label = { Text("到期必刷 ${dueList.size}") },
                )
                FilterChip(
                    selected = mode == ReviewQueueMode.MISTAKES,
                    onClick = { mode = ReviewQueueMode.MISTAKES; roundKey++ },
                    label = { Text("错词攻坚 ${mistakeList.size}") },
                )
                FilterChip(
                    selected = mode == ReviewQueueMode.RECENT,
                    onClick = { mode = ReviewQueueMode.RECENT; roundKey++ },
                    label = { Text("今日巩固 ${recentList.size}") },
                )
            }

            if (queue.isEmpty()) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (mode == ReviewQueueMode.DUE) "当前没有到期的词。" else "这里还没有可复习的记录。",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "先去聊天或小游戏接触几个词，系统会自动按遗忘曲线安排 90 秒微批次复习。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { onJumpTab(MainTab.CHAT) }) { Text("去聊天") }
                            OutlinedButton(onClick = { onJumpTab(MainTab.GAME) }) { Text("去小游戏") }
                        }
                    }
                }
            } else if (currentItem == null) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("本轮 ${sourceList.size} 个词全部巩固完成", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = "本轮回流重考 $missedCount 次 · 当前剩余到期 ${dueList.size} 个",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { roundKey++ }) {
                                Text(if (dueList.isNotEmpty()) "再刷一批到期词" else "再来一轮")
                            }
                            if (lastUndo != null) {
                                OutlinedButton(onClick = { undoLast() }) { Text("撤销上一题") }
                            }
                            OutlinedButton(onClick = { onJumpTab(MainTab.GAME) }) { Text("去玩游戏") }
                        }
                    }
                }
            } else {
                val word = currentItem.word
                val ws = ui.state.words[word.w]
                val info = WordDetailsHelper.getWordInfo(word.w, ui.lookup, ui.details, word.zh)
                val hook = if ((ws?.box ?: 0) >= 3) WordDetailsHelper.pickAdvancedHook(info) else null
                val sentKey = WordDetailsHelper.resolveEntryKey(ui.sentences, word.w)
                val sentPair = sentKey?.let { ui.sentences[it]?.firstOrNull() }
                val progress = ((pos.toFloat()) / queue.size.coerceAtLeast(1)).coerceIn(0f, 1f)

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${pos + 1} / ${queue.size}", style = MaterialTheme.typography.labelLarge)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.weight(1f))
                }

                ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (currentItem.isRetry) "本轮错词重考" else SrsEngine.describeProgress(ws),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (currentItem.isRetry) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (ui.state.settings.sound) {
                                FilledTonalIconButton(onClick = { vm.speak(word.w) }) {
                                    Icon(Icons.Rounded.VolumeUp, contentDescription = "发音")
                                }
                            }
                        }

                        if (audioOnly && !revealed) {
                            Text("听音辨词", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text("先凭读音回想拼写与意思，点下方翻开核对。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = word.w,
                                    style = MaterialTheme.typography.headlineLarge.copy(
                                        fontFamily = FontFamily.Serif,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                                if (word.ph.isNotBlank()) {
                                    Text("/${word.ph}/", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        if (SrsEngine.isLeech(ws)) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = "顽固词提示：这个词已经答错 ${ws?.wrong ?: 0} 次，翻面后优先记第一条高频短语搭配。",
                                    modifier = Modifier.padding(10.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        } else if (hook != null && !revealed) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = "熟词进阶：想一想搭配「${hook.text}」是什么意思？",
                                    modifier = Modifier.padding(10.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        if (!revealed && sentPair != null) {
                            if (showHint) {
                                Text(
                                    text = sentPair[0],
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif),
                                )
                            } else {
                                OutlinedButton(onClick = { showHint = true }) {
                                    Text("需要提示？看英文语境句")
                                }
                            }
                        }

                        if (revealed) {
                            HorizontalDivider()
                            info.senses.forEach { (posTag, zh) ->
                                Text("${if (posTag.isNotBlank()) "$posTag " else ""}$zh", style = MaterialTheme.typography.bodyLarge)
                            }
                            if (info.phrases.isNotEmpty()) {
                                Text("常见搭配（点击朗读）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                info.phrases.take(4).forEach { (en, zh) ->
                                    TextButton(onClick = { vm.speak(en) }, contentPadding = PaddingValues(0.dp)) {
                                        Text("$en — $zh")
                                    }
                                }
                            }
                            if (sentPair != null && sentPair.size >= 2) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(sentPair[0], style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif))
                                        val src = sentPair.getOrNull(2)?.let { SENTENCE_SOURCE_LABELS[it] }
                                        Text(
                                            text = if (src != null) "${sentPair[1]}（$src）" else sentPair[1],
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!revealed) {
                    Button(
                        onClick = { revealed = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                    ) {
                        Text("想好了，显示释义与搭配")
                    }
                } else {
                    val now = System.currentTimeMillis()
                    val ratings = listOf(
                        Triple(RecallRating.AGAIN, "没想起", MaterialTheme.colorScheme.error),
                        Triple(RecallRating.HARD, "模糊", MaterialTheme.colorScheme.tertiary),
                        Triple(RecallRating.GOOD, "记得", MaterialTheme.colorScheme.secondary),
                        Triple(RecallRating.EASY, "秒懂", MaterialTheme.colorScheme.primary),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ratings.forEach { (rating, label, tint) ->
                            val preview = if (currentItem.isRetry) "本轮重考"
                            else SrsEngine.formatDue(SrsEngine.previewRatingDue(ws, rating, now), now)
                            OutlinedButton(
                                onClick = {
                                    val prevSnap = ws
                                    var requeuedAt: Int? = null
                                    if (!currentItem.isRetry) vm.rateWord(word.w, rating)
                                    if (rating == RecallRating.AGAIN) {
                                        missedCount++
                                        val insertAt = (pos + 3).coerceAtMost(queue.size)
                                        queue.add(insertAt, ReviewItem(word, isRetry = true))
                                        requeuedAt = insertAt
                                    }
                                    lastUndo = ReviewUndo(word.w, prevSnap, pos, requeuedAt)
                                    pos++
                                    revealed = false
                                    showHint = false
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(label, fontWeight = FontWeight.Bold, color = tint)
                                    Text(preview, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
