package com.example.core.network

import com.example.core.security.SecureUrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request

enum class SoftwareSupportKind {
    STANDALONE_JAR,
    BUILDTOOLS_REQUIRED,
    INSTALLER_REQUIRED,
    API_ONLY
}

enum class AddonEcosystem {
    BUKKIT_PLUGIN,
    MOD_FABRIC_QUILT,
    MOD_FORGE_NEOFORGE,
    VANILLA_NONE
}

data class MinecraftSoftwareDef(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val supportKind: SoftwareSupportKind,
    val addonEcosystem: AddonEcosystem,
    val isRecommended: Boolean = false,
    val notice: String? = null
)

data class SoftwareVersionOption(
    val minecraftVersion: String,
    val buildLabel: String,
    val downloadUrl: String?,
    val recommendedJavaMajor: Int,
    val isArm64Compatible: Boolean = true,
    val channel: String = "STABLE"
)

/**
 * Real metadata catalog for Minecraft server software.
 * - Uses PaperMC Fill v3 API (v2 is sunset).
 * - Correctly distinguishes Bukkit API compatibility from standalone JARs and BuildTools compilation.
 */
object MinecraftSoftwareCatalog {
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient by lazy { SecureUrlValidator.createHardenedPublicClient("MoonHost/1.0.0 (Android; Minecraft Manager)") }

    val softwareList: List<MinecraftSoftwareDef> = listOf(
        MinecraftSoftwareDef(
            id = "PAPER",
            displayName = "Paper",
            subtitle = "High-performance Bukkit/Spigot plugin server",
            supportKind = SoftwareSupportKind.STANDALONE_JAR,
            addonEcosystem = AddonEcosystem.BUKKIT_PLUGIN,
            isRecommended = true,
            notice = "Uses official PaperMC Fill v3 API."
        ),
        MinecraftSoftwareDef(
            id = "PURPUR",
            displayName = "Purpur",
            subtitle = "Paper fork with extra gameplay & performance tweaks",
            supportKind = SoftwareSupportKind.STANDALONE_JAR,
            addonEcosystem = AddonEcosystem.BUKKIT_PLUGIN
        ),
        MinecraftSoftwareDef(
            id = "FABRIC",
            displayName = "Fabric",
            subtitle = "Lightweight modular mod loader",
            supportKind = SoftwareSupportKind.STANDALONE_JAR,
            addonEcosystem = AddonEcosystem.MOD_FABRIC_QUILT
        ),
        MinecraftSoftwareDef(
            id = "QUILT",
            displayName = "Quilt",
            subtitle = "Modern fork of Fabric mod ecosystem",
            supportKind = SoftwareSupportKind.INSTALLER_REQUIRED,
            addonEcosystem = AddonEcosystem.MOD_FABRIC_QUILT
        ),
        MinecraftSoftwareDef(
            id = "NEOFORGE",
            displayName = "NeoForge",
            subtitle = "Modern Forge-lineage modding platform",
            supportKind = SoftwareSupportKind.INSTALLER_REQUIRED,
            addonEcosystem = AddonEcosystem.MOD_FORGE_NEOFORGE,
            notice = "Runs installer with --installServer inside Termux."
        ),
        MinecraftSoftwareDef(
            id = "FORGE",
            displayName = "Forge",
            subtitle = "Classic Minecraft mod loader",
            supportKind = SoftwareSupportKind.INSTALLER_REQUIRED,
            addonEcosystem = AddonEcosystem.MOD_FORGE_NEOFORGE,
            notice = "Runs installer with --installServer inside Termux."
        ),
        MinecraftSoftwareDef(
            id = "VANILLA",
            displayName = "Vanilla",
            subtitle = "Official Mojang Minecraft server",
            supportKind = SoftwareSupportKind.STANDALONE_JAR,
            addonEcosystem = AddonEcosystem.VANILLA_NONE
        ),
        MinecraftSoftwareDef(
            id = "SPIGOT",
            displayName = "Spigot",
            subtitle = "Compiled in Termux via official BuildTools",
            supportKind = SoftwareSupportKind.BUILDTOOLS_REQUIRED,
            addonEcosystem = AddonEcosystem.BUKKIT_PLUGIN,
            notice = "Spigot does not publish direct prebuilt JARs. MoonHost compiles it inside Termux using official SpigotMC BuildTools."
        ),
        MinecraftSoftwareDef(
            id = "CRAFTBUKKIT",
            displayName = "CraftBukkit",
            subtitle = "Legacy Bukkit implementation via BuildTools",
            supportKind = SoftwareSupportKind.BUILDTOOLS_REQUIRED,
            addonEcosystem = AddonEcosystem.BUKKIT_PLUGIN,
            notice = "Compiled via official SpigotMC BuildTools. Note: Bukkit itself is a plugin API, not a standalone server JAR."
        )
    )

