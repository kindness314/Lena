package com.lena.study.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection

const val VOICE_TURN_LIMIT = 20
const val VOICE_DRAFT_LIMIT = 1500
const val VOICE_HINT_LIMIT = 240
const val VOICE_RECORDING_SECONDS = 60
const val VOICE_AUDIO_MAX_BYTES = 8 * 1024 * 1024
const val VOICE_AUDIO_CACHE_ENTRIES = 12
const val VOICE_AUDIO_CACHE_BYTES = 8 * 1024 * 1024
const val VOICE_SLIDE_CANCEL_PX = 64f

private const val LENA_VOICE_SYSTEM_PROMPT =
    "You are Lena, a warm English conversation partner. Reply naturally in clear English in 2-4 sentences. " +
        "Keep the conversation moving with a gentle follow-up question when it fits. " +
        "Correct major mistakes briefly only when helpful, without lecturing."

private val voiceJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

@Serializable
data class VoiceConfig(
    val baseUrl: String = "",
    val chatModel: String = "gpt-4o-mini",
    val sttModel: String = "whisper-1",
    val ttsModel: String = "tts-1",
    val voice: String = "alloy",
    val persistToken: Boolean = true,
    val sttSource: String = "device", // "device"（本机语音转文字）| "provider"（供应商 /audio/transcriptions）
    val autoSendAfterStt: Boolean = true, // 转写完成后自动发给 AI 对话
    val replyTtsSource: String = "local", // "local"（本地 Kokoro/系统朗读）| "provider"（供应商 /audio/speech）
) {
    fun isConfigured(): Boolean = baseUrl.isNotBlank() && chatModel.isNotBlank()
}

data class VoiceChatMessage(
    val role: String,
    val content: String,
)

data class VoiceChatReply(
    val text: String,
    val cachedTokens: Int? = null,
    val truncated: Boolean = false,
)

data class VoiceAudioClip(
    val bytes: ByteArray,
    val mimeType: String = "audio/mpeg",
)

data class VoiceAudioCacheStats(
    val hits: Int = 0,
    val misses: Int = 0,
    val coalesced: Int = 0,
    val entries: Int = 0,
    val bytes: Int = 0,
)

class VoiceProviderException(message: String, val httpStatus: Int? = null) : RuntimeException(message)

/** 判断主机是否为本机回环或局域网私有地址（严格拒绝八进制 IPv4 歧义与公网 IPv6 误判）。 */
fun isPrivateOrLoopbackHost(host: String): Boolean {
    val clean = host.trim().lowercase().removePrefix("[").removeSuffix("]")
    if (clean == "localhost" || clean.endsWith(".local") || clean == "::1") return true
    if (clean.contains(':')) {
        val firstHextet = clean.substringBefore(':')
        if (firstHextet.length != 4) return false
        val v = firstHextet.toIntOrNull(16) ?: return false
        // fc00::/7 (0xfc00..0xfdff) 与 fe80::/10 (0xfe80..0xfebf)
        return (v in 0xFC00..0xFDFF) || (v in 0xFE80..0xFEBF)
    }
    val parts = clean.split('.')
    if (parts.size == 4) {
        // 拒绝前导零（防八进制解析 0127.0.0.1 -> 公网 87.0.0.1 绕过）
        if (parts.any { it.isEmpty() || (it.length > 1 && it.startsWith('0')) || !it.all { ch -> ch in '0'..'9' } }) {
            return false
        }
        val nums = parts.map { it.toIntOrNull() ?: return false }
        if (nums.any { it !in 0..255 }) return false
        val (a, b, _, _) = nums
        if (a == 127 || a == 10) return true
        if (a == 192 && b == 168) return true
        if (a == 172 && b in 16..31) return true
        if (a == 169 && b == 254) return true
    }
    return false
}

