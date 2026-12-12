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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lena.study.core.*
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.MainTab
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private enum class ProfileSubTab(val label: String) {
    PROGRESS("学习进度"),
    BOOKS("词书"),
    SETTINGS("设置"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    vm: LenaViewModel,
    ui: LenaUiState,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onJumpTab: (MainTab) -> Unit,
) {
    var subTab by remember { mutableStateOf(ProfileSubTab.PROGRESS) }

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
                    onClick = { subTab = tab },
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
                ProfileSubTab.SETTINGS -> SettingsPane(vm, ui, onExportBackup, onImportBackup)
            }
        }
    }
}

@Composable
private fun ProgressPane(
    vm: LenaViewModel,
    ui: LenaUiState,
    onJumpTab: (MainTab) -> Unit,
) {
    val st = ui.state
    val today = SrsEngine.localDay()
    val answered = st.chat.idx
    val quota = st.settings.quota
    val marked = st.tasks[today] == true
    val dueCount = vm.dueWords().size

    val touchedInBook = ui.words.count { SrsEngine.isTouched(st.words[it.w]) }
    val learningCount = ui.words.count { SrsEngine.stageOf(st.words[it.w]) == WordStage.LEARNING }
    val familiarCount = ui.words.count { SrsEngine.stageOf(st.words[it.w]) == WordStage.FAMILIAR }
    val masteredCount = ui.words.count { SrsEngine.stageOf(st.words[it.w]) == WordStage.MASTERED }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("今日聊天进度", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            LinearProgressIndicator(
                progress = { (answered.toFloat() / quota.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = if (answered > quota) "今天已回 $answered 条，随时可以停"
                else "今天已回 $answered 条 · 轻松目标 $quota 条${if (marked) " · 今日已标记" else ""}",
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
            Text("学过 $touchedInBook / ${ui.words.size} 个词", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            LinearProgressIndicator(
                progress = { (touchedInBook.toFloat() / ui.words.size.coerceAtLeast(1)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "学习中 $learningCount · 熟悉 $familiarCount · 已掌握 $masteredCount · 当前词书：${BOOK_LABELS[st.settings.book] ?: st.settings.book}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // 近 30 天足迹（不设断签清零）
    val days = remember { SrsEngine.last30Days() }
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

    // 考试倒计时目标
    var goalName by remember { mutableStateOf("") }
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("提醒日期", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = goalName,
                    onValueChange = { goalName = it },
                    singleLine = true,
                    placeholder = { Text("例如：六级笔试 / 雅思") },
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = goalName.isNotBlank(),
                    onClick = {
                        val targetDate = LocalDate.now().plusDays(90).toString()
                        vm.addGoal(goalName, targetDate)
                        goalName = ""
                    },
                ) { Text("+90 天") }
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
                            text = "${g.date.take(10)}${if (daysLeft != null) " · 还有 $daysLeft 天" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { vm.deleteGoal(g.id) }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "删除目标")
                    }
                }
            }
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

@Composable
private fun SettingsPane(
    vm: LenaViewModel,
    ui: LenaUiState,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
) {
    val s = ui.state.settings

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
                    Text("播过一次自动缓存本地离线秒播；无网自动切系统朗读", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = s.onlineAudio, onCheckedChange = { v -> vm.updateSettings { it.copy(onlineAudio = v) } })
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
                val rateLabel = "%.2fx".format(s.speechRate).removeSuffix("0").removeSuffix(".")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("朗读语速", fontWeight = FontWeight.Medium)
                    Text(rateLabel, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                }
                Slider(
                    value = s.speechRate.coerceIn(0.6f, 1.3f),
                    onValueChange = { v ->
                        val snapped = (Math.round(v * 20f) / 20f).coerceIn(0.6f, 1.3f)
                        vm.updateSettings { it.copy(speechRate = snapped) }
                    },
                    valueRange = 0.6f..1.3f,
                    steps = 13,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.75f to "0.75x 慢", 0.9f to "0.9x", 1.0f to "1.0x 标准", 1.15f to "1.15x").forEach { (rate, label) ->
                        FilterChip(
                            selected = kotlin.math.abs(s.speechRate - rate) < 0.03f,
                            onClick = { vm.updateSettings { it.copy(speechRate = rate) } },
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
                    Text("游戏音效", fontWeight = FontWeight.Medium)
                    Text("独立控制街机游戏反馈音", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = s.sfx, onCheckedChange = { v -> vm.updateSettings { it.copy(sfx = v) } })
            }
        }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("每日轻松目标", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("每天聊天总条数：${s.quota} 条 · 新词上限：${s.newCap} 词", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 8, 12, 16, 20).forEach { q ->
                    FilterChip(
                        selected = s.quota == q,
                        onClick = { vm.updateSettings { it.copy(quota = q) } },
                        label = { Text("$q 条") },
                    )
                }
            }
        }
    }

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("备份与互通（JSON v2.1）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                text = "全部 6 册词书、10,875 词卡、720 篇小说、1,083 条资讯与 143 种立绘已原生内置在安装包内，无需联网缓存。备份文件与原 Web 版 Lena 完全互通。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onExportBackup) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导出备份")
                }
                OutlinedButton(onClick = onImportBackup) {
                    Icon(Icons.Rounded.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("导入备份")
                }
            }
        }
    }
}
