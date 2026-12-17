package com.lena.study

import com.lena.study.core.GameEngine
import com.lena.study.core.LookupEntry
import com.lena.study.core.OnlineNovelRepository
import com.lena.study.core.OnlineNovelSource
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

        // 句首挖空时 4 个选项必须同步首字母大写，杜绝泄题
        val resWord = Word(id = "result", w = "result", zh = "结果")
        val qCap = GameEngine.buildAgentQuestion(
            word = resWord,
            pool = listOf(resWord) + pool,
            sentences = mapOf("result" to listOf(listOf("As a result, we stayed home for two days.", "结果我们在家待了两天。"))),
            details = details + ("result" to WordDetail(p = listOf(listOf("as a result", "结果")))),
        )
        assertNotNull(qCap)
        assertEquals("As a result", qCap!!.answer)
        assertTrue(qCap.options.all { it.firstOrNull()?.isUpperCase() == true })

        // 禁止把 "As a result of ..." 半截切出 "As a result"
        val qHalf = GameEngine.buildAgentQuestion(
            word = resWord,
            pool = listOf(resWord) + pool,
            sentences = mapOf("result" to listOf(listOf("As a result of the rain, we stayed home.", "由于下雨我们待在家里。"))),
            details = details + ("result" to WordDetail(p = listOf(listOf("as a result", "结果")))),
        )
        assertNotNull(qHalf)
        assertEquals("phrase", qHalf!!.kind)

        // 禁止中文线索直接泄露英文答案（含单引号包裹形式 'lorry'）
        val lorryWord = Word(id = "lorry", w = "lorry", zh = "卡车")
        assertNull(
            GameEngine.buildAgentQuestion(
                word = lorryWord,
                pool = listOf(lorryWord) + pool,
                sentences = mapOf("lorry" to listOf(listOf("In Britain a truck is referred to as a lorry.", "英国人把货车叫作 'lorry'。"))),
                details = emptyMap(),
            ),
        )
        assertTrue(GameEngine.clueLeaksAnswer("英式英语的 ‘get the sack’ 表示解雇。", "get the sack"))

        // 普通句首名词 + is 不应误判为人名；句首 White House 应被内部大写规则拦截
        val repWord = Word(id = "repetition", w = "repetition", zh = "重复")
        val qRep = GameEngine.buildAgentQuestion(
            word = repWord,
            pool = listOf(repWord) + pool,
            sentences = mapOf("repetition" to listOf(listOf("Repetition is the mother of memory.", "重复是记忆之母。"))),
            details = emptyMap(),
        )
        assertNotNull(qRep)
        assertEquals("sentence", qRep!!.kind)
        assertTrue(GameEngine.isLikelyProperNameMatch("White House officials announced it.", 0, "White House", "white house"))

        // 拦截跨词性误切与脏短语
        val factorWord = Word(id = "factor", w = "factor", zh = "因素")
        val qFactor = GameEngine.buildAgentQuestion(
            word = factorWord,
            pool = listOf(factorWord) + pool,
            sentences = mapOf("factor" to listOf(listOf("Honesty was the most important factor in his success.", "诚实是他成功最重要的因素。"))),
            details = details + ("factor" to WordDetail(p = listOf(listOf("factor in", "把…计算在内")))),
        )
        assertNotNull(qFactor)
        assertEquals("phrase", qFactor!!.kind)
        assertFalse(GameEngine.isValidAgentPhrase("he is", "他是"))
        assertFalse(GameEngine.isValidAgentPhrase("attach oneself to", "依附，参与"))
    }

    @Test
    fun onlineNovelParsersExtractCleanTextSplitChaptersAndMatchBilingualCatalog() {
        val (zhHits, enQuery) = OnlineNovelRepository.matchLocalBilingualBooks("傲慢与偏见", OnlineNovelSource.GUTENBERG)
        assertTrue(zhHits.isNotEmpty())
        assertEquals("Pride and Prejudice", zhHits[0].title)
        assertEquals("傲慢与偏见", zhHits[0].titleZh)
        assertEquals("Pride and Prejudice", enQuery)

        // 作者检索不能被改写为单本书名
        val (_, agathaQuery) = OnlineNovelRepository.matchLocalBilingualBooks("阿加莎", OnlineNovelSource.GUTENBERG)
        assertEquals("Agatha Christie", agathaQuery)

        // 多级自然排序 + 裸罗马数字 /IX
        val sortedPaths = listOf(
            "Book/Volume 2/Chapter 1",
            "Book/Volume 1/Chapter 10",
            "Book/Volume 1/Chapter 2",
            "Book/Volume 1/IX",
        ).sortedWith { a, b -> OnlineNovelRepository.compareChapterPaths(a, b, "Book") }
        assertEquals(
            listOf(
                "Book/Volume 1/Chapter 2",
                "Book/Volume 1/IX",
                "Book/Volume 1/Chapter 10",
                "Book/Volume 2/Chapter 1",
            ),
            sortedPaths,
        )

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

            CHAPTER I

            "Yes."

            To Sherlock Holmes she is always the woman. I have seldom heard him mention her under any other name.

            CHAPTER II

            One night—it was on the twentieth of March, 1888—I was returning from a journey to a patient in the city across London.

            *** END OF THE PROJECT GUTENBERG EBOOK DEMO ***
            Footer license
        """.trimIndent()
        val gutParas = OnlineNovelRepository.extractGutenbergParagraphs(gutRaw)
        assertTrue(gutParas.any { it == "\"Yes.\"" })
        assertTrue(gutParas.any { it.contains("Sherlock Holmes") })

        // 保留短对白与单段短章
        val chapters = OnlineNovelRepository.splitGutenbergChapters(gutRaw)
        assertEquals(2, chapters.size)
        assertEquals("CHAPTER I", chapters[0].title)
        assertEquals("CHAPTER II", chapters[1].title)
        assertEquals(2, chapters[0].paragraphs?.size)
        assertEquals(1, chapters[1].paragraphs?.size)

        // 65 章书籍不静默丢弃第 61–65 章，且截断标志准确透出
        val manyChaptersRaw = buildString {
            append("*** START OF THE PROJECT GUTENBERG EBOOK LONG ***\n\n")
            for (i in 1..65) {
                append("CHAPTER $i\n\n")
                append("This is a complete literary paragraph for chapter $i with enough detail to be preserved cleanly.\n\n")
            }
            append("*** END OF THE PROJECT GUTENBERG EBOOK LONG ***\n")
        }
        val manyDir = OnlineNovelRepository.splitGutenbergDirectory(manyChaptersRaw, sourceTruncated = false)
        assertEquals(65, manyDir.chapters.size)
        assertFalse(manyDir.truncated)
        val truncDir = OnlineNovelRepository.splitGutenbergDirectory(manyChaptersRaw, sourceTruncated = true)
        assertTrue(truncDir.truncated)
        assertEquals(64, truncDir.chapters.size)

        // 超长单段（> 3600 字符）按句边界无损拆分，尾部不丢失
        val longSentence = "Sherlock Holmes examined the lantern carefully beside the river harbor. "
        val longPara = longSentence.repeat(60) + "FINAL_SENTENCE_PRESERVED."
        val longParas = OnlineNovelRepository.extractGutenbergParagraphs("*** START OF THE PROJECT GUTENBERG EBOOK T ***\n\n$longPara\n\n*** END OF THE PROJECT GUTENBERG EBOOK T ***")
        assertTrue(longParas.size >= 2)
        assertTrue(longParas.last().endsWith("FINAL_SENTENCE_PRESERVED."))

        val tr = OnlineNovelRepository.parseNumberedTranslationBatch("[[[0]]] 第一段。\n\n[[[1]]] 第二段。", 2)
        assertEquals(listOf("第一段。", "第二段。"), tr)

        // J-12: 超长段（> 1500 字符）按句无损切分供 BYOK 分批翻译，不丢尾句
        val byokLong = "Sherlock Holmes examined the lantern carefully beside the river harbor. ".repeat(30) + "FINAL_TAIL_MARKER."
        val chunks = OnlineNovelRepository.splitParagraphForTranslation(byokLong, 1500)
        assertTrue(chunks.size >= 2)
        assertTrue(chunks.all { it.length <= 1500 })
        assertTrue(chunks.last().endsWith("FINAL_TAIL_MARKER."))
    }

    @Test
    fun dailyWordleSeedMatchesWebMakeRngExactly() {
        assertEquals(0.015009215334430337, GameEngine.webSeededUnitFloat("daily-wordle:cet6:2026-12-17"), 1e-12)
        assertEquals(0.3179841232486069, GameEngine.webSeededUnitFloat("2026-12-17:wordle"), 1e-12)
        assertEquals(0.6370118414051831, GameEngine.webSeededUnitFloat("2026-01-01:wordle"), 1e-12)
        assertEquals(0.8091995809227228, GameEngine.webSeededUnitFloat("2026-06-15:wordle"), 1e-12)
    }
}
