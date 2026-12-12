package com.lena.study.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lena.study.core.*
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryScreen(
    vm: LenaViewModel,
    ui: LenaUiState,
) {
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
    var showZh by remember { mutableStateOf(true) }
    var onlyUnknown by remember { mutableStateOf(true) }
    var hideUi by remember { mutableStateOf(false) }
    var peekLastLine by remember(readKey) { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var castMode by remember { mutableStateOf("auto") }
    var pinnedOutfit by remember { mutableStateOf("auto") }

    val beat = beats.getOrElse(beatIdx) { GalBeat(0, "旁白", null, "", "", backdrops.first().file, backdrops.first().label, "neutral") }
    val isLastBeat = beatIdx >= beats.lastIndex
    val bgFile = beat.backdropFile
    val spriteFile = remember(book, beat, ui.sprites, castMode, pinnedOutfit) {
        GalgameEngine.resolveSpritePath(book, beat, ui.sprites.catalog, castMode, pinnedOutfit)
    }

    LaunchedEffect(beatIdx, readKey) {
        vm.saveStoryBeat(book, path, beatIdx)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0C14))
            .clickable {
                if (hideUi) {
                    // 任何一拍（含末拍）点屏幕立即恢复 UI，杜绝赏图锁死
                    hideUi = false
                } else if (!isLastBeat) {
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

        // 2. 8 位角色 × 143 组合立绘（手机竖屏居中构图，贴近对话框上方不裁脸、不半截悬空）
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
            // 3. 顶部悬浮 HUD（紧贴系统状态栏下方，避免与刘海/状态栏重叠）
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
                    HudPill("中译", showZh) { showZh = !showZh }
                    HudPill("生词", onlyUnknown) { onlyUnknown = !onlyUnknown }
                    HudPill("赏图", false) { hideUi = true }
                    HudPill("菜单", false) { showMenu = true }
                }
            }

            // 4. 分支抉择 / 结局浮层（末拍且未切换回看最后一句时显示）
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
                            Button(onClick = { vm.rewindStory(book, emptyList()) }) {
                                Text("从第一章开启新路线")
                            }
                        }
                        TextButton(onClick = { peekLastLine = true }) {
                            Text("回看最后一句 / 查生词", color = Color(0xFFF2B4C3))
                        }
                    }
                }
            }

            // 5. 贴底磨砂对话框（非末拍或回看态显示）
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
                                    Text(
                                        text = "${beatIdx + 1}/${beats.size}",
                                        color = Color(0xBBF6F2EB),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }

                            val tokens = remember(beat.en, ui.targets, ui.state.words, onlyUnknown) {
                                WordDetailsHelper.annotateText(beat.en, ui.forms, ui.lookup, ui.targets)
                            }
                            val annotated = remember(tokens, onlyUnknown, ui.state.words) {
                                buildAnnotatedString {
                                    tokens.forEach { tok ->
                                        val isMastered = tok.lemma != null && SrsEngine.stageOf(ui.state.words[tok.lemma]) == WordStage.MASTERED
                                        val highlight = tok.isTarget && (!onlyUnknown || !isMastered)
                                        if (tok.lemma != null) {
                                            pushStringAnnotation(tag = "WORD", annotation = tok.lemma)
                                            withStyle(
                                                SpanStyle(
                                                    color = if (highlight) Color(0xFFFFD4DF) else Color.White,
                                                    textDecoration = if (highlight) TextDecoration.Underline else TextDecoration.None,
                                                    fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal,
                                                ),
                                            ) {
                                                append(tok.text)
                                            }
                                            pop()
                                        } else {
                                            withStyle(SpanStyle(color = Color.White)) { append(tok.text) }
                                        }
                                    }
                                }
                            }

                            @Suppress("DEPRECATION")
                            ClickableText(
                                text = annotated,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontFamily = FontFamily.Serif,
                                    lineHeight = 25.sp,
                                ),
                                onClick = { offset ->
                                    val hit = annotated.getStringAnnotations("WORD", offset, offset).firstOrNull()
                                    if (hit != null) {
                                        vm.openWordModal(hit.item, contextEn = beat.en, contextZh = beat.zh)
                                    } else if (!isLastBeat) {
                                        beatIdx = (beatIdx + 1).coerceAtMost(beats.lastIndex)
                                    }
                                },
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
                                        peekLastLine = false
                                        beatIdx = (beatIdx - 1).coerceAtLeast(0)
                                    },
                                ) { Text("上一句", color = Color(0xCCF6F2EB)) }

                                TextButton(onClick = {
                                    peekLastLine = false
                                    beatIdx = beats.lastIndex
                                }) {
                                    Text(if (isLastBeat) "返回抉择" else "跳至抉择", color = Color(0xFFF2B4C3))
                                }

                                Button(
                                    onClick = {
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

                Text("角色出场模式", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = castMode == "auto", onClick = { castMode = "auto" }, label = { Text("群像自动切换") })
                    FilterChip(selected = castMode == "lena", onClick = { castMode = "lena" }, label = { Text("始终由 Lena 伴读") })
                }

                Text("Lena 衣橱换装", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = pinnedOutfit == "auto", onClick = { pinnedOutfit = "auto" }, label = { Text("随词书") })
                    ui.sprites.lenaOutfits.take(3).forEach { o ->
                        FilterChip(selected = pinnedOutfit == o.id, onClick = { pinnedOutfit = o.id }, label = { Text(o.label.take(4)) })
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
