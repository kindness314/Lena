package com.lena.study.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lena.study.core.*
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel
import kotlinx.coroutines.delay

private enum class StorySubMode(val label: String) {
    MAIN("主线剧情"),
    JOURNAL("语境任务簿"),
    LETTERS("雨夜来信"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StoryScreen(
    vm: LenaViewModel,
    ui: LenaUiState,
) {
    var subMode by remember { mutableStateOf(StorySubMode.MAIN) }

    when (subMode) {
        StorySubMode.JOURNAL -> {
            BackHandler { subMode = StorySubMode.MAIN }
            StoryJournalPane(vm = vm, ui = ui, onBack = { subMode = StorySubMode.MAIN })
            return
        }
        StorySubMode.LETTERS -> {
            BackHandler { subMode = StorySubMode.MAIN }
            StoryLettersPane(vm = vm, ui = ui, onBack = { subMode = StorySubMode.MAIN })
            return
        }
        StorySubMode.MAIN -> Unit
    }

    val book = ui.state.settings.book
    val story = ui.story
    if (story == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator()
                Text("正在加载 ${BOOK_LABELS[book] ?: book} 主线剧情…")
            }
        }
        return
    }

    val routeSave = ui.campaign.books[book] ?: BookRouteSave()
    val path = routeSave.path
    val backdrops = remember(book, path) { GalgameEngine.chapterBackdrops(book, path) }
    val scene = remember(story, path) { GalgameEngine.bookScene(story, path) }
    val beats = remember(scene, backdrops) { GalgameEngine.buildBeats(scene, backdrops) }
    val readKey = "gal:$book:${path.joinToString(".")}"
    val initialBeat = (ui.state.reads[readKey] ?: 0).coerceIn(0, (beats.size - 1).coerceAtLeast(0))

