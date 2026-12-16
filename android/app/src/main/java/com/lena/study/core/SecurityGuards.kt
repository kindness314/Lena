package com.lena.study.core

import android.os.Build
import androidx.annotation.RequiresApi
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.Socket
import java.net.SocketAddress
import java.net.URI
import java.net.URL
import javax.net.ssl.HandshakeCompletedListener
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * 统一有界读取流：无论上游调用 `read` 还是 `skip`（含 `TarArchiveInputStream` / `ZipInputStream` 跳过非白名单条目），
 * 全部计入总字节预算，从底层彻底堵死压缩炸弹与无限流 DoS。
 */
class BoundedInputStream(
    delegate: InputStream,
    private val maxBytes: Long,
    private val limitMessage: String,
) : FilterInputStream(delegate) {
    var bytesRead: Long = 0L
        private set

    private fun account(n: Long) {
        if (n <= 0L) return
        bytesRead += n
        if (bytesRead > maxBytes) {
            throw IllegalStateException(limitMessage)
        }
    }

    override fun read(): Int {
        val b = super.read()
        if (b >= 0) account(1L)
        return b
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val n = super.read(b, off, len)
        if (n > 0) account(n.toLong())
        return n
    }

    override fun skip(n: Long): Long {
        if (n <= 0L) return 0L
        val remaining = (maxBytes - bytesRead) + 1L
        val toSkip = minOf(n, remaining.coerceAtLeast(1L))
        val skipped = super.skip(toSkip)
        if (skipped > 0L) account(skipped)
        return skipped
    }
}

private fun isNonPublicIpv4Bytes(a: Int, b: Int, c: Int): Boolean {
    // 0.0.0.0/8, 10.0.0.0/8, 100.64.0.0/10 (CGNAT), 127.0.0.0/8, 169.254.0.0/16,
    // 172.16.0.0/12, 192.0.0.0/24, 192.0.2.0/24 (TEST-NET-1), 192.88.99.0/24 (6to4 relay),
    // 192.168.0.0/16, 198.18.0.0/15, 198.51.100.0/24 (TEST-NET-2), 203.0.113.0/24 (TEST-NET-3),
    // 224.0.0.0/4 (组播), 240.0.0.0/4 (保留/广播)
    if (a == 0 || a == 10 || a == 127 || a >= 224) return true
    if (a == 100 && b in 64..127) return true
    if (a == 169 && b == 254) return true
    if (a == 172 && b in 16..31) return true
    if (a == 192 && b == 0 && (c == 0 || c == 2)) return true
    if (a == 192 && b == 88 && c == 99) return true
    if (a == 192 && b == 168) return true
    if (a == 198 && (b == 18 || b == 19)) return true
    if (a == 198 && b == 51 && c == 100) return true
    if (a == 203 && b == 0 && c == 113) return true
    return false
}

