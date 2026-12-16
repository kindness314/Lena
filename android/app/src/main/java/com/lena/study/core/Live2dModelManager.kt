package com.lena.study.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes
import java.util.UUID
import java.util.zip.ZipInputStream

enum class Live2dWeatherKind {
    NONE,
    RAIN,
    MIST,
    DUST,
    DUSK,
}

@Serializable
data class Live2dModelEntry(
    val id: String,
    val name: String,
    val modelJsonRelPath: String,
    val targetRole: String = "lena", // "lena" | "all"
    val hasMoc3: Boolean = true,
    val diskBytes: Long = 0L,
)

@Serializable
private data class Live2dCatalogMeta(
    val activeModelId: String? = null,
    val models: List<Live2dModelEntry> = emptyList(),
)

private sealed interface FileCheckResult<out T> {
    data object Missing : FileCheckResult<Nothing>
    data class Valid<T>(val value: T) : FileCheckResult<T>
    data object Corrupt : FileCheckResult<Nothing>
    data object IoError : FileCheckResult<Nothing>
}

private sealed interface FileStatResult {
    data object Missing : FileStatResult
    data class Regular(val size: Long) : FileStatResult
    data object IoError : FileStatResult
}

object Live2dSceneClassifier {
    /**
     * 按纯无人物二次元底图文件名自动匹配 Galgame 实时场景天气/光影粒子层：
     * - RAIN：雨夜南埠站、大雨街巷、雨夜玄关；
     * - MIST：晨雾渔港、阴天围墙长街、车站广场、船舱走道；
     * - DUST：教室、走廊、美术室、档案馆、调度室、温馨餐桌、礼堂、会议室、听证室、诊所、库房；
     * - DUSK：晚霞盐滩、落日船舷、红栏杆桥、临水木栈道、树影河道、咖啡馆、商铺街、校园操场、日间玄关。
     */
    fun classifyWeather(backdropFile: String): Live2dWeatherKind {
        val name = backdropFile.substringAfterLast('/').lowercase()
        return when {
            name.contains("rain") || name == "bg_letters_entry_night.webp" || name == "night.webp" ->
                Live2dWeatherKind.RAIN
            name.contains("harbor_mist") || name.contains("upper-road") || name == "station.webp" || name.contains("ship-corridor") ->
                Live2dWeatherKind.MIST
            name.contains("coast-dusk") || name.contains("ship-sunset") || name == "bridge.webp" ||
                name.contains("lake-park") || name.contains("bell-river") || name.contains("cafe") ||
                name.contains("shop") || name.contains("riverside") || name.contains("school-yard") ||
                name.contains("moon-school") || name == "bg_letters_entry_day.webp" || name == "day.webp" ->
                Live2dWeatherKind.DUSK
            name.isNotBlank() ->
                Live2dWeatherKind.DUST
            else ->
                Live2dWeatherKind.NONE
        }
    }

    /** 内置全角色 16 套 2.5D 多层骨骼 Live2D 立绘包白名单（含独立 body/head/可选 hair_back & eyes_gaze 与手绘眨眼/口型差分）。 */
    val BUNDLED_RIG_IDS: Set<String> = setOf(
        "lena_winter_neutral",
        "lena_winter_smile",
        "lena_winter_think",
        "lena_winter_sad",
        "lena_school_smile",
        "lena_school_think",
        "lena_casual_calm",
        "elder_woman_warm",
        "elder_woman_serious",
        "gentle_woman_calm",
        "gentle_woman_smile",
        "young_woman_bright",
        "senior_man_steady",
        "doctor_man_calm",
        "youth_boy_bright",
        "youth_boy_serious",
    )

    fun bundledRigIdForSprite(spriteRelPath: String?): String? {
        val raw = spriteRelPath?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val noQuery = raw.substringBefore('?').substringBefore('#')
        val fileName = noQuery.substringAfterLast('/')
        val stem = fileName.substringBeforeLast('.').lowercase()
        return stem.takeIf { it in BUNDLED_RIG_IDS }
    }
}

/**
 * 真实二阶弹簧阻尼物理振子（Hooke 定律半隐式欧拉积分），用于头部摆动、点触回弹、发丝与衣摆滞后惯性。
 */
class Live2dSpring1D(
    private val stiffness: Float,
    private val damping: Float,
    var value: Float = 0f,
    var velocity: Float = 0f,
) {
    fun step(target: Float, dt: Float): Float {
        if (dt <= 0f || !target.isFinite()) return value
        val safeDt = dt.coerceIn(0f, 0.04f)
        val accel = -stiffness * (value - target) - damping * velocity
        velocity = (velocity + accel * safeDt).coerceIn(-600f, 600f)
        value += velocity * safeDt
        if (!value.isFinite() || !velocity.isFinite()) {
            value = target.coerceIn(-100f, 100f)
            velocity = 0f
        }
        return value
    }

    fun impulse(deltaVelocity: Float) {
        if (deltaVelocity.isFinite()) {
            velocity = (velocity + deltaVelocity).coerceIn(-600f, 600f)
        }
    }

    fun reset(v: Float = 0f) {
        value = if (v.isFinite()) v else 0f
        velocity = 0f
    }
}

/** 角色个体运动性格参数（来自 rig.json v2 motionProfile，避免 16 位角色动作机械千人一面）。 */
data class Live2dMotionProfile(
    val gestureAmplitude: Float = 1.0f,
    val gestureSpeed: Float = 1.0f,
    val gazeActivity: Float = 0.85f,
    val idleIntervalMinSec: Float = 5.2f,
    val idleIntervalMaxSec: Float = 8.8f,
    val hairLag: Float = 1.0f,
    val speechExpressiveness: Float = 0.90f,
    val headTiltBias: Float = 0.0f,
)

enum class Live2dMotionKind(val durationSec: Float, val priority: Int) {
    NONE(0f, 0),
    HAPPY_HOP(0.68f, 60),
    SURPRISE_JUMP(0.56f, 60),
    THINK_TILT(0.92f, 60),
    SIGH_DROP(0.98f, 60),
    ANGRY_SHAKE(0.62f, 60),
    NOD(0.54f, 60),
    SHY_HEADPAT(1.18f, 80),
    BODY_RECOIL(0.56f, 80),
}

data class Live2dMotionPose(
    val rootXNorm: Float = 0f,
    val rootYNorm: Float = 0f,
    val bodyRollDeg: Float = 0f,
    val headYaw: Float = 0f,
    val headPitch: Float = 0f,
    val headRollDeg: Float = 0f,
    val gazeX: Float = 0f,
    val gazeY: Float = 0f,
    val blink: Float = 0f,
    val blush: Float = 0f,
    val hairLagDeg: Float = 0f,
    val coatSwayNorm: Float = 0f,
    val activeGesture: Live2dMotionKind = Live2dMotionKind.NONE,
)

/** 眼球追踪与 3 阶眨眼的严格互斥渲染权重契约：眨眼区间内 100% 停绘眼球层，杜绝半透明双瞳重影。 */
data class Live2dEyeRenderWeights(
    val drawGaze: Boolean,
    val gazeRecenterScale: Float,
    val eyesHalfAlpha: Float,
    val eyesClosedAlpha: Float,
)

