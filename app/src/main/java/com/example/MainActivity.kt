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
                    if (!localPrefs.introSeen && user == null) {
                        IntroScreen(
                            languageCode = localPrefs.languageCode,
                            onLanguageSelected = { code -> scope.launch { prefsStore.setLanguageCode(code) } },
                            onGetStarted = { scope.launch { prefsStore.setIntroSeen(true) } }
                        )
                    } else if (user == null) {
                        val otpClient = remember { com.example.core.data.AuthOtpBackendClient() }
                        var unauthOtpState by remember { mutableStateOf<com.example.core.data.OtpChallenge?>(null) }
                        var unauthBanner by remember { mutableStateOf<String?>(null) }

                        AuthScreen(
                            languageCode = localPrefs.languageCode,
                            isLoading = authLoading,
                            isOtpBackendConfigured = otpClient.isConfigured,
                            otpChallenge = unauthOtpState,
                            error = authError,
                            statusBanner = unauthBanner,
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
                                        authError = MoonHostError.fromCode(MoonHostErrorCode.INVALID_CREDENTIALS, msg)
                                    },
                                    onAuthCancelled = { authLoading = false }
                                )
                            },
                            onEmailLogin = { email, pass ->
                                scope.launch {
                                    authLoading = true
                                    authError = null
                                    when (val r = otpClient.login(email, pass)) {
                                        is com.example.core.data.AuthBackendResult.Success -> unauthOtpState = r.data
                                        is com.example.core.data.AuthBackendResult.Error -> authError = r.error
                                    }
                                    authLoading = false
                                }
                            },
                            onEmailRegister = { email, pass, confirm ->
                                if (pass != confirm) {
                                    authError = MoonHostError.fromCode(MoonHostErrorCode.INVALID_CREDENTIALS, "Passwords do not match.")
                                } else {
                                    scope.launch {
                                        authLoading = true
                                        authError = null
                                        when (val r = otpClient.register(email, pass)) {
                                            is com.example.core.data.AuthBackendResult.Success -> unauthOtpState = r.data
                                            is com.example.core.data.AuthBackendResult.Error -> authError = r.error
                                        }
                                        authLoading = false
                                    }
                                }
                            },
                            onForgotPassword = { email ->
                                scope.launch {
                                    authLoading = true
                                    authError = null
                                    when (val r = otpClient.forgotPassword(email)) {
                                        is com.example.core.data.AuthBackendResult.Success -> unauthBanner = "If an account exists for $email, a reset email has been sent."
                                        is com.example.core.data.AuthBackendResult.Error -> authError = r.error
                                    }
                                    authLoading = false
                                }
                            },
                            onVerifyOtp = { code ->
                                val challenge = unauthOtpState ?: return@AuthScreen
                                scope.launch {
                                    authLoading = true
                                    authError = null
                                    when (val r = otpClient.verifyOtp(challenge, code)) {
                                        is com.example.core.data.AuthBackendResult.Success -> {
                                            val signIn = AuthManager.signInWithVerifiedCustomToken(r.data.customToken)
                                            if (signIn.isSuccess) {
                                                unauthOtpState = null
                                                currentUser = signIn.getOrNull()
                                            } else {
                                                authError = MoonHostError.fromCode(MoonHostErrorCode.UNKNOWN_ERROR, signIn.exceptionOrNull()?.message)
                                            }
                                        }
                                        is com.example.core.data.AuthBackendResult.Error -> {
                                            if (r.error.code == MoonHostErrorCode.OTP_INVALID) {
                                                unauthOtpState = challenge.copy(remainingAttempts = (challenge.remainingAttempts - 1).coerceAtLeast(0))
                                            }
                                            authError = r.error
                                        }
                                    }
                                    authLoading = false
                                }
                            },
                            onResendOtp = {
                                val challenge = unauthOtpState ?: return@AuthScreen
                                scope.launch {
                                    authLoading = true
                                    when (val r = otpClient.resendOtp(challenge)) {
                                        is com.example.core.data.AuthBackendResult.Success -> {
                                            unauthOtpState = r.data
                                            unauthBanner = "New code sent to ${challenge.email}."
                                        }
                                        is com.example.core.data.AuthBackendResult.Error -> authError = r.error
                                    }
                                    authLoading = false
                                }
                            },
                            onCancelOtp = { unauthOtpState = null },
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
}
