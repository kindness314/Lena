package com.lena.study.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.util.Base64
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ServiceWorkerClient
import android.webkit.ServiceWorkerController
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
import com.lena.study.core.Live2dMotionEngine
import com.lena.study.core.Live2dMotionPose
import com.lena.study.core.Live2dMotionProfile
import com.lena.study.core.Live2dSceneClassifier
import com.lena.study.core.Live2dWeatherKind
import com.lena.study.core.clampEllipticalGaze
import com.lena.study.core.computeEyeRenderWeights
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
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

        var lastEmitMs = 0L
        var lastEmittedX = 0f
        var lastEmittedY = 0f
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
                if (!rawX.isFinite() || !rawY.isFinite()) return
                if (baseX.isNaN()) {
                    baseX = rawX
                    baseY = rawY
                } else {
                    baseX += (rawX - baseX) * 0.008f
                    baseY += (rawY - baseY) * 0.008f
                }
                val targetX = (rawX - baseX).takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f
                val targetY = (rawY - baseY).takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f
                smoothX += (targetX - smoothX) * 0.12f
                smoothY += (targetY - smoothY) * 0.12f
                if (!smoothX.isFinite() || !smoothY.isFinite()) {
                    smoothX = 0f
                    smoothY = 0f
                    return
                }
                // 静止死区 + 33ms 节流，消除 50Hz 微抖动导致的整页无意义高频重组
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastEmitMs < 33L) return
                if (abs(smoothX - lastEmittedX) < 0.015f && abs(smoothY - lastEmittedY) < 0.015f) return
                lastEmitMs = nowMs
                lastEmittedX = smoothX
                lastEmittedY = smoothY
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

private data class Live2dRigLayer(
    val bitmap: Bitmap,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
)

private data class Live2dEyeGazeLayers(
    val sclera: Live2dRigLayer,
    val iris: Live2dRigLayer,
    val frame: Live2dRigLayer,
    val maxShiftX: Float,
    val maxShiftY: Float,
) {
    fun isHealthy(): Boolean =
        !sclera.bitmap.isRecycled && !iris.bitmap.isRecycled && !frame.bitmap.isRecycled

    fun byteCount(): Int =
        sclera.bitmap.allocationByteCount + iris.bitmap.allocationByteCount + frame.bitmap.allocationByteCount
}

private data class Live2dBlushMeta(
    val leftX: Float,
    val leftY: Float,
    val rightX: Float,
    val rightY: Float,
    val radiusX: Float,
    val radiusY: Float,
    val maxAlpha: Float,
)

private data class LoadedLive2dRig(
    val id: String,
    val canvasW: Float,
    val canvasH: Float,
    val neckPivotX: Float,
    val neckPivotY: Float,
    val body: Live2dRigLayer,
    val head: Live2dRigLayer,
    val eyesHalf: Live2dRigLayer,
    val eyesClosed: Live2dRigLayer,
    val mouthMid: Live2dRigLayer,
    val mouthOpen: Live2dRigLayer,
    val hairBack: Live2dRigLayer? = null,
    val eyesGaze: Live2dEyeGazeLayers? = null,
    val blush: Live2dBlushMeta? = null,
    val motionProfile: Live2dMotionProfile = Live2dMotionProfile(),
    // 预计算全部五官差分在 head 局部坐标系下的联合保护区（含网格单元插值缓冲），确保发梢变形 0.00px 侵入五官/眼镜
    val faceGuardU0: Float,
    val faceGuardU1: Float,
    val faceGuardV0: Float,
    val faceGuardV1: Float,
) {
    fun isHealthy(): Boolean =
        !body.bitmap.isRecycled &&
            !head.bitmap.isRecycled &&
            !eyesHalf.bitmap.isRecycled &&
            !eyesClosed.bitmap.isRecycled &&
            !mouthMid.bitmap.isRecycled &&
            !mouthOpen.bitmap.isRecycled &&
            (hairBack == null || !hairBack.bitmap.isRecycled) &&
            (eyesGaze == null || eyesGaze.isHealthy())

    fun estimatedByteCount(): Int {
        var total = body.bitmap.allocationByteCount +
            head.bitmap.allocationByteCount +
            eyesHalf.bitmap.allocationByteCount +
            eyesClosed.bitmap.allocationByteCount +
            mouthMid.bitmap.allocationByteCount +
            mouthOpen.bitmap.allocationByteCount
        hairBack?.let { total += it.bitmap.allocationByteCount }
        eyesGaze?.let { total += it.byteCount() }
        return total.coerceAtLeast(1024)
    }
}

private object Live2dRigCache {
    // 按真实解码像素字节预算（16 MiB）管理 16 套 2.5D 多层骨骼包，严防快速切角色触发峰值 OOM
    private const val MAX_CACHE_BYTES = 16 * 1024 * 1024
    private val cache = object : LruCache<String, LoadedLive2dRig>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: LoadedLive2dRig): Int = value.estimatedByteCount()
    }

    fun get(id: String): LoadedLive2dRig? = synchronized(cache) {
        cache.get(id)?.takeIf { it.isHealthy() }
    }

    fun put(id: String, rig: LoadedLive2dRig) = synchronized(cache) {
        cache.put(id, rig)
    }

    fun clear() = synchronized(cache) {
        cache.evictAll()
    }
}

/** 响应系统低内存回收，释放 16 MiB Live2D 骨骼解码位图缓存。 */
internal fun clearLive2dRigCache() {
    Live2dRigCache.clear()
}

private fun decodeAssetBitmap(context: Context, assetPath: String): Bitmap? = runCatching {
    context.assets.open(assetPath).use { stream ->
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inScaled = false
        }
        BitmapFactory.decodeStream(stream, null, opts)
    }
}.getOrNull()

private fun parseRigLayer(
    context: Context,
    baseDir: String,
    obj: JSONObject?,
    canvasW: Float,
    canvasH: Float,
): Live2dRigLayer? {
    if (obj == null) return null
    val file = obj.optString("file", "").trim()
    if (file.isEmpty() || file.contains('/') || file.contains('\\') || file.contains("..")) return null
    val box = obj.optJSONArray("box") ?: return null
    if (box.length() < 4) return null
    val x = box.optDouble(0, -1.0).toFloat()
    val y = box.optDouble(1, -1.0).toFloat()
    val w = box.optDouble(2, 0.0).toFloat()
    val h = box.optDouble(3, 0.0).toFloat()
    if (w <= 1f || h <= 1f || x < 0f || y < 0f || x + w > canvasW + 2f || y + h > canvasH + 2f) return null
    val bmp = decodeAssetBitmap(context, "$baseDir/$file") ?: return null
    return Live2dRigLayer(bmp, x, y, w, h)
}

