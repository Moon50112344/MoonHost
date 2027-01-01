package com.example.core.security

import com.example.core.common.Validators
import java.io.BufferedInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

data class ZipAnalysisReport(
    val isValidZip: Boolean,
    val rootPrefixDetected: String,
    val detectedSoftware: String,
    val detectedFiles: List<String>,
    val missingRecommended: List<String>,
    val missingOptional: List<String>,
    val blockedUnsafeEntries: List<String>,
    val totalEntries: Int,
    val hasWorld: Boolean,
    val hasWorldNether: Boolean,
    val hasWorldEnd: Boolean,
    val hasPluginsDirOrZip: Boolean,
    val hasModsDir: Boolean,
    val hasServerProperties: Boolean,
    val hasServerJar: Boolean,
    val hasEula: Boolean,
    val warnings: List<String>
) {
    val hasMissingItems: Boolean get() = missingRecommended.isNotEmpty() || missingOptional.isNotEmpty()
}

object ZipSafety {
    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private val ZIP_EMPTY_MAGIC = byteArrayOf(0x50, 0x4B, 0x05, 0x06)

    // Protected MoonHost internal files that MUST NEVER be overwritten during restore/import
    val PROTECTED_INTERNAL_NAMES: Set<String> = setOf(
        ".moonhost_run.json",
        ".moonhost_server.json",
        ".lock",
        ".mh_op.lock",
        ".backup.lock",
        ".backup_state.json",
        ".restore_state.json",
        ".fencing_token"
    )

    fun hasValidZipMagic(header: ByteArray): Boolean {
        if (header.size < 4) return false
        return (header[0] == ZIP_MAGIC[0] && header[1] == ZIP_MAGIC[1] && header[2] == ZIP_MAGIC[2] && header[3] == ZIP_MAGIC[3]) ||
            (header[0] == ZIP_EMPTY_MAGIC[0] && header[1] == ZIP_EMPTY_MAGIC[1] && header[2] == ZIP_EMPTY_MAGIC[2] && header[3] == ZIP_EMPTY_MAGIC[3])
    }

    fun isProtectedInternalPath(relativePath: String): Boolean {
        val clean = relativePath.replace('\\', '/').trimStart('/')
        val baseName = clean.substringAfterLast('/')
        return baseName in PROTECTED_INTERNAL_NAMES ||
            clean.startsWith("scripts/") ||
            clean.startsWith("config/moonhost")
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Streaming ZIP structure analyzer (never loads entire archive into memory).
     * Handles both root-wrapped archives and direct-root archives.
     * Accurately classifies the reference GitHub backup structure where plugins.zip,
     * world_nether/, and world_the_end/ are absent as non-fatal missing data.
     */
    fun analyzeZipStream(
        inputStream: InputStream,
        maxEntries: Int = 50_000,
        virtualRoot: String = "/moonhost/server"
    ): ZipAnalysisReport {
        val buffered = BufferedInputStream(inputStream)
        buffered.mark(8)
        val header = ByteArray(4)
        val read = buffered.read(header)
        if (read < 4 || !hasValidZipMagic(header)) {
            return ZipAnalysisReport(
                isValidZip = false,
                rootPrefixDetected = "",
                detectedSoftware = "Unknown",
                detectedFiles = emptyList(),
                missingRecommended = emptyList(),
                missingOptional = emptyList(),
                blockedUnsafeEntries = emptyList(),
                totalEntries = 0,
                hasWorld = false,
                hasWorldNether = false,
                hasWorldEnd = false,
                hasPluginsDirOrZip = false,
                hasModsDir = false,
                hasServerProperties = false,
                hasServerJar = false,
                hasEula = false,
                warnings = listOf("File is not a valid ZIP/JAR archive (possible HTML error page or corrupted file).")
            )
        }
        buffered.reset()

        val rawEntries = mutableListOf<String>()
        val unsafeEntries = mutableListOf<String>()
        var count = 0

        try {
            ZipInputStream(buffered).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    count++
                    if (count > maxEntries) {
                        unsafeEntries.add("<ZIP_ENTRY_LIMIT_EXCEEDED>")
                        break
                    }
                    val entryName = entry.name.replace('\\', '/')
                    if (!Validators.isValidPathInsideRoot(virtualRoot, entryName)) {
                        unsafeEntries.add(entryName)
                    } else {
                        rawEntries.add(entryName)
                    }
                    zis.closeEntry()
                }
            }
        } catch (e: Exception) {
            return ZipAnalysisReport(
                isValidZip = false,
                rootPrefixDetected = "",
                detectedSoftware = "Unknown",
                detectedFiles = emptyList(),
                missingRecommended = emptyList(),
                missingOptional = emptyList(),
                blockedUnsafeEntries = unsafeEntries,
                totalEntries = count,
                hasWorld = false,
                hasWorldNether = false,
                hasWorldEnd = false,
                hasPluginsDirOrZip = false,
                hasModsDir = false,
                hasServerProperties = false,
                hasServerJar = false,
                hasEula = false,
                warnings = listOf("ZIP stream corrupted: ${e.message ?: "unexpected error"}")
            )
        }

