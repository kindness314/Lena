package com.lena.study.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lena.study.R
import com.lena.study.core.*
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.MainTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    onRequestNotificationPermission: ((Boolean) -> Unit) -> Unit,
    onJumpTab: (MainTab) -> Unit,
) {
    var subTabName by rememberSaveable { mutableStateOf(ProfileSubTab.PROGRESS.name) }
    val subTab = ProfileSubTab.entries.firstOrNull { it.name == subTabName } ?: ProfileSubTab.PROGRESS

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            title = { Text("我的", fontWeight = FontWeight.SemiBold) },
        )

        SecondaryTabRow(
            selectedTabIndex = ProfileSubTab.entries.indexOf(subTab),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            ProfileSubTab.entries.forEach { tab ->
                Tab(
                    selected = subTab == tab,
                    onClick = { subTabName = tab.name },
                    text = { Text(tab.label, style = MaterialTheme.typography.labelLarge) },
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (subTab) {
                ProfileSubTab.PROGRESS -> ProgressPane(vm, ui, onJumpTab)
                ProfileSubTab.BOOKS -> WordbooksPane(vm, ui, onJumpTab)
                ProfileSubTab.SETTINGS -> SettingsPane(
                    vm = vm,
                    ui = ui,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    onRequestNotificationPermission = onRequestNotificationPermission,
                )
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
    val today = SrsEngine.localDay()
    val answered = vm.todayTotalAnswered()
    val quota = st.settings.quota
    val marked = st.tasks[today] == true
    val dueCount = vm.dueWords().size

    val totalInBook = ui.words.size.coerceAtLeast(1)
    val touchedInBook = ui.words.count { SrsEngine.isTouched(st.words[it.w]) }
    val learningCount = ui.words.count { SrsEngine.stageOf(st.words[it.w]) == WordStage.LEARNING }
    val familiarCount = ui.words.count { SrsEngine.stageOf(st.words[it.w]) == WordStage.FAMILIAR }
    val masteredCount = ui.words.count { SrsEngine.stageOf(st.words[it.w]) == WordStage.MASTERED }

    val totalSeen = st.words.values.sumOf { it.seen }
    val totalWrong = st.words.values.sumOf { it.wrong }
    val accPct = if (totalSeen + totalWrong > 0) (totalSeen * 100) / (totalSeen + totalWrong) else null

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("今日聊天进度", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            LinearProgressIndicator(
                progress = { (answered.toFloat() / quota.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = if (answered > quota) "今天累计已回 $answered 条，随时可以停"
                else "今天累计已回 $answered 条 · 轻松目标 $quota 条${if (marked) " · 今日已标记" else ""}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (marked) {
                    Button(onClick = { vm.touchTodayTask() }) { Text("已标记今日") }
                } else {
                    OutlinedButton(onClick = { vm.touchTodayTask() }) { Text("标记今日") }
                }
                OutlinedButton(onClick = { onJumpTab(MainTab.REVIEW) }) {
                    Text(if (dueCount > 0) "复习 · $dueCount 个到期" else "去复习")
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
                if (masteredW > 0f) Box(Modifier.fillMaxHeight().weight(masteredW).background(Color(0xFF2E7D5A)))
                if (familiarW > 0f) Box(Modifier.fillMaxHeight().weight(familiarW).background(MaterialTheme.colorScheme.primary))
                if (learningW > 0f) Box(Modifier.fillMaxHeight().weight(learningW).background(Color(0xFFD08C2E)))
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

    // 近 30 天足迹（不设断签清零，随日期自动刷新）
    val days = remember(today) { SrsEngine.last30Days() }
    val visitSet = st.visitDays.toSet()
    val visitedInWindow = days.count { it.toString() in visitSet }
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
    val totalTouched = ui.state.words.values.count { SrsEngine.isTouched(it) }

    if (ui.bookSwitching) {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(8.dp)) {
            BOOK_IDS.forEach { id ->
                val selected = id == active
                val count = ui.bookCounts[id] ?: 0
                val learnedInActive = if (selected) ui.words.count { SrsEngine.isTouched(ui.state.words[it.w]) } else null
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
}
