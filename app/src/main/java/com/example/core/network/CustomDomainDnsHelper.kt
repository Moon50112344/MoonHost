package com.example.core.network

import com.example.core.security.SecureUrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder

data class GeneratedDnsRecord(
    val type: String, // A, CNAME, SRV
    val name: String, // @, play, _minecraft._tcp, _minecraft._tcp.play
    val value: String, // target host or IP or "0 5 port target"
    val priority: Int? = null,
    val weight: Int? = null,
    val port: Int? = null,
    val note: String = ""
) {
    fun copyPayload(): String = if (type == "SRV" && priority != null && weight != null && port != null) {
        "SRV $name -> priority=$priority weight=$weight port=$port target=$value"
    } else {
        "$type $name -> $value"
    }
}

sealed interface DnsCheckResult {
    data class Found(
        val domain: String,
        val srvAnswers: List<String>,
        val aAnswers: List<String>,
        val cnameAnswers: List<String>
    ) : DnsCheckResult

    data class NotConfigured(val domain: String, val detail: String) : DnsCheckResult
    data class Error(val message: String) : DnsCheckResult
}

/**
 * Helper for Custom Domain DNS setup (root domain or subdomain) and real
 * verification via Google DNS-over-HTTPS (zero account, zero API key required).
 */
object CustomDomainDnsHelper {
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient by lazy { SecureUrlValidator.createHardenedPublicClient("MoonHost-DnsCheck/1.0") }

    fun normalizeDomain(raw: String): String =
        raw.trim()
            .lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .substringBefore(':')
            .trim('.')

    fun normalizeSubdomainLabel(raw: String): String =
        raw.trim()
            .lowercase()
            .replace(Regex("[^a-z0-9-]"), "")
            .trim('-')

    fun composeFullDomain(rootDomain: String, isSubdomain: Boolean, subdomainLabel: String): String {
        val root = normalizeDomain(rootDomain)
        if (root.isBlank()) return ""
        if (!isSubdomain) return root
        val sub = normalizeSubdomainLabel(subdomainLabel)
        if (sub.isBlank()) return root
        return if (root.startsWith("$sub.")) root else "$sub.$root"
    }

    fun isValidDomainInput(raw: String): Boolean {
        val clean = normalizeDomain(raw)
        if (clean.length < 4 || !clean.contains('.')) return false
        if (clean.startsWith('.') || clean.endsWith('.') || clean.contains("..")) return false
        val labels = clean.split('.')
        return labels.size >= 2 && labels.all { lbl ->
            lbl.isNotEmpty() &&
                !lbl.startsWith('-') &&
                !lbl.endsWith('-') &&
                lbl.all { it in 'a'..'z' || it in '0'..'9' || it == '-' }
        }
    }

    /**
     * Generates exact A / CNAME / SRV DNS records for either:
     * - Tunnel mode (e.g. Pinggy free.pinggy.io:443 endpoint -> SRV _minecraft._tcp + CNAME)
     * - Direct IP mode (Public IP or LAN IP -> A record + SRV if port != 25565)
     */
    fun buildDnsRecords(
        rootDomain: String,
        isSubdomain: Boolean,
        subdomainLabel: String,
        useTunnel: Boolean,
        tunnelEndpoint: String,
        directIp: String,
        localPort: Int
    ): List<GeneratedDnsRecord> {
        val cleanRoot = normalizeDomain(rootDomain).ifBlank { "example.com" }
        val cleanSub = if (isSubdomain) normalizeSubdomainLabel(subdomainLabel).ifBlank { "play" } else ""
        val hostName = if (isSubdomain) cleanSub else "@"
        val srvName = if (isSubdomain) "_minecraft._tcp.$cleanSub" else "_minecraft._tcp"
        val records = mutableListOf<GeneratedDnsRecord>()

        if (useTunnel) {
            val trimmedEp = tunnelEndpoint.trim()
            val tHost = trimmedEp.substringBefore(':').ifBlank { "<start-pinggy-tunnel>" }
            val tPort = trimmedEp.substringAfter(':', "").toIntOrNull()?.takeIf { it in 1..65535 } ?: localPort.coerceIn(1, 65535)
            records += GeneratedDnsRecord(
                type = "SRV",
                name = srvName,
                value = tHost,
                priority = 0,
                weight = 5,
                port = tPort,
                note = "Minecraft Java auto-routes $tHost:$tPort (DNS Only)"
            )
            records += GeneratedDnsRecord(
                type = "CNAME",
                name = hostName,
                value = tHost,
                note = if (isSubdomain) {
                    "Points $cleanSub.$cleanRoot to tunnel host (Proxy OFF / DNS Only)"
                } else {
                    "Root domain CNAME flattening required (Cloudflare DNS Only)"
                }
            )
        } else {
            val ipValue = directIp.trim().ifBlank { "203.0.113.10" }
            records += GeneratedDnsRecord(
                type = "A",
                name = hostName,
                value = ipValue,
                note = "Points directly to server IP (Proxy OFF / DNS Only)"
            )
            if (localPort != 25565) {
                val targetDomain = composeFullDomain(cleanRoot, isSubdomain, cleanSub)
                records += GeneratedDnsRecord(
                    type = "SRV",
                    name = srvName,
                    value = targetDomain,
                    priority = 0,
                    weight = 5,
                    port = localPort.coerceIn(1, 65535),
                    note = "Maps custom port $localPort so players omit :$localPort"
                )
            }
        }
        return records
    }

    suspend fun checkDnsOverHttps(fullDomain: String): DnsCheckResult = withContext(Dispatchers.IO) {
        val clean = normalizeDomain(fullDomain)
        if (clean.isBlank() || !clean.contains('.')) {
            return@withContext DnsCheckResult.Error("Enter a valid domain (e.g. example.com).")
        }
        runCatching {
            val srv = queryDoh("_minecraft._tcp.$clean", "SRV")
            val a = queryDoh(clean, "A")
            val cname = queryDoh(clean, "CNAME")
            if (srv.isEmpty() && a.isEmpty() && cname.isEmpty()) {
                DnsCheckResult.NotConfigured(clean, "No SRV, A, or CNAME DNS records found yet.")
            } else {
                DnsCheckResult.Found(clean, srv, a, cname)
            }
        }.getOrElse { err ->
            DnsCheckResult.Error(err.message ?: "DNS check failed.")
        }
    }

    private fun queryDoh(name: String, type: String): List<String> {
        val enc = URLEncoder.encode(name, "UTF-8")
        val url = "https://dns.google/resolve?name=$enc&type=$type"
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string().orEmpty()
            val root = json.parseToJsonElement(body).jsonObject
            val status = root["Status"]?.jsonPrimitive?.intOrNull ?: -1
            if (status != 0) return emptyList()
            val answers = root["Answer"]?.jsonArray ?: return emptyList()
            val expectedType = when (type) {
                "A" -> 1
                "CNAME" -> 5
                "SRV" -> 33
                else -> -1
            }
            return answers.mapNotNull { el ->
                val obj = el.jsonObject
                val t = obj["type"]?.jsonPrimitive?.intOrNull ?: -1
                if (expectedType == -1 || t == expectedType) {
                    obj["data"]?.jsonPrimitive?.content
                } else null
            }
        }
    }
}
