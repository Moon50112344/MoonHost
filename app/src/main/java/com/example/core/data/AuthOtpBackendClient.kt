package com.example.core.data

import com.example.BuildConfig
import com.example.core.common.MoonHostError
import com.example.core.common.MoonHostErrorCode
import com.example.core.common.Validators
import com.example.core.security.SecureUrlValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class OtpChallenge(
    val challengeId: String,
    val email: String,
    val purpose: OtpPurpose,
    val expiresAtMs: Long,
    val resendAvailableAtMs: Long,
    val remainingAttempts: Int = MAX_ATTEMPTS
) {
    companion object {
        const val EXPIRY_MS = 5L * 60L * 1000L          // 5 minutes
        const val RESEND_COOLDOWN_MS = 60L * 1000L      // 60 seconds
        const val MAX_ATTEMPTS = 5
    }
}

enum class OtpPurpose { REGISTER, LOGIN, LINK_ACCOUNT }

data class OtpVerifyOutcome(
    val customToken: String,
    val linkedExistingAccount: Boolean = false
)

sealed interface AuthBackendResult<out T> {
    data class Success<T>(val data: T) : AuthBackendResult<T>
    data class Error(val error: MoonHostError) : AuthBackendResult<Nothing>
}

/**
 * Pure client-side OTP challenge tracker synced with server timestamps.
 * Never generates, stores, logs, or validates OTP secrets locally — authoritative
 * verification happens exclusively on the deployed HTTPS backend.
 */
object OtpRules {
    fun remainingExpirySeconds(challenge: OtpChallenge, nowMs: Long): Long =
        ((challenge.expiresAtMs - nowMs).coerceAtLeast(0L)) / 1000L

    fun remainingResendCooldownSeconds(challenge: OtpChallenge, nowMs: Long): Long =
        ((challenge.resendAvailableAtMs - nowMs).coerceAtLeast(0L)) / 1000L

    fun isExpired(challenge: OtpChallenge, nowMs: Long): Boolean = nowMs >= challenge.expiresAtMs

    fun canResend(challenge: OtpChallenge, nowMs: Long): Boolean = nowMs >= challenge.resendAvailableAtMs

    fun isLockedOut(challenge: OtpChallenge): Boolean = challenge.remainingAttempts <= 0
}

/**
 * Real HTTPS client for the MoonHost Cloud Functions Auth/OTP backend.
 * When OTP_BACKEND_URL is not configured in Secrets, every call fails honestly with
 * OTP_BACKEND_NOT_CONFIGURED — zero fake OTPs, zero hardcoded codes, zero client-side bypass.
 */
