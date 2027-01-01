package com.example.core.ssh

import android.util.Base64
import com.example.core.data.LocalPreferencesStore
import com.example.core.data.PinnedHostKey
import com.jcraft.jsch.HostKey
import com.jcraft.jsch.HostKeyRepository
import com.jcraft.jsch.UserInfo
import kotlinx.coroutines.runBlocking
import java.security.MessageDigest

sealed interface HostKeyDecision {
    data object Trusted : HostKeyDecision
    data class UnknownFirstUse(
        val host: String,
        val port: Int,
        val keyType: String,
        val sha256Fingerprint: String,
        val rawKeyBase64: String
    ) : HostKeyDecision

    data class MismatchChanged(
        val host: String,
        val port: Int,
        val keyType: String,
        val expectedFingerprint: String,
        val actualFingerprint: String,
        val rawKeyBase64: String
    ) : HostKeyDecision
}

/**
 * Strict Trust-On-First-Use SSH HostKeyRepository backed by LocalPreferencesStore.
 * Never silently accepts unknown or changed host keys.
 */
class TermuxHostKeyRepository(
    private val prefsStore: LocalPreferencesStore,
    private val targetHost: String,
    private val targetPort: Int,
    private val onVerificationEvent: (HostKeyDecision) -> Unit
) : HostKeyRepository {

    override fun check(host: String, key: ByteArray): Int {
        val fp = computeSha256Fingerprint(key)
        val b64 = Base64.encodeToString(key, Base64.NO_WRAP)
        val pinned = runBlocking { prefsStore.getPinnedHostKey(targetHost, targetPort) }
        return when {
            pinned == null -> {
                onVerificationEvent(
                    HostKeyDecision.UnknownFirstUse(targetHost, targetPort, detectKeyType(key), fp, b64)
                )
                HostKeyRepository.NOT_INCLUDED
            }
            pinned.sha256Fingerprint == fp -> {
                onVerificationEvent(HostKeyDecision.Trusted)
                HostKeyRepository.OK
            }
            else -> {
                onVerificationEvent(
                    HostKeyDecision.MismatchChanged(
                        host = targetHost,
                        port = targetPort,
                        keyType = detectKeyType(key),
                        expectedFingerprint = pinned.sha256Fingerprint,
                        actualFingerprint = fp,
                        rawKeyBase64 = b64
                    )
                )
                HostKeyRepository.CHANGED
            }
        }
    }

    override fun add(hostkey: HostKey, ui: UserInfo?) {
        val fp = computeSha256Fingerprint(Base64.decode(hostkey.key, Base64.NO_WRAP))
        runBlocking {
            prefsStore.pinHostKey(
                PinnedHostKey(
                    hostPortKey = "$targetHost:$targetPort",
                    keyType = hostkey.type,
                    keyBase64 = hostkey.key,
                    sha256Fingerprint = fp,
                    trustedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    override fun remove(host: String, type: String?) {
        runBlocking { prefsStore.removePinnedHostKey(targetHost, targetPort) }
    }

    override fun remove(host: String, type: String?, key: ByteArray?) {
        runBlocking { prefsStore.removePinnedHostKey(targetHost, targetPort) }
    }

    override fun getKnownHostsRepositoryID(): String = "moonhost_keystore_hostkeys"

    override fun getHostKey(): Array<HostKey> = emptyArray()

    override fun getHostKey(host: String?, type: String?): Array<HostKey> = emptyArray()

    private fun computeSha256Fingerprint(keyBytes: ByteArray): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(keyBytes)
        return "SHA256:" + Base64.encodeToString(hash, Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun detectKeyType(keyBytes: ByteArray): String {
        val ascii = String(keyBytes.take(32).toByteArray(), Charsets.ISO_8859_1)
        return when {
            ascii.contains("ed25519") -> "ssh-ed25519"
            ascii.contains("ecdsa") -> "ecdsa-sha2"
            ascii.contains("ssh-rsa") -> "ssh-rsa"
            else -> "SSH"
        }
    }
}
