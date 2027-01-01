package com.example.core.data

import android.content.Context
import com.example.R
import com.example.core.common.Validators
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class LeaseAcquisition(
    val fencingToken: Long,
    val expiresAtMs: Long,
    val ownerDeviceId: String,
    val operation: String
)

/**
 * Firestore repository strictly using the provisioned named database ID (R.string.firestore_database_id).
 * Never stores SSH passwords, private keys, OTP codes, or world files.
 */
class MoonHostRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be authenticated before accessing Firestore.")
        }
        return uid
    }

    fun observeProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> handleFlowError(error, OperationType.GET, path, uid) }
        )
    }

    fun observeDevices(): Flow<List<DeviceRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/devices"
        emitAll(
            db.collection("users").document(uid).collection("devices")
                .snapshots()
                .map { snap -> snap.toObjects(DeviceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleFlowError(error, OperationType.LIST, path, uid) }
        )
    }

    fun observeServers(): Flow<List<ServerMetadata>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/servers"
        emitAll(
            db.collection("users").document(uid).collection("servers")
                .snapshots()
                .map { snap -> snap.toObjects(ServerMetadata::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleFlowError(error, OperationType.LIST, path, uid) }
        )
    }

    fun observeBackups(): Flow<List<BackupMetadata>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/backups"
        emitAll(
            db.collection("users").document(uid).collection("backups")
                .snapshots()
                .map { snap -> snap.toObjects(BackupMetadata::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> handleFlowError(error, OperationType.LIST, path, uid) }
        )
    }

    suspend fun createOrUpdateProfile(
        displayName: String,
        languageCode: String,
        themeMode: String,
        onboardingCompleted: Boolean,
        termuxOnboardingCompleted: Boolean,
        authProvider: String = "google.com"
    ): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val safeName = displayName.trim().take(20).ifEmpty { "Explorer" }
            require(Validators.isValidDisplayName(safeName))
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "email" to auth.currentUser?.email,
                    "displayName" to safeName,
                    "languageCode" to languageCode,
                    "themeMode" to themeMode,
                    "onboardingCompleted" to onboardingCompleted,
                    "termuxOnboardingCompleted" to termuxOnboardingCompleted,
                    "notificationsEnabled" to true,
                    "backgroundMonitorEnabled" to false,
                    "autoBackupDefaultInterval" to "HOURS_24",
                    "authProvider" to authProvider,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "languageCode" to languageCode,
                        "themeMode" to themeMode,
                        "onboardingCompleted" to onboardingCompleted,
                        "termuxOnboardingCompleted" to termuxOnboardingCompleted,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfilePreferences(fields: Map<String, Any>): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val allowed = fields.filterKeys {
                it in setOf(
                    "displayName", "languageCode", "themeMode",
                    "onboardingCompleted", "termuxOnboardingCompleted",
                    "notificationsEnabled", "backgroundMonitorEnabled",
                    "autoBackupDefaultInterval"
                )
            } + ("updatedAt" to FieldValue.serverTimestamp())
            docRef.update(allowed).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun registerDevice(
        deviceId: String,
        deviceName: String,
        syncMode: String,
        hasLocalTermux: Boolean
    ): Result<Unit> {
        var path = "users/unknown/devices/$deviceId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("devices").document(deviceId)
            path = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "deviceName" to deviceName.take(80),
                    "appVersion" to "1.0.0",
                    "syncMode" to syncMode,
                    "hasLocalTermux" to hasLocalTermux,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "lastSeenAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "deviceName" to deviceName.take(80),
                        "syncMode" to syncMode,
                        "hasLocalTermux" to hasLocalTermux,
                        "lastSeenAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveServerMetadata(server: ServerMetadata): Result<String> {
        var path = "users/unknown/servers"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("servers")
            val docRef = if (server.id.isNotBlank()) col.document(server.id) else col.document()
            path = docRef.path
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "name" to server.name.take(40),
                    "directoryName" to server.directoryName.take(64),
                    "software" to server.software.take(32),
                    "minecraftVersion" to server.minecraftVersion.take(32),
                    "javaMajor" to server.javaMajor.coerceIn(8L, 30L),
                    "ramMb" to server.ramMb.coerceIn(256L, 65536L),
                    "diskQuotaAdvisoryMb" to server.diskQuotaAdvisoryMb.coerceIn(0L, 1048576L),
                    "cpuThreadsAdvisory" to server.cpuThreadsAdvisory.coerceIn(0L, 128L),
                    "serverPort" to server.serverPort.coerceIn(1024L, 65535L),
                    "networkMode" to ServerNetworkMode.fromKey(server.networkMode).storageKey,
                    "publicAddress" to server.publicAddress.trim().take(253),
                    "publicPort" to server.publicPort.coerceIn(1L, 65535L),
                    "externalRelayNote" to server.externalRelayNote.trim().take(160),
                    "ownerDeviceId" to server.ownerDeviceId.take(128),
                    "sshHostFingerprint" to server.sshHostFingerprint?.take(128),
                    "lastKnownStatus" to server.lastKnownStatus,
                    "onlinePlayers" to server.onlinePlayers.coerceAtLeast(0L),
                    "maxPlayers" to server.maxPlayers.coerceIn(1L, 100000L),
                    "lockFencingToken" to server.lockFencingToken.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updateMap = mutableMapOf<String, Any>(
                    "name" to server.name.take(40),
                    "software" to server.software.take(32),
                    "minecraftVersion" to server.minecraftVersion.take(32),
                    "ramMb" to server.ramMb.coerceIn(256L, 65536L),
                    "serverPort" to server.serverPort.coerceIn(1024L, 65535L),
                    "networkMode" to ServerNetworkMode.fromKey(server.networkMode).storageKey,
                    "publicAddress" to server.publicAddress.trim().take(253),
                    "publicPort" to server.publicPort.coerceIn(1L, 65535L),
                    "externalRelayNote" to server.externalRelayNote.trim().take(160),
                    "lastKnownStatus" to server.lastKnownStatus,
                    "onlinePlayers" to server.onlinePlayers.coerceAtLeast(0L),
                    "maxPlayers" to server.maxPlayers.coerceIn(1L, 100000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updateMap).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateServerStatus(
        serverId: String,
        status: String,
        onlinePlayers: Long = 0L,
        verifiedNow: Boolean = false
    ): Result<Unit> {
        var path = "users/unknown/servers/$serverId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("servers").document(serverId)
            path = docRef.path
            val map = mutableMapOf<String, Any>(
                "lastKnownStatus" to status,
                "onlinePlayers" to onlinePlayers.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (verifiedNow) map["lastVerifiedAt"] = FieldValue.serverTimestamp()
            docRef.update(map).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateServerNetworkConfig(
        serverId: String,
        networkMode: ServerNetworkMode,
        publicAddress: String,
        publicPort: Int,
        externalRelayNote: String = ""
    ): Result<Unit> {
        var path = "users/unknown/servers/$serverId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("servers").document(serverId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "networkMode" to networkMode.storageKey,
                    "publicAddress" to publicAddress.trim().take(253),
                    "publicPort" to publicPort.coerceIn(1, 65535).toLong(),
                    "externalRelayNote" to externalRelayNote.trim().take(160),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateServerSoftwareAndVersion(
        serverId: String,
        software: String,
        minecraftVersion: String,
        javaMajor: Long
    ): Result<Unit> {
        var path = "users/unknown/servers/$serverId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("servers").document(serverId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "software" to software.take(32),
                    "minecraftVersion" to minecraftVersion.take(32),
                    "javaMajor" to javaMajor.coerceIn(8L, 30L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Acquires a transactional distributed lease with a strictly monotonic fencing token.
     * Expires stale leases after 90 seconds so interrupted devices never deadlock servers.
     */
    suspend fun acquireServerLease(
        serverId: String,
        deviceId: String,
        operation: String,
        ttlMs: Long = 90_000L
    ): Result<LeaseAcquisition> {
        var path = "users/unknown/servers/$serverId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("servers").document(serverId)
            path = docRef.path
            val now = System.currentTimeMillis()
            val lease = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) throw IllegalStateException("Server document not found.")
                val currentOwner = snap.getString("lockOwnerDeviceId")
                val currentExpires = snap.getLong("lockExpiresAtMs") ?: 0L
                val currentToken = snap.getLong("lockFencingToken") ?: 0L

                val isLockedByOther = !currentOwner.isNullOrBlank() &&
                    currentOwner != deviceId &&
                    currentExpires > now
                if (isLockedByOther) {
                    throw IllegalStateException("DEVICE_LOCK_BUSY: Server locked by another device.")
                }
                val nextToken = currentToken + 1L
                val expiresAt = now + ttlMs
                tx.update(
                    docRef,
                    mapOf(
                        "lockOwnerDeviceId" to deviceId,
                        "lockOperation" to operation.take(40),
                        "lockFencingToken" to nextToken,
                        "lockHeartbeatAtMs" to now,
                        "lockExpiresAtMs" to expiresAt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                LeaseAcquisition(nextToken, expiresAt, deviceId, operation)
            }.await()
            Result.success(lease)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun renewServerLease(
        serverId: String,
        deviceId: String,
        fencingToken: Long,
        ttlMs: Long = 90_000L
    ): Result<Long> {
        var path = "users/unknown/servers/$serverId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("servers").document(serverId)
            path = docRef.path
            val now = System.currentTimeMillis()
            val nextExpiry = db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val owner = snap.getString("lockOwnerDeviceId")
                val token = snap.getLong("lockFencingToken") ?: 0L
                if (owner != deviceId || token != fencingToken) {
                    throw IllegalStateException("STALE_FENCING_TOKEN")
                }
                val expires = now + ttlMs
                tx.update(
                    docRef,
                    mapOf(
                        "lockHeartbeatAtMs" to now,
                        "lockExpiresAtMs" to expires,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                expires
            }.await()
            Result.success(nextExpiry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun releaseServerLease(serverId: String, deviceId: String, fencingToken: Long): Result<Unit> {
        var path = "users/unknown/servers/$serverId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("servers").document(serverId)
            path = docRef.path
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) return@runTransaction null
                val owner = snap.getString("lockOwnerDeviceId")
                val token = snap.getLong("lockFencingToken") ?: 0L
                if (owner == deviceId && token == fencingToken) {
                    tx.update(
                        docRef,
                        mapOf(
                            "lockOwnerDeviceId" to "",
                            "lockOperation" to "",
                            "lockExpiresAtMs" to 0L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveBackupMetadata(backup: BackupMetadata): Result<String> {
        var path = "users/unknown/backups"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("backups")
            val docRef = if (backup.id.isNotBlank()) col.document(backup.id) else col.document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "serverId" to backup.serverId,
                "archiveName" to backup.archiveName.take(128),
                "sizeBytes" to backup.sizeBytes.coerceAtLeast(0L),
                "sha256" to backup.sha256?.take(64),
                "scheduleType" to backup.scheduleType,
                "status" to backup.status,
                "pinned" to backup.pinned,
                "minecraftVersion" to backup.minecraftVersion?.take(32),
                "software" to backup.software?.take(32),
                "storageLocation" to if (backup.storageLocation == BackupDestination.GOOGLE_DRIVE.storageLocation) "GOOGLE_DRIVE" else "TERMUX",
                "driveFileRef" to backup.driveFileRef?.take(256),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBackupMetadata(backupId: String): Result<Unit> {
        var path = "users/unknown/backups/$backupId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("backups").document(backupId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteServerMetadata(serverId: String): Result<Unit> {
        var path = "users/unknown/servers/$serverId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("servers").document(serverId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAllUserData(): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)
            path = userDoc.path
            listOf("backups", "servers", "devices").forEach { sub ->
                val docs = userDoc.collection(sub).get().await().documents
                docs.chunked(400).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            userDoc.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }
}