        // Detect single top-level wrapper folder (e.g., "my-server/server.properties")
        val topSegments = rawEntries
            .filter { it.contains('/') }
            .map { it.substringBefore('/') + "/" }
            .distinct()
        val hasRootFiles = rawEntries.any { !it.contains('/') && it.isNotBlank() }
        val rootPrefix = if (!hasRootFiles && topSegments.size == 1) topSegments.first() else ""

        val normalized = rawEntries.map {
            if (rootPrefix.isNotEmpty() && it.startsWith(rootPrefix)) it.removePrefix(rootPrefix) else it
        }.filter { it.isNotBlank() }

        val lowerSet = normalized.map { it.lowercase() }.toSet()
        val hasServerProps = "server.properties" in lowerSet
        val hasEula = "eula.txt" in lowerSet
        val hasBukkit = "bukkit.yml" in lowerSet
        val hasSpigot = "spigot.yml" in lowerSet
        val hasPaper = lowerSet.any { it.startsWith("config/paper-") || it == "paper.yml" }
        val hasWorld = normalized.any { it.equals("world/", ignoreCase = true) || it.startsWith("world/", ignoreCase = true) }
        val hasWorldNether = normalized.any { it.startsWith("world_nether/", ignoreCase = true) || it.equals("world_nether/", ignoreCase = true) }
        val hasWorldEnd = normalized.any { it.startsWith("world_the_end/", ignoreCase = true) || it.equals("world_the_end/", ignoreCase = true) }
        val hasPlugins = normalized.any {
            it.startsWith("plugins/", ignoreCase = true) || it.equals("plugins.zip", ignoreCase = true)
        }
        val hasMods = normalized.any { it.startsWith("mods/", ignoreCase = true) }
        val hasServerJar = normalized.any {
            !it.contains('/') && it.endsWith(".jar", ignoreCase = true)
        }
        val detectedSoftware = when {
            hasPaper -> "Paper"
            hasSpigot -> "Spigot / Paper"
            hasBukkit -> "Bukkit / Spigot"
            hasMods -> "Fabric / Forge / NeoForge"
            else -> "Unknown"
        }

        val detectedHighlights = mutableListOf<String>()
        listOf(
            "server.properties", "eula.txt", "bukkit.yml", "spigot.yml",
            "ops.json", "commands.yml", "whitelist.json", "banned-ips.json", "banned-players.json"
        ).forEach { fname ->
            if (fname in lowerSet) detectedHighlights.add(fname)
        }
        if (hasWorld) detectedHighlights.add("world/")
        if (hasWorldNether) detectedHighlights.add("world_nether/")
        if (hasWorldEnd) detectedHighlights.add("world_the_end/")
        if (hasPlugins) detectedHighlights.add("plugins/")
        if (hasMods) detectedHighlights.add("mods/")
        if (hasServerJar) detectedHighlights.add("server.jar")

