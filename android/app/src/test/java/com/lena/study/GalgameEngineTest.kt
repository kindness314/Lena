package com.lena.study

import com.lena.study.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalgameEngineTest {
    @Test
    fun buildsSceneAndSplitsAlignedBeatsWithoutDroppingText() {
        val stubStory = BookStory(
            title = listOf("Salt Line", "盐线以北"),
            opening = StoryChapter(
                title = listOf("Ch 1", "第一章"),
                text = listOf(
                    listOf("Rain fell on the pier. Lena opened the notebook.", "雨落在码头上。Lena 翻开了笔记本。"),
                    listOf("Five lines used to run here.", "这里曾有五条线路。"),
                ),
            ),
            openingChoice = StoryChoice(listOf("Go", "出发"), listOf("Next", "下一章")),
            expansion = listOf(
                listOf(listOf("An anchor rested by the gate.", "一只锚搁在门边。")),
            ),
        )
        val scene = GalgameEngine.bookScene(stubStory, emptyList())
        assertEquals(3, scene.text.size)
        val beats = GalgameEngine.buildBeats(scene, 4)
        assertTrue(beats.size >= 3)
        val allEn = beats.joinToString(" ") { it.en }
        assertTrue(allEn.contains("Rain fell on the pier."))
        assertTrue(allEn.contains("Lena opened the notebook."))
        assertTrue(allEn.contains("Five lines used to run here."))
        assertTrue(allEn.contains("anchor"))

        val anchorBeat = beats.first { it.en.contains("anchor") }
        assertNull("Article 'An' must not be misidentified as character 'An'", anchorBeat.speakerName)
        assertEquals("旁白", anchorBeat.speaker)
    }

    @Test
    fun speakerExtractionDistinguishesArticleAnFromCharacters() {
        assertNull(GalgameEngine.extractSpeakerName("An investigation revealed the missing ledger.", "一项调查揭露了遗失的账簿。"))
        assertEquals("An Qing", GalgameEngine.extractSpeakerName("An Qing checked the harbor timetable.", "安晴核对了港口时刻表。"))
        assertEquals("An", GalgameEngine.extractSpeakerName("\"Stay inside,\" An whispered softly.", "“待在屋里，”安轻声说道。"))
        assertEquals("Wen Lu", GalgameEngine.extractSpeakerName("Wen Lu closed the ledger.", "温路合上了账本。"))
        assertEquals("母亲", GalgameEngine.extractSpeakerName("Your mother left a warm thermos.", "母亲留下一只温热的保温杯。"))
    }

    @Test
    fun galeChurchAlignHandlesAbbreviationsAndUnequalSentenceCounts() {
        val en = "Mr. Chen stood near the gate. Rain poured down steadily. Nobody spoke a word for three minutes."
        val zh = "陈先生站在门边，雨下个不停。整整三分钟没人说一句话。"
        val enSents = GalgameEngine.splitEnSentences(en)
        assertEquals(3, enSents.size)
        assertTrue(enSents.first().startsWith("Mr. Chen"))

        val aligned = GalgameEngine.alignSentences(enSents, GalgameEngine.splitZhSentences(zh))
        assertEquals(2, aligned.size)
        assertEquals(en, aligned.joinToString(" ") { it.first })
        assertEquals(zh, aligned.joinToString("") { it.second })
    }

    @Test
    fun journalScoreNormalizesCaseAndHyphens() {
        assertNull(GalgameEngine.journalScore("seam", "   "))
        assertEquals(true, GalgameEngine.journalScore("well-known", "Well Known"))
        assertEquals(false, GalgameEngine.journalScore("seam", "seem"))
    }

    @Test
    fun extractContextSentenceFindsMatchingSentence() {
        val para = "Dr. Lin opened the archive. The narrow seam along the window leaked freezing rain. Everyone stepped back."
        val hit = WordDetailsHelper.extractContextSentence(para, "seam")
        assertEquals("The narrow seam along the window leaked freezing rain.", hit)
        assertFalse(hit.orEmpty().contains("Everyone"))
    }

    @Test
    fun storyCgCatalogMergesDownloadedManifestAndEvaluatesQuests() {
        val baseCgs = StoryCgCatalog.cgsForBook("cet6", null)
        assertEquals(10, baseCgs.size)
        val ch1Beat0 = StoryCgCatalog.matchCgForBeat("cet6", emptyList(), 0, null)
        assertEquals("cg_cet6_01_station_rain", ch1Beat0?.id)
        val ch1Beat5 = StoryCgCatalog.matchCgForBeat("cet6", emptyList(), 5, null)
        assertEquals("cg_cet6_02_tide_paper", ch1Beat5?.id)
        // 精致二次元独立模式下，越过关键节点后继续在二次元 CG / 角色特典池内轮换，绝不回落 null/漫画立绘
        val ch1Beat12 = StoryCgCatalog.matchCgForBeat("cet6", emptyList(), 12, null)
        assertTrue(ch1Beat12 != null)
        val ch1Beat22 = StoryCgCatalog.matchCgForBeat("cet6", emptyList(), 22, null)
        assertTrue(ch1Beat22 != null && ch1Beat22.id != ch1Beat12?.id)
        // 全六级共享六级二次元 CG 池；未装图包的词书返回 null
        assertEquals("cg_cet6_01_station_rain", StoryCgCatalog.matchCgForBeat("cet6_full", emptyList(), 0, null)?.id)
        assertNull(StoryCgCatalog.matchCgForBeat("zk", emptyList(), 0, null))

        // 模拟下载 100+ CG 扩展图包后的动态合并
        val manifest = StoryPackManifest(
            book = "cet6",
            version = 1,
            cgs = (1..100).map { i ->
                StoryCgManifestItem(
                    id = "cg_cet6_pack_$i",
                    chapterIdx = i % 6,
                    missionIdx = -1,
                    beatHint = i,
                    titleZh = "扩展CG $i",
                    filePath = "cg/pack_$i.webp",
                )
            },
        )
        val merged = StoryCgCatalog.cgsForBook("cet6", manifest)
        assertEquals(110, merged.size)

        val quests = StoryCgCatalog.evaluateBookQuests(
            book = "cet6",
            routeSave = BookRouteSave(path = listOf(0, 1, 0), completed = listOf(listOf(0, 1, 0, 0, 2))),
            journalEntries = emptyList(),
            unlockedCgs = setOf("cg_cet6_01_station_rain"),
            allBookCgs = baseCgs,
        )
        assertTrue(quests.any { it.id == "cet6:q_cg_first" && it.done })
        assertTrue(quests.any { it.id == "cet6:q_route1" && it.done })

        // 语义驱动规划器：未选支线时严禁泄露他线专属 CG；进入对应支线后精准切换对应二次元画面
        val semanticBeats = listOf(
            GalBeat(0, "旁白", null, "The first freezing rain of December hit Nanbu Station.", "十二月的冻雨落进南埠站。", "salt-station-rain.webp", "雨夜车站", "sad"),
            GalBeat(1, "旁白", null, "Rain dripped along the loose seam of the roof.", "雨水顺着松开的接缝滴落。", "salt-station-rain.webp", "雨夜车站", "sad"),
            GalBeat(2, "旁白", null, "Dr. Luo handed a clean cup beside the oxygen cylinder in the clinic ward.", "罗医生在诊所留观室递来干净茶杯。", "clinic.webp", "医务室", "neutral"),
            GalBeat(3, "旁白", null, "At the council hearing, she turned the cadastral map to the hall.", "听证会场长桌前，她把地籍图转向观众。", "microphone-room.webp", "听证会", "angry"),
        )
        val ch1Plan = StoryCgCatalog.planAnimeArtForChapter("cet6", emptyList(), semanticBeats, null)
        assertEquals(4, ch1Plan.size)
        assertEquals("cg_cet6_01_station_rain", ch1Plan[0]?.id)
        assertFalse(ch1Plan.any { it?.id == "cg_cet6_07_clinic_cup" }) // 第 1 章未选支线，不剧透第 3 章诊所支线 CG
        assertEquals("cg_cet6_05_cadastral_hearing", ch1Plan[3]?.id)

        val ch3ClinicBranchPlan = StoryCgCatalog.planAnimeArtForChapter("cet6", listOf(0, 3), semanticBeats, null)
        assertEquals("cg_cet6_07_clinic_cup", ch3ClinicBranchPlan[2]?.id)

        // 永久解锁资格隔离：第 1 章内语义借用他章 CG 不会提前解锁他章或结局 CG
        val ch3Clinic = baseCgs.first { it.id == "cg_cet6_07_clinic_cup" }
        val ch6Ending = baseCgs.first { it.id == "cg_cet6_06_salt_dawn_ending" }
        assertFalse(StoryCgCatalog.canUnlockCgOnBeat(ch3Clinic, emptyList()))
        assertTrue(StoryCgCatalog.canUnlockCgOnBeat(ch3Clinic, listOf(0, 3)))
        assertFalse(StoryCgCatalog.canUnlockCgOnBeat(ch6Ending, emptyList()))
        assertTrue(StoryCgCatalog.canUnlockCgOnBeat(ch6Ending, listOf(0, 0, 0, 0, 0)))

        // 剧透隔离：非结局章即使出现 dawn/sea wall 也不展示结局 CG
        val spoilerBeats = listOf(
            GalBeat(0, "旁白", null, "Dawn sunlight over the salt pond sea wall horizon.", "盐池海堤破晓霞光。", "salt-coast-dusk.webp", "海堤", "smile"),
        )
        val ch1SpoilerPlan = StoryCgCatalog.planAnimeArtForChapter("cet6", emptyList(), spoilerBeats, null)
        assertFalse(ch1SpoilerPlan.any { it?.id == "cg_cet6_06_salt_dawn_ending" })
    }
}
