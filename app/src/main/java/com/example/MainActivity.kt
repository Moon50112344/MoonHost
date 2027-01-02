package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.common.LocalAppLanguage
import com.example.core.common.LocalizationManager
import com.example.core.common.MoonHostError
import com.example.core.common.MoonHostErrorCode
import com.example.core.data.AuthManager
import com.example.core.data.LocalPreferencesStore
import com.example.ui.components.MoonHostLogo
import com.example.ui.components.SkyBackdrop
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.IntroScreen
import com.example.ui.screens.MainScaffold
import com.example.ui.screens.NewDeviceSyncScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.theme.MoonHostTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.MoonHostViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val credentialManager = remember { CredentialManager.create(context) }
            val prefsStore = remember { LocalPreferencesStore(context.applicationContext) }
            val localPrefs by prefsStore.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = com.example.core.data.LocalAppPreferences()
            )

            var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
            var authError by remember { mutableStateOf<MoonHostError?>(null) }
            var authLoading by remember { mutableStateOf(false) }

            // Request POST_NOTIFICATIONS cleanly on Android 13+
            val notifLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { /* Gracefully continue whether granted or denied */ }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            // Default theme matches luminous Sky-Lunar Light mockup while preserving Light / Dark / System
            val themeMode = enumValues<ThemeMode>().firstOrNull { it.name == localPrefs.themeMode } ?: ThemeMode.LIGHT
            val layoutDir = LocalizationManager.layoutDirectionFor(localPrefs.languageCode)

            CompositionLocalProvider(
                LocalLayoutDirection provides layoutDir,
                LocalAppLanguage provides localPrefs.languageCode
            ) {
                MoonHostTheme(themeMode = themeMode) {
                    val user = currentUser
                    val isVerified = AuthManager.isVerifiedUser(user)
                    val l = { key: String -> LocalizationManager.string(localPrefs.languageCode, key) }

                    if (!localPrefs.introSeen && user == null) {
                        IntroScreen(
                            languageCode = localPrefs.languageCode,
                            onLanguageSelected = { code -> scope.launch { prefsStore.setLanguageCode(code) } },
                            onGetStarted = { scope.launch { prefsStore.setIntroSeen(true) } }
                        )
                    } else if (user == null || !isVerified) {
                        var authBanner by remember { mutableStateOf<String?>(null) }

                        AuthScreen(
                            languageCode = localPrefs.languageCode,
                            isLoading = authLoading,
                            pendingVerificationEmail = if (user != null && !isVerified) user.email else null,
                            error = authError,
                            statusBanner = authBanner,
                            rememberedEmail = localPrefs.rememberedEmail,
                            initialRememberMe = localPrefs.rememberMe,
                            onRememberMeChanged = { enabled, mail ->
                                scope.launch { prefsStore.setRememberMe(enabled, mail) }
                            },
                            onLanguageSelected = { code ->
                                scope.launch { prefsStore.setLanguageCode(code) }
                            },
                            onBackFromWelcome = {
                                scope.launch { prefsStore.setIntroSeen(false) }
                            },
                            onGoogleSignIn = {
                                authError = null
                                authBanner = null
                                authLoading = true
                                AuthManager.onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onAuthSuccess = { u ->
                                        authLoading = false
                                        currentUser = u
                                    },
                                    onAuthError = { msg ->
                                        authLoading = false
                                        authError = MoonHostError.fromCode(MoonHostErrorCode.AUTH_ERROR, msg)
                                    },
                                    onAuthCancelled = { authLoading = false }
                                )
                            },
                            onEmailLogin = { email, pass ->
                                scope.launch {
                                    authLoading = true
                                    authError = null
                                    authBanner = null
                                    val res = AuthManager.signInWithEmail(email, pass)
                                    if (res.isSuccess) {
                                        val signedIn = res.getOrNull()
                                        currentUser = signedIn
                                        if (signedIn != null && !signedIn.isEmailVerified) {
                                            authBanner = l("verify_link_resent_banner")
                                        }
                                    } else {
                                        val ex = res.exceptionOrNull()
                                        authError = mapAuthError(ex, l)
                                    }
                                    authLoading = false
                                }
                            },
                            onEmailRegister = { email, pass, confirm ->
                                if (pass != confirm) {
                                    authError = MoonHostError.fromCode(MoonHostErrorCode.AUTH_ERROR, l("auth_err_password_mismatch"))
                                } else {
                                    scope.launch {
                                        authLoading = true
                                        authError = null
                                        authBanner = null
                                        val res = AuthManager.registerWithEmail(email, pass)
                                        if (res.isSuccess) {
                                            currentUser = res.getOrNull()
                                            authBanner = l("verify_link_resent_banner")
                                        } else {
                                            authError = mapAuthError(res.exceptionOrNull(), l)
                                        }
                                        authLoading = false
                                    }
                                }
                            },
                            onForgotPassword = { email ->
                                scope.launch {
                                    authLoading = true
                                    authError = null
                                    authBanner = null
                                    val res = AuthManager.sendPasswordReset(email)
                                    if (res.isSuccess) {
                                        authBanner = l("reset_link_sent_banner")
                                    } else {
                                        authError = mapAuthError(res.exceptionOrNull(), l)
                                    }
                                    authLoading = false
                                }
                            },
                            onCheckEmailVerified = {
                                val pending = currentUser ?: return@AuthScreen
                                scope.launch {
                                    authLoading = true
                                    authError = null
                                    authBanner = null
                                    val res = AuthManager.reloadAndCheckVerified(pending)
                                    if (res.isSuccess) {
                                        val refreshed = res.getOrNull()
                                        currentUser = refreshed
                                        if (refreshed?.isEmailVerified != true) {
                                            authError = MoonHostError.fromCode(
                                                MoonHostErrorCode.AUTH_ERROR,
                                                l("verify_link_not_yet_verified")
                                            )
                                        }
                                    } else {
                                        authError = mapAuthError(res.exceptionOrNull(), l)
                                    }
                                    authLoading = false
                                }
                            },
                            onResendVerificationLink = {
                                val pending = currentUser ?: return@AuthScreen
                                scope.launch {
                                    authLoading = true
                                    authError = null
                                    val res = AuthManager.sendVerificationEmail(pending)
                                    if (res.isSuccess) {
                                        authBanner = l("verify_link_resent_banner")
                                    } else {
                                        authError = mapAuthError(res.exceptionOrNull(), l)
                                    }
                                    authLoading = false
                                }
                            },
                            onCancelVerification = {
                                authError = null
                                authBanner = null
                                AuthManager.signOut(credentialManager, scope) {
                                    currentUser = null
                                }
                            },
                            onDismissError = { authError = null }
                        )
                    } else {
                        // Strict UID-scoped ViewModel prevents cross-account state leakage
                        key(user.uid) {
                            val vm: MoonHostViewModel = viewModel(factory = MoonHostViewModel.factory(context))
                            val state by vm.uiState.collectAsStateWithLifecycle()

                            LaunchedEffect(user.uid) {
                                vm.startFirestoreSync()
                            }

                            when {
                                !state.profileLoaded && state.localPrefs.lastSyncedUid != user.uid -> {
                                    SkyBackdrop(showMountains = true) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(16.dp)
                                            ) {
                                                MoonHostLogo(size = 76.dp)
                                                CircularProgressIndicator()
                                            }
                                        }
                                    }
                                }
                                state.profile != null && !state.profile!!.onboardingCompleted -> {
                                    OnboardingScreen(
                                        draft = state.onboardingDraft,
                                        error = state.error,
                                        pendingHostKeyPrompt = state.pendingHostKeyPrompt,
                                        localAvatarUri = state.localPrefs.localAvatarUri,
                                        onAvatarPicked = vm::setLocalAvatarUri,
                                        onUpdateDraft = vm::updateOnboardingDraft,
                                        onLanguageSelected = vm::setLanguage,
                                        onThemeSelected = vm::setThemeMode,
                                        onComplete = vm::completeOnboardingProfileAndConnect,
                                        onApproveHostKey = vm::approvePendingHostKey,
                                        onRejectHostKey = vm::rejectPendingHostKey,
                                        onDismissError = vm::dismissError
                                    )
                                }
                                state.profile == null && state.profileLoaded && state.localPrefs.lastSyncedUid != user.uid -> {
                                    OnboardingScreen(
                                        draft = state.onboardingDraft,
                                        error = state.error,
                                        pendingHostKeyPrompt = state.pendingHostKeyPrompt,
                                        localAvatarUri = state.localPrefs.localAvatarUri,
                                        onAvatarPicked = vm::setLocalAvatarUri,
                                        onUpdateDraft = vm::updateOnboardingDraft,
                                        onLanguageSelected = vm::setLanguage,
                                        onThemeSelected = vm::setThemeMode,
                                        onComplete = vm::completeOnboardingProfileAndConnect,
                                        onApproveHostKey = vm::approvePendingHostKey,
                                        onRejectHostKey = vm::rejectPendingHostKey,
                                        onDismissError = vm::dismissError
                                    )
                                }
                                state.needsNewDeviceSyncPrompt -> {
                                    NewDeviceSyncScreen(
                                        deviceCount = state.devices.size,
                                        onSelectMode = vm::chooseNewDeviceSyncMode
                                    )
                                }
                                else -> {
                                    MainScaffold(
                                        state = state,
                                        viewModel = vm,
                                        userEmail = user.email,
                                        hasPasswordProvider = AuthManager.hasPasswordProvider(user),
                                        onChangePassword = { newPass, onDone ->
                                            scope.launch {
                                                val res = AuthManager.changeOrLinkPassword(user, newPass)
                                                if (res.isSuccess) {
                                                    vm.showBanner(l("account_password_updated"))
                                                    onDone(true, null)
                                                } else {
                                                    onDone(false, mapAuthError(res.exceptionOrNull(), l).description)
                                                }
                                            }
                                        },
                                        onChangeLinkedEmail = { newEmail, onDone ->
                                            scope.launch {
                                                val res = AuthManager.changeLinkedEmail(user, newEmail)
                                                if (res.isSuccess) {
                                                    vm.showBanner(l("account_email_link_sent"))
                                                    onDone(true, null)
                                                } else {
                                                    onDone(false, mapAuthError(res.exceptionOrNull(), l).description)
                                                }
                                            }
                                        },
                                        onDeleteAccount = { onDone ->
                                            scope.launch {
                                                val lastSignIn = user.metadata?.lastSignInTimestamp ?: 0L
                                                if (System.currentTimeMillis() - lastSignIn > 270_000L) {
                                                    onDone(false, l("auth_err_recent_login"))
                                                    return@launch
                                                }
                                                val cloudRes = vm.purgeCloudDataForAccountDeletion()
                                                if (cloudRes.isFailure) {
                                                    val msg = cloudRes.exceptionOrNull()?.localizedMessage ?: l("auth_err_generic")
                                                    onDone(false, msg)
                                                    return@launch
                                                }
                                                val delRes = AuthManager.deleteCurrentAccount(user)
                                                if (delRes.isSuccess) {
                                                    prefsStore.setLastSyncedUid("")
                                                    AuthManager.signOut(credentialManager, scope) {
                                                        currentUser = null
                                                    }
                                                    onDone(true, null)
                                                } else {
                                                    onDone(false, mapAuthError(delRes.exceptionOrNull(), l).description)
                                                }
                                            }
                                        },
                                        onSignOut = {
                                            vm.disconnectSsh()
                                            AuthManager.signOut(credentialManager, scope) {
                                                currentUser = null
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun mapAuthError(ex: Throwable?, l: (String) -> String): MoonHostError {
        val rawMsg = ex?.localizedMessage.orEmpty()
        val isProviderDisabled = rawMsg.contains("operation is not allowed", ignoreCase = true) ||
            rawMsg.contains("operation-not-allowed", ignoreCase = true) ||
            (ex is com.google.firebase.auth.FirebaseAuthException &&
                ex.errorCode.equals("ERROR_OPERATION_NOT_ALLOWED", ignoreCase = true))
        return when {
            ex is IllegalArgumentException && ex.message == "ONLY_GMAIL" ->
                MoonHostError.fromCode(MoonHostErrorCode.UNSUPPORTED_EMAIL_DOMAIN, l("auth_err_only_gmail"))
            ex is IllegalArgumentException && ex.message == "WEAK_PASSWORD" ->
                MoonHostError.fromCode(MoonHostErrorCode.AUTH_ERROR, l("auth_err_weak_password"))
            ex is IllegalArgumentException && ex.message == "EMPTY_PASSWORD" ->
                MoonHostError.fromCode(MoonHostErrorCode.AUTH_ERROR, l("auth_err_empty_password"))
            ex is IllegalArgumentException && ex.message == "SAME_EMAIL" ->
                MoonHostError.fromCode(MoonHostErrorCode.AUTH_ERROR, l("auth_err_same_email"))
            ex is IllegalStateException && ex.message?.startsWith("RESET_COOLDOWN:") == true -> {
                val secs = ex.message?.substringAfter("RESET_COOLDOWN:")?.toLongOrNull() ?: 60L
                MoonHostError.fromCode(
                    MoonHostErrorCode.AUTH_ERROR,
                    l("auth_err_reset_cooldown").replace("%d", secs.toString())
                )
            }
            isProviderDisabled ->
                MoonHostError.fromCode(MoonHostErrorCode.EMAIL_PROVIDER_DISABLED, l("auth_err_email_provider_disabled"))
            ex is com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException ->
                MoonHostError.fromCode(MoonHostErrorCode.AUTH_ERROR, l("auth_err_recent_login"))
            ex is com.google.firebase.auth.FirebaseAuthUserCollisionException ->
                MoonHostError.fromCode(MoonHostErrorCode.ACCOUNT_LINK_REQUIRED, l("auth_err_email_exists"))
            else -> MoonHostError.fromCode(
                MoonHostErrorCode.AUTH_ERROR,
                ex?.localizedMessage ?: l("auth_err_generic")
            )
        }
    }
}
