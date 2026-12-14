package com.lena.study.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.lena.study.core.Live2dModelEntry
import com.lena.study.core.Live2dModelManager
import com.lena.study.core.Live2dWeatherKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * 2.5D 陀螺仪 / 重力传感器视差状态（自动随前后台生命周期启停，低通滤波防抖）。
 * 返回范围约 [-1f, 1f] 的归一化倾斜向量 (x, y)。
 */
@Composable
fun rememberGyroParallax(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state = remember { mutableStateOf(Offset.Zero) }

    DisposableEffect(enabled, context, lifecycleOwner) {
        if (!enabled) {
            state.value = Offset.Zero
            return@DisposableEffect onDispose { }
        }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sm == null || sensor == null) {
            state.value = Offset.Zero
            return@DisposableEffect onDispose { }
        }

        var smoothX = 0f
        var smoothY = 0f
        var baseX = Float.NaN
        var baseY = Float.NaN
        var registered = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawX: Float
                val rawY: Float
                if (event.sensor.type == Sensor.TYPE_GAME_ROTATION_VECTOR && event.values.size >= 3) {
                    rawX = event.values[1] * 2.4f
                    rawY = event.values[0] * 2.0f
                } else if (event.values.size >= 2) {
                    rawX = (-event.values[0] / 5.5f)
                    rawY = ((event.values[1] - 5.5f) / 5.5f)
                } else {
                    return
                }
                if (baseX.isNaN()) {
                    baseX = rawX
                    baseY = rawY
                } else {
                    baseX += (rawX - baseX) * 0.008f
                    baseY += (rawY - baseY) * 0.008f
                }
                val targetX = (rawX - baseX).coerceIn(-1f, 1f)
                val targetY = (rawY - baseY).coerceIn(-1f, 1f)
                smoothX += (targetX - smoothX) * 0.12f
                smoothY += (targetY - smoothY) * 0.12f
                state.value = Offset(smoothX, smoothY)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        fun register() {
            if (!registered) {
                registered = sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            }
        }

        fun unregister() {
            if (registered) {
                sm.unregisterListener(listener)
                registered = false
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> unregister()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            register()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    return state
}

/**
 * Live2D Pro 核 A · 原生 60fps GPU 三角网格变形立绘（全 16 位自有角色开箱即享）：
 * - 基于 Android 原生硬件加速 `Canvas.drawBitmapMesh`（14×28 精细网格，零帧内分配）；
 * - 胸腔自然呼吸起伏 + 头发/围巾/衣摆二次谐波物理飘动 + 头部自然微倾；
 * - 随机自然眨眼（含偶发双眨眼）的多行平滑眼区网格压缩，兼容眼镜立绘；
 * - TTS 朗读态实时口型律动与说话轻点头；
 * - 切换角色失败时严格清空旧帧，绝不残留上一位角色。
 */
@Composable
fun Live2dMeshStandee(
    modelData: Any,
    cacheKey: String,
    mood: String,
    isSpeaking: Boolean,
    parallax: Offset,
    onDecoded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loadedKey by remember { mutableStateOf("") }
    var entryStartNs by remember { mutableLongStateOf(0L) }
    var tapStartNs by remember { mutableLongStateOf(0L) }
    val latestOnDecoded by rememberUpdatedState(onDecoded)

    LaunchedEffect(cacheKey, modelData) {
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val req = ImageRequest.Builder(context)
                    .data(modelData)
                    .memoryCacheKey("live2d_mesh:$cacheKey")
                    .allowHardware(false)
                    .build()
                val res = Coil.imageLoader(context).execute(req)
                ((res as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
            }.getOrNull()
        }
        if (decoded != null && !decoded.isRecycled) {
            bitmap = decoded
            loadedKey = cacheKey
            entryStartNs = System.nanoTime()
            latestOnDecoded(true)
        } else {
            bitmap = null
            loadedKey = ""
            latestOnDecoded(false)
        }
    }

    var animTimeSec by remember { mutableFloatStateOf(0f) }
    var blinkAmount by remember { mutableFloatStateOf(0f) }
    var speakEnvelope by remember { mutableFloatStateOf(0f) }
    val latestSpeaking by rememberUpdatedState(isSpeaking)

    LaunchedEffect(Unit) {
        var firstNs = 0L
        var lastNs = 0L
        var nextBlinkSec = 2.2f + Random.nextFloat() * 2.2f
        var blinkPhase = -1f
        var doubleBlinkQueued = false

        while (true) {
            withFrameNanos { frameNs ->
                if (firstNs == 0L) {
                    firstNs = frameNs
                    lastNs = frameNs
                }
                val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNs = frameNs
                val t = (frameNs - firstNs) / 1_000_000_000f
                animTimeSec = t

                if (blinkPhase < 0f) {
                    if (t >= nextBlinkSec) {
                        blinkPhase = 0f
                        doubleBlinkQueued = Random.nextFloat() < 0.22f
                    }
                    blinkAmount = 0f
                } else {
                    blinkPhase += dt / 0.145f
                    if (blinkPhase >= 1f) {
                        if (doubleBlinkQueued) {
                            doubleBlinkQueued = false
                            blinkPhase = 0f
                        } else {
                            blinkPhase = -1f
                            nextBlinkSec = t + 2.6f + Random.nextFloat() * 2.8f
                        }
                        blinkAmount = 0f
                    } else {
                        blinkAmount = sin(blinkPhase * PI.toFloat()).coerceIn(0f, 1f)
                    }
                }

                val targetSpeak = if (latestSpeaking) 1f else 0f
                speakEnvelope += (targetSpeak - speakEnvelope) * (dt * 9.5f).coerceIn(0f, 1f)
            }
        }
    }

    val cols = 14
    val rows = 28
    val verts = remember { FloatArray((cols + 1) * (rows + 1) * 2) }
    val meshPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // 非消费式观测按下事件：既触发角色轻点头，又不截断父级舞台的推进/赏图点击
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                    tapStartNs = System.nanoTime()
                }
            },
    ) {
        val bmp = bitmap ?: return@Canvas
        if (loadedKey != cacheKey || bmp.isRecycled || size.width <= 1f || size.height <= 1f) return@Canvas

        val scale = minOf(size.width / bmp.width.toFloat(), size.height / bmp.height.toFloat())
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val baseLeft = (size.width - drawW) * 0.5f + parallax.x * size.width * 0.022f
        val baseTop = (size.height - drawH) + parallax.y * size.height * 0.012f

        val t = animTimeSec
        val nowNs = System.nanoTime()
        val entryT = if (entryStartNs > 0L) ((nowNs - entryStartNs) / 280_000_000f).coerceIn(0f, 1f) else 1f
        val entryEase = 1f - (1f - entryT) * (1f - entryT) * (1f - entryT)
        val entryDy = (1f - entryEase) * drawH * 0.028f

        val tapSec = if (tapStartNs > 0L) ((nowNs - tapStartNs) / 1_000_000_000f).coerceIn(0f, 1f) else 1f
        val tapBounce = if (tapSec < 0.45f) {
            sin(tapSec * PI.toFloat() * 2.22f) * (1f - tapSec / 0.45f)
        } else 0f

        val moodLower = mood.lowercase()
        val breathRate = when (moodLower) {
            "angry", "surprise" -> 2.15f
            "sad", "think" -> 1.35f
            else -> 1.65f
        }
        val breath = sin(t * breathRate)
        val headSway = sin(t * 0.92f) + 0.35f * sin(t * 1.55f + 0.8f)

        val syllableWave = if (speakEnvelope > 0.01f) {
            val raw = abs(sin(t * 11.2f) * 0.62f + sin(t * 17.8f + 0.6f) * 0.38f)
            raw * speakEnvelope
        } else 0f

        val blink = blinkAmount
        val eyeCenterV = 0.185f
        val mouthCenterV = 0.245f

        var ptr = 0
        for (r in 0..rows) {
            val v = r.toFloat() / rows.toFloat()
            val anchorWeight = (1f - v).coerceIn(0f, 1f)
            val upperWeight = ((0.78f - v) / 0.78f).coerceIn(0f, 1f)
            val headWeight = ((0.30f - v) / 0.30f).coerceIn(0f, 1f)
            val chestBell = sin((v.coerceIn(0.18f, 0.88f) - 0.18f) / 0.70f * PI.toFloat()).coerceAtLeast(0f)

            val breathDy = -breath * drawH * 0.0085f * upperWeight
            val speakNodDy = (syllableWave * drawH * 0.0048f + tapBounce * drawH * 0.012f) * headWeight
            val headDx = (headSway * drawW * 0.0065f + parallax.x * drawW * 0.014f) * headWeight * headWeight

            // 28 行精细网格（行距 0.0357）：眼区半径 0.065 覆盖 3~4 行，嘴区半径 0.055 覆盖 3 行
            val eyeDist = v - eyeCenterV
            val eyeGaussian = if (blink > 0.01f && abs(eyeDist) < 0.065f) {
                val norm = eyeDist / 0.065f
                val falloff = (1f - norm * norm) * (1f - norm * norm)
                -eyeDist * blink * 0.42f * falloff * drawH
            } else 0f

            val mouthDist = v - mouthCenterV
            val mouthDeltaY = if (syllableWave > 0.02f && abs(mouthDist) < 0.055f) {
                val norm = mouthDist / 0.055f
                val falloff = (1f - norm * norm)
                mouthDist * syllableWave * 0.30f * falloff * drawH
            } else 0f

            val hairCoatWave = sin(t * 2.05f - v * 3.2f) * drawW * 0.0072f

            for (c in 0..cols) {
                val u = c.toFloat() / cols.toFloat()
                val du = u - 0.5f
                val edgeWeight = ((abs(du) - 0.14f) / 0.36f).coerceIn(0f, 1f)
                val centerFaceWeight = (1f - (abs(du) / 0.24f).coerceIn(0f, 1f))

                val chestExpandDx = du * breath * drawW * 0.012f * chestBell
                val clothDx = hairCoatWave * edgeWeight * (0.35f + 0.65f * anchorWeight)
                val clothDy = cos(t * 2.05f - v * 3.2f) * drawH * 0.0022f * edgeWeight * anchorWeight

                val vx = baseLeft + u * drawW + headDx + chestExpandDx + clothDx
                val vy = baseTop + v * drawH + entryDy + breathDy + speakNodDy + clothDy +
                    (eyeGaussian + mouthDeltaY) * centerFaceWeight

                verts[ptr++] = vx
                verts[ptr++] = vy
            }
        }

        meshPaint.alpha = (255f * (0.25f + 0.75f * entryEase)).toInt().coerceIn(0, 255)
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawBitmapMesh(bmp, cols, rows, verts, 0, null, 0, meshPaint)
        }
    }
}

