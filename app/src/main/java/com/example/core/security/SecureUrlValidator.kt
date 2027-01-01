package com.example.core.security

import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import okio.Buffer
import okio.ForwardingSource
import okio.Source
import okio.buffer
import java.io.IOException
import java.io.InputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class UnsafeUrlException(message: String) : IOException(message)
class DownloadSizeExceededException(message: String) : IOException(message)

/**
 * Hardened URL, DNS-pinning, IPv4-mapped IPv6, anti-rebinding, redirect re-validation,
 * and streamed byte-cap enforcement for all external MoonHost downloads.
 */
object SecureUrlValidator {
    private val NON_CANONICAL_NUMERIC_HOST = Regex("^(0x[0-9a-fA-F]+|0[0-7]+|\\d+)(\\.((0x[0-9a-fA-F]+)|(0[0-7]+)|(\\d+))){0,3}$")
    private const val MAX_REDIRECTS = 5
    const val DEFAULT_MAX_MOD_BYTES: Long = 150L * 1024L * 1024L       // 150 MB
    const val DEFAULT_MAX_SERVER_JAR_BYTES: Long = 300L * 1024L * 1024L // 300 MB
    const val DEFAULT_MAX_IMPORT_ZIP_BYTES: Long = 2L * 1024L * 1024L * 1024L // 2 GB

    fun validateHttpsUrl(rawUrl: String, allowExplicitLocalLan: Boolean = false): HttpUrl {
        val trimmed = rawUrl.trim()
        val parsed = trimmed.toHttpUrlOrNull()
            ?: throw UnsafeUrlException("Malformed URL: $trimmed")
        if (allowExplicitLocalLan) {
            if (parsed.scheme != "http" && parsed.scheme != "https") {
                throw UnsafeUrlException("Only HTTP/HTTPS permitted for explicit local-LAN import.")
            }
            return parsed
        }
        if (parsed.scheme != "https") {
            throw UnsafeUrlException("Only HTTPS URLs are allowed for external downloads.")
        }
        val host = parsed.host.trim().lowercase()
        if (host.isEmpty() || host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) {
            throw UnsafeUrlException("Localhost and local domain targets are blocked.")
        }
        if (isNonCanonicalNumericIpHost(host)) {
            throw UnsafeUrlException("Non-canonical numeric IP representations are blocked.")
        }
        return parsed
    }

    /**
     * Detects decimal/octal/hex obfuscated IPv4 notations such as 2130706433, 0177.0.0.1, or 0x7f000001.
     */
    fun isNonCanonicalNumericIpHost(host: String): Boolean {
        val clean = host.trim('[', ']')
        if (clean.contains(':')) return false // IPv6 literal checked via InetAddress bytes
        if (!NON_CANONICAL_NUMERIC_HOST.matches(clean)) return false
        val parts = clean.split('.')
        if (parts.size != 4) return true
        return parts.any { p ->
            p.startsWith("0x", ignoreCase = true) || (p.length > 1 && p.startsWith("0"))
        }
    }

