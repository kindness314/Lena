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

/** 同本聚合后的书目卡片数据（每本书包含 1..N 个按原书顺序排列的分段/章节）。 */
data class BookShelfGroup(
    val bookKey: String,
    val gid: String?,
    val bookTitle: String,
    val bookTitleZh: String,
    val author: String,
    val category: String,
    val era: String,
    val level: String,
    val chapters: List<ArticleSummary>,
    val totalWords: Int,
    val avgWords: Int,
    val translatedCount: Int,
    val readingCount: Int,
    val completedCount: Int,
    val nextChapterId: String,
    val fitScore: Int,
) {
    val displayTitleZh: String
        get() = bookTitleZh.ifBlank { bookTitle }

    val statusBucket: Int
        get() = when {
            readingCount > 0 || (completedCount > 0 && completedCount < chapters.size) -> 0
            completedCount >= chapters.size && chapters.isNotEmpty() -> 2
            else -> 1
        }
}

object ArticleShelfFilter {
    private val LEVEL_RANK = mapOf("轻松" to 0, "适中" to 1, "挑战" to 2)
    private val GID_REGEX = Regex("ebooks/(\\d+)")
    private val LEGACY_SEG_REGEX = Regex("\\s*·\\s*选段\\s*\\d+$")

    fun bookKeyOf(item: ArticleSummary): String {
        if (item.bookKey.isNotBlank()) return item.bookKey
        val gid = GID_REGEX.find(item.url)?.groupValues?.getOrNull(1)
        return if (gid != null) "pg$gid" else "id:${item.id}"
    }

    fun bookTitleOf(item: ArticleSummary): String {
        if (item.bookTitle.isNotBlank()) return item.bookTitle
        val split = item.title.split(" · ", limit = 2)
        return split.firstOrNull()?.replace(LEGACY_SEG_REGEX, "")?.trim().orEmpty().ifBlank { item.title }
    }

    fun chapterShortLabel(item: ArticleSummary, indexInBook: Int): String {
        val bt = bookTitleOf(item)
        val raw = item.title.trim()
        if (raw.startsWith(bt) && raw.length > bt.length) {
            val rest = raw.substring(bt.length).trim().removePrefix("·").removePrefix("-").trim()
            if (rest.isNotBlank()) return rest
        }
        return if (indexInBook == 0) "开篇选段" else "选段 ${indexInBook + 1}"
    }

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

