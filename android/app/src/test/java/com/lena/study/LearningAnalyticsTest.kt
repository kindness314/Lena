package com.lena.study

import com.lena.study.core.*
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.time.ZoneOffset

class LearningAnalyticsTest {
    @Test
    fun computesRetentionBucketsForecastAndLeeches() {
        val now = 1_760_000_000_000L
        val words = listOf(
            Word(id = "anchor", w = "anchor", zh = "锚"),
            Word(id = "perch", w = "perch", zh = "栖息"),
        )
        val states = mapOf(
            "anchor" to WordState(box = 1, due = now - 1000L, seen = 1, wrong = 4, lapses = 4),
            "perch" to WordState(box = 3, due = now + 2 * SrsEngine.DAY_MS, seen = 5, wrong = 0),
        )
        val log = listOf(
            JsonArray(listOf(JsonPrimitive("anchor"), JsonPrimitive(now - 5000L), JsonPrimitive(0), JsonPrimitive(1.0))),
            JsonArray(listOf(JsonPrimitive("perch"), JsonPrimitive(now - 4000L), JsonPrimitive(2), JsonPrimitive(5.0))),
            JsonArray(listOf(JsonPrimitive("perch"), JsonPrimitive(now - 3000L), JsonPrimitive(3), JsonPrimitive(0.0))),
        )
        val report = LearningAnalytics.computeLearningReport(words, states, log, now, ZoneOffset.UTC)
        assertEquals(3, report.totalReviews)
        assertEquals(2, report.retentionSamples)
        assertEquals(0.5, report.overallRetention!!, 0.001)
        assertEquals(1, report.forecast14Days[0].count)
        assertEquals(1, report.forecast14Days[2].count)
        assertEquals(1, report.leeches.size)
        assertEquals("anchor", report.leeches[0].w)
    }

    @Test
    fun clozeBuildsSingleOccurrenceOnlyAndAvoidsBadBoundaries() {
        val ok = LearningAnalytics.buildClozeFromContext("The bridge deteriorated over winter.", "deteriorate", "deteriorated")
        assertNotNull(ok)
        assertEquals("The bridge ____ over winter.", ok!!.masked)
        assertTrue(LearningAnalytics.scoreClozeAnswer("Deteriorated", ok.answer, "deteriorate"))
        assertTrue(LearningAnalytics.scoreClozeAnswer("deteriorate", ok.answer, "deteriorate"))
        assertFalse(LearningAnalytics.scoreClozeAnswer("wrong", ok.answer, "deteriorate"))

        assertNull(LearningAnalytics.buildClozeFromContext("To deteriorate slowly is still to deteriorate.", "deteriorate"))
        assertNull(LearningAnalytics.buildClozeFromContext("She is a well-known author.", "well"))
        assertNull(LearningAnalytics.buildClozeFromContext("We can't leave now.", "can"))
    }

    @Test
    fun backupRoundTripsImportsContextsAndWebPrefs() {
        val dir = Files.createTempDirectory("lena-backup-n2-test").toFile()
        try {
            val repo = StateRepository(dir)
            val imports = listOf(
                ImportedArticle(id = "own-1", title = "My Essay", createdAt = 100L, paragraphs = listOf("A harbor in autumn.")),
            )
            val contexts = mapOf(
                "harbor" to listOf(
                    SavedWordContext(
                        sentence = "A quiet harbor in autumn.",
                        surface = "harbor",
                        sourceType = "read",
                        sourceId = "own-1",
                        sourceTitle = "My Essay",
                        addedAt = 200L,
                    ),
                ),
            )
            val raw = repo.exportBackupJson(
                state = AppState(),
                campaign = BookCampaign(),
                nativePrefs = NativePrefs(readerFontSize = 20, readerLineScale = 1.9f, galHideSprite = true),
                importedArticles = imports,
                wordContexts = contexts,
            )
            val parsed = repo.parseBackupFull(raw)
            assertEquals(1, parsed.imports?.size)
            assertEquals("My Essay", parsed.imports?.first()?.title)
            assertEquals(1, parsed.contexts?.get("harbor")?.size)
            val restoredPrefs = StateRepository.applyWebPrefsToNative(parsed.state.prefs, NativePrefs())
            assertEquals(20, restoredPrefs.readerFontSize)
            assertTrue(restoredPrefs.galHideSprite)
        } finally {
            dir.deleteRecursively()
        }
    }
}
