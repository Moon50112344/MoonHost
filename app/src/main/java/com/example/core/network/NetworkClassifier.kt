package com.example.core.network

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

enum class NetworkScope(val label: String, val externallyReachable: Boolean) {
    LOOPBACK("Localhost (This Device Only)", false),
    LAN_PRIVATE("Local Wi-Fi / LAN Only", false),
    CGNAT("Carrier-Grade NAT (CGNAT)", false),
    LINK_LOCAL("Link-Local (Non-Routable)", false),
    IPV6_ULA("IPv6 Private (ULA)", false),
    IPV6_PUBLIC("Public IPv6", true),
    PUBLIC_IPV4("Public IPv4", true),
    DOMAIN_UNVERIFIED("Domain (External Unverified)", false)
}

data class NetworkClassification(
    val host: String,
    val scope: NetworkScope,
    val summary: String,
    val playerGuidance: String
)

/**
 * Distinguishes SSH control channel reachability from real Minecraft player reachability
 * across localhost, LAN, CGNAT (100.64.0.0/10), private IPv6, and public addresses.
 */
object NetworkClassifier {
    fun classifyHost(rawHost: String): NetworkClassification {
        val host = rawHost.trim().trim('[', ']')
        if (host.isEmpty()) {
            return NetworkClassification(
                host = host,
                scope = NetworkScope.DOMAIN_UNVERIFIED,
                summary = "No host configured",
                playerGuidance = "Enter a Termux SSH host or server address to verify reachability."
            )
        }
        val lower = host.lowercase()
        if (lower == "localhost" || lower == "127.0.0.1" || lower == "::1") {
            return NetworkClassification(
                host = host,
                scope = NetworkScope.LOOPBACK,
                summary = "Loopback (127.0.0.1)",
                playerGuidance = "Only players on this exact Android device can join via localhost. External players need your Wi-Fi IP, router port forwarding, or a tunnel."
            )
        }

        // Only parse literal IP strings offline so tests remain deterministic without DNS
        val literalBytes = parseLiteralIpBytes(host)
        if (literalBytes != null) {
            val addr = InetAddress.getByAddress(literalBytes)
            return classifyInetAddress(host, addr)
        }

        return NetworkClassification(
            host = host,
            scope = NetworkScope.DOMAIN_UNVERIFIED,
            summary = "Hostname ($host)",
            playerGuidance = "Hostname reachability cannot be verified until a live Minecraft Server List Ping succeeds from an external network."
        )
    }

    fun classifyInetAddress(host: String, address: InetAddress): NetworkClassification {
        if (address.isLoopbackAddress) {
            return NetworkClassification(
                host,
                NetworkScope.LOOPBACK,
                "Loopback (${address.hostAddress})",
                "Reachable only on this device. Other players cannot connect directly."
            )
        }
        if (address.isLinkLocalAddress) {
            return NetworkClassification(
                host,
                NetworkScope.LINK_LOCAL,
                "Link-Local (${address.hostAddress})",
                "Link-local addresses only work on the immediate physical segment."
            )
        }
        if (address is Inet4Address) {
            val b = address.address
            val o0 = b[0].toInt() and 0xFF
            val o1 = b[1].toInt() and 0xFF
            return when {
                o0 == 100 && o1 in 64..127 -> NetworkClassification(
                    host,
                    NetworkScope.CGNAT,
                    "CGNAT (${address.hostAddress})",
                    "Your ISP uses Carrier-Grade NAT (100.64.0.0/10). Router port forwarding usually will not expose this server to the public internet."
                )
                o0 == 10 || (o0 == 172 && o1 in 16..31) || (o0 == 192 && o1 == 168) -> NetworkClassification(
                    host,
                    NetworkScope.LAN_PRIVATE,
                    "Private LAN (${address.hostAddress})",
                    "Players on the same Wi-Fi/LAN can join directly. Remote players require router port forwarding on TCP 25565 or a tunnel."
                )
                else -> NetworkClassification(
                    host,
                    NetworkScope.PUBLIC_IPV4,
                    "Public IPv4 (${address.hostAddress})",
                    "Looks publicly routable. Confirm external reachability with a live Minecraft status ping from mobile data or another network."
                )
            }
        }
        if (address is Inet6Address) {
            val b = address.address
            val b0 = b[0].toInt() and 0xFF
            val b1 = b[1].toInt() and 0xFF
            return when {
                (b0 and 0xFE) == 0xFC -> NetworkClassification(
                    host,
                    NetworkScope.IPV6_ULA,
                    "IPv6 Private ULA",
                    "Unique local IPv6 address — reachable only inside your private network."
                )
                b0 == 0xFE && (b1 and 0xC0) == 0x80 -> NetworkClassification(
                    host,
                    NetworkScope.LINK_LOCAL,
                    "IPv6 Link-Local",
                    "Only reachable on the local network link."
                )
                else -> NetworkClassification(
                    host,
                    NetworkScope.IPV6_PUBLIC,
                    "Public IPv6",
                    "Public IPv6 address detected. Ensure your router firewall allows inbound TCP 25565 for IPv6 players."
                )
            }
        }
        return NetworkClassification(
            host,
            NetworkScope.DOMAIN_UNVERIFIED,
            "Unclassified address",
            "Verify reachability with a real Minecraft status ping."
        )
    }

    internal fun parseLiteralIpBytes(host: String): ByteArray? {
        val ipv4Parts = host.split('.')
        if (ipv4Parts.size == 4 && ipv4Parts.all { it.toIntOrNull() in 0..255 }) {
            return ByteArray(4) { i -> ipv4Parts[i].toInt().toByte() }
        }
        if (host.contains(':')) {
            return runCatching {
                val addr = InetAddress.getByName(host)
                addr.address
            }.getOrNull()
        }
        return null
    }
}
