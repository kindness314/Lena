package com.lena.study

import com.lena.study.core.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * 跨端 Golden 向量一致性测试：
 * 读取与 Web 端 vitest 完全一致的 tests/golden 目录下的 JSON 向量，
 * 防止 SRS、剧情存档、备份迁移与语音 URL 策略在 Web 与 Android 之间发生漂移。
 */
class GoldenParityTest {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private fun goldenFile(name: String): File {
        val candidates = listOf(
            File("../../tests/golden/$name"),
            File("../tests/golden/$name"),
            File("tests/golden/$name"),
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Missing golden fixture: $name (checked ${candidates.map { it.absolutePath }})")
    }

    private fun parseRating(raw: String): RecallRating = when (raw) {
        "again" -> RecallRating.AGAIN
        "hard" -> RecallRating.HARD
        "good" -> RecallRating.GOOD
        "easy" -> RecallRating.EASY
        else -> error("Unknown rating: $raw")
    }

    private fun assertWordStateEquals(label: String, expected: WordState, actual: WordState) {
        assertEquals("$label.box", expected.box, actual.box)
        assertEquals("$label.due", expected.due, actual.due)
        assertEquals("$label.seen", expected.seen, actual.seen)
        assertEquals("$label.wrong", expected.wrong, actual.wrong)
        assertEquals("$label.lapses", expected.lapses, actual.lapses)
        assertEquals("$label.last", expected.last, actual.last)
        if (expected.s != null) {
            assertEquals("$label.s", expected.s, actual.s ?: Double.NaN, 0.001)
        }
        if (expected.d != null) {
            assertEquals("$label.d", expected.d, actual.d ?: Double.NaN, 0.001)
        }
    }

    @Test
    fun matchesWebSrsGoldenVectors() {
        val root = json.parseToJsonElement(goldenFile("srs.json").readText(Charsets.UTF_8)).jsonObject

        for (el in root["rateCases"]!!.jsonArray) {
            val obj = el.jsonObject
            val label = obj["label"]!!.jsonPrimitive.content
            val input = json.decodeFromJsonElement<WordState>(obj["input"]!!)
            val rating = parseRating(obj["rating"]!!.jsonPrimitive.content)
            val now = obj["now"]!!.jsonPrimitive.long
            val early = obj["early"]!!.jsonPrimitive.boolean
            val softLapse = obj["softLapse"]!!.jsonPrimitive.boolean
            val expected = json.decodeFromJsonElement<WordState>(obj["expected"]!!)
            val actual = SrsEngine.rateBox(input, rating, now, early = early, softLapse = softLapse)
            assertWordStateEquals(label, expected, actual)
        }

        for (el in root["answerCases"]!!.jsonArray) {
            val obj = el.jsonObject
            val label = obj["label"]!!.jsonPrimitive.content
            val input = json.decodeFromJsonElement<WordState>(obj["input"]!!)
            val correct = obj["correct"]!!.jsonPrimitive.boolean
            val now = obj["now"]!!.jsonPrimitive.long
            val expected = json.decodeFromJsonElement<WordState>(obj["expected"]!!)
            val actual = SrsEngine.answerBox(input, correct, now)
            assertWordStateEquals(label, expected, actual)
        }

        for (el in root["leechCases"]!!.jsonArray) {
            val obj = el.jsonObject
            val input = json.decodeFromJsonElement<WordState>(obj["input"]!!)
            val expected = obj["expected"]!!.jsonPrimitive.boolean
            assertEquals(expected, SrsEngine.isLeech(input))
        }

        for (el in root["formatDueCases"]!!.jsonArray) {
            val obj = el.jsonObject
            val diffMs = obj["diffMs"]!!.jsonPrimitive.long
            val now = obj["now"]!!.jsonPrimitive.long
            val expected = obj["expected"]!!.jsonPrimitive.content
            assertEquals("formatDue($diffMs)", expected, SrsEngine.formatDue(now + diffMs, now))
        }
    }

