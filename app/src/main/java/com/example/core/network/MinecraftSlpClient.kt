package com.example.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

sealed interface SlpResult {
    data class VerifiedMinecraft(
        val host: String,
        val port: Int,
        val versionName: String,
        val protocolVersion: Int,
        val onlinePlayers: Int,
        val maxPlayers: Int,
        val motd: String,
        val latencyMs: Long,
        val classification: NetworkClassification
    ) : SlpResult

    data class ProtocolError(
        val host: String,
        val port: Int,
        val reason: String,
        val classification: NetworkClassification
    ) : SlpResult

    data class Timeout(
        val host: String,
        val port: Int,
        val classification: NetworkClassification
    ) : SlpResult

    data class Offline(
        val host: String,
        val port: Int,
        val reason: String,
        val classification: NetworkClassification
    ) : SlpResult

    data class Unverified(
        val reason: String
    ) : SlpResult
}

/**
 * Real Minecraft Java Edition Server List Ping (SLP) client implementing:
 * 1) VarInt-framed Handshake packet (0x00, next state = 1 Status)
 * 2) Status Request packet (0x00)
 * 3) Status JSON response validation & parsing
 * 4) Ping/Pong packet (0x01) for RTT measurement
 * Distinguishes an open non-Minecraft TCP port from an actual responding Minecraft server.
 */