private data class WeatherParticle(
    val x: Float,
    val y: Float,
    val speed: Float,
    val size: Float,
    val alpha: Float,
    val phase: Float,
)

/**
 * Galgame 实时场景氛围天气粒子层（60fps 硬件绘制，所有 alpha 严格限幅 [0f, 1f] 防负值崩溃）。
 */
@Composable
fun Live2dWeatherOverlay(
    kind: Live2dWeatherKind,
    parallax: Offset,
    modifier: Modifier = Modifier,
) {
    if (kind == Live2dWeatherKind.NONE) return

    val particles = remember(kind) {
        val count = when (kind) {
            Live2dWeatherKind.RAIN -> 56
            Live2dWeatherKind.DUST -> 34
            Live2dWeatherKind.DUSK -> 26
            Live2dWeatherKind.MIST -> 5
            Live2dWeatherKind.NONE -> 0
        }
        val rng = Random(kind.ordinal * 7919 + 31)
        List(count) {
            WeatherParticle(
                x = rng.nextFloat(),
                y = rng.nextFloat(),
                speed = 0.45f + rng.nextFloat() * 0.85f,
                size = 0.5f + rng.nextFloat() * 1.0f,
                alpha = 0.25f + rng.nextFloat() * 0.55f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
            )
        }
    }

    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(kind) {
        var firstNs = 0L
        while (true) {
            withFrameNanos { ns ->
                if (firstNs == 0L) firstNs = ns
                timeSec = (ns - firstNs) / 1_000_000_000f
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val t = timeSec
        val px = parallax.x * w * 0.03f
        val py = parallax.y * h * 0.02f

        when (kind) {
            Live2dWeatherKind.RAIN -> {
                val windShift = -0.14f
                for (p in particles) {
                    val progress = (p.y + t * (0.95f + p.speed * 0.75f)) % 1.15f
                    val sy = progress * h
                    val sx = (((p.x + progress * windShift) % 1.2f + 1.2f) % 1.2f - 0.1f) * w + px * p.size
                    val len = (18f + p.size * 22f)
                    val dx = len * windShift
                    val a = (p.alpha * 0.42f).coerceIn(0f, 1f)
                    drawLine(
                        color = Color(0xFFDCEBFF).copy(alpha = a),
                        start = Offset(sx, sy),
                        end = Offset(sx + dx, sy + len),
                        strokeWidth = 1.0f + p.size * 0.7f,
                        cap = StrokeCap.Round,
                    )
                }
            }

            Live2dWeatherKind.MIST -> {
                for ((idx, p) in particles.withIndex()) {
                    val drift = ((p.x + t * (0.018f + p.speed * 0.012f)) % 1.6f) - 0.3f
                    val bandY = h * (0.38f + idx * 0.12f) + py * (0.5f + idx * 0.15f)
                    val centerX = drift * w + px
                    val radius = w * (0.55f + p.size * 0.25f)
                    val a = (0.13f * p.alpha).coerceIn(0f, 1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0xFFE6EFF8).copy(alpha = a), Color.Transparent),
                            center = Offset(centerX, bandY),
                            radius = radius,
                        ),
                        radius = radius,
                        center = Offset(centerX, bandY),
                    )
                }
            }

            Live2dWeatherKind.DUST -> {
                for (p in particles) {
                    val fy = ((p.y - t * (0.018f + p.speed * 0.016f)) % 1f + 1f) % 1f
                    val fx = (p.x + sin(t * 0.7f + p.phase) * 0.028f)
                    val twinkle = (0.55f + 0.45f * sin(t * 1.9f + p.phase)).coerceIn(0f, 1f)
                    val cx = fx * w + px * p.size
                    val cy = fy * h + py * p.size
                    val radius = (2.2f + p.size * 3.4f)
                    val a = (p.alpha * twinkle * 0.48f).coerceIn(0f, 1f)
                    drawCircle(
                        color = Color(0xFFFFE8B8).copy(alpha = a),
                        radius = radius,
                        center = Offset(cx, cy),
                    )
                }
            }

            Live2dWeatherKind.DUSK -> {
                for (p in particles) {
                    val fy = ((p.y - t * (0.022f + p.speed * 0.02f)) % 1f + 1f) % 1f
                    val fx = ((p.x + t * 0.014f + sin(t * 0.9f + p.phase) * 0.032f) % 1f + 1f) % 1f
                    val twinkle = (0.52f + 0.48f * sin(t * 1.6f + p.phase)).coerceIn(0f, 1f)
                    val cx = fx * w + px * p.size
                    val cy = fy * h + py * p.size
                    val radius = (3.0f + p.size * 4.5f)
                    val a = (p.alpha * twinkle * 0.42f).coerceIn(0f, 1f)
                    drawCircle(
                        color = Color(0xFFFFC9D6).copy(alpha = a),
                        radius = radius,
                        center = Offset(cx, cy),
                    )
                }
            }

            Live2dWeatherKind.NONE -> Unit
        }
    }
}