    @Test
    fun matchesWebCampaignSanitizationGoldenVectors() {
        val root = json.parseToJsonElement(goldenFile("campaign.json").readText(Charsets.UTF_8)).jsonObject
        val dirtyObj = root["sanitizeDirty"]!!.jsonObject
        val rawCamp = json.decodeFromJsonElement<BookCampaign>(dirtyObj["raw"]!!)
        val expectedCamp = json.decodeFromJsonElement<BookCampaign>(dirtyObj["expected"]!!)
        val actual = StateRepository.sanitizeBookCampaign(rawCamp)

        assertEquals(expectedCamp.version, actual.version)
        assertEquals(expectedCamp.translation, actual.translation)
        assertEquals(expectedCamp.books.keys, actual.books.keys)
        for ((bookId, expectedRoute) in expectedCamp.books) {
            val actualRoute = actual.books[bookId]!!
            assertEquals("$bookId.path", expectedRoute.path, actualRoute.path)
            assertEquals("$bookId.forks", expectedRoute.forks, actualRoute.forks)
            assertEquals("$bookId.completed", expectedRoute.completed, actualRoute.completed)
        }
        assertEquals(expectedCamp.journal.size, actual.journal.size)
        for (i in expectedCamp.journal.indices) {
            assertEquals(expectedCamp.journal[i][0].content, actual.journal[i][0].content)
            assertEquals(expectedCamp.journal[i][1].int, actual.journal[i][1].int)
            assertEquals(expectedCamp.journal[i][2].int, actual.journal[i][2].int)
        }

        // 同步校验 advancedAndRewound 与 legacyMigration 两组向量，避免测试覆盖盲区
        val advRew = root["advancedAndRewound"]!!.jsonObject
        val afterAdv = json.decodeFromJsonElement<BookCampaign>(advRew["afterAdvance"]!!)
        val afterRew = json.decodeFromJsonElement<BookCampaign>(advRew["afterRewind"]!!)
        assertEquals(afterAdv.books["cet6"]!!.completed, StateRepository.sanitizeBookCampaign(afterAdv).books["cet6"]!!.completed)
        assertEquals(afterRew.books["cet6"]!!.path, StateRepository.sanitizeBookCampaign(afterRew).books["cet6"]!!.path)
        assertEquals(afterRew.books["cet6"]!!.completed, StateRepository.sanitizeBookCampaign(afterRew).books["cet6"]!!.completed)

        val legMig = root["legacyMigration"]!!.jsonObject
        val legBase = json.decodeFromJsonElement<BookCampaign>(legMig["base"]!!)
        val legExpected = json.decodeFromJsonElement<BookCampaign>(legMig["expected"]!!)
        val legRawBackup = """{"v":1,"words":{},"chat":{"day":"2026-01-01","msgs":[],"idx":0},"goals":[],"settings":{"quota":12,"newCap":8,"sound":true},"campaign":${legMig["legacyRaw"]!!}}"""
        val (_, migratedCamp, _) = StateRepository.parseBackupStrict(legRawBackup, legBase)
        assertNotNull(migratedCamp)
        assertEquals(legExpected.books["cet6"]!!.path, migratedCamp!!.books["cet6"]!!.path)
        assertEquals(legExpected.books["cet6"]!!.completed, migratedCamp.books["cet6"]!!.completed)
        assertEquals(legExpected.books["toefl"]!!.path, migratedCamp.books["toefl"]!!.path)
    }

