package com.example.core.common

import java.util.Locale

object Validators {
    private val GMAIL_REGEX = Regex("^[a-zA-Z0-9._%+\\-]+@gmail\\.com$", RegexOption.IGNORE_CASE)
    private val DIR_NAME_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,64}$")
    private val OTP_REGEX = Regex("^\\d{6}$")
    private val PORT_RANGE = 1..65535
    private val MC_PORT_RANGE = 1024..65535
    private val USERNAME_REGEX = Regex("^[a-zA-Z0-9._\\-]{1,64}$")

    fun isValidGmail(email: String): Boolean {
        val trimmed = email.trim()
        return trimmed.length in 11..120 && GMAIL_REGEX.matches(trimmed)
    }

    fun normalizeGmail(email: String): String = email.trim().lowercase(Locale.ROOT)

    fun isValidPassword(password: String): Boolean {
        if (password.length !in 8..128) return false
        val hasLetter = password.any { it.isLetter() }
        val hasDigit = password.any { it.isDigit() }
        return hasLetter && hasDigit
    }

    fun isValidDisplayName(name: String): Boolean {
        val trimmed = name.trim()
        return trimmed.isNotEmpty() && trimmed.length <= 20
    }

    fun isValidOtp(code: String): Boolean = OTP_REGEX.matches(code.trim())

    fun isValidSshPort(port: Int): Boolean = port in PORT_RANGE

    fun isValidMinecraftPort(port: Int): Boolean = port in MC_PORT_RANGE

    fun isValidSshUsername(username: String): Boolean = USERNAME_REGEX.matches(username.trim())

    fun isValidServerDirName(name: String): Boolean = DIR_NAME_REGEX.matches(name.trim())

    fun isValidWorldFolderName(name: String): Boolean = DIR_NAME_REGEX.matches(name.trim()) &&
        name.trim() !in setOf(".", "..") &&
        !name.trim().startsWith(".")

    fun sanitizeServerDirName(displayName: String): String {
        val cleaned = displayName.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_\\-]+"), "_")
            .trim('_')
            .take(40)
        return cleaned.ifEmpty { "server_${System.currentTimeMillis() % 100000}" }
    }

    fun isValidServerName(name: String): Boolean {
        val trimmed = name.trim()
        return trimmed.isNotEmpty() && trimmed.length <= 40
    }

    fun isValidPublicHost(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return true
        if (trimmed.length > 253) return false
        if (trimmed.any { it.isWhitespace() || it in setOf('/', '\\', '?', '#', '@', ';', '&', '|', '$', '`', '\'', '"') }) {
            return false
        }
        return Regex("^[a-zA-Z0-9.:\\[\\]_\\-]+$").matches(trimmed)
    }

    fun isValidArchiveName(name: String): Boolean {
        val trimmed = name.trim()
        return trimmed.length in 5..128 &&
            !trimmed.contains('/') &&
            !trimmed.contains('\\') &&
            !trimmed.contains("..") &&
            trimmed.endsWith(".tar.gz")
    }

    /**
     * Escapes a single argument safely for POSIX shell execution inside Termux.
     */
    fun shellQuote(raw: String): String {
        return "'" + raw.replace("'", "'\"'\"'") + "'"
    }

    /**
     * Converts GitHub blob URLs to raw.githubusercontent.com so HTML pages are never fetched as archives.
     */
    fun normalizeGitHubBlobToRaw(url: String): String {
        val trimmed = url.trim()
        val blobRegex = Regex("^https://github\\.com/([^/]+)/([^/]+)/blob/(.+)$", RegexOption.IGNORE_CASE)
        val match = blobRegex.matchEntire(trimmed) ?: return trimmed
        val owner = match.groupValues[1]
        val repo = match.groupValues[2]
        val path = match.groupValues[3]
        return "https://raw.githubusercontent.com/$owner/$repo/$path"
    }

    fun isValidPathInsideRoot(rootCanonical: String, relativeEntry: String): Boolean {
        if (relativeEntry.isBlank()) return false
        if (relativeEntry.contains('\u0000')) return false
        if (relativeEntry.startsWith("/") || relativeEntry.startsWith("\\")) return false
        val normalizedParts = mutableListOf<String>()
        val rawParts = relativeEntry.replace('\\', '/').split('/')
        for (part in rawParts) {
            when (part) {
                "", "." -> continue
                ".." -> if (normalizedParts.isEmpty()) return false else normalizedParts.removeAt(normalizedParts.lastIndex)
                else -> normalizedParts.add(part)
            }
        }
        val cleanRoot = rootCanonical.trimEnd('/')
        val resolved = if (normalizedParts.isEmpty()) cleanRoot else "$cleanRoot/${normalizedParts.joinToString("/")}"
        return resolved == cleanRoot || resolved.startsWith("$cleanRoot/")
    }
}
