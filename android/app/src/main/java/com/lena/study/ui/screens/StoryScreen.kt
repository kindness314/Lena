package com.lena.study.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.util.Locale
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.Coil
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.lena.study.core.*
import com.lena.study.ui.LenaUiState
import com.lena.study.ui.LenaViewModel
import com.lena.study.ui.SecureDialogOverlayGuard
import com.lena.study.ui.components.Live2dCubismWebViewHost
import com.lena.study.ui.components.Live2dMeshStandee
import com.lena.study.ui.components.Live2dWeatherOverlay
import com.lena.study.ui.components.rememberGyroParallax
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.roundToInt

private fun Modifier.consumeClicks(): Modifier = pointerInput(Unit) {
    detectTapGestures { }
}

internal fun resolveStoryLettersMood(lines: List<List<String?>>, lineIdx: Int): String? {
    if (lines.isEmpty()) return null
    val start = lineIdx.coerceIn(0, lines.lastIndex)
    for (i in start downTo 0) {
        val row = lines[i]
        if (row.size >= 3) {
            return row[2]
        }
    }
    return null
}

private enum class StorySubMode(val label: String) {
    MAIN("主线剧情"),
    JOURNAL("任务与拼写"),
    GALLERY("CG画廊"),
    LETTERS("雨夜来信"),
}

private data class StageArt(
    val path: String,
    val isCg: Boolean,
    val label: String,
    val allowsOverlaySprite: Boolean = !isCg,
)

private data class ChapterBeatsState(
    val key: String = "",
    val beats: List<GalBeat> = emptyList(),
)

private data class AnimePlanState(
    val key: String = "",
    val plan: List<StoryCgEntry?> = emptyList(),
)

