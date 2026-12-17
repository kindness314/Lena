package com.lena.study.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

enum class RecallRating { AGAIN, HARD, GOOD, EASY }

enum class WordStage { NEW, LEARNING, FAMILIAR, MASTERED }

object SrsEngine {
    const val HOUR_MS = 3_600_000L
    const val DAY_MS = 86_400_000L
    const val REVIEW_BATCH = 8
    private const val MAX_STABILITY_DAYS = 240.0

    val INTERVALS = longArrayOf(
        DAY_MS,
        2 * DAY_MS,
        4 * DAY_MS,
        7 * DAY_MS,
        15 * DAY_MS,
        30 * DAY_MS,
    )

    private val BOX_DAYS = doubleArrayOf(1.0, 2.0, 4.0, 7.0, 15.0, 30.0)

    private fun clamp(v: Double, lo: Double, hi: Double): Double = min(hi, max(lo, v))
    // 与 JS Math.round (floor(x + 0.5)) 保持严格一致，避免 JVM 银行家舍入导致跨端漂移
    private fun jsRound(v: Double): Double = floor(v + 0.5)
    private fun round1(v: Double): Double = jsRound(v * 10.0) / 10.0

    private fun deriveStability(s: WordState): Double {
        val stored = s.s
        if (stored != null && stored.isFinite() && stored > 0.0) return stored
        return BOX_DAYS[s.box.coerceIn(0, BOX_DAYS.lastIndex)]
    }

    private const val MAX_COUNT = 1_000_000
    private const val MAX_EPOCH_MS = 4_102_444_800_000L // 2100-01-01T00:00:00Z

    private fun safeInc(v: Int): Int = (v.toLong() + 1L).coerceIn(0L, MAX_COUNT.toLong()).toInt()
    private fun safeAddMs(base: Long, delta: Long): Long =
        if (base >= MAX_EPOCH_MS - delta) MAX_EPOCH_MS else (base + delta).coerceAtLeast(0L)

    private fun deriveDifficulty(s: WordState): Double {
        val stored = s.d
        if (stored != null && stored.isFinite()) return clamp(stored, 1.0, 10.0)
        val total = s.seen.toLong() + s.wrong.toLong()
        if (total <= 0L) return 5.0
        return clamp(round1(4.5 + (s.wrong.toDouble() / total.toDouble()) * 4.5), 1.0, 10.0)
    }

    fun isTouched(s: WordState?): Boolean = s != null && (s.seen.toLong() + s.wrong.toLong() > 0L)

    fun stageOf(s: WordState?): WordStage {
        if (!isTouched(s) || s == null) return WordStage.NEW
        return when {
            s.box >= 4 -> WordStage.MASTERED
            s.box >= 2 -> WordStage.FAMILIAR
            else -> WordStage.LEARNING
        }
    }

    fun isLeech(s: WordState?): Boolean {
        if (s == null || s.wrong < 3) return false
        val total = s.seen.toLong() + s.wrong.toLong()
        return total > 0L && s.seen.toDouble() / total.toDouble() < 0.5
    }

