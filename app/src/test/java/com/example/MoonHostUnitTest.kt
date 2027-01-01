package com.example

import com.example.core.common.LocalizationManager
import com.example.core.common.MoonHostErrorCode
import com.example.core.common.Validators
import com.example.core.data.AuthBackendResult
import com.example.core.data.AuthOtpBackendClient
import com.example.core.data.OtpChallenge
import com.example.core.data.OtpPurpose
import com.example.core.data.OtpRules
import com.example.core.network.AddonEcosystem
import com.example.core.network.AddonSourceProvider
import com.example.core.network.MinecraftSlpClient
import com.example.core.network.MinecraftSoftwareCatalog
import com.example.core.network.ModPluginResolver
import com.example.core.network.NetworkClassifier
import com.example.core.network.NetworkScope
import com.example.core.network.SlpResult
import com.example.core.security.DownloadSizeExceededException
import com.example.core.security.SecureUrlValidator
import com.example.core.security.UnsafeUrlException
import com.example.core.security.ZipSafety
import com.example.core.ssh.TermuxScripts
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MoonHostUnitTest {

    @Test
    fun gmailDomainValidation_acceptsOnlyGmail() {
        assertTrue(Validators.isValidGmail("player.one@gmail.com"))
        assertTrue(Validators.isValidGmail("  USER+tag@GMAIL.COM "))
        assertFalse(Validators.isValidGmail("user@yahoo.com"))
        assertFalse(Validators.isValidGmail("user@outlook.com"))
        assertFalse(Validators.isValidGmail("user@gmail.com.evil.org"))
        assertFalse(Validators.isValidGmail("not-an-email"))
    }

    @Test
    fun otpRules_enforceExpiryCooldownAndLockout() {
        val now = 1_000_000L
        val ch = OtpChallenge("id1", "user@gmail.com", OtpPurpose.REGISTER, now + 300_000L, now + 60_000L, 5)
        assertFalse(OtpRules.isExpired(ch, now + 10_000L))
        assertTrue(OtpRules.isExpired(ch, now + 300_000L))
        assertFalse(OtpRules.canResend(ch, now + 30_000L))
        assertTrue(OtpRules.canResend(ch, now + 60_000L))
        assertTrue(OtpRules.isLockedOut(ch.copy(remainingAttempts = 0)))
        assertEquals(60L, OtpRules.remainingResendCooldownSeconds(ch, now))
    }

    @Test
    fun unconfiguredOtpBackend_returnsHonestErrorWithoutFakeOtp() = runBlocking {
        val client = AuthOtpBackendClient(baseUrl = "")
        assertFalse(client.isConfigured)
        val res = client.register("moon@gmail.com", "StrongPass123")
        assertTrue(res is AuthBackendResult.Error)
        assertEquals(MoonHostErrorCode.OTP_BACKEND_NOT_CONFIGURED, (res as AuthBackendResult.Error).error.code)
    }

    @Test
    fun urlValidator_blocksHttpPrivateIpv4MappedIpv6AndNonCanonicalIps() {
        // Plain HTTP blocked on external
        assertThrowsUnsafe { SecureUrlValidator.validateHttpsUrl("http://example.com/file.zip") }
        assertThrowsUnsafe { SecureUrlValidator.validateHttpsUrl("https://localhost/file.zip") }
        assertThrowsUnsafe { SecureUrlValidator.validateHttpsUrl("https://2130706433/file.zip") }
        assertThrowsUnsafe { SecureUrlValidator.validateHttpsUrl("https://0177.0.0.1/file.zip") }
        assertThrowsUnsafe { SecureUrlValidator.validateHttpsUrl("https://0x7f000001/file.zip") }

        // Public IPv4 allowed
        assertTrue(SecureUrlValidator.isPubliclyRoutableAddress(InetAddress.getByName("1.1.1.1")))
        // Private / CGNAT / Link-local / Loopback blocked
        assertFalse(SecureUrlValidator.isPubliclyRoutableAddress(InetAddress.getByName("127.0.0.1")))
        assertFalse(SecureUrlValidator.isPubliclyRoutableAddress(InetAddress.getByName("10.0.0.5")))
        assertFalse(SecureUrlValidator.isPubliclyRoutableAddress(InetAddress.getByName("192.168.1.1")))
        assertFalse(SecureUrlValidator.isPubliclyRoutableAddress(InetAddress.getByName("100.64.0.10")))
        assertFalse(SecureUrlValidator.isPubliclyRoutableAddress(InetAddress.getByName("169.254.169.254")))
        // IPv4-mapped IPv6 wrapping loopback/private blocked
        assertFalse(SecureUrlValidator.isPubliclyRoutableAddress(InetAddress.getByAddress(
            byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0xFF.toByte(), 0xFF.toByte(), 127, 0, 0, 1)
        )))
        assertFalse(SecureUrlValidator.isPubliclyRoutableAddress(InetAddress.getByAddress(
            byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0xFF.toByte(), 0xFF.toByte(), 169.toByte(), 254.toByte(), 169.toByte(), 254.toByte())
        )))
    }

    @Test
    fun streamedByteCap_rejectsOverflowEvenWithoutContentLength() {
        val data = ByteArray(1024) { 1 }
        val limited = SecureUrlValidator.limitedInputStream(ByteArrayInputStream(data), 512L)
        var threw = false
        try {
            limited.readBytes()
        } catch (_: DownloadSizeExceededException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun gitHubBlobUrl_convertsToRaw() {
        val raw = ModPluginResolver.convertGitHubBlobToRaw("https://github.com/Moon50112344/test-1/blob/main/download.zip")
        assertEquals("https://raw.githubusercontent.com/Moon50112344/test-1/main/download.zip", raw)
        assertEquals(AddonSourceProvider.MODRINTH, ModPluginResolver.classifyUrl("https://modrinth.com/plugin/essentialsx"))
        assertEquals(AddonSourceProvider.CURSEFORGE, ModPluginResolver.classifyUrl("https://www.curseforge.com/minecraft/mc-mods/sodium"))
        assertEquals(AddonSourceProvider.GITLAB, ModPluginResolver.classifyUrl("https://gitlab.com/group/repo/-/releases"))
    }

    @Test
    fun zipAnalyzer_acceptsSampleArchiveWithoutPluginsOrExtraDimensionsAndBlocksZipSlip() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            listOf(
                "server.properties",
                "bukkit.yml",
                "spigot.yml",
                "ops.json",
                "commands.yml",
                "whitelist.json",
                "banned-ips.json",
                "banned-players.json",
                "world/level.dat",
                "../../evil.sh"
            ).forEach { name ->
                zos.putNextEntry(ZipEntry(name))
                zos.write("test".toByteArray())
                zos.closeEntry()
            }
        }
        val report = ZipSafety.analyzeZipStream(ByteArrayInputStream(baos.toByteArray()))
        assertTrue(report.isValidZip)
        assertTrue(report.hasServerProperties)
        assertTrue(report.hasWorld)
        assertFalse(report.hasPluginsDirOrZip)
        assertFalse(report.hasWorldNether)
        assertFalse(report.hasWorldEnd)
        assertEquals(1, report.blockedUnsafeEntries.size)
        assertTrue(report.missingOptional.any { it.contains("plugins") })
        assertTrue(report.missingOptional.any { it.contains("world_nether") })
        assertTrue(report.missingOptional.any { it.contains("world_the_end") })
    }

    @Test
    fun minecraftSlp_parsesValidStatusAndRejectsNonMinecraftPort() {
        val json = """{"version":{"name":"Paper 1.21.4","protocol":769},"players":{"max":20,"online":3},"description":{"text":"Lunar Survival"}}"""
        val jsonBytes = json.toByteArray(Charsets.UTF_8)
        val inner = ByteArrayOutputStream().apply {
            MinecraftSlpClient.writeVarInt(this, 0x00)
            MinecraftSlpClient.writeVarInt(this, jsonBytes.size)
            write(jsonBytes)
        }.toByteArray()
        val serverResp = ByteArrayOutputStream().apply {
            MinecraftSlpClient.writeVarInt(this, inner.size)
            write(inner)
            // Pong packet
            MinecraftSlpClient.writeVarInt(this, 9)
            MinecraftSlpClient.writeVarInt(this, 0x01)
            write(ByteArray(8))
        }.toByteArray()

        val ok = MinecraftSlpClient.performSlpExchange(ByteArrayOutputStream(), ByteArrayInputStream(serverResp), "127.0.0.1", 25565)
        assertTrue(ok is SlpResult.VerifiedMinecraft)
        val verified = ok as SlpResult.VerifiedMinecraft
        assertEquals("Paper 1.21.4", verified.versionName)
        assertEquals(3, verified.onlinePlayers)
        assertEquals(20, verified.maxPlayers)

        val httpGarbage = "HTTP/1.1 200 OK\r\n\r\n<html>hello</html>".toByteArray()
        val err = MinecraftSlpClient.performSlpExchange(ByteArrayOutputStream(), ByteArrayInputStream(httpGarbage), "127.0.0.1", 25565)
        assertTrue(err is SlpResult.ProtocolError)
    }

    @Test
    fun softwareCompatibility_andNetworkClassifier() {
        assertTrue(MinecraftSoftwareCatalog.isAddonCompatible("PAPER", AddonEcosystem.BUKKIT_PLUGIN))
        assertFalse(MinecraftSoftwareCatalog.isAddonCompatible("FABRIC", AddonEcosystem.BUKKIT_PLUGIN))
        assertFalse(MinecraftSoftwareCatalog.isAddonCompatible("PAPER", AddonEcosystem.MOD_FABRIC_QUILT))
        assertEquals(21, MinecraftSoftwareCatalog.recommendedJavaMajor("1.21.4"))
        assertEquals(17, MinecraftSoftwareCatalog.recommendedJavaMajor("1.20.4"))
        assertEquals(8, MinecraftSoftwareCatalog.recommendedJavaMajor("1.16.5"))

        assertEquals(NetworkScope.LOOPBACK, NetworkClassifier.classifyHost("127.0.0.1").scope)
        assertEquals(NetworkScope.LAN_PRIVATE, NetworkClassifier.classifyHost("192.168.1.42").scope)
        assertEquals(NetworkScope.CGNAT, NetworkClassifier.classifyHost("100.64.5.1").scope)
        assertEquals(NetworkScope.PUBLIC_IPV4, NetworkClassifier.classifyHost("8.8.8.8").scope)
    }

    @Test
    fun localization_supports13LanguagesRtlAndEnglishFallback() {
        assertEquals(13, LocalizationManager.supportedLanguages.size)
        assertTrue(LocalizationManager.languageForCode("ar").isRtl)
        assertFalse(LocalizationManager.languageForCode("en").isRtl)
        assertNotNull(LocalizationManager.string("ar", "get_started"))
        assertEquals(LocalizationManager.string("en", "intro_title"), LocalizationManager.string("unknown-lang", "intro_title"))
    }

    @Test
    fun termuxScripts_containTrapsAndProtectedRestoreExclusions() {
        assertTrue(TermuxScripts.BACKUP_SCRIPT.contains("trap cleanup EXIT INT TERM HUP"))
        assertTrue(TermuxScripts.BACKUP_SCRIPT.contains("save-on"))
        assertTrue(TermuxScripts.SUPERVISOR_SCRIPT.contains("STALE_FENCING_TOKEN"))
        assertTrue(TermuxScripts.SUPERVISOR_SCRIPT.contains("/proc/"))
        assertTrue(TermuxScripts.RESTORE_SCRIPT.contains(".fencing_token"))
        assertTrue(TermuxScripts.RESTORE_SCRIPT.contains(".moonhost_run.json"))
        assertTrue(TermuxScripts.RESTORE_SCRIPT.contains("rollback_now"))
        assertTrue(TermuxScripts.SCHEDULER_SCRIPT.contains("backup_schedules.tsv"))
    }

    private fun assertThrowsUnsafe(block: () -> Unit) {
        var threw = false
        try {
            block()
        } catch (_: UnsafeUrlException) {
            threw = true
        }
        assertTrue("Expected UnsafeUrlException", threw)
    }
}
