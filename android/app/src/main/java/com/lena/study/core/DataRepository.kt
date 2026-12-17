package com.lena.study.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class ChatExamplesFile(
    val s: List<String> = emptyList(),
    val z: List<String> = emptyList(),
    val sz: List<Int> = emptyList(),
    val w: Map<String, Int> = emptyMap(),
)

class DataRepository(private val context: Context) {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    @Volatile private var baseWordsCache: List<Word>? = null
    @Volatile private var baseWordsByKeyCache: Map<String, Word>? = null
    @Volatile private var wordbooksCache: WordbooksFile? = null
    @Volatile private var formsCache: Map<String, String>? = null
    @Volatile private var lookupCache: Map<String, LookupEntry>? = null
    @Volatile private var detailsCache: Map<String, WordDetail>? = null
    @Volatile private var baseSentencesCache: Map<String, List<List<String>>>? = null
    @Volatile private var articlesIndexCache: List<ArticleSummary>? = null
    @Volatile private var articlesIndexByIdCache: Map<String, ArticleSummary>? = null
    @Volatile private var feedCache: List<FeedEntry>? = null
    @Volatile private var spritesCache: SpriteCatalogFile? = null
    @Volatile private var coverGidsCache: Set<String>? = null
    @Volatile private var storyLettersCache: StoryLettersFile? = null

    private val baseWordsLock = Mutex()
    private val wordbooksLock = Mutex()
    private val formsLock = Mutex()
    private val lookupLock = Mutex()
    private val detailsLock = Mutex()
    private val baseSentencesLock = Mutex()