    fun answerBox(s: WordState, correct: Boolean, now: Long): WordState {
        val safeBox = s.box.coerceIn(0, INTERVALS.lastIndex)
        val prevS = deriveStability(s)
        val prevD = deriveDifficulty(s)
        val lapses = s.lapses ?: 0

        if (!correct) {
            val box = when {
                safeBox >= 5 -> 2
                safeBox >= 3 -> 1
                else -> 0
            }
            val nextS = if (box == 0) 1.0 else clamp(round1(prevS * 0.35), 1.5, 6.0)
            return WordState(
                box = box,
                due = safeAddMs(now, 12 * HOUR_MS),
                seen = s.seen,
                wrong = safeInc(s.wrong),
                s = nextS,
                d = clamp(round1(prevD + 0.8), 1.0, 10.0),
                lapses = safeInc(lapses),
                last = now,
            )
        }

        // 新词首次答对保持在 box 0（次日复查 1 天），抑制四选一 25% 盲猜直接升盒；第二次答对再进入 box 1
        if (safeBox == 0 && s.seen == 0 && s.wrong == 0) {
            return WordState(
                box = 0,
                due = safeAddMs(now, DAY_MS),
                seen = 1,
                wrong = 0,
                s = 1.0,
                d = clamp(round1(prevD - 0.15), 1.0, 10.0),
                lapses = lapses,
                last = now,
            )
        }

        val nextBox = min(safeBox + 1, INTERVALS.lastIndex)
        if (safeBox >= INTERVALS.lastIndex) {
            val factor = clamp(2.1 - (prevD - 5.0) * 0.08, 1.4, 2.3)
            val nextS = clamp(jsRound(max(30.0, prevS) * factor), 30.0, MAX_STABILITY_DAYS)
            return WordState(
                box = nextBox,
                due = safeAddMs(now, (nextS * DAY_MS).roundToLong()),
                seen = safeInc(s.seen),
                wrong = s.wrong,
                s = nextS,
                d = clamp(round1(prevD - 0.15), 1.0, 10.0),
                lapses = lapses,
                last = now,
            )
        }

        val baseDays = BOX_DAYS[nextBox]
        return WordState(
            box = nextBox,
            due = safeAddMs(now, INTERVALS[nextBox]),
            seen = safeInc(s.seen),
            wrong = s.wrong,
            s = max(baseDays, jsRound(prevS * 1.4)),
            d = clamp(round1(prevD - 0.15), 1.0, 10.0),
            lapses = lapses,
            last = now,
        )
    }

    /**
     * 四档主动回忆（轻量 FSRS）：
     * - 未触达封顶前严格满足 again < hard < good < easy；达到下一盒提前封顶或 240 天硬上限时满足 again < hard <= good <= easy <= cap；
     * - 提前巩固（s.due > now）不跳盒，仅平滑加固稳定度，防 5 分钟刷满 box 5。
     */
    fun rateBox(
        s: WordState,
        rating: RecallRating,
        now: Long,
        early: Boolean? = null,
        softLapse: Boolean = false,
    ): WordState {
        val safeBox = s.box.coerceIn(0, INTERVALS.lastIndex)
        val prevS = deriveStability(s)
        val prevD = deriveDifficulty(s)
        val lapses = s.lapses ?: 0
        val isEarly = early ?: (s.seen.toLong() + s.wrong.toLong() > 0L && s.due > now)

        if (rating == RecallRating.AGAIN) {
            val box = if (softLapse) max(0, safeBox - 1)
            else when {
                safeBox >= 5 -> 2
                safeBox >= 3 -> 1
                else -> 0
            }
            val nextS = if (box == 0) 0.5 else clamp(round1(prevS * 0.35), 1.0, 5.0)
            return WordState(
                box = box,
                due = safeAddMs(now, 12 * HOUR_MS),
                seen = s.seen,
                wrong = safeInc(s.wrong),
                s = nextS,
                d = clamp(round1(prevD + 1.0), 1.0, 10.0),
                lapses = safeInc(lapses),
                last = now,
            )
        }

        if (isEarly) {
            val maxDue = safeAddMs(now, (MAX_STABILITY_DAYS * DAY_MS).roundToLong())
            val boxCapMs = if (safeBox < INTERVALS.lastIndex) {
                INTERVALS[safeBox + 1]
            } else {
                (MAX_STABILITY_DAYS * DAY_MS).roundToLong()
            }
            val earlyCapDue = min(maxDue, safeAddMs(now, boxCapMs))
            val keepDue = min(earlyCapDue, max(s.due.coerceAtMost(MAX_EPOCH_MS), safeAddMs(now, 18 * HOUR_MS)))
            val bonusMs = when (rating) {
                RecallRating.EASY -> 12 * HOUR_MS
                RecallRating.GOOD -> 4 * HOUR_MS
                else -> 0L
            }
            val cappedDue = min(earlyCapDue, safeAddMs(keepDue, bonusMs))
            val maxEarlyS = if (safeBox < BOX_DAYS.lastIndex) {
                BOX_DAYS[safeBox + 1]
            } else {
                MAX_STABILITY_DAYS
            }
            val dDelta = when (rating) {
                RecallRating.EASY -> -0.2
                RecallRating.GOOD -> -0.05
                else -> 0.1
            }
            return WordState(
                box = s.box,
                due = cappedDue,
                seen = s.seen,
                wrong = s.wrong,
                s = clamp(round1(prevS + if (rating == RecallRating.EASY) 0.5 else 0.2), 0.5, min(MAX_STABILITY_DAYS, maxEarlyS)),
                d = clamp(round1(prevD + dDelta), 1.0, 10.0),
                lapses = lapses,
                last = now,
            )
        }

        if (rating == RecallRating.HARD) {
            val box = s.box.coerceIn(0, INTERVALS.lastIndex)
            val goodInterval = (answerBox(s, true, now).due - now).coerceAtLeast(DAY_MS)
            val baseMs = max(INTERVALS[box], jsRound(prevS * DAY_MS).roundToLong())
            val maxInterval = (MAX_STABILITY_DAYS * DAY_MS).roundToLong()
            val interval = if (box == 0) {
                18 * HOUR_MS
            } else {
                min(
                    maxInterval,
                    max(DAY_MS, min(jsRound(baseMs * 0.65).roundToLong(), max(DAY_MS, goodInterval - DAY_MS))),
                )
            }
            return WordState(
                box = box,
                due = safeAddMs(now, interval),
                seen = safeInc(s.seen),
                wrong = s.wrong,
                s = clamp(round1(interval.toDouble() / DAY_MS), 0.75, MAX_STABILITY_DAYS),
                d = clamp(round1(prevD + 0.3), 1.0, 10.0),
                lapses = lapses,
                last = now,
            )
        }

        if (rating == RecallRating.GOOD) {
            return answerBox(s, true, now)
        }

        val goodNext = answerBox(s, true, now)
        val box = min(safeBox + 2, INTERVALS.lastIndex)
        val maxInterval = (MAX_STABILITY_DAYS * DAY_MS).roundToLong()
        var interval = INTERVALS[box]
        if (safeBox >= INTERVALS.lastIndex - 1) {
            val factor = clamp(2.6 - (prevD - 5.0) * 0.08, 1.8, 2.8)
            val days = clamp(jsRound(max(15.0, prevS) * factor), 30.0, MAX_STABILITY_DAYS)
            interval = max(interval, (days * DAY_MS).roundToLong())
        }
        interval = min(maxInterval, max(interval, goodNext.due - now + DAY_MS))
        return WordState(
            box = box,
            due = safeAddMs(now, interval),
            seen = safeInc(s.seen),
            wrong = s.wrong,
            s = clamp(jsRound(interval.toDouble() / DAY_MS), 2.0, MAX_STABILITY_DAYS),
            d = clamp(round1(prevD - 0.4), 1.0, 10.0),
            lapses = lapses,
            last = now,
        )
    }

