package com.example.core.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class ConsoleLevel(val tag: String) {
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERROR"),
    SUCCESS("SUCCESS"),
    CMD("CMD"),
    DEBUG("DEBUG")
}

enum class ConsoleFilter(val label: String) {
    ALL("ALL"),
    INFO("[INFO]"),
    WARN("[WARN]"),
    ERROR("[ERROR]"),
    MOONHOST("[MoonHost]"),
    CMD("[CMD]")
}

data class ConsoleLogEntry(
    val id: Long,
    val timestamp: String,
    val level: ConsoleLevel,
    val source: String,
    val message: String,
    val raw: String
) {
    fun matchesFilter(filter: ConsoleFilter): Boolean = when (filter) {
        ConsoleFilter.ALL -> true
        ConsoleFilter.INFO -> level == ConsoleLevel.INFO
        ConsoleFilter.WARN -> level == ConsoleLevel.WARN
        ConsoleFilter.ERROR -> level == ConsoleLevel.ERROR
        ConsoleFilter.MOONHOST -> source.equals("MoonHost", ignoreCase = true) || source.equals("Tunnel", ignoreCase = true)
        ConsoleFilter.CMD -> level == ConsoleLevel.CMD
    }

    fun formatted(): String = "[$timestamp] [${level.tag}] [$source]: $message"
}

enum class ServerRuntimePhase {
    IDLE,
    CHECKING,
    DOWNLOADING_JAR,
    STARTING,
    STOPPING,
    RUNNING,
    ERROR
}

object ConsoleLogParser {
    private val idCounter = AtomicLong(1L)
    private val timeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm:ss", Locale.US)
    }

    // Matches standard Minecraft log format: [14:02:11] [Server thread/INFO]: Starting minecraft server...
    private val mcLogRegex = Regex("""^\[(\d{2}:\d{2}:\d{2})]\s+\[([^/\]]+)/([A-Z]+)]:\s?(.*)$""")
    // Matches simpler bracketed format: [14:02:11 INFO]: message
    private val mcSimpleRegex = Regex("""^\[(\d{2}:\d{2}:\d{2})\s+([A-Z]+)]:\s?(.*)$""")
    // Matches Pinggy / tunnel output like: tcp://abcd-1234.a.pinggy.link:40527
    private val pinggyEndpointRegex = Regex("""(?:tcp://)?([a-zA-Z0-9.-]+\.(?:a\.)?(?:free\.)?pinggy\.(?:link|io|online)):(\d{2,5})""")

    fun nowTimestamp(): String = timeFormat.get()?.format(Date()) ?: "00:00:00"

    fun moonHostEvent(
        level: ConsoleLevel,
        message: String,
        source: String = "MoonHost",
        timestamp: String = nowTimestamp()
    ): ConsoleLogEntry {
        val raw = "[$timestamp] [${level.tag}] [$source]: $message"
        return ConsoleLogEntry(
            id = idCounter.getAndIncrement(),
            timestamp = timestamp,
            level = level,
            source = source,
            message = message,
            raw = raw
        )
    }

    fun parseMinecraftLine(rawLine: String): ConsoleLogEntry {
        val line = rawLine.trimEnd()
        mcLogRegex.matchEntire(line)?.let { m ->
            val ts = m.groupValues[1]
            val src = m.groupValues[2].ifBlank { "Server" }
            val lvlStr = m.groupValues[3]
            val msg = m.groupValues[4]
            val lvl = mapLevel(lvlStr, msg)
            return ConsoleLogEntry(idCounter.getAndIncrement(), ts, lvl, src, msg, line)
        }
        mcSimpleRegex.matchEntire(line)?.let { m ->
            val ts = m.groupValues[1]
            val lvlStr = m.groupValues[2]
            val msg = m.groupValues[3]
            val lvl = mapLevel(lvlStr, msg)
            return ConsoleLogEntry(idCounter.getAndIncrement(), ts, lvl, "Server", msg, line)
        }
        val inferred = inferLevelFromText(line)
        return ConsoleLogEntry(
            id = idCounter.getAndIncrement(),
            timestamp = nowTimestamp(),
            level = inferred,
            source = "Server",
            message = line,
            raw = line
        )
    }

    private fun mapLevel(raw: String, message: String): ConsoleLevel {
        val upper = raw.uppercase(Locale.US)
        return when {
            upper.contains("ERROR") || upper.contains("FATAL") || upper.contains("SEVERE") -> ConsoleLevel.ERROR
            upper.contains("WARN") -> ConsoleLevel.WARN
            upper.contains("DEBUG") || upper.contains("TRACE") -> ConsoleLevel.DEBUG
            message.contains("Done (", ignoreCase = true) && message.contains("For help", ignoreCase = true) -> ConsoleLevel.SUCCESS
            else -> ConsoleLevel.INFO
        }
    }

    private fun inferLevelFromText(text: String): ConsoleLevel = when {
        text.contains("exception", ignoreCase = true) ||
            text.contains("error", ignoreCase = true) ||
            text.contains("failed", ignoreCase = true) ||
            text.contains("fatal", ignoreCase = true) -> ConsoleLevel.ERROR
        text.contains("warn", ignoreCase = true) -> ConsoleLevel.WARN
        text.contains("done (", ignoreCase = true) -> ConsoleLevel.SUCCESS
        text.startsWith(">") -> ConsoleLevel.CMD
        else -> ConsoleLevel.INFO
    }

    fun parsePinggyEndpoint(text: String): Pair<String, Int>? {
        val match = pinggyEndpointRegex.find(text) ?: return null
        val host = match.groupValues[1]
        val port = match.groupValues[2].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        return host to port
    }

    fun formatForExport(entries: List<ConsoleLogEntry>): String = buildString {
        appendLine("# MoonHost Console Export (${nowTimestamp()})")
        entries.forEach { appendLine(it.raw.ifBlank { it.formatted() }) }
    }
}