/**
 * Live2D Pro 核 B · 官方 Cubism `.moc3` 硬件加速透明 WebGL 渲染宿主机（100% 本地隔离拦截 + CSP + Alpha Mask FBO + 混合模式）：
 * - 模型路径通过独立 JSON 接口 `/config.json` 传递，杜绝 HTML/JS 注入；
 * - 严格校验完整 HTTPS origin (`https://live2d.local`)、禁止外部导航并附带严苛 CSP，保证离线安全；
 * - 完整支持 shader/program 校验、rAF 异常捕获、`webglcontextlost`、连续 Alpha Mask FBO（含反向遮罩）与 `blendFuncSeparate` 混合模式；
 * - 首帧绘制完整通过校验后回调 `onReady()` 重放初始状态；任何异常立即回调 `onFallbackToMesh()` 无缝降级核 A。
 */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun Live2dCubismWebViewHost(
    manager: Live2dModelManager,
    entry: Live2dModelEntry,
    coreRev: Int,
    mood: String,
    isSpeaking: Boolean,
    parallax: Offset,
    onReady: () -> Unit = {},
    onFallbackToMesh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    var hostReady by remember(entry.id, coreRev) { mutableStateOf(false) }
    val latestOnReady by rememberUpdatedState(onReady)
    val latestFallback by rememberUpdatedState(onFallbackToMesh)
    val resolvedPaths by produceState<Pair<File?, File?>?>(initialValue = null, entry.id, coreRev) {
        value = withContext(Dispatchers.IO) {
            val dir = runCatching { manager.modelDir(entry.id).canonicalFile }.getOrNull()
            val core = runCatching { manager.coreJsFile()?.canonicalFile }.getOrNull()
            dir to core
        }
    }
    val modelDir = resolvedPaths?.first
    val coreJsFile = resolvedPaths?.second

    // 若 8 秒内未完成首帧渲染，自动降级核 A，防止角色空白
    LaunchedEffect(entry.id, coreRev) {
        delay(8_000L)
        if (!hostReady) {
            latestFallback()
        }
    }

    LaunchedEffect(resolvedPaths) {
        val paths = resolvedPaths ?: return@LaunchedEffect
        if (paths.first == null || paths.second == null) {
            latestFallback()
        }
    }

    DisposableEffect(entry.id, coreRev) {
        onDispose {
            webViewRef.value?.let { wv ->
                wv.stopLoading()
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.destroy()
            }
            webViewRef.value = null
        }
    }

    LaunchedEffect(hostReady, mood, isSpeaking, parallax) {
        if (!hostReady) return@LaunchedEffect
        val wv = webViewRef.value ?: return@LaunchedEffect
        val safeMood = mood.replace(Regex("[^a-zA-Z0-9_-]"), "")
        val gx = parallax.x.coerceIn(-1f, 1f)
        val gy = parallax.y.coerceIn(-1f, 1f)
        val spk = if (isSpeaking) "true" else "false"
        wv.evaluateJavascript(
            "window.__lenaLive2d && window.__lenaLive2d.setState('$safeMood', $spk, $gx, $gy);",
            null,
        )
    }

    if (resolvedPaths == null || modelDir == null || coreJsFile == null) {
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    overScrollMode = WebView.OVER_SCROLL_NEVER
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    // 不拦截舞台点击事件，确保点屏幕仍可正常推进剧情或退出赏图模式
                    isClickable = false
                    isFocusable = false
                    setOnTouchListener { _, _ -> false }
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = false
                        allowFileAccess = false
                        allowContentAccess = false
                        cacheMode = WebSettings.LOAD_NO_CACHE
                        mediaPlaybackRequiresUserGesture = true
                    }
                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onReady() {
                                post {
                                    hostReady = true
                                    latestOnReady()
                                }
                            }

                            @JavascriptInterface
                            fun onError(msg: String) {
                                post { latestFallback() }
                            }
                        },
                        "LenaNativeBridge",
                    )
                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(cm: ConsoleMessage?): Boolean = true
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onRenderProcessGone(
                            view: WebView?,
                            detail: RenderProcessGoneDetail?,
                        ): Boolean {
                            view?.let { wv ->
                                (wv.parent as? ViewGroup)?.removeView(wv)
                                wv.destroy()
                            }
                            if (webViewRef.value === view) webViewRef.value = null
                            latestFallback()
                            return true
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val u = request?.url ?: return true
                            return !(u.scheme == "https" && u.host == "live2d.local" && u.port == -1 && u.path == "/index.html")
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val uri = request?.url ?: return null
                            if (uri.scheme != "https" || uri.host != "live2d.local" || uri.port != -1) {
                                return WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), "".byteInputStream())
                            }
                            val cspHeaders = mapOf(
                                "Content-Security-Policy" to "default-src 'none'; base-uri 'none'; form-action 'none'; object-src 'none'; frame-src 'none'; script-src https://live2d.local 'unsafe-inline' 'wasm-unsafe-eval'; connect-src https://live2d.local; img-src https://live2d.local; style-src 'unsafe-inline'",
                            )
                            val path = uri.path.orEmpty()
                            return runCatching {
                                when {
                                    path == "/index.html" || path == "/" -> {
                                        WebResourceResponse("text/html", "utf-8", 200, "OK", cspHeaders, CUBISM_HOST_HTML.byteInputStream(Charsets.UTF_8))
                                    }
                                    path == "/config.json" -> {
                                        val cfg = JSONObject().put("modelJsonRelPath", entry.modelJsonRelPath.replace('\\', '/')).toString()
                                        WebResourceResponse("application/json", "utf-8", 200, "OK", emptyMap(), cfg.byteInputStream(Charsets.UTF_8))
                                    }
                                    path == "/core/live2dcubismcore.min.js" -> {
                                        val f = coreJsFile.takeIf { it.exists() && it.isFile }
                                            ?: return@runCatching WebResourceResponse("text/plain", "utf-8", 404, "Missing Core", emptyMap(), "".byteInputStream())
                                        WebResourceResponse("application/javascript", "utf-8", FileInputStream(f))
                                    }
                                    path.startsWith("/model/") -> {
                                        val rootDir = modelDir
                                        // uri.path 已由 android.net.Uri 完成一次解码，严禁二次 Uri.decode 破坏字面 %xx 文件名
                                        val rel = path.removePrefix("/model/").trimStart('/')
                                        val target = File(rootDir, rel).canonicalFile
                                        if (!target.path.startsWith(rootDir.path + File.separator) || !target.exists() || !target.isFile) {
                                            return@runCatching WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), "".byteInputStream())
                                        }
                                        val mime = when {
                                            rel.endsWith(".json", true) -> "application/json"
                                            rel.endsWith(".png", true) -> "image/png"
                                            rel.endsWith(".webp", true) -> "image/webp"
                                            rel.endsWith(".jpg", true) || rel.endsWith(".jpeg", true) -> "image/jpeg"
                                            else -> "application/octet-stream"
                                        }
                                        WebResourceResponse(mime, null, FileInputStream(target))
                                    }
                                    else -> WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), "".byteInputStream())
                                }
                            }.getOrElse {
                                post { latestFallback() }
                                WebResourceResponse("text/plain", "utf-8", 500, "Read Error", emptyMap(), "".byteInputStream())
                            }
                        }
                    }
                    webViewRef.value = this
                    loadUrl("https://live2d.local/index.html")
                }
            },
        )
    }
}