internal fun isNonPublicAddress(addr: InetAddress): Boolean {
    if (
        addr.isAnyLocalAddress ||
        addr.isLoopbackAddress ||
        addr.isLinkLocalAddress ||
        addr.isSiteLocalAddress ||
        addr.isMulticastAddress
    ) {
        return true
    }
    val bytes = addr.address
    if (addr is Inet4Address && bytes.size == 4) {
        return isNonPublicIpv4Bytes(
            bytes[0].toInt() and 0xFF,
            bytes[1].toInt() and 0xFF,
            bytes[2].toInt() and 0xFF,
        )
    } else if (addr is Inet6Address && bytes.size == 16) {
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        // fc00::/7 (Unique Local Address)
        if ((b0 and 0xFE) == 0xFC) return true
        // fe80::/10 (Link-Local)
        if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true
        // 2002::/16 (6to4)
        if (b0 == 0x20 && b1 == 0x02) return true
        // 100::/64 (RFC 6666 Discard-Only)
        if (b0 == 0x01 && b1 == 0x00 && (2..7).all { bytes[it] == 0.toByte() }) return true
        // 2001::/32 (Teredo), 2001:2::/48 (Benchmark), 2001:10::/28 & 2001:20::/28 (ORCHID), 2001:db8::/32 (Doc)
        if (b0 == 0x20 && b1 == 0x01) {
            if (b2 == 0x00 && b3 == 0x00) return true
            if (b2 == 0x00 && b3 == 0x02 && bytes[4] == 0.toByte() && bytes[5] == 0.toByte()) return true
            if (b2 == 0x00 && ((b3 and 0xF0) == 0x10 || (b3 and 0xF0) == 0x20)) return true
            if (b2 == 0x0D && b3 == 0xB8) return true
        }
        // ::/96 (已弃用 IPv4-compatible IPv6，如 ::127.0.0.1) 与 ::ffff:0:0/96 (RFC 2765 SIIT)
        val first8Zero = (0..7).all { bytes[it] == 0.toByte() }
        if (first8Zero) {
            val midZero = bytes[8] == 0.toByte() && bytes[9] == 0.toByte() && bytes[10] == 0.toByte() && bytes[11] == 0.toByte()
            val siit = (bytes[8].toInt() and 0xFF) == 0xFF && (bytes[9].toInt() and 0xFF) == 0xFF &&
                bytes[10] == 0.toByte() && bytes[11] == 0.toByte()
            if (midZero || siit) return true
        }
        // 64:ff9b::/32 族：
        // - 64:ff9b:1::/48 (RFC 8215 本地私有 NAT64) 一律拒绝；
        // - 仅严格符合 64:ff9b::/96 (bytes[4..11] 全为 0) 且内嵌末 4 字节 IPv4 为公网地址时放行
        if (b0 == 0x00 && b1 == 0x64 && b2 == 0xFF && b3 == 0x9B) {
            val wellKnownNat64 = (4..11).all { bytes[it] == 0.toByte() }
            if (!wellKnownNat64) return true
            return isNonPublicIpv4Bytes(
                bytes[12].toInt() and 0xFF,
                bytes[13].toInt() and 0xFF,
                bytes[14].toInt() and 0xFF,
            )
        }
    }
    return false
}

/**
 * 校验语音供应商目标 IP：允许合法公网与用户主动配置的本机/局域网私网（127/8、10/8、172.16/12、192.168/16、::1、ULA），
 * 但严格拦截云元数据与链路本地/未指定/组播/弃用兼容段（0.0.0.0/8、169.254.0.0/16、fe80::/10、fd00:ec2::254、组播及 NAT64/SIIT 内嵌元数据段）。
 */
internal fun isMetadataOrForbiddenVoiceAddress(addr: InetAddress): Boolean {
    if (addr.isAnyLocalAddress || addr.isLinkLocalAddress || addr.isMulticastAddress) return true
    val bytes = addr.address
    if (addr is Inet4Address && bytes.size == 4) {
        val a = bytes[0].toInt() and 0xFF
        val b = bytes[1].toInt() and 0xFF
        if (a == 0 || a >= 224) return true
        if (a == 169 && b == 254) return true
        return false
    } else if (addr is Inet6Address && bytes.size == 16) {
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        // fe80::/10 (Link-Local)
        if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true
        // AWS EC2 IPv6 IMDS: fd00:ec2::254
        if (b0 == 0xFD && b1 == 0x00 && b2 == 0x0E && b3 == 0xC2 &&
            (4..13).all { bytes[it] == 0.toByte() } &&
            (bytes[14].toInt() and 0xFF) == 0x02 && (bytes[15].toInt() and 0xFF) == 0x54
        ) return true
        // ::/96 (deprecated IPv4-compatible) 与 ::ffff:0:0/96 (SIIT / IPv4-mapped)
        val first8Zero = (0..7).all { bytes[it] == 0.toByte() }
        if (first8Zero) {
            val midZero = bytes[8] == 0.toByte() && bytes[9] == 0.toByte() && bytes[10] == 0.toByte() && bytes[11] == 0.toByte()
            val isLoopback = midZero && bytes[12] == 0.toByte() && bytes[13] == 0.toByte() && bytes[14] == 0.toByte() && bytes[15] == 1.toByte()
            if (midZero && !isLoopback) return true
            val isSiitOrMapped = ((bytes[8].toInt() and 0xFF) == 0xFF && (bytes[9].toInt() and 0xFF) == 0xFF && bytes[10] == 0.toByte() && bytes[11] == 0.toByte()) ||
                (bytes[8] == 0.toByte() && bytes[9] == 0.toByte() && (bytes[10].toInt() and 0xFF) == 0xFF && (bytes[11].toInt() and 0xFF) == 0xFF)
            if (isSiitOrMapped) {
                val a = bytes[12].toInt() and 0xFF
                val b = bytes[13].toInt() and 0xFF
                if (a == 0 || a >= 224 || (a == 169 && b == 254)) return true
            }
        }
        // 64:ff9b::/32 NAT64 内嵌 0/8、169.254/16 或组播
        if (b0 == 0x00 && b1 == 0x64 && b2 == 0xFF && b3 == 0x9B) {
            val a = bytes[12].toInt() and 0xFF
            val b = bytes[13].toInt() and 0xFF
            if (a == 0 || a >= 224 || (a == 169 && b == 254)) return true
        }
    }
    return false
}