data class FreeTunnelPreset(
    val id: String,
    val name: String,
    val hostPort: String,
    val commandTemplate: String,
    val noteKey: String,
    val supportsOneTapTermux: Boolean = false
)

data class FreeDomainPreset(
    val id: String,
    val name: String,
    val suffixHint: String,
    val url: String,
    val supportsSrv: Boolean,
    val noteKey: String
)

object FreeNetworkCatalog {
    val tunnelPresets: List<FreeTunnelPreset> = listOf(
        FreeTunnelPreset(
            id = "pinggy",
            name = "Pinggy Free TCP",
            hostPort = "free.pinggy.io:443",
            commandTemplate = "ssh -p 443 -o StrictHostKeyChecking=no -o ServerAliveInterval=30 -R0:localhost:{PORT} tcp@free.pinggy.io",
            noteKey = "tunnel_note_pinggy",
            supportsOneTapTermux = true
        ),
        FreeTunnelPreset(
            id = "portwarp",
            name = "Portwarp (TCP/UDP)",
            hostPort = "portwarp.net",
            commandTemplate = "# Install Portwarp agent in Termux and forward TCP {PORT} (free, no card required)",
            noteKey = "tunnel_note_portwarp"
        ),
        FreeTunnelPreset(
            id = "portmap",
            name = "Portmap.io (OpenVPN)",
            hostPort = "portmap.io",
            commandTemplate = "# Upload OpenVPN profile from portmap.io and map external TCP port -> 127.0.0.1:{PORT}",
            noteKey = "tunnel_note_portmap"
        ),
        FreeTunnelPreset(
            id = "tailscale",
            name = "Tailscale (Private Mesh)",
            hostPort = "tailscale.com",
            commandTemplate = "tailscale up # Friends join the same tailnet and connect via 100.x.y.z:{PORT}",
            noteKey = "tunnel_note_tailscale"
        )
    )

    val domainPresets: List<FreeDomainPreset> = listOf(
        FreeDomainPreset(
            id = "cloudns",
            name = "ClouDNS",
            suffixHint = "myserver.cloudns.nz",
            url = "https://www.cloudns.net",
            supportsSrv = true,
            noteKey = "domain_note_cloudns"
        ),
        FreeDomainPreset(
            id = "duckdns",
            name = "DuckDNS",
            suffixHint = "myserver.duckdns.org",
            url = "https://www.duckdns.org",
            supportsSrv = false,
            noteKey = "domain_note_duckdns"
        ),
        FreeDomainPreset(
            id = "freedns",
            name = "FreeDNS (afraid.org)",
            suffixHint = "myserver.mooo.com",
            url = "https://freedns.afraid.org",
            supportsSrv = false,
            noteKey = "domain_note_freedns"
        )
    )

    fun pinggyCommand(localPort: Int): String {
        val safePort = localPort.coerceIn(1, 65535)
        return "ssh -p 443 -o StrictHostKeyChecking=no -o ServerAliveInterval=30 -R0:localhost:$safePort tcp@free.pinggy.io"
    }
}
