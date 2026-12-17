package com.lena.study

import com.lena.study.core.RecallRating
import com.lena.study.core.SrsEngine
import com.lena.study.core.WordState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SrsEngineTest {
    @Test
    fun rateBoxIsStrictlyMonotonicAcrossAllBoxes() {
        val now = 1_000_000L
        for (box in 0..5) {
            val base = WordState(box = box, due = now, seen = box + 1, wrong = 0)
            val again = SrsEngine.rateBox(base, RecallRating.AGAIN, now)
            val hard = SrsEngine.rateBox(base, RecallRating.HARD, now)
            val good = SrsEngine.rateBox(base, RecallRating.GOOD, now)
            val easy = SrsEngine.rateBox(base, RecallRating.EASY, now)
            assertTrue("box $box again < hard", again.due < hard.due)
            assertTrue("box $box hard < good", hard.due < good.due)
            assertTrue("box $box good < easy", good.due < easy.due)
        }
    }

    @Test
    fun earlyConsolidationPreventsFarmingAndStaysMonotonic() {
        val now = 1_000_000L
        val soon = WordState(box = 3, due = now + 2 * SrsEngine.HOUR_MS, seen = 5, wrong = 0, s = 7.0, d = 5.0)
        val again = SrsEngine.rateBox(soon, RecallRating.AGAIN, now)
        val hard = SrsEngine.rateBox(soon, RecallRating.HARD, now)
        val good = SrsEngine.rateBox(soon, RecallRating.GOOD, now)
        val easy = SrsEngine.rateBox(soon, RecallRating.EASY, now)
        assertEquals(3, easy.box)
        assertTrue(again.due < hard.due)
        assertTrue(hard.due < good.due)
        assertTrue(good.due < easy.due)
    }

    @Test
    fun matureBox5GrowsBeyond30DaysAndLeechDetectionWorks() {
        val now = 0L
        val next = SrsEngine.answerBox(WordState(box = 5, due = 0L, seen = 9, wrong = 0), true, now)
        assertEquals(5, next.box)
        assertTrue(next.due > SrsEngine.INTERVALS[5])
        assertTrue(SrsEngine.isLeech(WordState(box = 0, due = 0L, seen = 2, wrong = 3)))
        assertFalse(SrsEngine.isLeech(WordState(box = 2, due = 0L, seen = 5, wrong = 3)))
    }

    @Test
    fun capsRepeatedEarlyConsolidationAndMatureEasyAt240Days() {
        val now = 1_000_000L
        var cur = WordState(box = 1, due = now + 2 * SrsEngine.DAY_MS, seen = 2, wrong = 0, s = 2.0, d = 5.0)
        repeat(40) {
            cur = SrsEngine.rateBox(cur, RecallRating.EASY, now)
        }
        assertEquals(1, cur.box)
        assertTrue(cur.due - now <= SrsEngine.INTERVALS[2])
        assertTrue((cur.s ?: 0.0) <= 4.0)

        // P1-11: 历史已超限的 box 1 记录在提前巩固时也收敛至下一盒 4 天上限内
        val historicalOver = WordState(box = 1, due = now + 10L * SrsEngine.DAY_MS, seen = 2, wrong = 0, s = 10.0, d = 5.0)
        val overHard = SrsEngine.rateBox(historicalOver, RecallRating.HARD, now)
        val overEasy = SrsEngine.rateBox(historicalOver, RecallRating.EASY, now)
        assertTrue(overHard.due - now <= SrsEngine.INTERVALS[2])
        assertTrue(overEasy.due - now <= SrsEngine.INTERVALS[2])
        assertTrue((overEasy.s ?: 0.0) <= 4.0)

        val maxBox5 = WordState(box = 5, due = now, seen = 20, wrong = 0, s = 240.0, d = 2.0)
        val againMax = SrsEngine.rateBox(maxBox5, RecallRating.AGAIN, now)
        val hardMax = SrsEngine.rateBox(maxBox5, RecallRating.HARD, now)
        val goodMax = SrsEngine.rateBox(maxBox5, RecallRating.GOOD, now)
        val easyMax = SrsEngine.rateBox(maxBox5, RecallRating.EASY, now)
        assertTrue(againMax.due < hardMax.due)
        assertTrue(hardMax.due <= goodMax.due)
        assertTrue(goodMax.due <= easyMax.due)
        assertTrue(easyMax.due - now <= 240L * SrsEngine.DAY_MS)
        assertTrue((easyMax.s ?: 0.0) <= 240.0)
        // 熟词 240 天点 HARD 应平滑按 prevS 收缩（>100天），而非断崖跌至 21 天
        assertTrue(hardMax.due - now > 100L * SrsEngine.DAY_MS)
    }

    @Test
    fun newWordFirstHitStaysBox0For1DayThenPromotes() {
        val now = 1_000_000L
        val first = SrsEngine.answerBox(WordState(box = 0, due = now, seen = 0, wrong = 0), true, now)
        assertEquals(0, first.box)
        assertEquals(now + SrsEngine.DAY_MS, first.due)
        assertEquals(1, first.seen)

        val second = SrsEngine.answerBox(first, true, first.due)
        assertEquals(1, second.box)
        assertEquals(first.due + SrsEngine.INTERVALS[1], second.due)
        assertEquals(2, second.seen)
    }
}
