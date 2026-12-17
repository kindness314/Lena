package com.lena.study.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lena.study.BuildConfig
import com.lena.study.R
import com.lena.study.core.*
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.MainTab
import com.lena.study.ui.SecureDialogOverlayGuard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale

private enum class ProfileSubTab(val label: String) {
    PROGRESS("学习进度"),
    BOOKS("词书"),
    SETTINGS("设置"),
}

private fun formatSpeechRate(rate: Float): String =
    String.format(Locale.US, "%.2fx", rate).removeSuffix("0").removeSuffix(".")

private fun formatRelativeDays(daysLeft: Long): String = when {
    daysLeft == 0L -> "就是今天"
    daysLeft == 1L -> "就在明天"
    daysLeft > 1L -> "还有 $daysLeft 天"
    daysLeft == -1L -> "已过去 1 天"
    else -> "已过去 ${-daysLeft} 天"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    vm: LenaViewModel,
    ui: LenaUiState,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onImportKokoroArchive: () -> Unit,
    onRequestNotificationPermission: ((Boolean) -> Unit) -> Unit,
    onJumpTab: (MainTab) -> Unit,
    isPageActive: Boolean = true,
) {
    var subTabName by rememberSaveable { mutableStateOf(ProfileSubTab.PROGRESS.name) }
    val initialIdx = ProfileSubTab.entries.indexOfFirst { it.name == subTabName }.coerceAtLeast(0)
    val pagerState = rememberPagerState(
        initialPage = initialIdx,
        pageCount = { ProfileSubTab.entries.size },
    )
    val subTab = ProfileSubTab.entries[pagerState.currentPage]
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        subTabName = ProfileSubTab.entries[pagerState.currentPage].name
    }

    BackHandler(enabled = isPageActive && subTab != ProfileSubTab.PROGRESS) {
        scope.launch { pagerState.animateScrollToPage(ProfileSubTab.PROGRESS.ordinal) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            title = { Text("我的", fontWeight = FontWeight.SemiBold) },
        )

        SecondaryTabRow(
            selectedTabIndex = pagerState.currentPage,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            ProfileSubTab.entries.forEach { tab ->
                Tab(
                    selected = subTab == tab,
                    onClick = { scope.launch { pagerState.animateScrollToPage(tab.ordinal) } },
                    text = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (ProfileSubTab.entries[page]) {
                    ProfileSubTab.PROGRESS -> ProgressPane(vm, ui, onJumpTab)
                    ProfileSubTab.BOOKS -> WordbooksPane(vm, ui, onJumpTab)
                    ProfileSubTab.SETTINGS -> SettingsPane(
                        vm = vm,
                        ui = ui,
                        onExportBackup = onExportBackup,
                        onImportBackup = onImportBackup,
                        onImportKokoroArchive = onImportKokoroArchive,
                        onRequestNotificationPermission = onRequestNotificationPermission,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProgressPane(
    vm: LenaViewModel,
    ui: LenaUiState,
    onJumpTab: (MainTab) -> Unit,
) {
    val st = ui.state
    val today = remember(st.chat.day) { SrsEngine.localDay() }
    val studyBreakdown = remember(st.chat, st.bookChats, st.log, today) { vm.todayStudyBreakdown() }
    val answered = studyBreakdown.first
    val chatToday = studyBreakdown.second
    val otherToday = studyBreakdown.third
    val quota = st.settings.quota
    val marked = st.tasks[today] == true || answered > 0
    val globalDueCount = remember(ui.words, st.words, ui.lookup, today) { vm.countDueWords(scopeAll = true) }

    val summary = remember(ui.words, st.words, st.visitDays, today) {
        val totalInBook = ui.words.size.coerceAtLeast(1)
        var touched = 0
        var learning = 0
        var familiar = 0
        var mastered = 0
        var due = 0
        var bookSeen = 0L
        var bookWrong = 0L
        val now = System.currentTimeMillis()
        for (w in ui.words) {
            val ws = st.words[w.w]
            if (SrsEngine.isTouched(ws) && ws != null) {
                touched++
                bookSeen += ws.seen.toLong().coerceAtLeast(0L)
                bookWrong += ws.wrong.toLong().coerceAtLeast(0L)
                if (ws.due <= now) due++
                when (SrsEngine.stageOf(ws)) {
                    WordStage.LEARNING -> learning++
                    WordStage.FAMILIAR -> familiar++
                    WordStage.MASTERED -> mastered++
                    WordStage.NEW -> Unit
                }
            }
        }
        val totalAnswers = bookSeen + bookWrong
        val accPct = if (totalAnswers > 0L) ((bookSeen * 100L) / totalAnswers).toInt() else null
        listOf(totalInBook, touched, learning, familiar, mastered, due, accPct ?: -1)
    }
    val totalInBook = summary[0]
    val touchedInBook = summary[1]
    val learningCount = summary[2]
    val familiarCount = summary[3]
    val masteredCount = summary[4]
    val dueCount = summary[5]
    val accPct = summary[6].takeIf { it >= 0 }
    val report by produceState(
        initialValue = LearningReport(
            totalReviews = st.log.size,
            retentionSamples = 0,
            overallRetention = null,
            retentionBuckets = emptyList(),
            forecast14Days = emptyList(),
            leeches = emptyList(),
        ),
        ui.words,
        st.words,
        st.log,
        today,
    ) {
        value = withContext(Dispatchers.Default) {
            LearningAnalytics.computeLearningReport(ui.words, st.words, st.log)
        }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("今日学习进度", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            LinearProgressIndicator(
                progress = { (answered.toFloat() / quota.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            val detail = if (otherToday > 0) "（聊天 $chatToday · 复习/游戏 $otherToday）" else ""
            Text(
                text = if (answered >= quota) "今天累计已学 $answered 词$detail，随时可以停"
                else "今天累计已学 $answered 词$detail · 轻松目标 $quota 词${if (marked) " · 今日已留足迹" else ""}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (st.tasks[today] == true) {
                    Button(onClick = { vm.touchTodayTask() }) { Text("已标记今日") }
                } else {
                    OutlinedButton(onClick = { vm.touchTodayTask() }) { Text("标记今日") }
                }
                OutlinedButton(onClick = { onJumpTab(MainTab.REVIEW) }) {
                    Text(if (globalDueCount > 0) "复习 · $globalDueCount 个到期" else "去复习")
                }
            }
        }
    }

    if (st.inbox.isNotEmpty()) {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("我的生词本 · ${st.inbox.size} 词", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "阅读、查词或游戏收集的生词会跨天保留，优先进入每日新词，学过后自动移出。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                st.inbox.takeLast(12).reversed().forEach { item ->
                    val entry = ui.lookup[item.w] ?: ui.lookup[item.w.lowercase()]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.w, fontWeight = FontWeight.SemiBold)
                            if (entry != null && entry.zh.isNotBlank()) {
                                Text(
                                    text = entry.zh.take(32),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = {
                                vm.openWordModal(item.w, contextEn = item.ctxEn, contextZh = item.ctxZh)
                            }) { Text("查看") }
                            TextButton(onClick = { vm.removeFromInbox(item.w) }) { Text("移除") }
                        }
                    }
                }
            }
        }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("学过 $touchedInBook / ${ui.words.size} 个词", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (accPct != null) {
                    Text("累计正确率 $accPct%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            // 三色分段掌握度进度条（已掌握 / 熟悉 / 学习中 / 未学）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                val masteredW = masteredCount.toFloat() / totalInBook
                val familiarW = familiarCount.toFloat() / totalInBook
                val learningW = learningCount.toFloat() / totalInBook
                if (masteredW > 0f) Box(Modifier.fillMaxHeight().weight(masteredW).background(MaterialTheme.colorScheme.secondary))
                if (familiarW > 0f) Box(Modifier.fillMaxHeight().weight(familiarW).background(MaterialTheme.colorScheme.primary))
                if (learningW > 0f) Box(Modifier.fillMaxHeight().weight(learningW).background(MaterialTheme.colorScheme.tertiary))
                val restW = (1f - masteredW - familiarW - learningW).coerceAtLeast(0f)
                if (restW > 0f) Box(Modifier.fillMaxHeight().weight(restW))
            }
            Text(
                text = "已掌握 $masteredCount · 熟悉 $familiarCount · 学习中 $learningCount · 当前词书：${BOOK_LABELS[st.settings.book] ?: st.settings.book}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // 近 30 天足迹（不设断签清零，合并 visitDays / tasks / log 与 Web 口径完全一致）
    val days = remember(today) { SrsEngine.last30Days() }
    val visitSet = remember(st.visitDays, st.tasks, st.log) {
        buildSet {
            addAll(st.visitDays)
            st.tasks.forEach { (d, ok) -> if (ok) add(d) }
            st.log.forEach { elem ->
                val row = elem as? JsonArray ?: return@forEach
                val ts = (row.getOrNull(1) as? JsonPrimitive)?.longOrNull ?: return@forEach
                add(SrsEngine.localDay(ts))
            }
        }
    }
    val visitedInWindow = remember(days, visitSet) { days.count { it.toString() in visitSet } }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("学习效果报告", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = if (report.retentionSamples > 0) {
                    "累计记录 ${report.totalReviews} 次作答 · 综合保持率 ${LearningAnalytics.pctText(report.overallRetention)}（参考线 90%）"
                } else {
                    "累计记录 ${report.totalReviews} 次作答，跨间隔复查后自动生成保持率曲线。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // 间隔保持率分桶柱状图（含 90% 参考线）
            Text("间隔记忆保持率", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                )
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    report.retentionBuckets.forEach { bucket ->
                        val frac = (bucket.rate ?: 0.0).toFloat().coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Text(
                                text = LearningAnalytics.pctText(bucket.rate),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (bucket.total > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.68f)
                                    .height((frac * 64f).coerceAtLeast(if (bucket.total > 0) 4f else 2f).dp)
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(
                                        if (bucket.total > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                    ),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(bucket.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }

            // 未来 14 天到期量预测
            val maxDue = (report.forecast14Days.maxOfOrNull { it.count } ?: 0).coerceAtLeast(1)
            val total14 = report.forecast14Days.sumOf { it.count }
            Text("未来 14 天复习量（共 $total14 词）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth().height(76.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                report.forecast14Days.forEachIndexed { idx, day ->
                    val frac = day.count.toFloat() / maxDue.toFloat()
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        if (day.count > 0 && (idx == 0 || idx == 1 || day.count == maxDue)) {
                            Text(day.count.toString(), style = MaterialTheme.typography.labelSmall)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height((frac * 44f).coerceAtLeast(if (day.count > 0) 4f else 2f).dp)
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                .background(
                                    when {
                                        day.count == 0 -> MaterialTheme.colorScheme.surfaceVariant
                                        idx == 0 -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.75f)
                                    },
                                ),
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = if (idx == 0 || idx == 1 || idx == 7 || idx == 13) day.label else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (report.leeches.isNotEmpty()) {
                HorizontalDivider()
                Text("易忘词聚焦", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                report.leeches.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .clickable { vm.openWordModal(item.w) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.w, fontWeight = FontWeight.SemiBold)
                            Text(item.zh, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Text(
                            text = "错 ${item.wrong} · 正确率 ${(item.accuracy * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("近 30 天足迹 · 来过 $visitedInWindow 天", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("只记录来过的日子，不设断签归零。每一格都是你留下的脚印。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            days.chunked(10).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { date ->
                        val iso = date.toString()
                        val on = iso in visitSet
                        val isToday = iso == today
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (on) MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .border(
                                    width = if (isToday) 1.5.dp else 1.dp,
                                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                    shape = RoundedCornerShape(6.dp),
                                ),
                        ) {
                            Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }

    // 考试倒计时目标（原生 DatePickerDialog 任选日期 + 删除撤销）
    var goalName by rememberSaveable { mutableStateOf("") }
    var goalDate by remember { mutableStateOf(LocalDate.now().plusDays(90)) }
    var showDatePicker by remember { mutableStateOf(false) }
    var lastDeletedGoal by remember { mutableStateOf<Goal?>(null) }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("考试与目标倒计时", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = goalName,
                onValueChange = { goalName = it },
                singleLine = true,
                placeholder = { Text("例如：六级笔试 / 雅思 / 考研英语") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { showDatePicker = true }) {
                    Text("日期：$goalDate")
                }
                Button(
                    enabled = goalName.isNotBlank(),
                    onClick = {
                        vm.addGoal(goalName, goalDate.toString())
                        goalName = ""
                        lastDeletedGoal = null
                    },
                ) { Text("添加目标") }
            }
            lastDeletedGoal?.let { deleted ->
                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("已删除「${deleted.name}」", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = {
                            vm.restoreGoal(deleted)
                            lastDeletedGoal = null
                        }) { Text("撤销") }
                    }
                }
            }
            st.goals.forEach { g ->
                val daysLeft = runCatching {
                    ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(g.date.take(10)))
                }.getOrNull()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(g.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${g.date.take(10)}${if (daysLeft != null) " · ${formatRelativeDays(daysLeft)}" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { lastDeletedGoal = vm.deleteGoal(g.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "删除目标")
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = goalDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        goalDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun WordbooksPane(
    vm: LenaViewModel,
    ui: LenaUiState,
    onJumpTab: (MainTab) -> Unit,
) {
    val active = ui.state.settings.book
    val totalTouched = remember(ui.state.words) {
        ui.state.words.values.count { SrsEngine.isTouched(it) }
    }
    val learnedInActiveBook = remember(ui.words, ui.state.words) {
        ui.words.count { SrsEngine.isTouched(ui.state.words[it.w]) }
    }

    if (ui.bookSwitching) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(8.dp)) {
            BOOK_IDS.forEach { id ->
                val selected = id == active
                val count = ui.bookCounts[id] ?: 0
                val learnedInActive = if (selected) learnedInActiveBook else null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.selectBook(id) }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(selected = selected, onClick = { vm.selectBook(id) })
                    Column(modifier = Modifier.weight(1f)) {
                        Text(BOOK_LABELS[id] ?: id, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (learnedInActive != null) "当前已学 $learnedInActive / $count 词" else "共 $count 词",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    Text(
        text = "全站累计已接触 $totalTouched 个英文词。切换词书共享学习记录，且每册词书配有独立 6 章 24 路线全词覆盖主线剧情。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onJumpTab(MainTab.CHAT) }) { Text("去聊天") }
        OutlinedButton(onClick = { onJumpTab(MainTab.STORY) }) { Text("去剧情") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsPane(
    vm: LenaViewModel,
    ui: LenaUiState,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onImportKokoroArchive: () -> Unit,
    onRequestNotificationPermission: ((Boolean) -> Unit) -> Unit,
) {
    val s = ui.state.settings
    val np = ui.nativePrefs
    var sliderRate by remember(s.speechRate) { mutableFloatStateOf(s.speechRate.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE)) }
    var cacheRefreshKey by remember { mutableIntStateOf(0) }
    var cacheStats by remember { mutableStateOf(0 to 0L) }
    LaunchedEffect(cacheRefreshKey) {
        cacheStats = withContext(Dispatchers.IO) { vm.audioCacheStats() }
    }
    val (cacheFiles, cacheBytes) = cacheStats
    val cacheMb = String.format(Locale.US, "%.1f MB", cacheBytes / (1024.0 * 1024.0))

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("外观与朗读发音", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("auto" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (k, label) ->
                    FilterChip(
                        selected = s.theme == k,
                        onClick = { vm.updateSettings { it.copy(theme = k) } },
                        label = { Text(label) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("英语朗读发音", fontWeight = FontWeight.Medium)
                    Text("点击单词、搭配、例句与剧情台词时朗读", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = s.sound, onCheckedChange = { v -> vm.updateSettings { it.copy(sound = v) } })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("标准人声发音优先", fontWeight = FontWeight.Medium)
                    Text("词库与公开文本会向有道/百度请求标准人声并缓存本地；自导入私人文档默认仅走本机离线语音。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = s.onlineAudio && !np.strictOfflineVoice,
                    enabled = !np.strictOfflineVoice,
                    onCheckedChange = { v -> vm.updateSettings { it.copy(onlineAudio = v) } },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("仅本机离线朗读（隐私模式）", fontWeight = FontWeight.Medium)
                    Text("关闭所有外部语音请求，仅筛选系统本地离线英文语音包。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = np.strictOfflineVoice,
                    onCheckedChange = { v -> vm.updateNativePrefs { it.copy(strictOfflineVoice = v) } },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("发音口音", fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("us" to "美式 US", "gb" to "英式 UK").forEach { (code, label) ->
                        FilterChip(
                            selected = s.accent == code,
                            onClick = { vm.updateSettings { it.copy(accent = code) } },
                            label = { Text(label) },
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("朗读语速", fontWeight = FontWeight.Medium)
                    Text(formatSpeechRate(sliderRate), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = sliderRate,
                    onValueChange = { v ->
                        sliderRate = (Math.round(v * 20f) / 20f).coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE)
                    },
                    onValueChangeFinished = {
                        vm.updateSettings { it.copy(speechRate = sliderRate) }
                    },
                    valueRange = MIN_SPEECH_RATE..MAX_SPEECH_RATE,
                    steps = 14,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0.75f to "0.75x 慢", 0.9f to "0.9x", 1.0f to "1.0x 标准", 1.15f to "1.15x").forEach { (rate, label) ->
                        FilterChip(
                            selected = kotlin.math.abs(sliderRate - rate) < 0.03f,
                            onClick = {
                                sliderRate = rate
                                vm.updateSettings { it.copy(speechRate = rate) }
                            },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.speak("opportunity") }) { Text("试听单词") }
                    OutlinedButton(onClick = { vm.speak("The freezing rain found every loose seam in the station roof.") }) { Text("试听整句") }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("游戏与交互音效", fontWeight = FontWeight.Medium)
                    Text("本地五声音阶合成反馈音，零延迟不依赖联网", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = s.sfx, onCheckedChange = { v -> vm.updateSettings { it.copy(sfx = v) } })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("本地标准语音缓存", fontWeight = FontWeight.Medium)
                    Text("已缓存 $cacheFiles 条语音 · 占用 $cacheMb", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(
                    enabled = cacheFiles > 0,
                    onClick = {
                        vm.clearAudioCache()
                        cacheRefreshKey++
                    },
                ) { Text("清理") }
            }
        }
    }

    VoicePresetsCard(vm = vm, ui = ui, onImportKokoroArchive = onImportKokoroArchive)

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("每日轻松目标与提醒", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("每天聊天总条数：${s.quota} 条 · 新词上限：${s.newCap} 词（调整后自下一组新词单生效）", color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(5, 8, 12, 16, 20).forEach { q ->
                    FilterChip(
                        selected = s.quota == q,
                        onClick = { vm.updateSettings { it.copy(quota = q) } },
                        label = { Text("共 $q 条") },
                    )
                }
            }
            Text("其中每日新词上限", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(3, 5, 8, 12, 16).filter { it <= s.quota }.forEach { cap ->
                    FilterChip(
                        selected = s.newCap == cap,
                        onClick = { vm.updateSettings { it.copy(newCap = cap) } },
                        label = { Text("新词 $cap") },
                    )
                }
            }
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("每日温和复习提醒", fontWeight = FontWeight.Medium)
                    Text("约每日 ${np.reminderHour}:00 左右提醒（受系统省电调度影响）；今日已完成则静默跳过。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = np.reminderEnabled,
                    onCheckedChange = { wantEnable ->
                        if (wantEnable) {
                            onRequestNotificationPermission { granted ->
                                if (granted) vm.setReminder(true, np.reminderHour)
                                else vm.showToast("未授予通知权限，无法开启提醒")
                            }
                        } else {
                            vm.setReminder(false, np.reminderHour)
                        }
                    },
                )
            }
            if (np.reminderEnabled) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(19, 20, 21, 22).forEach { hour ->
                        FilterChip(
                            selected = np.reminderHour == hour,
                            onClick = { vm.setReminder(true, hour) },
                            label = { Text("${hour}:00") },
                        )
                    }
                }
            }
        }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("备份与互通（JSON v2.1）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "支持导出与导入 Web 版学习记录（单词记忆、聊词进度、目标、剧情路线）；导入前会强制校验并预览摘要，且自动保留本机导入前快照。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onExportBackup) {
                    Icon(painterResource(R.drawable.ic_download), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导出备份")
                }
                OutlinedButton(onClick = onImportBackup) {
                    Icon(painterResource(R.drawable.ic_upload), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导入备份")
                }
                if (ui.hasPreImportSnapshot) {
                    TextButton(onClick = { vm.rollbackLastImport() }) {
                        Text("回退上次导入")
                    }
                }
            }
        }
    }

    val context = LocalContext.current
    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
    }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { showAboutDialog = true },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "关于 Lena · 开源语料与版权署名",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "v$appVersion  ›",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("关于 Lena", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("版本 v$appVersion", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            text = {
                SecureDialogOverlayGuard()
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CreditSection(
                        title = "词表与例句语料",
                        body = "词表与释义：ECDICT（MIT）\n例句语料：Tatoeba（CC BY 2.0 FR）、UNPC（Ziemski et al., 2016，联合国平行语料）、WikiMatrix（CC BY-SA 4.0）、OpenSubtitles v2024（ODC-BY）",
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    CreditSection(
                        title = "阅读原文与资讯",
                        body = "英文书库与历史封面：Project Gutenberg 公版名作（296 本封面）\n英文资讯：NASA Earth Observatory、Stack Exchange（CC BY-SA）",
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    CreditSection(
                        title = "立绘与场景美术",
                        body = "人物立绘：LisadiKaprio（CC BY 4.0）、Aeihu（CC BY 3.0）、YunaRoe（作者自定条款）\n场景插画：きまぐれアフター、OpenGameArt（CC BY 3.0）及项目自制 / AI 辅助二次元图包",
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    CreditSection(
                        title = "离线语音引擎",
                        body = "Sherpa-ONNX / Kokoro-82M INT8（Apache-2.0），按需下载至本机运行",
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("知道了") }
            },
        )
    }
}

@Composable
private fun CreditSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoicePresetsCard(
    vm: LenaViewModel,
    ui: LenaUiState,
    onImportKokoroArchive: () -> Unit,
) {
    val np = ui.nativePrefs
    val kokoroState = ui.kokoroState
    val kokoroReady = kokoroState is KokoroInstallState.Ready
    val activePreset = VoicePresetCatalog.find(np.voicePresetId)
    val explicitKokoroSpeaker = if (np.kokoroSpeakerId >= 0) VoicePresetCatalog.findKokoroSpeaker(np.kokoroSpeakerId) else null
    val providerConfigured = ui.voiceConfig.isConfigured() && ui.voiceConfig.ttsModel.isNotBlank()
    var showAllGeneral by rememberSaveable { mutableStateOf(false) }
    var showAllKokoroSpeakers by rememberSaveable { mutableStateOf(false) }
    var showCustomUrl by rememberSaveable { mutableStateOf(false) }
    var customModelUrl by rememberSaveable { mutableStateOf(KOKORO_OFFICIAL_URL) }
    var showSystemVoices by rememberSaveable { mutableStateOf(false) }
    var systemVoices by remember { mutableStateOf<List<SystemVoiceInfo>>(emptyList()) }
    LaunchedEffect(showSystemVoices) {
        if (showSystemVoices) {
            systemVoices = withContext(Dispatchers.IO) { vm.availableSystemEnglishVoices() }
        }
    }

    val activeMappedVoice = VoicePresetCatalog.effectiveProviderVoice(
        presetId = np.voicePresetId,
        overrides = np.providerVoiceOverrides,
        fallbackVoice = ui.voiceConfig.voice,
    )
    var mappingDraft by remember(np.voicePresetId, activeMappedVoice) { mutableStateOf(activeMappedVoice) }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("离线神经多音色与角色声线", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val activeSid = VoicePresetCatalog.resolveKokoroSid(np.voicePresetId, ui.state.settings.accent, np.kokoroSpeakerId)
                    val activeKokoroCode = VoicePresetCatalog.findKokoroSpeaker(activeSid)?.code ?: "af_heart"
                    val engineTag = when {
                        np.useProviderTtsGlobally && providerConfigured && !np.strictOfflineVoice ->
                            "当前走自定义供应商 voice=$activeMappedVoice"
                        kokoroReady && np.kokoroEnabled && explicitKokoroSpeaker != null ->
                            "Kokoro 离线神经：${explicitKokoroSpeaker.label}（${explicitKokoroSpeaker.code}）"
                        kokoroReady && np.kokoroEnabled && activePreset != null ->
                            "Kokoro 离线神经：${activePreset.name.substringBefore(" ·")}（$activeKokoroCode）"
                        kokoroReady && np.kokoroEnabled ->
                            "Kokoro 离线神经：$activeKokoroCode"
                        activePreset != null ->
                            "当前：${activePreset.name}（未下 Kokoro，暂用本机回退）"
                        else ->
                            "当前：默认标准人声（下载 Kokoro 可升级 28 种离线神经音色）"
                    }
                    Text(
                        text = engineTag,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                FilledTonalButton(
                    onClick = {
                        if (kokoroReady && np.kokoroEnabled && explicitKokoroSpeaker != null) {
                            vm.previewKokoroSpeaker(explicitKokoroSpeaker.sid)
                        } else {
                            vm.previewVoicePreset(np.voicePresetId)
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("试听")
                }
            }

            // Sherpa-ONNX Kokoro INT8 离线神经语音包管理区
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Sherpa-ONNX Kokoro 离线神经语音包（28 位英美真神经人声）",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    when (kokoroState) {
                        is KokoroInstallState.NotInstalled, is KokoroInstallState.Failed -> {
                            val desc = if (kokoroState is KokoroInstallState.Failed) {
                                "上次安装失败：${kokoroState.reason}"
                            } else {
                                "约 $KOKORO_MODEL_ESTIMATED_MB MB，下载一次永久离线使用；无系统 TTS 变声失真，且自导入隐私文档也能用。"
                            }
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (kokoroState is KokoroInstallState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Button(onClick = { vm.downloadKokoroModel(customModelUrl) }) {
                                    Text("下载语音包（${KOKORO_MODEL_ESTIMATED_MB} MB）")
                                }
                                OutlinedButton(onClick = onImportKokoroArchive) {
                                    Text("导入本机 .tar.bz2")
                                }
                                TextButton(onClick = { showCustomUrl = !showCustomUrl }) {
                                    Text(if (showCustomUrl) "收起地址" else "自定义镜像")
                                }
                            }
                            if (showCustomUrl) {
                                OutlinedTextField(
                                    value = customModelUrl,
                                    onValueChange = { customModelUrl = it },
                                    singleLine = true,
                                    label = { Text("模型包下载地址（仅支持 HTTPS）") },
                                    modifier = Modifier.fillMaxWidth(),
                                    textStyle = MaterialTheme.typography.bodySmall,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AssistChip(
                                        onClick = { customModelUrl = KOKORO_OFFICIAL_URL },
                                        label = { Text("恢复 GitHub 官方源", style = MaterialTheme.typography.labelSmall) },
                                    )
                                }
                            }
                        }

                        is KokoroInstallState.Downloading -> {
                            val pct = if (kokoroState.totalBytes > 0L) {
                                (kokoroState.downloadedBytes.toFloat() / kokoroState.totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            val dlMb = String.format(Locale.US, "%.1f", kokoroState.downloadedBytes / (1024.0 * 1024.0))
                            val totMb = String.format(Locale.US, "%.1f", kokoroState.totalBytes / (1024.0 * 1024.0))
                            Text(
                                text = "${kokoroState.label} $dlMb / $totMb MB (${(pct * 100).toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth())
                            OutlinedButton(onClick = { vm.cancelKokoroDownload() }) { Text("取消下载") }
                        }

                        is KokoroInstallState.Extracting -> {
                            Text(
                                text = kokoroState.currentFile.ifBlank { "正在解压离线神经模型…" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        is KokoroInstallState.Ready -> {
                            val sizeMb = String.format(Locale.US, "%.1f MB", kokoroState.diskBytes / (1024.0 * 1024.0))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("已就绪 · 28 位真神经人声 · 占用 $sizeMb", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                                    Text("优先使用本地 Kokoro 离线神经引擎朗读全站英文", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = np.kokoroEnabled,
                                    onCheckedChange = { enabled ->
                                        vm.updateNativePrefs { it.copy(kokoroEnabled = enabled) }
                                    },
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { showAllKokoroSpeakers = !showAllKokoroSpeakers }) {
                                    Text(if (showAllKokoroSpeakers) "收起全部 28 音色" else "浏览全部 28 位神经音色")
                                }
                                TextButton(onClick = { vm.deleteKokoroModel() }) {
                                    Text("删除模型", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            if (kokoroReady && showAllKokoroSpeakers) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("全部 28 位 Kokoro 原生英美神经音色（点选即试听）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        VoicePresetCatalog.kokoroSpeakers.forEach { sp ->
                            val tag = "${sp.label}(${if (sp.accent == "GB") "英" else "美"}${if (sp.gender == VoiceGenderHint.MALE) "男" else "女"})"
                            FilterChip(
                                selected = np.kokoroSpeakerId == sp.sid,
                                onClick = { vm.selectKokoroSpeaker(sp.sid) },
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }
            }

            // 角色气质预设（令 / 耀光 / 玛恩纳 / 凯尔希 / 蕾缪安）
            Text("角色气质声线（离线风格调音 · 接供应商可映射到对应真声）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = np.voicePresetId == VoicePresetCatalog.AUTO_PRESET_ID,
                    onClick = { vm.selectVoicePreset(VoicePresetCatalog.AUTO_PRESET_ID) },
                    label = { Text("默认标准人声") },
                )
                VoicePresetCatalog.characterPresets.forEach { preset ->
                    FilterChip(
                        selected = np.voicePresetId == preset.id,
                        onClick = {
                            vm.selectVoicePreset(preset.id)
                            vm.previewVoicePreset(preset.id)
                        },
                        label = { Text(preset.name.substringBefore(" ·")) },
                    )
                }
            }

            // 11 种通用英文声线
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("通用英文声线（11 种）", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                TextButton(
                    onClick = { showAllGeneral = !showAllGeneral },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) {
                    Text(if (showAllGeneral) "收起" else "展开全部", style = MaterialTheme.typography.labelSmall)
                }
            }
            val visibleGeneral = if (showAllGeneral) VoicePresetCatalog.generalPresets else VoicePresetCatalog.generalPresets.take(5)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                visibleGeneral.forEach { preset ->
                    FilterChip(
                        selected = np.voicePresetId == preset.id,
                        onClick = {
                            vm.selectVoicePreset(preset.id)
                            vm.previewVoicePreset(preset.id)
                        },
                        label = { Text(preset.name) },
                    )
                }
            }

            // 当前选中预设详情与台词预览
            if (activePreset != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(activePreset.name, fontWeight = FontWeight.SemiBold)
                        Text(activePreset.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "试听例句：\"${activePreset.previewEn}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = mappingDraft,
                                onValueChange = { mappingDraft = it },
                                singleLine = true,
                                label = { Text("自定义供应商 voice 标识") },
                                modifier = Modifier.weight(1f),
                                textStyle = MaterialTheme.typography.bodySmall,
                            )
                            OutlinedButton(
                                onClick = {
                                    vm.setProviderVoiceOverride(activePreset.id, mappingDraft)
                                    vm.showToast("已保存「${activePreset.name.substringBefore(" ·")}」的供应商音色标识")
                                },
                            ) { Text("保存") }
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("全局使用自定义语音供应商朗读", fontWeight = FontWeight.Medium)
                    val desc = if (providerConfigured) {
                        "已连接 ${voiceOriginOf(ui.voiceConfig.baseUrl)}，开启后全站朗读优先调用供应商 /audio/speech（带本地缓存，失败自动回退离线声线；自导入文档仍强制离线）。"
                    } else {
                        "需先在「聊天 → 语音对话 → 供应商」配置地址与 TTS 模型（支持局域网 GPT-SoVITS / Fish Speech / OpenAI 兼容服务）。"
                    }
                    Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = np.useProviderTtsGlobally && providerConfigured && !np.strictOfflineVoice,
                    enabled = providerConfigured && !np.strictOfflineVoice,
                    onCheckedChange = { enabled ->
                        vm.updateNativePrefs { it.copy(useProviderTtsGlobally = enabled) }
                    },
                )
            }

            TextButton(
                onClick = { showSystemVoices = !showSystemVoices },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
            ) {
                Text(if (showSystemVoices) "收起本机系统英文发音人" else "查看本机系统已安装的英文发音人", style = MaterialTheme.typography.labelMedium)
            }
            if (showSystemVoices) {
                if (systemVoices.isEmpty()) {
                    Text(
                        text = "暂未检测到额外系统英文语音包。可在手机「设置 → 文字转语音」下载更多英文语音包以增强多角色区分度。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        text = "本机共检测到 ${systemVoices.size} 个英文发音人（可点选锁定，或切回上方预设自动匹配）：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        systemVoices.take(16).forEach { v ->
                            val shortName = v.name.removePrefix("en-").take(20)
                            val tag = if (v.isNetworkRequired) "$shortName(网)" else shortName
                            FilterChip(
                                selected = np.systemVoiceName == v.name,
                                onClick = {
                                    vm.updateNativePrefs {
                                        it.copy(
                                            voicePresetId = VoicePresetCatalog.AUTO_PRESET_ID,
                                            systemVoiceName = if (it.systemVoiceName == v.name) "" else v.name,
                                        )
                                    }
                                    vm.speak("Hello, this is a system voice test.")
                                },
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }
            }
        }
    }
}