private fun loadBundledLive2dRig(context: Context, rigId: String): LoadedLive2dRig? {
    Live2dRigCache.get(rigId)?.let { return it }
    val baseDir = "art/story/live2d_rigs/$rigId"
    val jsonText = runCatching {
        context.assets.open("$baseDir/rig.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull() ?: return null
    val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
    val canvasArr = root.optJSONArray("canvas") ?: return null
    val pivotArr = root.optJSONArray("neckPivot") ?: return null
    if (canvasArr.length() < 2 || pivotArr.length() < 2) return null
    val canvasW = canvasArr.optDouble(0, 0.0).toFloat()
    val canvasH = canvasArr.optDouble(1, 0.0).toFloat()
    val neckX = pivotArr.optDouble(0, 0.5).toFloat().coerceIn(0.1f, 0.9f)
    val neckY = pivotArr.optDouble(1, 0.35).toFloat().coerceIn(0.1f, 0.85f)
    if (canvasW < 64f || canvasH < 64f) return null

    val body = parseRigLayer(context, baseDir, root.optJSONObject("body"), canvasW, canvasH) ?: return null
    val head = parseRigLayer(context, baseDir, root.optJSONObject("head"), canvasW, canvasH) ?: return null
    val patches = root.optJSONObject("patches") ?: return null
    // 统一 6 层完整性契约：任一必需五官差分缺失或解码失败时整体回退至超清单层立绘，严禁静默丢失眨眼或口型
    val eyesHalf = parseRigLayer(context, baseDir, patches.optJSONObject("eyes_half"), canvasW, canvasH) ?: return null
    val eyesClosed = parseRigLayer(context, baseDir, patches.optJSONObject("eyes_closed"), canvasW, canvasH) ?: return null
    val mouthMid = parseRigLayer(context, baseDir, patches.optJSONObject("mouth_mid"), canvasW, canvasH) ?: return null
    val mouthOpen = parseRigLayer(context, baseDir, patches.optJSONObject("mouth_open"), canvasW, canvasH) ?: return null

    // 可选 2.5D 后发景深层 hair_back.webp
    val hairBack = parseRigLayer(context, baseDir, root.optJSONObject("hair_back"), canvasW, canvasH)

    // 可选 9×9 质检眼球三明治追踪层 eyes_gaze（三层全齐才启用，任一缺失则干净跳过）
    val eyesGaze = root.optJSONObject("eyes_gaze")?.let { eg ->
        val sclera = parseRigLayer(context, baseDir, eg.optJSONObject("sclera"), canvasW, canvasH)
        val iris = parseRigLayer(context, baseDir, eg.optJSONObject("iris"), canvasW, canvasH)
        val frame = parseRigLayer(context, baseDir, eg.optJSONObject("frame"), canvasW, canvasH)
        val shiftArr = eg.optJSONArray("maxShiftPx")
        val sx = shiftArr?.optDouble(0, 0.0)?.toFloat()?.coerceIn(0f, 8f) ?: 0f
        val sy = shiftArr?.optDouble(1, 0.0)?.toFloat()?.coerceIn(0f, 6f) ?: 0f
        if (sclera != null && iris != null && frame != null && sx > 0.5f && sy > 0.5f) {
            Live2dEyeGazeLayers(sclera, iris, frame, sx, sy)
        } else null
    }

    // 可选脸颊腮红几何元数据
    val blush = root.optJSONObject("blush")?.let { bl ->
        val leftArr = bl.optJSONArray("left")
        val rightArr = bl.optJSONArray("right")
        val radArr = bl.optJSONArray("radius")
        if (leftArr != null && rightArr != null && radArr != null && leftArr.length() >= 2 && rightArr.length() >= 2 && radArr.length() >= 2) {
            Live2dBlushMeta(
                leftX = leftArr.optDouble(0, 0.0).toFloat(),
                leftY = leftArr.optDouble(1, 0.0).toFloat(),
                rightX = rightArr.optDouble(0, 0.0).toFloat(),
                rightY = rightArr.optDouble(1, 0.0).toFloat(),
                radiusX = radArr.optDouble(0, 22.0).toFloat().coerceIn(8f, 90f),
                radiusY = radArr.optDouble(1, 11.0).toFloat().coerceIn(4f, 60f),
                maxAlpha = bl.optDouble("maxAlpha", 0.16).toFloat().coerceIn(0.05f, 0.28f),
            )
        } else null
    }

    // 可选角色个体运动性格参数
    val motionProfile = root.optJSONObject("motionProfile")?.let { mp ->
        val idleArr = mp.optJSONArray("idleIntervalMs")
        val idleMinSec = ((idleArr?.optDouble(0, 5200.0) ?: 5200.0) / 1000.0).toFloat().coerceIn(3.5f, 12f)
        val idleMaxSec = ((idleArr?.optDouble(1, 8800.0) ?: 8800.0) / 1000.0).toFloat().coerceAtLeast(idleMinSec + 1f)
        Live2dMotionProfile(
            gestureAmplitude = mp.optDouble("gestureAmplitude", 1.0).toFloat().coerceIn(0.65f, 1.25f),
            gestureSpeed = mp.optDouble("gestureSpeed", 1.0).toFloat().coerceIn(0.75f, 1.35f),
            gazeActivity = mp.optDouble("gazeActivity", 0.85).toFloat().coerceIn(0.3f, 1.2f),
            idleIntervalMinSec = idleMinSec,
            idleIntervalMaxSec = idleMaxSec,
            hairLag = mp.optDouble("hairLag", 1.0).toFloat().coerceIn(0.4f, 1.4f),
            speechExpressiveness = mp.optDouble("speechExpressiveness", 0.9).toFloat().coerceIn(0.5f, 1.2f),
            headTiltBias = mp.optDouble("headTiltBias", 0.0).toFloat().coerceIn(-2.5f, 2.5f),
        )
    } ?: Live2dMotionProfile()

    // 根据本套立绘真实五官差分包围盒（含眼球三明治区域）计算刚性保护区，确保发梢滞后 0.00px 侵入五官/眼镜
    val allPatches = buildList {
        add(eyesHalf)
        add(eyesClosed)
        add(mouthMid)
        add(mouthOpen)
        eyesGaze?.let { add(it.frame) }
    }
    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    for (p in allPatches) {
        if (p.x < minX) minX = p.x
        if (p.y < minY) minY = p.y
        if (p.x + p.w > maxX) maxX = p.x + p.w
        if (p.y + p.h > maxY) maxY = p.y + p.h
    }
    val cellMarginU = 0.14f
    val cellMarginV = 0.14f
    val guardU0 = (((minX - head.x) / head.w) - cellMarginU).coerceIn(0f, 1f)
    val guardU1 = (((maxX - head.x) / head.w) + cellMarginU).coerceIn(0f, 1f)
    val guardV0 = (((minY - head.y) / head.h) - cellMarginV).coerceIn(0f, 1f)
    val guardV1 = (((maxY - head.y) / head.h) + cellMarginV).coerceIn(0f, 1f)

    val rig = LoadedLive2dRig(
        id = rigId,
        canvasW = canvasW,
        canvasH = canvasH,
        neckPivotX = neckX,
        neckPivotY = neckY,
        body = body,
        head = head,
        eyesHalf = eyesHalf,
        eyesClosed = eyesClosed,
        mouthMid = mouthMid,
        mouthOpen = mouthOpen,
        hairBack = hairBack,
        eyesGaze = eyesGaze,
        blush = blush,
        motionProfile = motionProfile,
        faceGuardU0 = guardU0,
        faceGuardU1 = guardU1,
        faceGuardV0 = guardV0,
        faceGuardV1 = guardV1,
    )
    Live2dRigCache.put(rigId, rig)
    return rig
}

private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private class EnvTintShaderCache {
    var weatherKind: Live2dWeatherKind = Live2dWeatherKind.NONE
    var top: Float = Float.NaN
    var bottom: Float = Float.NaN
    var shader: LinearGradient? = null
}

/**
 * Live2D Pro 核 A v2 · 全角色 16 套 2.5D 多层骨骼立绘 + 确定性动作编排物理引擎（60fps 原生硬件加速）：
 * 1. Pass 0 绘制独立后发景深层 `hair_back.webp`（置于身体后方，以反向视差营造 2.5D 立体深度）；
 * 2. Pass 1 绘制独立身体层 `body.webp`（胸腔自然呼吸起伏 + 肩部重心反向微转 + 下摆弹簧阻尼微摆）；
 * 3. Pass 2 在共享权威面部坐标系 `M_face` 内绘制 `head.webp`（五官/眼镜刚性保护 0.00px 畸变）+ 害羞腮红 + 9×9 质检眼球三明治追踪（眨眼时严格替换消除双瞳重影）+ 3 阶手绘眨眼 + 3 阶真实 TTS 口型；
 * 4. Pass 3 在紧边界离屏层内施加单次克制 `SRC_ATOP` 场景环境光染色（3%–8%），绝不破坏透明轮廓或造成叠层暗斑。
 */
@Composable
fun Live2dMeshStandee(
    modelData: Any,
    cacheKey: String,
    mood: String,
    isSpeaking: Boolean,
    parallaxState: State<Offset>,
    onDecoded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    spriteRelPath: String? = null,
    speechMouthLevelFlow: StateFlow<Float>? = null,
    weatherKind: Live2dWeatherKind = Live2dWeatherKind.NONE,
    beatKey: String = "",
    beatText: String = "",
) {
    val context = LocalContext.current
    var loadedRig by remember { mutableStateOf<LoadedLive2dRig?>(null) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loadedKey by remember { mutableStateOf("") }
    var activeCharacterKey by remember { mutableStateOf("") }
    var entryStartNs by remember { mutableLongStateOf(0L) }
    val latestOnDecoded by rememberUpdatedState(onDecoded)
    val motionEngine = remember { Live2dMotionEngine(seed = 2026) }
    // 记录最近一帧立绘的精确身体与面部绘制矩阵及布局缩放，供触摸点完整矩阵逆变换精准区分头/身/透明空白
    val lastLayoutBounds = remember { floatArrayOf(0f, 0f, 1f, 0f) } // baseLeft, baseTop, scale, headAnchorBreathDy
    val lastBodyMatrix = remember { Matrix() }
    val lastFaceMatrix = remember { Matrix() }
    val touchInvMatrix = remember { Matrix() }
    val touchPointBuf = remember { FloatArray(2) }
    var rigLoadEpoch by remember { mutableIntStateOf(0) }

    LaunchedEffect(cacheKey, modelData, spriteRelPath) {
        val rigId = Live2dSceneClassifier.bundledRigIdForSprite(spriteRelPath)
        val rig = if (rigId != null) {
            withContext(Dispatchers.IO) { loadBundledLive2dRig(context, rigId) }
        } else {
            null
        }
        if (rig != null && rig.isHealthy()) {
            val switchedChar = activeCharacterKey != rig.id
            activeCharacterKey = rig.id
            loadedRig = rig
            bitmap = null
            loadedKey = cacheKey
            entryStartNs = System.nanoTime()
            if (switchedChar) {
                motionEngine.resetForCharacter(rig.motionProfile)
            } else {
                motionEngine.setProfile(rig.motionProfile)
            }
            rigLoadEpoch += 1
            latestOnDecoded(true)
            return@LaunchedEffect
        }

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
            val charKey = spriteRelPath?.trim().orEmpty().ifEmpty { cacheKey }
            val switchedChar = activeCharacterKey != charKey
            activeCharacterKey = charKey
            loadedRig = null
            bitmap = decoded
            loadedKey = cacheKey
            entryStartNs = System.nanoTime()
            if (switchedChar) {
                motionEngine.resetForCharacter(Live2dMotionProfile())
            } else {
                motionEngine.setProfile(Live2dMotionProfile())
            }
            rigLoadEpoch += 1
            latestOnDecoded(true)
        } else {
            loadedRig = null
            bitmap = null
            loadedKey = ""
            latestOnDecoded(false)
        }
    }

    // 剧情节拍 / 情绪切换或新角色 rig 复位就绪后派发编排动作（beatKey 去重 + 角色级冷却）
    LaunchedEffect(beatKey, mood, beatText, rigLoadEpoch) {
        if (loadedKey != cacheKey) return@LaunchedEffect
        if (beatKey.isNotBlank() || mood.isNotBlank()) {
            motionEngine.onBeat(beatKey.ifBlank { "$cacheKey:$mood" }, mood, beatText)
        }
    }

    var animTimeSec by remember { mutableFloatStateOf(0f) }
    var smoothedMouthLevel by remember { mutableFloatStateOf(0f) }
    var currentPose by remember { mutableStateOf(Live2dMotionPose()) }

    val latestSpeaking by rememberUpdatedState(isSpeaking)
    val latestSpeechFlow by rememberUpdatedState(speechMouthLevelFlow)
    val latestParallaxState by rememberUpdatedState(parallaxState)
    val latestMood by rememberUpdatedState(mood)

    LaunchedEffect(Unit) {
        var firstNs = 0L
        var lastNs = 0L

        while (true) {
            withFrameNanos { frameNs ->
                if (firstNs == 0L) {
                    firstNs = frameNs
                    lastNs = frameNs
                }
                val dt = ((frameNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.04f)
                lastNs = frameNs
                val t = (frameNs - firstNs) / 1_000_000_000f
                animTimeSec = t

                // 由 TtsManager 实时输出的 PCM RMS 能量 / onRangeStart 词边界驱动真实口型，直接无锁读取 StateFlow.value 零重组
                val rawMouth = if (latestSpeaking) (latestSpeechFlow?.value ?: 0f).coerceIn(0f, 1f) else 0f
                val mouthRate = if (rawMouth > smoothedMouthLevel) 22f else 15f
                smoothedMouthLevel += (rawMouth - smoothedMouthLevel) * (dt * mouthRate).coerceIn(0f, 1f)

                val p = latestParallaxState.value
                currentPose = motionEngine.step(
                    dt = dt,
                    mood = latestMood,
                    parallaxX = p.x,
                    parallaxY = p.y,
                    mouthLevel = smoothedMouthLevel,
                    isSpeaking = latestSpeaking,
                )
            }
        }
    }

    val bodyCols = 10
    val bodyRows = 18
    val bodyVerts = remember { FloatArray((bodyCols + 1) * (bodyRows + 1) * 2) }
    val headCols = 10
    val headRows = 10
    val headVerts = remember { FloatArray((headCols + 1) * (headRows + 1) * 2) }

    val fallbackCols = 12
    val fallbackRows = 22
    val fallbackVerts = remember { FloatArray((fallbackCols + 1) * (fallbackRows + 1) * 2) }

    val layerPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    }
    val patchPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    }
    val blushPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                0f,
                0f,
                1f,
                android.graphics.Color.argb(255, 255, 126, 146),
                android.graphics.Color.argb(0, 255, 126, 146),
                Shader.TileMode.CLAMP,
            )
        }
    }
    val envTintPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        }
    }
    val envTintCache = remember { EnvTintShaderCache() }
    val patchRect = remember { RectF() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // 非消费式观测按下坐标并通过实际绘制矩阵逆变换精准区分头部/身体/透明空白区
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                    val rigNow = loadedRig
                    val scaleNow = lastLayoutBounds[2]
                    if (rigNow != null && scaleNow > 0.001f) {
                        val bLeft = lastLayoutBounds[0]
                        val bTop = lastLayoutBounds[1]
                        val headBreathDy = lastLayoutBounds[3]
                        // 1. 优先用 M_face 逆矩阵测试是否命中头部包围盒
                        var hitHead = false
                        var headSideHint = 0f
                        if (lastFaceMatrix.invert(touchInvMatrix)) {
                            touchPointBuf[0] = down.position.x
                            touchPointBuf[1] = down.position.y
                            touchInvMatrix.mapPoints(touchPointBuf)
                            val rx = (touchPointBuf[0] - bLeft) / scaleNow
                            val ry = (touchPointBuf[1] - (bTop + headBreathDy)) / scaleNow
                            val hb = rigNow.head
                            if (rx >= hb.x - 14f && rx <= hb.x + hb.w + 14f && ry >= hb.y - 14f && ry <= hb.y + hb.h + 10f) {
                                hitHead = true
                                headSideHint = ((rx / rigNow.canvasW) - 0.5f) * 2f
                            }
                        }
                        if (hitHead) {
                            motionEngine.triggerTouch(isHeadZone = true, sideHint = headSideHint)
                        } else if (lastBodyMatrix.invert(touchInvMatrix)) {
                            // 2. 用 M_body 逆矩阵测试是否命中身体包围盒；落于透明空白区时不误触发角色回弹
                            touchPointBuf[0] = down.position.x
                            touchPointBuf[1] = down.position.y
                            touchInvMatrix.mapPoints(touchPointBuf)
                            val bxRig = (touchPointBuf[0] - bLeft) / scaleNow
                            val byRig = (touchPointBuf[1] - bTop) / scaleNow
                            val bb = rigNow.body
                            if (bxRig >= bb.x - 10f && bxRig <= bb.x + bb.w + 10f && byRig >= bb.y - 10f && byRig <= bb.y + bb.h + 10f) {
                                val sideHint = ((bxRig / rigNow.canvasW) - 0.5f) * 2f
                                motionEngine.triggerTouch(isHeadZone = false, sideHint = sideHint)
                            }
                        }
                    } else if (bitmap != null && size.width > 0 && size.height > 0) {
                        val nx = down.position.x / size.width
                        val ny = down.position.y / size.height
                        if (nx in 0.12f..0.88f && ny in 0.04f..0.98f) {
                            motionEngine.triggerTouch(isHeadZone = ny < 0.42f, sideHint = (nx - 0.5f) * 2f)
                        }
                    }
                }
            },
    ) {
        if (loadedKey != cacheKey || size.width <= 1f || size.height <= 1f) return@Canvas

        val t = animTimeSec
        val nowNs = System.nanoTime()
        val entryT = if (entryStartNs > 0L) ((nowNs - entryStartNs) / 260_000_000f).coerceIn(0f, 1f) else 1f
        val entryEase = 1f - (1f - entryT) * (1f - entryT) * (1f - entryT)
        val baseAlpha = (0.25f + 0.75f * entryEase).coerceIn(0f, 1f)

        val pose = currentPose
        val moodLower = mood.lowercase()
        val breathRate = when (moodLower) {
            "angry", "surprise" -> 2.10f
            "sad", "think" -> 1.32f
            else -> 1.62f
        }
        val breath = sin(t * breathRate)
        val mouthOpenLevel = smoothedMouthLevel.coerceIn(0f, 1f)
        val blinkAmount = pose.blink.coerceIn(0f, 1f)
        val parallax = parallaxState.value

        val rig = loadedRig
        if (rig != null && rig.isHealthy()) {
            val scale = minOf(size.width / rig.canvasW, size.height / rig.canvasH)
            val drawW = rig.canvasW * scale
            val drawH = rig.canvasH * scale
            val entryDy = (1f - entryEase) * drawH * 0.024f
            val baseLeft = (size.width - drawW) * 0.5f + parallax.x * size.width * 0.020f + pose.rootXNorm * drawW
            val baseTop = (size.height - drawH) + parallax.y * size.height * 0.010f + entryDy + pose.rootYNorm * drawH
            lastLayoutBounds[0] = baseLeft
            lastLayoutBounds[1] = baseTop
            lastLayoutBounds[2] = scale

            val bodyLayer = rig.body
            val bx = baseLeft + bodyLayer.x * scale
            val by = baseTop + bodyLayer.y * scale
            val bw = bodyLayer.w * scale
            val bh = bodyLayer.h * scale
            val neckBreathDy = -breath * drawH * 0.0072f
            val neckBodyV = ((rig.neckPivotY * rig.canvasH - bodyLayer.y) / bodyLayer.h).coerceIn(0f, 1f)
            val headAnchorBreathDy = neckBreathDy * (1f - neckBodyV)

            var bPtr = 0
            for (r in 0..bodyRows) {
                val v = r.toFloat() / bodyRows.toFloat()
                val upperW = (1f - v).coerceIn(0f, 1f)
                val chestBell = sin((v.coerceIn(0.05f, 0.72f) - 0.05f) / 0.67f * PI.toFloat()).coerceAtLeast(0f)
                val hemW = ((v - 0.42f) / 0.58f).coerceIn(0f, 1f)
                val breathDy = neckBreathDy * upperW
                val hemDx = pose.coatSwayNorm * drawW * 0.0068f * hemW * hemW

                for (c in 0..bodyCols) {
                    val u = c.toFloat() / bodyCols.toFloat()
                    val du = u - 0.5f
                    val edgeW = ((abs(du) - 0.12f) / 0.38f).coerceIn(0f, 1f)
                    val chestDx = du * breath * bw * 0.011f * chestBell
                    val swayDx = hemDx * (0.45f + 0.55f * edgeW)

                    bodyVerts[bPtr++] = bx + u * bw + chestDx + swayDx
                    bodyVerts[bPtr++] = by + v * bh + breathDy
                }
            }

            // 在紧边界单次离屏 saveLayer 内完成整人合成与克制 SRC_ATOP 环境光染色（仅入场或有场景天气时开启，绝无叠层暗斑或边缘光晕）
            layerPaint.alpha = 255
            val useEnvGrade = weatherKind != Live2dWeatherKind.NONE
            val useEntryLayer = baseAlpha < 0.995f
            val useOffscreenLayer = useEnvGrade || useEntryLayer
            drawIntoCanvas { canvas ->
                val nc = canvas.nativeCanvas
                val layerLeft = (baseLeft - drawW * 0.08f).coerceAtLeast(0f)
                val layerTop = (baseTop - drawH * 0.05f).coerceAtLeast(0f)
                val layerRight = (baseLeft + drawW * 1.08f).coerceAtMost(size.width)
                val layerBottom = (baseTop + drawH * 1.04f).coerceAtMost(size.height)
                val layerSaveCount = if (useOffscreenLayer) {
                    nc.saveLayerAlpha(
                        layerLeft,
                        layerTop,
                        layerRight,
                        layerBottom,
                        (255f * baseAlpha).toInt().coerceIn(0, 255),
                    )
                } else {
                    -1
                }

                val bodyAnchorX = bx + bw * 0.5f
                val bodyAnchorY = by + bh
                val pivotX = baseLeft + rig.neckPivotX * drawW
                val pivotY = baseTop + rig.neckPivotY * drawH + headAnchorBreathDy
                val headShiftX = pose.headYaw * drawW * 0.0068f
                val headShiftY = pose.headPitch * drawH * 0.0085f

                // 记录精确身体矩阵与面部权威矩阵供触摸逆变换使用
                lastLayoutBounds[3] = headAnchorBreathDy
                lastBodyMatrix.reset()
                lastBodyMatrix.postRotate(pose.bodyRollDeg, bodyAnchorX, bodyAnchorY)
                lastFaceMatrix.set(lastBodyMatrix)
                lastFaceMatrix.preTranslate(pivotX + headShiftX, pivotY + headShiftY)
                lastFaceMatrix.preRotate(pose.headRollDeg)
                lastFaceMatrix.preTranslate(-pivotX, -pivotY)

                // 身体轻微重心旋转（头部与后发共同继承此重心枢轴）
                nc.save()
                nc.rotate(pose.bodyRollDeg, bodyAnchorX, bodyAnchorY)

                // Pass 0: 2.5D 景深后发层（置于身体后方，以反向视差移动营造真实立体纵深）
                rig.hairBack?.let { hb ->
                    val hbShiftX = -pose.headYaw * drawW * 0.0040f + pose.hairLagDeg * drawW * 0.0014f
                    val hbShiftY = -pose.headPitch * drawH * 0.0022f
                    nc.save()
                    nc.translate(pivotX + hbShiftX, pivotY + hbShiftY)
                    nc.rotate(pose.headRollDeg * 0.62f)
                    nc.translate(-pivotX, -pivotY)
                    val hbx = baseLeft + hb.x * scale
                    val hby = baseTop + hb.y * scale + headAnchorBreathDy
                    patchRect.set(hbx, hby, hbx + hb.w * scale, hby + hb.h * scale)
                    nc.drawBitmap(hb.bitmap, null, patchRect, layerPaint)
                    nc.restore()
                }

                // Pass 1: 独立身体层（含 30px 隐藏颈部延伸，彻底杜绝转头露黑缝）
                nc.drawBitmapMesh(bodyLayer.bitmap, bodyCols, bodyRows, bodyVerts, 0, null, 0, layerPaint)

                // Pass 2: 共享权威面部坐标系 M_face（head + blush + eyes_gaze + blink + mouth 0.00px 绝对对齐）
                nc.save()
                nc.translate(pivotX + headShiftX, pivotY + headShiftY)
                nc.rotate(pose.headRollDeg)
                nc.translate(-pivotX, -pivotY)

                val headLayer = rig.head
                val hx = baseLeft + headLayer.x * scale
                val hy = baseTop + headLayer.y * scale + headAnchorBreathDy
                val hw = headLayer.w * scale
                val hh = headLayer.h * scale

                var hPtr = 0
                for (r in 0..headRows) {
                    val v = r.toFloat() / headRows.toFloat()
                    val hairTipW = ((v - 0.50f) / 0.50f).coerceIn(0f, 1f)
                    for (c in 0..headCols) {
                        val u = c.toFloat() / headCols.toFloat()
                        val inFaceGuard = u >= rig.faceGuardU0 && u <= rig.faceGuardU1 &&
                            v >= rig.faceGuardV0 && v <= rig.faceGuardV1
                        val lagDx = if (inFaceGuard) {
                            0f
                        } else {
                            val sideHairW = when {
                                u < rig.faceGuardU0 -> ((rig.faceGuardU0 - u) / rig.faceGuardU0.coerceAtLeast(0.08f)).coerceIn(0f, 1f)
                                u > rig.faceGuardU1 -> ((u - rig.faceGuardU1) / (1f - rig.faceGuardU1).coerceAtLeast(0.08f)).coerceIn(0f, 1f)
                                else -> 0f
                            }
                            pose.hairLagDeg * drawW * 0.0020f * hairTipW * hairTipW * sideHairW
                        }
                        headVerts[hPtr++] = hx + u * hw + lagDx
                        headVerts[hPtr++] = hy + v * hh
                    }
                }
                nc.drawBitmapMesh(headLayer.bitmap, headCols, headRows, headVerts, 0, null, 0, layerPaint)

                // Pass 2a: 自然柔和双颊腮红（复用单位 RadialGradient + 矩阵缩放，零每帧对象分配）
                val blushMeta = rig.blush
                if (blushMeta != null && pose.blush > 0.015f) {
                    val blushAlpha = (255f * (pose.blush * blushMeta.maxAlpha).coerceIn(0f, 0.28f)).toInt()
                    if (blushAlpha > 2) {
                        val rx = (blushMeta.radiusX * scale).coerceAtLeast(2f)
                        val ry = (blushMeta.radiusY * scale).coerceAtLeast(1f)
                        blushPaint.alpha = blushAlpha
                        for (cheek in 0..1) {
                            val cx = baseLeft + (if (cheek == 0) blushMeta.leftX else blushMeta.rightX) * scale
                            val cy = baseTop + (if (cheek == 0) blushMeta.leftY else blushMeta.rightY) * scale + headAnchorBreathDy
                            nc.save()
                            nc.translate(cx, cy)
                            nc.scale(rx, ry)
                            nc.drawCircle(0f, 0f, 1f, blushPaint)
                            nc.restore()
                        }
                    }
                }

                fun drawPatch(patch: Live2dRigLayer, alphaFraction: Float, dxPx: Float = 0f, dyPx: Float = 0f) {
                    if (alphaFraction <= 0.01f) return
                    val a = (255f * alphaFraction.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
                    if (a <= 2) return
                    patchPaint.alpha = a
                    val px = baseLeft + patch.x * scale + dxPx
                    val py = baseTop + patch.y * scale + headAnchorBreathDy + dyPx
                    patchRect.set(px, py, px + patch.w * scale, py + patch.h * scale)
                    nc.drawBitmap(patch.bitmap, null, patchRect, patchPaint)
                }

                // Pass 2b & 2c: 严格互斥替换语义——眨眼切入前将虹膜平滑回中并以 100% 实色绘制三明治眼球；进入眨眼区间后完全停绘眼球层再绘 3 阶眼睑，0.00% 双瞳重影
                val eyeWeights = computeEyeRenderWeights(blinkAmount)
                val eg = rig.eyesGaze
                if (eg != null && eyeWeights.drawGaze) {
                    val (sxCanvas, syCanvas) = clampEllipticalGaze(pose.gazeX, pose.gazeY, eg.maxShiftX, eg.maxShiftY)
                    val dxCanvas = sxCanvas * eyeWeights.gazeRecenterScale
                    val dyCanvas = syCanvas * eyeWeights.gazeRecenterScale
                    if (abs(dxCanvas) > 0.05f || abs(dyCanvas) > 0.05f) {
                        drawPatch(eg.sclera, 1f)
                        drawPatch(eg.iris, 1f, dxPx = dxCanvas * scale, dyPx = dyCanvas * scale)
                        drawPatch(eg.frame, 1f)
                    }
                } else if (!eyeWeights.drawGaze) {
                    drawPatch(rig.eyesHalf, eyeWeights.eyesHalfAlpha)
                    drawPatch(rig.eyesClosed, eyeWeights.eyesClosedAlpha)
                }

                // Pass 2d: 真实手绘 3 阶 TTS 口型差分（闭 -> 半张 -> 全开）
                if (mouthOpenLevel > 0.04f) {
                    drawPatch(rig.mouthMid, smoothStep(0.08f, 0.44f, mouthOpenLevel))
                    drawPatch(rig.mouthOpen, smoothStep(0.44f, 0.84f, mouthOpenLevel))
                }

                nc.restore() // M_face
                nc.restore() // bodyRoll

                // Pass 3: 单次克制环境光染色（按天气与纵向边界缓存 LinearGradient，零每帧重建）
                if (useEnvGrade && layerSaveCount >= 0) {
                    val (topCol, botCol) = when (weatherKind) {
                        Live2dWeatherKind.RAIN -> 0x152A568C to 0x0D142642
                        Live2dWeatherKind.DUSK -> 0x16FFB066 to 0x0C8C3D30
                        Live2dWeatherKind.MIST -> 0x11C4DAEE to 0x0892A9BF
                        Live2dWeatherKind.DUST -> 0x10FFE2A8 to 0x06463826
                        Live2dWeatherKind.NONE -> 0 to 0
                    }
                    if (topCol != 0) {
                        val cachedShader = if (
                            envTintCache.shader != null &&
                            envTintCache.weatherKind == weatherKind &&
                            abs(envTintCache.top - layerTop) < 1f &&
                            abs(envTintCache.bottom - layerBottom) < 1f
                        ) {
                            envTintCache.shader!!
                        } else {
                            LinearGradient(
                                0f,
                                layerTop,
                                0f,
                                layerBottom,
                                topCol,
                                botCol,
                                Shader.TileMode.CLAMP,
                            ).also {
                                envTintCache.weatherKind = weatherKind
                                envTintCache.top = layerTop
                                envTintCache.bottom = layerBottom
                                envTintCache.shader = it
                            }
                        }
                        envTintPaint.shader = cachedShader
                        nc.drawRect(layerLeft, layerTop, layerRight, layerBottom, envTintPaint)
                    }
                }

                if (useOffscreenLayer && layerSaveCount >= 0) {
                    nc.restoreToCount(layerSaveCount)
                }
            }
            return@Canvas
        }

        // 清爽单层弹簧阻尼回退引擎（若资产解码异常时平滑兜底，零模糊五官网格挤压）
        val bmp = bitmap ?: return@Canvas
        if (bmp.isRecycled) return@Canvas

        val scale = minOf(size.width / bmp.width.toFloat(), size.height / bmp.height.toFloat())
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val entryDy = (1f - entryEase) * drawH * 0.026f
        val baseLeft = (size.width - drawW) * 0.5f + parallax.x * size.width * 0.022f + pose.rootXNorm * drawW
        val baseTop = (size.height - drawH) + parallax.y * size.height * 0.012f + pose.rootYNorm * drawH

        var ptr = 0
        for (r in 0..fallbackRows) {
            val v = r.toFloat() / fallbackRows.toFloat()
            val anchorWeight = (1f - v).coerceIn(0f, 1f)
            val upperWeight = ((0.80f - v) / 0.80f).coerceIn(0f, 1f)
            val headWeight = ((0.30f - v) / 0.30f).coerceIn(0f, 1f)
            val chestBell = sin((v.coerceIn(0.18f, 0.88f) - 0.18f) / 0.70f * PI.toFloat()).coerceAtLeast(0f)

            val breathDy = -breath * drawH * 0.0078f * upperWeight
            val speakNodDy = pose.headPitch * drawH * 0.012f * headWeight
            val headDx = (pose.headRollDeg * drawW * 0.0026f) * headWeight * headWeight
            val clothWave = (pose.coatSwayNorm * drawW * 0.0062f + sin(t * 1.95f - v * 2.8f) * drawW * 0.0042f)

            for (c in 0..fallbackCols) {
                val u = c.toFloat() / fallbackCols.toFloat()
                val du = u - 0.5f
                val edgeWeight = ((abs(du) - 0.22f) / 0.28f).coerceIn(0f, 1f)

                val chestExpandDx = du * breath * drawW * 0.010f * chestBell
                val clothDx = clothWave * edgeWeight * (0.30f + 0.70f * anchorWeight)
                val clothDy = cos(t * 1.95f - v * 2.8f) * drawH * 0.0018f * edgeWeight * anchorWeight

                fallbackVerts[ptr++] = baseLeft + u * drawW + headDx + chestExpandDx + clothDx
                fallbackVerts[ptr++] = baseTop + v * drawH + entryDy + breathDy + speakNodDy + clothDy
            }
        }

        layerPaint.alpha = (255f * baseAlpha).toInt().coerceIn(0, 255)
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawBitmapMesh(bmp, fallbackCols, fallbackRows, fallbackVerts, 0, null, 0, layerPaint)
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
    parallaxState: State<Offset>,
    modifier: Modifier = Modifier,
) {
    if (kind == Live2dWeatherKind.NONE) return

    val mistPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                0f,
                0f,
                1f,
                android.graphics.Color.argb(255, 230, 239, 248),
                android.graphics.Color.argb(0, 230, 239, 248),
                Shader.TileMode.CLAMP,
            )
        }
    }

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
        val parallax = parallaxState.value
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
                drawIntoCanvas { canvas ->
                    val nc = canvas.nativeCanvas
                    for ((idx, p) in particles.withIndex()) {
                        val drift = ((p.x + t * (0.018f + p.speed * 0.012f)) % 1.6f) - 0.3f
                        val bandY = h * (0.38f + idx * 0.12f) + py * (0.5f + idx * 0.15f)
                        val centerX = drift * w + px
                        val radius = (w * (0.55f + p.size * 0.25f)).coerceAtLeast(1f)
                        val a = (0.13f * p.alpha).coerceIn(0f, 1f)
                        mistPaint.alpha = (255f * a).toInt().coerceIn(0, 255)
                        nc.save()
                        nc.translate(centerX, bandY)
                        nc.scale(radius, radius)
                        nc.drawCircle(0f, 0f, 1f, mistPaint)
                        nc.restore()
                    }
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

internal class LenaNativeBridge(
    private val onReadyCb: () -> Unit,
    private val onErrorCb: () -> Unit,
) {
    private val readyFired = AtomicBoolean(false)
    private val errorFired = AtomicBoolean(false)

    @JavascriptInterface
    fun onReady() {
        if (readyFired.compareAndSet(false, true)) onReadyCb()
    }

    @JavascriptInterface
    fun onError(msg: String) {
        if (errorFired.compareAndSet(false, true)) onErrorCb()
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
    parallaxState: State<Offset>,
    visible: Boolean = true,
    onReady: () -> Unit = {},
    onFallbackToMesh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val webViewRef = remember { mutableStateOf<WebView?>(null) }
    var hostReady by remember(entry.id, coreRev) { mutableStateOf(false) }
    val latestOnReady by rememberUpdatedState(onReady)
    val latestFallback by rememberUpdatedState(onFallbackToMesh)
    val latestVisible by rememberUpdatedState(visible)
    val resolvedPaths by produceState<Pair<File?, File?>?>(initialValue = null, entry.id, coreRev) {
        value = withContext(Dispatchers.IO) {
            val dir = runCatching { manager.modelDir(entry.id).canonicalFile }.getOrNull()
            val core = runCatching { manager.coreJsFile()?.canonicalFile }.getOrNull()
            dir to core
        }
    }
    val modelDir = resolvedPaths?.first
    val coreJsFile = resolvedPaths?.second

    // 仅在可见且尚未首帧就绪时启动 8 秒降级保护，避免隐藏保活期间误判超时
    LaunchedEffect(entry.id, coreRev, visible, hostReady) {
        if (!visible || hostReady) return@LaunchedEffect
        delay(8_000L)
        if (!hostReady && latestVisible) {
            latestFallback()
        }
    }

    LaunchedEffect(resolvedPaths) {
        val paths = resolvedPaths ?: return@LaunchedEffect
        if (paths.first == null || paths.second == null) {
            latestFallback()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(entry.id, coreRev, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef.value ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> wv.onPause()
                Lifecycle.Event.ON_RESUME -> if (latestVisible) wv.onResume() else wv.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            webViewRef.value?.let { wv ->
                wv.onPause()
                wv.stopLoading()
                (wv.parent as? ViewGroup)?.removeView(wv)
                wv.destroy()
            }
            webViewRef.value = null
        }
    }

    // 隐藏保活：轮换说话人或进入 CG 时暂停渲染与隐藏图层，避免反复销毁/重建 Chromium WebGL 上下文
    LaunchedEffect(visible, lifecycleOwner) {
        val wv = webViewRef.value ?: return@LaunchedEffect
        wv.visibility = if (visible) View.VISIBLE else View.INVISIBLE
        if (visible && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            wv.onResume()
        } else {
            wv.onPause()
        }
    }

    val latestParallaxState by rememberUpdatedState(parallaxState)
    LaunchedEffect(hostReady, visible, mood, isSpeaking) {
        if (!hostReady || !visible) return@LaunchedEffect
        val safeMood = mood.replace(Regex("[^a-zA-Z0-9_-]"), "")
        val spk = if (isSpeaking) "true" else "false"
        var lastGx = Float.NaN
        var lastGy = Float.NaN
        while (true) {
            val wv = webViewRef.value
            val p = latestParallaxState.value
            val gx = p.x.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f
            val gy = p.y.takeIf { it.isFinite() }?.coerceIn(-1f, 1f) ?: 0f
            if (wv != null && (lastGx.isNaN() || abs(gx - lastGx) >= 0.01f || abs(gy - lastGy) >= 0.01f)) {
                lastGx = gx
                lastGy = gy
                wv.evaluateJavascript(
                    "window.__lenaLive2d && window.__lenaLive2d.setState('$safeMood', $spk, $gx, $gy);",
                    null,
                )
            }
            delay(40L)
        }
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
                        setGeolocationEnabled(false)
                        setSupportMultipleWindows(false)
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        cacheMode = WebSettings.LOAD_NO_CACHE
                        mediaPlaybackRequiresUserGesture = true
                    }
                    runCatching {
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(false)
                        cm.setAcceptThirdPartyCookies(this, false)
                    }
                    val cspNonce = ByteArray(16)
                        .also { SecureRandom().nextBytes(it) }
                        .let { Base64.encodeToString(it, Base64.NO_WRAP) }
                    val hostHtmlBytes = buildCubismHostHtml(cspNonce).toByteArray(Charsets.UTF_8)
                    addJavascriptInterface(
                        LenaNativeBridge(
                            onReadyCb = {
                                post {
                                    hostReady = true
                                    latestOnReady()
                                }
                            },
                            onErrorCb = {
                                post { latestFallback() }
                            },
                        ),
                        "LenaNativeBridge",
                    )
                    webChromeClient = object : WebChromeClient() {
                        override fun onConsoleMessage(cm: ConsoleMessage?): Boolean = true
                        override fun onJsAlert(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                            result?.cancel()
                            return true
                        }
                        override fun onJsConfirm(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                            result?.cancel()
                            return true
                        }
                        override fun onJsPrompt(
                            view: WebView?,
                            url: String?,
                            message: String?,
                            defaultValue: String?,
                            result: JsPromptResult?,
                        ): Boolean {
                            result?.cancel()
                            return true
                        }
                        override fun onJsBeforeUnload(view: WebView?, url: String?, message: String?, result: JsResult?): Boolean {
                            result?.cancel()
                            return true
                        }
                        override fun onPermissionRequest(request: PermissionRequest?) {
                            request?.deny()
                        }
                    }
                    runCatching {
                        ServiceWorkerController.getInstance().setServiceWorkerClient(
                            object : ServiceWorkerClient() {
                                override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse {
                                    return WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), "".byteInputStream())
                                }
                            },
                        )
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
                            return !(u.scheme == "https" && u.host == "live2d.local" && u.port == -1 && u.userInfo.isNullOrEmpty() && u.path == "/index.html")
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse {
                            val uri = request?.url
                                ?: return WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), "".byteInputStream())
                            if (uri.scheme != "https" || uri.host != "live2d.local" || uri.port != -1 || !uri.userInfo.isNullOrEmpty()) {
                                return WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", emptyMap(), "".byteInputStream())
                            }
                            val htmlHeaders = mapOf(
                                "Content-Security-Policy" to "sandbox allow-scripts; default-src 'none'; base-uri 'none'; form-action 'none'; object-src 'none'; frame-src 'none'; worker-src 'none'; child-src 'none'; script-src https://live2d.local/core/live2dcubismcore.min.js 'nonce-$cspNonce' 'wasm-unsafe-eval'; connect-src https://live2d.local; img-src https://live2d.local; style-src 'unsafe-inline'",
                                "X-Content-Type-Options" to "nosniff",
                            )
                            val assetHeaders = mapOf(
                                "Content-Security-Policy" to "default-src 'none'",
                                "Access-Control-Allow-Origin" to "*",
                                "X-Content-Type-Options" to "nosniff",
                            )
                            val path = uri.path.orEmpty()
                            return runCatching {
                                when {
                                    path == "/index.html" || path == "/" -> {
                                        WebResourceResponse("text/html", "utf-8", 200, "OK", htmlHeaders, hostHtmlBytes.inputStream())
                                    }
                                    path == "/config.json" -> {
                                        val cfg = JSONObject().put("modelJsonRelPath", entry.modelJsonRelPath.replace('\\', '/')).toString()
                                        WebResourceResponse("application/json", "utf-8", 200, "OK", assetHeaders, cfg.byteInputStream(Charsets.UTF_8))
                                    }
                                    path == "/core/live2dcubismcore.min.js" -> {
                                        val f = coreJsFile.takeIf { it.exists() && it.isFile }
                                            ?: return@runCatching WebResourceResponse("text/plain", "utf-8", 404, "Missing Core", emptyMap(), "".byteInputStream())
                                        WebResourceResponse("application/javascript", "utf-8", 200, "OK", assetHeaders, FileInputStream(f))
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
                                        WebResourceResponse(mime, null, 200, "OK", assetHeaders, FileInputStream(target))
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
            update = { wv ->
                wv.visibility = if (visible) View.VISIBLE else View.INVISIBLE
            },
        )
    }
}

private fun buildCubismHostHtml(cspNonce: String): String = """
<!doctype html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
<style>
html,body{margin:0;padding:0;width:100%;height:100%;overflow:hidden;background:transparent;}
canvas{width:100%;height:100%;display:block;pointer-events:none;}
</style>
<script nonce="$cspNonce">
(function(){
  for (const k of ['RTCPeerConnection','webkitRTCPeerConnection','mozRTCPeerConnection','WebSocket','EventSource','WebTransport','AudioContext','webkitAudioContext','speechSynthesis','open']) {
    try { Object.defineProperty(window, k, { value: undefined, writable: false, configurable: false }); } catch(e){}
  }
  try { Object.defineProperty(navigator, 'vibrate', { value: undefined, writable: false, configurable: false }); } catch(e){}
  const blockedTags = { iframe: 1, frame: 1, object: 1, embed: 1, script: 1 };
  const origCreate = Document.prototype.createElement;
  const origCreateNs = Document.prototype.createElementNS;
  const blockFn = function() { throw new Error('blocked'); };
  try {
    Object.defineProperty(Document.prototype, 'createElement', {
      value: function(tag) {
        if (blockedTags[String(tag || '').toLowerCase()]) throw new Error('blocked');
        return origCreate.apply(this, arguments);
      },
      writable: false, configurable: false
    });
    Object.defineProperty(Document.prototype, 'createElementNS', {
      value: function(ns, tag) {
        if (blockedTags[String(tag || '').toLowerCase()]) throw new Error('blocked');
        return origCreateNs.apply(this, arguments);
      },
      writable: false, configurable: false
    });
    for (const m of ['write', 'writeln']) {
      Object.defineProperty(Document.prototype, m, { value: blockFn, writable: false, configurable: false });
    }
    for (const m of ['insertAdjacentHTML']) {
      Object.defineProperty(Element.prototype, m, { value: blockFn, writable: false, configurable: false });
    }
    for (const p of ['innerHTML', 'outerHTML']) {
      Object.defineProperty(Element.prototype, p, { get: () => '', set: blockFn, configurable: false });
    }
    if (typeof Range !== 'undefined' && Range.prototype) {
      Object.defineProperty(Range.prototype, 'createContextualFragment', { value: blockFn, writable: false, configurable: false });
    }
  } catch(e){}
  if (typeof HTMLIFrameElement !== 'undefined' && HTMLIFrameElement.prototype) {
    for (const prop of ['contentWindow', 'contentDocument']) {
      try { Object.defineProperty(HTMLIFrameElement.prototype, prop, { get: () => null, configurable: false }); } catch(e){}
    }
  }
})();
</script>
<script src="https://live2d.local/core/live2dcubismcore.min.js" crossorigin="anonymous"></script>
</head>
<body>
<canvas id="c"></canvas>
<script nonce="$cspNonce">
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
        el.crossOrigin = 'anonymous';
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
    const MAX_DRAWABLES = 2048;
    const MAX_FRAME_MASK_DRAWS = 512;
    if (!drawables || !(drawables.count > 0) || drawables.count > MAX_DRAWABLES) {
      fail('drawables count out of bounds'); return;
    }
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
        let frameMaskDraws = 0;
        for (let k = 0; k < orderIdx.length; k++) {
          const i = orderIdx[k];
          const op = drawables.opacities[i];
          if (op <= 0.004 || !(drawables.dynamicFlags[i] & 1)) continue;

          const cf = cFlags[i] || 0;
          const mc = maskCounts[i] || 0;
          if (mc > 0) {
            frameMaskDraws += mc;
            if (frameMaskDraws > MAX_FRAME_MASK_DRAWS) {
              fail('frame mask draw budget exceeded');
              return;
            }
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