        val missingRecommended = mutableListOf<String>()
        if (!hasServerProps) missingRecommended.add("server.properties")
        if (!hasServerJar) missingRecommended.add("server.jar")

        val missingOptional = mutableListOf<String>()
        if (!hasPlugins && (hasBukkit || hasSpigot || hasPaper)) missingOptional.add("plugins.zip / plugins/")
        if (!hasWorldNether) missingOptional.add("world_nether/")
        if (!hasWorldEnd) missingOptional.add("world_the_end/")
        if (!hasEula) missingOptional.add("eula.txt")

        val warnings = mutableListOf<String>()
        if (unsafeEntries.isNotEmpty()) {
            warnings.add("Blocked ${unsafeEntries.size} unsafe path-traversal entry/entries ('../').")
        }
        if (missingOptional.isNotEmpty()) {
            warnings.add("Absent optional components (${missingOptional.joinToString(", ")}) are not treated as archive errors.")
        }
        if (!hasServerJar) {
            warnings.add("No server executable JAR found — you can download the matching software version after import.")
        }

        return ZipAnalysisReport(
            isValidZip = unsafeEntries.isEmpty() || normalized.isNotEmpty(),
            rootPrefixDetected = rootPrefix,
            detectedSoftware = detectedSoftware,
            detectedFiles = detectedHighlights,
            missingRecommended = missingRecommended,
            missingOptional = missingOptional,
            blockedUnsafeEntries = unsafeEntries,
            totalEntries = count,
            hasWorld = hasWorld,
            hasWorldNether = hasWorldNether,
            hasWorldEnd = hasWorldEnd,
            hasPluginsDirOrZip = hasPlugins,
            hasModsDir = hasMods,
            hasServerProperties = hasServerProps,
            hasServerJar = hasServerJar,
            hasEula = hasEula,
            warnings = warnings
        )
    }

    /**
     * Checks mod/plugin JAR archive structure to distinguish plugins from Fabric/Forge/NeoForge/Quilt mods.
     */
    fun inspectJarKind(inputStream: InputStream): JarArchiveKind {
        var hasPluginYml = false
        var hasPaperPluginYml = false
        var hasFabricModJson = false
        var hasQuiltModJson = false
        var hasForgeToml = false
        var hasNeoForgeToml = false
        var hasX86Native = false
        try {
            ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val name = entry.name.replace('\\', '/').lowercase()
                    when {
                        name == "plugin.yml" || name == "bungee.yml" -> hasPluginYml = true
                        name == "paper-plugin.yml" -> hasPaperPluginYml = true
                        name == "fabric.mod.json" -> hasFabricModJson = true
                        name == "quilt.mod.json" -> hasQuiltModJson = true
                        name == "meta-inf/mods.toml" -> hasForgeToml = true
                        name == "meta-inf/neoforge.mods.toml" -> hasNeoForgeToml = true
                        name.endsWith(".so") && (name.contains("x86_64") || name.contains("amd64") || name.contains("linux-x64")) -> hasX86Native = true
                    }
                    zis.closeEntry()
                }
            }
        } catch (_: Exception) {
            return JarArchiveKind(JarKind.INVALID, hasX86OnlyNative = false)
        }
        val kind = when {
            hasPaperPluginYml -> JarKind.PAPER_PLUGIN
            hasPluginYml -> JarKind.BUKKIT_SPIGOT_PLUGIN
            hasNeoForgeToml -> JarKind.NEOFORGE_MOD
            hasForgeToml -> JarKind.FORGE_MOD
            hasQuiltModJson -> JarKind.QUILT_MOD
            hasFabricModJson -> JarKind.FABRIC_MOD
            else -> JarKind.UNKNOWN
        }
        return JarArchiveKind(kind, hasX86OnlyNative = hasX86Native)
    }
}

enum class JarKind {
    BUKKIT_SPIGOT_PLUGIN, PAPER_PLUGIN, FABRIC_MOD, QUILT_MOD, FORGE_MOD, NEOFORGE_MOD, UNKNOWN, INVALID
}

data class JarArchiveKind(val kind: JarKind, val hasX86OnlyNative: Boolean)