private fun isLinkLocalMetadataHost(host: String): Boolean {
    val clean = host.trim().lowercase().removePrefix("[").removeSuffix("]").trimEnd('.')
    if (clean.isEmpty()) return true
    if (clean == "0.0.0.0" || clean == "::" || clean == "metadata.google.internal") return true
    if (clean.contains(':')) {
        val noZone = clean.substringBefore('%')
        if (noZone == "fd00:ec2::254") return true
        val first = noZone.substringBefore(':')
        val v = first.toIntOrNull(16)
        if (v != null && v in 0xFE80..0xFEBF) return true
        if (noZone.contains("169.254.") || noZone.contains("a9fe:")) return true
        return false
    }
    // 拦截非规范 IPv4（单整数如 2852039166、十六进制 0xa9fea9fe、八进制 0251.0376.x.x 等）及 0/8、169.254/16
    if (clean.all { it in '0'..'9' } || clean.startsWith("0x")) {
        val numeric = if (clean.startsWith("0x")) clean.drop(2).toLongOrNull(16) else clean.toLongOrNull()
        if (numeric != null && numeric in 0L..0xFFFFFFFFL) {
            val a = ((numeric ushr 24) and 0xFFL).toInt()
            val b = ((numeric ushr 16) and 0xFFL).toInt()
            if (a == 0 || a >= 224 || (a == 169 && b == 254)) return true
        }
    }
    val parts = clean.split('.')
    if (parts.size in 2..4 && parts.all { p -> p.isNotEmpty() && (p.all { it in '0'..'9' } || p.startsWith("0x")) }) {
        val parsed = parts.map { p ->
            when {
                p.startsWith("0x") -> p.drop(2).toLongOrNull(16)
                p.length > 1 && p.startsWith('0') -> p.toLongOrNull(8)
                else -> p.toLongOrNull(10)
            }
        }
        val a = parsed.getOrNull(0) ?: return false
        val b = parsed.getOrNull(1) ?: 0L
        if (a == 0L || a >= 224L) return true
        if (a == 169L && (b == 254L || (parts.size == 2 && ((b ushr 16) and 0xFFL) == 254L))) return true
    }
    return false
}

/**
 * 校验并规范化语音供应商地址：公网地址强制 https://，仅本机/局域网私有地址允许 http://，
 * 拒绝凭据嵌入（含空 @）、链路本地元数据段（169.254/16）、路径穿越 `..`、查询参数、锚点、非法协议或缺失主机。
 */
fun normalizeVoiceBaseUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) throw VoiceProviderException("请填写 API 基础地址。")
    if (trimmed.length > 2048) throw VoiceProviderException("API 基础地址过长。")
    if (trimmed.any { it.isWhitespace() || it.code < 0x20 || it.code == 0x7F }) {
        throw VoiceProviderException("API 基础地址不能包含空格或控制字符。")
    }
    val uri = runCatching { URI(trimmed) }.getOrElse {
        throw VoiceProviderException("请填写有效的 HTTP 或 HTTPS API 基础地址。")
    }
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") {
        throw VoiceProviderException("API 基础地址仅支持 http:// 或 https:// 协议。")
    }
    if (uri.rawUserInfo != null || uri.rawAuthority.orEmpty().contains('@') || uri.rawQuery != null || uri.rawFragment != null) {
        throw VoiceProviderException("API 基础地址不能包含用户名密码、查询参数或 # 锚点。")
    }
    val host = uri.host?.lowercase()
    if (host.isNullOrBlank()) {
        throw VoiceProviderException("API 基础地址缺少有效主机名或 IP。")
    }
    if (isLinkLocalMetadataHost(host)) {
        throw VoiceProviderException("出于安全限制，不允许连接链路本地或元数据地址（169.254.x.x）。")
    }
    if (scheme == "http" && !isPrivateOrLoopbackHost(host)) {
        throw VoiceProviderException("公网 API 地址必须使用 https:// 协议，http:// 仅允许用于本机或局域网服务。")
    }
    if (uri.port != -1 && uri.port !in 1..65535) {
        throw VoiceProviderException("API 基础地址端口无效。")
    }
    val rawPath = uri.rawPath ?: ""
    val decodedPath = uri.path ?: ""
    val hasBadRawSegment = rawPath.split('/').any { seg ->
        val low = seg.lowercase()
        low == ".." || low == "." || low.contains("%2e") || low.contains("%2f") || low.contains("%5c") || low.contains("%25")
    }
    val hasBadDecodedSegment = decodedPath.split('/').any { seg -> seg == ".." || seg == "." }
    if (hasBadRawSegment || hasBadDecodedSegment) {
        throw VoiceProviderException("API 基础地址路径不能包含目录穿越片段。")
    }
    val path = rawPath.trimEnd('/')
    val portPart = if (uri.port != -1) ":${uri.port}" else ""
    return "$scheme://$host$portPart$path"
}