    fun definitionFor(softwareId: String): MinecraftSoftwareDef =
        softwareList.firstOrNull { it.id.equals(softwareId, ignoreCase = true) } ?: softwareList.first()

    fun recommendedJavaMajor(mcVersion: String): Int {
        val parts = mcVersion.removePrefix("v").split('.').mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        val minor = parts.getOrNull(1) ?: 21
        val patch = parts.getOrNull(2) ?: 0
        return when {
            minor > 20 || (minor == 20 && patch >= 5) -> 21
            minor >= 18 -> 17
            minor == 17 -> 17
            else -> 8
        }
    }

    fun isAddonCompatible(serverSoftware: String, addonType: AddonEcosystem): Boolean {
        val server = definitionFor(serverSoftware)
        return when (addonType) {
            AddonEcosystem.VANILLA_NONE -> false
            AddonEcosystem.BUKKIT_PLUGIN -> server.addonEcosystem == AddonEcosystem.BUKKIT_PLUGIN
            AddonEcosystem.MOD_FABRIC_QUILT -> server.addonEcosystem == AddonEcosystem.MOD_FABRIC_QUILT
            AddonEcosystem.MOD_FORGE_NEOFORGE -> server.addonEcosystem == AddonEcosystem.MOD_FORGE_NEOFORGE
        }
    }

    fun arm64CompatibilityNote(arch: String): String {
        val lower = arch.lowercase()
        return if (lower.contains("aarch64") || lower.contains("arm64")) {
            "ARM64 ($arch): Pure Java plugins/mods work normally; native x86_64 binaries inside mods will not run."
        } else {
            "Architecture: $arch"
        }
    }

    suspend fun fetchVersions(softwareId: String): Result<List<SoftwareVersionOption>> = withContext(Dispatchers.IO) {
        runCatching {
            when (softwareId.uppercase()) {
                "PAPER" -> fetchPaperFillV3()
                "PURPUR" -> fetchPurpurVersions()
                "FABRIC" -> fetchFabricVersions()
                "QUILT" -> fetchQuiltVersions()
                "VANILLA" -> fetchVanillaVersions()
                "NEOFORGE" -> fetchNeoForgeVersions()
                "FORGE" -> fetchForgeVersions()
                "SPIGOT", "CRAFTBUKKIT" -> fetchVanillaVersions().map { opt ->
                    opt.copy(
                        buildLabel = "BuildTools (${opt.minecraftVersion})",
                        downloadUrl = "https://hub.spigotmc.org/jenkins/job/BuildTools/lastSuccessfulBuild/artifact/target/BuildTools.jar"
                    )
                }
                else -> emptyList()
            }
        }
    }

