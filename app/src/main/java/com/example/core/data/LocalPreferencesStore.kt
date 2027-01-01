package com.example.core.data

import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.security.KeystoreCrypto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.moonHostDataStore by preferencesDataStore(name = "moonhost_prefs")

enum class SshAuthMethod { PASSWORD, PRIVATE_KEY }

data class TermuxConnectionProfile(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "My Termux",
    val host: String = "127.0.0.1",
    val port: Int = 8022,
    val username: String = "",
    val authMethod: SshAuthMethod = SshAuthMethod.PASSWORD,
    val encryptedPassword: String = "",
    val encryptedPrivateKey: String = "",
    val encryptedPassphrase: String = "",
    val isLocalhostPreset: Boolean = true,
    val lastConnectedMs: Long = 0L,
    val lastLatencyMs: Long = -1L
) {
    fun decryptedPassword(): String = KeystoreCrypto.decrypt(encryptedPassword)
    fun decryptedPrivateKey(): String = KeystoreCrypto.decrypt(encryptedPrivateKey)
    fun decryptedPassphrase(): String = KeystoreCrypto.decrypt(encryptedPassphrase)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("label", label)
        put("host", host)
        put("port", port)
        put("username", username)
        put("authMethod", authMethod.name)
        put("encryptedPassword", encryptedPassword)
        put("encryptedPrivateKey", encryptedPrivateKey)
        put("encryptedPassphrase", encryptedPassphrase)
        put("isLocalhostPreset", isLocalhostPreset)
        put("lastConnectedMs", lastConnectedMs)
        put("lastLatencyMs", lastLatencyMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): TermuxConnectionProfile = TermuxConnectionProfile(
            id = obj.optString("id", UUID.randomUUID().toString()),
            label = obj.optString("label", "My Termux"),
            host = obj.optString("host", "127.0.0.1"),
            port = obj.optInt("port", 8022),
            username = obj.optString("username", ""),
            authMethod = enumValues<SshAuthMethod>().firstOrNull { it.name == obj.optString("authMethod") } ?: SshAuthMethod.PASSWORD,
            encryptedPassword = obj.optString("encryptedPassword", ""),
            encryptedPrivateKey = obj.optString("encryptedPrivateKey", ""),
            encryptedPassphrase = obj.optString("encryptedPassphrase", ""),
            isLocalhostPreset = obj.optBoolean("isLocalhostPreset", obj.optString("host") == "127.0.0.1"),
            lastConnectedMs = obj.optLong("lastConnectedMs", 0L),
            lastLatencyMs = obj.optLong("lastLatencyMs", -1L)
        )

        fun createEncrypted(
            id: String = UUID.randomUUID().toString(),
            label: String,
            host: String,
            port: Int,
            username: String,
            authMethod: SshAuthMethod,
            rawPassword: String,
            rawPrivateKey: String,
            rawPassphrase: String,
            isLocalhostPreset: Boolean
        ): TermuxConnectionProfile = TermuxConnectionProfile(
            id = id,
            label = label.ifBlank { if (isLocalhostPreset) "This Device (Termux)" else host },
            host = host.trim(),
            port = port,
            username = username.trim(),
            authMethod = authMethod,
            encryptedPassword = KeystoreCrypto.encrypt(rawPassword),
            encryptedPrivateKey = KeystoreCrypto.encrypt(rawPrivateKey),
            encryptedPassphrase = KeystoreCrypto.encrypt(rawPassphrase),
            isLocalhostPreset = isLocalhostPreset
        )
    }
}

data class PinnedHostKey(
    val hostPortKey: String,
    val keyType: String,
    val keyBase64: String,
    val sha256Fingerprint: String,
    val trustedAtMs: Long
)

data class LocalAppPreferences(
    val introSeen: Boolean = false,
    val guideCompleted: Boolean = false,
    val languageCode: String = "en",
    val themeMode: String = "LIGHT",
    val deviceId: String = "",
    val activeConnectionId: String = "",
    val backgroundMonitorEnabled: Boolean = false,
    val lastSyncedUid: String = "",
    val rememberedEmail: String = "",
    val rememberMe: Boolean = false,
    val localAvatarUri: String = "",
    val connections: List<TermuxConnectionProfile> = emptyList(),
    val serverMapUrls: Map<String, String> = emptyMap(),
    val serverCnameTargets: Map<String, String> = emptyMap(),
    val consoleCommandHistory: List<String> = emptyList()
)