fun voiceOriginOf(baseUrl: String): String {
    return runCatching {
        val uri = URI(normalizeVoiceBaseUrl(baseUrl))
        val portPart = if (uri.port != -1) ":${uri.port}" else ""
        "${uri.scheme.lowercase()}://${uri.host}$portPart"
    }.getOrDefault(baseUrl)
}

fun validateVoiceBearerToken(raw: String): String {
    val clean = raw.trim()
    if (clean.isEmpty()) return ""
    val valid = clean.all { ch -> ch.code in 0x21..0x7E }
    if (!valid) throw VoiceProviderException("访问令牌包含无效字符，请检查是否误粘了空格或换行。")
    return clean
}

fun normalizeVoiceHint(raw: String?): String? {
    val clean = raw.orEmpty().trim().replace(Regex("\\s+"), " ").take(VOICE_HINT_LIMIT).trim()
    return clean.ifEmpty { null }
}

fun voiceSlideCancels(startY: Float, currentY: Float, thresholdPx: Float = VOICE_SLIDE_CANCEL_PX): Boolean =
    startY - currentY >= thresholdPx

fun mapVoiceHttpError(status: Int): String = when (status) {
    400 -> "请求参数不被供应商接受（HTTP 400），请检查模型名称与音频格式。"
    401 -> "访问令牌无效或已过期（HTTP 401），请重新核对令牌。"
    403 -> "当前令牌没有访问此接口或模型的权限（HTTP 403）。"
    404 -> "未找到接口或模型（HTTP 404），请检查 API 基础地址和模型名称。"
    413 -> "录音文件超过供应商大小限制（HTTP 413），请缩短单次录音时长。"
    429 -> "请求频率或额度已达上限（HTTP 429），请检查用量或稍后重试。"
    in 500..599 -> "供应商服务暂时异常（HTTP $status），请稍后重试。"
    else -> "供应商返回错误状态（HTTP $status），请检查配置或稍后重试。"
}

/** 固定 20 轮上限的口语会话历史管理（保留完整前缀以便供应商命中提示词缓存）。 */
class VoiceConversation(val limit: Int = VOICE_TURN_LIMIT) {
    private val history = mutableListOf<Pair<String, String>>()
    private var targetWords: List<String> = emptyList()

    val turnCount: Int
        get() = history.size

    val full: Boolean
        get() = history.size >= limit

    fun setTargetWords(words: List<String>) {
        targetWords = words.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(5)
    }

    fun targetWords(): List<String> = targetWords

    fun turns(): List<Pair<String, String>> = history.toList()

    fun request(userText: String): List<VoiceChatMessage> {
        val clean = userText.trim()
        if (clean.isEmpty()) throw VoiceProviderException("请输入或录一句英文再发送。")
        if (full) throw VoiceProviderException("已达 $limit 轮上限，请点击「新对话」继续练习。")
        val sysPrompt = if (targetWords.isEmpty()) {
            LENA_VOICE_SYSTEM_PROMPT
        } else {
            "$LENA_VOICE_SYSTEM_PROMPT When it fits naturally, weave 1-2 of these target words into your replies and invite the learner to use them: ${targetWords.joinToString(", ")}."
        }
        val msgs = mutableListOf(VoiceChatMessage("system", sysPrompt))
        for ((u, a) in history) {
            msgs.add(VoiceChatMessage("user", u))
            msgs.add(VoiceChatMessage("assistant", a))
        }
        msgs.add(VoiceChatMessage("user", clean))
        return msgs
    }

    fun append(userText: String, assistantText: String) {
        if (full) return
        history.add(userText.trim() to assistantText.trim())
    }

    fun clear() {
        history.clear()
    }
}