    // 有界 LRU 缓存（最多保留 2 册扩展例句/聊天上下文，防止切换 6 册词书后无界占堆）
    private val bookCacheLock = Any()
    private val bookSentencesCache = object : LinkedHashMap<String, Map<String, List<List<String>>>>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<String, List<List<String>>>>?): Boolean = size > 2
    }
    private val chatExamplesCache = object : LinkedHashMap<String, Map<String, List<ChatContextExample>>>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<String, List<ChatContextExample>>>?): Boolean = size > 2
    }
    private val storyCache = object : LinkedHashMap<String, BookStory>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BookStory>?): Boolean = size > 2
    }

    // 有界 LRU 缓存：最多保留 4 个最近访问的小说分类，避免连续翻阅导致常驻内存膨胀
    private val articleCategoryLock = Any()
    private val articleCategoryLru = object : LinkedHashMap<String, List<Article>>(6, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Article>>?): Boolean = size > 4
    }

    @OptIn(ExperimentalSerializationApi::class)
    private inline fun <reified T> decodeAsset(relPath: String): T =
        context.assets.open(relPath).buffered().use { stream -> json.decodeFromStream(stream) }

    suspend fun loadBaseWords(): List<Word> = baseWordsCache ?: baseWordsLock.withLock {
        baseWordsCache ?: withContext(Dispatchers.IO) {
            decodeAsset<List<Word>>("data/words.json").also {
                baseWordsCache = it
                baseWordsByKeyCache = it.associateBy { w -> w.w }
            }
        }
    }

    suspend fun loadWordbooks(): WordbooksFile = wordbooksCache ?: wordbooksLock.withLock {
        wordbooksCache ?: withContext(Dispatchers.IO) {
            decodeAsset<WordbooksFile>("data/wordbooks.json").also {
                wordbooksCache = it
            }
        }
    }

    suspend fun wordsForBook(book: String): List<Word> {
        val base = loadBaseWords()
        if (book == "cet6") return base
        val wb = loadWordbooks()
        val list = wb.books[book] ?: return base
        return withContext(Dispatchers.Default) {
            val baseByWord = baseWordsByKeyCache ?: base.associateBy { it.w }.also { baseWordsByKeyCache = it }
            list.mapIndexed { idx, w ->
                baseByWord[w] ?: wb.entryAsWord(w, idx)
            }
        }
    }

    suspend fun loadForms(): Map<String, String> = formsCache ?: formsLock.withLock {
        formsCache ?: withContext(Dispatchers.IO) {
            decodeAsset<Map<String, String>>("data/forms.json").also {
                formsCache = it
            }
        }
    }

    suspend fun loadLookup(): Map<String, LookupEntry> = lookupCache ?: lookupLock.withLock {
        lookupCache ?: withContext(Dispatchers.IO) {
            val raw = decodeAsset<Map<String, LookupEntry>>("data/lookup.json").toMutableMap()
            for (w in loadBaseWords()) {
                raw.putIfAbsent(w.w, LookupEntry(w.ph, w.pos, w.zh))
            }
            val wb = loadWordbooks()
            for ((k, arr) in wb.entries) {
                raw.putIfAbsent(
                    k,
                    LookupEntry(
                        ph = arr.getOrNull(0)?.jsonPrimitive?.content.orEmpty(),
                        pos = arr.getOrNull(1)?.jsonPrimitive?.content.orEmpty(),
                        zh = arr.getOrNull(2)?.jsonPrimitive?.content.orEmpty(),
                    ),
                )
            }
            raw.toMap().also { lookupCache = it }
        }
    }

    suspend fun loadWordDetails(): Map<String, WordDetail> = detailsCache ?: detailsLock.withLock {
        detailsCache ?: withContext(Dispatchers.IO) {
            decodeAsset<Map<String, WordDetail>>("data/word-details.json").also {
                detailsCache = it
            }
        }
    }

    suspend fun loadSentences(book: String): Map<String, List<List<String>>> {
        require(book in BOOK_IDS) { "无效词书标识: $book" }
        val base = baseSentencesCache ?: baseSentencesLock.withLock {
            baseSentencesCache ?: withContext(Dispatchers.IO) {
                decodeAsset<Map<String, List<List<String>>>>("data/sentences.json").also {
                    baseSentencesCache = it
                }
            }
        }
        if (book == "cet6") return base
        val extra = withContext(Dispatchers.IO) {
            synchronized(bookCacheLock) { bookSentencesCache[book] } ?: run {
                val loaded = runCatching {
                    decodeAsset<Map<String, List<List<String>>>>("data/sentences/$book.json")
                }.getOrDefault(emptyMap())
                synchronized(bookCacheLock) { bookSentencesCache[book] = loaded }
                loaded
            }
        }
        return if (extra.isEmpty()) base else withContext(Dispatchers.Default) { base + extra }
    }

    suspend fun loadChatExamples(book: String): Map<String, List<ChatContextExample>> = withContext(Dispatchers.IO) {
        require(book in BOOK_IDS) { "无效词书标识: $book" }
        synchronized(bookCacheLock) { chatExamplesCache[book] } ?: run {
            val loaded = runCatching {
                val raw = decodeAsset<ChatExamplesFile>("data/chat-examples/$book.json")
                raw.w.mapNotNull { (word, idx) ->
                    val en = raw.s.getOrNull(idx) ?: return@mapNotNull null
                    val zIdx = raw.sz.getOrNull(idx)
                    val zh = if (zIdx != null) raw.z.getOrElse(zIdx) { "" } else raw.z.getOrElse(idx) { "" }
                    word to listOf(ChatContextExample(en = en, zh = zh))
                }.toMap()
            }.getOrDefault(emptyMap())
            synchronized(bookCacheLock) { chatExamplesCache[book] = loaded }
            loaded
        }
    }

    suspend fun loadStory(book: String): BookStory = withContext(Dispatchers.IO) {
        require(book in BOOK_IDS) { "无效词书标识: $book" }
        synchronized(bookCacheLock) { storyCache[book] } ?: run {
            val loaded = decodeAsset<BookStory>("data/stories/$book.json")
            synchronized(bookCacheLock) { storyCache[book] = loaded }
            loaded
        }
    }

    suspend fun loadSprites(): SpriteCatalogFile = spritesCache ?: withContext(Dispatchers.IO) {
        spritesCache ?: decodeAsset<SpriteCatalogFile>("data/sprites.json").also {
            spritesCache = it
        }
    }

    suspend fun loadArticlesIndex(): List<ArticleSummary> = articlesIndexCache ?: withContext(Dispatchers.IO) {
        articlesIndexCache ?: decodeAsset<List<ArticleSummary>>("data/articles-index.json").also {
            articlesIndexCache = it
            articlesIndexByIdCache = it.associateBy { summary -> summary.id }
        }
    }

    suspend fun loadArticleById(id: String): Article? = withContext(Dispatchers.IO) {
        val index = loadArticlesIndex()
        val summary = articlesIndexByIdCache?.get(id) ?: index.firstOrNull { it.id == id } ?: return@withContext null
        val cached = synchronized(articleCategoryLock) { articleCategoryLru[summary.catFile] }
        val list = cached ?: decodeAsset<List<Article>>("data/articles/${summary.catFile}.json").also { loaded ->
            synchronized(articleCategoryLock) {
                articleCategoryLru[summary.catFile] = loaded
            }
        }
        list.firstOrNull { it.id == id }
    }

    suspend fun loadFeed(): List<FeedEntry> = feedCache ?: withContext(Dispatchers.IO) {
        feedCache ?: decodeAsset<List<FeedEntry>>("data/feed.json").also {
            feedCache = it
        }
    }

    suspend fun loadCoverGids(): Set<String> = coverGidsCache ?: withContext(Dispatchers.IO) {
        coverGidsCache ?: decodeAsset<List<String>>("data/covers-index.json").toSet().also {
            coverGidsCache = it
        }
    }

    suspend fun loadStoryLetters(): StoryLettersFile = storyLettersCache ?: withContext(Dispatchers.IO) {
        storyLettersCache ?: decodeAsset<StoryLettersFile>("data/story-letters.json").also {
            storyLettersCache = it
        }
    }

    fun trimSecondaryCaches() {
        synchronized(articleCategoryLock) { articleCategoryLru.clear() }
        synchronized(bookCacheLock) {
            bookSentencesCache.clear()
            chatExamplesCache.clear()
            storyCache.clear()
        }
    }
}