private val CUBISM_HOST_HTML: String = """
<!doctype html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<style>
html,body{margin:0;padding:0;width:100%;height:100%;overflow:hidden;background:transparent;}
canvas{width:100%;height:100%;display:block;pointer-events:none;}
</style>
<script src="https://live2d.local/core/live2dcubismcore.min.js"></script>
</head>
<body>
<canvas id="c"></canvas>
<script>
(async function(){
  let failed = false;
  const fail = (m) => {
    if (failed) return;
    failed = true;
    try { window.LenaNativeBridge && window.LenaNativeBridge.onError(String(m)); } catch(e){}
  };
  try {
    if (!window.Live2DCubismCore) { fail('No Live2DCubismCore'); return; }
    const canvas = document.getElementById('c');
    canvas.addEventListener('webglcontextlost', (e) => { e.preventDefault(); fail('webglcontextlost'); });
    const gl = canvas.getContext('webgl2', { alpha: true, premultipliedAlpha: true, antialias: true })
            || canvas.getContext('webgl', { alpha: true, premultipliedAlpha: true, antialias: true });
    if (!gl) { fail('No WebGL'); return; }
    // 资源初始化前清零历史 GL 错误，确保后续纹理/缓冲/FBO 阶段任何错误均能被首帧校验捕获
    while (gl.getError() !== gl.NO_ERROR) {}

    const cfgResp = await fetch('https://live2d.local/config.json');
    if (!cfgResp.ok) { fail('config missing'); return; }
    const cfg = await cfgResp.json();
    const relPath = String(cfg.modelJsonRelPath || '').replace(/^\/+/, '');
    if (!relPath) { fail('empty model path'); return; }

    const encodeSub = (p) => String(p).replace(/^\/+/, '').split('/').map(encodeURIComponent).join('/');
    const modelJsonUrl = 'https://live2d.local/model/' + encodeSub(relPath);
    const baseDir = modelJsonUrl.slice(0, modelJsonUrl.lastIndexOf('/') + 1);
    const metaResp = await fetch(modelJsonUrl);
    if (!metaResp.ok) { fail('model3.json missing'); return; }
    const meta = await metaResp.json();
    const refs = meta.FileReferences || {};
    if (!refs.Moc || !Array.isArray(refs.Textures) || !refs.Textures.length) { fail('invalid model3.json'); return; }
    if (refs.Textures.length > 16) { fail('too many textures'); return; }

    const mocResp = await fetch(baseDir + encodeSub(refs.Moc));
    if (!mocResp.ok) { fail('moc fetch failed'); return; }
    const mocBuf = await mocResp.arrayBuffer();
    const moc = window.Live2DCubismCore.Moc.fromArrayBuffer(mocBuf);
    if (!moc) { fail('moc parse failed'); return; }
    const model = window.Live2DCubismCore.Model.fromMoc(moc);
    if (!model) { fail('model create failed'); return; }

    const MAX_TEX_DIM = 4096;
    const MAX_TOTAL_PIXELS = 32000000;
    let totalPixels = 0;
    const texCache = new Map();
    const textures = [];
    for (const texRel of refs.Textures) {
      const texUrl = baseDir + encodeSub(texRel);
      if (texCache.has(texUrl)) {
        textures.push(texCache.get(texUrl));
        continue;
      }
      const img = await new Promise((resolve, reject) => {
        const el = new Image();
        el.onload = () => resolve(el);
        el.onerror = () => reject(new Error('texture load error'));
        el.src = texUrl;
      });
      const nw = img.naturalWidth || 0;
      const nh = img.naturalHeight || 0;
      if (nw <= 0 || nh <= 0 || nw > MAX_TEX_DIM || nh > MAX_TEX_DIM) {
        fail('texture dimension out of bounds'); return;
      }
      totalPixels += nw * nh;
      if (totalPixels > MAX_TOTAL_PIXELS) {
        fail('texture pixel budget exceeded'); return;
      }
      const tex = gl.createTexture();
      gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true);
      gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, img);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
      texCache.set(texUrl, tex);
      textures.push(tex);
    }

    const compileShader = (type, src) => {
      const s = gl.createShader(type);
      gl.shaderSource(s, src);
      gl.compileShader(s);
      if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error('shader compile failed');
      return s;
    };
    const vs = compileShader(gl.VERTEX_SHADER,
      'attribute vec2 aPos; attribute vec2 aUv; uniform vec2 uScale; uniform vec2 uOffset; varying vec2 vUv;' +
      'void main(){ vUv = aUv; gl_Position = vec4(aPos * uScale + uOffset, 0.0, 1.0); }');
    const fs = compileShader(gl.FRAGMENT_SHADER,
      'precision mediump float; uniform sampler2D uTex; uniform sampler2D uMaskTex; uniform float uAlpha;' +
      'uniform int uUseMask; uniform int uInvertMask; uniform vec2 uViewport; varying vec2 vUv;' +
      'void main(){ vec4 c = texture2D(uTex, vUv) * uAlpha;' +
      'if (uUseMask == 1) { float m = texture2D(uMaskTex, gl_FragCoord.xy / uViewport).a; float k = (uInvertMask == 1) ? (1.0 - m) : m; c *= k; }' +
      'gl_FragColor = c; }');
    const prog = gl.createProgram();
    gl.attachShader(prog, vs); gl.attachShader(prog, fs); gl.linkProgram(prog);
    if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) { fail('program link failed'); return; }
    gl.useProgram(prog);

    const aPos = gl.getAttribLocation(prog, 'aPos');
    const aUv = gl.getAttribLocation(prog, 'aUv');
    const uTexLoc = gl.getUniformLocation(prog, 'uTex');
    const uMaskTexLoc = gl.getUniformLocation(prog, 'uMaskTex');
    const uScale = gl.getUniformLocation(prog, 'uScale');
    const uOffset = gl.getUniformLocation(prog, 'uOffset');
    const uAlpha = gl.getUniformLocation(prog, 'uAlpha');
    const uUseMask = gl.getUniformLocation(prog, 'uUseMask');
    const uInvertMask = gl.getUniformLocation(prog, 'uInvertMask');
    const uViewport = gl.getUniformLocation(prog, 'uViewport');
    gl.uniform1i(uTexLoc, 0);
    gl.uniform1i(uMaskTexLoc, 1);

    const drawables = model.drawables;
    const posBuf = gl.createBuffer();
    const uvBufs = new Array(drawables.count);
    const idxBufs = new Array(drawables.count);
    for (let i = 0; i < drawables.count; i++) {
      const vUv = drawables.vertexUvs[i];
      const indices = drawables.indices[i];
      if (vUv && vUv.length) {
        const b = gl.createBuffer();
        gl.bindBuffer(gl.ARRAY_BUFFER, b);
        gl.bufferData(gl.ARRAY_BUFFER, vUv, gl.STATIC_DRAW);
        uvBufs[i] = b;
      }
      if (indices && indices.length) {
        const ib = gl.createBuffer();
        gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, ib);
        gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, indices, gl.STATIC_DRAW);
        idxBufs[i] = ib;
      }
    }

    // 1x1 占位纹理：绘制 maskFbo 时绑定到 TEXTURE1，彻底消除 WebGL framebuffer feedback loop
    const dummyMaskTex = gl.createTexture();
    gl.activeTexture(gl.TEXTURE1);
    gl.bindTexture(gl.TEXTURE_2D, dummyMaskTex);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, 1, 1, 0, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array([0, 0, 0, 0]));
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
    gl.activeTexture(gl.TEXTURE0);
    if (gl.getError() !== gl.NO_ERROR) { fail('gl init resource error'); return; }

    // 连续 Alpha Mask FBO（避免二值 Stencil 硬切，保留半透明边缘与遮罩透明度）
    let maskFbo = null;
    let maskTex = null;
    let maskW = 0;
    let maskH = 0;
    let maskSupported = false;
    const ensureMaskFbo = (w, h) => {
      const tw = Math.max(1, Math.min(w, 1024));
      const th = Math.max(1, Math.min(h, 1024));
      if (maskFbo && maskW === tw && maskH === th) return;
      if (maskFbo) gl.deleteFramebuffer(maskFbo);
      if (maskTex) gl.deleteTexture(maskTex);
      maskTex = gl.createTexture();
      gl.activeTexture(gl.TEXTURE1);
      gl.bindTexture(gl.TEXTURE_2D, maskTex);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, tw, th, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
      gl.bindTexture(gl.TEXTURE_2D, dummyMaskTex);
      maskFbo = gl.createFramebuffer();
      gl.bindFramebuffer(gl.FRAMEBUFFER, maskFbo);
      gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, maskTex, 0);
      maskSupported = gl.checkFramebufferStatus(gl.FRAMEBUFFER) === gl.FRAMEBUFFER_COMPLETE;
      gl.bindFramebuffer(gl.FRAMEBUFFER, null);
      gl.activeTexture(gl.TEXTURE0);
      maskW = tw; maskH = th;
    };

    // 读取 model.canvasinfo 计算自适应缩放与居中偏移，兼容任意尺寸 .moc3 模型
    const ci = model.canvasinfo || {};
    const ppu = Number(ci.PixelsPerUnit) > 0 ? Number(ci.PixelsPerUnit) : 1;
    let modelW = (Number(ci.CanvasWidth) || 0) / ppu;
    let modelH = (Number(ci.CanvasHeight) || 0) / ppu;
    let modelCx = modelW * 0.5 - (Number(ci.CanvasOriginX) || 0) / ppu;
    let modelCy = (Number(ci.CanvasOriginY) || 0) / ppu - modelH * 0.5;
    if (!(modelW > 0.05 && modelH > 0.05)) {
      model.update();
      let minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity;
      for (let i = 0; i < drawables.count; i++) {
        const vp = drawables.vertexPositions[i];
        if (!vp) continue;
        for (let j = 0; j < vp.length; j += 2) {
          if (vp[j] < minX) minX = vp[j];
          if (vp[j] > maxX) maxX = vp[j];
          if (vp[j + 1] < minY) minY = vp[j + 1];
          if (vp[j + 1] > maxY) maxY = vp[j + 1];
        }
      }
      if (isFinite(minX) && maxX > minX && maxY > minY) {
        modelW = maxX - minX;
        modelH = maxY - minY;
        modelCx = (minX + maxX) * 0.5;
        modelCy = (minY + maxY) * 0.5;
      } else {
        modelW = 1.6; modelH = 1.6; modelCx = 0; modelCy = 0.08;
      }
    }

    const coreUtils = window.Live2DCubismCore.Utils || {};
    const isAdditive = (cf) => coreUtils.hasBlendAdditiveBit ? coreUtils.hasBlendAdditiveBit(cf) : ((cf & 0x01) !== 0);
    const isMultiplicative = (cf) => coreUtils.hasBlendMultiplicativeBit ? coreUtils.hasBlendMultiplicativeBit(cf) : ((cf & 0x02) !== 0);
    const isInvertedMask = (cf) => coreUtils.hasIsInvertedMaskBit ? coreUtils.hasIsInvertedMaskBit(cf) : ((cf & 0x08) !== 0);

    const params = model.parameters;
    const paramIdx = new Map();
    for (let i = 0; i < params.count; i++) paramIdx.set(params.ids[i], i);
    const setParam = (id, v) => {
      const idx = paramIdx.get(id);
      if (idx === undefined) return;
      params.values[idx] = Math.max(params.minimumValues[idx], Math.min(params.maximumValues[idx], v));
    };

    const state = { mood: 'neutral', speaking: false, gx: 0, gy: 0 };
    window.__lenaLive2d = {
      setState(mood, speaking, gx, gy) {
        state.mood = mood || 'neutral';
        state.speaking = !!speaking;
        state.gx = Number(gx) || 0;
        state.gy = Number(gy) || 0;
      }
    };

    const resize = () => {
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      const w = Math.max(1, Math.floor(canvas.clientWidth * dpr));
      const h = Math.max(1, Math.floor(canvas.clientHeight * dpr));
      if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    };
    window.addEventListener('resize', resize);
    resize();

    let nextBlink = 2.4;
    let blinkStart = -1;
    let notifiedReady = false;
    const orderIdx = Array.from({ length: drawables.count }, (_, i) => i);

    const drawOne = (i) => {
      const indices = drawables.indices[i];
      // 合法的空几何 drawable（0 三角形）显式跳过，不与残缺资源混淆
      if (!indices || !indices.length) return 'skip';
      const tex = textures[drawables.textureIndices[i]];
      const vPos = drawables.vertexPositions[i];
      const uvb = uvBufs[i];
      const idxb = idxBufs[i];
      if (!tex || !vPos || !uvb || !idxb) return 'err';
      gl.activeTexture(gl.TEXTURE0);
      gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.uniform1f(uAlpha, drawables.opacities[i]);
      gl.bindBuffer(gl.ARRAY_BUFFER, posBuf);
      gl.bufferData(gl.ARRAY_BUFFER, vPos, gl.DYNAMIC_DRAW);
      gl.enableVertexAttribArray(aPos);
      gl.vertexAttribPointer(aPos, 2, gl.FLOAT, false, 0, 0);
      gl.bindBuffer(gl.ARRAY_BUFFER, uvb);
      gl.enableVertexAttribArray(aUv);
      gl.vertexAttribPointer(aUv, 2, gl.FLOAT, false, 0, 0);
      gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, idxb);
      gl.drawElements(gl.TRIANGLES, indices.length, gl.UNSIGNED_SHORT, 0);
      return 'ok';
    };

    const frame = (nowMs) => {
      if (failed) return;
      try {
        resize();
        ensureMaskFbo(canvas.width, canvas.height);
        const t = nowMs / 1000;
        const breath = 0.5 + 0.5 * Math.sin(t * 1.65);
        const lookX = Math.max(-1, Math.min(1, state.gx * 0.85));
        const lookY = Math.max(-1, Math.min(1, -state.gy * 0.65));

        if (blinkStart < 0 && t >= nextBlink) blinkStart = t;
        let eyeOpen = 1.0;
        if (blinkStart >= 0) {
          const bp = (t - blinkStart) / 0.14;
          if (bp >= 1) { blinkStart = -1; nextBlink = t + 2.6 + Math.random() * 2.8; }
          else eyeOpen = 1.0 - Math.sin(bp * Math.PI);
        }

        const mouthOpen = state.speaking ? Math.abs(Math.sin(t * 11.5) * 0.65 + Math.sin(t * 17.2) * 0.35) * 0.85 : 0.0;
        const mouthForm = state.mood === 'smile' || state.mood === 'smile-blush' ? 1.0 : (state.mood === 'sad' || state.mood === 'angry' ? -0.6 : 0.15);

        setParam('ParamBreath', breath);
        setParam('ParamAngleX', lookX * 22 + Math.sin(t * 0.8) * 4);
        setParam('ParamAngleY', lookY * 16);
        setParam('ParamAngleZ', Math.sin(t * 0.65) * 5 + lookX * -6);
        setParam('ParamBodyAngleX', lookX * 6 + Math.sin(t * 0.7) * 2.5);
        setParam('ParamEyeLOpen', eyeOpen);
        setParam('ParamEyeROpen', eyeOpen);
        setParam('ParamEyeBallX', lookX * 0.85);
        setParam('ParamEyeBallY', lookY * 0.7);
        setParam('ParamMouthOpenY', mouthOpen);
        setParam('ParamMouthForm', mouthForm);
        model.update();

        const aspect = canvas.width / Math.max(1, canvas.height);
        const unitScale = Math.min(1.92 / modelH, (1.92 * aspect) / modelW);
        const sx = unitScale / aspect;
        const sy = unitScale;
        gl.uniform2f(uScale, sx, sy);
        gl.uniform2f(uOffset, -modelCx * sx, -modelCy * sy);

        gl.bindFramebuffer(gl.FRAMEBUFFER, null);
        gl.viewport(0, 0, canvas.width, canvas.height);
        gl.clearColor(0, 0, 0, 0);
        gl.clear(gl.COLOR_BUFFER_BIT);
        gl.enable(gl.BLEND);
        gl.disable(gl.CULL_FACE);

        const cFlags = drawables.constantFlags || [];
        const maskCounts = drawables.maskCounts || [];
        const masks = drawables.masks || [];
        orderIdx.sort((a, b) => drawables.renderOrders[a] - drawables.renderOrders[b]);
        let drewMain = 0;
        for (let k = 0; k < orderIdx.length; k++) {
          const i = orderIdx[k];
          const op = drawables.opacities[i];
          if (op <= 0.004 || !(drawables.dynamicFlags[i] & 1)) continue;

          const cf = cFlags[i] || 0;
          const mc = maskCounts[i] || 0;
          if (mc > 0) {
            const maskList = masks[i];
            if (!maskList || maskList.length < mc || !maskSupported || !maskFbo) {
              fail('mask resources or framebuffer invalid');
              return;
            }
            // 先将 TEXTURE1 切换为 1x1 占位纹理再绑定 maskFbo，杜绝 feedback loop
            gl.activeTexture(gl.TEXTURE1);
            gl.bindTexture(gl.TEXTURE_2D, dummyMaskTex);
            gl.bindFramebuffer(gl.FRAMEBUFFER, maskFbo);
            gl.viewport(0, 0, maskW, maskH);
            gl.clearColor(0, 0, 0, 0);
            gl.clear(gl.COLOR_BUFFER_BIT);
            gl.uniform1i(uUseMask, 0);
            gl.blendFuncSeparate(gl.ONE, gl.ONE_MINUS_SRC_ALPHA, gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
            for (let m = 0; m < mc; m++) {
              const mi = maskList[m];
              if (mi < 0 || mi >= drawables.count || drawOne(mi) !== 'ok') {
                fail('mask drawable invalid: ' + mi);
                return;
              }
            }

            gl.bindFramebuffer(gl.FRAMEBUFFER, null);
            gl.viewport(0, 0, canvas.width, canvas.height);
            gl.activeTexture(gl.TEXTURE1);
            gl.bindTexture(gl.TEXTURE_2D, maskTex);
            gl.uniform1i(uUseMask, 1);
            gl.uniform1i(uInvertMask, isInvertedMask(cf) ? 1 : 0);
            gl.uniform2f(uViewport, canvas.width, canvas.height);
          } else {
            gl.activeTexture(gl.TEXTURE1);
            gl.bindTexture(gl.TEXTURE_2D, dummyMaskTex);
            gl.uniform1i(uUseMask, 0);
          }

          if (isAdditive(cf)) {
            gl.blendFuncSeparate(gl.ONE, gl.ONE, gl.ZERO, gl.ONE);
          } else if (isMultiplicative(cf)) {
            gl.blendFuncSeparate(gl.DST_COLOR, gl.ONE_MINUS_SRC_ALPHA, gl.ZERO, gl.ONE);
          } else {
            gl.blendFuncSeparate(gl.ONE, gl.ONE_MINUS_SRC_ALPHA, gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
          }
          const mainRes = drawOne(i);
          if (mainRes === 'err') {
            fail('main drawable missing texture or buffer: ' + i);
            return;
          }
          if (mainRes === 'ok') drewMain++;
        }

        if (!notifiedReady) {
          const glErr = gl.getError();
          if (drewMain <= 0 || glErr !== gl.NO_ERROR) {
            fail('first frame invalid: drew=' + drewMain + ' glErr=' + glErr);
            return;
          }
          notifiedReady = true;
          try { window.LenaNativeBridge && window.LenaNativeBridge.onReady(); } catch(e){}
        }
        requestAnimationFrame(frame);
      } catch (err) {
        fail(err && err.message ? err.message : String(err));
      }
    };
    requestAnimationFrame(frame);
  } catch (err) {
    fail(err && err.message ? err.message : String(err));
  }
})();
</script>
</body>
</html>
""".trimIndent()