/** 语音合成内存 LRU 缓存（12 条 / 8 MB）+ 并发请求合并。 */
class VoiceAudioCache(
    private val maxEntries: Int = VOICE_AUDIO_CACHE_ENTRIES,
    private val maxBytes: Int = VOICE_AUDIO_CACHE_BYTES,
) {
    private val mutex = Mutex()
    private val entries = LinkedHashMap<String, VoiceAudioClip>(16, 0.75f, true)
    private val inflight = mutableMapOf<String, CompletableDeferred<VoiceAudioClip>>()
    private var totalBytes = 0
    private var generation = 0L
    private var hits = 0
    private var misses = 0
    private var coalesced = 0

    suspend fun get(key: String, loader: suspend () -> VoiceAudioClip): VoiceAudioClip {
        var existingDeferred: CompletableDeferred<VoiceAudioClip>? = null
        var createdDeferred: CompletableDeferred<VoiceAudioClip>? = null
        var startGen = 0L

        mutex.withLock {
            entries[key]?.let { hit ->
                hits++
                return hit
            }
            val pending = inflight[key]
            if (pending != null) {
                coalesced++
                existingDeferred = pending
            } else {
                misses++
                startGen = generation
                val d = CompletableDeferred<VoiceAudioClip>()
                inflight[key] = d
                createdDeferred = d
            }
        }

        existingDeferred?.let { return it.await() }

        val owned = createdDeferred!!
        return try {
            val clip = loader()
            mutex.withLock {
                if (inflight[key] === owned) inflight.remove(key)
                if (generation == startGen && clip.bytes.size <= maxBytes) {
                    putLocked(key, clip)
                }
            }
            owned.complete(clip)
            clip
        } catch (err: Throwable) {
            withContext(NonCancellable) {
                mutex.withLock {
                    if (inflight[key] === owned) inflight.remove(key)
                }
            }
            owned.completeExceptionally(err)
            throw err
        }
    }

    private fun putLocked(key: String, clip: VoiceAudioClip) {
        entries.remove(key)?.let { old -> totalBytes -= old.bytes.size }
        entries[key] = clip
        totalBytes += clip.bytes.size
        val iter = entries.entries.iterator()
        while ((entries.size > maxEntries || totalBytes > maxBytes) && iter.hasNext()) {
            val eldest = iter.next()
            if (eldest.key == key) continue
            totalBytes -= eldest.value.bytes.size
            iter.remove()
        }
    }

    suspend fun discardPending() {
        mutex.withLock {
            inflight.clear()
        }
    }

    suspend fun clear() {
        mutex.withLock {
            generation++
            entries.clear()
            inflight.clear()
            totalBytes = 0
        }
    }

    suspend fun stats(): VoiceAudioCacheStats = mutex.withLock {
        VoiceAudioCacheStats(
            hits = hits,
            misses = misses,
            coalesced = coalesced,
            entries = entries.size,
            bytes = totalBytes,
        )
    }
}

data class VoiceHttpRequest(
    val url: String,
    val method: String = "POST",
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray = ByteArray(0),
    val connectTimeoutMs: Int = 15_000,
    val readTimeoutMs: Int = 35_000,
    val maxResponseBytes: Int = VOICE_AUDIO_MAX_BYTES,
)

data class VoiceHttpResponse(
    val status: Int,
    val contentType: String,
    val body: ByteArray,
)

interface VoiceTransport {
    suspend fun execute(request: VoiceHttpRequest): VoiceHttpResponse
}

class HttpVoiceTransport : VoiceTransport {
    companion object {
        private val httpExecutor = Executors.newCachedThreadPool { r ->
            Thread(r, "lena-voice-http").apply { isDaemon = true }
        }
    }

