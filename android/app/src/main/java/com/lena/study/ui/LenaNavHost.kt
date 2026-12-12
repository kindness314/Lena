package com.lena.study.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.lena.study.ui.components.WordDetailSheet
import com.lena.study.ui.screens.*

enum class MainTab(val label: String, val icon: ImageVector) {
    CHAT("聊天", Icons.Rounded.ChatBubble),
    REVIEW("复习", Icons.Rounded.Refresh),
    GAME("游戏", Icons.Rounded.SportsEsports),
    STORY("剧情", Icons.Rounded.AutoStories),
    READ("阅读", Icons.Rounded.MenuBook),
    PROFILE("我的", Icons.Rounded.Person),
}

@Composable
fun LenaNavHost(
    vm: LenaViewModel,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
) {
    val ui by vm.ui.collectAsState()
    var activeTab by remember { mutableStateOf(MainTab.CHAT) }
    val dueCount = remember(ui.words, ui.state.words) { vm.dueWords().size }

    LaunchedEffect(activeTab) {
        vm.stopTts()
        if (activeTab == MainTab.STORY) vm.ensureStoryLoaded()
        if (activeTab == MainTab.READ) vm.ensureReaderLoaded()
    }

    if (ui.loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text("正在准备 Lena 词库…", style = MaterialTheme.typography.bodyMedium)
            }
        }
        return
    }

    if (ui.error != null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("加载失败：${ui.error}", color = MaterialTheme.colorScheme.error)
        }
        return
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    MainTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = {
                                if (tab == MainTab.REVIEW && dueCount > 0) {
                                    BadgedBox(badge = { Badge { Text(if (dueCount > 99) "99+" else dueCount.toString()) } }) {
                                        Icon(tab.icon, contentDescription = tab.label)
                                    }
                                } else {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            },
                            label = { Text(tab.label) },
                            alwaysShowLabel = true,
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (activeTab) {
                MainTab.CHAT -> ChatScreen(
                    vm = vm,
                    ui = ui,
                    onJumpTab = { activeTab = it },
                )
                MainTab.REVIEW -> ReviewScreen(
                    vm = vm,
                    ui = ui,
                    onJumpTab = { activeTab = it },
                )
                MainTab.GAME -> GameScreen(
                    vm = vm,
                    ui = ui,
                    onJumpTab = { activeTab = it },
                )
                MainTab.STORY -> StoryScreen(
                    vm = vm,
                    ui = ui,
                )
                MainTab.READ -> ReadScreen(
                    vm = vm,
                    ui = ui,
                )
                MainTab.PROFILE -> ProfileScreen(
                    vm = vm,
                    ui = ui,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    onJumpTab = { activeTab = it },
                )
            }
        }
    }

    ui.wordSheet?.let { req ->
        WordDetailSheet(
            request = req,
            ui = ui,
            onSpeak = { vm.speak(it) },
            onAddChat = { vm.enqueueWordToChat(it) },
            onAddGame = { vm.enqueueWordToGame(it) },
            onDismiss = { vm.closeWordModal() },
        )
    }
}
