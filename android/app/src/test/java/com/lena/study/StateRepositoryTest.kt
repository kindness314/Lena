package com.lena.study

import com.lena.study.core.*
import com.lena.study.ui.importedArticleContentHash
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class StateRepositoryTest {
    @Test
    fun sanitizeAppStateClampsDangerousBoundsAndDeduplicatesChatIds() {
        val dirty = AppState(
            v = 1,
            words = mapOf(
                "anchor" to WordState(box = -3, due = -50L, seen = -2, wrong = -1, s = Double.NaN, d = 99.0, lapses = -4),
                "seam" to WordState(box = 99, due = 1000L, seen = 5, wrong = 1, s = 999.0, d = -2.0),
                "" to WordState(box = 1, due = 1L),
            ),
            chat = ChatSession(
                day = "2026-12-13",
                msgs = listOf(
                    ChatMsg(id = "dup", w = "anchor", zh = "锚", opts = listOf("锚", "船"), correct = 9, picked = -1),
                    ChatMsg(id = "dup", w = "seam", zh = "接缝", opts = listOf("接缝", "雨"), correct = -2, picked = 1),
                    ChatMsg(id = "bad", w = "onlyone", zh = "单选项", opts = listOf("单选项"), correct = 0),
                ),
                idx = -5,
            ),
            settings = Settings(quota = 99, newCap = 50, speechRate = 5.0f, book = "unknown_book", accent = "jp"),
            goals = listOf(
                Goal("g1", "六级", "2026-12-20"),
                Goal("g2", "坏日期", "not-a-date"),
                Goal("g3", "", "2026-12-20"),
            ),
            visitDays = listOf("2026-12-13", "2026-12-13", "invalid", "2026-12-12"),
        )

        val (clean, warnings) = StateRepository.sanitizeAppState(dirty)

        assertEquals(2, clean.words.size)
        val anchor = clean.words["anchor"]!!
        assertEquals(0, anchor.box)
        assertEquals(0L, anchor.due)
        assertEquals(0, anchor.seen)
        assertEquals(0, anchor.wrong)
        assertNull(anchor.s)
        assertEquals(10.0, anchor.d!!, 0.001)
        assertEquals(0, anchor.lapses)

        val seam = clean.words["seam"]!!
        assertEquals(5, seam.box)
        assertEquals(240.0, seam.s!!, 0.001)
        assertEquals(1.0, seam.d!!, 0.001)

        assertEquals(2, clean.chat.msgs.size)
        assertEquals(2, clean.chat.msgs.map { it.id }.toSet().size)
        assertEquals(0, clean.chat.idx)
        assertEquals(1, clean.chat.msgs[0].correct)
        assertNull(clean.chat.msgs[0].picked)
        assertEquals(0, clean.chat.msgs[1].correct)

        assertEquals("cet6", clean.settings.book)
        assertEquals(30, clean.settings.quota)
        assertEquals(30, clean.settings.newCap)
        assertEquals(MAX_SPEECH_RATE, clean.settings.speechRate, 0.001f)
        assertEquals("us", clean.settings.accent)
        assertTrue(warnings.any { it.contains("未识别的词书") })

        assertEquals(1, clean.goals.size)
        assertEquals(listOf("2026-12-12", "2026-12-13"), clean.visitDays)
    }

    @Test
    fun sanitizeBookCampaignEnforcesValidBranchesAndRealForksOnly() {
        val dirty = BookCampaign(
            version = 1,
            books = mapOf(
                "cet6" to BookRouteSave(
                    path = listOf(0, 3, 1, 0, 2, 99),
                    forks = listOf(
                        listOf(0),          // depth 1 -> 4 choices (real fork)
                        listOf(0, 1, 0),    // depth 3 -> 1 choice (NOT a fork)
                        listOf(0, 2),       // depth 2 -> 2 choices (real fork)
                    ),
                    completed = listOf(listOf(0, 3, 1, 0, 2), listOf(0, 1)),
                ),
                "badbook" to BookRouteSave(path = listOf(0)),
            ),
        )
        val clean = StateRepository.sanitizeBookCampaign(dirty)
        assertEquals(2, clean.version)
        assertFalse(clean.books.containsKey("badbook"))
        val cet6 = clean.books["cet6"]!!
        assertEquals(listOf(0, 3, 1, 0, 2), cet6.path)
        assertEquals(listOf(listOf(0), listOf(0, 2)), cet6.forks)
        assertEquals(listOf(listOf(0, 3, 1, 0, 2)), cet6.completed)
    }

    @Test
    fun parseBackupStrictRejectsEmptyAndInvalidJson() {
        val badPayloads = listOf(
            "{}",
            """{"foo":"bar"}""",
            """{"v":1}""",
            """{"v":1,"words":{},"chat":{},"settings":{},"goals":[]}""",
            """{"v":2,"words":{},"chat":{"msgs":[]},"settings":{"quota":12},"goals":[]}""",
            """{"v":1,"words":[],"chat":{"msgs":[]},"settings":{"quota":12},"goals":[]}""",
            "not json at all",
        )
        for (raw in badPayloads) {
            val failed = runCatching { StateRepository.parseBackupStrict(raw) }.isFailure
            assertTrue("Expected failure for payload: $raw", failed)
        }

        val valid = """
            {
              "v": 1,
              "words": {"seam": {"box": 2, "due": 123456, "seen": 3, "wrong": 0}},
              "chat": {"day": "2026-12-13", "msgs": [], "idx": 0},
              "settings": {"quota": 12, "newCap": 8, "book": "cet6"},
              "goals": [],
              "campaign": {"version": 1, "choices": ["unseal", "ferry", "publish"]}
            }
        """.trimIndent()
        val existingCamp = BookCampaign(
            version = 2,
            books = mapOf("ielts" to BookRouteSave(path = listOf(0, 2))),
        )
        val (st, camp, warnings) = StateRepository.parseBackupStrict(valid, existingCamp)
        assertEquals(1, st.words.size)
        assertEquals(2, camp!!.version)
        assertEquals(listOf(0, 0, 0), camp.books["cet6"]!!.path)
        // 验证迁移 v1 六级剧情时不破坏已有其他词书剧情
        assertEquals(listOf(0, 2), camp.books["ielts"]!!.path)
        assertTrue(warnings.any { it.contains("v1") })
    }

    @Test
    fun sanitizeJournalMigratesLegacyAndroidRowsAndMatchesWebProtocol() {
        val mixed = listOf(
            // 旧版 Android: [word, ok, timestamp]
            listOf(JsonPrimitive("seam"), JsonPrimitive(1), JsonPrimitive(1_797_000_000_000L)),
            listOf(JsonPrimitive("seam"), JsonPrimitive(0), JsonPrimitive(1_797_000_010_000L)),
            // Web 协议: [word, attempts, correct]
            listOf(JsonPrimitive("anchor"), JsonPrimitive(3), JsonPrimitive(2)),
            // 非法条目（correct > attempts）
            listOf(JsonPrimitive("bad"), JsonPrimitive(1), JsonPrimitive(5)),
        )
        val clean = StateRepository.sanitizeJournal(mixed)
        assertEquals(2, clean.size)
        val seam = clean.first { it[0].content == "seam" }
        assertEquals(2, seam[1].intOrNull)
        assertEquals(1, seam[2].intOrNull)
        val anchor = clean.first { it[0].content == "anchor" }
        assertEquals(3, anchor[1].intOrNull)
        assertEquals(2, anchor[2].intOrNull)
    }

    @Test
    fun webPrefsRoundTripPreservesUnknownKeysAndMapsNativePrefs() {
        val existingWeb = JsonObject(mapOf("webOnlyFlag" to JsonPrimitive("keepMe")))
        val np = NativePrefs(
            readerFontSize = 20,
            readerLineScale = 1.8f,
            reviewStyle = "quiz",
            galArtStyle = "classic",
            galCastMode = "lena",
            galPinnedOutfit = "dress",
            galHideSprite = true,
            galAnimeCastMode = "auto",
            galAnimeHideSprite = false,
            galShowZh = false,
            arcadeBest = mapOf("blitz" to 320),
        )
        val merged = StateRepository.mergeNativePrefsIntoWebJson(existingWeb, np)
        assertEquals("keepMe", (merged["webOnlyFlag"] as JsonPrimitive).content)

        val restored = StateRepository.applyWebPrefsToNative(merged, NativePrefs(galAnimeCastMode = "lena", galAnimeHideSprite = true))
        assertEquals(20, restored.readerFontSize)
        assertEquals(1.8f, restored.readerLineScale, 0.01f)
        assertEquals("quiz", restored.reviewStyle)
        assertEquals("classic", restored.galArtStyle)
        assertEquals("lena", restored.galCastMode)
        assertEquals("dress", restored.galPinnedOutfit)
        assertTrue(restored.galHideSprite)
        assertEquals("auto", restored.galAnimeCastMode)
        assertFalse(restored.galAnimeHideSprite)
        assertFalse(restored.galShowZh)
        assertEquals(320, restored.arcadeBest["blitz"])
    }

    @Test
    fun debouncedSaveFlushesToDiskAndCapsCorruptBackupsAtTwo() {
        val dir = Files.createTempDirectory("lena-state-test").toFile()
        try {
            val repo = StateRepository(dir)
            val s1 = AppState(words = mapOf("anchor" to WordState(box = 1, due = 100L, seen = 1, wrong = 0)))
            val s2 = AppState(words = mapOf("anchor" to WordState(box = 2, due = 200L, seen = 2, wrong = 0)))
            repo.saveStateDebounced(s1, delayMs = 2_000L)
            repo.saveStateDebounced(s2, delayMs = 2_000L)
            repo.flushPendingWrites()

            val loaded = repo.loadState()
            assertEquals(2, loaded.words["anchor"]?.box)

            // 制造主档与 .bak 均缺失/损坏，连续 4 次读取后 corrupt_backups 目录内最多保留 2 份
            File(dir, "lena_state_v1.json.bak").delete()
            File(dir, "lena_state_v1.json").writeText("{corrupt-json", Charsets.UTF_8)
            repeat(4) {
                val res = repo.loadStateResult()
                assertTrue(res is LoadResult.Corrupted)
            }
            val corruptDir = File(dir, "corrupt_backups")
            val copies = corruptDir.listFiles { f -> f.isFile && f.name.endsWith(".corrupt") }?.toList().orEmpty()
            assertTrue("Expected at most 2 corrupt copies, found ${copies.size}", copies.size in 1..2)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun importedArticleContentHashIsDeterministicAndWhitespaceNormalized() {
        val h1 = importedArticleContentHash("  Hello ", listOf("Line one.", "Line two.  "))
        val h2 = importedArticleContentHash("Hello", listOf("Line one.", "Line two."))
        val h3 = importedArticleContentHash("Hello", listOf("Line one.", "Different."))
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun sanitizeAppStatePreserves5000LogEntriesAndCapsVisitDaysAt400() {
        val rows = (1..520).map { idx ->
            kotlinx.serialization.json.JsonArray(
                listOf(
                    JsonPrimitive("word$idx"),
                    JsonPrimitive(1_700_000_000_000L + idx),
                    JsonPrimitive(idx % 4),
                    JsonPrimitive(1.5),
                ),
            )
        } + listOf(
            kotlinx.serialization.json.JsonObject(mapOf("bad" to JsonPrimitive(true))),
            kotlinx.serialization.json.JsonArray(listOf(JsonPrimitive(123), JsonPrimitive(1L), JsonPrimitive(2), JsonPrimitive(1.0))),
        )
        val days = (0 until 450).map { offset ->
            java.time.LocalDate.of(2025, 1, 1).plusDays(offset.toLong()).toString()
        }
        val (clean, _) = StateRepository.sanitizeAppState(AppState(log = rows, visitDays = days))
        assertEquals(520, clean.log.size)
        assertEquals(400, clean.visitDays.size)
    }

    @Test
    fun saveStateCancelsPendingDebouncedWrite() {
        val dir = Files.createTempDirectory("lena-debounce-cancel-test").toFile()
        try {
            val repo = StateRepository(dir)
            val stale = AppState(words = mapOf("anchor" to WordState(box = 1, due = 100L, seen = 1, wrong = 0)))
            val fresh = AppState(words = mapOf("anchor" to WordState(box = 4, due = 400L, seen = 4, wrong = 0)))
            repo.saveStateDebounced(stale, delayMs = 60L)
            repo.saveState(fresh)
            Thread.sleep(150L)
            repo.flushPendingWrites()
            assertEquals(4, repo.loadState().words["anchor"]?.box)
        } finally {
            dir.deleteRecursively()
        }
    }
}