class LocalPreferencesStore(private val context: Context) {
    private val keyIntroSeen = booleanPreferencesKey("intro_seen")
    private val keyGuideCompleted = booleanPreferencesKey("guide_completed")
    private val keyLanguage = stringPreferencesKey("language_code")
    private val keyTheme = stringPreferencesKey("theme_mode")
    private val keyDeviceId = stringPreferencesKey("device_id")
    private val keyActiveConnId = stringPreferencesKey("active_connection_id")
    private val keyConnectionsJson = stringPreferencesKey("termux_connections_json")
    private val keyPinnedHostKeys = stringPreferencesKey("pinned_ssh_host_keys_json")
    private val keyBgMonitor = booleanPreferencesKey("bg_monitor_enabled")
    private val keyLastSyncedUid = stringPreferencesKey("last_synced_uid")
    private val keyRememberedEmail = stringPreferencesKey("remembered_email")
    private val keyRememberMe = booleanPreferencesKey("remember_me")
    private val keyLocalAvatarUri = stringPreferencesKey("local_avatar_uri")
    private val keyServerMapUrls = stringPreferencesKey("server_map_urls_json")
    private val keyServerCnameTargets = stringPreferencesKey("server_cname_targets_json")
    private val keyConsoleHistory = stringPreferencesKey("console_command_history_json")

    val preferencesFlow: Flow<LocalAppPreferences> = context.moonHostDataStore.data.map { prefs ->
        val rawConns = prefs[keyConnectionsJson].orEmpty()
        val parsedConns = parseConnections(rawConns)
        LocalAppPreferences(
            introSeen = prefs[keyIntroSeen] ?: false,
            guideCompleted = prefs[keyGuideCompleted] ?: false,
            languageCode = prefs[keyLanguage] ?: "en",
            themeMode = prefs[keyTheme] ?: "LIGHT",
            deviceId = prefs[keyDeviceId].orEmpty(),
            activeConnectionId = prefs[keyActiveConnId].orEmpty(),
            backgroundMonitorEnabled = prefs[keyBgMonitor] ?: false,
            lastSyncedUid = prefs[keyLastSyncedUid].orEmpty(),
            rememberedEmail = prefs[keyRememberedEmail].orEmpty(),
            rememberMe = prefs[keyRememberMe] ?: false,
            localAvatarUri = prefs[keyLocalAvatarUri].orEmpty(),
            connections = parsedConns,
            serverMapUrls = parseStringMap(prefs[keyServerMapUrls].orEmpty()),
            serverCnameTargets = parseStringMap(prefs[keyServerCnameTargets].orEmpty()),
            consoleCommandHistory = parseStringList(prefs[keyConsoleHistory].orEmpty())
        )
    }

    suspend fun getOrCreateDeviceId(): String {
        val current = context.moonHostDataStore.data.first()[keyDeviceId].orEmpty()
        if (current.isNotBlank()) return current
        val created = "dev_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        context.moonHostDataStore.edit { it[keyDeviceId] = created }
        return created
    }

    fun deviceDisplayName(): String =
        "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".take(72)

    suspend fun setIntroSeen(seen: Boolean) {
        context.moonHostDataStore.edit { it[keyIntroSeen] = seen }
    }

    suspend fun setLanguageCode(code: String) {
        context.moonHostDataStore.edit { it[keyLanguage] = code }
    }

    suspend fun setThemeMode(mode: String) {
        context.moonHostDataStore.edit { it[keyTheme] = mode }
    }

    suspend fun setBackgroundMonitorEnabled(enabled: Boolean) {
        context.moonHostDataStore.edit { it[keyBgMonitor] = enabled }
    }

    suspend fun setLastSyncedUid(uid: String) {
        context.moonHostDataStore.edit { it[keyLastSyncedUid] = uid }
    }

    suspend fun setRememberMe(enabled: Boolean, email: String) {
        context.moonHostDataStore.edit {
            it[keyRememberMe] = enabled
            it[keyRememberedEmail] = if (enabled) email.trim() else ""
        }
    }

    suspend fun setLocalAvatarUri(uri: String) {
        context.moonHostDataStore.edit { it[keyLocalAvatarUri] = uri }
    }

    suspend fun setGuideCompleted(completed: Boolean) {
        context.moonHostDataStore.edit { it[keyGuideCompleted] = completed }
    }

    suspend fun setServerMapUrl(serverId: String, url: String) {
        context.moonHostDataStore.edit { prefs ->
            val map = parseStringMap(prefs[keyServerMapUrls].orEmpty()).toMutableMap()
            val cleaned = url.trim()
            if (cleaned.isEmpty()) map.remove(serverId) else map[serverId] = cleaned
            val obj = JSONObject()
            map.forEach { (k, v) -> obj.put(k, v) }
            prefs[keyServerMapUrls] = obj.toString()
        }
    }

    suspend fun setServerCnameTarget(serverId: String, target: String) {
        context.moonHostDataStore.edit { prefs ->
            val map = parseStringMap(prefs[keyServerCnameTargets].orEmpty()).toMutableMap()
            val cleaned = target.trim()
            if (cleaned.isEmpty()) map.remove(serverId) else map[serverId] = cleaned
            val obj = JSONObject()
            map.forEach { (k, v) -> obj.put(k, v) }
            prefs[keyServerCnameTargets] = obj.toString()
        }
    }

