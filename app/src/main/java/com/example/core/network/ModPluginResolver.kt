package com.example.core.network

import com.example.BuildConfig
import com.example.core.security.SecureUrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.security.MessageDigest

enum class AddonSourceProvider(val label: String) {
    MODRINTH("Modrinth"),
    CURSEFORGE("CurseForge"),
    GITHUB("GitHub Releases"),
    GITLAB("GitLab Releases"),
    DIRECT_HTTPS("Direct HTTPS Link"),
    UNSUPPORTED("Unsupported Source")
}

data class ResolvedAddonFile(
    val source: AddonSourceProvider,
    val title: String,
    val fileName: String,
    val versionLabel: String,
    val downloadUrl: String,
    val ecosystem: AddonEcosystem,
    val supportedMcVersions: List<String>,
    val expectedSha256: String? = null,
    val sizeBytes: Long = 0L,
    val compatibilityWarning: String? = null
)

data class ModrinthSearchItem(
    val slug: String,
    val title: String,
    val description: String,
    val author: String,
    val downloads: Long,
    val iconUrl: String?,
    val projectType: String,
    val categories: List<String>
)

sealed interface AddonResolveResult {
    data class Success(val files: List<ResolvedAddonFile>) : AddonResolveResult
    data class Error(val code: String, val title: String, val message: String, val suggestion: String) : AddonResolveResult
}

sealed interface ModrinthSearchResult {
    data class Success(val items: List<ModrinthSearchItem>) : ModrinthSearchResult
    data class Error(val message: String) : ModrinthSearchResult
}

/**
 * Classifies and resolves plugin/mod URLs from Modrinth v2, GitHub Releases, GitLab Releases v4,
 * direct HTTPS JAR/ZIP URLs, and optional CurseForge v1 (via MOD_PROXY_URL or CURSEFORGE_API_KEY).
 */
object ModPluginResolver {
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient by lazy { SecureUrlValidator.createHardenedPublicClient("MoonHost/1.0.0 (Android)") }

    fun classifyUrl(rawUrl: String): AddonSourceProvider {
        val lower = rawUrl.trim().lowercase()
        return when {
            lower.contains("modrinth.com/") -> AddonSourceProvider.MODRINTH
            lower.contains("curseforge.com/") -> AddonSourceProvider.CURSEFORGE
            lower.contains("github.com/") || lower.contains("raw.githubusercontent.com/") -> AddonSourceProvider.GITHUB
            lower.contains("gitlab.com/") -> AddonSourceProvider.GITLAB
            lower.startsWith("https://") && (lower.endsWith(".jar") || lower.endsWith(".zip")) -> AddonSourceProvider.DIRECT_HTTPS
            lower.startsWith("https://") -> AddonSourceProvider.UNSUPPORTED
            else -> AddonSourceProvider.UNSUPPORTED
        }
    }

    /**
     * Converts GitHub blob URLs (e.g. github.com/owner/repo/blob/main/download.zip)
     * into downloadable raw URLs (raw.githubusercontent.com/owner/repo/main/download.zip).
     */
    fun convertGitHubBlobToRaw(url: String): String {
        val regex = Regex("^https://github\\.com/([^/]+)/([^/]+)/blob/(.+)$")
        val match = regex.matchEntire(url.trim()) ?: return url.trim()
        val (owner, repo, rest) = match.destructured
        return "https://raw.githubusercontent.com/$owner/$repo/$rest"
    }

    /**
     * Builds Modrinth v2 facets JSON array for Plugins or Mods tailored to the server software and MC version.
     */
    fun buildModrinthFacets(
        targetSoftware: String,
        targetMcVersion: String,
        isPluginTab: Boolean,
        includeMcVersion: Boolean
    ): String {
        val groups = mutableListOf<String>()
        val sw = targetSoftware.trim().uppercase()
        if (isPluginTab) {
            groups += """["categories:paper","categories:spigot","categories:bukkit","categories:purpur","categories:folia"]"""
            groups += """["project_type:plugin"]"""
        } else {
            val loaderGroup = when {
                sw.contains("ARCLIGHT") || sw.contains("MODPACK") -> """["categories:forge","categories:neoforge","categories:fabric"]"""
                sw.contains("FORGE") && !sw.contains("NEO") -> """["categories:forge","categories:neoforge"]"""
                sw.contains("NEO") -> """["categories:neoforge","categories:forge"]"""
                else -> """["categories:fabric","categories:quilt"]"""
            }
            groups += loaderGroup
            groups += """["project_type:mod"]"""
        }
        if (includeMcVersion && targetMcVersion.isNotBlank() && !targetMcVersion.equals("latest", true)) {
            val escapedVer = targetMcVersion.replace("\"", "")
            groups += """["versions:$escapedVer"]"""
        }
        return "[${groups.joinToString(",")}]"
    }