    override suspend fun execute(request: VoiceHttpRequest): VoiceHttpResponse = suspendCancellableCoroutine { cont ->
        val connRef = AtomicReference<HttpURLConnection?>(null)
        val connLock = Any()
        val cancelled = AtomicBoolean(false)

        // invokeOnCancellation 在协程取消瞬间同步触发（不等阻塞线程返回），立即标记取消并在独立线程 disconnect() 打断阻塞 socket
        cont.invokeOnCancellation {
            cancelled.set(true)
            val toClose = synchronized(connLock) { connRef.getAndSet(null) }
            if (toClose != null) {
                Thread({ runCatching { toClose.disconnect() } }, "lena-http-cancel").apply { isDaemon = true }.start()
            }
        }

        // 显式实现 Runnable 避免 Java SAM + finally/runCatching 触发 Kotlin 2.1.10 编译器死循环（KT-74242）
        val task = object : Runnable {
            override fun run() {
                try {
                    if (cancelled.get() || !cont.isActive) return
                    val uri = URI(request.url)
                    val scheme = uri.scheme?.lowercase() ?: throw VoiceProviderException("API 基础地址协议无效。")
                    val originalHost = uri.host?.trim()?.lowercase()?.removePrefix("[")?.removeSuffix("]")?.trimEnd('.')
                        ?: throw VoiceProviderException("API 基础地址缺少有效主机名。")
                    val resolved = InetAddress.getAllByName(originalHost)
                    if (cancelled.get() || !cont.isActive) return
                    if (resolved.isEmpty() || resolved.any { isMetadataOrForbiddenVoiceAddress(it) }) {
                        throw VoiceProviderException("目标地址解析到链路本地、元数据或受限网段，已拒绝连接。")
                    }
                    val pinnedAddr = resolved.first()
                    val ipLiteral = pinnedAddr.hostAddress?.substringBefore('%')
                        ?: throw VoiceProviderException("无法确定目标服务器 IP。")
                    val pinnedHost = if (pinnedAddr is Inet6Address) "[$ipLiteral]" else ipLiteral
                    val pathPart = uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
                    val filePart = if (uri.rawQuery != null) "$pathPart?${uri.rawQuery}" else pathPart
                    val pinnedUrl = URL(scheme, pinnedHost, uri.port, filePart)
                    val defaultPort = if (scheme == "https") 443 else 80
                    val hostForHeader = if (originalHost.contains(':')) "[$originalHost]" else originalHost
                    val hostHeader = if (uri.port > 0 && uri.port != defaultPort) "$hostForHeader:${uri.port}" else hostForHeader
                    val conn = (pinnedUrl.openConnection() as HttpURLConnection).apply {
                        requestMethod = request.method
                        connectTimeout = request.connectTimeoutMs
                        readTimeout = request.readTimeoutMs
                        // 禁止自动重定向，避免携带 Bearer Token 跳转到非预期源站
                        instanceFollowRedirects = false
                        useCaches = false
                        doInput = true
                        setRequestProperty("Host", hostHeader)
                        if (this is HttpsURLConnection) {
                            val defaultVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
                            sslSocketFactory = PinnedHostSniSocketFactory(HttpsURLConnection.getDefaultSSLSocketFactory(), originalHost)
                            hostnameVerifier = HostnameVerifier { _, session -> defaultVerifier.verify(originalHost, session) }
                        }
                        for ((k, v) in request.headers) {
                            setRequestProperty(k, v)
                        }
                        if (request.body.isNotEmpty()) {
                            doOutput = true
                            setFixedLengthStreamingMode(request.body.size)
                        }
                    }
                    synchronized(connLock) {
                        if (cancelled.get() || !cont.isActive) {
                            try { conn.disconnect() } catch (_: Throwable) {}
                            return
                        }
                        connRef.set(conn)
                    }
                    // 先显式 connect() 并立即复核 cancelled，避免在连接建立瞬间与 disconnect 竞态后继续发送 body
                    conn.connect()
                    if (cancelled.get() || !cont.isActive) {
                        try { conn.disconnect() } catch (_: Throwable) {}
                        return
                    }
                    if (request.body.isNotEmpty()) {
                        conn.outputStream.use { os ->
                            if (cancelled.get() || !cont.isActive) {
                                try { conn.disconnect() } catch (_: Throwable) {}
                                return
                            }
                            var off = 0
                            while (off < request.body.size) {
                                if (cancelled.get() || !cont.isActive) {
                                    try { conn.disconnect() } catch (_: Throwable) {}
                                    return
                                }
                                val chunk = minOf(16 * 1024, request.body.size - off)
                                os.write(request.body, off, chunk)
                                off += chunk
                            }
                            if (cancelled.get() || !cont.isActive) {
                                try { conn.disconnect() } catch (_: Throwable) {}
                                return
                            }
                            os.flush()
                        }
                    }
                    if (cancelled.get() || !cont.isActive) return
                    val code = conn.responseCode
                    if (cancelled.get() || !cont.isActive) return
                    if (code in 300..399) {
                        throw VoiceProviderException("供应商返回了重定向（HTTP $code），为保护令牌已拦截，请填写最终 API 地址。", code)
                    }
                    val ct = conn.contentType.orEmpty()
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val bytes = if (stream != null) readBounded(stream, request.maxResponseBytes, cancelled) else ByteArray(0)
                    if (!cancelled.get() && cont.isActive) {
                        cont.resume(VoiceHttpResponse(code, ct, bytes))
                    }
                } catch (err: CancellationException) {
                    if (cont.isActive) cont.resumeWithException(err)
                } catch (err: VoiceProviderException) {
                    if (!cancelled.get() && cont.isActive) cont.resumeWithException(err)
                } catch (err: java.net.UnknownServiceException) {
                    if (!cancelled.get() && cont.isActive) {
                        val detail = err.message.orEmpty()
                        val mapped = if (detail.contains("CLEARTEXT", ignoreCase = true)) {
                            VoiceProviderException("Android 系统安全策略禁止非本机明文 HTTP，局域网服务请启用 HTTPS（仅本机 127.0.0.1 / 10.0.2.2 允许明文调试）。")
                        } else {
                            VoiceProviderException("无法连接供应商，请检查网络策略或 API 地址。")
                        }
                        cont.resumeWithException(mapped)
                    }
                } catch (_: javax.net.ssl.SSLException) {
                    if (!cancelled.get() && cont.isActive) {
                        cont.resumeWithException(VoiceProviderException("HTTPS 安全证书校验失败，请检查服务端证书配置。"))
                    }
                } catch (_: java.net.UnknownHostException) {
                    if (!cancelled.get() && cont.isActive) {
                        cont.resumeWithException(VoiceProviderException("无法解析供应商域名，请检查网络连接或 API 基础地址。"))
                    }
                } catch (_: java.net.SocketTimeoutException) {
                    if (!cancelled.get() && cont.isActive) {
                        cont.resumeWithException(VoiceProviderException("连接供应商超时，请检查网络、地址或稍后重试。"))
                    }
                } catch (_: Throwable) {
                    if (!cancelled.get() && cont.isActive) {
                        cont.resumeWithException(VoiceProviderException("无法连接供应商，请检查网络或 API 地址。"))
                    }
                } finally {
                    val remaining = synchronized(connLock) { connRef.getAndSet(null) }
                    try { remaining?.disconnect() } catch (_: Throwable) {}
                }
            }
        }
        try {
            httpExecutor.execute(task)
        } catch (_: Throwable) {
            if (cont.isActive) {
                cont.resumeWithException(VoiceProviderException("网络任务调度失败，请稍后重试。"))
            }
        }
    }

