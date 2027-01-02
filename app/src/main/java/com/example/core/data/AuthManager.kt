package com.example.core.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.core.common.Validators
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Handles real Firebase Google Sign-In via Jetpack Credential Manager (one option per request),
 * enforces verified @gmail.com domain, supports custom token sign-in after server-side OTP
 * verification, and tears down cleanly inside NonCancellable.
 */
object AuthManager {

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: (FirebaseUser) -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        val existing = Firebase.auth.currentUser
        if (existing != null) {
            if (isAllowedGmailUser(existing)) {
                onAuthSuccess(existing)
                return
            } else {
                Firebase.auth.signOut()
            }
        }
        val activity = context.findActivity() ?: run {
            onUnauthenticated()
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onUnauthenticated()
            return
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    val user = result.user
                    if (user != null && isAllowedGmailUser(user)) {
                        onAuthSuccess(user)
                    } else {
                        Firebase.auth.signOut()
                        onUnauthenticated()
                    }
                } else {
                    onUnauthenticated()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: (FirebaseUser) -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: () -> Unit
    ) {
        val activity = context.findActivity() ?: run {
            onAuthError("Unable to launch Google Sign-In without an Activity context.")
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
            return
        }
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    val user = result.user
                    if (user == null) {
                        onAuthError("Sign-in succeeded without a user session.")
                        return@launch
                    }
                    if (!isAllowedGmailUser(user)) {
                        withContext(NonCancellable) {
                            runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                            Firebase.auth.signOut()
                        }
                        onAuthError("Only verified @gmail.com Google accounts are accepted by MoonHost.")
                        return@launch
                    }
                    onAuthSuccess(user)
                } else {
                    onAuthError("Unexpected credential type received.")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In failed", e)
                onAuthError(e.localizedMessage ?: "Google Sign-In failed.")
            }
        }
    }

    suspend fun signInWithVerifiedCustomToken(customToken: String): Result<FirebaseUser> {
        return try {
            val result = Firebase.auth.signInWithCustomToken(customToken).await()
            val user = result.user ?: return Result.failure(IllegalStateException("Missing user session"))
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    Firebase.auth.signOut()
                    onComplete()
                }
            }
        }
    }

    fun isGoogleProvider(user: FirebaseUser?): Boolean {
        return user?.providerData?.any { it.providerId == "google.com" } == true
    }

    fun hasPasswordProvider(user: FirebaseUser?): Boolean {
        return user?.providerData?.any { it.providerId == "password" } == true
    }

    fun isVerifiedUser(user: FirebaseUser?): Boolean {
        if (user == null) return false
        return isGoogleProvider(user) || user.isEmailVerified
    }

    suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser> {
        val clean = email.trim()
        if (!Validators.isValidGmail(clean)) {
            return Result.failure(IllegalArgumentException("ONLY_GMAIL"))
        }
        if (password.isBlank()) {
            return Result.failure(IllegalArgumentException("EMPTY_PASSWORD"))
        }
        return try {
            val result = Firebase.auth.signInWithEmailAndPassword(clean, password).await()
            val user = result.user ?: return Result.failure(IllegalStateException("Missing user session"))
            if (!user.isEmailVerified) {
                runCatching { user.sendEmailVerification().await() }
            }
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            Result.failure(e)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun registerWithEmail(email: String, password: String): Result<FirebaseUser> {
        val clean = email.trim()
        if (!Validators.isValidGmail(clean)) {
            return Result.failure(IllegalArgumentException("ONLY_GMAIL"))
        }
        if (!Validators.isValidPassword(password)) {
            return Result.failure(IllegalArgumentException("WEAK_PASSWORD"))
        }
        return try {
            val result = Firebase.auth.createUserWithEmailAndPassword(clean, password).await()
            val user = result.user ?: return Result.failure(IllegalStateException("Missing user session"))
            user.sendEmailVerification().await()
            Result.success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendVerificationEmail(user: FirebaseUser): Result<Unit> {
        return try {
            user.sendEmailVerification().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reloadAndCheckVerified(user: FirebaseUser): Result<FirebaseUser> {
        return try {
            user.reload().await()
            val refreshed = Firebase.auth.currentUser
                ?: return Result.failure(IllegalStateException("Session expired"))
            if (refreshed.isEmailVerified) {
                // Force ID token refresh so Firestore security rules immediately see email_verified=true
                runCatching { refreshed.getIdToken(true).await() }
            }
            Result.success(refreshed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    object PasswordResetCooldown {
        const val COOLDOWN_MS: Long = 60_000L

        @Volatile
        private var lastSentAtMs: Long = 0L

        fun remainingSeconds(nowMs: Long = System.currentTimeMillis()): Long {
            val last = lastSentAtMs
            if (last <= 0L) return 0L
            val elapsed = nowMs - last
            if (elapsed >= COOLDOWN_MS || elapsed < 0L) return 0L
            return ((COOLDOWN_MS - elapsed) + 999L) / 1000L
        }

        fun markSent(nowMs: Long = System.currentTimeMillis()) {
            lastSentAtMs = nowMs
        }

        fun resetForTest() {
            lastSentAtMs = 0L
        }
    }

    suspend fun sendPasswordReset(email: String, nowMs: Long = System.currentTimeMillis()): Result<Unit> {
        val clean = email.trim()
        if (!Validators.isValidGmail(clean)) {
            return Result.failure(IllegalArgumentException("ONLY_GMAIL"))
        }
        val remaining = PasswordResetCooldown.remainingSeconds(nowMs)
        if (remaining > 0L) {
            return Result.failure(IllegalStateException("RESET_COOLDOWN:$remaining"))
        }
        return try {
            Firebase.auth.sendPasswordResetEmail(clean).await()
            PasswordResetCooldown.markSent(nowMs)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Changes password for email/password accounts, or links a new email/password credential
     * if the user originally signed in with Google only.
     */
    suspend fun changeOrLinkPassword(user: FirebaseUser, newPassword: String): Result<Unit> {
        if (!Validators.isValidPassword(newPassword)) {
            return Result.failure(IllegalArgumentException("WEAK_PASSWORD"))
        }
        return try {
            if (hasPasswordProvider(user)) {
                user.updatePassword(newPassword).await()
            } else {
                val mail = user.email ?: return Result.failure(IllegalStateException("Missing email"))
                val credential = EmailAuthProvider.getCredential(mail, newPassword)
                user.linkWithCredential(credential).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Sends a Firebase confirmation link to update the account email (works for both Email & Google users).
     */
    suspend fun changeLinkedEmail(user: FirebaseUser, newEmail: String): Result<Unit> {
        val clean = newEmail.trim()
        if (!Validators.isValidGmail(clean)) {
            return Result.failure(IllegalArgumentException("ONLY_GMAIL"))
        }
        if (clean.equals(user.email, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("SAME_EMAIL"))
        }
        return try {
            user.verifyBeforeUpdateEmail(clean).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCurrentAccount(user: FirebaseUser): Result<Unit> {
        return try {
            user.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun isAllowedGmailUser(user: FirebaseUser): Boolean {
        val email = user.email ?: return false
        return Validators.isValidGmail(email)
    }
}
