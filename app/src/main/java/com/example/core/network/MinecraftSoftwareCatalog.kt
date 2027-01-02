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
    BEDROCK_ARCHIVE,
    API_ONLY
}

enum class AddonEcosystem {
    BUKKIT_PLUGIN,
    MOD_FABRIC_QUILT,
    MOD_FORGE_NEOFORGE,
    HYBRID_PLUGIN_MOD,
    BEDROCK_ADDON,
    HYTALE_MOD,
    VANILLA_NONE
}

enum class SoftwareCategory(val labelKey: String) {
    JAVA_OFFICIAL("sw_cat_java_official"),
    JAVA_PLUGINS("sw_cat_java_plugins"),
    JAVA_MODS("sw_cat_java_mods"),
    JAVA_HYBRID("sw_cat_java_hybrid"),
    BEDROCK("sw_cat_bedrock"),
    HYTALE("sw_cat_hytale"),
    CUSTOM("sw_cat_custom")
}

data class MinecraftSoftwareDef(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val supportKind: SoftwareSupportKind,
    val addonEcosystem: AddonEcosystem,
    val category: SoftwareCategory = SoftwareCategory.JAVA_PLUGINS,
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
 * Real metadata catalog for game server software (grouped in Aternos layout):
 * - Minecraft: Java Edition (Vanilla, Snapshot, Paper/Bukkit, Spigot/Bukkit, Spigot, Bukkit, Purpur/Bukkit, Fabric, Quilt, NeoForge, Forge, Modpacks, Arclight)
 * - Minecraft: Bedrock Edition (Bedrock, Bedrock Preview)
 * - Hytale (Hytale dedicated server)
 * - Custom JAR URL
 *
 * Resolves ONLY the single selected software + version package so Termux never downloads all software.
 */
object MinecraftSoftwareCatalog {
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient by lazy { SecureUrlValidator.createHardenedPublicClient("MoonHost/1.0.0 (Android; Server Manager)") }

    val softwareList: List<MinecraftSoftwareDef> = listOf(
        // Minecraft: Java Edition — Official
        MinecraftSoftwareDef(
            id = "VANILLA",
            displayName = "Vanilla",
            subtitle = "Official Mojang Minecraft Java (Releases, Beta & Alpha)",
            supportKind = SoftwareSupportKind.STANDALONE_JAR,
            addonEcosystem = AddonEcosystem.VANILLA_NONE,
            category = SoftwareCategory.JAVA_OFFICIAL
        ),
        MinecraftSoftwareDef(
            id = "SNAPSHOT",
            displayName = "Snapshot",
            subtitle = "Official Mojang development snapshots & pre-releases",
            supportKind = SoftwareSupportKind.STANDALONE_JAR,
            addonEcosystem = AddonEcosystem.VANILLA_NONE,
            category = SoftwareCategory.JAVA_OFFICIAL,
            notice = "Experimental snapshots — back up your world before switching."
        ),

        // For Plugins
        MinecraftSoftwareDef(
            id = "PAPER",
            displayName = "Paper/Bukkit",
            subtitle = "High-performance Bukkit/Spigot plugin server",
            supportKind = SoftwareSupportKind.STANDALONE_JAR,
            addonEcosystem = AddonEcosystem.BUKKIT_PLUGIN,
            category = SoftwareCategory.JAVA_PLUGINS,
            isRecommended = true,
            notice = "Uses official PaperMC Fill v3 API."
        ),
        MinecraftSoftwareDef(
            id = "SPIGOT_BUKKIT",
            displayName = "Spigot/Bukkit",
            subtitle = "Combined Spigot & Bukkit plugin server (BuildTools)",
            supportKind = SoftwareSupportKind.BUILDTOOLS_REQUIRED,
            addonEcosystem = AddonEcosystem.BUKKIT_PLUGIN,
            category = SoftwareCategory.JAVA_PLUGINS,
            notice = "Auto-installs git, curl, patch & Java in Termux (non-root) and builds via BuildTools."
        ),
        MinecraftSoftwareDef(
            id = "SPIGOT",
            displayName = "Spigot",
            subtitle = "Standalone Spigot server (--compile spigot via BuildTools)",
            supportKind = SoftwareSupportKind.BUILDTOOLS_REQUIRED,
            addonEcosystem = AddonEcosystem.BUKKIT_PLUGIN,
            category = SoftwareCategory.JAVA_PLUGINS,
            notice = "Compiles the standalone Spigot JAR in Termux (non-root)."
        ),
        MinecraftSoftwareDef(
            id = "CRAFTBUKKIT",
            displayName = "Bukkit",
            subtitle = "Standalone CraftBukkit server (--compile craftbukkit via BuildTools)",
            supportKind = SoftwareSupportKind.BUILDTOOLS_REQUIRED,
            addonEcosystem = AddonEcosystem.BUKKIT_PLUGIN,
            category = SoftwareCategory.JAVA_PLUGINS,
            notice = "Compiles the standalone CraftBukkit JAR in Termux (non-root)."
        ),
        MinecraftSoftwareDef(
            id = "PURPUR",
            displayName = "Purpur/Bukkit",
            subtitle = "Paper fork with extra gameplay & performance tweaks",
            supportKind = SoftwareSupportKind.STANDALONE_JAR,
            addonEcosystem = AddonEcosystem.BUKKIT_PLUGIN,
            category = SoftwareCategory.JAVA_PLUGINS
        ),

        // For Mods
        MinecraftSoftwareDef(
            id = "FABRIC",
            displayName = "Fabric",
            subtitle = "Lightweight modular mod loader",
            supportKind = SoftwareSupportKind.STANDALONE_JAR,
            addonEcosystem = AddonEcosystem.MOD_FABRIC_QUILT,
            category = SoftwareCategory.JAVA_MODS
        ),
        MinecraftSoftwareDef(
            id = "QUILT",
            displayName = "Quilt",
            subtitle = "Modern fork of Fabric mod ecosystem",
            supportKind = SoftwareSupportKind.INSTALLER_REQUIRED,
            addonEcosystem = AddonEcosystem.MOD_FABRIC_QUILT,
            category = SoftwareCategory.JAVA_MODS
        ),
        MinecraftSoftwareDef(
            id = "NEOFORGE",
            displayName = "NeoForge",
            subtitle = "Modern Forge-lineage modding platform",
            supportKind = SoftwareSupportKind.INSTALLER_REQUIRED,
            addonEcosystem = AddonEcosystem.MOD_FORGE_NEOFORGE,
            category = SoftwareCategory.JAVA_MODS,
            notice = "Runs installer with --installServer inside Termux."
        ),
        MinecraftSoftwareDef(
            id = "FORGE",
            displayName = "Forge",
            subtitle = "Classic Minecraft mod loader",
            supportKind = SoftwareSupportKind.INSTALLER_REQUIRED,
            addonEcosystem = AddonEcosystem.MOD_FORGE_NEOFORGE,
            category = SoftwareCategory.JAVA_MODS,
            notice = "Runs installer with --installServer inside Termux."
        ),
        MinecraftSoftwareDef(
            id = "MODPACKS",
            displayName = "Modpacks",
            subtitle = "Run a modpack server JAR via direct HTTPS URL or upload a .zip pack",
            supportKind = SoftwareSupportKind.CUSTOM_JAR,
            addonEcosystem = AddonEcosystem.HYBRID_PLUGIN_MOD,
            category = SoftwareCategory.JAVA_MODS,
            notice = "Paste a direct HTTPS server JAR URL below, or upload your extracted modpack .zip in Files."
        ),

        // For Plugins / Mods (Hybrid)
        MinecraftSoftwareDef(
            id = "ARCLIGHT",
            displayName = "Arclight",
            subtitle = "Hybrid server supporting both Bukkit plugins and Forge/NeoForge/Fabric mods",
            supportKind = SoftwareSupportKind.STANDALONE_JAR,
            addonEcosystem = AddonEcosystem.HYBRID_PLUGIN_MOD,
            category = SoftwareCategory.JAVA_HYBRID,
            notice = "Fetched from official IzzelAliz/Arclight GitHub Releases."
        ),

        // Minecraft: Bedrock Edition
        MinecraftSoftwareDef(
            id = "BEDROCK",
            displayName = "Bedrock",
            subtitle = "Official Minecraft Bedrock Dedicated Server (Stable)",
            supportKind = SoftwareSupportKind.BEDROCK_ARCHIVE,
            addonEcosystem = AddonEcosystem.BEDROCK_ADDON,
            category = SoftwareCategory.BEDROCK,
            notice = "Official Linux BDS is built for x86_64. On ARM64 Android phones without root, x86_64 binaries may not execute directly (use custom URL for PocketMine-MP/Geyser)."
        ),
        MinecraftSoftwareDef(
            id = "BEDROCK_PREVIEW",
            displayName = "Bedrock Preview",
            subtitle = "Official Minecraft Bedrock Dedicated Server (Preview)",
            supportKind = SoftwareSupportKind.BEDROCK_ARCHIVE,
            addonEcosystem = AddonEcosystem.BEDROCK_ADDON,
            category = SoftwareCategory.BEDROCK,
            notice = "Preview Linux BDS is built for x86_64 and may not execute natively on ARM64 Termux."
        ),

        // Hytale
        MinecraftSoftwareDef(
            id = "HYTALE",
            displayName = "Hytale",
            subtitle = "Hytale Dedicated Server (HytaleServer.jar + Assets.zip, Java 25, UDP 5520)",
            supportKind = SoftwareSupportKind.CUSTOM_JAR,
            addonEcosystem = AddonEcosystem.HYTALE_MOD,
            category = SoftwareCategory.HYTALE,
            notice = "Official Hytale servers use hytale-downloader with your Hytale account (/auth login device). Provide a direct HTTPS link to HytaleServer.jar or upload files in Termux."
        ),

        // Custom JAR
        MinecraftSoftwareDef(
            id = "CUSTOM",
            displayName = "Custom JAR",
            subtitle = "Use your own HTTPS server JAR URL (Folia, Mohist, PocketMine, etc.)",
            supportKind = SoftwareSupportKind.CUSTOM_JAR,
            addonEcosystem = AddonEcosystem.HYBRID_PLUGIN_MOD,
            category = SoftwareCategory.CUSTOM,
            notice = "Provide a direct HTTPS link to the single JAR file you want Termux to download."
        )
    )

    val groupedSoftware: Map<SoftwareCategory, List<MinecraftSoftwareDef>>
        get() = softwareList.groupBy { it.category }

    fun requiresCustomUrl(softwareId: String): Boolean =
        definitionFor(softwareId).supportKind == SoftwareSupportKind.CUSTOM_JAR

    fun definitionFor(softwareId: String): MinecraftSoftwareDef {
        val norm = softwareId.trim().uppercase()
        return when (norm) {
            "SPIGOT/BUKKIT", "SPIGOT_BUKKIT" -> softwareList.first { it.id == "SPIGOT_BUKKIT" }
            "SPIGOT" -> softwareList.first { it.id == "SPIGOT" }
            "BUKKIT", "CRAFTBUKKIT" -> softwareList.first { it.id == "CRAFTBUKKIT" }
            "PAPER/BUKKIT", "PAPER" -> softwareList.first { it.id == "PAPER" }
            "PURPUR/BUKKIT", "PURPUR" -> softwareList.first { it.id == "PURPUR" }
            else -> softwareList.firstOrNull { it.id.equals(softwareId, ignoreCase = true) } ?: softwareList.first()
        }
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

    fun recommendedJavaMajorFor(softwareId: String, mcVersion: String): Int =
        if (softwareId.equals("HYTALE", ignoreCase = true)) 25 else recommendedJavaMajor(mcVersion)

    fun isAddonCompatible(serverSoftware: String, addonType: AddonEcosystem): Boolean {
        val server = definitionFor(serverSoftware)
        if (server.id == "CUSTOM" || server.id == "MODPACKS") return true
        if (server.addonEcosystem == AddonEcosystem.HYBRID_PLUGIN_MOD) {
            return addonType == AddonEcosystem.BUKKIT_PLUGIN ||
                addonType == AddonEcosystem.MOD_FABRIC_QUILT ||
                addonType == AddonEcosystem.MOD_FORGE_NEOFORGE ||
                addonType == AddonEcosystem.HYBRID_PLUGIN_MOD
        }
        return when (addonType) {
            AddonEcosystem.VANILLA_NONE -> false
            AddonEcosystem.BUKKIT_PLUGIN -> server.addonEcosystem == AddonEcosystem.BUKKIT_PLUGIN
            AddonEcosystem.MOD_FABRIC_QUILT -> server.addonEcosystem == AddonEcosystem.MOD_FABRIC_QUILT
            AddonEcosystem.MOD_FORGE_NEOFORGE -> server.addonEcosystem == AddonEcosystem.MOD_FORGE_NEOFORGE
            AddonEcosystem.HYBRID_PLUGIN_MOD -> server.addonEcosystem == AddonEcosystem.HYBRID_PLUGIN_MOD
            AddonEcosystem.BEDROCK_ADDON -> server.addonEcosystem == AddonEcosystem.BEDROCK_ADDON
            AddonEcosystem.HYTALE_MOD -> server.addonEcosystem == AddonEcosystem.HYTALE_MOD
        }
    }

    fun arm64CompatibilityNote(arch: String): String {
        val lower = arch.lowercase()
        return if (lower.contains("aarch64") || lower.contains("arm64")) {
            "ARM64 ($arch): Pure Java plugins/mods work normally; native x86_64 binaries (like Linux Bedrock BDS) will not run natively."
        } else {
            "Architecture: $arch"
        }
    }

    suspend fun fetchVersions(softwareId: String): Result<List<SoftwareVersionOption>> = withContext(Dispatchers.IO) {
        runCatching {
            when (softwareId.trim().uppercase()) {
                "PAPER", "PAPER/BUKKIT" -> fetchPaperFillV3()
                "PURPUR", "PURPUR/BUKKIT" -> fetchPurpurVersions()
                "FABRIC" -> fetchFabricVersions()
                "QUILT" -> fetchQuiltVersions()
                "VANILLA" -> fetchVanillaVersions()
                "SNAPSHOT" -> fetchVanillaVersions().filter { it.channel == "SNAPSHOT" }
                "NEOFORGE" -> fetchNeoForgeVersions()
                "FORGE" -> fetchForgeVersions()
                "SPIGOT_BUKKIT", "SPIGOT/BUKKIT" -> fetchBuildToolsVersions("Spigot/Bukkit")
                "SPIGOT" -> fetchBuildToolsVersions("Spigot")
                "CRAFTBUKKIT", "BUKKIT" -> fetchBuildToolsVersions("CraftBukkit")
                "ARCLIGHT" -> fetchArclightVersions()
                "BEDROCK" -> fetchBedrockVersions(preview = false)
                "BEDROCK_PREVIEW" -> fetchBedrockVersions(preview = true)
                "CUSTOM", "MODPACKS", "HYTALE" -> emptyList()
                else -> emptyList()
            }
        }
    }

    /**
     * Resolves the single HTTPS download URL for ONLY the user's selected software and version.
     */
    suspend fun resolveSingleJarDownloadUrl(
        softwareId: String,
        mcVersion: String,
        customJarUrl: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanVer = mcVersion.trim()
            when (softwareId.trim().uppercase()) {
                "CUSTOM", "MODPACKS", "HYTALE" -> {
                    val raw = customJarUrl?.trim().orEmpty()
                    if (!raw.startsWith("https://", ignoreCase = true)) {
                        error("Custom software URL must start with https://")
                    }
                    SecureUrlValidator.validateHttpsUrl(raw, allowExplicitLocalLan = false).toString()
                }
                "PAPER", "PAPER/BUKKIT" -> {
                    val buildsRaw = getBody("https://fill.papermc.io/v3/projects/paper/versions/$cleanVer/builds")
                    val builds = json.parseToJsonElement(buildsRaw).jsonArray
                    val latest = builds.lastOrNull()?.jsonObject
                        ?: error("No Paper build found for Minecraft $cleanVer.")
                    val defaultDl = latest["downloads"]?.jsonObject?.get("server:default")?.jsonObject
                    val url = defaultDl?.get("url")?.jsonPrimitive?.content
                        ?: error("Paper build for $cleanVer has no direct download URL.")
                    url
                }
                "PURPUR", "PURPUR/BUKKIT" -> "https://api.purpurmc.org/v2/purpur/$cleanVer/latest/download"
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
                "VANILLA", "SNAPSHOT" -> {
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
                "SPIGOT_BUKKIT", "SPIGOT/BUKKIT", "SPIGOT", "CRAFTBUKKIT", "BUKKIT" ->
                    "https://hub.spigotmc.org/jenkins/job/BuildTools/lastSuccessfulBuild/artifact/target/BuildTools.jar"
                "ARCLIGHT" -> {
                    val list = fetchArclightVersions()
                    list.firstOrNull { it.minecraftVersion.equals(cleanVer, ignoreCase = true) }?.downloadUrl
                        ?: list.firstOrNull { it.buildLabel.contains(cleanVer, ignoreCase = true) }?.downloadUrl
                        ?: error("No Arclight JAR found for $cleanVer on GitHub Releases.")
                }
                "BEDROCK" -> {
                    val list = fetchBedrockVersions(preview = false)
                    list.firstOrNull { it.minecraftVersion == cleanVer }?.downloadUrl
                        ?: list.firstOrNull()?.downloadUrl
                        ?: error("No official Bedrock Dedicated Server download link found.")
                }
                "BEDROCK_PREVIEW" -> {
                    val list = fetchBedrockVersions(preview = true)
                    list.firstOrNull { it.minecraftVersion == cleanVer }?.downloadUrl
                        ?: list.firstOrNull()?.downloadUrl
                        ?: error("No official Bedrock Preview download link found.")
                }
                else -> error("Unsupported software ID: $softwareId")
            }
        }
    }

    private fun fetchBuildToolsVersions(labelPrefix: String): List<SoftwareVersionOption> =
        fetchVanillaVersions()
            .filter { it.channel == "RELEASE" }
            .map { opt ->
                opt.copy(
                    buildLabel = "$labelPrefix BuildTools (${opt.minecraftVersion})",
                    downloadUrl = "https://hub.spigotmc.org/jenkins/job/BuildTools/lastSuccessfulBuild/artifact/target/BuildTools.jar"
                )
            }

    private fun fetchArclightVersions(): List<SoftwareVersionOption> {
        val raw = getBody("https://api.github.com/repos/IzzelAliz/Arclight/releases?per_page=20")
        val releases = json.parseToJsonElement(raw).jsonArray
        val options = mutableListOf<SoftwareVersionOption>()
        releases.forEach { relEl ->
            val rel = relEl.jsonObject
            val tag = rel["tag_name"]?.jsonPrimitive?.content.orEmpty()
            val prerelease = rel["prerelease"]?.jsonPrimitive?.content == "true"
            val assets = rel["assets"]?.jsonArray ?: return@forEach
            assets.forEach { assetEl ->
                val asset = assetEl.jsonObject
                val name = asset["name"]?.jsonPrimitive?.content.orEmpty()
                val dl = asset["browser_download_url"]?.jsonPrimitive?.content.orEmpty()
                if (name.endsWith(".jar", true) && dl.startsWith("https://", true)) {
                    val mcVer = Regex("""1\.\d+(?:\.\d+)?""").find(name)?.value
                        ?: Regex("""1\.\d+(?:\.\d+)?""").find(tag)?.value
                        ?: tag.ifBlank { name }
                    options += SoftwareVersionOption(
                        minecraftVersion = mcVer,
                        buildLabel = name.removeSuffix(".jar"),
                        downloadUrl = dl,
                        recommendedJavaMajor = recommendedJavaMajor(mcVer),
                        channel = if (prerelease) "SNAPSHOT" else "RELEASE"
                    )
                }
            }
        }
        return options.distinctBy { it.buildLabel }
    }

    private fun fetchBedrockVersions(preview: Boolean): List<SoftwareVersionOption> {
        val raw = getBody("https://net-secondary.web.minecraft-services.net/api/v1.0/download/links")
        val root = json.parseToJsonElement(raw).jsonObject
        val links = root["result"]?.jsonObject?.get("links")?.jsonArray ?: return emptyList()
        val expectedType = if (preview) "serverBedrockPreviewLinux" else "serverBedrockLinux"
        return links.mapNotNull { el ->
            val obj = el.jsonObject
            val dlType = obj["downloadType"]?.jsonPrimitive?.content.orEmpty()
            if (!dlType.equals(expectedType, ignoreCase = true)) return@mapNotNull null
            val url = obj["downloadUrl"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val ver = Regex("""bedrock-server-([0-9.]+)\.zip""").find(url)?.groupValues?.getOrNull(1) ?: "latest"
            SoftwareVersionOption(
                minecraftVersion = ver,
                buildLabel = if (preview) "Bedrock Preview Linux ($ver)" else "Bedrock Stable Linux ($ver)",
                downloadUrl = url,
                recommendedJavaMajor = 0,
                isArm64Compatible = false,
                channel = if (preview) "SNAPSHOT" else "RELEASE"
            )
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
