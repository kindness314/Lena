package com.lena.study.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext

enum class OnlineNovelSource(val label: String) {
    GUTENBERG("Gutenberg 公版书"),
    WIKISOURCE("Wikisource 章节"),
}

data class CuratedOnlineBook(
    val id: String,
    val titleZh: String,
    val titleEn: String,
    val authorZh: String,
    val authorEn: String,
    val category: String,
    val gutenbergId: String,
    val wikisourceTitle: String,
    val authorAliases: List<String> = emptyList(),
    val aliases: List<String> = emptyList(),
)

data class OnlineZhHint(
    val titleEn: String,
    val titleZh: String,
    val author: String = "",
    val gutenbergId: String? = null,
)

data class OnlineNovelItem(
    val id: String,
    val title: String,
    val titleZh: String = "",
    val author: String,
    val summary: String,
    val source: OnlineNovelSource,
    val category: String = "",
    val wikisourceRoot: String = "",
    val gutenbergId: String? = null,
)

data class OnlineBookChapterEntry(
    val index: Int,
    val title: String,
    val pageTitle: String,
    val label: String,
    val paragraphs: List<String>? = null,
)

data class OnlineBookDirectory(
    val chapters: List<OnlineBookChapterEntry>,
    val truncated: Boolean = false,
    val note: String = "",
)

data class OnlineNovelChapter(
    val title: String,
    val paragraphs: List<String>,
    val truncated: Boolean = false,
)

/**
 * 合规公版在线英文小说动态检索与分章拉取仓库：
 * - 仅直连白名单 HTTPS 公版接口（`www.gutenberg.org` / `en.wikisource.org` / `www.wikidata.org`）；
 * - 复用 `openPinnedPublicHttpsConnection` 消除 DNS Rebinding TOCTOU；
 * - 支持中英文混搜、精选双语书目、Wikidata 文学实体转译、Gutenberg/Wikisource 真实分页章节目录；
 * - 全文拆章在 `Dispatchers.Default` 执行并支持即时取消断连；严格有界流式读取，零明文、零未授权爬虫。
 */