    /**
     * Searches real trending/popular Modrinth v2 plugins or mods.
     * When [query] is blank, results are ordered by download count so popular items appear immediately.
     */
    suspend fun searchModrinth(
        query: String,
        targetSoftware: String,
        targetMcVersion: String,
        isPluginTab: Boolean,
        limit: Int = 20
    ): ModrinthSearchResult = withContext(Dispatchers.IO) {
        val cleanQ = query.trim()
        val sortIndex = if (cleanQ.isBlank()) "downloads" else "relevance"
        val encodedQ = java.net.URLEncoder.encode(cleanQ, "UTF-8")

        fun runQuery(includeVersion: Boolean): List<ModrinthSearchItem> {
            val facets = buildModrinthFacets(targetSoftware, targetMcVersion, isPluginTab, includeVersion)
            val encodedFacets = java.net.URLEncoder.encode(facets, "UTF-8")
            val endpoint = "https://api.modrinth.com/v2/search?query=$encodedQ&facets=$encodedFacets&index=$sortIndex&limit=${limit.coerceIn(1, 30)}"
            val req = Request.Builder().url(endpoint).get().build()
            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                String(
                    SecureUrlValidator.limitedInputStream(resp.body?.byteStream() ?: error("Empty"), 5L * 1024L * 1024L).readBytes(),
                    Charsets.UTF_8
                )
            }
            val hits = json.parseToJsonElement(body).jsonObject["hits"]?.jsonArray.orEmpty()
            return hits.mapNotNull { el ->
                val obj = el.jsonObject
                val slug = obj["slug"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.content ?: slug
                ModrinthSearchItem(
                    slug = slug,
                    title = title,
                    description = obj["description"]?.jsonPrimitive?.content.orEmpty(),
                    author = obj["author"]?.jsonPrimitive?.content.orEmpty(),
                    downloads = obj["downloads"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                    iconUrl = obj["icon_url"]?.jsonPrimitive?.content?.takeIf { it.startsWith("https://") },
                    projectType = obj["project_type"]?.jsonPrimitive?.content ?: if (isPluginTab) "plugin" else "mod",
                    categories = obj["categories"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
                )
            }
        }

        return@withContext try {
            val withVer = runQuery(includeVersion = targetMcVersion.isNotBlank())
            val finalList = if (withVer.isEmpty() && targetMcVersion.isNotBlank()) runQuery(includeVersion = false) else withVer
            ModrinthSearchResult.Success(finalList)
        } catch (e: Exception) {
            ModrinthSearchResult.Error(e.message ?: "Failed to query Modrinth catalog.")
        }
    }

    /**
     * Picks the best downloadable JAR release for a Modrinth project slug matching the server software & MC version.
     */
    suspend fun resolveModrinthBestVersion(
        slug: String,
        targetSoftware: String,
        targetMcVersion: String,
        isPluginTab: Boolean
    ): Result<ResolvedAddonFile> = withContext(Dispatchers.IO) {
        val res = resolveModrinth("https://modrinth.com/${if (isPluginTab) "plugin" else "mod"}/$slug", targetSoftware, targetMcVersion)
        when (res) {
            is AddonResolveResult.Success -> {
                val sw = targetSoftware.trim().lowercase()
                val preferred = res.files.firstOrNull { file ->
                    val matchesMc = targetMcVersion.isBlank() || file.supportedMcVersions.contains(targetMcVersion)
                    val ecoMatches = if (isPluginTab) {
                        file.ecosystem == AddonEcosystem.BUKKIT_PLUGIN
                    } else if (sw.contains("forge")) {
                        file.ecosystem == AddonEcosystem.MOD_FORGE_NEOFORGE
                    } else {
                        file.ecosystem == AddonEcosystem.MOD_FABRIC_QUILT
                    }
                    matchesMc && ecoMatches
                } ?: res.files.firstOrNull { it.compatibilityWarning == null } ?: res.files.first()
                Result.success(preferred)
            }
            is AddonResolveResult.Error -> Result.failure(IllegalStateException(res.message))
        }
    }

    suspend fun resolve(rawUrl: String, targetSoftware: String, targetMcVersion: String): AddonResolveResult = withContext(Dispatchers.IO) {
        val clean = rawUrl.trim()
        val validUrl = try {
            SecureUrlValidator.validateHttpsUrl(clean, allowExplicitLocalLan = false)
        } catch (e: Exception) {
            return@withContext AddonResolveResult.Error(
                code = "URL_BLOCKED",
                title = "Unsafe or invalid URL",
                message = e.message ?: "Only public HTTPS URLs are accepted.",
                suggestion = "Use an official HTTPS Modrinth, GitHub, GitLab, or direct JAR link."
            )
        }

        when (classifyUrl(validUrl.toString())) {
            AddonSourceProvider.MODRINTH -> resolveModrinth(validUrl.toString(), targetSoftware, targetMcVersion)
            AddonSourceProvider.CURSEFORGE -> resolveCurseForgeStatus()
            AddonSourceProvider.GITHUB -> resolveGitHub(validUrl.toString(), targetSoftware, targetMcVersion)
            AddonSourceProvider.GITLAB -> resolveGitLab(validUrl.toString(), targetSoftware, targetMcVersion)
            AddonSourceProvider.DIRECT_HTTPS -> resolveDirectHttps(validUrl.toString(), targetSoftware, targetMcVersion)
            AddonSourceProvider.UNSUPPORTED -> AddonResolveResult.Error(
                code = "UNSUPPORTED_SOURCE",
                title = "Unsupported website",
                message = "MoonHost cannot automatically scrape this website.",
                suggestion = "Provide a Modrinth, GitHub Release, GitLab Release, or direct HTTPS .jar/.zip URL."
            )
        }
    }

    private fun resolveModrinth(url: String, targetSoftware: String, targetMcVersion: String): AddonResolveResult {
        val slugMatch = Regex("modrinth\\.com/(?:mod|plugin|datapack)/([^/?#]+)").find(url)
            ?: return AddonResolveResult.Error("INVALID_MODRINTH", "Invalid Modrinth link", "Could not detect project slug.", "Copy the project page URL from modrinth.com.")
        val slug = slugMatch.groupValues[1]
        val endpoint = "https://api.modrinth.com/v2/project/$slug/version"
        return try {
            val req = Request.Builder().url(endpoint).get().build()
            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                String(SecureUrlValidator.limitedInputStream(resp.body?.byteStream() ?: error("Empty"), 5L * 1024L * 1024L).readBytes(), Charsets.UTF_8)
            }
            val arr = json.parseToJsonElement(body).jsonArray
            val files = arr.take(10).mapNotNull { el ->
                val obj = el.jsonObject
                val loaders = obj["loaders"]?.jsonArray?.map { it.jsonPrimitive.content.lowercase() }.orEmpty()
                val mcVersions = obj["game_versions"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
                val primaryFile = obj["files"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@mapNotNull null
                val eco = detectEcosystemFromLoaders(loaders)
                val compatWarning = buildCompatibilityWarning(targetSoftware, targetMcVersion, eco, mcVersions)
                ResolvedAddonFile(
                    source = AddonSourceProvider.MODRINTH,
                    title = obj["name"]?.jsonPrimitive?.content ?: slug,
                    fileName = primaryFile["filename"]?.jsonPrimitive?.content ?: "$slug.jar",
                    versionLabel = obj["version_number"]?.jsonPrimitive?.content ?: "latest",
                    downloadUrl = primaryFile["url"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                    ecosystem = eco,
                    supportedMcVersions = mcVersions,
                    expectedSha256 = primaryFile["hashes"]?.jsonObject?.get("sha256")?.jsonPrimitive?.content,
                    sizeBytes = primaryFile["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                    compatibilityWarning = compatWarning
                )
            }
            if (files.isEmpty()) AddonResolveResult.Error("NO_FILES", "No downloadable files found", "This Modrinth project has no matching releases.", "Check the project page on Modrinth.")
            else AddonResolveResult.Success(files)
        } catch (e: Exception) {
            AddonResolveResult.Error("MODRINTH_ERROR", "Modrinth lookup failed", e.message ?: "Request failed.", "Retry or download the JAR directly.")
        }
    }

    private fun resolveCurseForgeStatus(): AddonResolveResult {
        val hasProxy = BuildConfig.MOD_PROXY_URL.isNotBlank()
        val hasKey = BuildConfig.CURSEFORGE_API_KEY.isNotBlank()
        return if (!hasProxy && !hasKey) {
            AddonResolveResult.Error(
                code = "CURSEFORGE_NOT_CONFIGURED",
                title = "CurseForge requires configuration",
                message = "CurseForge API v1 requires either MOD_PROXY_URL (recommended backend proxy) or CURSEFORGE_API_KEY in AI Studio Secrets.",
                suggestion = "Use Modrinth, GitHub Releases, GitLab Releases, or a direct HTTPS JAR link — or configure CurseForge in Secrets."
            )
        } else {
            AddonResolveResult.Error(
                code = "CURSEFORGE_MANUAL_SELECT",
                title = "CurseForge ready via configured key/proxy",
                message = "Enter the CurseForge numeric project ID or paste a direct file URL returned by your proxy.",
                suggestion = "Ensure the target proxy uses HTTPS and enforces gameId=432."
            )
        }
    }

    private fun resolveGitHub(url: String, targetSoftware: String, targetMcVersion: String): AddonResolveResult {
        val raw = convertGitHubBlobToRaw(url)
        if (raw.endsWith(".jar", true) || raw.endsWith(".zip", true)) {
            return resolveDirectHttps(raw, targetSoftware, targetMcVersion, AddonSourceProvider.GITHUB)
        }
        val repoMatch = Regex("github\\.com/([^/]+)/([^/?#]+)").find(url)
            ?: return AddonResolveResult.Error("INVALID_GITHUB", "Invalid GitHub URL", "Could not detect repository owner/name.", "Paste a GitHub Releases page URL.")
        val owner = repoMatch.groupValues[1]
        val repo = repoMatch.groupValues[2].removeSuffix(".git")
        val endpoint = "https://api.github.com/repos/$owner/$repo/releases"
        return try {
            val req = Request.Builder().url(endpoint).header("Accept", "application/vnd.github+json").get().build()
            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                String(SecureUrlValidator.limitedInputStream(resp.body?.byteStream() ?: error("Empty"), 5L * 1024L * 1024L).readBytes(), Charsets.UTF_8)
            }
            val arr = json.parseToJsonElement(body).jsonArray
            val files = arr.take(5).flatMap { relEl ->
                val rel = relEl.jsonObject
                val tag = rel["tag_name"]?.jsonPrimitive?.content ?: "release"
                val assets = rel["assets"]?.jsonArray.orEmpty()
                assets.mapNotNull { assetEl ->
                    val a = assetEl.jsonObject
                    val name = a["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    if (!name.endsWith(".jar", true) && !name.endsWith(".zip", true)) return@mapNotNull null
                    ResolvedAddonFile(
                        source = AddonSourceProvider.GITHUB,
                        title = "$repo ($tag)",
                        fileName = name,
                        versionLabel = tag,
                        downloadUrl = a["browser_download_url"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                        ecosystem = MinecraftSoftwareCatalog.definitionFor(targetSoftware).addonEcosystem,
                        supportedMcVersions = emptyList(),
                        sizeBytes = a["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                        compatibilityWarning = "Verify Minecraft $targetMcVersion & $targetSoftware compatibility before installing."
                    )
                }
            }
            if (files.isEmpty()) AddonResolveResult.Error("NO_ASSETS", "No .jar/.zip release assets", "This GitHub repository has no compatible release assets.", "Upload the JAR manually via SFTP Files.")
            else AddonResolveResult.Success(files)
        } catch (e: Exception) {
            AddonResolveResult.Error("GITHUB_ERROR", "GitHub lookup failed", e.message ?: "Request failed.", "Check that the repository is public and retry.")
        }
    }

    private fun resolveGitLab(url: String, targetSoftware: String, targetMcVersion: String): AddonResolveResult {
        val match = Regex("gitlab\\.com/([^?#]+?)(?:/-/releases.*|$)").find(url)
            ?: return AddonResolveResult.Error("INVALID_GITLAB", "Invalid GitLab URL", "Could not detect GitLab project path.", "Use https://gitlab.com/group/project/-/releases.")
        val encodedPath = java.net.URLEncoder.encode(match.groupValues[1].trim('/'), "UTF-8")
        val endpoint = "https://gitlab.com/api/v4/projects/$encodedPath/releases"
        return try {
            val req = Request.Builder().url(endpoint).get().build()
            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                String(SecureUrlValidator.limitedInputStream(resp.body?.byteStream() ?: error("Empty"), 5L * 1024L * 1024L).readBytes(), Charsets.UTF_8)
            }
            val arr = json.parseToJsonElement(body).jsonArray
            val files = arr.take(5).flatMap { relEl ->
                val rel = relEl.jsonObject
                val tag = rel["tag_name"]?.jsonPrimitive?.content ?: "release"
                val links = rel["assets"]?.jsonObject?.get("links")?.jsonArray.orEmpty()
                links.mapNotNull { l ->
                    val obj = l.jsonObject
                    val linkUrl = obj["url"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val name = obj["name"]?.jsonPrimitive?.content ?: linkUrl.substringAfterLast('/')
                    if (!linkUrl.startsWith("https://")) return@mapNotNull null
                    ResolvedAddonFile(
                        source = AddonSourceProvider.GITLAB,
                        title = name,
                        fileName = if (name.endsWith(".jar") || name.endsWith(".zip")) name else "$name.jar",
                        versionLabel = tag,
                        downloadUrl = linkUrl,
                        ecosystem = MinecraftSoftwareCatalog.definitionFor(targetSoftware).addonEcosystem,
                        supportedMcVersions = emptyList(),
                        compatibilityWarning = "Verify Minecraft $targetMcVersion & $targetSoftware compatibility."
                    )
                }
            }
            if (files.isEmpty()) AddonResolveResult.Error("NO_ASSETS", "No GitLab release links", "No downloadable release assets were listed.", "Provide a direct HTTPS .jar link.")
            else AddonResolveResult.Success(files)
        } catch (e: Exception) {
            AddonResolveResult.Error("GITLAB_ERROR", "GitLab lookup failed", e.message ?: "Request failed.", "Check that the project is public and retry.")
        }
    }

    private fun resolveDirectHttps(
        url: String,
        targetSoftware: String,
        targetMcVersion: String,
        provider: AddonSourceProvider = AddonSourceProvider.DIRECT_HTTPS
    ): AddonResolveResult {
        val fileName = url.substringAfterLast('/').substringBefore('?').ifBlank { "download.jar" }
        return AddonResolveResult.Success(
            listOf(
                ResolvedAddonFile(
                    source = provider,
                    title = fileName,
                    fileName = fileName,
                    versionLabel = "Direct",
                    downloadUrl = url,
                    ecosystem = MinecraftSoftwareCatalog.definitionFor(targetSoftware).addonEcosystem,
                    supportedMcVersions = emptyList(),
                    compatibilityWarning = "Direct link cannot be pre-verified against $targetSoftware $targetMcVersion. File magic bytes & size cap are enforced on download."
                )
            )
        )
    }

    fun hasZipOrJarMagicBytes(header: ByteArray): Boolean =
        header.size >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() && header[2] == 0x03.toByte() && header[3] == 0x04.toByte()

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    internal fun detectEcosystemFromLoaders(loaders: List<String>): AddonEcosystem = when {
        loaders.any { it in setOf("paper", "spigot", "bukkit", "purpur", "folia") } -> AddonEcosystem.BUKKIT_PLUGIN
        loaders.any { it in setOf("fabric", "quilt") } -> AddonEcosystem.MOD_FABRIC_QUILT
        loaders.any { it in setOf("forge", "neoforge") } -> AddonEcosystem.MOD_FORGE_NEOFORGE
        else -> AddonEcosystem.VANILLA_NONE
    }

    internal fun buildCompatibilityWarning(
        targetSoftware: String,
        targetMcVersion: String,
        addonEco: AddonEcosystem,
        supportedMcVersions: List<String>
    ): String? {
        if (!MinecraftSoftwareCatalog.isAddonCompatible(targetSoftware, addonEco)) {
            return "INCOMPATIBLE: ${addonEco.name.replace('_', ' ')} cannot load on $targetSoftware."
        }
        if (supportedMcVersions.isNotEmpty() && !supportedMcVersions.contains(targetMcVersion)) {
            return "Version warning: built for ${supportedMcVersions.take(3).joinToString()}, server is $targetMcVersion."
        }
        return null
    }
}
