package com.lena.study.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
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

data class OnlineNovelItem(
    val id: String,
    val title: String,
    val author: String,
    val summary: String,
    val source: OnlineNovelSource,
)

data class OnlineNovelChapter(
    val title: String,
    val paragraphs: List<String>,
)

/**
 * 合规公版在线英文小说动态检索与拉取仓库：
 * - 仅直连白名单 HTTPS 公版书源（`www.gutenberg.org` / `en.wikisource.org`）；
 * - 复用 `openPinnedPublicHttpsConnection` 消除 DNS Rebinding TOCTOU；
 * - 严格有界流式读取（搜索 1 MB / 正文 1.5 MB），零明文、零未授权第三方爬虫。
 */
object OnlineNovelRepository {
    private val ALLOWED_HOSTS = setOf("www.gutenberg.org", "en.wikisource.org")
    private const val MAX_SEARCH_BYTES = 1024 * 1024
    private const val MAX_TEXT_BYTES = 1_536 * 1024
    private const val MAX_ONLINE_PARAS = 120
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val CTRL_BIDI_RE = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F\\u200E\\u200F\\u061C\\u202A-\\u202E\\u2066-\\u2069]")
    private val WS_RE = Regex("\\s+")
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
    private val HAS_LETTERS_RE = Regex("[A-Za-z]{3}")
    private val MARKER_RE = Regex("\\[\\[\\s*\\[?\\s*(\\d+)\\s*\\]?\\s*\\]\\]")
    private val NUM_ENTITY_RE = Regex("&#(\\d+);")
    private val HEX_ENTITY_RE = Regex("&#x([0-9a-fA-F]+);", RegexOption.IGNORE_CASE)

    private fun cleanInline(raw: String): String =
        raw.replace(CTRL_BIDI_RE, "").replace(WS_RE, " ").trim()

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

    private suspend fun fetchAllowlistedText(
        initialUrl: String,
        maxBytes: Int,
        allowTruncateAtLimit: Boolean = false,
    ): String = withContext(Dispatchers.IO) {
        val activeConnRef = AtomicReference<HttpURLConnection?>(null)
        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) runCatching { activeConnRef.get()?.disconnect() }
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
                conn.inputStream.use { ins ->
                    val buf = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        coroutineContext.ensureActive()
                        val remaining = maxBytes - total
                        if (remaining <= 0) {
                            if (allowTruncateAtLimit) break
                            if (ins.read() >= 0) error("书源响应超过安全体积上限")
                            break
                        }
                        val n = ins.read(buf, 0, minOf(buf.size, remaining))
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        total += n
                    }
                }
                return@withContext out.toString(Charsets.UTF_8.name())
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
            throw IllegalStateException("连接在线公版书库失败，请检查网络后重试")
        } finally {
            cancelHandle?.dispose()
            runCatching { activeConnRef.getAndSet(null)?.disconnect() }
        }
    }

    internal fun parseGutenbergOpds(xml: String): List<OnlineNovelItem> {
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
            out.add(
                OnlineNovelItem(
                    id = ebookId,
                    title = title,
                    author = author,
                    summary = "Project Gutenberg #$ebookId · 公版英文原著",
                    source = OnlineNovelSource.GUTENBERG,
                ),
            )
        }
        return out
    }

    internal fun extractGutenbergParagraphs(rawText: String): List<String> {
        var text = rawText.replace("\r\n", "\n").replace("\r", "\n")
        START_MARKER_RE.find(text)?.let { m ->
            text = text.substring(m.range.last + 1)
        }
        END_MARKER_RE.find(text)?.let { m ->
            text = text.substring(0, m.range.first)
        }
        val out = mutableListOf<String>()
        var totalChars = 0
        for (block in text.split(Regex("\\n\\s*\\n+"))) {
            if (out.size >= MAX_ONLINE_PARAS) break
            val cleaned = cleanInline(block)
            if (cleaned.length < 30 || !HAS_LETTERS_RE.containsMatchIn(cleaned)) continue
            // 跳过 Gutenberg 常见封面/制作者/纯目录行
            val low = cleaned.lowercase()
            if (low.startsWith("produced by ") || low.startsWith("transcribed from ") || low.startsWith("contents")) continue
            val remain = MAX_IMPORT_CHARS - totalChars
            if (remain <= 30) break
            val clipped = cleaned.take(remain)
            out.add(clipped)
            totalChars += clipped.length + 1
        }
        return out
    }

    internal fun extractWikisourceParagraphs(html: String): List<String> {
        var cleanedHtml = WS_NOEXPORT_RE.replace(html, " ")
        cleanedHtml = STRIP_BLOCK_RE.replace(cleanedHtml, " ")
        val out = mutableListOf<String>()
        var totalChars = 0
        for (m in P_TAG_RE.findAll(cleanedHtml)) {
            if (out.size >= MAX_ONLINE_PARAS) break
            val text = cleanInline(decodeHtmlEntities(TAG_RE.replace(m.groupValues[1], " ")))
            if (text.length < 20 || !HAS_LETTERS_RE.containsMatchIn(text)) continue
            val remain = MAX_IMPORT_CHARS - totalChars
            if (remain <= 20) break
            val clipped = text.take(remain)
            out.add(clipped)
            totalChars += clipped.length + 1
        }
        return out
    }

    suspend fun search(source: OnlineNovelSource, query: String): List<OnlineNovelItem> {
        val clean = cleanInline(query).take(80)
        if (clean.isEmpty()) return emptyList()
        val encoded = URLEncoder.encode(clean, "UTF-8")
        return when (source) {
            OnlineNovelSource.GUTENBERG -> {
                val xml = fetchAllowlistedText("https://www.gutenberg.org/ebooks/search.opds/?query=$encoded", MAX_SEARCH_BYTES)
                parseGutenbergOpds(xml)
            }
            OnlineNovelSource.WIKISOURCE -> {
                val raw = fetchAllowlistedText(
                    "https://en.wikisource.org/w/api.php?action=query&list=search&srsearch=$encoded&srnamespace=0&srlimit=12&format=json",
                    MAX_SEARCH_BYTES,
                )
                StateRepository.validateJsonStructureBounds(raw)
                val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
                    ?: throw IllegalStateException("Wikisource 返回数据格式异常")
                val arr = ((root["query"] as? JsonObject)?.get("search") as? JsonArray) ?: return emptyList()
                arr.mapNotNull { el ->
                    val obj = el as? JsonObject ?: return@mapNotNull null
                    val title = (obj["title"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { cleanInline(it) }?.take(100)
                        ?: return@mapNotNull null
                    val pageId = runCatching { obj["pageid"]?.jsonPrimitive?.intOrNull }.getOrNull()
                    val snippet = (obj["snippet"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                        ?.let { cleanInline(decodeHtmlEntities(TAG_RE.replace(it, " "))) }
                        ?.take(140)
                        .orEmpty()
                    OnlineNovelItem(
                        id = pageId?.toString() ?: title,
                        title = title,
                        author = "Wikisource",
                        summary = snippet.ifEmpty { "Wikisource 公版英文章节" },
                        source = OnlineNovelSource.WIKISOURCE,
                    )
                }
            }
        }
    }

    suspend fun fetchChapter(item: OnlineNovelItem): OnlineNovelChapter {
        return when (item.source) {
            OnlineNovelSource.GUTENBERG -> {
                val numericId = item.id.filter { it in '0'..'9' }
                require(numericId.isNotEmpty() && numericId.length <= 8) { "无效的 Gutenberg 书籍编号" }
                val raw = fetchAllowlistedText(
                    "https://www.gutenberg.org/cache/epub/$numericId/pg$numericId.txt",
                    MAX_TEXT_BYTES,
                    allowTruncateAtLimit = true,
                )
                val paras = extractGutenbergParagraphs(raw)
                require(paras.isNotEmpty()) { "未能从该 Gutenberg 电子书提取有效英文正文" }
                OnlineNovelChapter(title = item.title, paragraphs = paras)
            }
            OnlineNovelSource.WIKISOURCE -> {
                val encodedTitle = URLEncoder.encode(item.title, "UTF-8")
                val raw = fetchAllowlistedText(
                    "https://en.wikisource.org/w/api.php?action=parse&page=$encodedTitle&prop=text&format=json",
                    MAX_TEXT_BYTES,
                )
                StateRepository.validateJsonStructureBounds(raw)
                val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
                    ?: throw IllegalStateException("Wikisource 返回格式异常")
                val html = (((root["parse"] as? JsonObject)?.get("text") as? JsonObject)?.get("*") as? JsonPrimitive)
                    ?.takeIf { it.isString }?.content
                    ?: error("未能读取该 Wikisource 章节正文")
                val paras = extractWikisourceParagraphs(html)
                require(paras.isNotEmpty()) { "该页面缺少足够的英文正文段落，请选择具体章节" }
                OnlineNovelChapter(title = item.title, paragraphs = paras)
            }
        }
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
            val value = cleanInline(reply.substring(start, end)).take(1800)
            if (value.isEmpty()) return null
            out[idx] = value
        }
        return out.map { it ?: return null }
    }
}