private fun isDnsDomainName(host: String): Boolean =
    host.any { it in 'a'..'z' || it in 'A'..'Z' } && !host.contains(':')

/**
 * 薄代理 SSLSocket：不暴露 Conscrypt 私有 `setHostname(String)`，避免 Android AOSP OkHttp 在
 * `configureTlsExtensions` 中反射将 TLS SNI 覆写为固定公网 IP 字面量；并在握手及参数更新时持续钉死原始域名 SNI。
 */
private class PinnedSniSSLSocket(
    private val delegate: SSLSocket,
    private val sniHost: String,
) : SSLSocket() {
    init {
        ensureSni()
    }

    private fun ensureSni() {
        if (!isDnsDomainName(sniHost)) return
        val params = delegate.sslParameters
        params.serverNames = listOf(SNIHostName(sniHost))
        delegate.sslParameters = params
    }

    override fun getSSLParameters(): SSLParameters = delegate.sslParameters
    override fun setSSLParameters(params: SSLParameters) {
        if (isDnsDomainName(sniHost)) {
            val prevNames = params.serverNames
            try {
                params.serverNames = listOf(SNIHostName(sniHost))
                delegate.sslParameters = params
            } finally {
                params.serverNames = prevNames
            }
        } else {
            delegate.sslParameters = params
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun getApplicationProtocol(): String? = delegate.applicationProtocol

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun getHandshakeApplicationProtocol(): String? = delegate.handshakeApplicationProtocol

    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites
    override fun getEnabledCipherSuites(): Array<String> = delegate.enabledCipherSuites
    override fun setEnabledCipherSuites(suites: Array<String>) { delegate.enabledCipherSuites = suites }
    override fun getSupportedProtocols(): Array<String> = delegate.supportedProtocols
    override fun getEnabledProtocols(): Array<String> = delegate.enabledProtocols
    override fun setEnabledProtocols(protocols: Array<String>) { delegate.enabledProtocols = protocols }
    override fun getSession(): SSLSession { ensureSni(); return delegate.session }
    override fun getHandshakeSession(): SSLSession? = delegate.handshakeSession
    override fun addHandshakeCompletedListener(listener: HandshakeCompletedListener) =
        delegate.addHandshakeCompletedListener(listener)
    override fun removeHandshakeCompletedListener(listener: HandshakeCompletedListener) =
        delegate.removeHandshakeCompletedListener(listener)
    override fun startHandshake() { ensureSni(); delegate.startHandshake() }
    override fun setUseClientMode(mode: Boolean) { delegate.useClientMode = mode }
    override fun getUseClientMode(): Boolean = delegate.useClientMode
    override fun setNeedClientAuth(need: Boolean) { delegate.needClientAuth = need }
    override fun getNeedClientAuth(): Boolean = delegate.needClientAuth
    override fun setWantClientAuth(want: Boolean) { delegate.wantClientAuth = want }
    override fun getWantClientAuth(): Boolean = delegate.wantClientAuth
    override fun setEnableSessionCreation(flag: Boolean) { delegate.enableSessionCreation = flag }
    override fun getEnableSessionCreation(): Boolean = delegate.enableSessionCreation

    override fun getInputStream(): InputStream { ensureSni(); return delegate.inputStream }
    override fun getOutputStream(): OutputStream { ensureSni(); return delegate.outputStream }
    override fun connect(endpoint: SocketAddress) = delegate.connect(endpoint)
    override fun connect(endpoint: SocketAddress, timeout: Int) = delegate.connect(endpoint, timeout)
    override fun bind(bindpoint: SocketAddress?) = delegate.bind(bindpoint)
    override fun getInetAddress(): InetAddress? = delegate.inetAddress
    override fun getLocalAddress(): InetAddress = delegate.localAddress
    override fun getPort(): Int = delegate.port
    override fun getLocalPort(): Int = delegate.localPort
    override fun getRemoteSocketAddress(): SocketAddress? = delegate.remoteSocketAddress
    override fun getLocalSocketAddress(): SocketAddress? = delegate.localSocketAddress
    override fun setSoTimeout(timeout: Int) { delegate.soTimeout = timeout }
    override fun getSoTimeout(): Int = delegate.soTimeout
    override fun setTcpNoDelay(on: Boolean) { delegate.tcpNoDelay = on }
    override fun getTcpNoDelay(): Boolean = delegate.tcpNoDelay
    override fun setKeepAlive(on: Boolean) { delegate.keepAlive = on }
    override fun getKeepAlive(): Boolean = delegate.keepAlive
    override fun setSendBufferSize(size: Int) { delegate.sendBufferSize = size }
    override fun getSendBufferSize(): Int = delegate.sendBufferSize
    override fun setReceiveBufferSize(size: Int) { delegate.receiveBufferSize = size }
    override fun getReceiveBufferSize(): Int = delegate.receiveBufferSize
    override fun setReuseAddress(on: Boolean) { delegate.reuseAddress = on }
    override fun getReuseAddress(): Boolean = delegate.reuseAddress
    override fun setSoLinger(on: Boolean, linger: Int) = delegate.setSoLinger(on, linger)
    override fun getSoLinger(): Int = delegate.soLinger
    override fun setOOBInline(on: Boolean) { delegate.oobInline = on }
    override fun getOOBInline(): Boolean = delegate.oobInline
    override fun setTrafficClass(tc: Int) { delegate.trafficClass = tc }
    override fun getTrafficClass(): Int = delegate.trafficClass
    override fun shutdownInput() = delegate.shutdownInput()
    override fun shutdownOutput() = delegate.shutdownOutput()
    override fun close() = delegate.close()
    override fun isClosed(): Boolean = delegate.isClosed
    override fun isConnected(): Boolean = delegate.isConnected
    override fun isBound(): Boolean = delegate.isBound
    override fun isInputShutdown(): Boolean = delegate.isInputShutdown
    override fun isOutputShutdown(): Boolean = delegate.isOutputShutdown
}

internal class PinnedHostSniSocketFactory(
    private val delegate: SSLSocketFactory,
    private val sniHost: String,
) : SSLSocketFactory() {
    private fun wrap(socket: Socket): Socket =
        if (socket is SSLSocket) PinnedSniSSLSocket(socket, sniHost) else socket

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites
    override fun createSocket(): Socket = wrap(delegate.createSocket())
    override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket =
        wrap(delegate.createSocket(s, sniHost, port, autoClose))
    override fun createSocket(host: String, port: Int): Socket =
        wrap(delegate.createSocket(host, port))
    override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
        wrap(delegate.createSocket(host, port, localHost, localPort))
    override fun createSocket(host: InetAddress, port: Int): Socket =
        wrap(delegate.createSocket(host, port))
    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        wrap(delegate.createSocket(address, port, localAddress, localPort))
}

internal fun validateAndResolvePublicHttpsDownloadUrl(
    rawUrl: String,
    label: String = "下载地址",
): Triple<URI, String, InetAddress> {
    val trimmed = rawUrl.trim()
    require(trimmed.isNotEmpty() && trimmed.none { it.isWhitespace() || it.code < 0x20 }) {
        "${label}包含无效空白或控制字符"
    }
    val uri = runCatching { URI(trimmed) }.getOrElse {
        throw IllegalArgumentException("${label}不是合法的 URL")
    }
    require(uri.scheme?.lowercase() == "https") { "${label}必须使用 https:// 协议" }
    require(uri.rawUserInfo == null && !uri.rawAuthority.orEmpty().contains('@')) {
        "${label}不能包含用户名或密码"
    }
    val rawHost = uri.host?.trim()?.lowercase()?.removePrefix("[")?.removeSuffix("]")
    val host = rawHost?.trimEnd('.')
    require(!host.isNullOrBlank()) { "${label}缺少有效主机名" }
    require(uri.port == -1 || uri.port == 443 || uri.port == 8443) {
        "${label}仅允许使用标准 HTTPS 端口（443 / 8443）"
    }
    require(host != "localhost" && !host.endsWith(".local") && !host.endsWith(".internal")) {
        "${label}不能指向本机或内网域名"
    }
    val resolved = runCatching { InetAddress.getAllByName(host) }.getOrElse {
        throw IllegalArgumentException("无法解析下载源域名：$host")
    }
    require(resolved.isNotEmpty() && resolved.none { isNonPublicAddress(it) }) {
        "${label}解析到本机或私网地址，已出于安全原因拒绝访问"
    }
    return Triple(uri, host, resolved.first())
}

/**
 * 校验公网 HTTPS 下载地址（支持用户自定义镜像）：
 * - 强制 `https://`、拒绝 userinfo 与非常规端口；
 * - 解析目标主机并拒绝任何回环、局域网私网、CGNAT、链路本地、ULA 与多播 IP，防止 SSRF 与内网探测。
 */
fun validatePublicHttpsDownloadUrl(rawUrl: String, label: String = "下载地址"): URI =
    validateAndResolvePublicHttpsDownloadUrl(rawUrl, label).first

/**
 * 在校验公网 IP 后直接绑定该 IP 建立 HTTPS 连接，保留原始域名 Host 头、TLS SNI 与证书 HostnameVerifier，
 * 彻底消除校验与建连之间的二次 DNS 解析（DNS Rebinding TOCTOU）。
 */
internal fun openPinnedPublicHttpsConnection(
    rawUrl: String,
    label: String,
    connectTimeoutMs: Int,
    readTimeoutMs: Int,
    userAgent: String,
): HttpsURLConnection {
    val (uri, originalHost, pinnedAddr) = validateAndResolvePublicHttpsDownloadUrl(rawUrl, label)
    val ipLiteral = pinnedAddr.hostAddress?.substringBefore('%')
        ?: throw IllegalArgumentException("无法确定下载源公网 IP：$originalHost")
    val pinnedHost = if (pinnedAddr is Inet6Address) "[$ipLiteral]" else ipLiteral
    val pathPart = uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
    val filePart = if (uri.rawQuery != null) "$pathPart?${uri.rawQuery}" else pathPart
    val pinnedUrl = URL("https", pinnedHost, uri.port, filePart)
    val hostForHeader = if (originalHost.contains(':')) "[$originalHost]" else originalHost
    val hostHeader = if (uri.port > 0 && uri.port != 443) "$hostForHeader:${uri.port}" else hostForHeader
    val defaultVerifier = HttpsURLConnection.getDefaultHostnameVerifier()
    return (pinnedUrl.openConnection() as HttpsURLConnection).apply {
        connectTimeout = connectTimeoutMs
        readTimeout = readTimeoutMs
        instanceFollowRedirects = false
        requestMethod = "GET"
        setRequestProperty("Host", hostHeader)
        setRequestProperty("User-Agent", userAgent)
        sslSocketFactory = PinnedHostSniSocketFactory(HttpsURLConnection.getDefaultSSLSocketFactory(), originalHost)
        hostnameVerifier = HostnameVerifier { _, session -> defaultVerifier.verify(originalHost, session) }
    }
}

/** 校验常见音频容器魔数（MP3 ID3/MPEG 帧同步、WAV RIFF、OGG、FLAC），防非音频脏数据喂给原生 MediaPlayer。 */
internal fun hasValidAudioMagic(bytes: ByteArray, length: Int = bytes.size): Boolean {
    if (length < 4) return false
    val b0 = bytes[0].toInt() and 0xFF
    val b1 = bytes[1].toInt() and 0xFF
    val b2 = bytes[2].toInt() and 0xFF
    val b3 = bytes[3].toInt() and 0xFF
    // ID3v2 tag ("ID3")
    if (b0 == 0x49 && b1 == 0x44 && b2 == 0x33) return true
    // MPEG audio frame sync (11 bits set: 0xFF followed by 0xE0 mask, valid layer != 00)
    if (b0 == 0xFF && (b1 and 0xE0) == 0xE0 && (b1 and 0x06) != 0x00) return true
    // RIFF....WAVE
    if (length >= 12 && b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
        bytes[8] == 'W'.code.toByte() && bytes[9] == 'A'.code.toByte() &&
        bytes[10] == 'V'.code.toByte() && bytes[11] == 'E'.code.toByte()
    ) return true
    // OggS
    if (b0 == 0x4F && b1 == 0x67 && b2 == 0x67 && b3 == 0x53) return true
    // fLaC
    if (b0 == 0x66 && b1 == 0x4C && b2 == 0x61 && b3 == 0x43) return true
    // MP4/M4A ftyp box
    if (length >= 8 && bytes[4] == 'f'.code.toByte() && bytes[5] == 't'.code.toByte() &&
        bytes[6] == 'y'.code.toByte() && bytes[7] == 'p'.code.toByte()
    ) return true
    return false
}
