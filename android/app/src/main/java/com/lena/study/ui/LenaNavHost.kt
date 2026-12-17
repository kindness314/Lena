package com.lena.study.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.MotionEvent
import android.view.Window
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import com.lena.study.R
import com.lena.study.core.BOOK_LABELS
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.lena.study.ui.components.WordDetailSheet
import com.lena.study.ui.screens.*

enum class MainTab(
    val label: String,
    @DrawableRes val drawableRes: Int? = null,
    val vectorIcon: ImageVector? = null,
) {
    CHAT("聊天", drawableRes = R.drawable.ic_chat),
    REVIEW("复习", vectorIcon = Icons.Rounded.Refresh),
    GAME("游戏", drawableRes = R.drawable.ic_game),
    STORY("剧情", drawableRes = R.drawable.ic_story),
    READ("阅读", drawableRes = R.drawable.ic_book),
    PROFILE("我的", vectorIcon = Icons.Rounded.Person),
}

@Composable
internal fun SecureDialogOverlayGuard() {
    val dialogView = LocalView.current
    DisposableEffect(dialogView) {
        dialogView.filterTouchesWhenObscured = true
        val dlgWindow = (dialogView.parent as? DialogWindowProvider)?.window
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { dlgWindow?.setHideOverlayWindows(true) }
        }
        var restoredCallback: Window.Callback? = null
        if (dlgWindow != null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            Build.VERSION.SDK_INT <= Build.VERSION_CODES.R
        ) {
            val orig = dlgWindow.callback
            if (orig != null) {
                restoredCallback = orig
                val proxy = runCatching {
                    java.lang.reflect.Proxy.newProxyInstance(
                        Window.Callback::class.java.classLoader,
                        arrayOf(Window.Callback::class.java),
                    ) { _, method, args ->
                        if (method.name == "dispatchTouchEvent") {
                            val ev = args?.getOrNull(0) as? MotionEvent
                            if (ev != null && (ev.flags and MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED) != 0) {
                                return@newProxyInstance false
                            }
                        }
                        try {
                            if (args == null) method.invoke(orig) else method.invoke(orig, *args)
                        } catch (ite: java.lang.reflect.InvocationTargetException) {
                            throw ite.targetException ?: ite
                        }
                    } as Window.Callback
                }.getOrNull()
                if (proxy != null) {
                    dlgWindow.callback = proxy
                }
            }
        }
        onDispose {
            if (dlgWindow != null && restoredCallback != null) {
                runCatching { dlgWindow.callback = restoredCallback }
            }
        }
    }
}

private fun Context.findHostActivity(): Activity? {
    var cur: Context? = this
    while (cur is ContextWrapper) {
        if (cur is Activity) return cur
        cur = cur.baseContext
    }
    return cur as? Activity
}

@Composable
private fun TabIcon(tab: MainTab, size: Dp = 20.dp, tint: Color = LocalContentColor.current) {
    val res = tab.drawableRes
    if (res != null) {
        Icon(
            painter = painterResource(res),
            contentDescription = tab.label,
            tint = tint,
            modifier = Modifier.size(size),
        )
    } else if (tab.vectorIcon != null) {
        Icon(
            imageVector = tab.vectorIcon,
            contentDescription = tab.label,
            tint = tint,
            modifier = Modifier.size(size),
        )
    }
}

