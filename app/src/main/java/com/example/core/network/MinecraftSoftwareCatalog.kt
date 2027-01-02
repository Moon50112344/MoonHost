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
    CUSTOM_JAR,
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
    val channel: String = "RELEASE" // RELEASE, SNAPSHOT, OLD_BETA, OLD_ALPHA
)

/**
 * Real metadata catalog for Minecraft server software.
 * - Uses official PaperMC Fill v3, Purpur v2, Fabric Meta, Quilt Meta, Mojang manifest (incl. Beta/Alpha/Snapshot), NeoForge, Forge, and Custom JAR URL.
 * - Resolves ONLY the single selected software + version JAR download URL so Termux never downloads all software.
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
            subtitle = "Official Mojang Minecraft (Releases, Snapshots, Beta & Alpha)",
            supportKind = SoftwareSupportKind.STANDALONE_JAR,
            addonEcosystem = AddonEcosystem.VANILLA_NONE
        ),
        MinecraftSoftwareDef(
            id = "SPIGOT_BUKKIT",
            displayName = "Spigot/Bukkit",
            subtitle = "Unified Spigot & Bukkit plugin server (compiled via BuildTools)",
            supportKind = SoftwareSupportKind.BUILDTOOLS_REQUIRED,
            addonEcosystem = AddonEcosystem.BUKKIT_PLUGIN,
            isRecommended = true,
            notice = "Automatically installs git, curl, patch & Java in Termux (non-root) and builds Spigot/Bukkit for your selected version."
        ),
        MinecraftSoftwareDef(
            id = "CUSTOM",
            displayName = "Custom JAR",
            subtitle = "Use your own HTTPS server JAR URL (Folia, Mohist, Arclight, etc.)",
            supportKind = SoftwareSupportKind.CUSTOM_JAR,
            addonEcosystem = AddonEcosystem.BUKKIT_PLUGIN,
            notice = "Provide a direct HTTPS link to the single JAR file you want Termux to download."
        )
    )

    fun definitionFor(softwareId: String): MinecraftSoftwareDef {
        val norm = softwareId.trim().uppercase()
        if (norm == "SPIGOT" || norm == "CRAFTBUKKIT" || norm == "BUKKIT" || norm == "SPIGOT/BUKKIT") {
            return softwareList.first { it.id == "SPIGOT_BUKKIT" }
        }
        return softwareList.firstOrNull { it.id.equals(softwareId, ignoreCase = true) } ?: softwareList.first()
    }

    fun recommendedJavaMajor(mcVersion: String): Int {
        val clean = mcVersion.trim().lowercase().removePrefix("v")
        if (clean.startsWith("b") || clean.startsWith("a") || clean.startsWith("c") || clean.startsWith("rd")) {
            return 8
        }
        val parts = clean.split('.').mapNotNull { it.takeWhile(Char::isDigit).toIntOrNull() }
        val major = parts.getOrNull(0) ?: 1
        val minor = parts.getOrNull(1) ?: 21
        val patch = parts.getOrNull(2) ?: 0
        return when {
            major > 1 -> 21
            minor > 20 || (minor == 20 && patch >= 5) -> 21
            minor >= 17 -> 17
            else -> 8
        }
    }

    fun isAddonCompatible(serverSoftware: String, addonType: AddonEcosystem): Boolean {
        val server = definitionFor(serverSoftware)
        if (server.id == "CUSTOM") return true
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
                "SPIGOT_BUKKIT", "SPIGOT", "CRAFTBUKKIT", "BUKKIT" -> fetchVanillaVersions()
                    .filter { it.channel == "RELEASE" }
                    .map { opt ->
                        opt.copy(
                            buildLabel = "Spigot/Bukkit BuildTools (${opt.minecraftVersion})",
                            downloadUrl = "https://hub.spigotmc.org/jenkins/job/BuildTools/lastSuccessfulBuild/artifact/target/BuildTools.jar"
                        )
                    }
                "CUSTOM" -> emptyList()
                else -> emptyList()
            }
        }
    }

    /**
     * Resolves the single HTTPS JAR download URL for ONLY the user's selected software and version.
     */
    suspend fun resolveSingleJarDownloadUrl(
        softwareId: String,
        mcVersion: String,
        customJarUrl: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanVer = mcVersion.trim()
            when (softwareId.uppercase()) {
                "CUSTOM" -> {
                    val raw = customJarUrl?.trim().orEmpty()
                    if (!raw.startsWith("https://", ignoreCase = true)) {
                        error("Custom software URL must start with https://")
                    }
                    SecureUrlValidator.validateHttpsUrl(raw, allowExplicitLocalLan = false).toString()
                }
                "PAPER" -> {
                    val buildsRaw = getBody("https://fill.papermc.io/v3/projects/paper/versions/$cleanVer/builds")
                    val builds = json.parseToJsonElement(buildsRaw).jsonArray
                    val latest = builds.lastOrNull()?.jsonObject
                        ?: error("No Paper build found for Minecraft $cleanVer.")
                    val defaultDl = latest["downloads"]?.jsonObject?.get("server:default")?.jsonObject
                    val url = defaultDl?.get("url")?.jsonPrimitive?.content
                        ?: error("Paper build for $cleanVer has no direct download URL.")
                    url
                }
                "PURPUR" -> "https://api.purpurmc.org/v2/purpur/$cleanVer/latest/download"
                "FABRIC" -> {
                    val loaderRaw = getBody("https://meta.fabricmc.net/v2/versions/loader/$cleanVer")
                    val loaders = json.parseToJsonElement(loaderRaw).jsonArray
                    val loaderVer = loaders.firstOrNull()?.jsonObject
                        ?.get("loader")?.jsonObject
                        ?.get("version")?.jsonPrimitive?.content
                        ?: error("No Fabric loader found for $cleanVer.")
                    val installerRaw = getBody("https://meta.fabricmc.net/v2/versions/installer")
                    val installers = json.parseToJsonElement(installerRaw).jsonArray
                    val installerVer = installers.firstOrNull()?.jsonObject
                        ?.get("version")?.jsonPrimitive?.content
                        ?: error("No Fabric installer found.")
                    "https://meta.fabricmc.net/v2/versions/loader/$cleanVer/$loaderVer/$installerVer/server/jar"
                }
                "QUILT" -> "https://maven.quiltmc.org/repository/release/org/quiltmc/quilt-installer/0.9.1/quilt-installer-0.9.1.jar"
                "VANILLA" -> {
                    val manifestRaw = getBody("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")
                    val versions = json.parseToJsonElement(manifestRaw).jsonObject["versions"]?.jsonArray
                        ?: error("Empty Mojang manifest.")
                    val entry = versions.firstOrNull {
                        it.jsonObject["id"]?.jsonPrimitive?.content.equals(cleanVer, ignoreCase = true)
                    }?.jsonObject ?: error("Minecraft $cleanVer not found in Mojang manifest.")
                    val versionJsonUrl = entry["url"]?.jsonPrimitive?.content
                        ?: error("Missing version JSON URL for $cleanVer.")
                    val versionDetail = json.parseToJsonElement(getBody(versionJsonUrl)).jsonObject
                    val serverUrl = versionDetail["downloads"]?.jsonObject
                        ?.get("server")?.jsonObject
                        ?.get("url")?.jsonPrimitive?.content
                        ?: error("Mojang does not publish a server JAR for $cleanVer.")
                    serverUrl
                }
                "NEOFORGE" -> {
                    val xml = getBody("https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml")
                    val regex = Regex("<version>([^<]+)</version>")
                    val targetMinor = cleanVer.removePrefix("1.")
                    val match = regex.findAll(xml)
                        .map { it.groupValues[1] }
                        .toList()
                        .reversed()
                        .firstOrNull { it.startsWith(targetMinor) }
                        ?: error("No NeoForge installer found for $cleanVer.")
                    "https://maven.neoforged.net/releases/net/neoforged/neoforge/$match/neoforge-$match-installer.jar"
                }
                "FORGE" -> {
                    val raw = getBody("https://maven.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json")
                    val promos = json.parseToJsonElement(raw).jsonObject["promos"]?.jsonObject
                        ?: error("Empty Forge promotions.")
                    val build = promos["$cleanVer-recommended"]?.jsonPrimitive?.content
                        ?: promos["$cleanVer-latest"]?.jsonPrimitive?.content
                        ?: error("No Forge installer found for $cleanVer.")
                    "https://maven.minecraftforge.net/net/minecraftforge/forge/$cleanVer-$build/forge-$cleanVer-$build-installer.jar"
                }
                "SPIGOT_BUKKIT", "SPIGOT", "CRAFTBUKKIT", "BUKKIT" ->
                    "https://hub.spigotmc.org/jenkins/job/BuildTools/lastSuccessfulBuild/artifact/target/BuildTools.jar"
                else -> error("Unsupported software ID: $softwareId")
            }
        }
    }

    private fun getBody(url: String): String {
        val req = Request.Builder().url(url).get().build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} from $url")
            val bytes = SecureUrlValidator.limitedInputStream(
                resp.body?.byteStream() ?: error("Empty body"),
                12L * 1024L * 1024L
            ).readBytes()
            return String(bytes, Charsets.UTF_8)
        }
    }

    private fun fetchPaperFillV3(): List<SoftwareVersionOption> {
        val raw = getBody("https://fill.papermc.io/v3/projects/paper")
        val root = json.parseToJsonElement(raw).jsonObject
        val versionsObj = root["versions"]?.jsonObject ?: return emptyList()
        val allVersions = versionsObj.values.flatMap { el ->
            el.jsonArray.map { it.jsonPrimitive.content }
        }.distinct()
        return allVersions.map { ver ->
            SoftwareVersionOption(
                minecraftVersion = ver,
                buildLabel = "Latest Paper Build",
                downloadUrl = "https://fill.papermc.io/v3/projects/paper/versions/$ver/builds",
                recommendedJavaMajor = recommendedJavaMajor(ver),
                channel = if (ver.contains("rc", true) || ver.contains("pre", true)) "SNAPSHOT" else "RELEASE"
            )
        }
    }

    private fun fetchPurpurVersions(): List<SoftwareVersionOption> {
        val raw = getBody("https://api.purpurmc.org/v2/purpur")
        val root = json.parseToJsonElement(raw).jsonObject
        val list = root["versions"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
        return list.reversed().map { ver ->
            SoftwareVersionOption(
                minecraftVersion = ver,
                buildLabel = "Latest Purpur Build",
                downloadUrl = "https://api.purpurmc.org/v2/purpur/$ver/latest/download",
                recommendedJavaMajor = recommendedJavaMajor(ver),
                channel = if (ver.contains("rc", true) || ver.contains("pre", true)) "SNAPSHOT" else "RELEASE"
            )
        }
    }

    private fun fetchFabricVersions(): List<SoftwareVersionOption> {
        val raw = getBody("https://meta.fabricmc.net/v2/versions/game")
        val arr = json.parseToJsonElement(raw).jsonArray
        return arr.mapNotNull { el ->
            val obj = el.jsonObject
            val ver = obj["version"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val stable = obj["stable"]?.jsonPrimitive?.content == "true"
            SoftwareVersionOption(
                minecraftVersion = ver,
                buildLabel = if (stable) "Fabric Release" else "Fabric Snapshot",
                downloadUrl = null,
                recommendedJavaMajor = recommendedJavaMajor(ver),
                channel = if (stable) "RELEASE" else "SNAPSHOT"
            )
        }.take(160)
    }

    private fun fetchQuiltVersions(): List<SoftwareVersionOption> {
        val raw = getBody("https://meta.quiltmc.org/v3/versions/game")
        val arr = json.parseToJsonElement(raw).jsonArray
        return arr.mapNotNull { el ->
            val obj = el.jsonObject
            val ver = obj["version"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val stable = obj["stable"]?.jsonPrimitive?.content == "true"
            SoftwareVersionOption(
                minecraftVersion = ver,
                buildLabel = if (stable) "Quilt Release" else "Quilt Snapshot",
                downloadUrl = null,
                recommendedJavaMajor = recommendedJavaMajor(ver),
                channel = if (stable) "RELEASE" else "SNAPSHOT"
            )
        }.take(160)
    }

    /**
     * Fetches official Mojang manifest including releases, snapshots, old_beta, and old_alpha!
     */
    private fun fetchVanillaVersions(): List<SoftwareVersionOption> {
        val raw = getBody("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")
        val root = json.parseToJsonElement(raw).jsonObject
        val arr = root["versions"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el.jsonObject
            val ver = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val type = obj["type"]?.jsonPrimitive?.content.orEmpty()
            val url = obj["url"]?.jsonPrimitive?.content
            val channel = when (type) {
                "release" -> "RELEASE"
                "snapshot" -> "SNAPSHOT"
                "old_beta" -> "OLD_BETA"
                "old_alpha" -> "OLD_ALPHA"
                else -> "SNAPSHOT"
            }
            val label = when (channel) {
                "RELEASE" -> "Official Release"
                "SNAPSHOT" -> "Snapshot / Pre-Release"
                "OLD_BETA" -> "Classic Beta"
                "OLD_ALPHA" -> "Classic Alpha"
                else -> type
            }
            SoftwareVersionOption(
                minecraftVersion = ver,
                buildLabel = label,
                downloadUrl = url,
                recommendedJavaMajor = recommendedJavaMajor(ver),
                channel = channel
            )
        }.take(260)
    }

    private fun fetchNeoForgeVersions(): List<SoftwareVersionOption> {
        val xml = getBody("https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml")
        val regex = Regex("<version>([^<]+)</version>")
        val versions = regex.findAll(xml).map { it.groupValues[1] }.toList().reversed().take(120)
        return versions.map { ver ->
            val mcMajor = ver.split('.').take(2).joinToString(".")
            SoftwareVersionOption(
                minecraftVersion = "1.$mcMajor",
                buildLabel = "NeoForge $ver",
                downloadUrl = "https://maven.neoforged.net/releases/net/neoforged/neoforge/$ver/neoforge-$ver-installer.jar",
                recommendedJavaMajor = 21,
                channel = if (ver.contains("beta", true) || ver.contains("alpha", true)) "SNAPSHOT" else "RELEASE"
            )
        }
    }

    private fun fetchForgeVersions(): List<SoftwareVersionOption> {
        val raw = getBody("https://maven.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json")
        val promos = json.parseToJsonElement(raw).jsonObject["promos"]?.jsonObject ?: return emptyList()
        return promos.entries
            .filter { it.key.endsWith("-recommended") || it.key.endsWith("-latest") }
            .map { (k, v) ->
                val mc = k.substringBefore('-')
                val build = v.jsonPrimitive.content
                SoftwareVersionOption(
                    minecraftVersion = mc,
                    buildLabel = "Forge $build (${if (k.endsWith("-recommended")) "Recommended" else "Latest"})",
                    downloadUrl = "https://maven.minecraftforge.net/net/minecraftforge/forge/$mc-$build/forge-$mc-$build-installer.jar",
                    recommendedJavaMajor = recommendedJavaMajor(mc),
                    channel = "RELEASE"
                )
            }
            .reversed()
    }
}
