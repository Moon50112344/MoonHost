package com.example.core.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String? = null,
    val displayName: String = "",
    val languageCode: String = "en",
    val themeMode: String = "SYSTEM",
    val onboardingCompleted: Boolean = false,
    val termuxOnboardingCompleted: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val backgroundMonitorEnabled: Boolean = false,
    val autoBackupDefaultInterval: String = "HOURS_24",
    val authProvider: String = "google.com",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeviceRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val appVersion: String = "1.0.0",
    val syncMode: String = "PRIMARY",
    val hasLocalTermux: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val lastSeenAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ServerMetadata(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val directoryName: String = "",
    val software: String = "PAPER",
    val minecraftVersion: String = "1.21.4",
    val javaMajor: Long = 21L,
    val ramMb: Long = 2048L,
    val diskQuotaAdvisoryMb: Long = 4096L,
    val cpuThreadsAdvisory: Long = 2L,
    val serverPort: Long = 25565L,
    val networkMode: String = "LAN_IP",
    val publicAddress: String = "",
    val publicPort: Long = 25565L,
    val externalRelayNote: String = "",
    val ownerDeviceId: String = "",
    val sshHostFingerprint: String? = null,
    val lastKnownStatus: String = "STOPPED",
    val onlinePlayers: Long = 0L,
    val maxPlayers: Long = 20L,
    val lockOwnerDeviceId: String? = null,
    val lockOperation: String? = null,
    val lockFencingToken: Long = 0L,
    val lockExpiresAtMs: Long? = null,
    val lockHeartbeatAtMs: Long? = null,
    val lastVerifiedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectivePlayerHost(fallbackHost: String?): String {
        val cleaned = publicAddress.trim()
        return if (cleaned.isNotEmpty()) cleaned else fallbackHost?.trim().orEmpty().ifEmpty { "127.0.0.1" }
    }

    fun effectivePlayerPort(): Int {
        val p = if (publicPort in 1L..65535L) publicPort else serverPort
        return p.coerceIn(1L, 65535L).toInt()
    }
}

@Keep
@IgnoreExtraProperties
data class BackupMetadata(
    @DocumentId val id: String = "",
    val userId: String = "",
    val serverId: String = "",
    val archiveName: String = "",
    val sizeBytes: Long = 0L,
    val sha256: String? = null,
    val scheduleType: String = "MANUAL",
    val status: String = "COMPLETE",
    val pinned: Boolean = false,
    val minecraftVersion: String? = null,
    val software: String? = null,
    val storageLocation: String = "TERMUX",
    val driveFileRef: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class ServerNetworkMode(val storageKey: String) {
    LAN_IP("LAN_IP"),
    PUBLIC_DEVICE_IP("PUBLIC_DEVICE_IP"),
    PUBLIC_EXTERNAL_IP("PUBLIC_EXTERNAL_IP"),
    CUSTOM_DOMAIN("CUSTOM_DOMAIN");

    companion object {
        fun fromKey(key: String?): ServerNetworkMode =
            entries.firstOrNull { it.storageKey == key } ?: LAN_IP
    }
}

enum class BackupDestination(val storageLocation: String) {
    DEVICE("TERMUX"),
    GOOGLE_DRIVE("GOOGLE_DRIVE")
}

enum class ServerStatus { STOPPED, RUNNING, STARTING, STOPPING, CRASHED, UNKNOWN }
enum class BackupScheduleType(val label: String, val intervalSeconds: Long) {
    OFF("Off", 0L),
    HOURS_6("Every 6 hours", 21_600L),
    HOURS_12("Every 12 hours", 43_200L),
    HOURS_24("Every 24 hours", 86_400L),
    WEEKLY("Every week", 604_800L)
}
enum class SyncMode { TRANSFER, SHARED, PRIMARY }