@Composable
fun LenaNavHost(
    vm: LenaViewModel,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onImportTextFile: () -> Unit,
    onImportKokoroArchive: () -> Unit,
    onImportStoryPackZip: (String) -> Unit,
    onImportLive2dModelZip: () -> Unit,
    onImportLive2dCoreJs: () -> Unit,
    onRequestAudioPermission: ((Boolean) -> Unit) -> Unit,
    onRequestNotificationPermission: ((Boolean) -> Unit) -> Unit,
) {
    val ui by vm.ui.collectAsState()
    val hostContext = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = MainTab.CHAT.ordinal,
        pageCount = { MainTab.entries.size },
    )
    val activeTab = MainTab.entries[pagerState.currentPage]
    val saveableHolder = rememberSaveableStateHolder()
    val tabHistory = remember { mutableStateListOf<MainTab>() }
    var lastSettledTab by remember { mutableStateOf(MainTab.CHAT) }
    var navigatingBack by remember { mutableStateOf(false) }
    var lastBackPressAtMs by remember { mutableLongStateOf(0L) }
    var pagerLocked by remember { mutableStateOf(false) }
    var immersiveSubPage by remember { mutableStateOf(false) }

    fun jumpToTab(target: MainTab) {
        if (pagerState.currentPage == target.ordinal) return
        scope.launch {
            pagerState.animateScrollToPage(target.ordinal)
        }
    }

    LaunchedEffect(pagerState.settledPage) {
        val settled = MainTab.entries[pagerState.settledPage]
        if (settled != lastSettledTab) {
            if (!navigatingBack) {
                if (tabHistory.lastOrNull() != lastSettledTab) {
                    tabHistory.add(lastSettledTab)
                    if (tabHistory.size > 10) tabHistory.removeAt(0)
                }
            }
            navigatingBack = false
            lastSettledTab = settled
            pagerLocked = false
            immersiveSubPage = false
        }
    }

    var dueClockTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(ui.words, ui.state.words) {
        while (true) {
            val now = System.currentTimeMillis()
            val nextDue = vm.minUpcomingDue(now)
            val waitMs = if (nextDue != null) (nextDue - now + 1000L).coerceIn(5_000L, 60_000L) else 60_000L
            delay(waitMs)
            dueClockTick++
        }
    }
    val dueCount = remember(ui.words, ui.state.words, dueClockTick) { vm.countDueWords() }

    LaunchedEffect(ui.pendingOpenTab) {
        val target = ui.pendingOpenTab
        if (target != null) {
            jumpToTab(target)
            vm.consumePendingOpenTab()
        }
    }

    LaunchedEffect(activeTab, ui.loading, ui.state.settings.book) {
        if (ui.loading) return@LaunchedEffect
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
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("加载失败：${ui.error}", color = MaterialTheme.colorScheme.error)
                Button(onClick = { vm.retryBoot() }) { Text("重试加载") }
            }
        }
        return
    }

    // 顶层系统返回手势（子页内的 BackHandler 注册在后面，优先级高于此处）
    BackHandler(enabled = activeTab != MainTab.CHAT) {
        val prev = if (tabHistory.isNotEmpty()) tabHistory.removeAt(tabHistory.lastIndex) else MainTab.CHAT
        val target = if (prev == activeTab) MainTab.CHAT else prev
        navigatingBack = true
        jumpToTab(target)
    }
    BackHandler(enabled = activeTab == MainTab.CHAT) {
        val now = System.currentTimeMillis()
        if (now - lastBackPressAtMs < 2_000L) {
            hostContext.findHostActivity()?.finish()
        } else {
            lastBackPressAtMs = now
            vm.showToast("再滑一次退出 Lena")
        }
    }

    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = !imeVisible && !immersiveSubPage,
                enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                ) {
                    Column {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .height(50.dp)
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            MainTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                val fg = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primaryContainer
                                            else Color.Transparent,
                                        )
                                        .clickable { jumpToTab(tab) }
                                        .animateContentSize()
                                        .padding(
                                            horizontal = if (selected) 12.dp else 10.dp,
                                            vertical = 7.dp,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        if (tab == MainTab.REVIEW && dueCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge {
                                                        Text(
                                                            text = if (dueCount > 99) "99+" else dueCount.toString(),
                                                            fontSize = 9.sp,
                                                        )
                                                    }
                                                },
                                            ) {
                                                TabIcon(tab, size = if (selected) 18.dp else 20.dp, tint = fg)
                                            }
                                        } else {
                                            TabIcon(tab, size = if (selected) 18.dp else 20.dp, tint = fg)
                                        }
                                        if (selected) {
                                            Text(
                                                text = tab.label,
                                                color = fg,
                                                fontSize = 12.sp,
                                                lineHeight = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 0,
                userScrollEnabled = ui.wordSheet == null && !pagerLocked,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val tab = MainTab.entries[page]
                val isCurrentPage = pagerState.currentPage == page
                saveableHolder.SaveableStateProvider(key = tab.name) {
                    when (tab) {
                        MainTab.CHAT -> ChatScreen(
                            vm = vm,
                            ui = ui,
                            onJumpTab = ::jumpToTab,
                            onRequestAudioPermission = onRequestAudioPermission,
                            isPageActive = isCurrentPage,
                        )
                        MainTab.REVIEW -> ReviewScreen(
                            vm = vm,
                            ui = ui,
                            onJumpTab = ::jumpToTab,
                        )
                        MainTab.GAME -> GameScreen(
                            vm = vm,
                            ui = ui,
                            onJumpTab = ::jumpToTab,
                            isPageActive = isCurrentPage,
                        )
                        MainTab.STORY -> StoryScreen(
                            vm = vm,
                            ui = ui,
                            onImportStoryPackZip = onImportStoryPackZip,
                            onImportLive2dModelZip = onImportLive2dModelZip,
                            onImportLive2dCoreJs = onImportLive2dCoreJs,
                        )
                        MainTab.READ -> ReadScreen(
                            vm = vm,
                            ui = ui,
                            onImportTextFile = onImportTextFile,
                            onReaderImmersiveChange = { active ->
                                if (isCurrentPage) {
                                    pagerLocked = active
                                    immersiveSubPage = active
                                }
                            },
                        )
                        MainTab.PROFILE -> ProfileScreen(
                            vm = vm,
                            ui = ui,
                            onExportBackup = onExportBackup,
                            onImportBackup = onImportBackup,
                            onImportKokoroArchive = onImportKokoroArchive,
                            onRequestNotificationPermission = onRequestNotificationPermission,
                            onJumpTab = ::jumpToTab,
                            isPageActive = isCurrentPage,
                        )
                    }
                }
            }
        }
    }

    // 单词释义弹窗打开时，系统返回手势优先关闭词卡
    BackHandler(enabled = ui.wordSheet != null) {
        vm.closeWordModal()
    }

    ui.wordSheet?.let { req ->
        val recordReadingContext: (String) -> Unit = { target ->
            if (!req.contextEn.isNullOrBlank() && !req.sourceType.isNullOrBlank() && !req.sourceId.isNullOrBlank()) {
                vm.saveWordContext(
                    word = target,
                    sentence = req.contextEn,
                    surface = req.surface,
                    sourceType = req.sourceType,
                    sourceId = req.sourceId,
                    sourceTitle = req.sourceTitle,
                    isUserImported = req.isUserImported,
                )
            }
        }
        WordDetailSheet(
            request = req,
            ui = ui,
            onSpeak = { text, offline -> vm.speak(text, forceOffline = offline) },
            onAddChat = {
                recordReadingContext(it.w)
                vm.enqueueWordToChat(it)
            },
            onAddGame = {
                recordReadingContext(it.w)
                vm.enqueueWordToGame(it)
            },
            onDismiss = { vm.closeWordModal() },
        )
    }

    ui.pendingShareImport?.let { shared ->
        AlertDialog(
            onDismissRequest = { vm.dismissShareImport() },
            title = { Text("确认导入外部分享文本？") },
            text = {
                SecureDialogOverlayGuard()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (shared.title.isNotBlank()) {
                        Text("标题：${shared.title}", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        text = "共 ${shared.rawBody.length} 字 · 预览：${shared.rawBody.take(120)}${if (shared.rawBody.length > 120) "…" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "导入后仅保存于本机并强制离线朗读，不会上传云端。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            confirmButton = {
                Button(onClick = { vm.confirmShareImport() }) { Text("导入并阅读") }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissShareImport() }) { Text("取消") }
            },
        )
    }

    ui.pendingBackupImport?.let { pending ->
        val p = pending.preview
        AlertDialog(
            onDismissRequest = { vm.dismissBackupImport() },
            title = { Text("确认恢复此备份？") },
            text = {
                SecureDialogOverlayGuard()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("备份包含：${p.wordCount} 个单词记录 · 词书「${BOOK_LABELS[p.book] ?: p.book}」· 已完成 ${p.completedRoutes} 条剧情路线 · ${p.readCount} 篇阅读 · ${p.goalCount} 个目标。")
                    Text(
                        text = "覆盖前会自动保留一份本机当前快照（可在「我的 → 设置」一键回退）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (p.warnings.isNotEmpty()) {
                        Text(
                            text = "注意：${p.warnings.joinToString("；")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { vm.confirmBackupImport() }) { Text("确认恢复") }
            },
            dismissButton = {
                TextButton(onClick = { vm.dismissBackupImport() }) { Text("取消") }
            },
        )
    }

    ui.corruptedNotice?.let { notice ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("本地存档需要恢复") },
            text = {
                SecureDialogOverlayGuard()
                Text(notice)
            },
            confirmButton = {
                Button(onClick = onImportBackup) { Text("导入备份") }
            },
            dismissButton = {
                TextButton(onClick = { vm.confirmResetCorruptedState() }) {
                    Text(if (ui.corruptedCampaign && !ui.corruptedState) "重置剧情存档" else "重新开始")
                }
            },
        )
    }
}