    fun previewRatingDue(s: WordState?, rating: RecallRating, now: Long): Long {
        val base = s ?: WordState(box = 0, due = now, seen = 0, wrong = 0)
        return rateBox(base, rating, now).due
    }

    fun formatDue(due: Long, now: Long): String {
        val diff = due - now
        if (diff <= 0L) return "现在"
        val mins = ((diff + 59_999L) / 60_000L).coerceAtLeast(1L)
        if (mins < 60L) return "${mins} 分钟后"
        val hours = (diff + HOUR_MS - 1L) / HOUR_MS
        if (hours < 36L) return "${hours} 小时后"
        val days = (diff + DAY_MS - 1L) / DAY_MS
        return "${days} 天后"
    }

    fun describeProgress(s: WordState?): String {
        if (!isTouched(s) || s == null) return "还没答过这个词。"
        val label = when (stageOf(s)) {
            WordStage.MASTERED -> "已掌握"
            WordStage.FAMILIAR -> "熟悉"
            else -> "学习中"
        }
        val total = s.seen.toLong() + s.wrong.toLong()
        val acc = if (total > 0L) " · 正确率 ${(s.seen.toLong() * 100L) / total}%" else ""
        return "$label · 对 ${s.seen} 次 / 错 ${s.wrong} 次$acc"
    }

    fun localDay(epochMs: Long = System.currentTimeMillis()): String {
        return Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    }

    fun last30Days(epochMs: Long = System.currentTimeMillis()): List<LocalDate> {
        val today = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
        return (29 downTo 0).map { today.minusDays(it.toLong()) }
    }
}