    var beatIdx by remember(readKey) { mutableIntStateOf(initialBeat) }
    var onlyUnknown by remember { mutableStateOf(true) }
    var hideUi by remember { mutableStateOf(false) }
    var peekLastLine by remember(readKey) { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var autoPlay by remember(readKey) { mutableStateOf(false) }

    // 持久化阅读偏好
    val showZh = ui.nativePrefs.galShowZh
    val castMode = ui.nativePrefs.galCastMode
    val pinnedOutfit = ui.nativePrefs.galPinnedOutfit
    val hideSprite = ui.nativePrefs.galHideSprite

    BackHandler(enabled = hideUi || autoPlay) {
        if (hideUi) hideUi = false
        else if (autoPlay) autoPlay = false
    }

    val beat = beats.getOrElse(beatIdx) {
        GalBeat(0, "旁白", null, "", "", backdrops.first().file, backdrops.first().label, "neutral")
    }
    val isLastBeat = beatIdx >= beats.lastIndex
    val bgFile = beat.backdropFile
    val spriteFile = remember(book, beat, ui.sprites, castMode, pinnedOutfit, hideSprite) {
        if (hideSprite) null
        else GalgameEngine.resolveSpritePath(book, beat, ui.sprites.catalog, castMode, pinnedOutfit)
    }

    LaunchedEffect(beatIdx, readKey) {
        vm.saveStoryBeat(book, path, beatIdx)
    }

    // 自动连播：根据句长自适应停顿，开启语音时同步朗读，到达末拍自动停下
    LaunchedEffect(autoPlay, beatIdx, readKey, isLastBeat) {
        if (!autoPlay) return@LaunchedEffect
        if (isLastBeat) {
            autoPlay = false
            return@LaunchedEffect
        }
        if (ui.state.settings.sound && beat.en.isNotBlank()) {
            vm.speak(beat.en)
        }
        val waitMs = (2400L + beat.en.length * 46L).coerceIn(3200L, 9500L)
        delay(waitMs)
        if (autoPlay && beatIdx < beats.lastIndex) {
            beatIdx = (beatIdx + 1).coerceAtMost(beats.lastIndex)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0C14))
            .clickable {
                if (hideUi) {
                    hideUi = false
                } else if (!isLastBeat) {
                    autoPlay = false
                    beatIdx = (beatIdx + 1).coerceAtMost(beats.lastIndex)
                }
            },
    ) {
        // 1. 全幅真实场景背景（随剧情地点平滑淡入切换）
        Crossfade(
            targetState = bgFile,
            label = "gal_backdrop",
            modifier = Modifier.fillMaxSize(),
        ) { currentBgFile ->
            AsyncImage(
                model = "file:///android_asset/art/story/$currentBgFile",
                contentDescription = beat.backdropLabel,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x990C0A12),
                            Color(0x180C0A12),
                            Color(0x660C0A12),
                            Color(0xD80A0910),
                        ),
                    ),
                ),
        )

        // 2. 8 位角色 × 143 组合立绘（可按偏好隐藏）
        if (spriteFile != null) {
            Crossfade(
                targetState = spriteFile,
                label = "gal_sprite",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (hideUi) 0.dp else 148.dp)
                    .fillMaxHeight(if (hideUi) 0.78f else 0.56f)
                    .fillMaxWidth(0.86f),
            ) { currentSprite ->
                AsyncImage(
                    model = "file:///android_asset/art/story/$currentSprite",
                    contentDescription = beat.speaker,
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomCenter,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (!hideUi) {
            // 3. 顶部悬浮 HUD
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xAA100E18),
                    modifier = Modifier.clickable { showMenu = true },
                ) {
                    Text(
                        text = "第 ${path.size + 1} 章 · ${beatIdx + 1}/${beats.size}",
                        color = Color(0xFFF6F2EB),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    HudPill("中译", showZh) { vm.updateNativePrefs { it.copy(galShowZh = !it.galShowZh) } }
                    HudPill("生词", onlyUnknown) { onlyUnknown = !onlyUnknown }
                    HudPill("记录", false) {
                        autoPlay = false
                        showLog = true
                    }
                    HudPill("赏图", false) {
                        autoPlay = false
                        hideUi = true
                    }
                    HudPill("菜单", false) {
                        autoPlay = false
                        showMenu = true
                    }
                }
            }

            // 4. 分支抉择 / 结局浮层
            if (isLastBeat && !peekLastLine) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xEB161420),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 16.dp, vertical = 64.dp)
                        .fillMaxWidth()
                        .clickable(enabled = false) {},
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (scene.choices.isNotEmpty()) "第 ${path.size + 1} 章 · 做出抉择" else "结局达成",
                            color = Color(0xFFF2B4C3),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = "${scene.titleEn}\n${scene.titleZh}",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif),
                            fontWeight = FontWeight.Bold,
                        )
                        if (scene.choices.isNotEmpty()) {
                            scene.choices.forEachIndexed { idx, choice ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0x33FFFFFF),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            vm.chooseStoryBranch(book, idx)
                                        },
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = choice.label.getOrElse(0) { "Continue" },
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = choice.label.getOrElse(1) { "" },
                                            color = Color(0xCCF6F2EB),
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "已解锁路线 ${routeSave.completed.size} / 24",
                                color = Color(0xCCF6F2EB),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { vm.rewindStory(book, emptyList()) }) {
                                    Text("开启新路线")
                                }
                                OutlinedButton(onClick = { subMode = StorySubMode.JOURNAL }) {
                                    Text("去任务簿拼写", color = Color.White)
                                }
                            }
                        }
                        TextButton(onClick = { peekLastLine = true }) {
                            Text("回看最后一句 / 查生词", color = Color(0xFFF2B4C3))
                        }
                    }
                }
            }

            // 5. 贴底磨砂对话框
            if (!isLastBeat || peekLastLine) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (beatIdx == 0) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xA6100E18),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                Text("第 ${path.size + 1} 章", color = Color(0xFFF2B4C3), style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = scene.titleEn,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif),
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(scene.titleZh, color = Color(0xCCF6F2EB), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xDC12101A),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0x33FFFFFF)) {
                                        Text(
                                            text = beat.speaker,
                                            color = Color(0xFFF6F2EB),
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                    Text(
                                        text = beat.backdropLabel,
                                        color = Color(0xB3F2B4C3),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (ui.state.settings.sound) {
                                        HudPill("朗读", false) { vm.speak(beat.en) }
                                    }
                                    HudPill(if (autoPlay) "停止" else "自动", autoPlay) {
                                        autoPlay = !autoPlay
                                    }
                                    Text(
                                        text = "${beatIdx + 1}/${beats.size}",
                                        color = Color(0xBBF6F2EB),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }

                            val tokens = remember(beat.en, ui.targets, ui.forms, ui.lookup) {
                                WordDetailsHelper.annotateText(beat.en, ui.forms, ui.lookup, ui.targets)
                            }
                            val annotated = remember(tokens, onlyUnknown, ui.state.words, beat.en, beat.zh) {
                                buildAnnotatedString {
                                    tokens.forEach { tok ->
                                        val isMastered = tok.lemma != null && SrsEngine.stageOf(ui.state.words[tok.lemma]) == WordStage.MASTERED
                                        val highlight = tok.isTarget && (!onlyUnknown || !isMastered)
                                        if (tok.lemma != null) {
                                            val style = SpanStyle(
                                                color = if (highlight) Color(0xFFFFD4DF) else Color.White,
                                                textDecoration = if (highlight) TextDecoration.Underline else TextDecoration.None,
                                                fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                            withLink(
                                                LinkAnnotation.Clickable(
                                                    tag = "WORD",
                                                    styles = TextLinkStyles(style = style),
                                                    linkInteractionListener = {
                                                        autoPlay = false
                                                        vm.openWordModal(tok.lemma, surface = tok.text, contextEn = beat.en, contextZh = beat.zh)
                                                    },
                                                ),
                                            ) {
                                                append(tok.text)
                                            }
                                        } else {
                                            withStyle(SpanStyle(color = Color.White)) { append(tok.text) }
                                        }
                                    }
                                }
                            }

                            Text(
                                text = annotated,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = FontFamily.Serif,
                                    lineHeight = 25.sp,
                                    color = Color.White,
                                ),
                            )

                            if (showZh && beat.zh.isNotBlank()) {
                                HorizontalDivider(color = Color(0x22FFFFFF))
                                Text(
                                    text = beat.zh,
                                    color = Color(0xCCF6F2EB),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    enabled = beatIdx > 0,
                                    onClick = {
                                        autoPlay = false
                                        peekLastLine = false
                                        beatIdx = (beatIdx - 1).coerceAtLeast(0)
                                    },
                                ) { Text("上一句", color = Color(0xCCF6F2EB)) }

                                TextButton(onClick = {
                                    autoPlay = false
                                    peekLastLine = false
                                    beatIdx = beats.lastIndex
                                }) {
                                    Text(if (isLastBeat) "返回抉择" else "跳至抉择", color = Color(0xFFF2B4C3))
                                }

                                Button(
                                    onClick = {
                                        autoPlay = false
                                        if (isLastBeat) peekLastLine = false
                                        else beatIdx = (beatIdx + 1).coerceAtMost(beats.lastIndex)
                                    },
                                ) { Text(if (isLastBeat) "去抉择" else "下一句") }
                            }
                        }
                    }
                }
            }
        }
    }

    // 对话历史记录（Log）
    if (showLog) {
        ModalBottomSheet(onDismissRequest = { showLog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("本章对话记录（点击跳转或朗读）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(beats.take(beatIdx + 1).reversed(), key = { it.index }) { b ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    beatIdx = b.index
                                    showLog = false
                                    if (ui.state.settings.sound) vm.speak(b.en)
                                },
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "#${b.index + 1} · ${b.speaker} · ${b.backdropLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(b.en, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Serif))
                                if (b.zh.isNotBlank()) {
                                    Text(b.zh, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 剧情设置、衣橱、回档点与番外入口菜单
    if (showMenu) {
        ModalBottomSheet(onDismissRequest = { showMenu = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("${story.title.getOrElse(1) { "主线剧情" }} · ${BOOK_LABELS[book] ?: book}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("已完成 ${routeSave.completed.size} / 24 条路线 · 全部路线均 100% 覆盖本册词书。", color = MaterialTheme.colorScheme.onSurfaceVariant)

                Text("剧情衍生模式", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            showMenu = false
                            subMode = StorySubMode.JOURNAL
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("语境任务簿") }
                    FilledTonalButton(
                        onClick = {
                            showMenu = false
                            subMode = StorySubMode.LETTERS
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("雨夜来信番外") }
                }

                Text("角色出场与立绘", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = castMode == "auto",
                        onClick = { vm.updateNativePrefs { it.copy(galCastMode = "auto") } },
                        label = { Text("群像自动切换") },
                    )
                    FilterChip(
                        selected = castMode == "lena",
                        onClick = { vm.updateNativePrefs { it.copy(galCastMode = "lena") } },
                        label = { Text("始终由 Lena 伴读") },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("隐藏人物立绘（纯看场景与双语文本）", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = hideSprite,
                        onCheckedChange = { v -> vm.updateNativePrefs { it.copy(galHideSprite = v) } },
                    )
                }

                Text("Lena 衣橱换装（全 ${ui.sprites.lenaOutfits.size} 套）", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = pinnedOutfit == "auto",
                        onClick = { vm.updateNativePrefs { it.copy(galPinnedOutfit = "auto") } },
                        label = { Text("随词书") },
                    )
                    ui.sprites.lenaOutfits.forEach { o ->
                        FilterChip(
                            selected = pinnedOutfit == o.id,
                            onClick = { vm.updateNativePrefs { it.copy(galPinnedOutfit = o.id) } },
                            label = { Text(o.label) },
                        )
                    }
                }

                if (routeSave.forks.isNotEmpty()) {
                    Text("已解锁支线回档点", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        routeSave.forks.forEach { fork ->
                            OutlinedButton(
                                onClick = {
                                    showMenu = false
                                    vm.rewindStory(book, fork)
                                    beatIdx = 0
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text("第 ${fork.size + 1} 章抉择（${fork.joinToString("-")}）", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        showMenu = false
                        vm.rewindStory(book, emptyList())
                        beatIdx = 0
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("从第一章重读") }
            }
        }
    }
}

/** 剧情语境任务簿：从当前词书与剧情例句中出题拼写，走统一 SRS 评分。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoryJournalPane(
    vm: LenaViewModel,
    ui: LenaUiState,
    onBack: () -> Unit,
) {
    var qSeed by remember { mutableIntStateOf(0) }
    var input by remember(qSeed) { mutableStateOf("") }
    var checked by remember(qSeed) { mutableStateOf<Boolean?>(null) }

    val targetItem = remember(qSeed, ui.words, ui.sentences) {
        val candidates = ui.words.shuffled()
        candidates.firstNotNullOfOrNull { w ->
            val key = WordDetailsHelper.resolveEntryKey(ui.sentences, w.w)
            val pair = key?.let { ui.sentences[it]?.firstOrNull() }
            if (pair != null && pair.size >= 2) {
                val re = Regex("(?<![A-Za-z])${Regex.escape(w.w)}(?![A-Za-z])", RegexOption.IGNORE_CASE)
                if (re.containsMatchIn(pair[0])) Triple(w, pair[0].replace(re, "______"), pair[1]) else null
            } else null
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            title = { Text("语境任务簿 · 拼写巩固", fontWeight = FontWeight.SemiBold) },
            actions = {
                TextButton(onClick = onBack) { Text("返回剧情") }
            },
        )
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "累计已完成 ${ui.campaign.journal.size} 条语境任务记录，判分将按科学间隔自动同步至复习系统。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (targetItem == null) {
                Text("当前词书暂未匹配到可挖空的例句。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val (word, maskedEn, clueZh) = targetItem
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(maskedEn, style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif))
                        Text(clueZh, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "提示：${GameEngine.cleanZh(word.zh)} · 首字母 ${word.w.first()}（共 ${word.w.length} 字母）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        OutlinedTextField(
                            value = input,
                            onValueChange = { if (checked == null) input = it },
                            singleLine = true,
                            label = { Text("拼写空缺英文词") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (checked == null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = input.isNotBlank(),
                                    onClick = {
                                        checked = vm.submitJournalAnswer(word.w, input)
                                        vm.speak(word.w)
                                    },
                                ) { Text("提交判分") }
                                OutlinedButton(onClick = { vm.speak(word.w) }) { Text("听读音提示") }
                            }
                        } else {
                            Text(
                                text = if (checked == true) "拼写完全正确：${word.w}" else "正确拼写是「${word.w}」，已记入错词复习。",
                                fontWeight = FontWeight.SemiBold,
                                color = if (checked == true) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { qSeed++ }) { Text("下一条任务") }
                                OutlinedButton(onClick = { vm.openWordModal(word.w) }) { Text("看词卡") }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 番外篇：雨夜来信（完整交互故事 + 括号词汇注释 + 多结局）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoryLettersPane(
    vm: LenaViewModel,
    ui: LenaUiState,
    onBack: () -> Unit,
) {
    val letters = ui.storyLetters
    if (letters == null || letters.scenes.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("雨夜来信番外加载中…")
                OutlinedButton(onClick = onBack) { Text("返回主线") }
            }
        }
        return
    }

    var sceneId by remember { mutableStateOf(letters.start) }
    var lineIdx by remember(sceneId) { mutableIntStateOf(0) }
    var visited by remember { mutableStateOf(setOf(letters.start)) }
    var glossaryTip by remember(sceneId, lineIdx) { mutableStateOf<Pair<String, List<String>>?>(null) }

    val scene = letters.scenes[sceneId] ?: letters.scenes[letters.start]!!
    val line = scene.lines.getOrNull(lineIdx) ?: emptyList()
    val speaker = line.getOrNull(0).orEmpty().ifBlank { "旁白" }
    val rawText = line.getOrNull(1).orEmpty()
    val mood = line.getOrNull(2)
    val isLastLine = lineIdx >= scene.lines.lastIndex

    val bgFile = if (scene.backdrop == "day") "cafe-terrace.webp" else "salt-station-rain.webp"
    val lenaExpr = when (mood) {
        "smile" -> "smile"
        "down" -> "neutral"
        else -> "neutral"
    }
    val spriteFile = remember(mood, ui.sprites) {
        if (mood == null) null
        else ui.sprites.catalog.firstOrNull { it.char == "lena" && it.outfit == "jacket-pants" && it.expr == lenaExpr }?.file
            ?: ui.sprites.catalog.firstOrNull { it.char == "lena" }?.file
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0C14))
            .clickable {
                if (!isLastLine) {
                    lineIdx++
                } else if (scene.next != null) {
                    val nextId = scene.next
                    visited = visited + nextId
                    sceneId = nextId
                }
            },
    ) {
        AsyncImage(
            model = "file:///android_asset/art/story/$bgFile",
            contentDescription = scene.location,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0x990C0A12), Color(0x330C0A12), Color(0xE00A0910)))),
        )

        if (spriteFile != null) {
            AsyncImage(
                model = "file:///android_asset/art/story/$spriteFile",
                contentDescription = "Lena",
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomCenter,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 160.dp)
                    .fillMaxHeight(0.55f)
                    .fillMaxWidth(0.84f),
            )
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = RoundedCornerShape(999.dp), color = Color(0xAA100E18)) {
                val chTitle = letters.chapters.getOrElse(scene.chapter) { "番外" }
                Text(
                    text = "雨夜来信 · $chTitle · ${scene.location}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
            HudPill("返回主线", false, onBack)
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            glossaryTip?.let { (word, note) ->
                Surface(shape = RoundedCornerShape(12.dp), color = Color(0xEB221926)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$word · ${note.getOrElse(0) { "" }}", color = Color(0xFFFFD4DF), fontWeight = FontWeight.Bold)
                            Text(
                                "查看词卡",
                                color = Color(0xFFF2B4C3),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.clickable { vm.openWordModal(word) },
                            )
                        }
                        if (note.size >= 2) {
                            Text(note[1], color = Color(0xDDF6F2EB), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (isLastLine && scene.choices.isNotEmpty()) {
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xEB161420), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        scene.choices.forEach { ch ->
                            val unlocked = ch.requires.all { it in visited }
                            Button(
                                enabled = unlocked,
                                onClick = {
                                    visited = visited + ch.to
                                    sceneId = ch.to
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(if (unlocked) ch.label else "${ch.label}（需前置坦诚选项）")
                            }
                        }
                    }
                }
            } else if (isLastLine && scene.ending != null) {
                Surface(shape = RoundedCornerShape(14.dp), color = Color(0xEB161420), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "结局达成：${letters.endings[scene.ending] ?: scene.ending}",
                            color = Color(0xFFFFD4DF),
                            fontWeight = FontWeight.Bold,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                visited = setOf(letters.start)
                                sceneId = letters.start
                            }) { Text("重读雨夜来信") }
                            OutlinedButton(onClick = onBack) { Text("回主线", color = Color.White) }
                        }
                    }
                }
            }

            Surface(shape = RoundedCornerShape(16.dp), color = Color(0xDC12101A), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0x33FFFFFF)) {
                            Text(speaker, color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                        Text("${lineIdx + 1}/${scene.lines.size}", color = Color(0xBBF6F2EB), style = MaterialTheme.typography.labelSmall)
                    }

                    val annotated = remember(rawText, letters.glossary) {
                        val re = Regex("\\[([A-Za-z]+)]")
                        buildAnnotatedString {
                            var cursor = 0
                            for (m in re.findAll(rawText)) {
                                if (m.range.first > cursor) {
                                    withStyle(SpanStyle(color = Color.White)) { append(rawText.substring(cursor, m.range.first)) }
                                }
                                val w = m.groupValues[1]
                                val note = letters.glossary[w.lowercase()]
                                withLink(
                                    LinkAnnotation.Clickable(
                                        tag = "GLOSS",
                                        styles = TextLinkStyles(
                                            style = SpanStyle(
                                                color = Color(0xFFFFD4DF),
                                                textDecoration = TextDecoration.Underline,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                        ),
                                        linkInteractionListener = {
                                            if (note != null) glossaryTip = w to note
                                            vm.speak(w)
                                        },
                                    ),
                                ) {
                                    append(w)
                                }
                                cursor = m.range.last + 1
                            }
                            if (cursor < rawText.length) {
                                withStyle(SpanStyle(color = Color.White)) { append(rawText.substring(cursor)) }
                            }
                        }
                    }
                    Text(
                        text = annotated,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp, color = Color.White),
                    )
                }
            }
        }
    }
}

@Composable
private fun HudPill(label: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (active) Color(0xB8943A55) else Color(0x99100E18),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
    }
}
