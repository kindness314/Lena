package com.lena.study.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.ConcurrentHashMap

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
    @Volatile private var wordbooksCache: WordbooksFile? = null
    @Volatile private var formsCache: Map<String, String>? = null
    @Volatile private var lookupCache: Map<String, LookupEntry>? = null
    @Volatile private var detailsCache: Map<String, WordDetail>? = null
    @Volatile private var baseSentencesCache: Map<String, List<List<String>>>? = null
    @Volatile private var articlesIndexCache: List<ArticleSummary>? = null
    @Volatile private var feedCache: List<FeedEntry>? = null
    @Volatile private var spritesCache: SpriteCatalogFile? = null
    @Volatile private var coverGidsCache: Set<String>? = null
    @Volatile private var storyLettersCache: StoryLettersFile? = null

    private val bookSentencesCache = ConcurrentHashMap<String, Map<String, List<List<String>>>>()
    private val chatExamplesCache = ConcurrentHashMap<String, Map<String, List<ChatContextExample>>>()
    private val storyCache = ConcurrentHashMap<String, BookStory>()
    private val articleCategoryCache = ConcurrentHashMap<String, List<Article>>()

    private fun readAsset(relPath: String): String =
        context.assets.open(relPath).bufferedReader(Charsets.UTF_8).use { it.readText() }

    suspend fun loadBaseWords(): List<Word> = baseWordsCache ?: withContext(Dispatchers.IO) {
        baseWordsCache ?: json.decodeFromString<List<Word>>(readAsset("data/words.json")).also {
            baseWordsCache = it
        }
    }

    suspend fun loadWordbooks(): WordbooksFile = wordbooksCache ?: withContext(Dispatchers.IO) {
        wordbooksCache ?: json.decodeFromString<WordbooksFile>(readAsset("data/wordbooks.json")).also {
            wordbooksCache = it
        }
    }

    suspend fun wordsForBook(book: String): List<Word> {
        val base = loadBaseWords()
        if (book == "cet6") return base
        val wb = loadWordbooks()
        val list = wb.books[book] ?: return base
        val baseByWord = base.associateBy { it.w }
        return list.mapIndexed { idx, w ->
            baseByWord[w] ?: wb.entryAsWord(w, idx)
        }
    }

    suspend fun loadForms(): Map<String, String> = formsCache ?: withContext(Dispatchers.IO) {
        formsCache ?: json.decodeFromString<Map<String, String>>(readAsset("data/forms.json")).also {
            formsCache = it
        }
    }

    suspend fun loadLookup(): Map<String, LookupEntry> = lookupCache ?: withContext(Dispatchers.IO) {
        lookupCache ?: run {
            val raw = json.decodeFromString<Map<String, LookupEntry>>(readAsset("data/lookup.json")).toMutableMap()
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

    suspend fun loadWordDetails(): Map<String, WordDetail> = detailsCache ?: withContext(Dispatchers.IO) {
        detailsCache ?: json.decodeFromString<Map<String, WordDetail>>(readAsset("data/word-details.json")).also {
            detailsCache = it
        }
    }

    suspend fun loadSentences(book: String): Map<String, List<List<String>>> = withContext(Dispatchers.IO) {
        val base = baseSentencesCache ?: json.decodeFromString<Map<String, List<List<String>>>>(readAsset("data/sentences.json")).also {
            baseSentencesCache = it
        }
        if (book == "cet6") return@withContext base
        val extra = bookSentencesCache.getOrPut(book) {
            runCatching {
                json.decodeFromString<Map<String, List<List<String>>>>(readAsset("data/sentences/$book.json"))
            }.getOrDefault(emptyMap())
        }
        if (extra.isEmpty()) base else base + extra
    }

    suspend fun loadChatExamples(book: String): Map<String, List<ChatContextExample>> = withContext(Dispatchers.IO) {
        chatExamplesCache.getOrPut(book) {
            runCatching {
                val raw = json.decodeFromString<ChatExamplesFile>(readAsset("data/chat-examples/$book.json"))
                raw.w.mapNotNull { (word, idx) ->
                    val en = raw.s.getOrNull(idx) ?: return@mapNotNull null
                    val zIdx = raw.sz.getOrNull(idx)
                    val zh = if (zIdx != null) raw.z.getOrElse(zIdx) { "" } else raw.z.getOrElse(idx) { "" }
                    word to listOf(ChatContextExample(en = en, zh = zh))
                }.toMap()
            }.getOrDefault(emptyMap())
        }
    }

    suspend fun loadStory(book: String): BookStory = withContext(Dispatchers.IO) {
        storyCache.getOrPut(book) {
            json.decodeFromString<BookStory>(readAsset("data/stories/$book.json"))
        }
    }

    suspend fun loadSprites(): SpriteCatalogFile = spritesCache ?: withContext(Dispatchers.IO) {
        spritesCache ?: json.decodeFromString<SpriteCatalogFile>(readAsset("data/sprites.json")).also {
            spritesCache = it
        }
    }

    suspend fun loadArticlesIndex(): List<ArticleSummary> = articlesIndexCache ?: withContext(Dispatchers.IO) {
        articlesIndexCache ?: json.decodeFromString<List<ArticleSummary>>(readAsset("data/articles-index.json")).also {
            articlesIndexCache = it
        }
    }

    suspend fun loadArticleById(id: String): Article? = withContext(Dispatchers.IO) {
        val summary = loadArticlesIndex().firstOrNull { it.id == id } ?: return@withContext null
        val list = articleCategoryCache.getOrPut(summary.catFile) {
            json.decodeFromString<List<Article>>(readAsset("data/articles/${summary.catFile}.json"))
        }
        list.firstOrNull { it.id == id }
    }

    suspend fun loadFeed(): List<FeedEntry> = feedCache ?: withContext(Dispatchers.IO) {
        feedCache ?: json.decodeFromString<List<FeedEntry>>(readAsset("data/feed.json")).also {
            feedCache = it
        }
    }

    suspend fun loadCoverGids(): Set<String> = coverGidsCache ?: withContext(Dispatchers.IO) {
        coverGidsCache ?: json.decodeFromString<List<String>>(readAsset("data/covers-index.json")).toSet().also {
            coverGidsCache = it
        }
    }

    suspend fun loadStoryLetters(): StoryLettersFile = storyLettersCache ?: withContext(Dispatchers.IO) {
        storyLettersCache ?: json.decodeFromString<StoryLettersFile>(readAsset("data/story-letters.json")).also {
            storyLettersCache = it
        }
    }
}