object OnlineNovelRepository {
    private val ALLOWED_HOSTS = setOf("www.gutenberg.org", "en.wikisource.org", "www.wikidata.org")
    private const val MAX_SEARCH_BYTES = 1024 * 1024
    private const val MAX_WIKIDATA_BYTES = 512 * 1024
    private const val MAX_TOC_PAGES = 4
    private const val MAX_TOC_TOTAL_BYTES = 2 * 1024 * 1024
    private const val MAX_TEXT_BYTES = 1_536 * 1024
    private const val MAX_PARAS_PER_SECTION = 120
    private const val MAX_IMPORT_PARAS = 400
    private const val MAX_CHAPTERS_PER_BOOK = 200
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val CTRL_BIDI_RE = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F\\u200E\\u200F\\u061C\\u202A-\\u202E\\u2066-\\u2069]")
    private val WS_RE = Regex("\\s+")
    private val CJK_RE = Regex("[\\u4E00-\\u9FFF]")
    private val TAG_RE = Regex("<[^>]+>")
    private val ENTRY_RE = Regex("<entry\\b[^>]*>([\\s\\S]*?)</entry>", RegexOption.IGNORE_CASE)
    private val TITLE_TAG_RE = Regex("<title[^>]*>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE)
    private val AUTHOR_NAME_RE = Regex("<author[^>]*>[\\s\\S]*?<name[^>]*>([\\s\\S]*?)</name>[\\s\\S]*?</author>", RegexOption.IGNORE_CASE)
    private val ID_EBOOK_RE = Regex("ebooks/(\\d+)")
    private val P_TAG_RE = Regex("<p\\b[^>]*>([\\s\\S]*?)</p>", RegexOption.IGNORE_CASE)
    private val STRIP_BLOCK_RE = Regex("<(script|style|table|svg|iframe|sup)\\b[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE)
    private val WS_NOEXPORT_RE = Regex("<div[^>]*class=\"[^\"]*(?:ws-noexport|wst-header|noprint)[^\"]*\"[^>]*>[\\s\\S]*?</div>", RegexOption.IGNORE_CASE)
    private val START_MARKER_RE = Regex("\\*\\*\\*\\s*START OF (?:THE|THIS) PROJECT GUTENBERG EBOOK[^\\n]*\\*\\*\\*", RegexOption.IGNORE_CASE)
    private val END_MARKER_RE = Regex("\\*\\*\\*\\s*END OF (?:THE|THIS) PROJECT GUTENBERG EBOOK[^\\n]*\\*\\*\\*", RegexOption.IGNORE_CASE)
    private val HAS_LETTER_RE = Regex("[A-Za-z]")
    private val HAS_LETTERS_RE = Regex("[A-Za-z]{2}")
    private val PAGE_OR_SEP_RE = Regex("^(?:\\d+|chapter\\s+\\d+|page\\s+\\d+|[*_\\-—=\\s.]+)$", RegexOption.IGNORE_CASE)
    private val MARKER_RE = Regex("\\[\\[\\s*\\[?\\s*(\\d+)\\s*\\]?\\s*\\]\\]")
    private val NUM_ENTITY_RE = Regex("&#(\\d+);")
    private val HEX_ENTITY_RE = Regex("&#x([0-9a-fA-F]+);", RegexOption.IGNORE_CASE)
    private val NON_ALNUM_RE = Regex("[^a-z0-9]+")
    private val PARA_SPLIT_RE = Regex("\\n\\s*\\n+")
    private val CHAPTER_HEADING_RE = Regex(
        "^(?:CHAPTER|PART|BOOK|ACT|LETTER|ADVENTURE|STORY|STAVE|VOLUME|SECTION)\\s+(?:[IVXLCDM]+|\\d+|ONE|TWO|THREE|FOUR|FIVE|SIX|SEVEN|EIGHT|NINE|TEN|ELEVEN|TWELVE)(?:[.:\\s—–-]+.*)?$",
        RegexOption.IGNORE_CASE,
    )
    private val ROMAN_LINE_HEADING_RE = Regex("^([IVXLCDM]{1,6})\\.(?:\\s+[A-Z].*)?$")
    private val CHAPTER_NUM_RE = Regex("\\b(\\d{1,4})\\b")
    private val CHAPTER_ROMAN_RE = Regex("(?:volume|book|part|chapter|act|letter|adventure|story|stave|section)\\s+([IVXLCDM]{1,7})\\b", RegexOption.IGNORE_CASE)
    private val BARE_ROMAN_RE = Regex("^([IVXLCDM]{1,7})(?:[.:—–\\s-]|$)")
    private val SKIP_SUBPAGE_RE = Regex("^(?:index|contents|table of contents|cover|title page|illustrations?)$", RegexOption.IGNORE_CASE)
    private val LITERARY_DESC_RE = Regex(
        "\\b(?:novel|novella|short story|short stories|fairy tale|fable|fables|epic poem|poetry collection|literary|fiction|novelist|author|writer|poet|playwright|children's book|book by|story by|play by|poem by)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val SENTENCE_PUNCT_RE = Regex("[.!?\"”’)]")

    val BOOK_CATEGORIES = listOf("全部", "文学", "悬疑", "童话", "科幻", "冒险", "成长")

    val CURATED_BOOKS: List<CuratedOnlineBook> = listOf(
        CuratedOnlineBook("curated_1342", "傲慢与偏见", "Pride and Prejudice", "简·奥斯汀", "Jane Austen", "文学", "1342", "Pride and Prejudice", listOf("奥斯汀", "简奥斯汀", "austen", "jane austen"), listOf("达西", "伊丽莎白")),
        CuratedOnlineBook("curated_1661", "福尔摩斯探案集", "The Adventures of Sherlock Holmes", "阿瑟·柯南·道尔", "Arthur Conan Doyle", "悬疑", "1661", "The Adventures of Sherlock Holmes", listOf("柯南道尔", "柯南·道尔", "道尔", "conan doyle", "doyle"), listOf("福尔摩斯", "夏洛克", "侦探", "sherlock", "holmes")),
        CuratedOnlineBook("curated_2852", "巴斯克维尔的猎犬", "The Hound of the Baskervilles", "阿瑟·柯南·道尔", "Arthur Conan Doyle", "悬疑", "2852", "The Hound of the Baskervilles", listOf("柯南道尔", "柯南·道尔", "conan doyle"), listOf("福尔摩斯", "猎犬", "sherlock", "baskervilles")),
        CuratedOnlineBook("curated_11", "爱丽丝梦游仙境", "Alice's Adventures in Wonderland", "刘易斯·卡罗尔", "Lewis Carroll", "童话", "11", "Alice's Adventures in Wonderland", listOf("卡罗尔", "carroll", "lewis carroll"), listOf("爱丽丝", "仙境", "alice", "wonderland")),
        CuratedOnlineBook("curated_1260", "简·爱", "Jane Eyre", "夏洛蒂·勃朗特", "Charlotte Brontë", "文学", "1260", "Jane Eyre", listOf("勃朗特", "夏洛蒂勃朗特", "bronte", "charlotte bronte"), listOf("简爱")),
        CuratedOnlineBook("curated_768", "呼啸山庄", "Wuthering Heights", "艾米莉·勃朗特", "Emily Brontë", "文学", "768", "Wuthering Heights", listOf("勃朗特", "艾米莉勃朗特", "emily bronte"), emptyList()),
        CuratedOnlineBook("curated_98", "双城记", "A Tale of Two Cities", "查尔斯·狄更斯", "Charles Dickens", "文学", "98", "A Tale of Two Cities", listOf("狄更斯", "dickens", "charles dickens"), emptyList()),
        CuratedOnlineBook("curated_1400", "远大前程", "Great Expectations", "查尔斯·狄更斯", "Charles Dickens", "成长", "1400", "Great Expectations", listOf("狄更斯", "dickens"), listOf("孤星血泪")),
        CuratedOnlineBook("curated_730", "雾都孤儿", "Oliver Twist", "查尔斯·狄更斯", "Charles Dickens", "成长", "730", "Oliver Twist", listOf("狄更斯", "dickens"), listOf("奥利弗")),
        CuratedOnlineBook("curated_174", "道林·格雷的画像", "The Picture of Dorian Gray", "奥斯卡·王尔德", "Oscar Wilde", "文学", "174", "The Picture of Dorian Gray", listOf("王尔德", "wilde", "oscar wilde"), listOf("道林格雷")),
        CuratedOnlineBook("curated_64317", "了不起的盖茨比", "The Great Gatsby", "菲茨杰拉德", "F. Scott Fitzgerald", "文学", "64317", "The Great Gatsby", listOf("菲茨杰拉德", "fitzgerald"), listOf("盖茨比", "gatsby")),
        CuratedOnlineBook("curated_863", "斯泰尔斯庄园奇案", "The Mysterious Affair at Styles", "阿加莎·克里斯蒂", "Agatha Christie", "悬疑", "863", "The Mysterious Affair at Styles", listOf("阿加莎", "克里斯蒂", "阿加莎克里斯蒂", "agatha", "christie", "agatha christie"), listOf("波洛", "poirot")),
        CuratedOnlineBook("curated_155", "月亮宝石", "The Moonstone", "威尔基·柯林斯", "Wilkie Collins", "悬疑", "155", "The Moonstone", listOf("柯林斯", "wilkie collins"), listOf("侦探", "moonstone")),
        CuratedOnlineBook("curated_43", "化身博士", "Strange Case of Dr Jekyll and Mr Hyde", "史蒂文森", "Robert Louis Stevenson", "悬疑", "43", "The Strange Case of Dr. Jekyll and Mr. Hyde", listOf("史蒂文森", "stevenson"), listOf("杰基尔", "海德", "jekyll", "hyde")),
        CuratedOnlineBook("curated_84", "弗兰肯斯坦（科学怪人）", "Frankenstein", "玛丽·雪莱", "Mary Shelley", "科幻", "84", "Frankenstein, or the Modern Prometheus", listOf("雪莱", "玛丽雪莱", "shelley", "mary shelley"), listOf("科学怪人", "frankenstein")),
        CuratedOnlineBook("curated_345", "德古拉", "Dracula", "布拉姆·斯托克", "Bram Stoker", "悬疑", "345", "Dracula", listOf("斯托克", "stoker", "bram stoker"), listOf("吸血鬼", "dracula")),
        CuratedOnlineBook("curated_35", "时间机器", "The Time Machine", "威尔斯", "H. G. Wells", "科幻", "35", "The Time Machine", listOf("威尔斯", "wells", "h. g. wells"), listOf("科幻")),
        CuratedOnlineBook("curated_36", "世界大战", "The War of the Worlds", "威尔斯", "H. G. Wells", "科幻", "36", "The War of the Worlds", listOf("威尔斯", "wells"), listOf("火星人")),
        CuratedOnlineBook("curated_164", "海底两万里", "Twenty Thousand Leagues Under the Sea", "儒勒·凡尔纳", "Jules Verne", "科幻", "164", "Twenty Thousand Leagues Under the Sea", listOf("凡尔纳", "儒勒凡尔纳", "verne", "jules verne"), listOf("尼摩船长")),
        CuratedOnlineBook("curated_103", "八十天环游地球", "Around the World in Eighty Days", "儒勒·凡尔纳", "Jules Verne", "冒险", "103", "Around the World in Eighty Days", listOf("凡尔纳", "verne"), listOf("环游世界")),
        CuratedOnlineBook("curated_120", "金银岛", "Treasure Island", "史蒂文森", "Robert Louis Stevenson", "冒险", "120", "Treasure Island", listOf("史蒂文森", "stevenson"), listOf("宝岛", "海盗")),
        CuratedOnlineBook("curated_521", "鲁滨逊漂流记", "Robinson Crusoe", "丹尼尔·笛福", "Daniel Defoe", "冒险", "521", "The Life and Adventures of Robinson Crusoe", listOf("笛福", "defoe", "daniel defoe"), listOf("鲁滨逊", "crusoe")),
        CuratedOnlineBook("curated_1184", "基督山伯爵", "The Count of Monte Cristo", "大仲马", "Alexandre Dumas", "冒险", "1184", "The Count of Monte Cristo", listOf("大仲马", "dumas", "alexandre dumas"), listOf("复仇", "monte cristo")),
        CuratedOnlineBook("curated_215", "野性的呼唤", "The Call of the Wild", "杰克·伦敦", "Jack London", "冒险", "215", "The Call of the Wild", listOf("杰克伦敦", "杰克·伦敦", "jack london"), emptyList()),
        CuratedOnlineBook("curated_16", "彼得·潘", "Peter Pan", "詹姆斯·巴里", "J. M. Barrie", "童话", "16", "Peter and Wendy", listOf("巴里", "barrie"), listOf("小飞侠", "peter pan")),
        CuratedOnlineBook("curated_55", "绿野仙踪", "The Wonderful Wizard of Oz", "弗兰克·鲍姆", "L. Frank Baum", "童话", "55", "The Wonderful Wizard of Oz", listOf("鲍姆", "baum"), listOf("奥兹国", "wizard of oz")),
        CuratedOnlineBook("curated_2591", "格林童话", "Grimms' Fairy Tales", "格林兄弟", "Brothers Grimm", "童话", "2591", "Grimm's Household Tales", listOf("格林兄弟", "格林", "grimm"), listOf("童话")),
        CuratedOnlineBook("curated_21", "伊索寓言", "Aesop's Fables", "伊索", "Aesop", "童话", "21", "Aesop's Fables", listOf("伊索", "aesop"), listOf("寓言")),
        CuratedOnlineBook("curated_514", "小妇人", "Little Women", "路易莎·奥尔科特", "Louisa May Alcott", "成长", "514", "Little Women", listOf("奥尔科特", "alcott"), emptyList()),
        CuratedOnlineBook("curated_45", "绿山墙的安妮", "Anne of Green Gables", "露西·蒙哥马利", "L. M. Montgomery", "成长", "45", "Anne of Green Gables", listOf("蒙哥马利", "montgomery"), listOf("安妮", "anne")),
        CuratedOnlineBook("curated_74", "汤姆·索亚历险记", "The Adventures of Tom Sawyer", "马克·吐温", "Mark Twain", "成长", "74", "The Adventures of Tom Sawyer", listOf("马克吐温", "马克·吐温", "twain", "mark twain"), listOf("汤姆索亚", "tom sawyer")),
        CuratedOnlineBook("curated_113", "秘密花园", "The Secret Garden", "伯内特", "Frances Hodgson Burnett", "成长", "113", "The Secret Garden", listOf("伯内特", "burnett"), listOf("花园")),
    )

    private data class FetchedText(val text: String, val byteLength: Int, val truncated: Boolean)

    // 内存缓存最近 3 本已拆章的 Gutenberg 书目，切换章节时无需重复下载全文
    private val chapterCacheLock = Any()
    private val gutenbergChapterCache = object : LinkedHashMap<String, OnlineBookDirectory>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, OnlineBookDirectory>?): Boolean = size > 3
    }

    private fun cleanInline(raw: String): String =
        raw.replace(CTRL_BIDI_RE, "").replace(WS_RE, " ").trim()

    private fun normalizeBookKey(raw: String): String =
        cleanInline(raw)
            .lowercase()
            .replace('’', '\'')
            .replace('`', '\'')
            .let { NON_ALNUM_RE.replace(it, " ").trim() }

    private fun curatedToItem(book: CuratedOnlineBook, source: OnlineNovelSource): OnlineNovelItem =
        OnlineNovelItem(
            id = if (source == OnlineNovelSource.GUTENBERG) book.gutenbergId else book.id,
            title = book.titleEn,
            titleZh = book.titleZh,
            author = "${book.authorZh} · ${book.authorEn}",
            summary = "${book.category} · 经典英文原著（可展开章节目录）",
            source = source,
            category = book.category,
            wikisourceRoot = book.wikisourceTitle,
            gutenbergId = book.gutenbergId,
        )

    fun listCuratedBooks(category: String = "全部", source: OnlineNovelSource = OnlineNovelSource.GUTENBERG): List<OnlineNovelItem> {
        val list = if (category == "全部") CURATED_BOOKS else CURATED_BOOKS.filter { it.category == category }
        return list.map { curatedToItem(it, source) }
    }

    private fun buildZhLookup(extraHints: List<OnlineZhHint>): MutableMap<String, String> {
        val map = LinkedHashMap<String, String>()
        for (b in CURATED_BOOKS) {
            map[normalizeBookKey(b.titleEn)] = b.titleZh
            map[normalizeBookKey(b.wikisourceTitle)] = b.titleZh
        }
        for (h in extraHints) {
            if (h.titleZh.isBlank()) continue
            val k = normalizeBookKey(h.titleEn)
            if (k.isNotEmpty() && !map.containsKey(k)) map[k] = h.titleZh
        }
        return map
    }

    private fun resolveTitleZh(titleEn: String, zhMap: Map<String, String>): String {
        val root = titleEn.substringBefore('/')
        val norm = normalizeBookKey(root)
        if (norm.isEmpty()) return ""
        zhMap[norm]?.let { return it }
        val stripped = norm.removePrefix("the ")
        for ((k, zh) in zhMap) {
            if (k.removePrefix("the ") == stripped) return zh
        }
        return ""
    }

    internal fun matchLocalBilingualBooks(
        query: String,
        source: OnlineNovelSource,
        extraHints: List<OnlineZhHint> = emptyList(),
    ): Pair<List<OnlineNovelItem>, String> {
        val q = cleanInline(query)
        if (q.isEmpty()) return emptyList<OnlineNovelItem>() to ""
        val qLow = q.lowercase()
        val hits = mutableListOf<OnlineNovelItem>()
        val seenKeys = HashSet<String>()
        var matchedAuthorEn = ""
        var matchedTitleEn = ""

        for (book in CURATED_BOOKS) {
            val isAuthorMatch =
                book.authorZh.lowercase().contains(qLow) ||
                    book.authorEn.lowercase().contains(qLow) ||
                    book.authorAliases.any { a ->
                        val al = a.lowercase()
                        al == qLow || al.contains(qLow) || (qLow.length >= 2 && qLow.contains(al))
                    }
            val isTitleOrAliasMatch =
                book.titleZh.lowercase().contains(qLow) ||
                    book.titleEn.lowercase().contains(qLow) ||
                    book.category.lowercase() == qLow ||
                    book.aliases.any { a ->
                        val al = a.lowercase()
                        al.contains(qLow) || (qLow.length >= 2 && qLow.contains(al))
                    }
            if (isAuthorMatch || isTitleOrAliasMatch) {
                seenKeys.add(normalizeBookKey(book.titleEn))
                hits.add(curatedToItem(book, source))
                if (isAuthorMatch && matchedAuthorEn.isEmpty()) matchedAuthorEn = book.authorEn
                if (isTitleOrAliasMatch && matchedTitleEn.isEmpty()) matchedTitleEn = book.titleEn
            }
        }
        for (h in extraHints) {
            val k = normalizeBookKey(h.titleEn)
            if (k.isEmpty() || !seenKeys.add(k)) continue
            val authorMatch = h.author.isNotBlank() && h.author.lowercase().contains(qLow)
            val titleMatch = h.titleZh.lowercase().contains(qLow) ||
                h.titleEn.lowercase().contains(qLow) ||
                (matchedAuthorEn.isNotEmpty() && h.author.lowercase().contains(matchedAuthorEn.lowercase()))
            if (authorMatch || titleMatch) {
                val effectiveSource = if (source == OnlineNovelSource.GUTENBERG && h.gutenbergId.isNullOrBlank()) {
                    OnlineNovelSource.WIKISOURCE
                } else {
                    source
                }
                hits.add(
                    OnlineNovelItem(
                        id = h.gutenbergId ?: "hint_${hits.size}",
                        title = h.titleEn,
                        titleZh = h.titleZh,
                        author = h.author,
                        summary = "双语名著索引 · 可展开章节目录",
                        source = effectiveSource,
                        category = "经典",
                        wikisourceRoot = h.titleEn,
                        gutenbergId = h.gutenbergId,
                    ),
                )
                if (matchedTitleEn.isEmpty() && titleMatch && matchedAuthorEn.isEmpty()) matchedTitleEn = h.titleEn
                if (hits.size >= 20) break
            }
        }

        var englishQuery = q
        if (CJK_RE.containsMatchIn(q)) {
            englishQuery = when {
                matchedAuthorEn.isNotEmpty() -> matchedAuthorEn
                matchedTitleEn.isNotEmpty() -> matchedTitleEn
                hits.isNotEmpty() -> hits.first().title
                else -> q
            }
        }
        return hits to englishQuery
    }

    internal fun decodeHtmlEntities(raw: String): String {
        var s = raw
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&lsquo;", "‘")
            .replace("&rsquo;", "’")
            .replace("&ldquo;", "“")
            .replace("&rdquo;", "”")
        s = NUM_ENTITY_RE.replace(s) { m ->
            val cp = m.groupValues[1].toIntOrNull()
            if (cp != null && cp in 32..0xFFFF) cp.toChar().toString() else ""
        }
        s = HEX_ENTITY_RE.replace(s) { m ->
            val cp = m.groupValues[1].toIntOrNull(16)
            if (cp != null && cp in 32..0xFFFF) cp.toChar().toString() else ""
        }
        return s
    }

    private suspend fun fetchAllowlistedTextWithMeta(
        initialUrl: String,
        maxBytes: Int,
        allowTruncateAtLimit: Boolean = false,
    ): FetchedText = withContext(Dispatchers.IO) {
        coroutineScope {
            val activeConnRef = AtomicReference<HttpURLConnection?>(null)
            // UNDISPATCHED 启动消除监听协程调度窗口，保证取消瞬间立即 disconnect()
            val cancelWatcher = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    runCatching { activeConnRef.getAndSet(null)?.disconnect() }
                }
            }
            try {
                var currentUrl = initialUrl
                var hops = 0
                while (true) {
                    coroutineContext.ensureActive()
                    val host = URI(currentUrl).host?.lowercase()?.trimEnd('.').orEmpty()
                    require(host in ALLOWED_HOSTS) { "不允许访问白名单以外的书源主机：$host" }
                    activeConnRef.getAndSet(null)?.disconnect()
                    val conn = openPinnedPublicHttpsConnection(
                        rawUrl = currentUrl,
                        label = "在线公版书库地址",
                        connectTimeoutMs = 15_000,
                        readTimeoutMs = 25_000,
                        userAgent = "LenaStudy/2.7 (Android)",
                    )
                    activeConnRef.set(conn)
                    // 防止 DNS/connect 期间发生取消后仍继续进入 responseCode / read 阻塞
                    coroutineContext.ensureActive()
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val loc = conn.getHeaderField("Location") ?: error("书源重定向缺少目标地址")
                        if (++hops > 3) error("书源重定向次数过多")
                        val nextUrl = URL(URL(currentUrl), loc).toString()
                        val nextUri = URI(nextUrl)
                        require(nextUri.scheme?.lowercase() == "https" && nextUri.host?.lowercase()?.trimEnd('.') in ALLOWED_HOSTS) {
                            "书源重定向目标超出公版白名单，已拦截"
                        }
                        currentUrl = nextUrl
                        continue
                    }
                    if (code !in 200..299) {
                        error("在线公版书库请求失败（HTTP $code）")
                    }
                    val out = ByteArrayOutputStream()
                    var truncated = false
                    var total = 0
                    conn.inputStream.use { ins ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val remaining = maxBytes - total
                            if (remaining <= 0) {
                                val hasMoreByte = ins.read() >= 0
                                if (allowTruncateAtLimit) {
                                    truncated = hasMoreByte
                                    break
                                }
                                if (hasMoreByte) error("书源响应超过安全体积上限")
                                break
                            }
                            val n = ins.read(buf, 0, minOf(buf.size, remaining))
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            total += n
                        }
                    }
                    return@coroutineScope FetchedText(out.toString(Charsets.UTF_8.name()), total, truncated)
                }
                @Suppress("UNREACHABLE_CODE")
                error("书源请求异常终止")
            } catch (err: CancellationException) {
                throw err
            } catch (err: IllegalArgumentException) {
                throw err
            } catch (err: IllegalStateException) {
                throw err
            } catch (_: javax.net.ssl.SSLException) {
                throw IllegalStateException("在线书库 HTTPS 证书校验失败，请检查网络环境")
            } catch (_: java.net.UnknownHostException) {
                throw IllegalStateException("无法解析在线书库域名，请检查网络连接")
            } catch (_: java.net.SocketTimeoutException) {
                throw IllegalStateException("连接在线公版书库超时，请稍后重试")
            } catch (_: Throwable) {
                coroutineContext.ensureActive()
                throw IllegalStateException("连接在线公版书库失败，请检查网络后重试")
            } finally {
                cancelWatcher.cancel()
                runCatching { activeConnRef.getAndSet(null)?.disconnect() }
            }
        }
    }

    private suspend fun fetchAllowlistedText(
        initialUrl: String,
        maxBytes: Int,
        allowTruncateAtLimit: Boolean = false,
    ): String = fetchAllowlistedTextWithMeta(initialUrl, maxBytes, allowTruncateAtLimit).text

    private fun hasCjkRelevance(query: String, candidateZh: String): Boolean {
        val q = cleanInline(query)
        val c = cleanInline(candidateZh)
        if (q.isEmpty() || c.isEmpty()) return false
        if (c.contains(q) || q.contains(c)) return true
        val qChars = q.filter { it in '\u4E00'..'\u9FFF' }.toSet()
        val cChars = c.filter { it in '\u4E00'..'\u9FFF' }.toSet()
        val overlap = cChars.count { it in qChars }
        return overlap >= minOf(2, qChars.size)
    }

    private suspend fun resolveChineseQueryViaWikidata(zhQuery: String): Pair<String, String>? {
        val clean = cleanInline(zhQuery).take(60)
        if (clean.isEmpty() || !CJK_RE.containsMatchIn(clean)) return null
        return runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val raw = fetchAllowlistedText(
                "https://www.wikidata.org/w/api.php?action=wbsearchentities&search=$encoded&language=zh&uselang=en&limit=6&format=json",
                MAX_WIKIDATA_BYTES,
            )
            StateRepository.validateJsonStructureBounds(raw)
            val root = json.parseToJsonElement(raw) as? JsonObject ?: return null
            val arr = root["search"] as? JsonArray ?: return null
            val candidates = arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val label = (obj["label"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { cleanInline(it) }?.take(80)
                    ?: return@mapNotNull null
                if (!HAS_LETTERS_RE.containsMatchIn(label)) return@mapNotNull null
                val desc = (obj["description"] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
                if (!LITERARY_DESC_RE.containsMatchIn(desc)) return@mapNotNull null
                val matchZh = ((obj["match"] as? JsonObject)?.get("text") as? JsonPrimitive)?.takeIf { it.isString }?.content
                    ?.let { cleanInline(it) }?.take(40).orEmpty()
                if (matchZh.isEmpty() || !hasCjkRelevance(clean, matchZh)) return@mapNotNull null
                label to matchZh
            }
            candidates.firstOrNull()
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }.getOrNull()
    }

    internal fun parseGutenbergOpds(xml: String, zhMap: Map<String, String> = emptyMap()): List<OnlineNovelItem> {
        val out = mutableListOf<OnlineNovelItem>()
        val seenIds = HashSet<String>()
        for (match in ENTRY_RE.findAll(xml)) {
            if (out.size >= 15) break
            val block = match.groupValues[1]
            val ebookId = ID_EBOOK_RE.find(block)?.groupValues?.getOrNull(1) ?: continue
            if (!seenIds.add(ebookId)) continue
            val title = TITLE_TAG_RE.find(block)?.groupValues?.getOrNull(1)
                ?.let { cleanInline(decodeHtmlEntities(TAG_RE.replace(it, " "))) }
                ?.take(100)
                .orEmpty()
            if (title.isBlank()) continue
            val author = AUTHOR_NAME_RE.find(block)?.groupValues?.getOrNull(1)
                ?.let { cleanInline(decodeHtmlEntities(TAG_RE.replace(it, " "))) }
                ?.take(60)
                .orEmpty()
            val titleZh = resolveTitleZh(title, zhMap)
            out.add(
                OnlineNovelItem(
                    id = ebookId,
                    title = title,
                    titleZh = titleZh,
                    author = author,
                    summary = "Project Gutenberg #$ebookId · 公版英文原著",
                    source = OnlineNovelSource.GUTENBERG,
                    wikisourceRoot = title,
                    gutenbergId = ebookId,
                ),
            )
        }
        return out
    }

    internal fun extractGutenbergParagraphs(rawText: String): List<String> {
        var text = rawText.replace("\r\n", "\n").replace("\r", "\n")
        START_MARKER_RE.find(text)?.let { m -> text = text.substring(m.range.last + 1) }
        END_MARKER_RE.find(text)?.let { m -> text = text.substring(0, m.range.first) }
        return extractCleanParagraphs(text)
    }

    private fun isBoilerplateLine(low: String): Boolean =
        low.startsWith("produced by ") ||
            low.startsWith("transcribed from ") ||
            low == "contents" ||
            low == "table of contents" ||
            low.startsWith("end of project gutenberg")

    /** 超长段落按句边界无损切分为多段（绝不静默截断丢字）。 */
    private fun splitLongParagraphLosslessly(text: String, maxLen: Int = 3600): List<String> {
        if (text.length <= maxLen) return listOf(text)
        val out = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            val remaining = text.length - start
            if (remaining <= maxLen) {
                out.add(text.substring(start).trim())
                break
            }
            val limit = start + maxLen
            var cut = -1
            for (i in limit downTo (start + maxLen / 2)) {
                val c = text[i - 1]
                if ((c == '.' || c == '!' || c == '?') && i < text.length && text[i].isWhitespace()) {
                    cut = i
                    break
                }
            }
            if (cut < 0) {
                val sp = text.lastIndexOf(' ', limit)
                cut = if (sp > start + maxLen / 2) sp else limit
            }
            // 避免拆断 UTF-16 代理对（高代理项与低代理项）
            if (cut in (start + 1) until text.length && Character.isHighSurrogate(text[cut - 1])) {
                cut--
            }
            val piece = text.substring(start, cut).trim()
            if (piece.isNotEmpty()) out.add(piece)
            start = cut
            while (start < text.length && text[start].isWhitespace()) start++
        }
        return out
    }

    /** 提取正文段落：完整保留 "Yes." / "I know." 等小说短对白并无损切分超长段，仅过滤纯分隔符、页码与制作者声明。 */
    private fun extractCleanParagraphs(sectionText: String): List<String> {
        val out = mutableListOf<String>()
        for (block in sectionText.split(PARA_SPLIT_RE)) {
            val cleaned = cleanInline(block)
            if (cleaned.length < 3 || !HAS_LETTER_RE.containsMatchIn(cleaned)) continue
            if (PAGE_OR_SEP_RE.matches(cleaned)) continue
            if (isBoilerplateLine(cleaned.lowercase())) continue
            out.addAll(splitLongParagraphLosslessly(cleaned))
        }
        return out
    }

    private fun chunkParagraphsForImport(paras: List<String>): List<List<String>> {
        val parts = mutableListOf<List<String>>()
        var cur = mutableListOf<String>()
        var curChars = 0
        for (p in paras) {
            if (cur.isNotEmpty() && (cur.size >= MAX_PARAS_PER_SECTION || curChars + p.length + 2 > MAX_IMPORT_CHARS)) {
                parts.add(cur)
                cur = mutableListOf()
                curChars = 0
            }
            cur.add(p)
            curChars += p.length + 2
        }
        if (cur.isNotEmpty()) parts.add(cur)
        return parts
    }

    /**
     * 将 Gutenberg 全文拆解为完整章节目录：
     * - 无损保留短对白、单段短章与超长段；仅跳过书首无正文句读的纯目录行；
     * - 超长单章自动按安全字数切分为上/下节，绝不静默丢段；
     * - 原文超 1.5 MiB 时按整章移除末尾可能残缺的章节并明确返回 `truncated = true` 与提示说明。
     */
    internal fun splitGutenbergDirectory(rawText: String, sourceTruncated: Boolean = false): OnlineBookDirectory {
        var text = rawText.replace("\r\n", "\n").replace("\r", "\n")
        START_MARKER_RE.find(text)?.let { m -> text = text.substring(m.range.last + 1) }
        END_MARKER_RE.find(text)?.let { m -> text = text.substring(0, m.range.first) }

        val lines = text.split('\n')
        val headings = mutableListOf<Pair<Int, String>>()
        for (i in lines.indices) {
            val trimmed = cleanInline(lines[i])
            if (trimmed.length !in 2..90) continue
            val prevBlank = i == 0 || lines[i - 1].isBlank()
            val nextBlank = i == lines.lastIndex || lines[i + 1].isBlank()
            if (!prevBlank && !nextBlank) continue
            if (CHAPTER_HEADING_RE.matches(trimmed) || (prevBlank && nextBlank && ROMAN_LINE_HEADING_RE.matches(trimmed))) {
                headings.add(i to trimmed)
            }
        }

        val chapters = mutableListOf<Pair<Int, OnlineBookChapterEntry>>()
        var hitCap = false
        val tocCutoffLine = (lines.size * 0.15).toInt().coerceAtLeast(80)

        if (headings.size >= 2) {
            for (hIdx in headings.indices) {
                val (lineStart, headingTitle) = headings[hIdx]
                val lineEnd = if (hIdx + 1 < headings.size) headings[hIdx + 1].first else lines.size
                val body = lines.subList((lineStart + 1).coerceAtMost(lineEnd), lineEnd).joinToString("\n")
                val paras = extractCleanParagraphs(body)
                if (paras.isEmpty()) continue
                // 仅跳过书首目录区里无完整句子标点的纯标题/页码项（如 "The Boy Who Lived ... 12"），保留真实短章
                val isLikelyTocEntry =
                    lineStart < tocCutoffLine &&
                        paras.size == 1 &&
                        paras[0].length < 60 &&
                        !SENTENCE_PUNCT_RE.containsMatchIn(paras[0])
                if (isLikelyTocEntry) continue

                val chunks = chunkParagraphsForImport(paras)
                for ((subIdx, chunk) in chunks.withIndex()) {
                    if (chapters.size >= MAX_CHAPTERS_PER_BOOK) {
                        hitCap = true
                        break
                    }
                    val num = chapters.size + 1
                    val partSuffix = if (chunks.size > 1) "（${subIdx + 1}/${chunks.size}）" else ""
                    chapters.add(
                        hIdx to OnlineBookChapterEntry(
                            index = num,
                            title = (headingTitle.take(56) + partSuffix),
                            pageTitle = (headingTitle.take(56) + partSuffix),
                            label = "第 $num 章 · ${headingTitle.take(44)}$partSuffix",
                            paragraphs = chunk,
                        ),
                    )
                }
                if (hitCap) break
            }
        }

        if (chapters.isNotEmpty()) {
            // 若原文触达 1.5 MiB 上限：多章时按原章号整章移除末尾可能残缺章节；仅剩 1 原章时显式标注（节选）
            val distinctOrigCount = chapters.map { it.first }.distinct().size
            val finalEntries = when {
                sourceTruncated && distinctOrigCount >= 2 -> {
                    val lastOrigIdx = chapters.last().first
                    chapters.filter { it.first != lastOrigIdx }.map { it.second }
                }
                sourceTruncated -> chapters.map { (_, ch) ->
                    ch.copy(
                        title = "${ch.title.take(50)}（节选）",
                        label = "${ch.label.take(44)}（节选）",
                    )
                }
                else -> chapters.map { it.second }
            }
            val isTrunc = sourceTruncated || hitCap
            val note = when {
                sourceTruncated && distinctOrigCount >= 2 -> "原著超过 1.5 MB 安全上限，已完整解析前 ${finalEntries.size} 节"
                sourceTruncated -> "原著超过 1.5 MB 安全上限，当前为截断节选"
                hitCap -> "原著章节较多，已列出前 ${finalEntries.size} 节"
                else -> ""
            }
            return OnlineBookDirectory(chapters = finalEntries, truncated = isTrunc, note = note)
        }

        // 回退：无标准章标时将整本段落按每节 20 段切分
        val allParas = extractCleanParagraphs(text)
        if (allParas.isEmpty()) return OnlineBookDirectory(emptyList())
        val chunkSize = 20
        val allChunks = allParas.chunked(chunkSize)
        val capped = allChunks.size > MAX_CHAPTERS_PER_BOOK
        val rawEntries = allChunks.take(MAX_CHAPTERS_PER_BOOK).mapIndexed { idx, chunk ->
            val num = idx + 1
            val preview = chunk.first().take(36).trimEnd()
            OnlineBookChapterEntry(
                index = num,
                title = "Section $num",
                pageTitle = "Section $num",
                label = "第 $num 节（${chunk.size} 段）· $preview…",
                paragraphs = chunk,
            )
        }
        val entries = when {
            sourceTruncated && rawEntries.size >= 2 -> rawEntries.dropLast(1)
            sourceTruncated -> rawEntries.map { it.copy(title = "${it.title}（节选）", label = "${it.label}（节选）") }
            else -> rawEntries
        }
        val isTrunc = sourceTruncated || capped
        val note = when {
            sourceTruncated && rawEntries.size >= 2 -> "原著超过 1.5 MB 安全上限，已完整保留前 ${entries.size} 节"
            sourceTruncated -> "原著超过 1.5 MB 安全上限，当前为截断节选"
            capped -> "原著篇幅较长，已展示前 ${entries.size} 节"
            else -> ""
        }
        return OnlineBookDirectory(chapters = entries, truncated = isTrunc, note = note)
    }

    internal fun splitGutenbergChapters(rawText: String): List<OnlineBookChapterEntry> =
        splitGutenbergDirectory(rawText, sourceTruncated = false).chapters

    internal fun extractWikisourceParagraphsWithMeta(html: String): Pair<List<String>, Boolean> {
        var cleanedHtml = WS_NOEXPORT_RE.replace(html, " ")
        cleanedHtml = STRIP_BLOCK_RE.replace(cleanedHtml, " ")
        val out = mutableListOf<String>()
        var totalChars = 0
        var truncated = false
        for (m in P_TAG_RE.findAll(cleanedHtml)) {
            val text = cleanInline(decodeHtmlEntities(TAG_RE.replace(m.groupValues[1], " ")))
            if (text.length < 3 || !HAS_LETTER_RE.containsMatchIn(text) || PAGE_OR_SEP_RE.matches(text)) continue
            if (out.size >= MAX_IMPORT_PARAS) {
                truncated = true
                break
            }
            val sep = if (out.isEmpty()) 0 else 2
            val remain = MAX_IMPORT_CHARS - totalChars - sep
            if (remain <= 0) {
                truncated = true
                break
            }
            if (text.length > remain) {
                val clipped = text.take(remain).trim()
                if (clipped.isNotEmpty()) out.add(clipped)
                totalChars = MAX_IMPORT_CHARS
                truncated = true
                break
            }
            out.add(text)
            totalChars += sep + text.length
        }
        return out to truncated
    }

    internal fun extractWikisourceParagraphs(html: String): List<String> =
        extractWikisourceParagraphsWithMeta(html).first

    private fun romanToInt(raw: String): Int? {
        val s = raw.uppercase()
        if (s.isEmpty() || s.any { it !in "IVXLCDM" }) return null
        fun v(c: Char) = when (c) {
            'I' -> 1; 'V' -> 5; 'X' -> 10; 'L' -> 50; 'C' -> 100; 'D' -> 500; 'M' -> 1000; else -> 0
        }
        var total = 0
        for (i in s.indices) {
            val cur = v(s[i])
            val next = if (i + 1 < s.length) v(s[i + 1]) else 0
            total += if (cur < next) -cur else cur
        }
        return total.takeIf { it > 0 }
    }

    internal fun extractSegmentSortNum(segment: String): Int {
        val s = cleanInline(segment)
        CHAPTER_NUM_RE.find(s)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        CHAPTER_ROMAN_RE.find(s)?.groupValues?.getOrNull(1)?.let { r -> romanToInt(r)?.let { return it } }
        BARE_ROMAN_RE.find(s)?.groupValues?.getOrNull(1)?.let { r -> romanToInt(r)?.let { return it } }
        return 99999
    }

    /** 多级自然路径比较：确保 Volume 1/Chapter 2 < Volume 2/Chapter 1 且支持裸罗马数字 /IX。 */
    internal fun compareChapterPaths(a: String, b: String, rootPrefix: String): Int {
        val relA = a.removePrefix("$rootPrefix/")
        val relB = b.removePrefix("$rootPrefix/")
        val segsA = relA.split('/').map { it.trim() }
        val segsB = relB.split('/').map { it.trim() }
        val len = maxOf(segsA.size, segsB.size)
        for (i in 0 until len) {
            val sa = segsA.getOrElse(i) { "" }
            val sb = segsB.getOrElse(i) { "" }
            if (sa == sb) continue
            val na = extractSegmentSortNum(sa)
            val nb = extractSegmentSortNum(sb)
            if (na != nb) return na.compareTo(nb)
            val cmp = sa.compareTo(sb, ignoreCase = true)
            if (cmp != 0) return cmp
        }
        return relA.compareTo(relB)
    }

    suspend fun search(
        source: OnlineNovelSource,
        query: String,
        extraHints: List<OnlineZhHint> = emptyList(),
    ): List<OnlineNovelItem> {
        val clean = cleanInline(query).take(80)
        if (clean.isEmpty()) return listCuratedBooks("全部", source)

        val zhMap = buildZhLookup(extraHints)
        val (localHits, initialEnQuery) = matchLocalBilingualBooks(clean, source, extraHints)
        var remoteQuery = initialEnQuery
        var wikidataZh = ""

        if (CJK_RE.containsMatchIn(remoteQuery)) {
            resolveChineseQueryViaWikidata(remoteQuery)?.let { (enQ, zhLabel) ->
                remoteQuery = enQ
                wikidataZh = zhLabel
                val key = normalizeBookKey(enQ)
                if (key.isNotEmpty() && !zhMap.containsKey(key)) zhMap[key] = zhLabel
            }
        }

        val out = localHits.toMutableList()
        val seenKeys = out.map { normalizeBookKey(it.title) }.toMutableSet()
        val seenIds = out.mapNotNull { it.gutenbergId }.toMutableSet()

        if (!CJK_RE.containsMatchIn(remoteQuery)) {
            val encoded = URLEncoder.encode(remoteQuery, "UTF-8")
            val remoteList = runCatching {
                when (source) {
                    OnlineNovelSource.GUTENBERG -> {
                        val xml = fetchAllowlistedText("https://www.gutenberg.org/ebooks/search.opds/?query=$encoded", MAX_SEARCH_BYTES)
                        parseGutenbergOpds(xml, zhMap)
                    }
                    OnlineNovelSource.WIKISOURCE -> {
                        val raw = fetchAllowlistedText(
                            "https://en.wikisource.org/w/api.php?action=query&list=search&srsearch=$encoded&srnamespace=0&srlimit=12&format=json",
                            MAX_SEARCH_BYTES,
                        )
                        StateRepository.validateJsonStructureBounds(raw)
                        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
                            ?: throw IllegalStateException("Wikisource 返回数据格式异常")
                        if (root["error"] != null) throw IllegalStateException("Wikisource 检索服务返回错误，请稍后重试")
                        val arr = ((root["query"] as? JsonObject)?.get("search") as? JsonArray) ?: return@runCatching emptyList()
                        arr.mapNotNull { el ->
                            val obj = el as? JsonObject ?: return@mapNotNull null
                            val fullTitle = (obj["title"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { cleanInline(it) }?.take(120)
                                ?: return@mapNotNull null
                            val rootTitle = fullTitle.substringBefore('/').trim().ifEmpty { fullTitle }
                            val pageId = runCatching { obj["pageid"]?.jsonPrimitive?.intOrNull }.getOrNull()
                            val snippet = (obj["snippet"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                                ?.let { cleanInline(decodeHtmlEntities(TAG_RE.replace(it, " "))) }
                                ?.take(140)
                                .orEmpty()
                            val zh = resolveTitleZh(rootTitle, zhMap).ifBlank {
                                if (normalizeBookKey(rootTitle) == normalizeBookKey(remoteQuery)) wikidataZh else ""
                            }
                            OnlineNovelItem(
                                id = pageId?.toString() ?: rootTitle,
                                title = rootTitle,
                                titleZh = zh,
                                author = "Wikisource",
                                summary = snippet.ifEmpty { "Wikisource 公版英文书目" },
                                source = OnlineNovelSource.WIKISOURCE,
                                wikisourceRoot = rootTitle,
                            )
                        }
                    }
                }
            }.getOrElse { err ->
                if (err is CancellationException) throw err
                if (out.isEmpty()) throw err else emptyList()
            }

            for (item in remoteList) {
                val key = normalizeBookKey(item.title)
                if (item.gutenbergId != null && item.gutenbergId in seenIds) continue
                if (!seenKeys.add(key)) continue
                item.gutenbergId?.let { seenIds.add(it) }
                val enriched = if (item.titleZh.isBlank() && wikidataZh.isNotBlank() && key == normalizeBookKey(remoteQuery)) {
                    item.copy(titleZh = wikidataZh)
                } else {
                    item
                }
                out.add(enriched)
            }
        }
        return out
    }

    /** 拉取指定书目的真实章节目录（Gutenberg 在 Default 线程拆章缓存；Wikisource 支持分页与多级自然排序）。 */
    suspend fun fetchBookChapters(item: OnlineNovelItem): OnlineBookDirectory {
        return when (item.source) {
            OnlineNovelSource.GUTENBERG -> {
                val numericId = (item.gutenbergId ?: item.id).filter { it in '0'..'9' }
                require(numericId.isNotEmpty() && numericId.length <= 8) { "无效的 Gutenberg 书籍编号" }
                synchronized(chapterCacheLock) { gutenbergChapterCache[numericId] }?.let { return it }
                val fetched = fetchAllowlistedTextWithMeta(
                    "https://www.gutenberg.org/cache/epub/$numericId/pg$numericId.txt",
                    MAX_TEXT_BYTES,
                    allowTruncateAtLimit = true,
                )
                val dir = withContext(Dispatchers.Default) {
                    coroutineContext.ensureActive()
                    splitGutenbergDirectory(fetched.text, sourceTruncated = fetched.truncated)
                }
                require(dir.chapters.isNotEmpty()) { "未能从该 Gutenberg 电子书提取有效英文正文" }
                synchronized(chapterCacheLock) { gutenbergChapterCache[numericId] = dir }
                dir
            }
            OnlineNovelSource.WIKISOURCE -> {
                val cleanRoot = cleanInline((item.wikisourceRoot.ifBlank { item.title }).substringBefore('/')).take(140)
                require(cleanRoot.isNotEmpty()) { "无效的 Wikisource 书目标题" }
                val encodedPrefix = URLEncoder.encode("$cleanRoot/", "UTF-8")
                val collected = LinkedHashSet<String>()
                var apcontinue: String? = null
                var totalBytes = 0
                var truncated = false

                for (page in 0 until MAX_TOC_PAGES) {
                    coroutineContext.ensureActive()
                    val remainBytes = minOf(MAX_SEARCH_BYTES, MAX_TOC_TOTAL_BYTES - totalBytes)
                    if (remainBytes <= 1024) {
                        truncated = true
                        break
                    }
                    val contParam = apcontinue?.let { "&apcontinue=${URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
                    val fetched = fetchAllowlistedTextWithMeta(
                        "https://en.wikisource.org/w/api.php?action=query&list=allpages&apprefix=$encodedPrefix&apnamespace=0&aplimit=100$contParam&format=json",
                        remainBytes,
                    )
                    totalBytes += fetched.byteLength
                    StateRepository.validateJsonStructureBounds(fetched.text)
                    val root = runCatching { json.parseToJsonElement(fetched.text) }.getOrNull() as? JsonObject
                        ?: throw IllegalStateException("Wikisource 目录返回格式异常")
                    if (root["error"] != null) {
                        throw IllegalStateException("Wikisource 章节目录接口返回错误，请稍后重试")
                    }
                    val arr = ((root["query"] as? JsonObject)?.get("allpages") as? JsonArray) ?: JsonArray(emptyList())
                    for (el in arr) {
                        val obj = el as? JsonObject ?: continue
                        val t = (obj["title"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { cleanInline(it) } ?: continue
                        if (!t.startsWith("$cleanRoot/")) continue
                        val sub = t.removePrefix("$cleanRoot/")
                        if (sub.isNotBlank() && !SKIP_SUBPAGE_RE.matches(sub)) collected.add(t)
                    }
                    val nextCont = ((root["continue"] as? JsonObject)?.get("apcontinue") as? JsonPrimitive)
                        ?.takeIf { it.isString }?.content.orEmpty()
                    if (nextCont.isEmpty()) {
                        apcontinue = null
                        break
                    }
                    apcontinue = nextCont
                    if (page == MAX_TOC_PAGES - 1) truncated = true
                }

                if (collected.isEmpty()) {
                    OnlineBookDirectory(
                        chapters = listOf(OnlineBookChapterEntry(index = 1, title = cleanRoot, pageTitle = cleanRoot, label = "全文阅读")),
                        truncated = false,
                    )
                } else {
                    val sorted = collected.sortedWith { a, b -> compareChapterPaths(a, b, cleanRoot) }
                    val entries = sorted.mapIndexed { idx, pageTitle ->
                        val sub = pageTitle.removePrefix("$cleanRoot/")
                        OnlineBookChapterEntry(
                            index = idx + 1,
                            title = sub,
                            pageTitle = pageTitle,
                            label = "第 ${idx + 1} 章 · $sub",
                        )
                    }
                    OnlineBookDirectory(
                        chapters = entries,
                        truncated = truncated,
                        note = if (truncated) "本书章节较多，已列出前 ${entries.size} 节" else "",
                    )
                }
            }
        }
    }

    suspend fun fetchChapterContent(item: OnlineNovelItem, entry: OnlineBookChapterEntry): OnlineNovelChapter {
        val displayPrefix = item.titleZh.ifBlank { item.title }
        val finalTitle = "$displayPrefix · ${entry.label}".take(100)
        entry.paragraphs?.takeIf { it.isNotEmpty() }?.let { cachedParas ->
            return OnlineNovelChapter(title = finalTitle, paragraphs = cachedParas)
        }
        val encodedTitle = URLEncoder.encode(entry.pageTitle, "UTF-8")
        val raw = fetchAllowlistedText(
            "https://en.wikisource.org/w/api.php?action=parse&page=$encodedTitle&prop=text&format=json",
            MAX_TEXT_BYTES,
        )
        StateRepository.validateJsonStructureBounds(raw)
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
            ?: throw IllegalStateException("Wikisource 返回格式异常")
        if (root["error"] != null) {
            error("未能读取该 Wikisource 章节正文，请尝试其他章节")
        }
        val html = (((root["parse"] as? JsonObject)?.get("text") as? JsonObject)?.get("*") as? JsonPrimitive)
            ?.takeIf { it.isString }?.content
            ?: error("未能读取该 Wikisource 章节正文")
        val (paras, truncated) = extractWikisourceParagraphsWithMeta(html)
        require(paras.isNotEmpty()) { "该章节缺少足够的英文正文段落，请尝试其他章节" }
        // 截断标注前先按 72 字限长，确保入库 80 字标题上限下（节选）绝不被裁掉
        val resolvedTitle = if (truncated) "${finalTitle.take(72)}（节选）" else finalTitle.take(78)
        return OnlineNovelChapter(title = resolvedTitle, paragraphs = paras, truncated = truncated)
    }

    suspend fun fetchChapter(item: OnlineNovelItem): OnlineNovelChapter {
        val dir = fetchBookChapters(item)
        return fetchChapterContent(item, dir.chapters.first())
    }

    /** 按句边界无损拆分超长英文段落，避免 AI 翻译截断丢字。 */
    fun splitParagraphForTranslation(text: String, maxChars: Int = 1500): List<String> {
        val clean = cleanInline(text)
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= maxChars) return listOf(clean)
        return splitLongParagraphLosslessly(clean, maxLen = maxChars)
    }

    fun parseNumberedTranslationBatch(reply: String, expected: Int): List<String>? {
        val matches = MARKER_RE.findAll(reply).toList()
        if (matches.size != expected) return null
        val out = MutableList<String?>(expected) { null }
        for (i in matches.indices) {
            val m = matches[i]
            val idx = m.groupValues[1].toIntOrNull() ?: return null
            if (idx != i || out[idx] != null) return null
            val start = m.range.last + 1
            val end = matches.getOrNull(i + 1)?.range?.first ?: reply.length
            val value = cleanInline(reply.substring(start, end))
            if (value.isEmpty()) return null
            out[idx] = value
        }
        return out.map { it ?: return null }
    }
}