fun computeEyeRenderWeights(blinkAmount: Float): Live2dEyeRenderWeights {
    val b = if (blinkAmount.isFinite()) blinkAmount.coerceIn(0f, 1f) else 0f
    fun sStep(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
    if (b < 0.08f) {
        val recenter = 1f - sStep(0.02f, 0.08f, b)
        return Live2dEyeRenderWeights(
            drawGaze = true,
            gazeRecenterScale = recenter,
            eyesHalfAlpha = 0f,
            eyesClosedAlpha = 0f,
        )
    }
    return Live2dEyeRenderWeights(
        drawGaze = false,
        gazeRecenterScale = 0f,
        eyesHalfAlpha = sStep(0.08f, 0.44f, b),
        eyesClosedAlpha = sStep(0.44f, 0.90f, b),
    )
}

/** 将归一化眼球偏移量严格约束在 9×9 质检验证过的椭圆安全包络内：(dx/maxX)^2 + (dy/maxY)^2 <= 1。 */
fun clampEllipticalGaze(gazeX: Float, gazeY: Float, maxShiftX: Float, maxShiftY: Float): Pair<Float, Float> {
    val mx = maxShiftX.coerceAtLeast(0f)
    val my = maxShiftY.coerceAtLeast(0f)
    if (mx <= 0.001f || my <= 0.001f) return 0f to 0f
    var nx = if (gazeX.isFinite()) gazeX else 0f
    var ny = if (gazeY.isFinite()) gazeY else 0f
    val r2 = nx * nx + ny * ny
    if (r2 > 1f) {
        val inv = 1f / kotlin.math.sqrt(r2)
        nx *= inv
        ny *= inv
    }
    return (nx * mx) to (ny * my)
}

/**
 * 确定性分通道 2.5D Live2D 动作编排引擎（Kotlin 与 Web TS 100% 同构，纯算法可单测）：
 * - 通道优先级：Touch (80) > Dialogue Emotion (60) > Speech Gesture (40) > Idle (20) > Breath (10)；
 * - 防刷屏契约：单并发主动作、beatKey 去重、情绪 680ms 冷却、点触 520ms 冷却；
 * - 眼先于头（Eyes Lead Head）：眼球弹簧刚度（165）显著高于转头弹簧（68），实现约 110ms 眼动先行；
 * - 句读感知语音手势：160ms 平滑语音能量触发克制微点头 + 交替重心微移；
 * - 独立性格空闲生命感：按角色 idleInterval 单次触发侧目/换重心/深呼吸/双眨眼之一。
 */
class Live2dMotionEngine(
    seed: Int = 2026,
    initialProfile: Live2dMotionProfile = Live2dMotionProfile(),
) {
    private var profile: Live2dMotionProfile = initialProfile
    private var rngState: Int = if (seed == 0) 2026 else seed

    private var elapsedSec: Float = 0f
    private var lastBeatKey: String = ""
    private var lastEmotionTriggerSec: Float = -10f
    private var lastTouchTriggerSec: Float = -10f

    private var activeGesture: Live2dMotionKind = Live2dMotionKind.NONE
    private var gestureStartSec: Float = 0f
    private var gestureDir: Float = 1f

    // 自然眨眼状态机
    private var nextBlinkSec: Float = 2.2f
    private var blinkPhase: Float = -1f
    private var doubleBlinkQueued: Boolean = false

    // 空闲微动作状态机（同一时刻仅执行一个）
    private var nextIdleSec: Float = 4.6f
    private var idleKind: Int = 0 // 0=none, 1=glance, 2=weightShift, 3=deepBreath
    private var idleStartSec: Float = 0f
    private var idleDurationSec: Float = 0f
    private var idleDir: Float = 1f

    // 句读感知语音手势
    private var speechEnergySmooth: Float = 0f
    private var prevSpeechEnergy: Float = 0f
    private var lastSpeechAccentSec: Float = -10f
    private var speechSideSign: Float = 1f
    private var speechAccentEndSec: Float = -1f
    private var speechAccentStartSec: Float = -1f

    // 分通道二阶弹簧阻尼振子（眼动弹簧显著快于头部，确保眼先于头）
    private val rootXSpring = Live2dSpring1D(stiffness = 78f, damping = 11.5f)
    private val rootYSpring = Live2dSpring1D(stiffness = 96f, damping = 12.0f)
    private val bodyRollSpring = Live2dSpring1D(stiffness = 54f, damping = 9.0f)
    private val headYawSpring = Live2dSpring1D(stiffness = 68f, damping = 10.5f)
    private val headPitchSpring = Live2dSpring1D(stiffness = 76f, damping = 11.0f)
    private val headRollSpring = Live2dSpring1D(stiffness = 66f, damping = 9.8f)
    private val gazeXSpring = Live2dSpring1D(stiffness = 165f, damping = 19.0f)
    private val gazeYSpring = Live2dSpring1D(stiffness = 165f, damping = 19.0f)
    private val blushSpring = Live2dSpring1D(stiffness = 28f, damping = 9.2f)
    private val hairLagSpring = Live2dSpring1D(stiffness = 50f, damping = 6.8f)
    private val coatSwaySpring = Live2dSpring1D(stiffness = 38f, damping = 5.8f)

    private fun nextRand01(): Float {
        var x = rngState
        x = x xor (x shl 13)
        x = x xor (x ushr 17)
        x = x xor (x shl 5)
        rngState = if (x == 0) 1337 else x
        return ((x ushr 1).toFloat() / Int.MAX_VALUE.toFloat()).coerceIn(0f, 1f)
    }

    fun setProfile(newProfile: Live2dMotionProfile) {
        profile = newProfile
    }

    fun resetForCharacter(newProfile: Live2dMotionProfile) {
        profile = newProfile
        activeGesture = Live2dMotionKind.NONE
        idleKind = 0
        lastBeatKey = ""
        lastEmotionTriggerSec = -10f
        lastTouchTriggerSec = -10f
        blinkPhase = -1f
        doubleBlinkQueued = false
        nextBlinkSec = elapsedSec + 1.8f + nextRand01() * 2.0f
        speechEnergySmooth = 0f
        prevSpeechEnergy = 0f
        lastSpeechAccentSec = -10f
        speechAccentStartSec = -1f
        speechAccentEndSec = -1f
        rootXSpring.reset(0f)
        rootYSpring.reset(0f)
        bodyRollSpring.reset(0f)
        headYawSpring.reset(0f)
        headPitchSpring.reset(0f)
        headRollSpring.reset(0f)
        gazeXSpring.reset(0f)
        gazeYSpring.reset(0f)
        blushSpring.reset(0f)
        hairLagSpring.reset(0f)
        coatSwaySpring.reset(0f)
        nextIdleSec = elapsedSec + profile.idleIntervalMinSec * 0.65f
    }

    /** 剧情节拍或情绪切换入口（带 beatKey 去重与 680ms 情绪节流冷却）。 */
    fun onBeat(beatKey: String, mood: String, text: String = ""): Boolean {
        val cleanKey = beatKey.trim()
        if (cleanKey.isNotEmpty() && cleanKey == lastBeatKey) return false
        lastBeatKey = cleanKey
        if (elapsedSec - lastEmotionTriggerSec < 0.68f) return false
        val chosen = pickEmotionGesture(mood, text)
        if (chosen == Live2dMotionKind.NONE) return false
        if (tryStartGesture(chosen, if (nextRand01() > 0.5f) 1f else -1f)) {
            lastEmotionTriggerSec = elapsedSec
            return true
        }
        return false
    }

    /** 舞台点触反馈（带 520ms 点触节流冷却；摸头触发害羞闭眼微红，点身体触发轻快侧身回弹）。 */
    fun triggerTouch(isHeadZone: Boolean, sideHint: Float = 0f): Boolean {
        if (elapsedSec - lastTouchTriggerSec < 0.52f) return false
        val kind = if (isHeadZone) Live2dMotionKind.SHY_HEADPAT else Live2dMotionKind.BODY_RECOIL
        val dir = when {
            sideHint > 0.08f -> 1f
            sideHint < -0.08f -> -1f
            else -> if (nextRand01() > 0.5f) 1f else -1f
        }
        if (tryStartGesture(kind, dir)) {
            lastTouchTriggerSec = elapsedSec
            if (isHeadZone) {
                headPitchSpring.impulse(3.2f)
                headRollSpring.impulse(dir * 10f)
            } else {
                bodyRollSpring.impulse(-dir * 8f)
                headRollSpring.impulse(dir * 12f)
                hairLagSpring.impulse(-dir * 14f)
            }
            return true
        }
        return false
    }

    private fun pickEmotionGesture(mood: String, text: String): Live2dMotionKind {
        val m = mood.lowercase().trim()
        val hasExclaim = text.contains('!') || text.contains('！')
        val hasQuestion = text.contains('?') || text.contains('？')
        return when {
            m == "surprise" || m == "shock" -> Live2dMotionKind.SURPRISE_JUMP
            m == "angry" -> Live2dMotionKind.ANGRY_SHAKE
            m == "sad" -> Live2dMotionKind.SIGH_DROP
            m == "think" -> Live2dMotionKind.THINK_TILT
            m == "smile" || m == "smile-blush" || m == "blush" || m == "happy" ->
                if (hasExclaim) Live2dMotionKind.HAPPY_HOP else Live2dMotionKind.NOD
            hasQuestion -> Live2dMotionKind.THINK_TILT
            hasExclaim -> Live2dMotionKind.SURPRISE_JUMP
            else -> Live2dMotionKind.NONE
        }
    }

    private fun tryStartGesture(kind: Live2dMotionKind, dir: Float): Boolean {
        if (kind == Live2dMotionKind.NONE) return false
        if (activeGesture != Live2dMotionKind.NONE) {
            val activeDur = (activeGesture.durationSec / profile.gestureSpeed.coerceIn(0.75f, 1.35f)).coerceAtLeast(0.25f)
            val stillRunning = (elapsedSec - gestureStartSec) < activeDur
            if (stillRunning && kind.priority <= activeGesture.priority) {
                return false
            }
        }
        activeGesture = kind
        gestureStartSec = elapsedSec
        gestureDir = if (dir >= 0f) 1f else -1f
        idleKind = 0
        return true
    }

    fun step(
        dt: Float,
        mood: String,
        parallaxX: Float,
        parallaxY: Float,
        mouthLevel: Float,
        isSpeaking: Boolean,
    ): Live2dMotionPose {
        val safeDt = dt.coerceIn(0f, 0.04f)
        elapsedSec += safeDt
        val t = elapsedSec
        val amp = profile.gestureAmplitude.coerceIn(0.65f, 1.25f)
        val spd = profile.gestureSpeed.coerceIn(0.75f, 1.35f)
        val m = mood.lowercase().trim()

        // 1. 维护当前主动作进度
        var gProgress = -1f
        if (activeGesture != Live2dMotionKind.NONE) {
            val dur = (activeGesture.durationSec / spd).coerceAtLeast(0.25f)
            val p = (t - gestureStartSec) / dur
            if (p >= 1f) {
                activeGesture = Live2dMotionKind.NONE
            } else {
                gProgress = p.coerceIn(0f, 1f)
            }
        }

        // 2. 自然眨眼时间线（非对称闭合+偶发双眨眼）
        var naturalBlink = 0f
        if (blinkPhase < 0f) {
            if (t >= nextBlinkSec) {
                blinkPhase = 0f
                doubleBlinkQueued = nextRand01() < 0.22f
            }
        } else {
            blinkPhase += safeDt / 0.148f
            if (blinkPhase >= 1f) {
                if (doubleBlinkQueued) {
                    doubleBlinkQueued = false
                    blinkPhase = 0f
                } else {
                    blinkPhase = -1f
                    nextBlinkSec = t + 2.6f + nextRand01() * 2.8f
                }
            } else {
                naturalBlink = if (blinkPhase < 0.40f) {
                    kotlin.math.sin((blinkPhase / 0.40f) * (kotlin.math.PI.toFloat() * 0.5f))
                } else {
                    kotlin.math.cos(((blinkPhase - 0.40f) / 0.60f) * (kotlin.math.PI.toFloat() * 0.5f))
                }.coerceIn(0f, 1f)
            }
        }

        // 3. 句读感知语音微手势（160ms 平滑能量上升沿触发克制点头 + 交替肩部重心）
        val safeMouth = if (isSpeaking) mouthLevel.coerceIn(0f, 1f) else 0f
        val energyAlpha = (safeDt / 0.16f).coerceIn(0f, 1f)
        prevSpeechEnergy = speechEnergySmooth
        speechEnergySmooth += (safeMouth - speechEnergySmooth) * energyAlpha
        if (isSpeaking && speechEnergySmooth > 0.18f && prevSpeechEnergy <= 0.18f && (t - lastSpeechAccentSec) >= 0.65f) {
            lastSpeechAccentSec = t
            speechAccentStartSec = t
            speechAccentEndSec = t + 0.42f
            speechSideSign = -speechSideSign
        }
        var speechNodPitch = 0f
        var speechRoll = 0f
        var speechBodyRoll = 0f
        if (t in speechAccentStartSec..speechAccentEndSec) {
            val u = ((t - speechAccentStartSec) / (speechAccentEndSec - speechAccentStartSec)).coerceIn(0f, 1f)
            val env = kotlin.math.sin(u * kotlin.math.PI.toFloat())
            val expr = profile.speechExpressiveness.coerceIn(0.5f, 1.2f)
            speechNodPitch = env * 0.22f * expr
            speechRoll = env * 0.85f * speechSideSign * expr
            speechBodyRoll = env * 0.42f * speechSideSign * expr
        }

        // 4. 单一空闲微动作生命循环（无主动作且非激昂说话时）
        if (idleKind != 0 && (t - idleStartSec) >= idleDurationSec) {
            idleKind = 0
        }
        if (activeGesture == Live2dMotionKind.NONE && idleKind == 0 && t >= nextIdleSec) {
            val minGap = profile.idleIntervalMinSec.coerceIn(3.5f, 12f)
            val maxGap = profile.idleIntervalMaxSec.coerceAtLeast(minGap + 1f)
            nextIdleSec = t + minGap + nextRand01() * (maxGap - minGap)
            val pick = nextRand01()
            idleStartSec = t
            idleDir = if (nextRand01() > 0.5f) 1f else -1f
            when {
                pick < 0.44f -> {
                    idleKind = 1 // 侧目微张望（眼先动、头慢随）
                    idleDurationSec = 1.85f
                }
                pick < 0.72f -> {
                    idleKind = 2 // 轻柔换重心
                    idleDurationSec = 2.10f
                }
                pick < 0.90f -> {
                    idleKind = 3 // 深呼吸舒气
                    idleDurationSec = 1.95f
                }
                else -> {
                    if (blinkPhase < 0f) {
                        blinkPhase = 0f
                        doubleBlinkQueued = true
                    }
                }
            }
        }

        // 5. 合成各通道目标值（低优先级基准层 -> 语音层 -> 空闲层 -> 主编排动作层）
        val px = parallaxX.coerceIn(-1f, 1f)
        val py = parallaxY.coerceIn(-1f, 1f)
        val moodTiltBias = when (m) {
            "think" -> -1.35f
            "sad" -> 1.05f
            "smile", "smile-blush", "blush" -> 0.55f
            else -> 0f
        } + profile.headTiltBias

        var tgtRootX = 0f
        var tgtRootY = 0f
        var tgtBodyRoll = (px * 0.85f + kotlin.math.sin(t * 0.72f) * 0.45f) + speechBodyRoll
        var tgtHeadYaw = (px * 0.58f + kotlin.math.sin(t * 0.55f) * 0.16f).coerceIn(-0.85f, 0.85f)
        var tgtHeadPitch = (-py * 0.35f + kotlin.math.sin(t * 0.88f + 0.6f) * 0.08f + speechNodPitch).coerceIn(-0.85f, 0.85f)
        var tgtHeadRoll = (px * 3.1f + kotlin.math.sin(t * 0.82f) * 1.45f + 0.42f * kotlin.math.sin(t * 1.44f + 0.9f) + moodTiltBias + speechRoll)
        var tgtGazeX = (px * 0.65f + kotlin.math.sin(t * 0.62f + 0.4f) * 0.20f * profile.gazeActivity).coerceIn(-0.92f, 0.92f)
        var tgtGazeY = (py * 0.45f + kotlin.math.cos(t * 0.48f) * 0.12f * profile.gazeActivity).coerceIn(-0.85f, 0.85f)
        var tgtBlush = when (m) {
            "blush", "smile-blush" -> 0.72f
            "smile" -> 0.24f
            else -> 0f
        }
        var gestureBlink = 0f
        var suppressBlink = false

        // 叠加空闲生命动作（仅当无主动作时）
        if (activeGesture == Live2dMotionKind.NONE && idleKind != 0) {
            val u = ((t - idleStartSec) / idleDurationSec.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
            val env = kotlin.math.sin(u * kotlin.math.PI.toFloat())
            when (idleKind) {
                1 -> {
                    // 眼动更早抵达峰值，头随后跟进（眼睛引领视线）
                    val gazeEnv = kotlin.math.sin((u * 1.18f).coerceIn(0f, 1f) * kotlin.math.PI.toFloat())
                    tgtGazeX += idleDir * 0.68f * gazeEnv * profile.gazeActivity
                    tgtGazeY += -0.14f * gazeEnv * profile.gazeActivity
                    tgtHeadYaw += idleDir * 0.34f * env * amp
                    tgtHeadRoll += idleDir * 1.25f * env * amp
                }
                2 -> {
                    tgtRootX += idleDir * 0.0085f * env * amp
                    tgtBodyRoll += idleDir * 1.15f * env * amp
                    tgtHeadRoll -= idleDir * 0.95f * env * amp
                }
                3 -> {
                    tgtRootY += -0.006f * env * amp
                    tgtHeadPitch += -0.16f * env * amp
                }
            }
        }

        // 叠加高优先级编排动作（含预备势与过冲回弹）
        if (activeGesture != Live2dMotionKind.NONE && gProgress >= 0f) {
            val p = gProgress
            val pi = kotlin.math.PI.toFloat()
            when (activeGesture) {
                Live2dMotionKind.HAPPY_HOP -> {
                    // 0..0.18 蓄力下蹲 -> 0.18..0.72 轻快跃起 -> 0.72..1.0 柔和落位
                    val hop = if (p < 0.18f) {
                        kotlin.math.sin((p / 0.18f) * pi) * 0.008f
                    } else {
                        -kotlin.math.sin(((p - 0.18f) / 0.82f) * pi) * 0.024f
                    }
                    val env = kotlin.math.sin(p * pi)
                    tgtRootY += hop * amp
                    tgtHeadRoll += gestureDir * 3.2f * env * amp
                    tgtHeadPitch += -0.22f * env * amp
                    tgtGazeY += -0.28f * env
                    tgtBlush = maxOf(tgtBlush, 0.36f * env)
                }
                Live2dMotionKind.SURPRISE_JUMP -> {
                    val env = kotlin.math.sin(p * pi)
                    val recoil = -kotlin.math.sin((p / 0.55f).coerceIn(0f, 1f) * pi) * 0.026f
                    tgtRootY += recoil * amp
                    tgtHeadPitch += -0.45f * env * amp
                    tgtBodyRoll += -gestureDir * 1.4f * env * amp
                    tgtGazeY += -0.18f * env
                    suppressBlink = p < 0.65f
                }
                Live2dMotionKind.THINK_TILT -> {
                    val env = kotlin.math.sin(p * pi)
                    val gazeEnv = kotlin.math.sin((p * 1.25f).coerceIn(0f, 1f) * pi)
                    tgtGazeX += gestureDir * 0.78f * gazeEnv
                    tgtGazeY += -0.42f * gazeEnv
                    tgtHeadYaw += gestureDir * 0.42f * env * amp
                    tgtHeadRoll += -gestureDir * 3.8f * env * amp
                    tgtHeadPitch += -0.18f * env * amp
                }
                Live2dMotionKind.SIGH_DROP -> {
                    val env = kotlin.math.sin(p * pi)
                    tgtRootY += 0.012f * env * amp
                    tgtHeadPitch += 0.42f * env * amp
                    tgtHeadRoll += gestureDir * 1.4f * env * amp
                    tgtGazeY += 0.36f * env
                    gestureBlink = maxOf(gestureBlink, 0.42f * env)
                }
                Live2dMotionKind.ANGRY_SHAKE -> {
                    val damp = (1f - p) * kotlin.math.sin(p * pi)
                    val osc = kotlin.math.sin(p * pi * 4f)
                    tgtHeadYaw += osc * 0.72f * damp * amp
                    tgtHeadRoll += osc * 2.6f * damp * amp
                    tgtBodyRoll += -osc * 1.1f * damp * amp
                    suppressBlink = p < 0.5f
                }
                Live2dMotionKind.NOD -> {
                    val nodWave = kotlin.math.sin(p * pi * 2f).coerceAtLeast(0f) * (1f - p * 0.35f)
                    tgtHeadPitch += nodWave * 0.46f * amp
                    tgtRootY += nodWave * 0.006f * amp
                }
                Live2dMotionKind.SHY_HEADPAT -> {
                    val env = kotlin.math.sin(p * pi)
                    tgtRootY += 0.011f * env * amp
                    tgtHeadPitch += 0.36f * env * amp
                    tgtHeadRoll += gestureDir * 3.4f * env * amp
                    tgtBodyRoll += gestureDir * 0.9f * env * amp
                    tgtGazeY += 0.30f * env
                    gestureBlink = maxOf(gestureBlink, kotlin.math.sin(((p - 0.08f) / 0.78f).coerceIn(0f, 1f) * pi) * 0.88f)
                    tgtBlush = maxOf(tgtBlush, 0.95f * env)
                }
                Live2dMotionKind.BODY_RECOIL -> {
                    val env = kotlin.math.sin(p * pi)
                    tgtRootX += -gestureDir * 0.016f * env * amp
                    tgtBodyRoll += -gestureDir * 2.4f * env * amp
                    tgtHeadYaw += gestureDir * 0.44f * env * amp
                    tgtHeadRoll += gestureDir * 3.0f * env * amp
                    tgtGazeX += gestureDir * 0.82f * env
                    tgtBlush = maxOf(tgtBlush, 0.32f * env)
                }
                Live2dMotionKind.NONE -> Unit
            }
        }

        // 6. 分通道二阶弹簧积分
        val outRootX = rootXSpring.step(tgtRootX.coerceIn(-0.03f, 0.03f), safeDt).coerceIn(-0.035f, 0.035f)
        val outRootY = rootYSpring.step(tgtRootY.coerceIn(-0.035f, 0.035f), safeDt).coerceIn(-0.04f, 0.04f)
        val outBodyRoll = bodyRollSpring.step(tgtBodyRoll.coerceIn(-4.2f, 4.2f), safeDt).coerceIn(-5.0f, 5.0f)
        val outHeadYaw = headYawSpring.step(tgtHeadYaw.coerceIn(-1f, 1f), safeDt).coerceIn(-1f, 1f)
        val outHeadPitch = headPitchSpring.step(tgtHeadPitch.coerceIn(-1f, 1f), safeDt).coerceIn(-1f, 1f)
        val outHeadRoll = headRollSpring.step(tgtHeadRoll.coerceIn(-8.0f, 8.0f), safeDt).coerceIn(-9.5f, 9.5f)
        val outGazeX = gazeXSpring.step(tgtGazeX.coerceIn(-1f, 1f), safeDt).coerceIn(-1f, 1f)
        val outGazeY = gazeYSpring.step(tgtGazeY.coerceIn(-1f, 1f), safeDt).coerceIn(-1f, 1f)
        val outBlush = blushSpring.step(tgtBlush.coerceIn(0f, 1f), safeDt).coerceIn(0f, 1f)

        val tgtHairLag = ((-outHeadRoll * 0.48f - outHeadYaw * 2.8f + kotlin.math.sin(t * 1.92f) * 1.05f) * profile.hairLag)
            .coerceIn(-6.5f, 6.5f)
        val outHairLag = hairLagSpring.step(tgtHairLag, safeDt).coerceIn(-8.5f, 8.5f)
        val tgtCoat = (px * 0.82f + outBodyRoll * 0.25f + kotlin.math.sin(t * 1.32f + 0.4f) * 0.58f).coerceIn(-1.8f, 1.8f)
        val outCoat = coatSwaySpring.step(tgtCoat, safeDt).coerceIn(-2.4f, 2.4f)

        val finalBlink = if (suppressBlink) gestureBlink else maxOf(naturalBlink, gestureBlink)

        return Live2dMotionPose(
            rootXNorm = outRootX,
            rootYNorm = outRootY,
            bodyRollDeg = outBodyRoll,
            headYaw = outHeadYaw,
            headPitch = outHeadPitch,
            headRollDeg = outHeadRoll,
            gazeX = outGazeX,
            gazeY = outGazeY,
            blink = finalBlink.coerceIn(0f, 1f),
            blush = outBlush,
            hairLagDeg = outHairLag,
            coatSwayNorm = outCoat,
            activeGesture = activeGesture,
        )
    }
}

/**
 * 语音口型同步时间线与音节开口度估算（供 TtsManager 的 onRangeStart / 音频时长回退与单测共享）：
 * - 根据真实文本词边界、元音开口度（a/o/u > e/i > 辅音）及标点停顿（, . ! ? ; : —）生成口型包络；
 * - 语速 `rate` 变化按比例缩放时间轴，句内标点停顿严格闭口（0f），杜绝固定频率假正弦。
 */
object Live2dSpeechLipSync {
    data class Segment(
        val charStart: Int,
        val charEnd: Int,
        val startSec: Float,
        val endSec: Float,
        val peak: Float,
        val syllables: Int,
    )

    /** 跨流式回调保持未满窗 PCM 样本的连续 RMS 累计器，杜绝任意分块长度下的口型时间漂移。 */
    class StreamingRmsAccumulator(private val frameSize: Int) {
        private val safeFrame = frameSize.coerceAtLeast(1)
        private var sumSq = 0.0
        private var count = 0

        fun append(samples: FloatArray, outFrames: MutableList<Float>) {
            for (v in samples) {
                val d = v.toDouble()
                sumSq += d * d
                count++
                if (count >= safeFrame) {
                    outFrames.add(rmsToMouth(kotlin.math.sqrt(sumSq / count).toFloat()))
                    sumSq = 0.0
                    count = 0
                }
            }
        }

        fun flush(outFrames: MutableList<Float>) {
            if (count > 0) {
                outFrames.add(rmsToMouth(kotlin.math.sqrt(sumSq / count).toFloat()))
                sumSq = 0.0
                count = 0
            }
        }
    }

    /** 统一管理 onRangeStart 词边界脉冲与文本/语速时间轴重锚回退（使用 Long 纳秒防长时漂移、线程安全、支持稀疏或中断词边界事件）。 */
    class HybridSpeechDriver(
        private val text: String,
        rate: Float,
    ) {
        private val safeRate = rate.coerceIn(0.5f, 2.0f)
        val timeline: List<Segment> = buildTimeline(text, safeRate)
        private var startNs = 0L
        private var started = false
        private var hasBoundary = false
        private var boundaryStartNs = 0L
        private var boundaryDurSec = 0.22f
        private var boundaryPeak = 0f
        private var lastBoundaryCharStart = -1
        private var timelineOffsetSec = 0f

        @Synchronized
        fun markStarted(nowNs: Long) {
            started = true
            startNs = nowNs
            hasBoundary = false
            lastBoundaryCharStart = -1
            timelineOffsetSec = 0f
        }

        @Synchronized
        fun onWordBoundary(charStart: Int, charEnd: Int, nowNs: Long): Boolean {
            if (!started) markStarted(nowNs)
            val s = charStart.coerceIn(0, text.length)
            val e = charEnd.coerceIn(s, text.length)
            val token = if (e > s) text.substring(s, e) else text.substring(s).takeWhile { it.isLetterOrDigit() || it == '\'' }
            val peak = estimateWordOpenness(token)
            if (peak <= 0f) return false
            val syl = countSyllables(token)
            hasBoundary = true
            boundaryStartNs = nowNs
            boundaryPeak = peak
            boundaryDurSec = ((0.09f + syl * 0.085f) / safeRate).coerceAtLeast(0.11f)
            // 左闭右开区间 [charStart, charEnd) 精确匹配词段，并将时间轴重锚到当前词起点
            val seg = timeline.firstOrNull { s >= it.charStart && s < it.charEnd }
                ?: timeline.firstOrNull { it.charStart >= s }
            if (seg != null) {
                lastBoundaryCharStart = seg.charStart
                val sinceStartSec = ((nowNs - startNs).coerceAtLeast(0L)) / 1_000_000_000.0
                timelineOffsetSec = (seg.startSec - sinceStartSec).toFloat()
            } else {
                lastBoundaryCharStart = s
            }
            return true
        }

        @Synchronized
        fun sample(nowNs: Long): Float {
            if (!started) return 0f
            if (hasBoundary) {
                val sinceSec = ((nowNs - boundaryStartNs).coerceAtLeast(0L) / 1_000_000_000.0).toFloat()
                if (sinceSec <= boundaryDurSec) {
                    val u = (sinceSec / boundaryDurSec).coerceIn(0f, 1f)
                    return (boundaryPeak * kotlin.math.sin(u * kotlin.math.PI.toFloat())).coerceIn(0f, 1f)
                }
                // 词边界脉冲结束后立即无缝恢复后续词的时间轴采样（跳过已播过的当前词），杜绝高语速漏吞短词
                val elapsedSec = (((nowNs - startNs).coerceAtLeast(0L) / 1_000_000_000.0) + timelineOffsetSec).toFloat()
                return sampleTimelineAfter(timeline, elapsedSec, lastBoundaryCharStart)
            }
            val elapsedSec = ((nowNs - startNs).coerceAtLeast(0L) / 1_000_000_000.0).toFloat()
            return sampleTimeline(timeline, elapsedSec)
        }
    }

    /**
     * 单一 monitor 原子串行化朗读代际分配、旧播放清理、口型采样协程与可观测 StateFlow（isSpeaking / speechMouthLevel）：
     * - 与调用方 `playerLock` 共享同一 `lock` 对象，彻底消除嵌套锁顺序反转死锁；
     * - 维护 `activeSessionOpen` 与 `activeJobToken`，已完成代际或被同代际替换的旧任务均无法再次写入口型或安装新任务。
     */
    class GenerationLipSyncGate(
        val isSpeakingFlow: MutableStateFlow<Boolean> = MutableStateFlow(false),
        val speechMouthFlow: MutableStateFlow<Float> = MutableStateFlow(0f),
        private val lock: Any = Any(),
    ) {
        private var activeGen = 0L
        private var activeSessionOpen = false
        private var activeJobToken = 0L
        private var currentJob: kotlinx.coroutines.Job? = null
        private var activeDriver: HybridSpeechDriver? = null

        fun currentGen(): Long = synchronized(lock) { activeGen }

        fun isSessionActive(gen: Long): Boolean = synchronized(lock) {
            activeSessionOpen && gen == activeGen
        }

        fun beginNewGeneration(speaking: Boolean, onTeardown: () -> Unit = {}): Long = synchronized(lock) {
            val nextGen = activeGen + 1L
            activeGen = nextGen
            activeSessionOpen = speaking
            activeJobToken += 1L
            currentJob?.cancel()
            currentJob = null
            activeDriver = null
            onTeardown()
            speechMouthFlow.value = 0f
            isSpeakingFlow.value = speaking
            nextGen
        }

        fun setSystemDriverIfCurrent(gen: Long, driver: HybridSpeechDriver): Boolean = synchronized(lock) {
            if (!activeSessionOpen || gen != activeGen) return false
            activeDriver = driver
            true
        }

        fun systemDriverIfCurrent(gen: Long): HybridSpeechDriver? = synchronized(lock) {
            if (activeSessionOpen && gen == activeGen) activeDriver else null
        }

        /** 在当前活动代际下原子校验所属播放后端 `guard` 并分配新任务令牌替换旧任务；返回新令牌，否则返回 0L。 */
        fun installJobIfCurrent(
            gen: Long,
            guard: () -> Boolean = { true },
            createJob: (jobToken: Long) -> kotlinx.coroutines.Job,
        ): Long = synchronized(lock) {
            if (!activeSessionOpen || gen != activeGen || !guard()) return 0L
            currentJob?.cancel()
            activeJobToken += 1L
            val token = activeJobToken
            currentJob = createJob(token)
            token
        }

        /** 仅当指定代际仍处于活动态时，在同一 monitor 事务内原子执行副作用（如释放音频焦点）。 */
        fun runIfSessionActive(gen: Long, action: () -> Unit): Boolean = synchronized(lock) {
            if (!activeSessionOpen || gen != activeGen) return false
            action()
            true
        }

        /**
         * 仅当指定代际仍处于活动态（且传入 jobToken > 0 时匹配当前任务令牌）才发布口型。
         * 已完成代际或被替换的旧采样协程绝无法回写残留口型。
         */
        fun publishMouthIfCurrent(gen: Long, level: Float, jobToken: Long = 0L): Boolean = synchronized(lock) {
            if (!activeSessionOpen || gen != activeGen) return false
            if (jobToken != 0L && jobToken != activeJobToken) return false
            speechMouthFlow.value = level.coerceIn(0f, 1f)
            true
        }

        fun completeIfCurrent(gen: Long, onCleared: () -> Unit = {}): Boolean = synchronized(lock) {
            if (!activeSessionOpen || gen != activeGen) return false
            activeSessionOpen = false
            activeJobToken += 1L
            currentJob?.cancel()
            currentJob = null
            activeDriver = null
            speechMouthFlow.value = 0f
            isSpeakingFlow.value = false
            onCleared()
            true
        }
    }

    private fun rmsToMouth(rms: Float): Float {
        if (rms < 0.012f) return 0f
        return ((rms - 0.012f) * 5.6f).coerceIn(0f, 1f)
    }

    fun estimateWordOpenness(token: String): Float {
        val clean = token.trim().lowercase()
        if (clean.isEmpty()) return 0f
        var hasLetter = false
        var wideVowel = false
        var midVowel = false
        for (ch in clean) {
            when {
                ch in "aou" -> {
                    hasLetter = true
                    wideVowel = true
                }
                ch in "eiy" -> {
                    hasLetter = true
                    midVowel = true
                }
                ch.isLetterOrDigit() -> hasLetter = true
            }
        }
        if (!hasLetter) return 0f
        return when {
            wideVowel -> 0.92f
            midVowel -> 0.64f
            else -> 0.48f
        }
    }

    fun countSyllables(token: String): Int {
        val clean = token.lowercase().filter { it in 'a'..'z' }
        if (clean.isEmpty()) return token.count { it.code > 0x2E80 }.coerceAtLeast(1)
        var groups = 0
        var prevVowel = false
        for (ch in clean) {
            val isV = ch in "aeiouy"
            if (isV && !prevVowel) groups++
            prevVowel = isV
        }
        if (clean.endsWith("e") && groups > 1) groups--
        return groups.coerceIn(1, 5)
    }

    /** 基于真实台词与语速构建词/标点停顿时间轴；若已知真实音频时长 durationSec > 0，则精确拉伸对齐音频总长。 */
    fun buildTimeline(text: String, rate: Float = 1f, durationSec: Float = 0f): List<Segment> {
        val safeRate = rate.coerceIn(0.5f, 2.0f)
        val out = ArrayList<Segment>()
        var cursor = 0f
        val regex = Regex("[A-Za-z0-9'\\u4E00-\\u9FFF]+|[,.!?;:，。！？；：—\\-]+")
        for (m in regex.findAll(text)) {
            val tok = m.value
            val openness = estimateWordOpenness(tok)
            if (openness <= 0f) {
                val pause = when {
                    tok.any { it in ".!?。！？" } -> 0.30f
                    tok.any { it in ",;:，；：—" } -> 0.17f
                    else -> 0.08f
                } / safeRate
                cursor += pause
            } else {
                val syl = countSyllables(tok)
                val dur = (0.11f + syl * 0.095f) / safeRate
                out.add(Segment(m.range.first, m.range.last + 1, cursor, cursor + dur, openness, syl))
                cursor += dur + (0.045f / safeRate)
            }
        }
        if (durationSec > 0.05f && cursor > 0.05f) {
            val scale = durationSec / cursor
            return out.map { it.copy(startSec = it.startSec * scale, endSec = it.endSec * scale) }
        }
        return out
    }

    fun sampleTimeline(segments: List<Segment>, elapsedSec: Float): Float =
        sampleTimelineAfter(segments, elapsedSec, -1)

    fun sampleTimelineAfter(segments: List<Segment>, elapsedSec: Float, skipCharStartAtOrBefore: Int): Float {
        if (segments.isEmpty() || elapsedSec < 0f) return 0f
        for (seg in segments) {
            if (seg.charStart <= skipCharStartAtOrBefore) continue
            if (elapsedSec < seg.startSec) return 0f
            if (elapsedSec <= seg.endSec) {
                val dur = (seg.endSec - seg.startSec).coerceAtLeast(0.02f)
                val u = ((elapsedSec - seg.startSec) / dur).coerceIn(0f, 1f)
                // 词内按音节数形成自然起落包络，词首/词尾平滑过渡至 0
                val sylWave = kotlin.math.abs(kotlin.math.sin(u * seg.syllables * kotlin.math.PI.toFloat()))
                val env = kotlin.math.sin(u * kotlin.math.PI.toFloat())
                return (seg.peak * (0.35f + 0.65f * sylWave) * env).coerceIn(0f, 1f)
            }
        }
        return 0f
    }

    /** 从 16-bit PCM Float 采样窗口计算真实 RMS 口型能量 [0f, 1f]（带静音噪声门，停顿处严格归零）。 */
    fun rmsMouthLevel(samples: FloatArray, start: Int, end: Int): Float {
        val s = start.coerceIn(0, samples.size)
        val e = end.coerceIn(s, samples.size)
        val count = e - s
        if (count <= 0) return 0f
        var sumSq = 0.0
        for (i in s until e) {
            val v = samples[i].toDouble()
            sumSq += v * v
        }
        return rmsToMouth(kotlin.math.sqrt(sumSq / count).toFloat())
    }
}

/**
 * Live2D Pro 官方 Cubism `.moc3` 模型包管理器（Core B）：
 * - 合规与安全设计：
 *   1. 公开仓库不夹带 Live2D 闭源二进制 `live2dcubismcore.min.js`，需通过独立入口 `importCubismCoreJs` 显式导入；
 *   2. 模型 `.zip` 严禁自动提取/覆盖任何可执行 `.js` 文件，且仅允许安全模型资产后缀；
 *   3. 严格计数全部 ZIP 条目（含被忽略条目）防 ZIP 炸弹、严格 canonical path 防 Zip-Slip、并发目录锁保护持久化一致性。
 */
class Live2dModelManager internal constructor(
    private val rootDir: File,
    deferLoad: Boolean = false,
) {
    constructor(context: Context, deferLoad: Boolean = false) :
        this(File(context.applicationContext.filesDir, "live2d_pro"), deferLoad)

    private val modelsDir = File(rootDir, "models")
    private val coreFile = File(rootDir, "core/live2dcubismcore.min.js")
    private val metaFile = File(rootDir, "catalog.json")
    private val catalogLock = Any()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _models = MutableStateFlow<List<Live2dModelEntry>>(emptyList())
    val models: StateFlow<List<Live2dModelEntry>> = _models.asStateFlow()

    private val _activeModelId = MutableStateFlow<String?>(null)
    val activeModelId: StateFlow<String?> = _activeModelId.asStateFlow()

    private val _hasCubismCore = MutableStateFlow(false)
    val hasCubismCore: StateFlow<Boolean> = _hasCubismCore.asStateFlow()

    private val _coreRevision = MutableStateFlow(0)
    val coreRevision: StateFlow<Int> = _coreRevision.asStateFlow()

    // 若磁盘恢复曾失败，禁止任何后续写操作删除唯一有效的 .bak 备份
    private var coreRecoveryBlocked = false
    private var catalogRecoveryBlocked = false
    @Volatile
    private var diskLoaded = false

    init {
        if (!deferLoad) {
            refreshFromDisk()
        }
    }

    fun refreshFromDisk() {
        synchronized(catalogLock) {
            // 1) Core JS 恢复与校验（严格区分 Missing / Corrupt / IoError，瞬时 I/O 异常绝不拿旧 .bak 覆盖主文件）
            refreshCoreLocked()
            // 2) Catalog 索引加载与恢复（单一事实源）
            refreshCatalogLocked()
            diskLoaded = true
        }
    }

    private fun refreshCoreLocked() {
        val coreBak = File(coreFile.parentFile, "${coreFile.name}.bak")
        val primary = checkCoreFile(coreFile)
        val bak = checkCoreFile(coreBak)
        when {
            primary is FileCheckResult.IoError || bak is FileCheckResult.IoError -> {
                // 任一侧瞬时不可读：保留主文件与备份，进入写保护，待可读后再判定
                coreRecoveryBlocked = true
            }
            primary is FileCheckResult.Valid -> {
                if (coreBak.exists()) coreBak.delete()
                coreRecoveryBlocked = false
                _hasCubismCore.value = true
            }
            bak is FileCheckResult.Valid -> {
                val promoted = promoteValidatedBackup(coreBak, coreFile) { f -> checkCoreFile(f) is FileCheckResult.Valid }
                coreRecoveryBlocked = !promoted
                _hasCubismCore.value = true
            }
            else -> {
                // 主文件与备份均为缺失或已确认损坏（无任何有效/IoError 备份）：标记未就绪并允许用户重新导入合法 Core 自愈
                coreRecoveryBlocked = false
                _hasCubismCore.value = false
            }
        }
    }

    private fun refreshCatalogLocked() {
        val metaBak = File(metaFile.parentFile, "${metaFile.name}.bak")
        val primary = readCatalogStrict(metaFile)
        val bak = readCatalogStrict(metaBak)

        val resolvedMeta: Live2dCatalogMeta? = when {
            primary is FileCheckResult.IoError || bak is FileCheckResult.IoError -> {
                // 主索引或备份任一侧发生瞬时 I/O 异常：绝不删除、提升或覆盖任一文件，进入写保护
                catalogRecoveryBlocked = true
                null
            }
            primary is FileCheckResult.Valid -> {
                if (metaBak.exists()) metaBak.delete()
                catalogRecoveryBlocked = false
                primary.value
            }
            (primary is FileCheckResult.Missing || primary is FileCheckResult.Corrupt) && bak is FileCheckResult.Valid -> {
                // 仅当主索引确认缺失或结构损坏、且备份有效时，才将已解析的唯一有效 metaBak 提升为 metaFile
                val promoted = promoteValidatedBackup(metaBak, metaFile) { f -> readCatalogStrict(f) is FileCheckResult.Valid }
                catalogRecoveryBlocked = !promoted
                bak.value
            }
            primary is FileCheckResult.Missing && bak is FileCheckResult.Missing -> {
                catalogRecoveryBlocked = false
                Live2dCatalogMeta()
            }
            else -> {
                // 磁盘上存在已损坏索引且无有效备份：保留现有内存状态并阻断写覆盖
                catalogRecoveryBlocked = true
                null
            }
        }

        if (resolvedMeta != null) {
            var assetIoError = false
            val valid = resolvedMeta.models.filter { entry ->
                val dir = modelDir(entry.id)
                when (statRegularFile(File(dir, entry.modelJsonRelPath))) {
                    is FileStatResult.Regular -> true
                    FileStatResult.Missing -> false
                    FileStatResult.IoError -> {
                        // 元数据访问不确定：保留条目并置写保护，严禁将不完整列表写回磁盘
                        assetIoError = true
                        true
                    }
                }
            }
            if (assetIoError) catalogRecoveryBlocked = true
            val active = resolvedMeta.activeModelId?.takeIf { id -> valid.any { it.id == id } }
            _models.value = valid
            _activeModelId.value = active
        }
    }

    /**
     * 任何目录变更前调用：若此前因瞬时读取失败处于写保护态，必须先重新从磁盘恢复并加载完整索引到内存后再执行合并变更。
     */
    private fun ensureCatalogReadyForMutationLocked() {
        if (!diskLoaded) {
            refreshCoreLocked()
            refreshCatalogLocked()
            diskLoaded = true
        }
        if (catalogRecoveryBlocked) {
            refreshCatalogLocked()
            check(!catalogRecoveryBlocked) { "模型索引恢复未完成，已保留磁盘备份并拒绝覆盖写入" }
        }
    }

    fun coreJsFile(): File? = synchronized(catalogLock) {
        if (!diskLoaded) {
            refreshCoreLocked()
            refreshCatalogLocked()
            diskLoaded = true
        }
        val coreBak = File(coreFile.parentFile, "${coreFile.name}.bak")
        when {
            checkCoreFile(coreFile) is FileCheckResult.Valid -> coreFile
            coreRecoveryBlocked && checkCoreFile(coreBak) is FileCheckResult.Valid -> coreBak
            else -> null
        }
    }

    fun modelDir(modelId: String): File = File(modelsDir, sanitizeId(modelId))

    fun activeModelForSpeaker(speakerName: String?, castMode: String): Live2dModelEntry? {
        if (!_hasCubismCore.value) return null
        val activeId = _activeModelId.value ?: return null
        val entry = _models.value.firstOrNull { it.id == activeId } ?: return null
        if (entry.targetRole == "all") return entry
        if (castMode == "lena") return entry
        if (castMode != "auto") return null
        val spk = speakerName?.trim().orEmpty()
        return if (spk.isEmpty() || spk.equals("Lena", ignoreCase = true) || spk.equals("Ning", ignoreCase = true)) {
            entry
        } else {
            null
        }
    }

    fun setActiveModel(modelId: String?): Result<Unit> = runCatching {
        synchronized(catalogLock) {
            ensureCatalogReadyForMutationLocked()
            val prevActive = _activeModelId.value
            val validId = modelId?.takeIf { id -> _models.value.any { it.id == id } }
            _activeModelId.value = validId
            try {
                saveMetaLocked()
            } catch (e: Throwable) {
                _activeModelId.value = prevActive
                throw e
            }
        }
    }

    fun updateTargetRole(modelId: String, targetRole: String): Result<Unit> = runCatching {
        synchronized(catalogLock) {
            ensureCatalogReadyForMutationLocked()
            val prevModels = _models.value
            val normalized = if (targetRole == "all") "all" else "lena"
            _models.value = prevModels.map { if (it.id == modelId) it.copy(targetRole = normalized) else it }
            try {
                saveMetaLocked()
            } catch (e: Throwable) {
                _models.value = prevModels
                throw e
            }
        }
    }

    fun deleteModel(modelId: String): Result<Unit> = runCatching {
        synchronized(catalogLock) {
            ensureCatalogReadyForMutationLocked()
            val prevModels = _models.value
            val prevActive = _activeModelId.value
            val nextModels = prevModels.filterNot { it.id == modelId }
            val nextActive = if (prevActive == modelId) nextModels.firstOrNull()?.id else prevActive
            _models.value = nextModels
            _activeModelId.value = nextActive
            try {
                saveMetaLocked()
            } catch (e: Throwable) {
                _models.value = prevModels
                _activeModelId.value = prevActive
                throw e
            }
            val dir = modelDir(modelId)
            if (dir.exists()) {
                val deleted = dir.deleteRecursively()
                check(deleted || !dir.exists()) { "模型目录删除未完全清理，将在下次重启忽略" }
            }
        }
    }

    fun importCubismCoreJs(input: InputStream): Result<Unit> = runCatching {
        val bytes = readWithLimit(input, MAX_CORE_JS_BYTES, "live2dcubismcore.min.js 超过 3 MB 上限")
        require(bytes.size >= MIN_CORE_JS_BYTES) {
            "文件体积过小（需 >= ${MIN_CORE_JS_BYTES / 1024} KB），请选择官方 Live2D Cubism SDK for Web 中的 live2dcubismcore.min.js"
        }
        val fullText = bytes.decodeToString()
        require(
            fullText.contains("Live2DCubismCore") &&
                (fullText.contains("csmGetVersion") || fullText.contains("fromArrayBuffer")),
        ) {
            "所选文件不是有效的官方 Live2D Cubism Core 脚本"
        }
        synchronized(catalogLock) {
            if (!diskLoaded) {
                refreshCoreLocked()
                refreshCatalogLocked()
                diskLoaded = true
            }
            if (coreRecoveryBlocked) {
                refreshCoreLocked()
                check(!coreRecoveryBlocked) { "Cubism Core 备份恢复未完成，已保留有效备份并拒绝覆盖" }
            }
            coreFile.parentFile?.mkdirs()
            val tmp = File(coreFile.parentFile, "core_${UUID.randomUUID().toString().take(8)}.tmp")
            try {
                FileOutputStream(tmp).use { fos ->
                    fos.write(bytes)
                    fos.flush()
                    fos.fd.sync()
                }
            } catch (e: Throwable) {
                runCatching { if (tmp.exists()) tmp.delete() }
                throw e
            }
            atomicReplaceFile(tmp, coreFile) { f -> checkCoreFile(f) }
            _hasCubismCore.value = true
            _coreRevision.value = _coreRevision.value + 1
        }
    }

    fun importModelZip(input: InputStream, displayName: String, targetRole: String = "lena"): Result<Live2dModelEntry> = runCatching {
        val cleanName = displayName
            .removeSuffix(".zip")
            .removeSuffix(".ZIP")
            .trim()
            .ifBlank { "Live2D 模型" }
            .take(36)
        val uniqueSuffix = UUID.randomUUID().toString().replace("-", "").take(12)
        val modelId = "m_${uniqueSuffix}_${sanitizeId(cleanName).take(16)}"
        val staging = File(modelsDir, "$modelId.staging")
        val target = modelDir(modelId)
        staging.deleteRecursively()
        staging.mkdirs()

        var totalBytes = 0L
        var rawEntryCount = 0
        var modelJsonRel: String? = null
        var foundMoc3 = false

        try {
            val canonicalRoot = staging.canonicalFile
            val boundedCompressed = BoundedInputStream(
                input.buffered(),
                MAX_MODEL_ZIP_BYTES,
                "Live2D 模型包压缩流超过 80 MB 上限",
            )
            ZipInputStream(boundedCompressed).use { zis ->
                val buf = ByteArray(16_384)
                fun drainEntry(out: FileOutputStream?) {
                    while (true) {
                        val read = zis.read(buf)
                        if (read <= 0) break
                        totalBytes += read
                        require(totalBytes <= MAX_MODEL_ZIP_BYTES) {
                            "Live2D 模型包解压超过 80 MB 上限"
                        }
                        out?.write(buf, 0, read)
                    }
                }

                while (true) {
                    val ze = zis.nextEntry ?: break
                    // 所有条目（含隐藏/被忽略项与目录项）均计入条数和解压字节预算，彻底堵死 ZIP 炸弹绕过
                    rawEntryCount++
                    require(rawEntryCount <= MAX_ZIP_ENTRIES) { "模型包条目超过 $MAX_ZIP_ENTRIES 上限" }

                    val rawName = ze.name.replace('\\', '/').trimStart('/')
                    if (rawName.isBlank() || rawName.startsWith("__MACOSX/") || rawName.endsWith("/.DS_Store")) {
                        drainEntry(null)
                        zis.closeEntry()
                        continue
                    }

                    val outFile = File(canonicalRoot, rawName).canonicalFile
                    require(outFile.path.startsWith(canonicalRoot.path + File.separator)) {
                        "检测到非法压缩包路径：$rawName"
                    }
                    if (ze.isDirectory) {
                        drainEntry(null)
                        outFile.mkdirs()
                    } else {
                        val lower = rawName.lowercase()
                        // 安全白名单：模型包严禁解压任何可执行脚本（.js/.html/.htm/.mjs），杜绝覆盖 Cubism Core
                        val allowed = ALLOWED_MODEL_EXTS.any { lower.endsWith(it) }
                        if (!allowed) {
                            drainEntry(null)
                            zis.closeEntry()
                            continue
                        }

                        outFile.parentFile?.mkdirs()
                        val entryStartBytes = totalBytes
                        FileOutputStream(outFile).use { fos ->
                            drainEntry(fos)
                        }
                        val entrySize = totalBytes - entryStartBytes
                        if (lower.endsWith(".json")) {
                            require(entrySize <= MAX_SINGLE_JSON_BYTES) { "模型 JSON 文件超过 2 MB 上限：$rawName" }
                        } else if (lower.endsWith(".moc3")) {
                            require(entrySize <= MAX_SINGLE_MOC3_BYTES) { "模型骨骼文件超过 20 MB 上限：$rawName" }
                        } else {
                            require(entrySize <= MAX_SINGLE_IMAGE_BYTES) { "单张模型贴图超过 16 MB 上限：$rawName" }
                        }
                        if (lower.endsWith(".model3.json") && modelJsonRel == null) {
                            StateRepository.validateJsonStructureBounds(outFile.readText(Charsets.UTF_8))
                            modelJsonRel = outFile.path
                                .removePrefix(canonicalRoot.path + File.separator)
                                .replace(File.separatorChar, '/')
                        } else if (lower.endsWith(".moc3")) {
                            foundMoc3 = true
                        }
                    }
                    zis.closeEntry()
                }
            }

            val finalModelJson = requireNotNull(modelJsonRel) {
                "压缩包中未找到 .model3.json，请导入标准 Live2D Cubism 4/5 模型包"
            }
            require(foundMoc3) { "压缩包中未找到 .moc3 骨骼文件" }

            val entry = Live2dModelEntry(
                id = modelId,
                name = cleanName,
                modelJsonRelPath = finalModelJson,
                targetRole = if (targetRole == "all") "all" else "lena",
                hasMoc3 = true,
                diskBytes = totalBytes,
            )

            synchronized(catalogLock) {
                ensureCatalogReadyForMutationLocked()
                check(!target.exists()) { "模型目录冲突，请重试导入" }
                target.parentFile?.mkdirs()
                if (!staging.renameTo(target)) {
                    val copied = staging.copyRecursively(target, overwrite = false)
                    if (!copied) {
                        target.deleteRecursively()
                        error("无法落盘模型目录，请检查存储空间")
                    }
                    staging.deleteRecursively()
                }
                val prevModels = _models.value
                val prevActive = _activeModelId.value
                _models.value = prevModels + entry
                _activeModelId.value = entry.id
                try {
                    saveMetaLocked()
                } catch (writeErr: Throwable) {
                    _models.value = prevModels
                    _activeModelId.value = prevActive
                    target.deleteRecursively()
                    throw writeErr
                }
            }
            entry
        } catch (t: Throwable) {
            staging.deleteRecursively()
            throw t
        }
    }

    private fun saveMetaLocked() {
        check(!catalogRecoveryBlocked) { "模型索引尚未完成恢复，已拒绝写入覆盖" }
        rootDir.mkdirs()
        val payload = json.encodeToString(
            Live2dCatalogMeta(
                activeModelId = _activeModelId.value,
                models = _models.value,
            ),
        )
        val tmp = File(rootDir, "catalog_${UUID.randomUUID().toString().take(8)}.tmp")
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(payload.toByteArray(Charsets.UTF_8))
                fos.flush()
                fos.fd.sync()
            }
        } catch (e: Throwable) {
            runCatching { if (tmp.exists()) tmp.delete() }
            throw e
        }
        atomicReplaceFile(tmp, metaFile) { f -> readCatalogStrict(f) }
    }

    /**
     * 通过 NIO `Files.readAttributes` 精确区分 `NoSuchFileException`（真正不存在）与其他元数据/权限 I/O 异常，
     * 避免 `File.exists() == false` 或 `File.length() == 0` 将瞬时访问失败误判为缺失或损坏。
     */
    private fun statRegularFile(file: File): FileStatResult = try {
        val attrs = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
        if (!attrs.isRegularFile) FileStatResult.IoError else FileStatResult.Regular(attrs.size())
    } catch (_: NoSuchFileException) {
        FileStatResult.Missing
    } catch (_: Exception) {
        FileStatResult.IoError
    }

    /**
     * 严格读取并区分目录 JSON 状态：
     * - Missing：内核明确返回 NoSuchFileException；
     * - IoError：元数据访问、文件读取或非序列化异常，严禁用旧备份覆盖；
     * - Corrupt：读取成功且明确为 JSON 语法/结构/反序列化错误（如 `{}`）；
     * - Valid：合法完整目录对象（允许合法空数组 `{"models":[]}`）。
     */
    private fun readCatalogStrict(file: File): FileCheckResult<Live2dCatalogMeta> {
        when (statRegularFile(file)) {
            FileStatResult.Missing -> return FileCheckResult.Missing
            FileStatResult.IoError -> return FileCheckResult.IoError
            is FileStatResult.Regular -> Unit
        }
        val text = try {
            String(Files.readAllBytes(file.toPath()), Charsets.UTF_8)
        } catch (_: NoSuchFileException) {
            return FileCheckResult.Missing
        } catch (_: Exception) {
            return FileCheckResult.IoError
        }
        return try {
            val elem = json.parseToJsonElement(text)
            val obj = elem as? JsonObject ?: return FileCheckResult.Corrupt
            if (obj["models"] !is JsonArray) return FileCheckResult.Corrupt
            FileCheckResult.Valid(json.decodeFromJsonElement<Live2dCatalogMeta>(obj))
        } catch (_: SerializationException) {
            FileCheckResult.Corrupt
        } catch (_: IllegalArgumentException) {
            FileCheckResult.Corrupt
        } catch (_: Exception) {
            FileCheckResult.IoError
        }
    }

    private fun checkCoreFile(file: File): FileCheckResult<Unit> {
        val size = when (val st = statRegularFile(file)) {
            FileStatResult.Missing -> return FileCheckResult.Missing
            FileStatResult.IoError -> return FileCheckResult.IoError
            is FileStatResult.Regular -> st.size
        }
        if (size !in MIN_CORE_JS_BYTES..MAX_CORE_JS_BYTES) return FileCheckResult.Corrupt
        val text = try {
            String(Files.readAllBytes(file.toPath()), Charsets.UTF_8)
        } catch (_: NoSuchFileException) {
            return FileCheckResult.Missing
        } catch (_: Exception) {
            return FileCheckResult.IoError
        }
        return if (
            text.contains("Live2DCubismCore") &&
            (text.contains("csmGetVersion") || text.contains("fromArrayBuffer"))
        ) {
            FileCheckResult.Valid(Unit)
        } else {
            FileCheckResult.Corrupt
        }
    }

    /**
     * 同目录原子替换 + 损坏目标安全回滚：
     * 1) `tmp` 与 `dest` 严格位于同一目录并已完成 `fd.sync()`，严禁向正式 `dest` 直接流式覆写；
     * 2) 仅当旧 `dest` 自身有效（或不存在有效 `.bak`）且两侧均非瞬时读取异常时才允许替换；
     * 3) 将旧 `dest` 备份为 `.bak`，再将 `tmp` 原子 rename 为 `dest`（仅在替换成功后才清理 `.bak`）；
     * 4) 任何异常均清理 `.tmp`/`.bak.tmp`/`.restore.tmp` 并按需无条件从 `.bak` 还原。
     */
    private fun atomicReplaceFile(tmp: File, dest: File, checkFile: (File) -> FileCheckResult<*>) {
        val parent = dest.parentFile ?: run {
            runCatching { if (tmp.exists()) tmp.delete() }
            error("目标目录不存在")
        }
        val bak = File(parent, "${dest.name}.bak")
        val bakTmp = File(parent, "${dest.name}.bak.tmp")
        val restoreTmp = File(parent, "${dest.name}.restore.tmp")
        var hasValidBak = false
        try {
            val destState = checkFile(dest)
            val bakState = checkFile(bak)
            check(destState !is FileCheckResult.IoError && bakState !is FileCheckResult.IoError) {
                "主文件或备份瞬时不可读，已拒绝修改 ${dest.name}"
            }
            check(!(destState !is FileCheckResult.Valid && bakState is FileCheckResult.Valid)) {
                "正式文件无效且存在唯一有效备份 ${bak.name}，已拒绝覆盖"
            }
            if (bakState !is FileCheckResult.Missing) check(bak.delete()) { "无法清理过期备份 ${bak.name}" }
            if (destState !is FileCheckResult.Missing) {
                if (dest.renameTo(bak)) {
                    hasValidBak = true
                } else {
                    FileOutputStream(bakTmp).use { fos ->
                        dest.inputStream().use { ins -> ins.copyTo(fos) }
                        fos.flush()
                        fos.fd.sync()
                    }
                    check(bakTmp.renameTo(bak)) { "无法创建原子备份 ${bak.name}" }
                    hasValidBak = true
                    check(dest.delete()) { "无法移除待替换旧文件 ${dest.name}" }
                }
            }
            check(tmp.renameTo(dest)) { "原子替换 ${dest.name} 失败" }
            if (hasValidBak && bak.exists()) bak.delete()
        } catch (e: Throwable) {
            runCatching { if (tmp.exists()) tmp.delete() }
            runCatching { if (bakTmp.exists()) bakTmp.delete() }
            if (hasValidBak && bak.exists()) {
                // 无论 dest 是否存在或部分写入，均清除并从有效 .bak 恢复
                runCatching { if (dest.exists()) dest.delete() }
                if (!bak.renameTo(dest)) {
                    runCatching {
                        FileOutputStream(restoreTmp).use { fos ->
                            bak.inputStream().use { ins -> ins.copyTo(fos) }
                            fos.flush()
                            fos.fd.sync()
                        }
                        if (restoreTmp.renameTo(dest)) bak.delete()
                    }
                    runCatching { if (restoreTmp.exists()) restoreTmp.delete() }
                }
            }
            throw e
        }
    }

    private fun promoteValidatedBackup(bak: File, dest: File, isValid: (File) -> Boolean): Boolean {
        val parent = dest.parentFile ?: return false
        if (dest.exists() && !dest.delete()) return false
        if (bak.renameTo(dest)) {
            return isValid(dest)
        }
        val restoreTmp = File(parent, "${dest.name}.restore.tmp")
        val restored = runCatching {
            FileOutputStream(restoreTmp).use { fos ->
                bak.inputStream().use { ins -> ins.copyTo(fos) }
                fos.flush()
                fos.fd.sync()
            }
            restoreTmp.renameTo(dest) && isValid(dest)
        }.getOrDefault(false)
        return if (restored) {
            bak.delete()
            true
        } else {
            runCatching { if (restoreTmp.exists()) restoreTmp.delete() }
            false
        }
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "model" }

    private fun readWithLimit(input: InputStream, limit: Int, msg: String): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16_384)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            require(total <= limit) { msg }
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    companion object {
        private const val MAX_MODEL_ZIP_BYTES = 80L * 1024L * 1024L
        private const val MAX_SINGLE_JSON_BYTES = 2L * 1024L * 1024L
        private const val MAX_SINGLE_MOC3_BYTES = 20L * 1024L * 1024L
        private const val MAX_SINGLE_IMAGE_BYTES = 16L * 1024L * 1024L
        private const val MAX_ZIP_ENTRIES = 600
        private const val MIN_CORE_JS_BYTES = 10_000
        private const val MAX_CORE_JS_BYTES = 3 * 1024 * 1024
        private val ALLOWED_MODEL_EXTS = listOf(
            ".model3.json",
            ".moc3",
            ".json",
            ".png",
            ".webp",
            ".jpg",
            ".jpeg",
            ".physics3.json",
            ".motion3.json",
            ".exp3.json",
            ".pose3.json",
            ".cdi3.json",
            ".userdata3.json",
        )
    }
}
