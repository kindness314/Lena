package com.lena.study

import com.lena.study.core.GameEngine
import com.lena.study.core.LookupEntry
import com.lena.study.core.Word
import com.lena.study.core.WordleMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
}
