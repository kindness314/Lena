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
}