    private fun articleFitScore(
        art: ArticleSummary,
        targets: Set<String>,
        wordsState: Map<String, WordState>,
        nowMs: Long,
    ): Int {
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
        return score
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
        val q = criteria.query.trim()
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
                val hit = item.title.contains(q, ignoreCase = true) ||
                    item.bookTitle.contains(q, ignoreCase = true) ||
                    item.bookTitleZh.contains(q, ignoreCase = true) ||
                    item.author.contains(q, ignoreCase = true) ||
                    item.category.contains(q, ignoreCase = true) ||
                    item.era.contains(q, ignoreCase = true) ||
                    item.level.contains(q, ignoreCase = true)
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
                    scoreById[art.id] = articleFitScore(art, targets, wordsState, nowMs)
                }
                matched.sortedWith(
                    compareByDescending<ArticleSummary> { scoreById[it.id] ?: 0 }
                        .thenBy { statusSortBucket(readStatusOf(it.id, positions, reads)) }
                        .thenBy { if (it.era == "现代") 0 else 1 },
                )
            }
        }
    }

    /**
     * 按同本书聚合已筛选分段，保持书内章节自然顺序，并按当前排序方式排列书目卡片。
     */
    fun groupIntoBooks(
        articles: List<ArticleSummary>,
        criteria: ShelfFilterCriteria,
        positions: Map<String, ReaderPos>,
        reads: Map<String, Int>,
        targets: Set<String>,
        wordsState: Map<String, WordState>,
        nowMs: Long = System.currentTimeMillis(),
        preFiltered: List<ArticleSummary>? = null,
    ): List<BookShelfGroup> {
        // 先建立全书原始章节映射，保证单章筛选下书卡仍显示整本真实总节数与完成进度
        val originalOrder = HashMap<String, Int>(articles.size * 2)
        val fullBookChapters = HashMap<String, MutableList<ArticleSummary>>()
        articles.forEachIndexed { idx, art ->
            originalOrder[art.id] = idx
            fullBookChapters.getOrPut(bookKeyOf(art)) { ArrayList() }.add(art)
        }

        val matched = preFiltered ?: filterAndSort(articles, criteria, positions, reads, targets, wordsState, nowMs)
        if (matched.isEmpty()) return emptyList()

        val matchedByBook = LinkedHashMap<String, MutableList<ArticleSummary>>()
        for (art in matched) {
            val key = bookKeyOf(art)
            matchedByBook.getOrPut(key) { ArrayList() }.add(art)
        }

        val books = matchedByBook.map { (key, matchedList) ->
            val allInBook = fullBookChapters[key] ?: matchedList
            allInBook.sortBy { originalOrder[it.id] ?: Int.MAX_VALUE }
            val first = allInBook.first()
            val gid = GID_REGEX.find(first.url)?.groupValues?.getOrNull(1)
            var totalWords = 0
            var translatedCount = 0
            var readingCount = 0
            var completedCount = 0
            var maxFit = 0
            var firstReadingId: String? = null
            var firstUnreadId: String? = null
            val levelFreq = HashMap<String, Int>(4)

            for (ch in allInBook) {
                totalWords += ch.wordCount
                if (ch.hasTranslation) translatedCount++
                if (ch.level.isNotBlank()) levelFreq[ch.level] = (levelFreq[ch.level] ?: 0) + 1
                when (readStatusOf(ch.id, positions, reads)) {
                    ShelfReadStatusFilter.COMPLETED -> completedCount++
                    ShelfReadStatusFilter.READING -> {
                        readingCount++
                        if (firstReadingId == null) firstReadingId = ch.id
                    }
                    else -> {
                        if (firstUnreadId == null) firstUnreadId = ch.id
                    }
                }
            }
            for (ch in matchedList) {
                val s = articleFitScore(ch, targets, wordsState, nowMs)
                if (s > maxFit) maxFit = s
            }
            val dominantLevel = levelFreq.maxByOrNull { it.value }?.key ?: first.level
            BookShelfGroup(
                bookKey = key,
                gid = gid,
                bookTitle = bookTitleOf(first),
                bookTitleZh = first.bookTitleZh,
                author = first.author,
                category = first.category,
                era = first.era,
                level = dominantLevel,
                chapters = allInBook,
                totalWords = totalWords,
                avgWords = if (allInBook.isNotEmpty()) totalWords / allInBook.size else 0,
                translatedCount = translatedCount,
                readingCount = readingCount,
                completedCount = completedCount,
                nextChapterId = firstReadingId ?: firstUnreadId ?: first.id,
                fitScore = maxFit,
            )
        }

        return when (criteria.sortMode) {
            ShelfSortMode.MODERN_FIRST -> books.sortedWith(
                compareBy<BookShelfGroup>({ it.statusBucket }, { if (it.era == "现代") 0 else 1 }, { it.bookTitle }),
            )
            ShelfSortMode.READING_FIRST -> books.sortedWith(
                compareBy<BookShelfGroup>({ it.statusBucket }, { if (it.era == "现代") 0 else 1 }),
            )
            ShelfSortMode.LEVEL_ASC -> books.sortedWith(
                compareBy<BookShelfGroup>({ LEVEL_RANK[it.level] ?: 3 }, { if (it.era == "现代") 0 else 1 }, { it.avgWords }),
            )
            ShelfSortMode.LENGTH_ASC -> books.sortedWith(
                compareBy<BookShelfGroup>({ it.avgWords }, { if (it.era == "现代") 0 else 1 }),
            )
            ShelfSortMode.FIT -> books.sortedWith(
                compareByDescending<BookShelfGroup> { it.fitScore }
                    .thenBy { it.statusBucket }
                    .thenBy { if (it.era == "现代") 0 else 1 },
            )
        }
    }

    private fun statusSortBucket(status: ShelfReadStatusFilter): Int = when (status) {
        ShelfReadStatusFilter.READING -> 0
        ShelfReadStatusFilter.UNREAD -> 1
        ShelfReadStatusFilter.COMPLETED -> 2
        ShelfReadStatusFilter.ALL -> 1
    }
}