    private fun readBounded(stream: java.io.InputStream, maxBytes: Int, cancelled: AtomicBoolean): ByteArray {
        val baos = ByteArrayOutputStream()
        stream.use { ins ->
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                if (cancelled.get()) throw CancellationException("语音请求已取消")
                val r = ins.read(buf)
                if (r <= 0) break
                total += r
                if (total > maxBytes) {
                    throw VoiceProviderException("供应商返回内容超过 ${maxBytes / (1024 * 1024)} MB 限制。")
                }
                baos.write(buf, 0, r)
            }
        }
        return baos.toByteArray()
    }
}

class VoiceClient(
    rawConfig: VoiceConfig,
    rawToken: String,
    private val transport: VoiceTransport = HttpVoiceTransport(),
) {
    val baseUrl: String = normalizeVoiceBaseUrl(rawConfig.baseUrl)
    val origin: String = voiceOriginOf(baseUrl)
    val config: VoiceConfig = rawConfig.copy(
        baseUrl = baseUrl,
        chatModel = rawConfig.chatModel.trim(),
        sttModel = rawConfig.sttModel.trim(),
        ttsModel = rawConfig.ttsModel.trim(),
        voice = rawConfig.voice.trim(),
    )
    private val token: String = validateVoiceBearerToken(rawToken)

    private fun authHeaders(contentType: String? = null): Map<String, String> = buildMap {
        if (contentType != null) put("Content-Type", contentType)
        put("Cache-Control", "no-store")
        if (token.isNotEmpty()) put("Authorization", "Bearer $token")
    }

    suspend fun verifyChat(timeoutMs: Int = 15_000): String {
        val model = config.chatModel.ifEmpty { throw VoiceProviderException("请填写对话模型名称。") }
        val payload = JsonObject(
            mapOf(
                "model" to JsonPrimitive(model),
                "messages" to JsonArray(
                    listOf(
                        JsonObject(
                            mapOf(
                                "role" to JsonPrimitive("user"),
                                "content" to JsonPrimitive("Reply with OK."),
                            ),
                        ),
                    ),
                ),
            ),
        ).toString()
        val resp = transport.execute(
            VoiceHttpRequest(
                url = "$baseUrl/chat/completions",
                headers = authHeaders("application/json; charset=utf-8"),
                body = payload.toByteArray(Charsets.UTF_8),
                connectTimeoutMs = timeoutMs,
                readTimeoutMs = timeoutMs,
                maxResponseBytes = 2 * 1024 * 1024,
            ),
        )
        if (resp.status !in 200..299) throw VoiceProviderException(mapVoiceHttpError(resp.status), resp.status)
        val parsed = parseChatReply(resp.body)
        return parsed.text
    }

    suspend fun chat(messages: List<VoiceChatMessage>): VoiceChatReply {
        val model = config.chatModel.ifEmpty { throw VoiceProviderException("请填写对话模型名称。") }
        val payload = JsonObject(
            mapOf(
                "model" to JsonPrimitive(model),
                "messages" to JsonArray(
                    messages.map { m ->
                        JsonObject(
                            mapOf(
                                "role" to JsonPrimitive(m.role),
                                "content" to JsonPrimitive(m.content),
                            ),
                        )
                    },
                ),
            ),
        ).toString()
        val resp = transport.execute(
            VoiceHttpRequest(
                url = "$baseUrl/chat/completions",
                headers = authHeaders("application/json; charset=utf-8"),
                body = payload.toByteArray(Charsets.UTF_8),
                connectTimeoutMs = 15_000,
                readTimeoutMs = 45_000,
                maxResponseBytes = 2 * 1024 * 1024,
            ),
        )
        if (resp.status !in 200..299) throw VoiceProviderException(mapVoiceHttpError(resp.status), resp.status)
        return parseChatReply(resp.body)
    }

    suspend fun transcribe(audioBytes: ByteArray, fileName: String = "recording.m4a", mimeType: String = "audio/mp4", promptHint: String? = null): String {
        val model = config.sttModel.replace(Regex("[\\r\\n\\x00-\\x1F\\x7F]"), "").trim()
            .ifEmpty { throw VoiceProviderException("请填写语音转写模型名称。") }
        if (audioBytes.isEmpty()) throw VoiceProviderException("录音内容为空，请重试。")
        val boundary = "----LenaVoice${UUID.randomUUID().toString().replace("-", "")}"
        val body = buildMultipartBody(
            boundary = boundary,
            fileName = fileName,
            mimeType = mimeType,
            audioBytes = audioBytes,
            fields = buildList {
                add("model" to model)
                add("language" to "en")
                normalizeVoiceHint(promptHint)?.let { add("prompt" to it) }
            },
        )
        val resp = transport.execute(
            VoiceHttpRequest(
                url = "$baseUrl/audio/transcriptions",
                headers = authHeaders("multipart/form-data; boundary=$boundary"),
                body = body,
                connectTimeoutMs = 15_000,
                readTimeoutMs = 45_000,
                maxResponseBytes = 2 * 1024 * 1024,
            ),
        )
        if (resp.status !in 200..299) throw VoiceProviderException(mapVoiceHttpError(resp.status), resp.status)
        val rawStr = String(resp.body, Charsets.UTF_8).trim()
        val text = runCatching {
            val obj = voiceJson.parseToJsonElement(rawStr).jsonObject
            obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        }.getOrElse {
            if (!resp.contentType.lowercase().contains("json")) rawStr else ""
        }
        if (text.isEmpty()) throw VoiceProviderException("转写接口未返回有效英文文本，请重试或手动输入。")
        return text
    }

    suspend fun transcribeFile(audioFile: File, promptHint: String? = null): String {
        val maxUploadBytes = 25L * 1024L * 1024L
        if (!audioFile.exists() || audioFile.length() > maxUploadBytes) {
            throw VoiceProviderException("录音文件无效或超过 25 MB 上传上限。")
        }
        val bytes = withContext(Dispatchers.IO) { audioFile.readBytes() }
        val ext = audioFile.extension.lowercase().replace(Regex("[^a-z0-9]"), "").ifEmpty { "m4a" }
        val mime = when (ext) {
            "wav" -> "audio/wav"
            "mp3" -> "audio/mpeg"
            "ogg" -> "audio/ogg"
            "webm" -> "audio/webm"
            else -> "audio/mp4"
        }
        return transcribe(bytes, fileName = "recording.$ext", mimeType = mime, promptHint = promptHint)
    }

    suspend fun speech(text: String, voiceOverride: String? = null): VoiceAudioClip {
        val model = config.ttsModel.ifEmpty { throw VoiceProviderException("请填写语音合成模型名称。") }
        val voiceName = voiceOverride?.trim()?.ifEmpty { null }
            ?: config.voice.ifEmpty { "alloy" }
        val clean = text.trim()
        if (clean.isEmpty()) throw VoiceProviderException("没有可朗读的文本。")
        val payload = JsonObject(
            mapOf(
                "model" to JsonPrimitive(model),
                "voice" to JsonPrimitive(voiceName),
                "input" to JsonPrimitive(clean),
                "response_format" to JsonPrimitive("mp3"),
            ),
        ).toString()
        val resp = transport.execute(
            VoiceHttpRequest(
                url = "$baseUrl/audio/speech",
                headers = authHeaders("application/json; charset=utf-8"),
                body = payload.toByteArray(Charsets.UTF_8),
                connectTimeoutMs = 15_000,
                readTimeoutMs = 35_000,
                maxResponseBytes = VOICE_AUDIO_MAX_BYTES,
            ),
        )
        if (resp.status !in 200..299) throw VoiceProviderException(mapVoiceHttpError(resp.status), resp.status)
        val ct = resp.contentType.lowercase()
        val isAudio = ct.startsWith("audio/") || ct.contains("octet-stream") || ct.contains("mpeg") || ct.isEmpty()
        if (!isAudio || resp.body.isEmpty() || !hasValidAudioMagic(resp.body)) {
            throw VoiceProviderException("语音合成接口未返回有效的音频数据，请检查 TTS 模型与音色标识。")
        }
        val normalizedMime = if (ct.startsWith("audio/")) ct.substringBefore(';').trim() else "audio/mpeg"
        return VoiceAudioClip(resp.body, normalizedMime)
    }

    private fun parseChatReply(body: ByteArray): VoiceChatReply {
        val textRaw = String(body, Charsets.UTF_8)
        val root = runCatching { voiceJson.parseToJsonElement(textRaw).jsonObject }.getOrElse {
            throw VoiceProviderException("对话接口未返回有效的 JSON 响应。")
        }
        val choices = root["choices"]?.jsonArray
        val firstChoice = choices?.firstOrNull()?.jsonObject
        val firstMsg = firstChoice?.get("message")?.jsonObject
        val finishReason = firstChoice?.get("finish_reason")?.jsonPrimitive?.contentOrNull
        val contentEl = firstMsg?.get("content")
        val content = when (contentEl) {
            is JsonPrimitive -> contentEl.contentOrNull.orEmpty()
            is JsonArray -> contentEl.mapNotNull { part ->
                runCatching { part.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.getOrNull()
            }.joinToString("")
            else -> ""
        }.trim()
        if (content.isEmpty()) {
            throw VoiceProviderException("对话接口未返回有效文本，请检查模型名称与接口路径。")
        }
        val usage = root["usage"] as? JsonObject
        val cachedTokens = (usage?.get("prompt_tokens_details") as? JsonObject)
            ?.get("cached_tokens")?.jsonPrimitive?.intOrNull
            ?: usage?.get("cached_tokens")?.jsonPrimitive?.intOrNull
        return VoiceChatReply(
            text = content,
            cachedTokens = cachedTokens,
            truncated = finishReason.equals("length", ignoreCase = true),
        )
    }

    private fun buildMultipartBody(
        boundary: String,
        fileName: String,
        mimeType: String,
        audioBytes: ByteArray,
        fields: List<Pair<String, String>>,
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        fun OutputStream.writeAscii(s: String) = write(s.toByteArray(Charsets.UTF_8))
        for ((k, v) in fields) {
            baos.writeAscii("--$boundary\r\n")
            baos.writeAscii("Content-Disposition: form-data; name=\"$k\"\r\n\r\n")
            baos.writeAscii("$v\r\n")
        }
        val safeFileName = fileName.replace(Regex("[\\r\\n\"\\\\\\x00-\\x1F\\x7F]"), "_").take(80).ifEmpty { "recording.m4a" }
        val safeMime = mimeType.replace(Regex("[\\r\\n;\\x00-\\x1F\\x7F]"), "").take(64).ifEmpty { "audio/mp4" }
        baos.writeAscii("--$boundary\r\n")
        baos.writeAscii("Content-Disposition: form-data; name=\"file\"; filename=\"$safeFileName\"\r\n")
        baos.writeAscii("Content-Type: $safeMime\r\n\r\n")
        baos.write(audioBytes)
        baos.writeAscii("\r\n--$boundary--\r\n")
        return baos.toByteArray()
    }
}
