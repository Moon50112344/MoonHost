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

    @Test
    fun networkHostAndArchiveValidators_blockUnsafeInput() {
        assertTrue(Validators.isValidPublicHost("192.168.1.50"))
        assertTrue(Validators.isValidPublicHost("play.example.com"))
        assertTrue(Validators.isValidPublicHost("free-relay.playit.gg"))
        assertTrue(Validators.isValidPublicHost(""))
        assertFalse(Validators.isValidPublicHost("https://play.example.com"))
        assertFalse(Validators.isValidPublicHost("evil.com; rm -rf /"))
        assertFalse(Validators.isValidPublicHost("host with space"))

        assertTrue(Validators.isValidArchiveName("backup_lunar_12345.tar.gz"))
        assertFalse(Validators.isValidArchiveName("../escape.tar.gz"))
        assertFalse(Validators.isValidArchiveName("sub/backup.tar.gz"))
        assertFalse(Validators.isValidArchiveName("backup.zip"))
    }

    @Test
    fun serverMetadata_effectiveEndpointAndDeleteGuard() {
        val srv = com.example.core.data.ServerMetadata(
            name = "Test",
            directoryName = "test_srv",
            serverPort = 25565L,
            networkMode = "PUBLIC_EXTERNAL_IP",
            publicAddress = "relay.example.net",
            publicPort = 19132L
        )
        assertEquals("relay.example.net", srv.effectivePlayerHost("192.168.1.10"))
        assertEquals(19132, srv.effectivePlayerPort())
        assertEquals(
            com.example.core.data.ServerNetworkMode.PUBLIC_EXTERNAL_IP,
            com.example.core.data.ServerNetworkMode.fromKey(srv.networkMode)
        )
        assertEquals("TERMUX", com.example.core.data.BackupDestination.DEVICE.storageLocation)
        assertEquals("GOOGLE_DRIVE", com.example.core.data.BackupDestination.GOOGLE_DRIVE.storageLocation)
        assertTrue(TermuxScripts.SUPERVISOR_SCRIPT.contains("INVALID_SERVER_ID"))
        assertTrue(TermuxScripts.SUPERVISOR_SCRIPT.contains("delete)"))
    }

    @Test
    fun termsPolicy_prohibitsGamblingAndScams() {
        val viBody = LocalizationManager.string("vi", "terms_prohibited_body").lowercase()
        val enBody = LocalizationManager.string("en", "terms_prohibited_body").lowercase()
        assertTrue(viBody.contains("cờ bạc"))
        assertTrue(viBody.contains("lừa đảo"))
        assertTrue(enBody.contains("gambling"))
        assertTrue(enBody.contains("scam"))
    }

    @Test
    fun all13Languages_coverAllEnglishKeys() {
        val englishKeys = com.example.core.common.TranslationCatalog.ENGLISH.keys
        assertEquals(13, LocalizationManager.supportedLanguages.size)
        LocalizationManager.supportedLanguages.forEach { lang ->
            val bundle = com.example.core.common.TranslationCatalog.bundleFor(lang.code)
            val missing = englishKeys.filter { key -> bundle[key].isNullOrBlank() }
            assertTrue("Language '${lang.code}' is missing keys: $missing", missing.isEmpty())
        }
    }

    @Test
    fun serverPropertiesCodec_preservesUnknownKeysAndMapsCrackedAndVoid() {
        val raw = """
            # Sample properties
            motd=Hello Moon
            online-mode=true
            custom-mod-flag=keep_me
            max-players=12
        """.trimIndent()
        val parsed = com.example.core.data.ServerPropertiesCodec.parse(raw)
        assertEquals("Hello Moon", parsed.motd)
        assertFalse(parsed.crackedAllowed)
        assertEquals(12, parsed.maxPlayers)

        val updated = parsed.copy(
            crackedAllowed = true,
            levelSeed = "123456789",
            levelType = com.example.core.data.ServerPropertiesCodec.WORLD_TYPE_VOID,
            maxPlayers = 30
        )
        val serialized = com.example.core.data.ServerPropertiesCodec.apply(raw, updated)
        assertTrue(serialized.contains("online-mode=false"))
        assertTrue(serialized.contains("level-seed=123456789"))
        assertTrue(serialized.contains("max-players=30"))
        assertTrue(serialized.contains("custom-mod-flag=keep_me"))
        assertTrue(serialized.contains("minecraft:the_void"))
        assertTrue(serialized.contains("level-type=minecraft:flat"))
    }

    @Test
    fun worldFolderValidator_blocksTraversalAndSpecialChars() {
        assertTrue(Validators.isValidWorldFolderName("world"))
        assertTrue(Validators.isValidWorldFolderName("world_nether"))
        assertTrue(Validators.isValidWorldFolderName("skyblock-2"))
        assertFalse(Validators.isValidWorldFolderName("../world"))
        assertFalse(Validators.isValidWorldFolderName("world/sub"))
        assertFalse(Validators.isValidWorldFolderName("bad;rm"))
        assertFalse(Validators.isValidWorldFolderName(""))
    }

    @Test
    fun consoleLogParser_parsesLevelsFiltersAndExports() {
        val infoLine = com.example.core.common.ConsoleLogParser.parseMinecraftLine("[14:02:11] [Server thread/INFO]: Starting minecraft server version 1.21.4")
        val warnLine = com.example.core.common.ConsoleLogParser.parseMinecraftLine("[14:02:12] [Server thread/WARN]: Can't keep up!")
        val errLine = com.example.core.common.ConsoleLogParser.parseMinecraftLine("[14:02:13] [Server thread/ERROR]: Port 25565 already in use")
        val mhLine = com.example.core.common.ConsoleLogParser.moonHostEvent(com.example.core.common.ConsoleLevel.INFO, "Downloading Paper 1.21.4 JAR...")
        val cmdLine = com.example.core.common.ConsoleLogParser.moonHostEvent(com.example.core.common.ConsoleLevel.CMD, "> list", source = "Command")

        assertEquals(com.example.core.common.ConsoleLevel.INFO, infoLine.level)
        assertEquals(com.example.core.common.ConsoleLevel.WARN, warnLine.level)
        assertEquals(com.example.core.common.ConsoleLevel.ERROR, errLine.level)

        val entries = listOf(infoLine, warnLine, errLine, mhLine, cmdLine)
        assertEquals(2, entries.count { it.matchesFilter(com.example.core.common.ConsoleFilter.INFO) })
        assertEquals(1, entries.count { it.matchesFilter(com.example.core.common.ConsoleFilter.ERROR) })
        assertEquals(1, entries.count { it.matchesFilter(com.example.core.common.ConsoleFilter.MOONHOST) })
        assertEquals(1, entries.count { it.matchesFilter(com.example.core.common.ConsoleFilter.CMD) })

        val exported = com.example.core.common.ConsoleLogParser.formatForExport(entries)
        assertTrue(exported.contains("[MoonHost]"))
        assertTrue(exported.contains("Downloading Paper 1.21.4 JAR..."))
        assertTrue(exported.contains("Port 25565 already in use"))
    }

    @Test
    fun pinggyEndpointParser_andFreeTunnelCommand() {
        val sample = "Allocated port for you: tcp://rnxxd-123-45.a.pinggy.link:40527\nForwarding to localhost:25565"
        val parsed = com.example.core.common.ConsoleLogParser.parsePinggyEndpoint(sample)
        assertNotNull(parsed)
        assertEquals("rnxxd-123-45.a.pinggy.link", parsed!!.first)
        assertEquals(40527, parsed.second)

        val cmd = com.example.core.common.FreeNetworkCatalog.pinggyCommand(25565)
        assertTrue(cmd.contains("free.pinggy.io"))
        assertTrue(cmd.contains("-p 443"))
        assertTrue(cmd.contains("25565"))
    }

    @Test
    fun modrinthFacets_matchPluginAndModLoaders() {
        val pluginFacets = ModPluginResolver.buildModrinthFacets("PAPER", "1.21.4", isPluginTab = true, includeMcVersion = true)
        assertTrue(pluginFacets.contains("project_type:plugin"))
        assertTrue(pluginFacets.contains("categories:paper"))
        assertTrue(pluginFacets.contains("versions:1.21.4"))

        val fabricFacets = ModPluginResolver.buildModrinthFacets("FABRIC", "1.21.4", isPluginTab = false, includeMcVersion = true)
        assertTrue(fabricFacets.contains("project_type:mod"))
        assertTrue(fabricFacets.contains("categories:fabric"))

        val forgeFacets = ModPluginResolver.buildModrinthFacets("FORGE", "1.20.1", isPluginTab = false, includeMcVersion = false)
        assertTrue(forgeFacets.contains("categories:forge"))
        assertFalse(forgeFacets.contains("versions:"))
    }

    @Test
    fun termuxScripts_neverInvokeRootCommands() {
        val allScripts = listOf(
            TermuxScripts.bootstrapScript(),
            TermuxScripts.SUPERVISOR_SCRIPT,
            TermuxScripts.BACKUP_SCRIPT,
            TermuxScripts.SCHEDULER_SCRIPT,
            TermuxScripts.RESTORE_SCRIPT
        ).joinToString("\n")
        val rootPattern = Regex("""(^|[\s;&|])(sudo|su)(\s|$)""", RegexOption.MULTILINE)
        assertFalse("Termux scripts must never call su or sudo!", rootPattern.containsMatchIn(allScripts))
    }

    @Test
    fun supervisorScript_closesFlockFdAndUsesRevisionedLock() {
        assertTrue(TermuxScripts.SUPERVISOR_REVISION >= 2)
        assertTrue(TermuxScripts.SUPERVISOR_SCRIPT.contains("MOONHOST_SUPERVISOR_REV=${TermuxScripts.SUPERVISOR_REVISION}"))
        assertTrue(TermuxScripts.SUPERVISOR_SCRIPT.contains(".mh_op.lock"))
        assertTrue(TermuxScripts.SUPERVISOR_SCRIPT.contains("flock -w 10 9"))
        assertTrue(TermuxScripts.SUPERVISOR_SCRIPT.contains("exec 9>&-; tmux new-session"))
        assertTrue(TermuxScripts.SUPERVISOR_SCRIPT.contains("9>&-"))
        assertTrue(TermuxScripts.BACKUP_SCRIPT.contains("flock -w 10 8"))
        assertTrue(TermuxScripts.BACKUP_SCRIPT.contains("8>&-"))
        assertTrue(TermuxScripts.BACKUP_SCRIPT.contains("--exclude='.mh_op.lock'"))
        assertTrue(TermuxScripts.RESTORE_SCRIPT.contains(".mh_op.lock"))
        assertTrue(ZipSafety.PROTECTED_INTERNAL_NAMES.contains(".mh_op.lock"))
    }

    @Test
    fun freeNetworkCatalog_onlyContainsZeroAccountNoTokenServices() {
        val presets = com.example.core.common.FreeNetworkCatalog.tunnelPresets
        assertTrue(presets.isNotEmpty())
        assertTrue(presets.all { !it.requiresAccountOrToken })
        val ids = presets.map { it.id.lowercase() }
        assertFalse(ids.any { it.contains("portwarp") || it.contains("portmap") || it.contains("tailscale") || it.contains("bore") })
        assertTrue(com.example.core.common.FreeNetworkCatalog.domainPresets.isEmpty())
    }

    @Test
    fun pinggyEndpointParser_stripsAnsiEscapeSequences() {
        val ansi = "\u001B[32mAllocated port for you:\u001B[0m \u001B[1mtcp://xyz-10-20.a.pinggy.link:41234\u001B[0m\r\n"
        val parsed = com.example.core.common.ConsoleLogParser.parsePinggyEndpoint(ansi)
        assertNotNull(parsed)
        assertEquals("xyz-10-20.a.pinggy.link", parsed!!.first)
        assertEquals(41234, parsed.second)
    }

    @Test
    fun customDomainDnsHelper_handlesRootAndSubdomainForTunnelAndDirectIp() {
        assertTrue(com.example.core.network.CustomDomainDnsHelper.isValidDomainInput("example.com"))
        assertTrue(com.example.core.network.CustomDomainDnsHelper.isValidDomainInput("https://my-mc.example.com/"))
        assertFalse(com.example.core.network.CustomDomainDnsHelper.isValidDomainInput(""))
        assertFalse(com.example.core.network.CustomDomainDnsHelper.isValidDomainInput("invalid"))
        assertFalse(com.example.core.network.CustomDomainDnsHelper.isValidDomainInput("example..com"))

        assertEquals("example.com", com.example.core.network.CustomDomainDnsHelper.composeFullDomain("https://example.com/", false, "play"))
        assertEquals("play.example.com", com.example.core.network.CustomDomainDnsHelper.composeFullDomain("example.com", true, "PLAY."))

        val tunnelSub = com.example.core.network.CustomDomainDnsHelper.buildDnsRecords(
            rootDomain = "example.com",
            isSubdomain = true,
            subdomainLabel = "play",
            useTunnel = true,
            tunnelEndpoint = "abc.a.pinggy.link:41234",
            directIp = "",
            localPort = 25565
        )
        assertTrue(tunnelSub.any { it.type == "CNAME" && it.name == "play" && it.value == "abc.a.pinggy.link" })
        assertTrue(tunnelSub.any { it.type == "SRV" && it.name == "_minecraft._tcp.play" && it.port == 41234 && it.value == "abc.a.pinggy.link" })

        val directRootDefaultPort = com.example.core.network.CustomDomainDnsHelper.buildDnsRecords(
            rootDomain = "example.com",
            isSubdomain = false,
            subdomainLabel = "",
            useTunnel = false,
            tunnelEndpoint = "",
            directIp = "203.0.113.10",
            localPort = 25565
        )
        assertEquals(1, directRootDefaultPort.size)
        assertEquals("A", directRootDefaultPort[0].type)
        assertEquals("@", directRootDefaultPort[0].name)
        assertEquals("203.0.113.10", directRootDefaultPort[0].value)

        val directRootCustomPort = com.example.core.network.CustomDomainDnsHelper.buildDnsRecords(
            rootDomain = "example.com",
            isSubdomain = false,
            subdomainLabel = "",
            useTunnel = false,
            tunnelEndpoint = "",
            directIp = "203.0.113.10",
            localPort = 25570
        )
        assertEquals(2, directRootCustomPort.size)
        assertTrue(directRootCustomPort.any { it.type == "SRV" && it.name == "_minecraft._tcp" && it.port == 25570 })
    }

    @Test
    fun passwordResetCooldown_enforces60SecondAntiSpam() = runBlocking {
        val cooldown = com.example.core.data.AuthManager.PasswordResetCooldown
        cooldown.resetForTest()
        assertEquals(0L, cooldown.remainingSeconds(100_000L))
        cooldown.markSent(100_000L)
        assertEquals(60L, cooldown.remainingSeconds(100_000L))
        assertEquals(30L, cooldown.remainingSeconds(130_000L))
        val blocked = com.example.core.data.AuthManager.sendPasswordReset("player@gmail.com", nowMs = 120_000L)
        assertTrue(blocked.isFailure)
        assertTrue(blocked.exceptionOrNull()?.message?.startsWith("RESET_COOLDOWN:40") == true)
        assertEquals(0L, cooldown.remainingSeconds(160_000L))
        cooldown.resetForTest()
    }

    @Test
    fun aternosSoftwareCatalog_includesSeparateSpigotBukkitAndAllEditions() {
        val spigotBukkit = MinecraftSoftwareCatalog.definitionFor("SPIGOT_BUKKIT")
        val spigotOnly = MinecraftSoftwareCatalog.definitionFor("SPIGOT")
        val bukkitOnly = MinecraftSoftwareCatalog.definitionFor("CRAFTBUKKIT")
        val bukkitAlias = MinecraftSoftwareCatalog.definitionFor("BUKKIT")
        assertEquals("Spigot/Bukkit", spigotBukkit.displayName)
        assertEquals("Spigot", spigotOnly.displayName)
        assertEquals("Bukkit", bukkitOnly.displayName)
        assertEquals("Bukkit", bukkitAlias.displayName)
        assertEquals("Paper/Bukkit", MinecraftSoftwareCatalog.definitionFor("PAPER").displayName)
        assertEquals("Purpur/Bukkit", MinecraftSoftwareCatalog.definitionFor("PURPUR").displayName)

        val ids = MinecraftSoftwareCatalog.softwareList.map { it.id }.toSet()
        listOf(
            "VANILLA", "SNAPSHOT",
            "PAPER", "SPIGOT_BUKKIT", "SPIGOT", "CRAFTBUKKIT", "PURPUR",
            "FABRIC", "QUILT", "NEOFORGE", "FORGE", "MODPACKS",
            "ARCLIGHT", "BEDROCK", "BEDROCK_PREVIEW", "HYTALE", "CUSTOM"
        ).forEach { expected ->
            assertTrue("Missing software id: $expected", ids.contains(expected))
        }

        // Hybrid Arclight supports both plugins and mods
        assertTrue(MinecraftSoftwareCatalog.isAddonCompatible("ARCLIGHT", AddonEcosystem.BUKKIT_PLUGIN))
        assertTrue(MinecraftSoftwareCatalog.isAddonCompatible("ARCLIGHT", AddonEcosystem.MOD_FORGE_NEOFORGE))
        assertEquals(25, MinecraftSoftwareCatalog.recommendedJavaMajorFor("HYTALE", "latest"))
        assertTrue(MinecraftSoftwareCatalog.requiresCustomUrl("HYTALE"))
        assertTrue(MinecraftSoftwareCatalog.requiresCustomUrl("MODPACKS"))
        assertTrue(MinecraftSoftwareCatalog.requiresCustomUrl("CUSTOM"))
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
