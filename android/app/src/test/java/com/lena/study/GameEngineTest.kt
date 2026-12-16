package com.lena.study

import com.lena.study.core.GameEngine
import com.lena.study.core.LookupEntry
import com.lena.study.core.OnlineNovelRepository
import com.lena.study.core.Word
import com.lena.study.core.WordDetail
import com.lena.study.core.WordleMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameEngineTest {
    @Test
    fun evaluatesDuplicateLettersInWordleAccurately() {
        assertEquals(
            listOf(WordleMark.CORRECT, WordleMark.PRESENT, WordleMark.ABSENT, WordleMark.ABSENT, WordleMark.CORRECT),
            GameEngine.evaluateWordleGuess("allee", "apple"),
        )
    }

    @Test
    fun validatesDictionaryGuessesAndScramblesLetters() {
        val pool = listOf(Word(id = "scale", w = "scale", zh = "刻度"))
        val lookup = mapOf("harbor" to LookupEntry(zh = "港口"))
        val forms = mapOf("scaled" to "scale")
        assertTrue(GameEngine.isValidEnglishGuess("harbor", "scale", lookup, forms, pool))
        assertTrue(GameEngine.isValidEnglishGuess("scaled", "scale", lookup, forms, pool))
        assertFalse(GameEngine.isValidEnglishGuess("qqqqq", "scale", lookup, forms, pool))

        val scrambled = GameEngine.scrambleWord("lantern")
        assertEquals("aelnnrt", scrambled.sorted().joinToString(""))
        assertNotEquals("lantern", scrambled.joinToString(""))
    }

    @Test
    fun phraseAgentBlanksWholePhrasesAndNeverBlanksProperNames() {
        val pool = listOf(
            Word(id = "charge", w = "charge", zh = "负责"),
            Word(id = "scale", w = "scale", zh = "规模"),
            Word(id = "anchor", w = "anchor", zh = "锚"),
            Word(id = "harbor", w = "harbor", zh = "港湾"),
        )
        val details = mapOf(
            "charge" to WordDetail(p = listOf(listOf("take charge of", "掌管，负责"))),
            "scale" to WordDetail(p = listOf(listOf("scale back", "按比例缩减"))),
            "anchor" to WordDetail(p = listOf(listOf("drop anchor", "抛锚"))),
            "harbor" to WordDetail(p = listOf(listOf("in the harbor", "在港湾里"))),
        )
        val qSent = GameEngine.buildAgentQuestion(
            word = pool[0],
            pool = pool,
            sentences = mapOf("charge" to listOf(listOf("She will take charge of the project.", "她将负责这个项目。"))),
            details = details,
        )
        assertNotNull(qSent)
        assertEquals("phrase-sentence", qSent!!.kind)
        assertEquals("take charge of", qSent.answer)
        assertEquals(4, qSent.options.distinct().size)

        val markWord = Word(id = "mark", w = "mark", zh = "标记")
        val blocked = GameEngine.buildAgentQuestion(
            word = markWord,
            pool = listOf(markWord) + pool,
            sentences = mapOf("mark" to listOf(listOf("I asked Mark to help me.", "我请马克帮我。"))),
            details = emptyMap(),
        )
        assertNull(blocked)
    }

    @Test
    fun onlineNovelParsersExtractCleanTextAndNumberedTranslations() {
        val opds = """
            <feed><entry><id>https://www.gutenberg.org/ebooks/1661.opds</id><title>The Adventures of Sherlock Holmes</title><author><name>Arthur Conan Doyle</name></author></entry></feed>
        """.trimIndent()
        val hits = OnlineNovelRepository.parseGutenbergOpds(opds)
        assertEquals(1, hits.size)
        assertEquals("1661", hits[0].id)
        assertEquals("Arthur Conan Doyle", hits[0].author)

        val gutRaw = """
            Header boilerplate
            *** START OF THE PROJECT GUTENBERG EBOOK DEMO ***

            To Sherlock Holmes she is always the woman. I have seldom heard him mention her under any other name.

            *** END OF THE PROJECT GUTENBERG EBOOK DEMO ***
            Footer license
        """.trimIndent()
        val gutParas = OnlineNovelRepository.extractGutenbergParagraphs(gutRaw)
        assertEquals(1, gutParas.size)
        assertTrue(gutParas[0].contains("Sherlock Holmes"))

        val tr = OnlineNovelRepository.parseNumberedTranslationBatch("[[[0]]] 第一段。\n\n[[[1]]] 第二段。", 2)
        assertEquals(listOf("第一段。", "第二段。"), tr)
    }
}