    private fun getBody(url: String): String {
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} from $url")
            val bytes = SecureUrlValidator.limitedInputStream(resp.body?.byteStream() ?: error("Empty body"), 8L * 1024L * 1024L).readBytes()
            return String(bytes, Charsets.UTF_8)
        }
    }

    /**
     * PaperMC Fill v3 API (v2 was sunset with 410 Gone).
     */
    private fun fetchPaperFillV3(): List<SoftwareVersionOption> {
        val raw = getBody("https://fill.papermc.io/v3/projects/paper")
        val root = json.parseToJsonElement(raw).jsonObject
        val versionsObj = root["versions"]?.jsonObject ?: return emptyList()
        // Fill v3 groups versions by major family e.g. "1.21": ["1.21.4", "1.21.3", ...]
        val allVersions = versionsObj.values.flatMap { el ->
            el.jsonArray.map { it.jsonPrimitive.content }
        }.distinct().take(25)
        return allVersions.map { ver ->
            SoftwareVersionOption(
                minecraftVersion = ver,
                buildLabel = "Latest Paper Build",
                downloadUrl = "https://fill.papermc.io/v3/projects/paper/versions/$ver/builds",
                recommendedJavaMajor = recommendedJavaMajor(ver),
                channel = "STABLE"
            )
        }
    }

    private fun fetchPurpurVersions(): List<SoftwareVersionOption> {
        val raw = getBody("https://api.purpurmc.org/v2/purpur")
        val root = json.parseToJsonElement(raw).jsonObject
        val list = root["versions"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
        return list.reversed().take(25).map { ver ->
            SoftwareVersionOption(
                minecraftVersion = ver,
                buildLabel = "Latest Purpur Build",
                downloadUrl = "https://api.purpurmc.org/v2/purpur/$ver/latest/download",
                recommendedJavaMajor = recommendedJavaMajor(ver)
            )
        }
    }

    private fun fetchFabricVersions(): List<SoftwareVersionOption> {
        val raw = getBody("https://meta.fabricmc.net/v2/versions/game")
        val arr = json.parseToJsonElement(raw).jsonArray
        return arr.mapNotNull { el ->
            val obj = el.jsonObject
            if (obj["stable"]?.jsonPrimitive?.content == "true") obj["version"]?.jsonPrimitive?.content else null
        }.take(25).map { ver ->
            SoftwareVersionOption(
                minecraftVersion = ver,
                buildLabel = "Fabric Stable",
                downloadUrl = null, // Resolved together with latest loader/installer
                recommendedJavaMajor = recommendedJavaMajor(ver)
            )
        }
    }

    private fun fetchQuiltVersions(): List<SoftwareVersionOption> {
        val raw = getBody("https://meta.quiltmc.org/v3/versions/game")
        val arr = json.parseToJsonElement(raw).jsonArray
        return arr.mapNotNull { el ->
            val obj = el.jsonObject
            if (obj["stable"]?.jsonPrimitive?.content == "true") obj["version"]?.jsonPrimitive?.content else null
        }.take(25).map { ver ->
            SoftwareVersionOption(
                minecraftVersion = ver,
                buildLabel = "Quilt Stable",
                downloadUrl = null,
                recommendedJavaMajor = recommendedJavaMajor(ver)
            )
        }
    }

    private fun fetchVanillaVersions(): List<SoftwareVersionOption> {
        val raw = getBody("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")
        val root = json.parseToJsonElement(raw).jsonObject
        val arr = root["versions"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el.jsonObject
            if (obj["type"]?.jsonPrimitive?.content == "release") {
                val ver = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val url = obj["url"]?.jsonPrimitive?.content
                SoftwareVersionOption(
                    minecraftVersion = ver,
                    buildLabel = "Official Release",
                    downloadUrl = url,
                    recommendedJavaMajor = recommendedJavaMajor(ver)
                )
            } else null
        }.take(25)
    }

    private fun fetchNeoForgeVersions(): List<SoftwareVersionOption> {
        val xml = getBody("https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml")
        val regex = Regex("<version>([^<]+)</version>")
        val versions = regex.findAll(xml).map { it.groupValues[1] }.toList().reversed().take(25)
        return versions.map { ver ->
            val mcMajor = ver.split('.').take(2).joinToString(".")
            SoftwareVersionOption(
                minecraftVersion = "1.$mcMajor",
                buildLabel = "NeoForge $ver",
                downloadUrl = "https://maven.neoforged.net/releases/net/neoforged/neoforge/$ver/neoforge-$ver-installer.jar",
                recommendedJavaMajor = 21
            )
        }
    }

    private fun fetchForgeVersions(): List<SoftwareVersionOption> {
        val raw = getBody("https://maven.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json")
        val promos = json.parseToJsonElement(raw).jsonObject["promos"]?.jsonObject ?: return emptyList()
        return promos.entries
            .filter { it.key.endsWith("-recommended") || it.key.endsWith("-latest") }
            .take(25)
            .map { (k, v) ->
                val mc = k.substringBefore('-')
                val build = v.jsonPrimitive.content
                SoftwareVersionOption(
                    minecraftVersion = mc,
                    buildLabel = "Forge $build",
                    downloadUrl = "https://maven.minecraftforge.net/net/minecraftforge/forge/$mc-$build/forge-$mc-$build-installer.jar",
                    recommendedJavaMajor = recommendedJavaMajor(mc)
                )
            }
    }
}