@Composable
private fun StoryStageLayer(
    stage: StageArt,
    fallbackBackdropPath: String,
    packKey: String,
    packRev: Int,
    vm: LenaViewModel,
    onDecodedPath: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val request = remember(packKey, packRev, stage.path) {
        ImageRequest.Builder(context)
            .data(vm.resolveStoryArtModel(packKey, stage.path))
            .memoryCacheKey("story:$packKey:r$packRev:${stage.path}")
            .crossfade(false)
            .build()
    }
    val painter = rememberAsyncImagePainter(model = request)
    val expectedKey = request.memoryCacheKey
    val matchedSuccess = (painter.state as? AsyncImagePainter.State.Success)
        ?.let { expectedKey != null && it.result.request.memoryCacheKey == expectedKey } == true
    val loadFailed = (painter.state as? AsyncImagePainter.State.Error)
        ?.let { expectedKey != null && it.result.request.memoryCacheKey == expectedKey } == true
    LaunchedEffect(stage.path, matchedSuccess) {
        if (matchedSuccess) {
            onDecodedPath(stage.path)
        }
    }
    Box(modifier = modifier.fillMaxSize().background(Color(0xFF0E0C14))) {
        if (loadFailed && stage.isCg && fallbackBackdropPath.isNotBlank() && fallbackBackdropPath != stage.path) {
            val fbReq = remember(packKey, packRev, fallbackBackdropPath) {
                ImageRequest.Builder(context)
                    .data(vm.resolveStoryArtModel(packKey, fallbackBackdropPath))
                    .memoryCacheKey("story:$packKey:r$packRev:$fallbackBackdropPath")
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = fbReq,
                contentDescription = stage.label,
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (stage.isCg) {
            // 共享同一 painter 实例：底衬与主体同帧就绪，零错帧、零重复解码
            Image(
                painter = painter,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                alpha = 0.28f,
                modifier = Modifier.fillMaxSize(),
            )
            Image(
                painter = painter,
                contentDescription = stage.label,
                contentScale = ContentScale.Fit,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Image(
                painter = painter,
                contentDescription = stage.label,
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 零黑闪、零缩放跳变的剧情舞台切换器：
 * 底层常驻上一帧已就绪画面；新帧仅在 Coil 解码成功后才平滑淡入，失败时保留上一有效帧不黑屏。
 */
@Composable
private fun ZeroFlickerStoryStage(
    target: StageArt,
    fallbackBackdropPath: String,
    packKey: String,
    packRev: Int,
    vm: LenaViewModel,
    onDecodedPath: (String) -> Unit = {},
    onVisibleStageChanged: (StageArt) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var settled by remember(packKey, packRev) { mutableStateOf(target) }
    var activeFadeTarget by remember(packKey, packRev) { mutableStateOf(target) }
    val incomingAlpha = remember(packKey, packRev) { Animatable(0f) }

    val overlayAllowedNow = settled.allowsOverlaySprite &&
        (target == settled || activeFadeTarget.allowsOverlaySprite || incomingAlpha.value <= 0.01f)
    LaunchedEffect(settled, overlayAllowedNow) {
        onVisibleStageChanged(settled.copy(allowsOverlaySprite = overlayAllowedNow))
    }

    val incomingRequest = remember(packKey, packRev, target.path) {
        ImageRequest.Builder(context)
            .data(vm.resolveStoryArtModel(packKey, target.path))
            .memoryCacheKey("story:$packKey:r$packRev:${target.path}")
            .crossfade(false)
            .build()
    }
    val incomingPainter = rememberAsyncImagePainter(model = incomingRequest)
    val expectedIncomingKey = incomingRequest.memoryCacheKey
    // 仅在当前 target 对应 request 真正解码成功时淡入并上报，避免快切时把上一帧 Success 错算成新帧
    val incomingReady = (incomingPainter.state as? AsyncImagePainter.State.Success)
        ?.let { expectedIncomingKey != null && it.result.request.memoryCacheKey == expectedIncomingKey } == true

    LaunchedEffect(target, incomingReady, packRev) {
        if (incomingReady) {
            onDecodedPath(target.path)
        }
        if (target == settled) {
            incomingAlpha.snapTo(0f)
            activeFadeTarget = target
            return@LaunchedEffect
        }
        if (!incomingReady) {
            incomingAlpha.snapTo(0f)
            return@LaunchedEffect
        }
        incomingAlpha.snapTo(0f)
        activeFadeTarget = target
        incomingAlpha.animateTo(1f, animationSpec = tween(durationMillis = 300))
        settled = target
        incomingAlpha.snapTo(0f)
    }

    Box(modifier = modifier.fillMaxSize().background(Color(0xFF0E0C14))) {
        StoryStageLayer(
            stage = settled,
            fallbackBackdropPath = fallbackBackdropPath,
            packKey = packKey,
            packRev = packRev,
            vm = vm,
            onDecodedPath = onDecodedPath,
        )
        if (target != settled) {
            val effectiveAlpha = if (activeFadeTarget == target) incomingAlpha.value else 0f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = effectiveAlpha }
                    .background(Color(0xFF0E0C14)),
            ) {
                if (target.isCg) {
                    Image(
                        painter = incomingPainter,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        alpha = 0.28f,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Image(
                        painter = incomingPainter,
                        contentDescription = target.label,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Image(
                        painter = incomingPainter,
                        contentDescription = target.label,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StoryScreen(
    vm: LenaViewModel,
    ui: LenaUiState,
    onImportStoryPackZip: (String) -> Unit,
    onImportLive2dModelZip: () -> Unit = {},
    onImportLive2dCoreJs: () -> Unit = {},
) {
    var subModeName by rememberSaveable { mutableStateOf(StorySubMode.MAIN.name) }
    val subMode = StorySubMode.entries.firstOrNull { it.name == subModeName } ?: StorySubMode.MAIN

    val book = ui.state.settings.book
    val packKey = if (book == "cet6_full") "cet6" else book
    val packManifest = ui.storyPackManifests[packKey]
    val packRev = ui.storyPackRevisions[packKey] ?: 0
    val routeSave = ui.campaign.books[book] ?: BookRouteSave()
    val path = routeSave.path
    val currentScene = remember(ui.story, path) {
        ui.story?.let { GalgameEngine.bookScene(it, path) }
    }

    when (subMode) {
        StorySubMode.JOURNAL -> {
            BackHandler { subModeName = StorySubMode.MAIN.name }
            StoryJournalPane(
                vm = vm,
                ui = ui,
                chapterScene = currentScene,
                packManifest = packManifest,
                onOpenGallery = { subModeName = StorySubMode.GALLERY.name },
                onBack = { subModeName = StorySubMode.MAIN.name },
            )
            return
        }
        StorySubMode.GALLERY -> {
            BackHandler { subModeName = StorySubMode.MAIN.name }
            StoryGalleryPane(
                vm = vm,
                ui = ui,
                book = book,
                packKey = packKey,
                packRev = packRev,
                packManifest = packManifest,
                onImportStoryPackZip = { onImportStoryPackZip(packKey) },
                onBack = { subModeName = StorySubMode.MAIN.name },
            )
            return
        }
        StorySubMode.LETTERS -> {
            BackHandler { subModeName = StorySubMode.MAIN.name }
            StoryLettersPane(vm = vm, ui = ui, onBack = { subModeName = StorySubMode.MAIN.name })
            return
        }
        StorySubMode.MAIN -> Unit
    }

    val story = ui.story
    if (ui.storyError != null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("剧情加载失败：${ui.storyError}", color = MaterialTheme.colorScheme.error)
                Button(onClick = { vm.ensureStoryLoaded(forceRetry = true) }) { Text("重新加载") }
            }
        }
        return
    }
    if (story == null || currentScene == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator()
                Text("正在加载 ${BOOK_LABELS[book] ?: book} 主线剧情…")
            }
        }
        return
    }

    val sceneKey = "$book:${path.joinToString(".")}"
    val backdrops = remember(book, path) { GalgameEngine.chapterBackdrops(book, path) }
    val beatsState by produceState(initialValue = ChapterBeatsState(), sceneKey, currentScene, backdrops, book) {
        val computed = withContext(Dispatchers.Default) {
            GalgameEngine.buildBeats(currentScene, backdrops, book)
        }
        value = ChapterBeatsState(key = sceneKey, beats = computed)
    }
    if (beatsState.key != sceneKey) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0E0C14)))
        return
    }
    val beats = beatsState.beats
    val readKey = "gal:$sceneKey"
    val initialBeat = (ui.state.reads[readKey] ?: 0).coerceIn(0, (beats.size - 1).coerceAtLeast(0))

    // 拆分正文位置（beatIdx）与抉择面板状态（showChoices），绝不跳过每章最后一句
    var beatIdx by remember(readKey) { mutableIntStateOf(initialBeat) }
    var showChoices by remember(readKey) { mutableStateOf(beats.isEmpty()) }
    var onlyUnknown by rememberSaveable { mutableStateOf(true) }
    var hideUi by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var autoPlay by remember(readKey) { mutableStateOf(false) }

    val artStyle = ui.nativePrefs.galArtStyle
    val isAnimeStyle = artStyle != StoryCgCatalog.ART_STYLE_CLASSIC
    val isLive2dStyle = artStyle == StoryCgCatalog.ART_STYLE_LIVE2D
    val isSpeaking by vm.tts.isSpeaking.collectAsState()
    val live2dModels by vm.live2dModels.models.collectAsState()
    val activeLive2dId by vm.live2dModels.activeModelId.collectAsState()
    val hasCubismCore by vm.live2dModels.hasCubismCore.collectAsState()
    val cubismCoreRev by vm.live2dModels.coreRevision.collectAsState()
    val gyroParallaxState = rememberGyroParallax(enabled = isLive2dStyle)
    val showZh = ui.nativePrefs.galShowZh
    val castMode = if (isAnimeStyle) ui.nativePrefs.galAnimeCastMode else ui.nativePrefs.galCastMode
    val pinnedOutfit = ui.nativePrefs.galPinnedOutfit
    val hideSprite = if (isAnimeStyle) ui.nativePrefs.galAnimeHideSprite else ui.nativePrefs.galHideSprite

    fun pauseAutoPlay(stopAudio: Boolean = true) {
        autoPlay = false
        if (stopAudio) vm.stopTts()
    }

    // 切后台、离开页面或切章节时暂停自动连播并立即落盘当前阅读进度（消除 350ms 防抖丢失窗口）
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestBeatIdx by rememberUpdatedState(beatIdx)
    DisposableEffect(lifecycleOwner, readKey, book, path) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                autoPlay = false
                vm.saveStoryBeat(book, path, latestBeatIdx)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.saveStoryBeat(book, path, latestBeatIdx)
        }
    }

    BackHandler(enabled = hideUi || autoPlay || showChoices) {
        when {
            hideUi -> hideUi = false
            autoPlay -> pauseAutoPlay(true)
            showChoices -> showChoices = false
        }
    }

    val beat = beats.getOrElse(beatIdx) {
        GalBeat(0, "旁白", null, "", "", backdrops.first().file, backdrops.first().label, "neutral")
    }
    val isLastBeat = beats.isEmpty() || beatIdx >= beats.lastIndex
    val planKey = "$sceneKey:r$packRev:${isAnimeStyle}"
    val animePlanState by produceState(
        initialValue = AnimePlanState(),
        planKey,
        isAnimeStyle,
        book,
        path,
        beats,
        packManifest,
        packRev,
    ) {
        val computed = if (!isAnimeStyle || beats.isEmpty()) {
            emptyList()
        } else {
            withContext(Dispatchers.Default) {
                StoryCgCatalog.planAnimeArtForChapter(book, path, beats, packManifest, packRev = packRev)
            }
        }
        value = AnimePlanState(key = planKey, plan = computed)
    }
    val planReady = !isAnimeStyle || animePlanState.key == planKey
    val animePlan = if (animePlanState.key == planKey) animePlanState.plan else emptyList()
    val milestoneCg = if (isAnimeStyle && planReady) animePlan.getOrNull(beatIdx) else null
    var lastDecodedPath by remember(packKey, packRev) { mutableStateOf("") }
    var lastDecodedSpritePath by remember(packKey, packRev) { mutableStateOf("") }
    LaunchedEffect(isAnimeStyle, planReady, milestoneCg?.id, milestoneCg?.filePath, lastDecodedPath, path, beat.isCommon) {
        if (isAnimeStyle && planReady && milestoneCg != null && lastDecodedPath == milestoneCg.filePath &&
            StoryCgCatalog.canUnlockCgOnBeat(milestoneCg, path, isCommon = beat.isCommon)
        ) {
            vm.unlockStoryCg(milestoneCg.id)
        }
    }
    // 两套画风彻底独立：
    // - 精致二次元模式（anime）：Layer 1 语义驱动场景底图 / 9:16 剧情事件 CG + Layer 2 透明二次元立绘动态组合；
    // - 经典漫画式模式（classic）：完整保留原版章节场景序列 + 143 套漫画立绘，偏好与二次元完全隔离。
    val activeCg = if (isAnimeStyle && planReady) milestoneCg else null
    val stageArt = remember(activeCg, beat.backdropFile, beat.backdropLabel, beat.classicBackdropFile, beat.classicBackdropLabel, isAnimeStyle) {
        if (!isAnimeStyle) {
            StageArt(path = beat.classicBackdropFile, isCg = false, label = beat.classicBackdropLabel, allowsOverlaySprite = true)
        } else if (activeCg != null) {
            // 高潮全幅事件 CG 演出：强制隐藏透明立绘层，绝不叠人
            StageArt(path = activeCg.filePath, isCg = true, label = activeCg.titleZh, allowsOverlaySprite = false)
        } else {
            StageArt(path = GalgameEngine.animeBackdropFor(beat.backdropFile), isCg = false, label = beat.backdropLabel, allowsOverlaySprite = true)
        }
    }
    var visibleStage by remember(packKey, packRev) { mutableStateOf(stageArt) }
    val spriteFile = remember(book, beat, activeCg, planReady, ui.sprites, castMode, pinnedOutfit, hideSprite, isAnimeStyle) {
        if (hideSprite) null
        else if (isAnimeStyle) {
            if (!planReady) null
            else StoryCgCatalog.resolveAnimeSpritePath(book, beat, activeCg, castMode)
        } else {
            GalgameEngine.resolveSpritePath(book, beat, ui.sprites.catalog, castMode, pinnedOutfit)
        }
    }

    // 透明二次元立绘必须在规划完成、底图已切到场景层且当前立绘实例真实解码成功后才解锁画廊典藏
    val allowSpriteLayer = visibleStage.allowsOverlaySprite && stageArt.allowsOverlaySprite && planReady
    LaunchedEffect(allowSpriteLayer, spriteFile, castMode) {
        if (!allowSpriteLayer || spriteFile == null) {
            lastDecodedSpritePath = ""
        }
    }
    LaunchedEffect(isAnimeStyle, packKey, planReady, allowSpriteLayer, spriteFile, lastDecodedSpritePath, path, castMode, beat.isCommon) {
        if (!isAnimeStyle || !planReady || !allowSpriteLayer || packKey != "cet6" || spriteFile == null || castMode != "auto") return@LaunchedEffect
        if (lastDecodedSpritePath != spriteFile) return@LaunchedEffect
        val targetId = when (spriteFile) {
            "anime_sprites/lena_winter_neutral.webp" -> "char_lena_winter_coat"
            "anime_sprites/lena_winter_smile.webp" -> "char_lena_umbrella_smile"
            else -> null
        } ?: return@LaunchedEffect
        val entry = StoryCgCatalog.bundledCgs.firstOrNull { it.id == targetId } ?: return@LaunchedEffect
        if (StoryCgCatalog.canUnlockCgOnBeat(entry, path, isCommon = beat.isCommon)) {
            vm.unlockStoryCg(entry.id)
        }
    }

    // 预加载后续 3 句的场景/CG/立绘到 Coil 内存缓存，保证切图 0ms 即时淡入不黑闪
    val preloadContext = LocalContext.current
    LaunchedEffect(beatIdx, readKey, packKey, packRev, castMode, pinnedOutfit, hideSprite, animePlan, isAnimeStyle) {
        val loader = Coil.imageLoader(preloadContext)
        val upcomingStage = LinkedHashSet<String>()
        val upcomingSprites = LinkedHashSet<String>()
        for (offset in 1..3) {
            val idx = beatIdx + offset
            if (idx !in beats.indices) break
            val nextBeat = beats[idx]
            val nextCg = if (isAnimeStyle && planReady) animePlan.getOrNull(idx) else null
            upcomingStage.add(
                if (!isAnimeStyle) nextBeat.classicBackdropFile
                else nextCg?.filePath ?: GalgameEngine.animeBackdropFor(nextBeat.backdropFile),
            )
            if (!hideSprite) {
                val nextSprite = if (isAnimeStyle) {
                    if (planReady) StoryCgCatalog.resolveAnimeSpritePath(book, nextBeat, nextCg, castMode) else null
                } else {
                    GalgameEngine.resolveSpritePath(book, nextBeat, ui.sprites.catalog, castMode, pinnedOutfit)
                }
                if (nextSprite != null) upcomingSprites.add(nextSprite)
            }
        }
        for (rel in upcomingStage) {
            loader.enqueue(
                ImageRequest.Builder(preloadContext)
                    .data(vm.resolveStoryArtModel(packKey, rel))
                    .memoryCacheKey("story:$packKey:r$packRev:$rel")
                    .build(),
            )
        }
        for (rel in upcomingSprites) {
            loader.enqueue(
                ImageRequest.Builder(preloadContext)
                    .data(vm.resolveStoryArtModel(packKey, rel))
                    .memoryCacheKey("story:sp:$packKey:r$packRev:$rel")
                    .build(),
            )
        }
    }

    // 防抖保存阅读进度，避免连续翻页频繁写盘
    LaunchedEffect(beatIdx, readKey) {
        delay(350L)
        vm.saveStoryBeat(book, path, beatIdx)
    }

    // 基于 TTS 真实播完事件推进自动连播，确保最后一句也能完整朗读后再进入抉择
    LaunchedEffect(autoPlay, beatIdx, readKey, showChoices) {
        if (!autoPlay || showChoices) return@LaunchedEffect
        if (ui.state.settings.sound && beat.en.isNotBlank()) {
            val finished = vm.speakAndAwait(beat.en)
            if (!finished) {
                autoPlay = false
                return@LaunchedEffect
            }
            if (!autoPlay) return@LaunchedEffect
            delay(550L)
        } else {
            val waitMs = (2200L + beat.en.length * 42L).coerceIn(3000L, 8500L)
            delay(waitMs)
        }
        if (!autoPlay) return@LaunchedEffect
        if (isLastBeat) {
            autoPlay = false
            showChoices = true
        } else {
            beatIdx = (beatIdx + 1).coerceAtMost(beats.lastIndex)
        }
    }

    val savedBoxOpacity = ui.nativePrefs.galBoxOpacity.takeIf { it.isFinite() }?.coerceIn(0.15f, 0.90f) ?: 0.56f
    var liveBoxOpacity by remember(savedBoxOpacity) { mutableFloatStateOf(savedBoxOpacity) }
    val proseShadow = remember {
        Shadow(color = Color(0xD8000000), offset = Offset(0f, 1.5f), blurRadius = 4.5f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0C14))
            .clickable {
                if (hideUi) {
                    hideUi = false
                } else if (!showChoices) {
                    pauseAutoPlay(false)
                    if (isLastBeat) showChoices = true
                    else beatIdx = (beatIdx + 1).coerceAtMost(beats.lastIndex)
                }
            },
    ) {
        // 1. 全幅场景背景 / 9:16 竖屏剧情 CG（Live2D Pro 附带 2.5D 陀螺仪景深视差与场景智能天气粒子；状态在绘制阶段读取，零整页重组）
        val bgParallaxMod = if (isLive2dStyle && !stageArt.isCg) {
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = gyroParallaxState.value
                    scaleX = 1.06f
                    scaleY = 1.06f
                    translationX = -p.x * 26f
                    translationY = -p.y * 16f
                }
        } else {
            Modifier.fillMaxSize()
        }
        ZeroFlickerStoryStage(
            target = stageArt,
            fallbackBackdropPath = if (isAnimeStyle) GalgameEngine.animeBackdropFor(beat.backdropFile) else beat.classicBackdropFile,
            packKey = packKey,
            packRev = packRev,
            vm = vm,
            onDecodedPath = { decoded -> lastDecodedPath = decoded },
            onVisibleStageChanged = { v -> visibleStage = v },
            modifier = bgParallaxMod,
        )
        val storyWeatherKind = remember(isLive2dStyle, visibleStage.isCg, stageArt.isCg, stageArt.path) {
            if (isLive2dStyle && !visibleStage.isCg && !stageArt.isCg) {
                Live2dSceneClassifier.classifyWeather(stageArt.path)
            } else {
                Live2dWeatherKind.NONE
            }
        }
        if (storyWeatherKind != Live2dWeatherKind.NONE) {
            Live2dWeatherOverlay(
                kind = storyWeatherKind,
                parallaxState = gyroParallaxState,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0x6E0C0A12),
                            Color(0x0A0C0A12),
                            Color(0x280C0A12),
                            Color(0x880A0910),
                        ),
                    ),
                ),
        )

        // 2. 人物立绘（严格以底层实际可见帧 visibleStage 与目标帧双确认允许叠人，正反向切图均 0ms 零叠人）
        val configuredMoc3 = remember(isLive2dStyle, activeLive2dId, live2dModels, hasCubismCore) {
            if (!isLive2dStyle || !hasCubismCore || activeLive2dId == null) null
            else live2dModels.firstOrNull { it.id == activeLive2dId }
        }
        val activeMoc3 = remember(isLive2dStyle, activeLive2dId, live2dModels, hasCubismCore, beat.speakerName, castMode) {
            if (!isLive2dStyle) null
            else vm.live2dModels.activeModelForSpeaker(beat.speakerName, castMode)
        }
        val configuredMoc3Key = configuredMoc3?.let { "${it.id}:$cubismCoreRev" }
        var moc3FallbackKey by remember(configuredMoc3?.id, cubismCoreRev) { mutableStateOf<String?>(null) }
        var moc3ReadyKey by remember(isLive2dStyle, configuredMoc3?.id, cubismCoreRev) { mutableStateOf<String?>(null) }
        val keepCubismMounted = isLive2dStyle && configuredMoc3 != null && moc3FallbackKey != configuredMoc3Key
        val showCubismNow = allowSpriteLayer && keepCubismMounted && activeMoc3?.id == configuredMoc3?.id
        val cubismReadyNow = showCubismNow && moc3ReadyKey == configuredMoc3Key

        val standeeModifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = if (hideUi) 0.dp else if (isAnimeStyle) 166.dp else 168.dp)
            .fillMaxHeight(if (hideUi) 0.80f else if (isAnimeStyle) 0.66f else 0.58f)
            .fillMaxWidth(0.88f)

        if (allowSpriteLayer) {
            if (isLive2dStyle && spriteFile != null && !cubismReadyNow) {
                val meshModelData = remember(packKey, packRev, spriteFile) {
                    vm.resolveStoryArtModel(packKey, spriteFile)
                }
                Live2dMeshStandee(
                    modelData = meshModelData,
                    cacheKey = "story:sp:$packKey:r$packRev:$spriteFile",
                    mood = beat.mood,
                    isSpeaking = isSpeaking,
                    parallaxState = gyroParallaxState,
                    onDecoded = { ok ->
                        if (ok && allowSpriteLayer) lastDecodedSpritePath = spriteFile
                        else if (!ok && lastDecodedSpritePath == spriteFile) lastDecodedSpritePath = ""
                    },
                    modifier = standeeModifier,
                    spriteRelPath = spriteFile,
                    speechMouthLevelFlow = vm.tts.speechMouthLevel,
                    weatherKind = storyWeatherKind,
                    beatKey = "$book:${path.joinToString("-")}:$beatIdx",
                    beatText = beat.en,
                )
            } else if (!isLive2dStyle) {
                key(isAnimeStyle) {
                    Crossfade(
                        targetState = spriteFile,
                        animationSpec = tween(durationMillis = 220),
                        label = "gal_sprite",
                        modifier = standeeModifier,
                    ) { currentSprite ->
                        if (currentSprite != null) {
                            val spriteCtx = LocalContext.current
                            val spriteReq = remember(packKey, packRev, currentSprite) {
                                ImageRequest.Builder(spriteCtx)
                                    .data(vm.resolveStoryArtModel(packKey, currentSprite))
                                    .memoryCacheKey("story:sp:$packKey:r$packRev:$currentSprite")
                                    .crossfade(false)
                                    .build()
                            }
                            val spritePainter = rememberAsyncImagePainter(model = spriteReq)
                            val expectedSpriteKey = spriteReq.memoryCacheKey
                            val spriteSuccess = (spritePainter.state as? AsyncImagePainter.State.Success)
                                ?.let { expectedSpriteKey != null && it.result.request.memoryCacheKey == expectedSpriteKey } == true
                            val spriteError = (spritePainter.state as? AsyncImagePainter.State.Error)
                                ?.let { expectedSpriteKey != null && it.result.request.memoryCacheKey == expectedSpriteKey } == true
                            LaunchedEffect(currentSprite, spriteFile, spriteSuccess, spriteError, spritePainter.state, allowSpriteLayer) {
                                if (currentSprite != spriteFile) return@LaunchedEffect
                                if (allowSpriteLayer && spriteSuccess) {
                                    lastDecodedSpritePath = currentSprite
                                } else if (spritePainter.state is AsyncImagePainter.State.Loading || spriteError) {
                                    if (lastDecodedSpritePath == currentSprite) lastDecodedSpritePath = ""
                                }
                            }
                            Image(
                                painter = spritePainter,
                                contentDescription = beat.speaker,
                                contentScale = ContentScale.Fit,
                                alignment = Alignment.BottomCenter,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
        // Cubism .moc3 WebView 保活挂载：角色轮换或 CG 切场仅 pause/hide，杜绝 WebGL 上下文反复销毁重建
        if (keepCubismMounted && configuredMoc3 != null) {
            key(configuredMoc3.id, cubismCoreRev) {
                Live2dCubismWebViewHost(
                    manager = vm.live2dModels,
                    entry = configuredMoc3,
                    coreRev = cubismCoreRev,
                    mood = beat.mood,
                    isSpeaking = isSpeaking,
                    parallaxState = gyroParallaxState,
                    visible = showCubismNow,
                    onReady = { moc3ReadyKey = configuredMoc3Key },
                    onFallbackToMesh = {
                        moc3ReadyKey = null
                        moc3FallbackKey = configuredMoc3Key
                    },
                    modifier = standeeModifier,
                )
            }
        }

        if (!hideUi) {
            // 3. 顶部悬浮 HUD（左侧恒定宽度章节标签 + 中间可横滑工具胶囊 + 右侧常驻锁定「菜单」，绝不因拍数推进挤压变形）
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .consumeClicks()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xAA100E18),
                    modifier = Modifier.clickable {
                        pauseAutoPlay(true)
                        showMenu = true
                    },
                ) {
                    Text(
                        text = "第 ${path.size + 1} 章",
                        color = Color(0xFFF6F2EB),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HudPill(StoryCgCatalog.artStyleShortLabel(artStyle), isAnimeStyle) {
                        val next = StoryCgCatalog.nextArtStyle(artStyle)
                        vm.updateNativePrefs { it.copy(galArtStyle = next) }
                        vm.showToast("已切换为：${StoryCgCatalog.artStyleDisplayName(next)}")
                    }
                    HudPill("中译", showZh) { vm.updateNativePrefs { it.copy(galShowZh = !it.galShowZh) } }
                    HudPill("CG", false) {
                        pauseAutoPlay(true)
                        subModeName = StorySubMode.GALLERY.name
                    }
                    HudPill("赏图", false) {
                        pauseAutoPlay(true)
                        hideUi = true
                    }
                }

                HudPill("菜单", false) {
                    pauseAutoPlay(true)
                    showMenu = true
                }
            }

            // 4. 分支抉择 / 结局浮层（仅在读完最后一句并显式推进后展示）
            if (showChoices) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xEB161420),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 56.dp)
                        .fillMaxWidth()
                        .consumeClicks(),
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (currentScene.choices.isNotEmpty()) "第 ${path.size + 1} 章 · 做出抉择" else "结局达成",
                            color = Color(0xFFF2B4C3),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = "${currentScene.titleEn}\n${currentScene.titleZh}",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif),
                            fontWeight = FontWeight.Bold,
                        )
                        if (currentScene.choices.isNotEmpty()) {
                            currentScene.choices.forEachIndexed { idx, choice ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0x33FFFFFF),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            pauseAutoPlay(true)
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
                            val distinctEndings = routeSave.completed.mapNotNull { it.lastOrNull() }.distinct().size
                            Text(
                                text = "已完成路线 ${routeSave.completed.size} / 24 · 已解锁结局类型 $distinctEndings / 3",
                                color = Color(0xCCF6F2EB),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(onClick = {
                                    pauseAutoPlay(true)
                                    vm.rewindStory(book, emptyList())
                                }) {
                                    Text("开启新路线")
                                }
                                OutlinedButton(onClick = {
                                    pauseAutoPlay(true)
                                    subModeName = StorySubMode.JOURNAL.name
                                }) {
                                    Text("练本章词汇", color = Color.White)
                                }
                            }
                        }
                        if (beats.isNotEmpty()) {
                            TextButton(onClick = { showChoices = false }) {
                                Text("回看最后一句 / 查生词", color = Color(0xFFF2B4C3))
                            }
                        }
                    }
                }
            }

            // 3b. 第 1 拍轻盈章节浮条（置于顶部 HUD 下方，不叠压在底部对话框上挤占角色画面）
            if (!showChoices && beats.isNotEmpty() && beatIdx == 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF100E18).copy(alpha = (liveBoxOpacity * 0.92f).coerceIn(0.24f, 0.72f)),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(top = 56.dp, start = 10.dp, end = 10.dp)
                        .consumeClicks(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                        Text(
                            text = "第 ${path.size + 1} 章 · ${currentScene.titleEn}",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = FontFamily.Serif,
                                shadow = proseShadow,
                            ),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = currentScene.titleZh,
                            color = Color(0xDDF6F2EB),
                            style = MaterialTheme.typography.labelSmall.copy(shadow = proseShadow),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // 5. 贴底可调透明磨砂对话框（默认 56% 轻盈通透，附柔和文字阴影防亮底发虚）
            if (!showChoices && beats.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF12101A).copy(alpha = liveBoxOpacity),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .consumeClicks(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0x33FFFFFF)) {
                                        Text(
                                            text = beat.speaker,
                                            color = Color(0xFFF6F2EB),
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                    Text(
                                        text = if (activeCg != null) "CG · ${activeCg.titleZh}" else beat.backdropLabel,
                                        color = Color(0xB3F2B4C3),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (ui.state.settings.sound) {
                                        HudPill("朗读", false) {
                                            pauseAutoPlay(false)
                                            vm.speak(beat.en)
                                        }
                                    }
                                    HudPill(if (autoPlay) "停止" else "自动", autoPlay) {
                                        if (autoPlay) pauseAutoPlay(true) else autoPlay = true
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
                                                        pauseAutoPlay(true)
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

                            val mainProseScroll = rememberScrollState()
                            LaunchedEffect(beatIdx, readKey) {
                                mainProseScroll.scrollTo(0)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 192.dp)
                                    .verticalScroll(mainProseScroll),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Text(
                                    text = annotated,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = FontFamily.Serif,
                                        lineHeight = 23.sp,
                                        color = Color.White,
                                        shadow = proseShadow,
                                    ),
                                )
                                if (showZh && beat.zh.isNotBlank()) {
                                    HorizontalDivider(color = Color(0x22FFFFFF))
                                    Text(
                                        text = beat.zh,
                                        color = Color(0xE0F6F2EB),
                                        style = MaterialTheme.typography.bodyMedium.copy(shadow = proseShadow),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    enabled = beatIdx > 0,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    onClick = {
                                        pauseAutoPlay(true)
                                        beatIdx = (beatIdx - 1).coerceAtLeast(0)
                                    },
                                ) {
                                    Text(
                                        text = "上一句",
                                        color = if (beatIdx > 0) Color(0xDDF6F2EB) else Color(0x4DF6F2EB),
                                        style = MaterialTheme.typography.labelLarge.copy(shadow = proseShadow),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }

                                if (!isLastBeat) {
                                    TextButton(
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        onClick = {
                                            pauseAutoPlay(true)
                                            beatIdx = beats.lastIndex
                                            showChoices = true
                                        },
                                    ) {
                                        Text(
                                            text = if (currentScene.choices.isNotEmpty()) "跳至抉择" else "查看结局",
                                            color = Color(0xFFFFC8D6),
                                            style = MaterialTheme.typography.labelLarge.copy(shadow = proseShadow),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }

                                Button(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 34.dp),
                                    onClick = {
                                        pauseAutoPlay(true)
                                        if (isLastBeat) showChoices = true
                                        else beatIdx = (beatIdx + 1).coerceAtMost(beats.lastIndex)
                                    },
                                ) {
                                    Text(
                                        text = when {
                                            !isLastBeat -> "下一句"
                                            currentScene.choices.isNotEmpty() -> "去抉择"
                                            else -> "查看结局"
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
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
                    .navigationBarsPadding()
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
                                    showChoices = false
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
                                if (showZh && b.zh.isNotBlank()) {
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
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("${story.title.getOrElse(1) { "主线剧情" }} · ${BOOK_LABELS[book] ?: book}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val distinctEndings = routeSave.completed.mapNotNull { it.lastOrNull() }.distinct().size
                Text("已完成 ${routeSave.completed.size} / 24 条路线 · 已解锁 $distinctEndings / 3 种结局 · 全部路线 100% 覆盖本册词书。", color = MaterialTheme.colorScheme.onSurfaceVariant)

                Text("画面风格（三档独立画风：漫画 / 二次元 / Live2D Pro）", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = artStyle == StoryCgCatalog.ART_STYLE_CLASSIC,
                        onClick = { vm.updateNativePrefs { it.copy(galArtStyle = StoryCgCatalog.ART_STYLE_CLASSIC) } },
                        label = { Text("兜底漫画版") },
                    )
                    FilterChip(
                        selected = artStyle == StoryCgCatalog.ART_STYLE_ANIME,
                        onClick = { vm.updateNativePrefs { it.copy(galArtStyle = StoryCgCatalog.ART_STYLE_ANIME) } },
                        label = { Text("二次元升级版") },
                    )
                    FilterChip(
                        selected = isLive2dStyle,
                        onClick = { vm.updateNativePrefs { it.copy(galArtStyle = StoryCgCatalog.ART_STYLE_LIVE2D) } },
                        label = { Text("Live2D Pro 版") },
                    )
                }
                Text(
                    text = when (artStyle) {
                        StoryCgCatalog.ART_STYLE_LIVE2D ->
                            "当前为 Live2D Pro 双核模式：内置全 16 位角色 2.5D 多层骨骼立绘（独立头/身/后发景深 + 9×9 质检眼球追踪 + 手绘眨眼与真实 TTS 口型 + 摸头互动与场景环境光）；同时支持导入官方 Live2D Cubism .moc3 模型。"
                        StoryCgCatalog.ART_STYLE_ANIME ->
                            "当前为二次元升级版：28 张纯无人物高清二次元底图 + 16 张零白边透明立绘分层组合，仅在每章真正高潮短暂切入 1–2 张全幅事件 CG。"
                        else ->
                            "当前为兜底漫画版：完整保留原版场景底图与 143 种漫画角色立绘换装，极低耗运行。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text(
                    text = "台词框底色不透明度：${(liveBoxOpacity * 100f).roundToInt()}%（越低越通透不挡图）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Slider(
                    value = liveBoxOpacity,
                    onValueChange = { v ->
                        liveBoxOpacity = v.takeIf { it.isFinite() }?.coerceIn(0.15f, 0.90f) ?: 0.56f
                    },
                    onValueChangeFinished = {
                        val committed = liveBoxOpacity.coerceIn(0.15f, 0.90f)
                        vm.updateNativePrefs { it.copy(galBoxOpacity = committed) }
                    },
                    valueRange = 0.15f..0.90f,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        "通透 30%" to 0.30f,
                        "适中 56%" to 0.56f,
                        "深底 80%" to 0.80f,
                    ).forEach { (label, preset) ->
                        FilterChip(
                            selected = kotlin.math.abs(liveBoxOpacity - preset) < 0.04f,
                            onClick = {
                                liveBoxOpacity = preset
                                vm.updateNativePrefs { it.copy(galBoxOpacity = preset) }
                            },
                            label = { Text(label) },
                        )
                    }
                }

                if (isLive2dStyle) {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Live2D Pro 双核模型管理（支持官方 .moc3）",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "核 A（多层骨骼 + 弹簧阻尼物理引擎）：已启用\n" +
                                    "核 B（官方 Cubism Core）：${if (hasCubismCore) "已安装" else "未导入（可选，导入 live2dcubismcore.min.js 解锁 .moc3）"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                FilledTonalButton(onClick = { onImportLive2dModelZip() }) {
                                    Text("导入 .moc3 模型 (.zip)")
                                }
                                OutlinedButton(onClick = { onImportLive2dCoreJs() }) {
                                    Text(if (hasCubismCore) "更新 Cubism Core" else "导入 Cubism Core (.js)")
                                }
                            }
                            if (live2dModels.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    FilterChip(
                                        selected = activeLive2dId == null,
                                        onClick = { vm.selectLive2dModel(null) },
                                        label = { Text("使用内置多层 Live2D 引擎") },
                                    )
                                    live2dModels.forEach { m ->
                                        FilterChip(
                                            selected = activeLive2dId == m.id,
                                            onClick = { vm.selectLive2dModel(m.id) },
                                            label = { Text(m.name) },
                                        )
                                    }
                                }
                                val selectedModel = live2dModels.firstOrNull { it.id == activeLive2dId }
                                if (selectedModel != null) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        FilterChip(
                                            selected = selectedModel.targetRole == "lena",
                                            onClick = { vm.setLive2dModelRole(selectedModel.id, "lena") },
                                            label = { Text("仅接管 Lena（其他角色用核A）") },
                                        )
                                        FilterChip(
                                            selected = selectedModel.targetRole == "all",
                                            onClick = { vm.setLive2dModelRole(selectedModel.id, "all") },
                                            label = { Text("全局角色") },
                                        )
                                        TextButton(onClick = { vm.deleteLive2dModel(selectedModel.id) }) {
                                            Text("删除该模型", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Text("剧情功能与收藏", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            showMenu = false
                            subModeName = StorySubMode.GALLERY.name
                        },
                    ) { Text("CG画廊与图包") }
                    FilledTonalButton(
                        onClick = {
                            showMenu = false
                            subModeName = StorySubMode.JOURNAL.name
                        },
                    ) { Text("剧情任务与拼写") }
                    FilledTonalButton(
                        onClick = {
                            showMenu = false
                            subModeName = StorySubMode.LETTERS.name
                        },
                    ) { Text("雨夜来信番外") }
                    OutlinedButton(
                        onClick = {
                            showMenu = false
                            showLog = true
                        },
                    ) { Text("对话记录") }
                    FilterChip(
                        selected = onlyUnknown,
                        onClick = { onlyUnknown = !onlyUnknown },
                        label = { Text("仅高亮生词") },
                    )
                }

                Text(
                    text = if (isAnimeStyle) "角色出场与立绘（透明二次元立绘层）" else "角色出场与立绘（经典漫画式专属）",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = castMode == "auto",
                        onClick = {
                            vm.updateNativePrefs {
                                if (isAnimeStyle) it.copy(galAnimeCastMode = "auto")
                                else it.copy(galCastMode = "auto")
                            }
                        },
                        label = { Text("群像自动切换") },
                    )
                    FilterChip(
                        selected = castMode == "lena",
                        onClick = {
                            vm.updateNativePrefs {
                                if (isAnimeStyle) it.copy(galAnimeCastMode = "lena")
                                else it.copy(galCastMode = "lena")
                            }
                        },
                        label = { Text("始终由 Lena 伴读") },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "隐藏人物立绘（纯看场景与双语文本）",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Switch(
                        checked = hideSprite,
                        onCheckedChange = { v ->
                            vm.updateNativePrefs {
                                if (isAnimeStyle) it.copy(galAnimeHideSprite = v)
                                else it.copy(galHideSprite = v)
                            }
                        },
                    )
                }

                if (!isAnimeStyle) {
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
                }

                if (routeSave.forks.isNotEmpty()) {
                    Text("已解锁支线分叉回档点", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        routeSave.forks.forEach { fork ->
                            OutlinedButton(
                                onClick = {
                                    showMenu = false
                                    showChoices = false
                                    pauseAutoPlay(true)
                                    vm.rewindStory(book, fork)
                                    if (fork == path) beatIdx = 0
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text("第 ${fork.size + 1} 章分叉（${fork.joinToString("-")}）", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        showMenu = false
                        showChoices = false
                        pauseAutoPlay(true)
                        vm.rewindStory(book, emptyList())
                        if (path.isEmpty()) beatIdx = 0
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("从第一章重读") }
            }
        }
    }
}

/** 剧情任务中心 + 语境拼写任务簿：展示多维剧情目标进度与当前章节挖空练习。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StoryJournalPane(
    vm: LenaViewModel,
    ui: LenaUiState,
    chapterScene: ResolvedScene?,
    packManifest: StoryPackManifest?,
    onOpenGallery: () -> Unit,
    onBack: () -> Unit,
) {
    val book = ui.state.settings.book
    val routeSave = ui.campaign.books[book] ?: BookRouteSave()
    val allBookCgs = remember(book, packManifest) { StoryCgCatalog.cgsForBook(book, packManifest) }
    val quests = remember(book, routeSave, ui.campaign.journal, ui.nativePrefs.unlockedCgs, allBookCgs) {
        StoryCgCatalog.evaluateBookQuests(book, routeSave, ui.campaign.journal, ui.nativePrefs.unlockedCgs, allBookCgs)
    }
    var qSeed by remember { mutableIntStateOf(0) }
    var input by remember(qSeed) { mutableStateOf("") }
    var checked by remember(qSeed) { mutableStateOf<Boolean?>(null) }

    val chapterWords = remember(chapterScene, ui.targets, ui.forms, ui.lookup) {
        if (chapterScene == null) emptySet()
        else chapterScene.text.flatMap { (en, _) ->
            WordDetailsHelper.annotateText(en, ui.forms, ui.lookup, ui.targets)
                .filter { it.isTarget && it.lemma != null }
                .map { it.lemma!! }
        }.toSet()
    }

    val targetItem = remember(qSeed, ui.words, ui.sentences, chapterWords) {
        val byLow = ui.words.associateBy { it.w.lowercase() }
        val prioritized = buildList {
            // 1. 优先本章未掌握目标词
            val inChapter = chapterWords.mapNotNull { byLow[it.lowercase()] }
                .filter { SrsEngine.stageOf(ui.state.words[it.w]) != WordStage.MASTERED }
                .shuffled()
            addAll(inChapter)
            // 2. 其次到期与错词
            addAll(vm.dueWords().shuffled())
            // 3. 兜底全册词书
            addAll(ui.words.shuffled())
        }.distinctBy { it.w }

        prioritized.firstNotNullOfOrNull { w ->
            val key = WordDetailsHelper.resolveEntryKey(ui.sentences, w.w)
            val pair = key?.let { ui.sentences[it]?.firstOrNull() }
            if (pair != null && pair.size >= 2) {
                val re = Regex("(?<![A-Za-z])${Regex.escape(w.w)}(?![A-Za-z])", RegexOption.IGNORE_CASE)
                if (re.containsMatchIn(pair[0])) {
                    val fromChapter = chapterWords.any { it.equals(w.w, ignoreCase = true) }
                    QuadItem(w, pair[0].replace(re, "______"), pair[1], fromChapter)
                } else null
            } else null
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            title = {
                Text(
                    text = "语境任务簿 · 拼写巩固",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            actions = {
                TextButton(onClick = onBack) { Text("返回剧情") }
            },
        )
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val completedQuests = quests.count { it.done }
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("剧情任务进度（$completedQuests / ${quests.size}）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("推进章节、探索支线、收集 CG 与完成语境拼写均可点亮任务。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = onOpenGallery) { Text("CG画廊") }
                    }
                    quests.forEach { q ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "[${q.category}] ${q.title}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (q.done) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = if (q.done) "已完成" else "${q.current}/${q.target}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (q.done) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(q.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LinearProgressIndicator(progress = { q.progress }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            val totalJournalAttempts = remember(ui.campaign.journal) {
                ui.campaign.journal.sumOf { row -> row.getOrNull(1)?.intOrNull ?: 0 }
            }
            Text(
                text = "累计已完成 $totalJournalAttempts 次语境拼写（涉及 ${ui.campaign.journal.size} 个词）· 本章共覆盖 ${chapterWords.size} 个本册词。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (targetItem == null) {
                Text("当前词书暂未匹配到可挖空的例句。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val word = targetItem.word
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (targetItem.fromChapter) {
                            Text("来自当前剧情章节", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(targetItem.maskedEn, style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif))
                        Text(targetItem.clueZh, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Button(
                                    enabled = input.isNotBlank(),
                                    onClick = {
                                        checked = vm.submitJournalAnswer(word.w, input)
                                        vm.speak(word.w)
                                    },
                                ) { Text("提交判分") }
                                OutlinedButton(onClick = {
                                    if (!ui.state.settings.sound) {
                                        vm.showToast("已关闭朗读音效，可在设置开启")
                                    } else {
                                        vm.speak(word.w)
                                    }
                                }) { Text("听读音提示") }
                            }
                        } else {
                            Text(
                                text = if (checked == true) "拼写完全正确：${word.w}" else "正确拼写是「${word.w}」，已记入错词复习。",
                                fontWeight = FontWeight.SemiBold,
                                color = if (checked == true) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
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

private data class QuadItem(
    val word: Word,
    val maskedEn: String,
    val clueZh: String,
    val fromChapter: Boolean,
)

/** 番外篇：雨夜来信（进度与已收集结局持久化至 state.story，支持双画风与立即落盘）。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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

    val isAnimeStyle = ui.nativePrefs.galArtStyle != StoryCgCatalog.ART_STYLE_CLASSIC
    val allChoiceTargets = remember(letters) {
        letters.scenes.values.flatMap { it.choices }.mapTo(HashSet()) { it.to }
    }
    val initialSnapshot = remember {
        val savedStoryObj = ui.state.story as? JsonObject
        val savedScene = runCatching {
            (savedStoryObj?.get("scene") ?: savedStoryObj?.get("sceneId"))
                ?.let { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        }.getOrNull()?.takeIf { letters.scenes.containsKey(it) } ?: letters.start
        val maxIdx = (letters.scenes[savedScene]?.lines?.lastIndex ?: 0).coerceAtLeast(0)
        val savedLine = (runCatching {
            (savedStoryObj?.get("page") ?: savedStoryObj?.get("lineIdx"))?.jsonPrimitive?.intOrNull
        }.getOrNull() ?: 0).coerceIn(0, maxIdx)
        val savedDecisions = runCatching {
            val rawDecisions = savedStoryObj?.get("decisions") as? JsonArray
            if (rawDecisions != null) {
                rawDecisions.mapNotNull { el ->
                    (el as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it in allChoiceTargets }
                }.take(32)
            } else {
                // 兼容旧版 Android { visited } 字段平滑迁移为 Web 规范 decisions 列表
                (savedStoryObj?.get("visited") as? JsonArray)?.mapNotNull { el ->
                    (el as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it in allChoiceTargets }
                }?.distinct()?.take(32).orEmpty()
            }
        }.getOrNull().orEmpty()
        val savedEndings = runCatching {
            (savedStoryObj?.get("endings") as? JsonArray)?.mapNotNull { el ->
                (el as? JsonPrimitive)?.takeIf { it.isString }?.content
            }?.toSet()
        }.getOrNull().orEmpty().filter { it in letters.endings }.toSet()
        Triple(savedScene to savedLine, savedDecisions, savedEndings)
    }

    var sceneId by remember { mutableStateOf(initialSnapshot.first.first) }
    var lineIdx by remember { mutableIntStateOf(initialSnapshot.first.second) }
    var decisions by remember { mutableStateOf(initialSnapshot.second) }
    var endings by remember { mutableStateOf(initialSnapshot.third) }
    var glossaryTip by remember(sceneId, lineIdx) { mutableStateOf<Pair<String, List<String>>?>(null) }

    fun flushLettersProgress() {
        vm.saveStoryLettersProgress(sceneId, lineIdx, decisions, endings)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                vm.stopTts()
                vm.saveStoryLettersProgress(sceneId, lineIdx, decisions, endings)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.stopTts()
            vm.saveStoryLettersProgress(sceneId, lineIdx, decisions, endings)
        }
    }

    LaunchedEffect(sceneId, lineIdx, decisions, endings) {
        delay(250L)
        vm.saveStoryLettersProgress(sceneId, lineIdx, decisions, endings)
    }

    val scene = letters.scenes[sceneId] ?: letters.scenes[letters.start]
    if (scene == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("雨夜来信场景数据异常")
                OutlinedButton(onClick = onBack) { Text("返回主线") }
            }
        }
        return
    }
    val safeLineIdx = lineIdx.coerceIn(0, (scene.lines.lastIndex).coerceAtLeast(0))
    val line = scene.lines.getOrNull(safeLineIdx) ?: emptyList()
    val speaker = line.getOrNull(0).orEmpty().ifBlank { "旁白" }
    val rawText = line.getOrNull(1).orEmpty()
    val plainText = remember(rawText) { rawText.replace(Regex("\\[([A-Za-z]+)]"), "$1") }
    val effectiveMood = remember(scene.lines, safeLineIdx) { resolveStoryLettersMood(scene.lines, safeLineIdx) }
    val isLastLine = safeLineIdx >= scene.lines.lastIndex
    val isEpilogueLater = scene.chapter == 4 && effectiveMood == null
    val locationLabel = if (isEpilogueLater) "后来" else scene.location
    val hasTerminalCard = isLastLine && (scene.choices.isNotEmpty() || scene.ending != null)

    LaunchedEffect(sceneId, isLastLine, scene.ending) {
        val endingId = scene.ending
        if (isLastLine && endingId != null && endingId !in endings) {
            val nextEndings = endings + endingId
            endings = nextEndings
            vm.saveStoryLettersProgress(sceneId, safeLineIdx, decisions, nextEndings)
        }
    }

    val lettersArtStyle = ui.nativePrefs.galArtStyle
    val isLive2dStyle = lettersArtStyle == StoryCgCatalog.ART_STYLE_LIVE2D
    val isLettersSpeaking by vm.tts.isSpeaking.collectAsState()
    var lettersMouthPulse by remember(sceneId, safeLineIdx) { mutableStateOf(false) }
    LaunchedEffect(sceneId, safeLineIdx, speaker, isLive2dStyle, effectiveMood) {
        if (isLive2dStyle && speaker == "Lena" && effectiveMood != null) {
            lettersMouthPulse = true
            val pulseMs = (plainText.length * 65L).coerceIn(900L, 3200L)
            kotlinx.coroutines.delay(pulseMs)
            lettersMouthPulse = false
        } else {
            lettersMouthPulse = false
        }
    }
    val lettersEffectiveSpeaking = isLettersSpeaking || lettersMouthPulse
    val lettersParallaxState = rememberGyroParallax(enabled = isLive2dStyle)
    val lettersLive2dModels by vm.live2dModels.models.collectAsState()
    val lettersActiveLive2dId by vm.live2dModels.activeModelId.collectAsState()
    val lettersHasCubismCore by vm.live2dModels.hasCubismCore.collectAsState()
    val lettersCoreRev by vm.live2dModels.coreRevision.collectAsState()
    val lettersActiveMoc3 = remember(isLive2dStyle, lettersActiveLive2dId, lettersLive2dModels, lettersHasCubismCore) {
        if (!isLive2dStyle) null
        else vm.live2dModels.activeModelForSpeaker("Lena", "lena")
    }
    var lettersMoc3FallbackKey by remember(lettersActiveMoc3?.id, lettersCoreRev) { mutableStateOf<String?>(null) }
    val lettersMoc3Key = lettersActiveMoc3?.let { "${it.id}:$lettersCoreRev" }
    val baseBgFile = if (isAnimeStyle) {
        if (scene.backdrop == "day") "bg_letters_entry_day.webp" else "bg_letters_entry_night.webp"
    } else {
        if (scene.backdrop == "day") "day.webp" else "night.webp"
    }
    val bgFile = if (isAnimeStyle && isEpilogueLater) {
        when (scene.ending ?: sceneId) {
            "archive" -> GalgameEngine.animeBackdropFor("shopfront.webp")
            "return" -> "bg_home_kitchen_warm.webp"
            "exchange" -> GalgameEngine.animeBackdropFor("rainy-street.webp")
            else -> baseBgFile
        }
    } else {
        baseBgFile
    }
    val spriteFile = remember(effectiveMood, isAnimeStyle) {
        if (effectiveMood == null) null
        else if (isAnimeStyle) {
            when (effectiveMood) {
                "smile" -> "anime_sprites/lena_winter_smile.webp"
                "down" -> "anime_sprites/lena_winter_sad.webp"
                "think" -> "anime_sprites/lena_winter_think.webp"
                else -> "anime_sprites/lena_winter_neutral.webp"
            }
        } else {
            when (effectiveMood) {
                "smile" -> "lena-smile.webp"
                "down" -> "lena-down.webp"
                else -> "lena-calm.webp"
            }
        }
    }

    fun advanceLetters() {
        vm.stopTts()
        if (!isLastLine) {
            lineIdx = (safeLineIdx + 1).coerceAtMost(scene.lines.lastIndex)
        } else if (scene.next != null) {
            val nextId = scene.next
            sceneId = nextId
            lineIdx = 0
            glossaryTip = null
            flushLettersProgress()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0C14))
            .clickable {
                if (!hasTerminalCard) {
                    advanceLetters()
                }
            },
    ) {
        AsyncImage(
            model = "file:///android_asset/art/story/$bgFile",
            contentDescription = locationLabel,
            contentScale = ContentScale.Crop,
            modifier = if (isLive2dStyle) {
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = lettersParallaxState.value
                        scaleX = 1.06f
                        scaleY = 1.06f
                        translationX = -p.x * 26f
                        translationY = -p.y * 16f
                    }
            } else {
                Modifier.fillMaxSize()
            },
        )
        val lettersWeatherKind = remember(isLive2dStyle, bgFile) {
            if (isLive2dStyle) Live2dSceneClassifier.classifyWeather(bgFile) else Live2dWeatherKind.NONE
        }
        if (lettersWeatherKind != Live2dWeatherKind.NONE) {
            Live2dWeatherOverlay(
                kind = lettersWeatherKind,
                parallaxState = lettersParallaxState,
                modifier = Modifier.fillMaxSize(),
            )
        }
        val lettersBoxOpacity = ui.nativePrefs.galBoxOpacity.takeIf { it.isFinite() }?.coerceIn(0.15f, 0.90f) ?: 0.56f
        val lettersShadow = remember {
            Shadow(color = Color(0xD8000000), offset = Offset(0f, 1.5f), blurRadius = 4.5f)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0x6E0C0A12), Color(0x140C0A12), Color(0x8A0A0910)))),
        )

        val lettersStandeeMod = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = if (isAnimeStyle) 166.dp else 172.dp)
            .fillMaxHeight(if (isAnimeStyle) 0.65f else 0.57f)
            .fillMaxWidth(0.84f)
        var lettersMoc3ReadyKey by remember(isLive2dStyle, lettersActiveMoc3?.id, lettersCoreRev) { mutableStateOf<String?>(null) }
        val lettersKeepCubism = isLive2dStyle && lettersActiveMoc3 != null && lettersMoc3FallbackKey != lettersMoc3Key
        val lettersShowCubism = spriteFile != null && lettersKeepCubism
        val lettersCubismReadyNow = lettersShowCubism && lettersMoc3ReadyKey == lettersMoc3Key
        if (spriteFile != null) {
            if (isLive2dStyle && !lettersCubismReadyNow) {
                Live2dMeshStandee(
                    modelData = "file:///android_asset/art/story/$spriteFile",
                    cacheKey = "letters:$spriteFile",
                    mood = effectiveMood ?: "neutral",
                    isSpeaking = lettersEffectiveSpeaking,
                    parallaxState = lettersParallaxState,
                    onDecoded = {},
                    modifier = lettersStandeeMod,
                    spriteRelPath = spriteFile,
                    speechMouthLevelFlow = vm.tts.speechMouthLevel,
                    weatherKind = lettersWeatherKind,
                    beatKey = "letters:$sceneId:$safeLineIdx",
                    beatText = plainText,
                )
            } else if (!isLive2dStyle) {
                AsyncImage(
                    model = "file:///android_asset/art/story/$spriteFile",
                    contentDescription = "Lena",
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.BottomCenter,
                    modifier = lettersStandeeMod,
                )
            }
        }
        if (lettersKeepCubism && lettersActiveMoc3 != null) {
            key(lettersActiveMoc3.id, lettersCoreRev) {
                Live2dCubismWebViewHost(
                    manager = vm.live2dModels,
                    entry = lettersActiveMoc3,
                    coreRev = lettersCoreRev,
                    mood = effectiveMood ?: "neutral",
                    isSpeaking = lettersEffectiveSpeaking,
                    parallaxState = lettersParallaxState,
                    visible = lettersShowCubism,
                    onReady = { lettersMoc3ReadyKey = lettersMoc3Key },
                    onFallbackToMesh = {
                        lettersMoc3ReadyKey = null
                        lettersMoc3FallbackKey = lettersMoc3Key
                    },
                    modifier = lettersStandeeMod,
                )
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .consumeClicks()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xAA100E18),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(end = 6.dp),
            ) {
                val chTitle = letters.chapters.getOrElse(scene.chapter) { "番外" }
                Text(
                    text = "雨夜来信 · $chTitle · $locationLabel",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HudPill(StoryCgCatalog.artStyleShortLabel(lettersArtStyle), isAnimeStyle) {
                    val next = StoryCgCatalog.nextArtStyle(lettersArtStyle)
                    vm.updateNativePrefs { it.copy(galArtStyle = next) }
                    vm.showToast("已切换为：${StoryCgCatalog.artStyleDisplayName(next)}")
                }
                HudPill("返回主线", false) {
                    vm.stopTts()
                    flushLettersProgress()
                    onBack()
                }
            }
        }

        val bottomScroll = rememberScrollState()
        LaunchedEffect(sceneId, safeLineIdx) {
            bottomScroll.scrollTo(0)
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 52.dp)
                .navigationBarsPadding()
                .verticalScroll(bottomScroll)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            glossaryTip?.let { (word, note) ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xEB221926),
                            modifier = Modifier
                                .fillMaxWidth()
                                .consumeClicks(),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "$word · ${note.getOrElse(0) { "" }}",
                                        color = Color(0xFFFFD4DF),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(end = 6.dp, top = 8.dp),
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        TextButton(
                                            onClick = { vm.openWordModal(word, contextEn = plainText) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) {
                                            Text("查看词卡", color = Color(0xFFF2B4C3), maxLines = 1, softWrap = false)
                                        }
                                        TextButton(
                                            onClick = { glossaryTip = null },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text("关闭", color = Color(0xBBF6F2EB), maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                                if (note.size >= 2) {
                                    Text(note[1], color = Color(0xDDF6F2EB), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    if (isLastLine && scene.choices.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xEB161420),
                            modifier = Modifier
                                .fillMaxWidth()
                                .consumeClicks(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                scene.choices.forEach { ch ->
                                    val unlocked = ch.requires.all { it in decisions }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (unlocked) Color(0xCC943A55) else Color(0x2EFFFFFF),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (unlocked) {
                                                    vm.stopTts()
                                                    decisions = (decisions + ch.to).take(32)
                                                    sceneId = ch.to
                                                    lineIdx = 0
                                                    glossaryTip = null
                                                    flushLettersProgress()
                                                } else {
                                                    vm.showToast("需先在前两章做出坦诚选择才可解锁")
                                                }
                                            },
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = ch.label,
                                                color = if (unlocked) Color.White else Color(0xE0F6F2EB),
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (unlocked) FontWeight.SemiBold else FontWeight.Medium,
                                            )
                                            if (!unlocked) {
                                                Text(
                                                    text = "未解锁 · 需先在前两章做出坦诚选择",
                                                    color = Color(0xCCF2B4C3),
                                                    style = MaterialTheme.typography.labelSmall,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (isLastLine && scene.ending != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xEB161420),
                            modifier = Modifier
                                .fillMaxWidth()
                                .consumeClicks(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "结局达成：${letters.endings[scene.ending] ?: scene.ending}",
                                    color = Color(0xFFFFD4DF),
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "已读结局 ${endings.size} / ${letters.endings.size}",
                                    color = Color(0xCCF6F2EB),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                letters.endings.entries.forEach { (eid, title) ->
                                    val unlocked = eid in endings
                                    Text(
                                        text = if (unlocked) "• $title" else "• ???（未解锁结局）",
                                        color = if (unlocked) Color(0xFFF6F2EB) else Color(0x99F6F2EB),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Button(onClick = {
                                        vm.stopTts()
                                        decisions = emptyList()
                                        sceneId = letters.start
                                        lineIdx = 0
                                        glossaryTip = null
                                        flushLettersProgress()
                                    }) { Text("重读雨夜来信") }
                                    OutlinedButton(onClick = {
                                        vm.stopTts()
                                        flushLettersProgress()
                                        onBack()
                                    }) { Text("回主线", color = Color.White) }
                                }
                            }
                        }
                    }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF12101A).copy(alpha = lettersBoxOpacity),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .consumeClicks(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(shape = RoundedCornerShape(6.dp), color = Color(0x33FFFFFF)) {
                            Text(
                                text = speaker,
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (speaker == "信纸") {
                                HudPill("朗读", false) {
                                    if (!ui.state.settings.sound) {
                                        vm.showToast("已关闭朗读音效，可在设置开启")
                                    } else {
                                        vm.speak(plainText)
                                    }
                                }
                            }
                            Text(
                                text = "${safeLineIdx + 1}/${scene.lines.size}",
                                color = Color(0xBBF6F2EB),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }

                    val soundEnabled by rememberUpdatedState(ui.state.settings.sound)
                    val annotated = remember(sceneId, safeLineIdx, rawText, letters.glossary) {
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
                                            if (note != null) {
                                                if (glossaryTip?.first.equals(w, ignoreCase = true)) {
                                                    glossaryTip = null
                                                } else {
                                                    glossaryTip = w to note
                                                    if (soundEnabled) vm.speak(w)
                                                }
                                            }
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
                        style = MaterialTheme.typography.bodyLarge.copy(
                            lineHeight = 23.sp,
                            color = Color.White,
                            shadow = lettersShadow,
                        ),
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TextButton(
                            enabled = safeLineIdx > 0,
                            onClick = {
                                vm.stopTts()
                                lineIdx = (safeLineIdx - 1).coerceAtLeast(0)
                            },
                        ) {
                            Text(
                                text = "上一句",
                                color = if (safeLineIdx > 0) Color(0xCCF6F2EB) else Color(0x4DF6F2EB),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                        if (!hasTerminalCard) {
                            Button(onClick = { advanceLetters() }) {
                                Text(
                                    text = if (!isLastLine) "下一句" else "继续",
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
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
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
        )
    }
}

/** 剧情 CG 画廊与按词书可选下载扩展图包管理页（LazyVerticalGrid 虚拟化渲染 + 分类筛选）。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun StoryGalleryPane(
    vm: LenaViewModel,
    ui: LenaUiState,
    book: String,
    packKey: String,
    packRev: Int,
    packManifest: StoryPackManifest?,
    onImportStoryPackZip: () -> Unit,
    onBack: () -> Unit,
) {
    val allCgs = remember(book, packManifest) { StoryCgCatalog.cgsForBook(book, packManifest) }
    val unlocked = ui.nativePrefs.unlockedCgs
    val packState = ui.storyPackStates[packKey] ?: StoryPackInstallState.NotInstalled
    val isPackInstalled = packState is StoryPackInstallState.Ready
    fun isEntryUnlocked(cg: StoryCgEntry): Boolean =
        cg.id in unlocked || (isPackInstalled && !cg.isBundled && (cg.kind == "char" || cg.kind == "scene"))
    val unlockedCount = remember(allCgs, unlocked, isPackInstalled) { allCgs.count { isEntryUnlocked(it) } }
    var viewingCg by remember { mutableStateOf<StoryCgEntry?>(null) }
    var confirmDeletePackKey by remember { mutableStateOf<String?>(null) }
    var filterKind by rememberSaveable(packKey) { mutableStateOf("all") }
    var showCustomUrl by rememberSaveable(packKey) { mutableStateOf(false) }
    var customUrl by rememberSaveable(packKey) { mutableStateOf(vm.storyArtPacks.packUrlForBook(packKey)) }

    val filteredCgs = remember(allCgs, unlocked, isPackInstalled, filterKind) {
        when (filterKind) {
            "unlocked" -> allCgs.filter { isEntryUnlocked(it) }
            "cg" -> allCgs.filter { it.kind == "cg" }
            "bg" -> allCgs.filter { it.kind == "bg" || it.kind == "scene" }
            "char" -> allCgs.filter { it.kind == "char" || it.kind == "sprite" }
            else -> allCgs
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            title = {
                Column {
                    Text(
                        text = "${BOOK_LABELS[book] ?: book} · CG 画廊",
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "已收录 $unlockedCount / ${allCgs.size} 张剧情 CG",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            actions = {
                TextButton(onClick = onBack) { Text("返回主线") }
            },
        )
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .weight(1f)
                .imePadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 按词书可选下载高清 CG / 扩充立绘扩展图包
            item(key = "pack_header", span = { GridItemSpan(2) }) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "本册高清 CG 与扩充图包（可选下载）",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        when (packState) {
                            is StoryPackInstallState.NotInstalled, is StoryPackInstallState.Failed -> {
                                val hint = if (packState is StoryPackInstallState.Failed) {
                                    packState.reason
                                } else {
                                    "6 册词书均已上线 100+ 精致二次元 9:16 扩展图包，按需下载不占用安装包体积。"
                                }
                                Text(
                                    text = hint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (packState is StoryPackInstallState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Button(onClick = { vm.downloadStoryPack(packKey, customUrl) }) { Text("下载本册图包") }
                                    OutlinedButton(onClick = onImportStoryPackZip) { Text("导入本机 .zip") }
                                    TextButton(onClick = { showCustomUrl = !showCustomUrl }) {
                                        Text(if (showCustomUrl) "收起地址" else "自定义镜像")
                                    }
                                }
                                if (showCustomUrl) {
                                    OutlinedTextField(
                                        value = customUrl,
                                        onValueChange = { customUrl = it },
                                        singleLine = true,
                                        label = { Text("扩展图包地址（.zip）") },
                                        modifier = Modifier.fillMaxWidth(),
                                        textStyle = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }

                            is StoryPackInstallState.Downloading -> {
                                val pct = if (packState.totalBytes > 0L) {
                                    (packState.downloadedBytes.toFloat() / packState.totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                val dlMb = String.format(Locale.US, "%.1f", packState.downloadedBytes / (1024.0 * 1024.0))
                                Text("正在下载扩展图包（已下载 $dlMb MB）…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                if (packState.totalBytes > 0L) {
                                    LinearProgressIndicator(progress = { pct }, modifier = Modifier.fillMaxWidth())
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                                OutlinedButton(onClick = { vm.cancelStoryPackDownload(packKey) }) { Text("取消下载") }
                            }

                            is StoryPackInstallState.Extracting -> {
                                Text(packState.currentFile.ifBlank { "正在解压图包…" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }

                            is StoryPackInstallState.Ready -> {
                                val mb = String.format(Locale.US, "%.1f MB", packState.diskBytes / (1024.0 * 1024.0))
                                Text(
                                    text = "已安装本册扩展图包 · 共 ${packState.imageCount} 张高清图 · 占用 $mb",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { vm.downloadStoryPack(packKey, customUrl) }) { Text("重新下载更新") }
                                    OutlinedButton(onClick = onImportStoryPackZip) { Text("导入新 .zip") }
                                    TextButton(onClick = { confirmDeletePackKey = packKey }) {
                                        Text("删除释放空间", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (allCgs.isNotEmpty()) {
                item(key = "filter_bar", span = { GridItemSpan(2) }) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val filters = listOf(
                            "all" to "全部 (${allCgs.size})",
                            "unlocked" to "已解锁 ($unlockedCount)",
                            "cg" to "剧情CG",
                            "bg" to "场景",
                            "char" to "角色",
                        )
                        filters.forEach { (key, label) ->
                            FilterChip(
                                selected = filterKind == key,
                                onClick = { filterKind = key },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            if (allCgs.isEmpty()) {
                item(key = "empty_pack", span = { GridItemSpan(2) }) {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("尚未安装本册二次元图包", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "6 册词书均已上线 100+ 精致二次元 9:16 扩展图包，点击上方「下载本册图包」或导入本机 .zip 即可解锁全套画廊与语义配图。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else if (filteredCgs.isEmpty()) {
                item(key = "empty_filter", span = { GridItemSpan(2) }) {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("该分类暂无匹配项", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "继续阅读主线或切换上方筛选项即可浏览更多图鉴。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                gridItems(filteredCgs, key = { it.id }) { cg ->
                    val isUnlocked = isEntryUnlocked(cg)
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isUnlocked) viewingCg = cg
                                else vm.showToast(cg.unlockHint)
                            },
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(3f / 4f)
                                    .background(
                                        if (cg.kind == "sprite") {
                                            Brush.verticalGradient(listOf(Color(0xFF282238), Color(0xFF14111D)))
                                        } else {
                                            Brush.verticalGradient(listOf(Color(0xFF181520), Color(0xFF181520)))
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isUnlocked) {
                                    val thumbCtx = LocalContext.current
                                    val thumbReq = remember(packKey, packRev, cg.filePath) {
                                        ImageRequest.Builder(thumbCtx)
                                            .data(vm.resolveStoryArtModel(packKey, cg.filePath))
                                            .memoryCacheKey("story:$packKey:r$packRev:${cg.filePath}")
                                            .crossfade(true)
                                            .build()
                                    }
                                    AsyncImage(
                                        model = thumbReq,
                                        contentDescription = cg.titleZh,
                                        contentScale = if (cg.kind == "sprite") ContentScale.Fit else ContentScale.Crop,
                                        alignment = if (cg.kind == "sprite") Alignment.BottomCenter else Alignment.TopCenter,
                                        modifier = Modifier.fillMaxSize().padding(top = if (cg.kind == "sprite") 8.dp else 0.dp),
                                    )
                                } else {
                                    val lockLabel = when {
                                        cg.chapterIdx >= 0 -> "第 ${cg.chapterIdx + 1} 章待解锁"
                                        cg.kind == "char" || cg.kind == "sprite" -> "角色特典待解锁"
                                        else -> "场景特典待解锁"
                                    }
                                    Text(
                                        text = lockLabel,
                                        color = Color(0x99F6F2EB),
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (isUnlocked) cg.titleZh else "未解锁 CG",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (isUnlocked) cg.titleEn else cg.unlockHint,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    viewingCg?.let { cg ->
        val fullCtx = LocalContext.current
        val fullReq = remember(packKey, packRev, cg.filePath) {
            ImageRequest.Builder(fullCtx)
                .data(vm.resolveStoryArtModel(packKey, cg.filePath))
                .memoryCacheKey("story:$packKey:r$packRev:${cg.filePath}")
                .crossfade(false)
                .build()
        }
        Dialog(
            onDismissRequest = { viewingCg = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF209080E))
                    .systemBarsPadding()
                    .clickable { viewingCg = null },
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AsyncImage(
                        model = fullReq,
                        contentDescription = cg.titleZh,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 580.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    Text(cg.titleZh, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (cg.titleEn.isNotBlank()) {
                        Text(cg.titleEn, color = Color(0xFFF2B4C3), style = MaterialTheme.typography.bodySmall)
                    }
                    if (cg.captionZh.isNotBlank()) {
                        Text(cg.captionZh, color = Color(0xCCF6F2EB), style = MaterialTheme.typography.bodyMedium)
                    }
                    TextButton(onClick = { viewingCg = null }) {
                        Text("点击任意处关闭", color = Color(0x99F6F2EB))
                    }
                }
            }
        }
    }

    confirmDeletePackKey?.let { targetPackKey ->
        AlertDialog(
            onDismissRequest = { confirmDeletePackKey = null },
            title = { Text("确认删除扩展图包？") },
            text = {
                SecureDialogOverlayGuard()
                Text("将删除「${BOOK_LABELS[targetPackKey] ?: targetPackKey}」已下载的本地高清图包以释放存储空间，不影响已解锁记录，后续随时可重新下载。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeletePackKey = null
                        vm.deleteStoryPack(targetPackKey)
                    },
                ) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePackKey = null }) { Text("取消") }
            },
        )
    }
}
