package com.lena.study.core

import java.io.FilterInputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI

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
    // 172.16.0.0/12, 192.0.0.0/24, 192.168.0.0/16, 198.18.0.0/15, 240.0.0.0/4 (含广播)
    if (a == 0 || a == 10 || a == 127 || a >= 240) return true
    if (a == 100 && b in 64..127) return true
    if (a == 169 && b == 254) return true
    if (a == 172 && b in 16..31) return true
    if (a == 192 && b == 0 && c == 0) return true
    if (a == 192 && b == 168) return true
    if (a == 198 && (b == 18 || b == 19)) return true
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
        val first = bytes[0].toInt() and 0xFF
        val second = bytes[1].toInt() and 0xFF
        // fc00::/7 (Unique Local Address)
        if ((first and 0xFE) == 0xFC) return true
        // fe80::/10 (Link-Local)
        if (first == 0xFE && (second and 0xC0) == 0x80) return true
        // 2002::/16 (6to4)
        if (first == 0x20 && second == 0x02) return true
        // 64:ff9b::/96 (RFC 6052 NAT64，国内/海外 IPv6-only 蜂窝网广泛使用)：仅当内嵌末 4 字节 IPv4 为非公网时拒绝
        if (first == 0x00 && second == 0x64 && (bytes[2].toInt() and 0xFF) == 0xFF && (bytes[3].toInt() and 0xFF) == 0x9B) {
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
 * 校验公网 HTTPS 下载地址（支持用户自定义镜像）：
 * - 强制 `https://`、拒绝 userinfo 与非常规端口；
 * - 解析目标主机并拒绝任何回环、局域网私网、CGNAT、链路本地、ULA 与多播 IP，防止 SSRF 与内网探测。
 */
fun validatePublicHttpsDownloadUrl(rawUrl: String, label: String = "下载地址"): URI {
    val trimmed = rawUrl.trim()
    require(trimmed.isNotEmpty() && trimmed.none { it.isWhitespace() || it.code < 0x20 }) {
        "${label}包含无效空白或控制字符"
    }
    val uri = runCatching { URI(trimmed) }.getOrElse {
        throw IllegalArgumentException("${label}不是合法的 URL")
    }
    require(uri.scheme?.lowercase() == "https") { "${label}必须使用 https:// 协议" }
    require(uri.rawUserInfo.isNullOrEmpty()) { "${label}不能包含用户名或密码" }
    val host = uri.host?.trim()?.lowercase()?.removePrefix("[")?.removeSuffix("]")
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
    return uri
}