class AuthOtpBackendClient(
    private val baseUrl: String = BuildConfig.OTP_BACKEND_URL.trim().trimEnd('/')
) {
    private val client by lazy { SecureUrlValidator.createHardenedPublicClient("MoonHost-Auth/1.0.0") }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    val isConfigured: Boolean
        get() = baseUrl.startsWith("https://") && baseUrl.length > 10

    suspend fun register(email: String, password: String): AuthBackendResult<OtpChallenge> {
        val normalized = Validators.normalizeGmail(email)
        if (!Validators.isValidGmail(normalized)) {
            return AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.UNSUPPORTED_EMAIL_DOMAIN))
        }
        if (!Validators.isValidPassword(password)) {
            return AuthBackendResult.Error(
                MoonHostError.fromCode(
                    MoonHostErrorCode.INVALID_CREDENTIALS,
                    "Password must be 8–128 characters and include both letters and numbers."
                )
            )
        }
        if (!isConfigured) {
            return AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.OTP_BACKEND_NOT_CONFIGURED))
        }
        val body = JSONObject().apply {
            put("email", normalized)
            put("password", password)
        }
        return postChallenge("/auth/register", body, normalized, OtpPurpose.REGISTER)
    }

    suspend fun login(email: String, password: String): AuthBackendResult<OtpChallenge> {
        val normalized = Validators.normalizeGmail(email)
        if (!Validators.isValidGmail(normalized)) {
            return AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.UNSUPPORTED_EMAIL_DOMAIN))
        }
        if (password.isBlank()) {
            return AuthBackendResult.Error(
                MoonHostError.fromCode(MoonHostErrorCode.INVALID_CREDENTIALS, "Enter your password.")
            )
        }
        if (!isConfigured) {
            return AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.OTP_BACKEND_NOT_CONFIGURED))
        }
        val body = JSONObject().apply {
            put("email", normalized)
            put("password", password)
        }
        return postChallenge("/auth/login", body, normalized, OtpPurpose.LOGIN)
    }

    suspend fun verifyOtp(challenge: OtpChallenge, code: String): AuthBackendResult<OtpVerifyOutcome> {
        val trimmed = code.trim()
        if (!Validators.isValidOtp(trimmed)) {
            return AuthBackendResult.Error(
                MoonHostError.fromCode(MoonHostErrorCode.OTP_INVALID, "Enter all 6 numeric digits.")
            )
        }
        if (OtpRules.isExpired(challenge, System.currentTimeMillis())) {
            return AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.OTP_EXPIRED))
        }
        if (OtpRules.isLockedOut(challenge)) {
            return AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.OTP_LOCKED_OUT))
        }
        if (!isConfigured) {
            return AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.OTP_BACKEND_NOT_CONFIGURED))
        }
        return withContext(Dispatchers.IO) {
            try {
                val url = SecureUrlValidator.validateHttpsUrl("$baseUrl/auth/otp/verify")
                val payload = JSONObject().apply {
                    put("challengeId", challenge.challengeId)
                    put("otp", trimmed)
                    put("purpose", challenge.purpose.name)
                }
                val req = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    val json = runCatching { JSONObject(text) }.getOrNull()
                    if (!resp.isSuccessful) {
                        return@withContext AuthBackendResult.Error(mapHttpError(resp.code, json))
                    }
                    val customToken = json?.optString("customToken").orEmpty()
                    if (customToken.isBlank()) {
                        return@withContext AuthBackendResult.Error(
                            MoonHostError.fromCode(MoonHostErrorCode.UNKNOWN_ERROR, "Backend did not return a verified session token.")
                        )
                    }
                    AuthBackendResult.Success(
                        OtpVerifyOutcome(
                            customToken = customToken,
                            linkedExistingAccount = json?.optBoolean("linkedExistingAccount", false) ?: false
                        )
                    )
                }
            } catch (_: Exception) {
                AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.NETWORK_ERROR))
            }
        }
    }

    suspend fun resendOtp(challenge: OtpChallenge): AuthBackendResult<OtpChallenge> {
        if (!OtpRules.canResend(challenge, System.currentTimeMillis())) {
            return AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.OTP_RATE_LIMITED))
        }
        if (!isConfigured) {
            return AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.OTP_BACKEND_NOT_CONFIGURED))
        }
        val body = JSONObject().apply {
            put("challengeId", challenge.challengeId)
            put("email", challenge.email)
            put("purpose", challenge.purpose.name)
        }
        return postChallenge("/auth/otp/resend", body, challenge.email, challenge.purpose)
    }

    suspend fun forgotPassword(email: String): AuthBackendResult<Unit> {
        val normalized = Validators.normalizeGmail(email)
        if (!Validators.isValidGmail(normalized)) {
            return AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.UNSUPPORTED_EMAIL_DOMAIN))
        }
        if (!isConfigured) {
            return AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.OTP_BACKEND_NOT_CONFIGURED))
        }
        return withContext(Dispatchers.IO) {
            try {
                val url = SecureUrlValidator.validateHttpsUrl("$baseUrl/auth/password/forgot")
                val req = Request.Builder()
                    .url(url)
                    .post(JSONObject().put("email", normalized).toString().toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) AuthBackendResult.Success(Unit)
                    else {
                        val json = runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrNull()
                        AuthBackendResult.Error(mapHttpError(resp.code, json))
                    }
                }
            } catch (_: Exception) {
                AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.NETWORK_ERROR))
            }
        }
    }

    private suspend fun postChallenge(
        path: String,
        body: JSONObject,
        email: String,
        purpose: OtpPurpose
    ): AuthBackendResult<OtpChallenge> = withContext(Dispatchers.IO) {
        try {
            val url = SecureUrlValidator.validateHttpsUrl("$baseUrl$path")
            val req = Request.Builder()
                .url(url)
                .post(body.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(text) }.getOrNull()
                if (!resp.isSuccessful) {
                    return@withContext AuthBackendResult.Error(mapHttpError(resp.code, json))
                }
                val now = System.currentTimeMillis()
                val challengeId = json?.optString("challengeId").orEmpty()
                if (challengeId.isBlank()) {
                    return@withContext AuthBackendResult.Error(
                        MoonHostError.fromCode(MoonHostErrorCode.UNKNOWN_ERROR, "Invalid challenge response from auth server.")
                    )
                }
                AuthBackendResult.Success(
                    OtpChallenge(
                        challengeId = challengeId,
                        email = email,
                        purpose = purpose,
                        expiresAtMs = json?.optLong("expiresAtMs", now + OtpChallenge.EXPIRY_MS) ?: (now + OtpChallenge.EXPIRY_MS),
                        resendAvailableAtMs = json?.optLong("resendAvailableAtMs", now + OtpChallenge.RESEND_COOLDOWN_MS)
                            ?: (now + OtpChallenge.RESEND_COOLDOWN_MS),
                        remainingAttempts = json?.optInt("remainingAttempts", OtpChallenge.MAX_ATTEMPTS) ?: OtpChallenge.MAX_ATTEMPTS
                    )
                )
            }
        } catch (_: Exception) {
            AuthBackendResult.Error(MoonHostError.fromCode(MoonHostErrorCode.NETWORK_ERROR))
        }
    }

    private fun mapHttpError(statusCode: Int, json: JSONObject?): MoonHostError {
        val codeStr = json?.optString("errorCode").orEmpty()
        val msg = json?.optString("message").orEmpty().ifBlank { null }
        val errorCode = when (codeStr) {
            "OTP_INVALID" -> MoonHostErrorCode.OTP_INVALID
            "OTP_EXPIRED" -> MoonHostErrorCode.OTP_EXPIRED
            "OTP_LOCKED_OUT" -> MoonHostErrorCode.OTP_LOCKED_OUT
            "OTP_RATE_LIMITED" -> MoonHostErrorCode.OTP_RATE_LIMITED
            "ACCOUNT_LINK_REQUIRED" -> MoonHostErrorCode.ACCOUNT_LINK_REQUIRED
            "INVALID_CREDENTIALS" -> MoonHostErrorCode.INVALID_CREDENTIALS
            "UNSUPPORTED_EMAIL_DOMAIN" -> MoonHostErrorCode.UNSUPPORTED_EMAIL_DOMAIN
            else -> when (statusCode) {
                401, 403 -> MoonHostErrorCode.INVALID_CREDENTIALS
                409 -> MoonHostErrorCode.ACCOUNT_LINK_REQUIRED
                429 -> MoonHostErrorCode.OTP_RATE_LIMITED
                else -> MoonHostErrorCode.NETWORK_ERROR
            }
        }
        return MoonHostError.fromCode(errorCode, msg)
    }
}