object MinecraftSlpClient {
    private const val MAX_PACKET_BYTES = 1_048_576 // 1 MB guard
    private const val PROTOCOL_FALLBACK = 769 // 1.21.4 status probe
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun ping(host: String, port: Int = 25565, timeoutMs: Int = 5_000): SlpResult = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        val classification = NetworkClassifier.classifyHost(cleanHost)
        if (cleanHost.isEmpty() || port !in 1..65535) {
            return@withContext SlpResult.Unverified("Invalid Minecraft host or port.")
        }
        val socket = Socket()
        try {
            socket.soTimeout = timeoutMs
            socket.connect(InetSocketAddress(cleanHost, port), timeoutMs)
            val out = DataOutputStream(socket.getOutputStream())
            val input = DataInputStream(socket.getInputStream())
            performSlpExchange(out, input, cleanHost, port, classification)
        } catch (_: SocketTimeoutException) {
            SlpResult.Timeout(cleanHost, port, classification)
        } catch (e: IOException) {
            SlpResult.Offline(cleanHost, port, e.message ?: "Connection refused", classification)
        } finally {
            runCatching { socket.close() }
        }
    }

    /**
     * Exposed internally for deterministic JVM unit testing over piped/byte-array streams.
     */
    internal fun performSlpExchange(
        out: OutputStream,
        input: InputStream,
        host: String,
        port: Int,
        classification: NetworkClassification = NetworkClassifier.classifyHost(host)
    ): SlpResult {
        return try {
            // 1. Handshake packet (packetId=0x00)
            val handshakeBody = ByteArrayOutputStream().apply {
                writeVarInt(this, 0x00)
                writeVarInt(this, PROTOCOL_FALLBACK)
                val hostBytes = host.toByteArray(Charsets.UTF_8)
                writeVarInt(this, hostBytes.size)
                write(hostBytes)
                write((port ushr 8) and 0xFF)
                write(port and 0xFF)
                writeVarInt(this, 1) // Next state: status
            }.toByteArray()
            writeVarInt(out, handshakeBody.size)
            out.write(handshakeBody)

            // 2. Status Request packet (length=1, packetId=0x00)
            writeVarInt(out, 1)
            writeVarInt(out, 0x00)
            out.flush()

            // 3. Read Status Response packet
            val packetLength = readVarInt(input)
            if (packetLength <= 0 || packetLength > MAX_PACKET_BYTES) {
                return SlpResult.ProtocolError(
                    host, port,
                    "TCP port is open, but response length ($packetLength) is not valid Minecraft SLP.",
                    classification
                )
            }
            val packetId = readVarInt(input)
            if (packetId != 0x00) {
                return SlpResult.ProtocolError(
                    host, port,
                    "TCP port is open, but packet ID (0x${packetId.toString(16)}) is not Minecraft status.",
                    classification
                )
            }
            val jsonLength = readVarInt(input)
            if (jsonLength <= 0 || jsonLength > MAX_PACKET_BYTES) {
                return SlpResult.ProtocolError(
                    host, port,
                    "Invalid JSON payload length ($jsonLength) from open TCP port.",
                    classification
                )
            }
            val jsonBytes = ByteArray(jsonLength)
            readFully(input, jsonBytes)
            val jsonString = String(jsonBytes, Charsets.UTF_8)

            val parsed = parseStatusJson(jsonString)
                ?: return SlpResult.ProtocolError(
                    host, port,
                    "Port responded, but payload is not a valid Minecraft status JSON.",
                    classification
                )

            // 4. Optional Ping/Pong RTT measurement (packetId=0x01)
            val latencyMs = measurePingPong(out, input)

            SlpResult.VerifiedMinecraft(
                host = host,
                port = port,
                versionName = parsed.versionName,
                protocolVersion = parsed.protocolVersion,
                onlinePlayers = parsed.onlinePlayers,
                maxPlayers = parsed.maxPlayers,
                motd = parsed.motd,
                latencyMs = latencyMs,
                classification = classification
            )
        } catch (e: EOFException) {
            SlpResult.ProtocolError(
                host, port,
                "Port accepted TCP connection but closed before returning Minecraft SLP status.",
                classification
            )
        } catch (e: IOException) {
            SlpResult.ProtocolError(
                host, port,
                e.message ?: "Non-Minecraft protocol response on TCP port $port.",
                classification
            )
        }
    }

    private fun measurePingPong(out: OutputStream, input: InputStream): Long {
        return try {
            val payload = System.currentTimeMillis()
            val pingBody = ByteArrayOutputStream().apply {
                writeVarInt(this, 0x01)
                for (shift in 56 downTo 0 step 8) {
                    write(((payload ushr shift) and 0xFFL).toInt())
                }
            }.toByteArray()
            val start = System.currentTimeMillis()
            writeVarInt(out, pingBody.size)
            out.write(pingBody)
            out.flush()
            val len = readVarInt(input)
            if (len in 1..64) {
                val id = readVarInt(input)
                if (id == 0x01) {
                    val pongBytes = ByteArray(8)
                    readFully(input, pongBytes)
                    (System.currentTimeMillis() - start).coerceAtLeast(1L)
                } else 0L
            } else 0L
        } catch (_: Exception) {
            0L
        }
    }

    internal data class ParsedStatus(
        val versionName: String,
        val protocolVersion: Int,
        val onlinePlayers: Int,
        val maxPlayers: Int,
        val motd: String
    )

    internal fun parseStatusJson(raw: String): ParsedStatus? {
        return try {
            val root = json.parseToJsonElement(raw).jsonObject
            val versionObj = root["version"]?.jsonObject ?: return null
            val playersObj = root["players"]?.jsonObject ?: return null
            val versionName = versionObj["name"]?.jsonPrimitive?.content ?: return null
            val protocol = versionObj["protocol"]?.jsonPrimitive?.intOrNull ?: 0
            val online = playersObj["online"]?.jsonPrimitive?.intOrNull ?: 0
            val max = playersObj["max"]?.jsonPrimitive?.intOrNull ?: 0
            val motd = extractMotd(root)
            ParsedStatus(versionName, protocol, online, max, motd)
        } catch (_: Exception) {
            null
        }
    }

    private fun extractMotd(root: JsonObject): String {
        val desc = root["description"] ?: return ""
        return runCatching {
            if (desc is JsonObject) desc["text"]?.jsonPrimitive?.content.orEmpty()
            else desc.jsonPrimitive.content
        }.getOrDefault("")
    }

    internal fun writeVarInt(out: OutputStream, value: Int) {
        var v = value
        while (true) {
            if ((v and 0x7F.inv()) == 0) {
                out.write(v)
                return
            }
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
    }

    internal fun readVarInt(input: InputStream): Int {
        var numRead = 0
        var result = 0
        while (true) {
            val read = input.read()
            if (read == -1) throw EOFException("Unexpected end of stream reading VarInt")
            val value = read and 0x7F
            result = result or (value shl (7 * numRead))
            numRead++
            if (numRead > 5) throw IOException("VarInt too large")
            if ((read and 0x80) == 0) break
        }
        return result
    }

    private fun readFully(input: InputStream, buffer: ByteArray) {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read == -1) throw EOFException("Unexpected end of stream")
            offset += read
        }
    }
}
