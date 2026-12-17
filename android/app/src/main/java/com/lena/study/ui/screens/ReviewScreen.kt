package com.lena.study.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lena.study.R
import com.lena.study.core.*
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.MainTab
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlin.random.Random

private enum class ReviewQueueMode(val label: String) {
    DUE("到期必刷"),
    MISTAKES("错词攻坚"),
    RECENT("今日巩固"),
}

private data class ReviewItem(val word: Word, val isRetry: Boolean = false, val retryCount: Int = 0)

private data class ReviewUndo(
    val word: String,
    val prevWord: WordState?,
    val prevChat: ChatSession,
    val prevBookChats: Map<String, BookChatSnapshot>,
    val prevGameQueue: List<String>,
    val prevLog: List<JsonElement>,
    val prevPos: Int,
    val prevMissedCount: Int,
    val requeuedAt: Int?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    vm: LenaViewModel,
    ui: LenaUiState,
    onJumpTab: (MainTab) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var modeName by rememberSaveable { mutableStateOf(ReviewQueueMode.DUE.name) }
    val initialModeIdx = ReviewQueueMode.entries.indexOfFirst { it.name == modeName }.coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = initialModeIdx,
        pageCount = { ReviewQueueMode.entries.size },
    )
    val mode = ReviewQueueMode.entries[pagerState.currentPage]
    val scope = rememberCoroutineScope()
    var audioOnly by rememberSaveable { mutableStateOf(false) }
    var roundKey by remember { mutableIntStateOf(0) }
    var autoSwitchedOnce by remember(ui.state.settings.book) { mutableStateOf(false) }
    val effectiveAudioOnly = audioOnly && ui.state.settings.sound

    LaunchedEffect(pagerState.currentPage) {
        val targetName = ReviewQueueMode.entries[pagerState.currentPage].name
        if (modeName != targetName) {
            modeName = targetName
            roundKey++
        }
    }

    val quizStyle = ui.nativePrefs.reviewStyle == "quiz"
    var scopeAll by rememberSaveable { mutableStateOf(true) }
    val activeBookWordKeys = remember(ui.words) { ui.words.map { it.w }.toHashSet() }

    // 单次 O(N) 零排序统计三类队列数量（默认全局已学词，避免换词书后旧词遗忘断链）
    val queueCounts = remember(ui.words, ui.state.words, ui.lookup, scopeAll, roundKey) {
        val now = System.currentTimeMillis()
        var dueCnt = 0
        var mistakeCnt = 0
        var recentCnt = 0
        val states = ui.state.words
        val seen = HashSet<String>()
        fun tally(ws: WordState) {
            if (SrsEngine.isTouched(ws)) {
                if (ws.due <= now) dueCnt++ else recentCnt++
            }
            if (ws.wrong > 0) {
                val total = ws.seen + ws.wrong
                val errRate = if (total > 0) ws.wrong.toDouble() / total else 1.0
                if (!(ws.box >= 4 && errRate < 0.35)) mistakeCnt++
            }
        }
        for (w in ui.words) {
            val ws = states[w.w] ?: continue
            if (seen.add(w.w)) tally(ws)
        }
        if (scopeAll) {
            for ((key, ws) in states) {
                if (!seen.add(key)) continue
                val entry = ui.lookup[key] ?: ui.lookup[key.lowercase()]
                if (entry != null && entry.zh.isNotBlank()) tally(ws)
            }
        }
        Triple(dueCnt, mistakeCnt, recentCnt)
    }
    val dueCount = queueCounts.first
    val mistakeCount = queueCounts.second
    val recentCount = queueCounts.third

    // 首次进入若“到期必刷”为空，自动切到非空队列（错词攻坚 > 今日巩固），避免一进来就是空屏
    LaunchedEffect(ui.state.settings.book, scopeAll, dueCount, mistakeCount, recentCount) {
        if (!autoSwitchedOnce) {
            autoSwitchedOnce = true
            if (mode == ReviewQueueMode.DUE && dueCount == 0) {
                when {
                    mistakeCount > 0 -> {
                        modeName = ReviewQueueMode.MISTAKES.name
                        pagerState.scrollToPage(ReviewQueueMode.MISTAKES.ordinal)
                        roundKey++
                    }
                    recentCount > 0 -> {
                        modeName = ReviewQueueMode.RECENT.name
                        pagerState.scrollToPage(ReviewQueueMode.RECENT.ordinal)
                        roundKey++
                    }
                }
            }
        }
    }

    // 仅在开新批次或切换队列/词书/范围时排序取本批词单，单题打分期间不再反复排序
    val sourceList = remember(mode, roundKey, ui.state.settings.book, scopeAll) {
        when (mode) {
            ReviewQueueMode.DUE -> vm.dueWords(scopeAll = scopeAll).take(SrsEngine.REVIEW_BATCH)
            ReviewQueueMode.MISTAKES -> vm.mistakeWords(scopeAll = scopeAll).take(SrsEngine.REVIEW_BATCH)
            ReviewQueueMode.RECENT -> vm.recentWords(scopeAll = scopeAll).take(SrsEngine.REVIEW_BATCH)
        }
    }

    // 固定本轮开局时的初始词数，避免结算卡片因 dueCount 变 0 而错误显示“本轮 0 个词”
    val initialBatchSize = remember(mode, roundKey, ui.state.settings.book, scopeAll) { sourceList.size }
    val queue = remember(mode, roundKey, ui.state.settings.book, scopeAll) {
        mutableStateListOf<ReviewItem>().apply { addAll(sourceList.map { ReviewItem(it) }) }
    }
    var pos by remember(mode, roundKey, ui.state.settings.book, scopeAll) { mutableIntStateOf(0) }
    var revealed by remember(mode, roundKey, ui.state.settings.book, scopeAll, pos) { mutableStateOf(false) }
    var showHint by remember(mode, roundKey, ui.state.settings.book, scopeAll, pos) { mutableStateOf(false) }
    var quizPicked by remember(mode, roundKey, ui.state.settings.book, scopeAll, pos) { mutableStateOf<Int?>(null) }
    var quizWrongCommitted by remember(mode, roundKey, ui.state.settings.book, scopeAll, pos) { mutableStateOf(false) }
    var clozeInput by remember(mode, roundKey, ui.state.settings.book, scopeAll, pos) { mutableStateOf("") }
    var clozeResultText by remember(mode, roundKey, ui.state.settings.book, scopeAll, pos) { mutableStateOf<String?>(null) }
    var clozeResultGood by remember(mode, roundKey, ui.state.settings.book, scopeAll, pos) { mutableStateOf(false) }
    var lastUndo by remember(mode, roundKey, ui.state.settings.book, scopeAll) { mutableStateOf<ReviewUndo?>(null) }
    var missedCount by remember(mode, roundKey, ui.state.settings.book, scopeAll) { mutableIntStateOf(0) }
    var lastTapAt by remember(mode, roundKey, ui.state.settings.book, scopeAll) { mutableLongStateOf(0L) }
    var lastTapPos by remember(mode, roundKey, ui.state.settings.book, scopeAll) { mutableIntStateOf(-1) }
    var lastTapWord by remember(mode, roundKey, ui.state.settings.book, scopeAll) { mutableStateOf("") }

    val currentItem = queue.getOrNull(pos)
    val currentSavedCtx = remember(currentItem?.word?.w, ui.wordContexts, quizStyle) {
        if (quizStyle || currentItem == null) null
        else ui.wordContexts.entries.firstOrNull { it.key.equals(currentItem.word.w, ignoreCase = true) }?.value?.firstOrNull()
    }
    val currentCloze = remember(currentSavedCtx, currentItem?.word?.w) {
        if (currentSavedCtx == null || currentItem == null) null
        else LearningAnalytics.buildClozeFromContext(currentSavedCtx.sentence, currentItem.word.w, currentSavedCtx.surface)
    }

    LaunchedEffect(pos, effectiveAudioOnly, mode, roundKey, currentCloze != null) {
        if (effectiveAudioOnly && currentItem != null && currentCloze == null) {
            vm.speak(currentItem.word.w)
        }
    }

    fun recordRating(word: Word, rating: RecallRating, isRetry: Boolean, advance: Boolean): Boolean {
        val nowMs = System.currentTimeMillis()
        val sameItem = lastTapPos == pos && lastTapWord == word.w
        val debounceMs = if (advance) 260L else 380L
        if ((sameItem || advance) && nowMs >= lastTapAt && nowMs - lastTapAt < debounceMs) return false
        lastTapAt = nowMs
        lastTapPos = pos
        lastTapWord = word.w
        val prevWord = ui.state.words[word.w]
        val prevChat = ui.state.chat
        val prevBookChats = ui.state.bookChats
        val prevGameQueue = ui.state.gameQueue
        val prevLog = ui.state.log
        val prevMissed = missedCount
        var requeuedAt: Int? = null
        if (!isRetry) vm.rateWord(word.w, rating)
        if (rating == RecallRating.AGAIN) {
            missedCount++
            val curRetryCount = queue.getOrNull(pos)?.retryCount ?: 0
            // 与 Web 对齐：单轮最多回流重考 2 次，避免顽固词无限卡死本轮
            if (curRetryCount < SharedSpec.REVIEW_RETRY_MAX) {
                val insertAt = (pos + 3).coerceAtMost(queue.size)
                queue.add(insertAt, ReviewItem(word, isRetry = true, retryCount = curRetryCount + 1))
                requeuedAt = insertAt
            }
            vm.playSfx(SfxManager.Kind.BAD)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        } else {
            vm.playSfx(if (rating == RecallRating.EASY) SfxManager.Kind.COMBO else SfxManager.Kind.GOOD)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        lastUndo = ReviewUndo(
            word = word.w,
            prevWord = prevWord,
            prevChat = prevChat,
            prevBookChats = prevBookChats,
            prevGameQueue = prevGameQueue,
            prevLog = prevLog,
            prevPos = pos,
            prevMissedCount = prevMissed,
            requeuedAt = requeuedAt,
        )
        if (advance) {
            pos++
            revealed = false
            showHint = false
            quizPicked = null
            quizWrongCommitted = false
        }
        return true
    }

    fun submitRating(word: Word, rating: RecallRating, isRetry: Boolean) {
        recordRating(word, rating, isRetry, advance = true)
    }

    fun undoLast() {
        val u = lastUndo ?: return
        lastUndo = null
        vm.restoreWordSnapshot(u.word, u.prevWord, u.prevChat, u.prevGameQueue, u.prevBookChats, u.prevLog)
        if (u.requeuedAt != null && u.requeuedAt < queue.size && queue[u.requeuedAt].isRetry) {
            queue.removeAt(u.requeuedAt)
        }
        missedCount = u.prevMissedCount
        pos = u.prevPos
        revealed = false
        quizPicked = null
        quizWrongCommitted = false
        lastTapAt = 0L
        lastTapPos = -1
        lastTapWord = ""
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            title = {
                Column {
                    Text("复习", fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (dueCount > 0) "$dueCount 个词到期" else mode.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            actions = {
                if (lastUndo != null) {
                    IconButton(onClick = { undoLast() }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_undo),
                            contentDescription = "撤销上一题",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                TextButton(
                    onClick = {
                        scopeAll = !scopeAll
                        roundKey++
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Text(if (scopeAll) "全库" else "本册", style = MaterialTheme.typography.labelMedium)
                }
                TextButton(
                    onClick = {
                        val nextStyle = if (quizStyle) "flashcard" else "quiz"
                        vm.updateNativePrefs { it.copy(reviewStyle = nextStyle) }
                    },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Text(if (quizStyle) "四选一" else "闪卡", style = MaterialTheme.typography.labelMedium)
                }
                FilterChip(
                    selected = effectiveAudioOnly,
                    onClick = {
                        if (!ui.state.settings.sound) {
                            vm.showToast("请先在「我的 → 设置」开启英语朗读发音，再使用听音模式")
                        } else {
                            audioOnly = !audioOnly
                        }
                    },
                    label = { Text("听音") },
                    modifier = Modifier.padding(end = 10.dp),
                )
            },
        )
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = mode == ReviewQueueMode.DUE,
                onClick = {
                    if (mode == ReviewQueueMode.DUE) roundKey++
                    else scope.launch { pagerState.animateScrollToPage(ReviewQueueMode.DUE.ordinal) }
                },
                label = { Text("到期必刷 $dueCount") },
            )
            FilterChip(
                selected = mode == ReviewQueueMode.MISTAKES,
                onClick = {
                    if (mode == ReviewQueueMode.MISTAKES) roundKey++
                    else scope.launch { pagerState.animateScrollToPage(ReviewQueueMode.MISTAKES.ordinal) }
                },
                label = { Text("错词攻坚 $mistakeCount") },
            )
            FilterChip(
                selected = mode == ReviewQueueMode.RECENT,
                onClick = {
                    if (mode == ReviewQueueMode.RECENT) roundKey++
                    else scope.launch { pagerState.animateScrollToPage(ReviewQueueMode.RECENT.ordinal) }
                },
                label = { Text("今日巩固 $recentCount") },
            )
        }

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 0,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) { page ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (page != pagerState.currentPage) {
                    Box(modifier = Modifier.fillMaxSize())
                } else if (queue.isEmpty()) {
                val hasTouched = if (scopeAll) {
                    ui.state.words.values.any { SrsEngine.isTouched(it) }
                } else {
                    ui.words.any { SrsEngine.isTouched(ui.state.words[it.w]) }
                }
                val nextDue = vm.minUpcomingDue(scopeAll = scopeAll)
                val emptyTitle = when {
                    !hasTouched -> "还没有复习记录。"
                    mode == ReviewQueueMode.DUE -> "现在没有到期的词。"
                    mode == ReviewQueueMode.MISTAKES -> "当前没有历史错词。"
                    else -> "暂时没有可提前温习的新词。"
                }
                val emptyDesc = when {
                    !hasTouched -> "先去聊天或小游戏刷几个词，之后就能在这里按遗忘曲线科学复习。"
                    mode == ReviewQueueMode.DUE && nextDue != null ->
                        "下一个词将在 ${SrsEngine.formatDue(nextDue, System.currentTimeMillis())}到期。你也可以切到上方「错词攻坚」或「今日巩固」随时开练。"
                    else -> "去聊天或小游戏认识几个新词吧，练过的词会自动进入复习系统。"
                }
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = emptyTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = emptyDesc,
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
                        Text("本轮 $initialBatchSize 个词全部巩固完成", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = "本轮回流重考 $missedCount 次 · 当前剩余到期 $dueCount 个",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                if (dueCount > 0) modeName = ReviewQueueMode.DUE.name
                                roundKey++
                            }) {
                                Text(if (dueCount > 0) "再刷一批到期词" else "再来一轮")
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
                val info = remember(word.w, ui.lookup, ui.details, word.zh) {
                    WordDetailsHelper.getWordInfo(word.w, ui.lookup, ui.details, word.zh)
                }
                val hook = remember(info, ws?.box) {
                    if ((ws?.box ?: 0) >= 3) WordDetailsHelper.pickAdvancedHook(info) else null
                }
                val sentPair = remember(word.w, ui.sentences) {
                    WordDetailsHelper.resolveEntryKey(ui.sentences, word.w)?.let { ui.sentences[it]?.firstOrNull() }
                }
                val progress = ((pos.toFloat()) / queue.size.coerceAtLeast(1)).coerceIn(0f, 1f)

                val quizOptions = remember(word.w, roundKey, pos, quizStyle) {
                    if (!quizStyle) emptyList()
                    else {
                        val correctZh = GameEngine.cleanZh(word.zh).ifEmpty { word.zh }
                        val rng = Random("${word.w}:$roundKey:$pos".hashCode())
                        val targetPos = word.pos.split(':').first().trimEnd('.').lowercase()
                        val samePosPool = if (targetPos.isNotEmpty()) {
                            ui.words.asSequence()
                                .filter {
                                    it.w != word.w &&
                                        it.pos.split(':').first().trimEnd('.').lowercase() == targetPos &&
                                        GameEngine.cleanZh(it.zh) != correctZh &&
                                        it.zh.isNotBlank()
                                }
                                .map { GameEngine.cleanZh(it.zh) }
                                .distinct()
                                .toList()
                        } else emptyList()
                        val fallbackPool = ui.words.asSequence()
                            .filter { it.w != word.w && GameEngine.cleanZh(it.zh) != correctZh && it.zh.isNotBlank() }
                            .map { GameEngine.cleanZh(it.zh) }
                            .distinct()
                            .toList()
                        val distractors = (if (samePosPool.size >= 3) samePosPool else fallbackPool)
                            .shuffled(rng)
                            .take(3)
                        (distractors + correctZh).shuffled(rng)
                    }
                }
                val quizCorrectIdx = remember(quizOptions, word.zh) {
                    val correctZh = GameEngine.cleanZh(word.zh).ifEmpty { word.zh }
                    quizOptions.indexOf(correctZh).coerceAtLeast(0)
                }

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
                            val crossBookTag = if (word.w !in activeBookWordKeys) " · 其他词书/生词本" else ""
                            Text(
                                text = (if (currentItem.isRetry) "本轮错词重考" else SrsEngine.describeProgress(ws)) + crossBookTag,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (currentItem.isRetry) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (ui.state.settings.sound) {
                                FilledTonalIconButton(onClick = { vm.speak(word.w) }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_volume),
                                        contentDescription = "发音",
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        val hasClozeUnrevealed = currentCloze != null && !revealed
                        if (hasClozeUnrevealed) {
                            Text("阅读原句填空", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(
                                text = "提示：${currentCloze!!.hint}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else if (effectiveAudioOnly && !revealed) {
                            Text("听音辨词", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text("先凭读音回想拼写与意思，再选择释义或翻面核对。", color = MaterialTheme.colorScheme.onSurfaceVariant)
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

                        if (!hasClozeUnrevealed && SrsEngine.isLeech(ws)) {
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
                        } else if (!hasClozeUnrevealed && hook != null && !revealed) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                val prompt = if (hook.kind == "sense") {
                                    "熟词拓展义提示：除了常见义，还可作「${hook.text}」使用，想想它的延伸义？"
                                } else {
                                    "熟词进阶：想一想搭配「${hook.text}」是什么意思？"
                                }
                                Text(
                                    text = prompt,
                                    modifier = Modifier.padding(10.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        if (currentCloze != null && currentSavedCtx != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = currentSavedCtx.sourceTitle?.let { "来自阅读 · $it" } ?: "来自阅读原句",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    val isPrivateCtx = currentSavedCtx.isUserImported ||
                                        currentSavedCtx.sourceType == "imported" ||
                                        currentSavedCtx.sourceId.startsWith("user_") ||
                                        currentSavedCtx.sourceId.startsWith("own")
                                    Text(
                                        text = if (revealed) currentSavedCtx.sentence else currentCloze.masked,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif),
                                        modifier = Modifier.clickable(enabled = revealed) {
                                            vm.speak(currentSavedCtx.sentence, forceOffline = isPrivateCtx)
                                        },
                                    )
                                    if (!revealed) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            OutlinedTextField(
                                                value = clozeInput,
                                                onValueChange = { clozeInput = it },
                                                modifier = Modifier.weight(1f),
                                                singleLine = true,
                                                placeholder = { Text("拼出挖空的英文词") },
                                            )
                                            Button(
                                                onClick = {
                                                    val clean = clozeInput.trim()
                                                    if (clean.isEmpty()) {
                                                        revealed = true
                                                    } else {
                                                        val ok = LearningAnalytics.scoreClozeAnswer(clean, currentCloze.answer, word.w)
                                                        clozeResultGood = ok
                                                        clozeResultText = if (ok) {
                                                            "拼对了！原文词形：${currentCloze.answer}"
                                                        } else {
                                                            "差一点，原文是「${currentCloze.answer}」（词目：${word.w}）"
                                                        }
                                                        revealed = true
                                                    }
                                                },
                                            ) { Text("核对") }
                                        }
                                    }
                                    clozeResultText?.let { fb ->
                                        Text(
                                            text = fb,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (clozeResultGood) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                        } else if (!revealed && sentPair != null) {
                            if (showHint) {
                                Text(
                                    text = sentPair[0],
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif),
                                    modifier = Modifier.clickable { vm.speak(sentPair[0]) },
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
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { vm.speak(sentPair[0]) },
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(sentPair[0], style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif))
                                        val src = sentPair.getOrNull(2)?.let { SENTENCE_SOURCE_LABELS[it] }
                                        Text(
                                            text = if (src != null) "${sentPair[1]}（$src · 点此朗读）" else "${sentPair[1]}（点此朗读）",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (quizStyle && quizOptions.isNotEmpty()) {
                    if (quizPicked == null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            quizOptions.chunked(2).forEachIndexed { rIdx, row ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    row.forEachIndexed { cIdx, opt ->
                                        val oIdx = rIdx * 2 + cIdx
                                        OutlinedButton(
                                            onClick = {
                                                val ok = oIdx == quizCorrectIdx
                                                if (ok) {
                                                    quizPicked = oIdx
                                                    revealed = true
                                                    vm.playSfx(SfxManager.Kind.GOOD)
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                } else if (!quizWrongCommitted) {
                                                    // 答错即刻写入 SRS 并回流重考，避免切走页面漏记错词；仅当真正记分成功时才更新 UI 状态
                                                    if (recordRating(word, RecallRating.AGAIN, currentItem.isRetry, advance = false)) {
                                                        quizPicked = oIdx
                                                        revealed = true
                                                        quizWrongCommitted = true
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                        ) {
                                            Text(opt, maxLines = 2)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        val right = quizPicked == quizCorrectIdx
                        Text(
                            text = if (right) "选对了！选择掌握程度以提交评分并进入下一题：" else "正确答案是「${quizOptions.getOrElse(quizCorrectIdx) { word.zh }}」，已立即记入本轮重考。",
                            color = if (right) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (right) {
                                Button(
                                    onClick = { submitRating(word, RecallRating.GOOD, currentItem.isRetry) },
                                    modifier = Modifier.weight(1f),
                                ) { Text("记得 · 下一题") }
                                OutlinedButton(
                                    onClick = { submitRating(word, RecallRating.EASY, currentItem.isRetry) },
                                    modifier = Modifier.weight(1f),
                                ) { Text("秒懂 · 延长间隔") }
                            } else {
                                Button(
                                    onClick = {
                                        pos++
                                        revealed = false
                                        showHint = false
                                        quizPicked = null
                                        quizWrongCommitted = false
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                ) { Text("记住了 · 下一题") }
                            }
                        }
                    }
                } else if (quizWrongCommitted) {
                    // 四选一答错已即时记分：切回闪卡模式也不允许对同一题重复评分
                    Button(
                        onClick = {
                            pos++
                            revealed = false
                            showHint = false
                            quizPicked = null
                            quizWrongCommitted = false
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) { Text("已记入错词重考 · 下一题") }
                } else if (!revealed) {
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
                                onClick = { submitRating(word, rating, currentItem.isRetry) },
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
}