    /**
     * Rejects loopback, private RFC1918, link-local/metadata, CGNAT, unspecified, multicast,
     * IPv6 ULA, and IPv4-mapped IPv6 addresses wrapping any blocked IPv4 address.
     */
    fun isPubliclyRoutableAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress ||
            address.isLoopbackAddress ||
            address.isLinkLocalAddress ||
            address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return false
        }
        val bytes = address.address
        return when (address) {
            is Inet4Address -> isPublicIpv4Bytes(bytes)
            is Inet6Address -> isPublicIpv6Bytes(bytes)
            else -> false
        }
    }

    internal fun isPublicIpv4Bytes(b: ByteArray): Boolean {
        if (b.size != 4) return false
        val o0 = b[0].toInt() and 0xFF
        val o1 = b[1].toInt() and 0xFF
        val o2 = b[2].toInt() and 0xFF
        return when {
            o0 == 0 -> false                          // 0.0.0.0/8 "This network"
            o0 == 10 -> false                         // 10.0.0.0/8 RFC1918
            o0 == 100 && o1 in 64..127 -> false       // 100.64.0.0/10 CGNAT
            o0 == 127 -> false                        // 127.0.0.0/8 Loopback
            o0 == 169 && o1 == 254 -> false           // 169.254.0.0/16 Link-local / Cloud metadata
            o0 == 172 && o1 in 16..31 -> false        // 172.16.0.0/12 RFC1918
            o0 == 192 && o1 == 0 && o2 == 0 -> false  // 192.0.0.0/24 IETF protocol
            o0 == 192 && o1 == 168 -> false           // 192.168.0.0/16 RFC1918
            o0 == 198 && o1 in 18..19 -> false        // 198.18.0.0/15 Benchmarking
            o0 >= 224 -> false                        // Multicast + Reserved
            else -> true
        }
    }

    internal fun isPublicIpv6Bytes(b: ByteArray): Boolean {
        if (b.size != 16) return false
        // Check IPv4-mapped IPv6 (::ffff:a.b.c.d) and IPv4-compatible (::a.b.c.d)
        val first10Zero = (0 until 10).all { b[it] == 0.toByte() }
        val isIpv4Mapped = first10Zero && b[10] == 0xFF.toByte() && b[11] == 0xFF.toByte()
        val isIpv4Compat = first10Zero && b[10] == 0.toByte() && b[11] == 0.toByte()
        if (isIpv4Mapped || isIpv4Compat) {
            return isPublicIpv4Bytes(b.copyOfRange(12, 16))
        }
        // NAT64 well-known prefix 64:ff9b::/96 wrapping IPv4
        val isNat64 = b[0] == 0x00.toByte() && b[1] == 0x64.toByte() && b[2] == 0xFF.toByte() && b[3] == 0x9B.toByte()
        if (isNat64) {
            return isPublicIpv4Bytes(b.copyOfRange(12, 16))
        }
        val b0 = b[0].toInt() and 0xFF
        val b1 = b[1].toInt() and 0xFF
        if ((b0 and 0xFE) == 0xFC) return false // fc00::/7 Unique Local Address (ULA)
        if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return false // fe80::/10 Link-local
        if (b0 == 0xFF) return false // Multicast
        if (b.all { it == 0.toByte() }) return false // :: unspecified
        if ((0 until 15).all { b[it] == 0.toByte() } && b[15] == 1.toByte()) return false // ::1 loopback
        return true
    }

    /**
     * OkHttp Dns implementation that validates resolved IPs BEFORE connecting and returns ONLY
     * validated InetAddresses so OkHttp connects directly to the pinned IP (preventing DNS rebinding).
     */
    val pinnedPublicDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            if (isNonCanonicalNumericIpHost(hostname)) {
                throw UnknownHostException("Blocked non-canonical numeric host: $hostname")
            }
            val resolved = Dns.SYSTEM.lookup(hostname)
            val safe = resolved.filter { isPubliclyRoutableAddress(it) }
            if (safe.isEmpty()) {
                throw UnknownHostException("Host '$hostname' resolved only to blocked private/local/reserved addresses.")
            }
            return safe
        }
    }

    /**
     * Builds an OkHttpClient for public external downloads with DNS pinning, HTTPS-only redirect
     * re-validation (max 5 hops), and timeouts.
     */
    fun createHardenedPublicClient(userAgent: String = "MoonHost/1.0.0 (Android)"): OkHttpClient {
        val redirectInterceptor = Interceptor { chain ->
            var request = chain.request()
            validateHttpsUrl(request.url.toString(), allowExplicitLocalLan = false)
            var response: Response = chain.proceed(
                request.newBuilder().header("User-Agent", userAgent).build()
            )
            var redirectCount = 0
            while (response.isRedirect && redirectCount < MAX_REDIRECTS) {
                val location = response.header("Location") ?: break
                val nextUrl = request.url.resolve(location)
                    ?: throw UnsafeUrlException("Invalid redirect target.")
                // Fresh URL + scheme check before DNS-pinned lookup executes for the next hop
                validateHttpsUrl(nextUrl.toString(), allowExplicitLocalLan = false)
                response.close()
                request = request.newBuilder().url(nextUrl).build()
                response = chain.proceed(request)
                redirectCount++
            }
            if (response.isRedirect && redirectCount >= MAX_REDIRECTS) {
                response.close()
                throw UnsafeUrlException("Too many redirects (max $MAX_REDIRECTS).")
            }
            response
        }

        return OkHttpClient.Builder()
            .dns(pinnedPublicDns)
            .followRedirects(false)
            .followSslRedirects(false)
            .addInterceptor(redirectInterceptor)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Wraps an InputStream with a hard streamed byte cap (independent of Content-Length header).
     */
    fun limitedInputStream(delegate: InputStream, maxBytes: Long): InputStream = object : InputStream() {
        private var totalRead = 0L
        override fun read(): Int {
            val b = delegate.read()
            if (b != -1) {
                totalRead++
                if (totalRead > maxBytes) {
                    throw DownloadSizeExceededException("Streamed download exceeded limit of $maxBytes bytes.")
                }
            }
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = delegate.read(b, off, len)
            if (count > 0) {
                totalRead += count
                if (totalRead > maxBytes) {
                    throw DownloadSizeExceededException("Streamed download exceeded limit of $maxBytes bytes.")
                }
            }
            return count
        }

        override fun close() = delegate.close()
    }

    fun limitedSource(delegate: Source, maxBytes: Long): Source = object : ForwardingSource(delegate) {
        private var totalRead = 0L
        override fun read(sink: Buffer, byteCount: Long): Long {
            val read = super.read(sink, byteCount)
            if (read > 0L) {
                totalRead += read
                if (totalRead > maxBytes) {
                    throw DownloadSizeExceededException("Streamed download exceeded limit of $maxBytes bytes.")
                }
            }
            return read
        }
    }.buffer()
}
