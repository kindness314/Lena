package com.lena.study.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArticleShelfFilterTest {
    private val sample = listOf(
        ArticleSummary(
            id = "m1",
            title = "Little Fuzzy · Chapter I",
            author = "H. Beam Piper",
            category = "科幻",
            era = "现代",
            level = "轻松",
            wordCount = 480,
            keyWords = listOf("colony", "survey", "mineral"),
            hasTranslation = false,
        ),
        ArticleSummary(
            id = "m2",
            title = "The Murder of Roger Ackroyd · Chapter I",
            author = "Agatha Christie",
            category = "侦探",
            era = "现代",
            level = "适中",
            wordCount = 640,
            keyWords = listOf("alibi", "witness", "motive", "suspect"),
            hasTranslation = true,
        ),
        ArticleSummary(
            id = "c1",
            title = "Pride and Prejudice",
            author = "Jane Austen",
            category = "文学",
            era = "经典",
            level = "挑战",
            wordCount = 860,
            keyWords = listOf("estate", "prejudice"),
            hasTranslation = true,
        ),
    )

    @Test
    fun filtersByEraLengthLevelTranslationAndStatus() {
        val positions = mapOf(
            "m2" to ReaderPos(paraIndex = 2, completed = false),
            "c1" to ReaderPos(paraIndex = 8, completed = true),
        )

        val modernOnly = ArticleShelfFilter.filterAndSort(
            sample,
            ShelfFilterCriteria(era = ShelfEraFilter.MODERN),
            positions,
            emptyMap(),
            emptySet(),
            emptyMap(),
        )
        assertEquals(listOf("m2", "m1"), modernOnly.map { it.id }) // 阅读中优先

        val shortEasy = ArticleShelfFilter.filterAndSort(
            sample,
            ShelfFilterCriteria(length = ShelfLengthFilter.SHORT, level = "轻松"),
            positions,
            emptyMap(),
            emptySet(),
            emptyMap(),
        )
        assertEquals(listOf("m1"), shortEasy.map { it.id })

        val translatedCompleted = ArticleShelfFilter.filterAndSort(
            sample,
            ShelfFilterCriteria(onlyTranslated = true, status = ShelfReadStatusFilter.COMPLETED),
            positions,
            emptyMap(),
            emptySet(),
            emptyMap(),
        )
        assertEquals(listOf("c1"), translatedCompleted.map { it.id })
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
        val res = ArticleShelfFilter.filterAndSort(
            sample,
            ShelfFilterCriteria(sortMode = ShelfSortMode.FIT),
            emptyMap(),
            emptyMap(),
            targets,
            wordsState,
            nowMs = now,
        )
        // m1 has 3 unmastered targets; m2 has only 1 ("suspect"); c1 has 0
        assertEquals(listOf("m1", "m2", "c1"), res.map { it.id })
        assertTrue(ShelfFilterCriteria(era = ShelfEraFilter.MODERN, onlyTranslated = true).activeFilterCount == 2)
    }
}