    suspend fun addConsoleCommandHistory(command: String, maxItems: Int = 25) {
        val cleaned = command.trim()
        if (cleaned.isEmpty()) return
        context.moonHostDataStore.edit { prefs ->
            val current = parseStringList(prefs[keyConsoleHistory].orEmpty()).toMutableList()
            current.removeAll { it == cleaned }
            current.add(0, cleaned)
            val arr = JSONArray()
            current.take(maxItems).forEach { arr.put(it) }
            prefs[keyConsoleHistory] = arr.toString()
        }
    }

    suspend fun clearConsoleCommandHistory() {
        context.moonHostDataStore.edit { it[keyConsoleHistory] = "[]" }
    }

    suspend fun upsertConnection(profile: TermuxConnectionProfile, makeActive: Boolean = true) {
        context.moonHostDataStore.edit { prefs ->
            val list = parseConnections(prefs[keyConnectionsJson].orEmpty()).toMutableList()
            val idx = list.indexOfFirst { it.id == profile.id }
            if (idx >= 0) list[idx] = profile else list.add(0, profile)
            prefs[keyConnectionsJson] = serializeConnections(list)
            if (makeActive || prefs[keyActiveConnId].isNullOrBlank()) {
                prefs[keyActiveConnId] = profile.id
            }
        }
    }

    suspend fun removeConnection(connectionId: String) {
        context.moonHostDataStore.edit { prefs ->
            val list = parseConnections(prefs[keyConnectionsJson].orEmpty()).filterNot { it.id == connectionId }
            prefs[keyConnectionsJson] = serializeConnections(list)
            if (prefs[keyActiveConnId] == connectionId) {
                prefs[keyActiveConnId] = list.firstOrNull()?.id.orEmpty()
            }
        }
    }

    suspend fun setActiveConnection(connectionId: String) {
        context.moonHostDataStore.edit { it[keyActiveConnId] = connectionId }
    }

    suspend fun getPinnedHostKey(host: String, port: Int): PinnedHostKey? {
        val raw = context.moonHostDataStore.data.first()[keyPinnedHostKeys].orEmpty()
        return parseHostKeys(raw)["$host:$port"]
    }

    suspend fun pinHostKey(key: PinnedHostKey) {
        context.moonHostDataStore.edit { prefs ->
            val map = parseHostKeys(prefs[keyPinnedHostKeys].orEmpty()).toMutableMap()
            map[key.hostPortKey] = key
            val arr = JSONArray()
            map.values.forEach { k ->
                arr.put(JSONObject().apply {
                    put("hostPortKey", k.hostPortKey)
                    put("keyType", k.keyType)
                    put("keyBase64", k.keyBase64)
                    put("sha256Fingerprint", k.sha256Fingerprint)
                    put("trustedAtMs", k.trustedAtMs)
                })
            }
            prefs[keyPinnedHostKeys] = arr.toString()
        }
    }

    suspend fun removePinnedHostKey(host: String, port: Int) {
        context.moonHostDataStore.edit { prefs ->
            val map = parseHostKeys(prefs[keyPinnedHostKeys].orEmpty()).toMutableMap()
            map.remove("$host:$port")
            val arr = JSONArray()
            map.values.forEach { k ->
                arr.put(JSONObject().apply {
                    put("hostPortKey", k.hostPortKey)
                    put("keyType", k.keyType)
                    put("keyBase64", k.keyBase64)
                    put("sha256Fingerprint", k.sha256Fingerprint)
                    put("trustedAtMs", k.trustedAtMs)
                })
            }
            prefs[keyPinnedHostKeys] = arr.toString()
        }
    }

    private fun parseConnections(raw: String): List<TermuxConnectionProfile> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { TermuxConnectionProfile.fromJson(arr.getJSONObject(it)) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeConnections(list: List<TermuxConnectionProfile>): String {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        return arr.toString()
    }

    private fun parseHostKeys(raw: String): Map<String, PinnedHostKey> {
        if (raw.isBlank()) return emptyMap()
        return try {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val k = PinnedHostKey(
                        hostPortKey = obj.getString("hostPortKey"),
                        keyType = obj.getString("keyType"),
                        keyBase64 = obj.getString("keyBase64"),
                        sha256Fingerprint = obj.getString("sha256Fingerprint"),
                        trustedAtMs = obj.optLong("trustedAtMs", 0L)
                    )
                    put(k.hostPortKey, k)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun parseStringMap(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { k ->
                    put(k, obj.optString(k, ""))
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun parseStringList(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
