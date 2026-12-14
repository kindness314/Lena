package com.lena.study.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleShelfFilterTest {
    private val sample = listOf(
        ArticleSummary(
            id = "18137-1",
            title = "Little Fuzzy · Chapter I",
            bookKey = "pg18137",
            bookTitle = "Little Fuzzy",
            bookTitleZh = "毛茸茸的小家伙",
            author = "H. Beam Piper",
            url = "https://www.gutenberg.org/ebooks/18137",
            category = "科幻",
            era = "现代",
            level = "轻松",
            wordCount = 480,
            keyWords = listOf("colony", "survey", "mineral"),
            hasTranslation = false,
        ),
        ArticleSummary(
            id = "18137-2",
            title = "Little Fuzzy · Chapter II",
            bookKey = "pg18137",
            bookTitle = "Little Fuzzy",
            bookTitleZh = "毛茸茸的小家伙",
            author = "H. Beam Piper",
            url = "https://www.gutenberg.org/ebooks/18137",
            category = "科幻",
            era = "现代",
            level = "轻松",
            wordCount = 520,
            keyWords = listOf("colony"),
            hasTranslation = false,
        ),
        ArticleSummary(
            id = "69087-1",
            title = "The murder of Roger Ackroyd · Chapter I",
            bookKey = "pg69087",
            bookTitle = "The murder of Roger Ackroyd",
            bookTitleZh = "罗杰疑案",
            author = "Agatha Christie",
            url = "https://www.gutenberg.org/ebooks/69087",
            category = "侦探",
            era = "现代",
            level = "适中",
            wordCount = 640,
            keyWords = listOf("alibi", "witness", "motive", "suspect"),
            hasTranslation = true,
        ),
        ArticleSummary(
            id = "1342",
            title = "Pride and Prejudice",
            bookKey = "pg1342",
            bookTitle = "Pride and Prejudice",
            bookTitleZh = "傲慢与偏见",
            author = "Jane Austen",
            url = "https://www.gutenberg.org/ebooks/1342",
            category = "文学",
            era = "经典",
            level = "挑战",
            wordCount = 860,
            keyWords = listOf("estate", "prejudice"),
            hasTranslation = true,
        ),
    )

    @Test
    fun filtersByEraLengthLevelTranslationChineseTitleAndStatus() {
        val positions = mapOf(
            "69087-1" to ReaderPos(paraIndex = 2, completed = false),
            "1342" to ReaderPos(paraIndex = 8, completed = true),
        )

        val modernOnly = ArticleShelfFilter.filterAndSort(
            sample,
            ShelfFilterCriteria(era = ShelfEraFilter.MODERN),
            positions,
            emptyMap(),
            emptySet(),
            emptyMap(),
        )
        assertEquals(listOf("69087-1", "18137-1", "18137-2"), modernOnly.map { it.id })

        val zhHit = ArticleShelfFilter.filterAndSort(
            sample,
            ShelfFilterCriteria(query = "罗杰疑案"),
            positions,
            emptyMap(),
            emptySet(),
            emptyMap(),
        )
        assertEquals(listOf("69087-1"), zhHit.map { it.id })

        val translatedCompleted = ArticleShelfFilter.filterAndSort(
            sample,
            ShelfFilterCriteria(onlyTranslated = true, status = ShelfReadStatusFilter.COMPLETED),
            positions,
            emptyMap(),
            emptySet(),
            emptyMap(),
        )
        assertEquals(listOf("1342"), translatedCompleted.map { it.id })
    }

    @Test
    fun groupsChaptersIntoBooksAndPicksNextChapter() {
        val positions = mapOf(
            "18137-1" to ReaderPos(paraIndex = 5, completed = true),
            "69087-1" to ReaderPos(paraIndex = 2, completed = false),
        )
        val books = ArticleShelfFilter.groupIntoBooks(
            sample,
            ShelfFilterCriteria(),
            positions,
            emptyMap(),
            emptySet(),
            emptyMap(),
        )
        assertEquals(3, books.size)
        val fuzzy = books.first { it.bookKey == "pg18137" }
        assertEquals("毛茸茸的小家伙", fuzzy.displayTitleZh)
        assertEquals(2, fuzzy.chapters.size)
        assertEquals(1, fuzzy.completedCount)
        // Chapter 1 completed -> nextChapterId points to Chapter 2
        assertEquals("18137-2", fuzzy.nextChapterId)
        assertEquals("Chapter I", ArticleShelfFilter.chapterShortLabel(fuzzy.chapters[0], 0))
    }

    @Test
    fun sortsByFitScoreExcludingMasteredWords() {
        val targets = setOf("colony", "survey", "mineral", "alibi", "witness", "motive", "suspect")
        val now = 1_800_000_000_000L
        val wordsState = mapOf(
            "alibi" to WordState(box = 5, due = now + 86_400_000L, seen = 10),
            "witness" to WordState(box = 5, due = now + 86_400_000L, seen = 10),
            "motive" to WordState(box = 5, due = now + 86_400_000L, seen = 10),
        )
        val books = ArticleShelfFilter.groupIntoBooks(
            sample,
            ShelfFilterCriteria(sortMode = ShelfSortMode.FIT),
            emptyMap(),
            emptyMap(),
            targets,
            wordsState,
            nowMs = now,
        )
        assertEquals(listOf("pg18137", "pg69087", "pg1342"), books.map { it.bookKey })
        assertTrue(ShelfFilterCriteria(era = ShelfEraFilter.MODERN, onlyTranslated = true).activeFilterCount == 2)
    }
}