    @Test
    fun matchesWebBackupGoldenVectors() {
        val root = json.parseToJsonElement(goldenFile("backup.json").readText(Charsets.UTF_8)).jsonObject

        val rt = root["roundTrip"]!!.jsonObject
        val (st, camp, _) = StateRepository.parseBackupStrict(rt["raw"]!!.jsonPrimitive.content)
        assertEquals(rt["expectedWordsCount"]!!.jsonPrimitive.int, st.words.size)
        assertEquals(rt["expectedBook"]!!.jsonPrimitive.content, st.settings.book)
        assertEquals(rt["expectedQuota"]!!.jsonPrimitive.int, st.settings.quota)
        val expectedInbox = rt["expectedInboxWords"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(expectedInbox, st.inbox.map { it.w })
        val expectedIeltsPath = rt["expectedIeltsPath"]!!.jsonArray.map { it.jsonPrimitive.int }
        assertEquals(expectedIeltsPath, camp!!.books["ielts"]!!.path)
        assertEquals(rt["expectedJournalCount"]!!.jsonPrimitive.int, camp.journal.size)

        val leg = root["legacyBackup"]!!.jsonObject
        val existingCamp = json.decodeFromJsonElement<BookCampaign>(leg["existingCampaign"]!!)
        val (_, migratedCamp, _) = StateRepository.parseBackupStrict(leg["raw"]!!.jsonPrimitive.content, existingCamp)
        val expectedCet6Path = leg["expectedCet6Path"]!!.jsonArray.map { it.jsonPrimitive.int }
        val expectedToeflPath = leg["expectedToeflPath"]!!.jsonArray.map { it.jsonPrimitive.int }
        assertEquals(expectedCet6Path, migratedCamp!!.books["cet6"]!!.path)
        assertEquals(expectedToeflPath, migratedCamp.books["toefl"]!!.path)

        for (bad in root["invalidPayloads"]!!.jsonArray) {
            val failed = runCatching { StateRepository.parseBackupStrict(bad.jsonPrimitive.content) }.isFailure
            assertTrue("Expected Android to reject invalid payload: ${bad.jsonPrimitive.content}", failed)
        }
    }

    @Test
    fun matchesWebVoiceUrlGoldenVectors() {
        val root = json.parseToJsonElement(goldenFile("voice-urls.json").readText(Charsets.UTF_8)).jsonObject
        for (el in root["validHttps"]!!.jsonArray) {
            val obj = el.jsonObject
            val raw = obj["raw"]!!.jsonPrimitive.content
            val expected = obj["expected"]!!.jsonPrimitive.content
            assertEquals(expected, normalizeVoiceBaseUrl(raw))
        }
        for (el in root["rejectedBoth"]!!.jsonArray) {
            val bad = el.jsonPrimitive.content
            try {
                normalizeVoiceBaseUrl(bad)
                fail("Expected Android to reject URL: $bad")
            } catch (_: VoiceProviderException) {
                // expected
            }
        }
    }

    @Test
    fun matchesWebParityExtraGoldenVectors() {
        val root = json.parseToJsonElement(goldenFile("parity-extra.json").readText(Charsets.UTF_8)).jsonObject
        val spec = root["sharedSpec"]!!.jsonObject
        assertEquals(spec["quotaMin"]!!.jsonPrimitive.int, SharedSpec.QUOTA_MIN)
        assertEquals(spec["quotaMax"]!!.jsonPrimitive.int, SharedSpec.QUOTA_MAX)
        assertEquals(spec["visitDaysMax"]!!.jsonPrimitive.int, SharedSpec.VISIT_DAYS_MAX)
        assertEquals(spec["inboxMax"]!!.jsonPrimitive.int, SharedSpec.INBOX_MAX)
        assertEquals(spec["reviewRetryMax"]!!.jsonPrimitive.int, SharedSpec.REVIEW_RETRY_MAX)
        assertEquals(spec["blitzWavePairs"]!!.jsonPrimitive.int, SharedSpec.BLITZ_WAVE_PAIRS)
        assertEquals(spec["wordleGoodMaxAttempts"]!!.jsonPrimitive.int, SharedSpec.WORDLE_GOOD_MAX_ATTEMPTS)

        for (el in root["eyeSamples"]!!.jsonArray) {
            val obj = el.jsonObject
            val blink = obj["blink"]!!.jsonPrimitive.double.toFloat()
            val exp = obj["expected"]!!.jsonObject
            val act = computeEyeRenderWeights(blink)
            assertEquals("eye($blink).drawGaze", exp["drawGaze"]!!.jsonPrimitive.boolean, act.drawGaze)
            assertEquals("eye($blink).gazeRecenterScale", exp["gazeRecenterScale"]!!.jsonPrimitive.double, act.gazeRecenterScale.toDouble(), 0.001)
            assertEquals("eye($blink).eyesHalfAlpha", exp["eyesHalfAlpha"]!!.jsonPrimitive.double, act.eyesHalfAlpha.toDouble(), 0.001)
            assertEquals("eye($blink).eyesClosedAlpha", exp["eyesClosedAlpha"]!!.jsonPrimitive.double, act.eyesClosedAlpha.toDouble(), 0.001)
        }

        for (el in root["wordleCases"]!!.jsonArray) {
            val obj = el.jsonObject
            val guess = obj["guess"]!!.jsonPrimitive.content
            val target = obj["target"]!!.jsonPrimitive.content
            val expected = obj["expected"]!!.jsonArray.map { it.jsonPrimitive.content }
            val actual = GameEngine.evaluateWordleGuess(guess, target).map { it.name.lowercase() }
            assertEquals("wordle($guess,$target)", expected, actual)
        }

        for (el in root["comboCases"]!!.jsonArray) {
            val obj = el.jsonObject
            val streak = obj["streak"]!!.jsonPrimitive.int
            val expected = obj["expected"]!!.jsonPrimitive.int
            assertEquals("combo($streak)", expected, GameEngine.comboMultiplier(streak))
        }
    }
}
