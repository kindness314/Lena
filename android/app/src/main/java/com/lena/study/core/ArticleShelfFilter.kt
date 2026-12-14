package com.lena.study.core

enum class ShelfEraFilter(val label: String) {
    ALL("全部时代"),
    MODERN("现代故事"),
    CLASSIC("经典名著"),
}

enum class ShelfLengthFilter(val label: String) {
    ALL("全部篇幅"),
    SHORT("短篇 <550词"),
    MEDIUM("中篇 550-750词"),
    LONG("长篇 >750词"),
}

enum class ShelfReadStatusFilter(val label: String) {
    ALL("全部状态"),
    UNREAD("未读"),
    READING("阅读中"),
    COMPLETED("已读完"),
}

enum class ShelfSortMode(val label: String) {
    MODERN_FIRST("现代优先"),
    FIT("最适合我"),
    READING_FIRST("在读优先"),
    LEVEL_ASC("从易到难"),
    LENGTH_ASC("从短到长"),
}

data class ShelfFilterCriteria(
    val query: String = "",
    val era: ShelfEraFilter = ShelfEraFilter.ALL,
    val category: String = "全部",
    val level: String = "全部",
    val length: ShelfLengthFilter = ShelfLengthFilter.ALL,
    val status: ShelfReadStatusFilter = ShelfReadStatusFilter.ALL,
    val onlyTranslated: Boolean = false,
    val sortMode: ShelfSortMode = ShelfSortMode.MODERN_FIRST,
) {
    val activeFilterCount: Int
        get() {
            var n = 0
            if (era != ShelfEraFilter.ALL) n++
            if (category != "全部") n++
            if (level != "全部") n++
            if (length != ShelfLengthFilter.ALL) n++
            if (status != ShelfReadStatusFilter.ALL) n++
            if (onlyTranslated) n++
            if (sortMode != ShelfSortMode.MODERN_FIRST) n++
            return n
        }

    val hasAnyFilter: Boolean
        get() = query.isNotBlank() || activeFilterCount > 0
}

object ArticleShelfFilter {
    private val LEVEL_RANK = mapOf("轻松" to 0, "适中" to 1, "挑战" to 2)

    fun readStatusOf(
        id: String,
        positions: Map<String, ReaderPos>,
        reads: Map<String, Int>,
    ): ShelfReadStatusFilter {
        val rp = positions[id]
        return when {
            rp?.completed == true -> ShelfReadStatusFilter.COMPLETED
            rp != null || reads.containsKey(id) -> ShelfReadStatusFilter.READING
            else -> ShelfReadStatusFilter.UNREAD
        }
    }

    fun filterAndSort(
        articles: List<ArticleSummary>,
        criteria: ShelfFilterCriteria,
        positions: Map<String, ReaderPos>,
        reads: Map<String, Int>,
        targets: Set<String>,
        wordsState: Map<String, WordState>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<ArticleSummary> {
        val q = criteria.query.trim().lowercase()
        val matched = articles.filter { item ->
            val eraOk = when (criteria.era) {
                ShelfEraFilter.ALL -> true
                ShelfEraFilter.MODERN -> item.era == "现代"
                ShelfEraFilter.CLASSIC -> item.era != "现代"
            }
            if (!eraOk) return@filter false
            if (criteria.category != "全部" && item.category != criteria.category) return@filter false
            if (criteria.level != "全部" && item.level != criteria.level) return@filter false
            val lenOk = when (criteria.length) {
                ShelfLengthFilter.ALL -> true
                ShelfLengthFilter.SHORT -> item.wordCount < 550
                ShelfLengthFilter.MEDIUM -> item.wordCount in 550..750
                ShelfLengthFilter.LONG -> item.wordCount > 750
            }
            if (!lenOk) return@filter false
            if (criteria.onlyTranslated && !item.hasTranslation) return@filter false
            if (criteria.status != ShelfReadStatusFilter.ALL) {
                val st = readStatusOf(item.id, positions, reads)
                if (st != criteria.status) return@filter false
            }
            if (q.isNotEmpty()) {
                val hit = item.title.lowercase().contains(q) ||
                    item.author.lowercase().contains(q) ||
                    item.category.lowercase().contains(q) ||
                    item.era.lowercase().contains(q) ||
                    item.level.lowercase().contains(q)
                if (!hit) return@filter false
            }
            true
        }

        return when (criteria.sortMode) {
            ShelfSortMode.MODERN_FIRST -> matched.sortedWith(
                compareBy<ArticleSummary>(
                    { statusSortBucket(readStatusOf(it.id, positions, reads)) },
                    { if (it.era == "现代") 0 else 1 },
                ),
            )
            ShelfSortMode.READING_FIRST -> matched.sortedBy { statusSortBucket(readStatusOf(it.id, positions, reads)) }
            ShelfSortMode.LEVEL_ASC -> matched.sortedWith(
                compareBy<ArticleSummary>(
                    { LEVEL_RANK[it.level] ?: 3 },
                    { if (it.era == "现代") 0 else 1 },
                    { it.wordCount },
                ),
            )
            ShelfSortMode.LENGTH_ASC -> matched.sortedWith(
                compareBy<ArticleSummary>(
                    { it.wordCount },
                    { if (it.era == "现代") 0 else 1 },
                ),
            )
            ShelfSortMode.FIT -> {
                val scoreById = HashMap<String, Int>(matched.size * 2)
                for (art in matched) {
                    var score = 0
                    for (w in art.keyWords) {
                        if (w !in targets) continue
                        val st = wordsState[w]
                        if (st == null || st.seen + st.wrong == 0) {
                            score += 1
                        } else if (st.due > 0L && st.due <= nowMs) {
                            score += 3
                        } else if (SrsEngine.stageOf(st) != WordStage.MASTERED) {
                            score += 1
                        }
                    }
                    scoreById[art.id] = score
                }
                matched.sortedWith(
                    compareByDescending<ArticleSummary> { scoreById[it.id] ?: 0 }
                        .thenBy { statusSortBucket(readStatusOf(it.id, positions, reads)) }
                        .thenBy { if (it.era == "现代") 0 else 1 },
                )
            }
        }
    }

    private fun statusSortBucket(status: ShelfReadStatusFilter): Int = when (status) {
        ShelfReadStatusFilter.READING -> 0
        ShelfReadStatusFilter.UNREAD -> 1
        ShelfReadStatusFilter.COMPLETED -> 2
        ShelfReadStatusFilter.ALL -> 1
    }
}
