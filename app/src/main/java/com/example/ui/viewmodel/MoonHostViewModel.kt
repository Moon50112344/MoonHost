package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.common.ConsoleLevel
import com.example.core.common.ConsoleLogEntry
import com.example.core.common.ConsoleLogParser
import com.example.core.common.FreeNetworkCatalog
import com.example.core.common.MoonHostError
import com.example.core.common.MoonHostErrorCode
import com.example.core.common.ServerRuntimePhase
import com.example.core.common.Validators
import com.example.core.data.AuthBackendResult
import com.example.core.data.AuthManager
import com.example.core.data.AuthOtpBackendClient
import com.example.core.data.BackupDestination
import com.example.core.data.BackupMetadata
import com.example.core.data.BackupScheduleType
import com.example.core.data.DeviceRecord
import com.example.core.data.LocalAppPreferences
import com.example.core.data.LocalPreferencesStore
import com.example.core.data.MinecraftServerProperties
import com.example.core.data.MoonHostRepository
import com.example.core.data.OtpChallenge
import com.example.core.data.PinnedHostKey
import com.example.core.data.ServerMetadata
import com.example.core.data.ServerNetworkMode
import com.example.core.data.ServerPropertiesCodec
import com.example.core.data.SshAuthMethod
import com.example.core.data.SyncMode
import com.example.core.data.TermuxConnectionProfile
import com.example.core.data.UserProfile
import com.example.core.network.AddonResolveResult
import com.example.core.network.CustomDomainDnsHelper
import com.example.core.network.DnsCheckResult
import com.example.core.network.MinecraftSlpClient
import com.example.core.network.MinecraftSoftwareCatalog
import com.example.core.network.ModPluginResolver
import com.example.core.network.ModrinthSearchItem
import com.example.core.network.ModrinthSearchResult
import com.example.core.network.NetworkClassifier
import com.example.core.network.ResolvedAddonFile
import com.example.core.network.SlpResult
import com.example.core.network.SoftwareVersionOption
import com.example.core.security.SecureUrlValidator
import com.example.core.security.ZipAnalysisReport
import com.example.core.security.ZipSafety
import com.example.core.ssh.HardwareMetrics
import com.example.core.ssh.HostKeyDecision
import com.example.core.ssh.RemoteFileEntry
import com.example.core.ssh.SshResult
import com.example.core.ssh.TermuxPortCheckResult
import com.example.core.ssh.TermuxSshClient
import com.example.service.TransferForegroundService
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID

sealed interface SshConnectionStatus {
    data object Disconnected : SshConnectionStatus
    data object Connecting : SshConnectionStatus
    data class Connected(val latencyMs: Long, val host: String, val port: Int) : SshConnectionStatus
    data class Failed(val error: MoonHostError) : SshConnectionStatus
}

data class OnboardingDraft(
    val step: Int = 0,
    val languageCode: String = "en",
    val displayName: String = "",
    val themeMode: String = "LIGHT",
    val isLocalhost: Boolean = true,
    val host: String = "127.0.0.1",
    val port: String = "8022",
    val username: String = "",
    val authMethod: SshAuthMethod = SshAuthMethod.PASSWORD,
    val password: String = "",
    val privateKey: String = "",
    val passphrase: String = ""
)

data class PendingDriveExport(
    val server: ServerMetadata,
    val archiveName: String,
    val localFile: File,
    val sizeBytes: Long,
    val sha256: String?,
    val deleteServerAfterSave: Boolean = false
)

data class MoonHostUiState(
    val isLoading: Boolean = false,
    val localPrefs: LocalAppPreferences = LocalAppPreferences(),
    val profile: UserProfile? = null,
    val profileLoaded: Boolean = false,
    val devices: List<DeviceRecord> = emptyList(),
    val servers: List<ServerMetadata> = emptyList(),
    val backups: List<BackupMetadata> = emptyList(),
    val activeDeviceId: String = "",
    val needsNewDeviceSyncPrompt: Boolean = false,
    val onboardingDraft: OnboardingDraft = OnboardingDraft(),
    val sshStatus: SshConnectionStatus = SshConnectionStatus.Disconnected,
    val pendingHostKeyPrompt: HostKeyDecision? = null,
    val hardwareMetrics: HardwareMetrics? = null,
    val slpStatus: SlpResult = SlpResult.Unverified("Not yet checked."),
    val lastVerifiedEpochMs: Long = 0L,
    val activeServerId: String? = null,
    val serverPhases: Map<String, ServerRuntimePhase> = emptyMap(),
    val serverStatusDetails: Map<String, String> = emptyMap(),
    val consoleLines: List<String> = emptyList(),
    val consoleEntries: List<ConsoleLogEntry> = emptyList(),
    val isConsoleStreaming: Boolean = false,
    val activeTunnelAddress: String = "",
    val isTunnelRunning: Boolean = false,
    val isTunnelBusy: Boolean = false,
    val showInteractiveGuide: Boolean = false,
    val remoteFiles: List<RemoteFileEntry> = emptyList(),
    val currentFileSubPath: String = "",
    val remoteBackups: List<RemoteFileEntry> = emptyList(),
    val serverPropertiesText: String = "",
    val isSavingProperties: Boolean = false,
    val portCheckResult: TermuxPortCheckResult? = null,
    val isCheckingPort: Boolean = false,
    val dnsCheckResult: DnsCheckResult? = null,
    val isCheckingDns: Boolean = false,
    val softwareVersions: List<SoftwareVersionOption> = emptyList(),
    val isFetchingVersions: Boolean = false,
    val resolvedAddons: List<ResolvedAddonFile> = emptyList(),
    val addonSearchResults: List<ModrinthSearchItem> = emptyList(),
    val isSearchingAddons: Boolean = false,
    val installingAddonKey: String? = null,
    val addonError: MoonHostError? = null,
    val isResolvingAddon: Boolean = false,
    val isUploadingFiles: Boolean = false,
    val uploadProgressLabel: String = "",
    val importReport: ZipAnalysisReport? = null,
    val importSourceLabel: String = "",
    val isAnalyzingImport: Boolean = false,
    val detectedPublicIp: String = "",
    val isDetectingPublicIp: Boolean = false,
    val pendingDriveExport: PendingDriveExport? = null,
    val isBackingUpToDrive: Boolean = false,
    val otpChallenge: OtpChallenge? = null,
    val error: MoonHostError? = null,
    val statusBanner: String? = null
) {
    val activeConnection: TermuxConnectionProfile?
        get() = localPrefs.connections.firstOrNull { it.id == localPrefs.activeConnectionId }
            ?: localPrefs.connections.firstOrNull()
    val activeServer: ServerMetadata?
        get() = servers.firstOrNull { it.id == activeServerId }
    fun phaseFor(serverId: String): ServerRuntimePhase = serverPhases[serverId] ?: ServerRuntimePhase.IDLE
    fun detailFor(serverId: String): String = serverStatusDetails[serverId].orEmpty()
}

class MoonHostViewModel(
    private val appContext: Context,
    private val prefsStore: LocalPreferencesStore,
    private val repository: MoonHostRepository,
    val sshClient: TermuxSshClient,
    private val otpClient: AuthOtpBackendClient = AuthOtpBackendClient()
) : ViewModel() {

    private val _uiState = MutableStateFlow(MoonHostUiState())
    val uiState: StateFlow<MoonHostUiState> = _uiState.asStateFlow()

    private var consoleJob: Job? = null
    private var leaseHeartbeatJob: Job? = null
    private var activeLeaseToken: Long = 0L
    private var activeLeaseServerId: String? = null
    private var pendingConnectProfile: TermuxConnectionProfile? = null

    init {
        viewModelScope.launch {
            val deviceId = prefsStore.getOrCreateDeviceId()
            _uiState.update { it.copy(activeDeviceId = deviceId) }
            prefsStore.preferencesFlow.collect { prefs ->
                _uiState.update { state ->
                    state.copy(
                        localPrefs = prefs,
                        onboardingDraft = state.onboardingDraft.copy(
                            languageCode = if (state.onboardingDraft.step == 0 && state.profile == null) prefs.languageCode else state.onboardingDraft.languageCode,
                            themeMode = if (state.onboardingDraft.step == 0 && state.profile == null) prefs.themeMode else state.onboardingDraft.themeMode
                        )
                    )
                }
            }
        }
    }

    fun startFirestoreSync() {
        val uid = Firebase.auth.currentUser?.uid ?: return
        viewModelScope.launch {
            repository.observeProfile()
                .catch { e -> if (e !is CancellationException) _uiState.update { it.copy(profileLoaded = true, error = MoonHostError.fromCode(MoonHostErrorCode.NETWORK_ERROR, e.message)) } }
                .collect { profile ->
                    _uiState.update { it.copy(profile = profile, profileLoaded = true) }
                    if (profile != null && profile.onboardingCompleted) {
                        prefsStore.setLanguageCode(profile.languageCode)
                        prefsStore.setThemeMode(profile.themeMode)
                    }
                }
        }
        viewModelScope.launch {
            repository.observeDevices()
                .catch { e -> if (e !is CancellationException) Unit }
                .collect { devices ->
                    val currentDevice = _uiState.value.activeDeviceId
                    val isNewDevice = devices.isNotEmpty() && devices.none { it.id == currentDevice }
                    val showPrompt = isNewDevice && _uiState.value.localPrefs.lastSyncedUid != uid
                    _uiState.update { it.copy(devices = devices, needsNewDeviceSyncPrompt = showPrompt) }
                }
        }
        viewModelScope.launch {
            repository.observeServers()
                .catch { e -> if (e !is CancellationException) Unit }
                .collect { servers -> _uiState.update { it.copy(servers = servers) } }
        }
        viewModelScope.launch {
            repository.observeBackups()
                .catch { e -> if (e !is CancellationException) Unit }
                .collect { backups -> _uiState.update { it.copy(backups = backups) } }
        }
    }

    fun dismissError() = _uiState.update { it.copy(error = null) }
    fun dismissBanner() = _uiState.update { it.copy(statusBanner = null) }
    fun dismissAddonError() = _uiState.update { it.copy(addonError = null) }
    fun showBanner(message: String) = _uiState.update { it.copy(statusBanner = message) }
    fun showError(message: String) = _uiState.update {
        it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.INVALID_CREDENTIALS, message))
    }

    suspend fun purgeCloudDataForAccountDeletion(): Result<Unit> {
        disconnectSsh()
        return repository.deleteAllUserData()
    }

    fun setLanguage(code: String) {
        _uiState.update {
            it.copy(
                localPrefs = it.localPrefs.copy(languageCode = code),
                onboardingDraft = it.onboardingDraft.copy(languageCode = code)
            )
        }
        viewModelScope.launch {
            prefsStore.setLanguageCode(code)
            if (Firebase.auth.currentUser != null && _uiState.value.profile != null) {
                repository.updateProfilePreferences(mapOf("languageCode" to code))
            }
        }
    }

    fun setThemeMode(mode: String) {
        _uiState.update {
            it.copy(
                localPrefs = it.localPrefs.copy(themeMode = mode),
                onboardingDraft = it.onboardingDraft.copy(themeMode = mode)
            )
        }
        viewModelScope.launch {
            prefsStore.setThemeMode(mode)
            if (Firebase.auth.currentUser != null && _uiState.value.profile != null) {
                repository.updateProfilePreferences(mapOf("themeMode" to mode))
            }
        }
    }

    fun setIntroSeen() {
        viewModelScope.launch { prefsStore.setIntroSeen(true) }
    }

    fun setLocalAvatarUri(uri: String) {
        viewModelScope.launch { prefsStore.setLocalAvatarUri(uri) }
    }

    fun setRememberMe(enabled: Boolean, email: String) {
        viewModelScope.launch { prefsStore.setRememberMe(enabled, email) }
    }

    // ---- Email / Password OTP Backend (strictly external HTTPS, zero fake OTPs) ----
    val isOtpBackendConfigured: Boolean get() = otpClient.isConfigured

    fun requestEmailRegisterOtp(email: String, password: String, confirm: String) {
        if (!Validators.isValidGmail(email)) {
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.UNSUPPORTED_EMAIL_DOMAIN)) }
            return
        }
        if (password != confirm) {
            _uiState.update {
                it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.INVALID_CREDENTIALS, "Passwords do not match."))
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            when (val res = otpClient.register(email, password)) {
                is AuthBackendResult.Success -> _uiState.update { it.copy(isLoading = false, otpChallenge = res.data) }
                is AuthBackendResult.Error -> _uiState.update { it.copy(isLoading = false, error = res.error) }
            }
        }
    }

    fun requestEmailLoginOtp(email: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            when (val res = otpClient.login(email, password)) {
                is AuthBackendResult.Success -> _uiState.update { it.copy(isLoading = false, otpChallenge = res.data) }
                is AuthBackendResult.Error -> _uiState.update { it.copy(isLoading = false, error = res.error) }
            }
        }
    }

    fun verifyOtpCode(code: String, onVerified: () -> Unit) {
        val challenge = _uiState.value.otpChallenge ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            when (val res = otpClient.verifyOtp(challenge, code)) {
                is AuthBackendResult.Success -> {
                    val signIn = AuthManager.signInWithVerifiedCustomToken(res.data.customToken)
                    if (signIn.isSuccess) {
                        _uiState.update { it.copy(isLoading = false, otpChallenge = null, statusBanner = "Verified! Signed in to MoonHost.") }
                        onVerified()
                    } else {
                        _uiState.update {
                            it.copy(isLoading = false, error = MoonHostError.fromCode(MoonHostErrorCode.UNKNOWN_ERROR, signIn.exceptionOrNull()?.message))
                        }
                    }
                }
                is AuthBackendResult.Error -> {
                    val decremented = if (res.error.code == MoonHostErrorCode.OTP_INVALID) {
                        challenge.copy(remainingAttempts = (challenge.remainingAttempts - 1).coerceAtLeast(0))
                    } else challenge
                    _uiState.update { it.copy(isLoading = false, otpChallenge = decremented, error = res.error) }
                }
            }
        }
    }

    fun resendOtpCode() {
        val challenge = _uiState.value.otpChallenge ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            when (val res = otpClient.resendOtp(challenge)) {
                is AuthBackendResult.Success -> _uiState.update { it.copy(isLoading = false, otpChallenge = res.data, statusBanner = "New verification code sent to ${challenge.email}.") }
                is AuthBackendResult.Error -> _uiState.update { it.copy(isLoading = false, error = res.error) }
            }
        }
    }

    fun cancelOtpChallenge() = _uiState.update { it.copy(otpChallenge = null) }

    fun requestForgotPassword(email: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            when (val res = otpClient.forgotPassword(email)) {
                is AuthBackendResult.Success -> _uiState.update {
                    it.copy(isLoading = false, statusBanner = "If an account exists for $email, a reset email has been sent.")
                }
                is AuthBackendResult.Error -> _uiState.update { it.copy(isLoading = false, error = res.error) }
            }
        }
    }

    // ---- Onboarding & Multi-Device Sync ----
    fun updateOnboardingDraft(transform: (OnboardingDraft) -> OnboardingDraft) {
        _uiState.update { it.copy(onboardingDraft = transform(it.onboardingDraft)) }
    }

    fun completeOnboardingProfileAndConnect(skipTermux: Boolean) {
        val draft = _uiState.value.onboardingDraft
        val safeName = draft.displayName.trim().ifEmpty {
            Firebase.auth.currentUser?.displayName?.take(20) ?: "Explorer"
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val profileRes = repository.createOrUpdateProfile(
                displayName = safeName,
                languageCode = draft.languageCode,
                themeMode = draft.themeMode,
                onboardingCompleted = true,
                termuxOnboardingCompleted = !skipTermux
            )
            val devId = _uiState.value.activeDeviceId.ifBlank { prefsStore.getOrCreateDeviceId() }
            repository.registerDevice(devId, prefsStore.deviceDisplayName(), SyncMode.PRIMARY.name, !skipTermux)
            Firebase.auth.currentUser?.uid?.let { prefsStore.setLastSyncedUid(it) }

            if (profileRes.isFailure) {
                _uiState.update {
                    it.copy(isLoading = false, error = MoonHostError.fromCode(MoonHostErrorCode.NETWORK_ERROR, profileRes.exceptionOrNull()?.message))
                }
                return@launch
            }
            if (!skipTermux && draft.username.isNotBlank()) {
                val portInt = draft.port.toIntOrNull() ?: 8022
                val profile = TermuxConnectionProfile.createEncrypted(
                    label = if (draft.isLocalhost) "This Device (Termux)" else draft.host,
                    host = if (draft.isLocalhost) "127.0.0.1" else draft.host,
                    port = portInt,
                    username = draft.username,
                    authMethod = draft.authMethod,
                    rawPassword = draft.password,
                    rawPrivateKey = draft.privateKey,
                    rawPassphrase = draft.passphrase,
                    isLocalhostPreset = draft.isLocalhost
                )
                prefsStore.upsertConnection(profile, makeActive = true)
                _uiState.update { it.copy(isLoading = false) }
                connectToTermux(profile)
            } else {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun chooseNewDeviceSyncMode(mode: SyncMode) {
        viewModelScope.launch {
            val devId = _uiState.value.activeDeviceId.ifBlank { prefsStore.getOrCreateDeviceId() }
            repository.registerDevice(devId, prefsStore.deviceDisplayName(), mode.name, hasLocalTermux = false)
            Firebase.auth.currentUser?.uid?.let { prefsStore.setLastSyncedUid(it) }
            _uiState.update {
                it.copy(
                    needsNewDeviceSyncPrompt = false,
                    statusBanner = if (mode == SyncMode.TRANSFER) "Cloud metadata transferred. Link Termux on this device when ready." else "Shared device mode enabled."
                )
            }
        }
    }

    // ---- SSH / Termux Connection & Host-Key Verification ----
    fun saveAndConnectTermux(
        label: String,
        host: String,
        portStr: String,
        username: String,
        authMethod: SshAuthMethod,
        password: String,
        privateKey: String,
        passphrase: String,
        isLocalhost: Boolean
    ) {
        val port = portStr.toIntOrNull() ?: 8022
        if (!Validators.isValidSshPort(port) || !Validators.isValidSshUsername(username)) {
            _uiState.update {
                it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.INVALID_CREDENTIALS, "Enter a valid SSH username and port (1–65535)."))
            }
            return
        }
        viewModelScope.launch {
            val profile = TermuxConnectionProfile.createEncrypted(
                label = label,
                host = if (isLocalhost) "127.0.0.1" else host,
                port = port,
                username = username,
                authMethod = authMethod,
                rawPassword = password,
                rawPrivateKey = privateKey,
                rawPassphrase = passphrase,
                isLocalhostPreset = isLocalhost
            )
            prefsStore.upsertConnection(profile, makeActive = true)
            connectToTermux(profile)
        }
    }

    fun saveTermuxProfile(
        label: String,
        host: String,
        portStr: String,
        username: String,
        authMethod: SshAuthMethod,
        password: String,
        privateKey: String,
        passphrase: String,
        isLocalhost: Boolean,
        connectNow: Boolean
    ) {
        val port = portStr.toIntOrNull() ?: 8022
        if (!Validators.isValidSshPort(port) || !Validators.isValidSshUsername(username)) {
            _uiState.update {
                it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.INVALID_CREDENTIALS, "Enter a valid SSH username and port (1–65535)."))
            }
            return
        }
        viewModelScope.launch {
            val existingId = _uiState.value.activeConnection?.id ?: UUID.randomUUID().toString()
            val profile = TermuxConnectionProfile.createEncrypted(
                id = existingId,
                label = label,
                host = if (isLocalhost) "127.0.0.1" else host,
                port = port,
                username = username,
                authMethod = authMethod,
                rawPassword = password,
                rawPrivateKey = privateKey,
                rawPassphrase = passphrase,
                isLocalhostPreset = isLocalhost
            )
            prefsStore.upsertConnection(profile, makeActive = true)
            if (connectNow) {
                connectToTermux(profile)
            } else {
                _uiState.update { it.copy(statusBanner = "Termux SSH profile saved (${profile.username}@${profile.host}:${profile.port}).") }
            }
        }
    }

    fun connectToTermux(profile: TermuxConnectionProfile? = _uiState.value.activeConnection) {
        val target = profile ?: run {
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.TERMUX_NOT_AVAILABLE, "No Termux SSH profile saved yet.")) }
            return
        }
        pendingConnectProfile = target
        viewModelScope.launch {
            _uiState.update { it.copy(sshStatus = SshConnectionStatus.Connecting, error = null) }
            when (val res = sshClient.connect(target)) {
                is SshResult.Success -> {
                    prefsStore.upsertConnection(
                        target.copy(lastConnectedMs = System.currentTimeMillis(), lastLatencyMs = res.data),
                        makeActive = true
                    )
                    _uiState.update {
                        it.copy(
                            sshStatus = SshConnectionStatus.Connected(res.data, target.host, target.port),
                            pendingHostKeyPrompt = null,
                            statusBanner = "Connected to Termux SSH (${res.data} ms)"
                        )
                    }
                    bootstrapAndReconcile()
                }
                is SshResult.HostKeyPrompt -> {
                    _uiState.update {
                        it.copy(
                            sshStatus = SshConnectionStatus.Disconnected,
                            pendingHostKeyPrompt = res.decision
                        )
                    }
                }
                is SshResult.Failure -> {
                    _uiState.update { it.copy(sshStatus = SshConnectionStatus.Failed(res.error), error = res.error) }
                }
            }
        }
    }

    fun approvePendingHostKey() {
        val prompt = _uiState.value.pendingHostKeyPrompt ?: return
        val target = pendingConnectProfile ?: _uiState.value.activeConnection ?: return
        viewModelScope.launch {
            val pinned = when (prompt) {
                is HostKeyDecision.UnknownFirstUse -> PinnedHostKey(
                    "${prompt.host}:${prompt.port}", prompt.keyType, prompt.rawKeyBase64, prompt.sha256Fingerprint, System.currentTimeMillis()
                )
                is HostKeyDecision.MismatchChanged -> PinnedHostKey(
                    "${prompt.host}:${prompt.port}", prompt.keyType, prompt.rawKeyBase64, prompt.actualFingerprint, System.currentTimeMillis()
                )
                HostKeyDecision.Trusted -> return@launch
            }
            prefsStore.pinHostKey(pinned)
            _uiState.update { it.copy(pendingHostKeyPrompt = null) }
            connectToTermux(target)
        }
    }

    fun rejectPendingHostKey() {
        _uiState.update {
            it.copy(
                pendingHostKeyPrompt = null,
                error = MoonHostError.fromCode(MoonHostErrorCode.HOST_KEY_REJECTED)
            )
        }
    }

    fun resetPinnedHostKey() {
        val target = _uiState.value.activeConnection ?: return
        viewModelScope.launch {
            prefsStore.removePinnedHostKey(target.host, target.port)
            _uiState.update { it.copy(statusBanner = "Pinned SSH host key cleared for ${target.host}:${target.port}.") }
        }
    }

    fun disconnectSsh() {
        stopConsoleStream()
        sshClient.disconnect()
        _uiState.update { it.copy(sshStatus = SshConnectionStatus.Disconnected, isConsoleStreaming = false) }
    }

    fun bootstrapAndReconcile() {
        viewModelScope.launch {
            sshClient.bootstrapMoonHost()
            when (val hw = sshClient.probeHardwareAndEnv()) {
                is SshResult.Success -> _uiState.update { it.copy(hardwareMetrics = hw.data) }
                else -> Unit
            }
            when (val rec = sshClient.reconcileServers()) {
                is SshResult.Success -> {
                    _uiState.update { it.copy(lastVerifiedEpochMs = System.currentTimeMillis()) }
                    var recoveredSaveOff = 0
                    rec.data.forEach { state ->
                        if (state.saveOffRecovered) recoveredSaveOff++
                        val matched = _uiState.value.servers.firstOrNull { it.directoryName == state.serverId || it.id == state.serverId }
                        if (matched != null) {
                            repository.updateServerStatus(
                                serverId = matched.id,
                                status = if (state.isRunning) "RUNNING" else "STOPPED",
                                verifiedNow = true
                            )
                        }
                    }
                    if (recoveredSaveOff > 0) {
                        _uiState.update { it.copy(statusBanner = "Recovered world saving (save-on) on $recoveredSaveOff server(s).") }
                    }
                }
                else -> Unit
            }
        }
    }

    // ---- Real Minecraft Server List Ping + Termux `nc -zv` port check ----
    fun probeMinecraftReachability(host: String, port: Int = 25565) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingPort = true) }
            val result = MinecraftSlpClient.ping(host, port, timeoutMs = 4_500)
            _uiState.update { it.copy(slpStatus = result, isCheckingPort = false) }
        }
    }

    fun verifyServerRunning(server: ServerMetadata, targetHost: String = "", targetPort: Int = 0) {
        val cleanHost = targetHost.trim().ifBlank { "127.0.0.1" }
        val safePort = if (targetPort in 1..65535) targetPort else server.serverPort.toInt().coerceIn(1, 65535)
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingPort = true, error = null) }
            appendConsoleEvent(ConsoleLevel.INFO, "Checking server port: nc -zv -w 3 $cleanHost $safePort ...")
            var ncResult: TermuxPortCheckResult? = null
            if (sshClient.isConnected) {
                when (val res = sshClient.checkPortWithNc(cleanHost, safePort)) {
                    is SshResult.Success -> {
                        ncResult = res.data
                        appendConsoleEvent(
                            if (res.data.isOpen) ConsoleLevel.SUCCESS else ConsoleLevel.WARN,
                            "[${res.data.toolUsed}] ${res.data.host}:${res.data.port} -> ${if (res.data.isOpen) "OPEN" else "CLOSED"} (${res.data.rawOutput})"
                        )
                    }
                    is SshResult.Failure -> {
                        appendConsoleEvent(ConsoleLevel.WARN, "Termux nc check warning: ${res.error.description}")
                    }
                    else -> Unit
                }
            }
            val phoneHost = if (cleanHost == "127.0.0.1") {
                stateOrActiveHost()
            } else cleanHost
            val slp = MinecraftSlpClient.ping(phoneHost, safePort, timeoutMs = 4_500)
            val slpLabel = when (slp) {
                is SlpResult.VerifiedMinecraft -> "Minecraft ONLINE (${slp.versionName}, ${slp.onlinePlayers}/${slp.maxPlayers}, ${slp.latencyMs}ms)"
                is SlpResult.ProtocolError -> "TCP open (not Minecraft SLP: ${slp.reason})"
                is SlpResult.Timeout -> "Timeout from phone ($phoneHost:$safePort)"
                is SlpResult.Offline -> "Closed/offline from phone ($phoneHost:$safePort)"
                is SlpResult.Unverified -> slp.reason
            }
            appendConsoleEvent(
                if (slp is SlpResult.VerifiedMinecraft || ncResult?.isOpen == true) ConsoleLevel.SUCCESS else ConsoleLevel.WARN,
                "Reachability check: $slpLabel"
            )
            _uiState.update {
                it.copy(
                    isCheckingPort = false,
                    portCheckResult = ncResult,
                    slpStatus = slp,
                    statusBanner = if (ncResult != null) {
                        "${ncResult.host}:${ncResult.port} ${if (ncResult.isOpen) "OPEN" else "CLOSED"} (${ncResult.toolUsed}) • $slpLabel"
                    } else slpLabel
                )
            }
        }
    }

    private fun stateOrActiveHost(): String =
        _uiState.value.activeConnection?.host?.trim().orEmpty().ifBlank { "127.0.0.1" }

    fun checkCustomDomainDns(fullDomain: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingDns = true, dnsCheckResult = null) }
            val result = CustomDomainDnsHelper.checkDnsOverHttps(fullDomain)
            _uiState.update {
                it.copy(
                    isCheckingDns = false,
                    dnsCheckResult = result,
                    statusBanner = when (result) {
                        is DnsCheckResult.Found -> "DNS found for ${result.domain} (SRV=${result.srvAnswers.size}, A=${result.aAnswers.size}, CNAME=${result.cnameAnswers.size})"
                        is DnsCheckResult.NotConfigured -> "No DNS records yet for ${result.domain}."
                        is DnsCheckResult.Error -> "DNS check error: ${result.message}"
                    }
                )
            }
        }
    }

    fun currentNetworkClassification(host: String) = NetworkClassifier.classifyHost(host)

    // ---- Server Lifecycle with Transactional Lease & Fencing Token ----
    fun selectServer(serverId: String?) {
        val switchingServer = _uiState.value.activeServerId != serverId
        _uiState.update {
            it.copy(
                activeServerId = serverId,
                consoleLines = if (switchingServer) emptyList() else it.consoleLines,
                consoleEntries = if (switchingServer) emptyList() else it.consoleEntries,
                remoteFiles = if (switchingServer) emptyList() else it.remoteFiles,
                currentFileSubPath = if (switchingServer) "" else it.currentFileSubPath,
                activeTunnelAddress = if (switchingServer) "" else it.activeTunnelAddress,
                isTunnelRunning = if (switchingServer) false else it.isTunnelRunning
            )
        }
        if (serverId != null) {
            val srv = _uiState.value.servers.firstOrNull { it.id == serverId }
            if (srv != null && switchingServer) {
                appendConsoleEvent(
                    ConsoleLevel.INFO,
                    "Selected '${srv.name}' (${srv.software} ${srv.minecraftVersion}, port ${srv.serverPort}, RAM ${srv.ramMb} MB)."
                )
            }
            if (sshClient.isConnected) {
                refreshRemoteFiles(serverId, "")
                loadServerProperties(serverId)
                refreshRemoteBackups(serverId)
                if (srv != null) refreshTunnelStatus(srv)
            }
        }
    }

    fun openInteractiveGuide() {
        _uiState.update { it.copy(showInteractiveGuide = true) }
    }

    fun closeInteractiveGuide(markCompleted: Boolean = true) {
        _uiState.update { it.copy(showInteractiveGuide = false) }
        if (markCompleted) {
            viewModelScope.launch { prefsStore.setGuideCompleted(true) }
        }
    }

    fun saveCnameTarget(serverId: String, cname: String) {
        viewModelScope.launch {
            prefsStore.setServerCnameTarget(serverId, cname)
        }
    }

    fun detectPublicIp(onDetected: ((String) -> Unit)? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isDetectingPublicIp = true, error = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val client = SecureUrlValidator.createHardenedPublicClient("MoonHost-NetCheck/1.0.0")
                    val req = Request.Builder().url("https://api.ipify.org?format=text").get().build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val ip = resp.body?.string()?.trim().orEmpty()
                        if (!Validators.isValidPublicHost(ip) || ip.isEmpty()) error("Invalid IP response")
                        ip
                    }
                }
            }
            result.onSuccess { ip ->
                _uiState.update { it.copy(isDetectingPublicIp = false, detectedPublicIp = ip, statusBanner = "Public IP detected: $ip") }
                onDetected?.invoke(ip)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDetectingPublicIp = false,
                        error = MoonHostError.fromCode(MoonHostErrorCode.NETWORK_ERROR, "Could not detect public IP: ${err.message}")
                    )
                }
            }
        }
    }

    fun updateServerNetworkConfig(
        server: ServerMetadata,
        mode: ServerNetworkMode,
        publicAddress: String,
        publicPort: Int,
        externalRelayNote: String = ""
    ) {
        val cleaned = publicAddress.trim()
        if (!Validators.isValidPublicHost(cleaned)) {
            _uiState.update {
                it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.NETWORK_ERROR, "Invalid host, IP address, or domain."))
            }
            return
        }
        val safePort = publicPort.coerceIn(1, 65535)
        viewModelScope.launch {
            val res = repository.updateServerNetworkConfig(
                serverId = server.id,
                networkMode = mode,
                publicAddress = cleaned,
                publicPort = safePort,
                externalRelayNote = externalRelayNote
            )
            if (res.isSuccess) {
                _uiState.update { it.copy(statusBanner = "Network configuration saved (${mode.storageKey}).") }
            } else {
                _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.NETWORK_ERROR, res.exceptionOrNull()?.message)) }
            }
        }
    }

    fun createServer(
        name: String,
        softwareId: String,
        mcVersion: String,
        ramMb: Int,
        port: Int,
        eulaAccepted: Boolean,
        networkMode: ServerNetworkMode = ServerNetworkMode.LAN_IP,
        publicAddress: String = "",
        publicPort: Int = port,
        externalRelayNote: String = "",
        customJarUrl: String = "",
        initialProps: MinecraftServerProperties? = null
    ) {
        if (!eulaAccepted) {
            _uiState.update {
                it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "You must accept the Minecraft EULA before creating a server."))
            }
            return
        }
        val cleanPublicAddress = publicAddress.trim()
        if (!Validators.isValidPublicHost(cleanPublicAddress)) {
            _uiState.update {
                it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.NETWORK_ERROR, "Invalid player address or domain."))
            }
            return
        }
        val safeName = name.trim().take(40).ifEmpty { "My Server" }
        val dirName = Validators.sanitizeServerDirName(safeName)
        val javaMajor = MinecraftSoftwareCatalog.recommendedJavaMajor(mcVersion).toLong()
        val devId = _uiState.value.activeDeviceId
        val propsObj = (initialProps ?: MinecraftServerProperties(
            motd = "$safeName — Hosted via MoonHost",
            serverPort = port
        )).copy(serverPort = port)

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val meta = ServerMetadata(
                name = safeName,
                directoryName = dirName,
                software = softwareId,
                minecraftVersion = mcVersion,
                javaMajor = javaMajor,
                ramMb = ramMb.toLong(),
                serverPort = port.toLong(),
                maxPlayers = propsObj.maxPlayers.toLong(),
                networkMode = networkMode.storageKey,
                publicAddress = cleanPublicAddress,
                publicPort = publicPort.coerceIn(1, 65535).toLong(),
                externalRelayNote = externalRelayNote.trim().take(160),
                ownerDeviceId = devId,
                sshHostFingerprint = null,
                lastKnownStatus = "STOPPED"
            )
            val saved = repository.saveServerMetadata(meta)
            if (saved.isFailure) {
                _uiState.update { it.copy(isLoading = false, error = MoonHostError.fromCode(MoonHostErrorCode.NETWORK_ERROR, saved.exceptionOrNull()?.message)) }
                return@launch
            }
            val newId = saved.getOrThrow()
            var installNote = ""
            if (sshClient.isConnected) {
                appendConsoleEvent(ConsoleLevel.INFO, "Creating server directory '$dirName' and writing eula.txt + server.properties...")
                val safeDir = Validators.shellQuote(dirName)
                sshClient.exec("mkdir -p \$HOME/MoonHost/servers/$safeDir/logs \$HOME/MoonHost/servers/$safeDir/plugins \$HOME/MoonHost/servers/$safeDir/mods")
                sshClient.writeTextFile("MoonHost/servers/$dirName/eula.txt", "# Accepted by MoonHost user\neula=true\n")
                val propsText = ServerPropertiesCodec.apply("", propsObj)
                sshClient.writeTextFile("MoonHost/servers/$dirName/server.properties", propsText)

                // Download ONLY the single chosen software + version JAR into Termux
                setServerPhase(newId, ServerRuntimePhase.DOWNLOADING_JAR, "Downloading $softwareId $mcVersion...")
                appendConsoleEvent(ConsoleLevel.INFO, "Downloading $softwareId $mcVersion JAR...")
                TransferForegroundService.startSafely(appContext, "Downloading $softwareId $mcVersion", "Fetching selected server JAR in Termux...")
                try {
                    val urlRes = MinecraftSoftwareCatalog.resolveSingleJarDownloadUrl(softwareId, mcVersion, customJarUrl.ifBlank { null })
                    if (urlRes.isSuccess) {
                        val dlRes = sshClient.installSingleServerJar(dirName, softwareId, mcVersion, urlRes.getOrThrow())
                        installNote = if (dlRes is SshResult.Success && dlRes.data.contains("SINGLE_JAR_OK")) {
                            appendConsoleEvent(ConsoleLevel.SUCCESS, "Downloaded $softwareId $mcVersion JAR successfully.")
                            setServerPhase(newId, ServerRuntimePhase.IDLE, "")
                            " JAR downloaded."
                        } else {
                            val errDetail = (dlRes as? SshResult.Failure)?.error?.description ?: "check Software tab"
                            appendConsoleEvent(ConsoleLevel.ERROR, "JAR install incomplete: $errDetail")
                            setServerPhase(newId, ServerRuntimePhase.ERROR, errDetail)
                            " (JAR install incomplete: $errDetail)"
                        }
                    } else {
                        val errDetail = urlRes.exceptionOrNull()?.message ?: "unknown error"
                        appendConsoleEvent(ConsoleLevel.ERROR, "JAR URL error: $errDetail")
                        setServerPhase(newId, ServerRuntimePhase.ERROR, errDetail)
                        installNote = " (JAR URL error: $errDetail)"
                    }
                } finally {
                    TransferForegroundService.stopSafely(appContext)
                }
            } else {
                appendConsoleEvent(ConsoleLevel.WARN, "Server '$safeName' created offline. Connect Termux SSH and press Start to download $softwareId $mcVersion.")
                installNote = " (Connect Termux SSH and use Software tab to download $softwareId $mcVersion.)"
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    activeServerId = newId,
                    statusBanner = "Server '$safeName' created ($softwareId $mcVersion, Java $javaMajor).$installNote"
                )
            }
        }
    }

    fun deleteServer(
        server: ServerMetadata,
        backupFirst: Boolean,
        backupDestination: BackupDestination = BackupDestination.DEVICE
    ) {
        viewModelScope.launch {
            if (!backupFirst) {
                executeServerDelete(server)
                return@launch
            }
            if (!sshClient.isConnected) {
                _uiState.update {
                    it.copy(
                        error = MoonHostError.fromCode(
                            MoonHostErrorCode.SSH_CONNECTION_FAILED,
                            "Connect Termux SSH before creating a backup and deleting this server."
                        )
                    )
                }
                return@launch
            }
            if (backupDestination == BackupDestination.GOOGLE_DRIVE) {
                prepareGoogleDriveBackup(server, deleteServerAfterSave = true)
            } else {
                val archiveName = "predelete_${server.directoryName}_${System.currentTimeMillis() / 1000}.tar.gz"
                withServerLease(server.id, "BACKUP_DELETE") { token ->
                    _uiState.update { it.copy(isLoading = true) }
                    TransferForegroundService.startSafely(appContext, "Backing up ${server.name}", "Creating Termux backup before deletion...")
                    val bkpOk = try {
                        val bkpRes = sshClient.createBackupBlocking(server.directoryName, token, archiveName)
                        if (bkpRes is SshResult.Success && bkpRes.data.contains("BACKUP_OK|")) {
                            val parsed = parseBackupOk(bkpRes.data, archiveName)
                            repository.saveBackupMetadata(
                                BackupMetadata(
                                    serverId = server.id,
                                    archiveName = parsed.first,
                                    sizeBytes = parsed.second,
                                    sha256 = parsed.third,
                                    scheduleType = BackupScheduleType.OFF.name,
                                    status = "COMPLETE",
                                    minecraftVersion = server.minecraftVersion,
                                    software = server.software,
                                    storageLocation = BackupDestination.DEVICE.storageLocation
                                )
                            )
                            true
                        } else {
                            val msg = (bkpRes as? SshResult.Failure)?.error?.description ?: "Backup did not finish cleanly; server was NOT deleted."
                            _uiState.update { it.copy(isLoading = false, error = MoonHostError.fromCode(MoonHostErrorCode.UNKNOWN_ERROR, msg)) }
                            false
                        }
                    } finally {
                        TransferForegroundService.stopSafely(appContext)
                    }
                    if (bkpOk) {
                        val delRes = sshClient.deleteServer(server.directoryName, token)
                        if (delRes is SshResult.Failure) {
                            _uiState.update { it.copy(isLoading = false, error = delRes.error) }
                            return@withServerLease
                        }
                        repository.deleteServerMetadata(server.id)
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                activeServerId = if (it.activeServerId == server.id) null else it.activeServerId,
                                statusBanner = "Backup saved on device & server '${server.name}' deleted."
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun executeServerDelete(server: ServerMetadata) {
        if (sshClient.isConnected) {
            withServerLease(server.id, "DELETE") { token ->
                _uiState.update { it.copy(isLoading = true) }
                val delRes = sshClient.deleteServer(server.directoryName, token)
                when (delRes) {
                    is SshResult.Failure -> {
                        _uiState.update { it.copy(isLoading = false, error = delRes.error) }
                        return@withServerLease
                    }
                    is SshResult.HostKeyPrompt -> {
                        _uiState.update { it.copy(isLoading = false, pendingHostKeyPrompt = delRes.decision) }
                        return@withServerLease
                    }
                    is SshResult.Success -> {
                        val out = delRes.data.trim()
                        if (!out.contains("DELETED", ignoreCase = true)) {
                            val friendly = friendlySupervisorMessage(out)
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    error = MoonHostError.fromCode(
                                        if (out.contains("LOCK_BUSY", ignoreCase = true)) MoonHostErrorCode.DEVICE_LOCK_BUSY else MoonHostErrorCode.UNKNOWN_ERROR,
                                        friendly
                                    )
                                )
                            }
                            return@withServerLease
                        }
                    }
                }
                repository.deleteServerMetadata(server.id)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        activeServerId = if (it.activeServerId == server.id) null else it.activeServerId,
                        statusBanner = "Server '${server.name}' deleted."
                    )
                }
            }
        } else {
            _uiState.update { it.copy(isLoading = true) }
            val delMeta = repository.deleteServerMetadata(server.id)
            if (delMeta.isSuccess) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        activeServerId = if (it.activeServerId == server.id) null else it.activeServerId,
                        statusBanner = "Server '${server.name}' metadata removed (connect Termux SSH to remove local files if any)."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(isLoading = false, error = MoonHostError.fromCode(MoonHostErrorCode.NETWORK_ERROR, delMeta.exceptionOrNull()?.message))
                }
            }
        }
    }

    private fun setServerPhase(serverId: String, phase: ServerRuntimePhase, detail: String = "") {
        _uiState.update { state ->
            val phases = state.serverPhases.toMutableMap().apply { put(serverId, phase) }
            val details = state.serverStatusDetails.toMutableMap().apply {
                if (detail.isBlank()) remove(serverId) else put(serverId, detail)
            }
            state.copy(serverPhases = phases, serverStatusDetails = details)
        }
    }

    private fun appendConsoleEvent(level: ConsoleLevel, message: String, source: String = "MoonHost") {
        val entry = ConsoleLogParser.moonHostEvent(level, message, source)
        _uiState.update { state ->
            state.copy(
                consoleEntries = (state.consoleEntries + entry).takeLast(600),
                consoleLines = (state.consoleLines + entry.raw).takeLast(600)
            )
        }
    }

    private fun appendRawConsoleLine(rawLine: String) {
        val entry = ConsoleLogParser.parseMinecraftLine(rawLine)
        _uiState.update { state ->
            state.copy(
                consoleEntries = (state.consoleEntries + entry).takeLast(600),
                consoleLines = (state.consoleLines + entry.raw).takeLast(600)
            )
        }
    }

    fun startServer(server: ServerMetadata) {
        val curPhase = _uiState.value.phaseFor(server.id)
        if (curPhase == ServerRuntimePhase.CHECKING ||
            curPhase == ServerRuntimePhase.DOWNLOADING_JAR ||
            curPhase == ServerRuntimePhase.STARTING
        ) {
            appendConsoleEvent(ConsoleLevel.WARN, "Start already in progress for '${server.name}' ($curPhase).")
            return
        }

        appendConsoleEvent(
            ConsoleLevel.INFO,
            "Start requested for '${server.name}' (${server.software} ${server.minecraftVersion}, RAM ${server.ramMb} MB, port ${server.serverPort})."
        )

        if (!sshClient.isConnected) {
            val msg = "Termux SSH is not connected. Open Settings -> Termux Setup or tap Connect first."
            appendConsoleEvent(ConsoleLevel.ERROR, msg)
            setServerPhase(server.id, ServerRuntimePhase.ERROR, msg)
            _uiState.update {
                it.copy(
                    error = MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, msg),
                    statusBanner = msg
                )
            }
            return
        }

        viewModelScope.launch {
            setServerPhase(server.id, ServerRuntimePhase.CHECKING, "Checking Termux packages & server files (no root)...")
            val needsBuildTools = server.software.uppercase() in setOf("SPIGOT_BUKKIT", "SPIGOT", "CRAFTBUKKIT", "BUKKIT")
            appendConsoleEvent(
                ConsoleLevel.INFO,
                "Checking Termux prerequisites (tmux, flock, curl, unzip, git, nc, ssh, Java ${server.javaMajor}) — non-root mode..."
            )

            when (val preRes = sshClient.ensureNonRootPrerequisites(server.javaMajor.toInt(), includeBuildTools = needsBuildTools)) {
                is SshResult.Success -> {
                    if (preRes.data.contains("PREREQS_INSTALLED:")) {
                        appendConsoleEvent(ConsoleLevel.SUCCESS, "Auto-installed missing Termux packages: ${preRes.data.substringAfter("PREREQS_INSTALLED:").trim()}")
                    } else {
                        appendConsoleEvent(ConsoleLevel.INFO, "All required Termux packages are ready.")
                    }
                }
                is SshResult.Failure -> {
                    appendConsoleEvent(ConsoleLevel.WARN, "Package check warning: ${preRes.error.description}")
                }
                is SshResult.HostKeyPrompt -> {
                    setServerPhase(server.id, ServerRuntimePhase.ERROR, "SSH host key verification required.")
                    _uiState.update { it.copy(pendingHostKeyPrompt = preRes.decision) }
                    return@launch
                }
            }

            appendConsoleEvent(ConsoleLevel.INFO, "Checking server directory ~/MoonHost/servers/${server.directoryName} ...")

            val safeDir = Validators.shellQuote(server.directoryName)
            sshClient.exec("mkdir -p \$HOME/MoonHost/servers/$safeDir/logs \$HOME/MoonHost/servers/$safeDir/plugins \$HOME/MoonHost/servers/$safeDir/mods \$HOME/MoonHost/temp")

            val jarCheck = sshClient.checkServerJarExists(server.directoryName)
            val jarPresent = when (jarCheck) {
                is SshResult.Success -> jarCheck.data
                is SshResult.HostKeyPrompt -> {
                    setServerPhase(server.id, ServerRuntimePhase.ERROR, "SSH host key verification required.")
                    appendConsoleEvent(ConsoleLevel.ERROR, "SSH host key verification required.")
                    _uiState.update { it.copy(pendingHostKeyPrompt = jarCheck.decision) }
                    return@launch
                }
                is SshResult.Failure -> {
                    val errText = jarCheck.error.description
                    appendConsoleEvent(ConsoleLevel.ERROR, "Failed checking server.jar: $errText")
                    setServerPhase(server.id, ServerRuntimePhase.ERROR, errText)
                    _uiState.update { it.copy(error = jarCheck.error) }
                    return@launch
                }
            }

            if (!jarPresent) {
                setServerPhase(server.id, ServerRuntimePhase.DOWNLOADING_JAR, "Downloading ${server.software} ${server.minecraftVersion}...")
                appendConsoleEvent(
                    ConsoleLevel.INFO,
                    "No server.jar found — resolving download URL for ${server.software} ${server.minecraftVersion}..."
                )
                val urlRes = MinecraftSoftwareCatalog.resolveSingleJarDownloadUrl(server.software, server.minecraftVersion, null)
                if (urlRes.isFailure) {
                    val errText = urlRes.exceptionOrNull()?.message ?: "Could not resolve download URL for ${server.software} ${server.minecraftVersion}."
                    appendConsoleEvent(ConsoleLevel.ERROR, "Download URL error: $errText")
                    setServerPhase(server.id, ServerRuntimePhase.ERROR, errText)
                    _uiState.update {
                        it.copy(
                            error = MoonHostError.fromCode(MoonHostErrorCode.SOFTWARE_DOWNLOAD_FAILED, errText),
                            statusBanner = errText
                        )
                    }
                    return@launch
                }
                val downloadUrl = urlRes.getOrThrow()
                appendConsoleEvent(ConsoleLevel.INFO, "Downloading JAR via Termux: $downloadUrl")
                TransferForegroundService.startSafely(appContext, "Downloading ${server.software} ${server.minecraftVersion}", "Preparing ${server.name}...")
                val dlRes = try {
                    sshClient.installSingleServerJar(server.directoryName, server.software, server.minecraftVersion, downloadUrl)
                } finally {
                    TransferForegroundService.stopSafely(appContext)
                }
                if (dlRes !is SshResult.Success || !dlRes.data.contains("SINGLE_JAR_OK")) {
                    val detail = when (dlRes) {
                        is SshResult.Failure -> dlRes.error.description
                        is SshResult.Success -> dlRes.data.ifBlank { "Downloader exited without SINGLE_JAR_OK." }
                        is SshResult.HostKeyPrompt -> "SSH host key verification required."
                    }
                    appendConsoleEvent(ConsoleLevel.ERROR, "JAR download failed: $detail")
                    setServerPhase(server.id, ServerRuntimePhase.ERROR, "JAR download failed")
                    _uiState.update {
                        it.copy(
                            error = MoonHostError.fromCode(MoonHostErrorCode.SOFTWARE_DOWNLOAD_FAILED, detail),
                            statusBanner = "Download failed — check Console for details."
                        )
                    }
                    return@launch
                }
                appendConsoleEvent(ConsoleLevel.SUCCESS, "Downloaded ${server.software} ${server.minecraftVersion} JAR successfully.")
            } else {
                appendConsoleEvent(ConsoleLevel.INFO, "Server JAR verified present.")
            }

            // Ensure EULA & server.properties exist automatically before launch (non-root)
            sshClient.exec("if [ ! -f \$HOME/MoonHost/servers/$safeDir/eula.txt ]; then printf '# Accepted by MoonHost user\\neula=true\\n' > \$HOME/MoonHost/servers/$safeDir/eula.txt; fi")
            val propsCheck = sshClient.exec("if [ -s \$HOME/MoonHost/servers/$safeDir/server.properties ]; then echo PROPS_OK; else echo PROPS_MISSING; fi", 10_000)
            if (propsCheck is SshResult.Success && propsCheck.data.contains("PROPS_MISSING")) {
                appendConsoleEvent(ConsoleLevel.INFO, "Missing server.properties — generating default configuration...")
                val defaultProps = ServerPropertiesCodec.apply(
                    "",
                    MinecraftServerProperties(
                        motd = "${server.name} — Hosted via MoonHost",
                        serverPort = server.serverPort.toInt(),
                        maxPlayers = server.maxPlayers.toInt().coerceAtLeast(1)
                    )
                )
                sshClient.writeTextFile("MoonHost/servers/${server.directoryName}/server.properties", defaultProps)
                _uiState.update { it.copy(serverPropertiesText = defaultProps) }
            }

            setServerPhase(server.id, ServerRuntimePhase.STARTING, "Launching JVM in tmux...")
            appendConsoleEvent(ConsoleLevel.INFO, "Acquiring device lease and launching supervisor start...")

            var leaseAcquired = false
            withServerLease(server.id, "START") { token ->
                leaseAcquired = true
                when (val res = sshClient.startServer(server.directoryName, token, server.ramMb.toInt())) {
                    is SshResult.Success -> {
                        val out = res.data.trim()
                        if (out.contains("STARTED:", ignoreCase = true) || out.contains("DUPLICATE_SERVER_RUNNING", ignoreCase = true)) {
                            repository.updateServerStatus(server.id, "RUNNING", verifiedNow = true)
                            setServerPhase(server.id, ServerRuntimePhase.RUNNING, out)
                            appendConsoleEvent(
                                ConsoleLevel.SUCCESS,
                                if (out.contains("DUPLICATE_SERVER_RUNNING")) {
                                    "Server '${server.name}' is already running in tmux session."
                                } else {
                                    "Server '${server.name}' launched ($out). Streaming logs/latest.log..."
                                }
                            )
                            _uiState.update { it.copy(statusBanner = "Started '${server.name}'. Opening live log stream...") }
                            startConsoleStream(server)
                        } else {
                            val friendly = friendlySupervisorMessage(out)
                            val errCode = if (out.contains("LOCK_BUSY", ignoreCase = true)) {
                                MoonHostErrorCode.DEVICE_LOCK_BUSY
                            } else {
                                MoonHostErrorCode.UNKNOWN_ERROR
                            }
                            appendConsoleEvent(ConsoleLevel.ERROR, "Start failed: $friendly ($out)")
                            setServerPhase(server.id, ServerRuntimePhase.ERROR, friendly)
                            _uiState.update {
                                it.copy(
                                    error = MoonHostError.fromCode(errCode, friendly),
                                    statusBanner = friendly
                                )
                            }
                        }
                    }
                    is SshResult.Failure -> {
                        appendConsoleEvent(ConsoleLevel.ERROR, "Start failed: ${res.error.description}")
                        setServerPhase(server.id, ServerRuntimePhase.ERROR, res.error.description)
                        _uiState.update { it.copy(error = res.error, statusBanner = "Start failed — see Console logs.") }
                    }
                    is SshResult.HostKeyPrompt -> {
                        setServerPhase(server.id, ServerRuntimePhase.ERROR, "SSH host key verification required.")
                        _uiState.update { it.copy(pendingHostKeyPrompt = res.decision) }
                    }
                }
            }
            if (!leaseAcquired) {
                val errMsg = _uiState.value.error?.description ?: "Failed to acquire server lease."
                appendConsoleEvent(ConsoleLevel.ERROR, "Lease error: $errMsg")
                setServerPhase(server.id, ServerRuntimePhase.ERROR, errMsg)
            }
        }
    }

    fun stopServer(server: ServerMetadata) {
        if (!sshClient.isConnected) {
            val msg = "Termux SSH is not connected. Cannot send stop signal."
            appendConsoleEvent(ConsoleLevel.ERROR, msg)
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, msg)) }
            return
        }
        viewModelScope.launch {
            setServerPhase(server.id, ServerRuntimePhase.STOPPING, "Sending graceful stop...")
            appendConsoleEvent(ConsoleLevel.INFO, "Stopping '${server.name}' gracefully...")
            withServerLease(server.id, "STOP") { token ->
                when (val res = sshClient.stopServer(server.directoryName, token)) {
                    is SshResult.Success -> {
                        val out = res.data.trim()
                        if (out.contains("STOPPED", ignoreCase = true)) {
                            repository.updateServerStatus(server.id, "STOPPED", verifiedNow = true)
                            setServerPhase(server.id, ServerRuntimePhase.IDLE, "")
                            appendConsoleEvent(ConsoleLevel.SUCCESS, "Server '${server.name}' stopped cleanly.")
                            _uiState.update { it.copy(statusBanner = "Stopped '${server.name}' gracefully.") }
                        } else {
                            val friendly = friendlySupervisorMessage(out)
                            val errCode = if (out.contains("LOCK_BUSY", ignoreCase = true)) {
                                MoonHostErrorCode.DEVICE_LOCK_BUSY
                            } else {
                                MoonHostErrorCode.UNKNOWN_ERROR
                            }
                            appendConsoleEvent(ConsoleLevel.ERROR, "Stop failed: $friendly ($out)")
                            setServerPhase(server.id, ServerRuntimePhase.ERROR, friendly)
                            _uiState.update {
                                it.copy(
                                    error = MoonHostError.fromCode(errCode, friendly),
                                    statusBanner = friendly
                                )
                            }
                        }
                    }
                    is SshResult.Failure -> {
                        appendConsoleEvent(ConsoleLevel.ERROR, "Stop failed: ${res.error.description}")
                        setServerPhase(server.id, ServerRuntimePhase.ERROR, res.error.description)
                        _uiState.update { it.copy(error = res.error) }
                    }
                    is SshResult.HostKeyPrompt -> {
                        setServerPhase(server.id, ServerRuntimePhase.ERROR, "SSH host key verification required.")
                        _uiState.update { it.copy(pendingHostKeyPrompt = res.decision) }
                    }
                }
            }
        }
    }

    fun restartServer(server: ServerMetadata) {
        if (!sshClient.isConnected) {
            val msg = "Termux SSH is not connected. Cannot restart server."
            appendConsoleEvent(ConsoleLevel.ERROR, msg)
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, msg)) }
            return
        }
        viewModelScope.launch {
            appendConsoleEvent(ConsoleLevel.INFO, "Restarting '${server.name}'...")
            setServerPhase(server.id, ServerRuntimePhase.STOPPING, "Stopping before restart...")
            var stopSucceeded = false
            withServerLease(server.id, "RESTART") { token ->
                when (val stopRes = sshClient.stopServer(server.directoryName, token)) {
                    is SshResult.Success -> {
                        val out = stopRes.data.trim()
                        if (out.contains("STOPPED", ignoreCase = true)) {
                            repository.updateServerStatus(server.id, "STOPPED", verifiedNow = true)
                            appendConsoleEvent(ConsoleLevel.INFO, "Stopped '${server.name}' — preparing restart...")
                            stopSucceeded = true
                        } else {
                            val friendly = friendlySupervisorMessage(out)
                            val errCode = if (out.contains("LOCK_BUSY", ignoreCase = true)) {
                                MoonHostErrorCode.DEVICE_LOCK_BUSY
                            } else {
                                MoonHostErrorCode.UNKNOWN_ERROR
                            }
                            appendConsoleEvent(ConsoleLevel.ERROR, "Restart aborted — stop failed: $friendly ($out)")
                            setServerPhase(server.id, ServerRuntimePhase.ERROR, friendly)
                            _uiState.update {
                                it.copy(
                                    error = MoonHostError.fromCode(errCode, friendly),
                                    statusBanner = friendly
                                )
                            }
                        }
                    }
                    is SshResult.Failure -> {
                        appendConsoleEvent(ConsoleLevel.ERROR, "Restart aborted — stop failed: ${stopRes.error.description}")
                        setServerPhase(server.id, ServerRuntimePhase.ERROR, stopRes.error.description)
                        _uiState.update { it.copy(error = stopRes.error, statusBanner = "Restart aborted — see Console logs.") }
                    }
                    is SshResult.HostKeyPrompt -> {
                        setServerPhase(server.id, ServerRuntimePhase.ERROR, "SSH host key verification required.")
                        _uiState.update { it.copy(pendingHostKeyPrompt = stopRes.decision) }
                    }
                }
            }
            if (!stopSucceeded) return@launch
            delay(800)
            startServer(server)
        }
    }

    private fun friendlySupervisorMessage(rawOutput: String): String {
        val out = rawOutput.trim()
        return when {
            out.contains("LOCK_BUSY", ignoreCase = true) ->
                "Another server action is finishing on Termux. Please wait a few seconds and try again."
            out.contains("SERVER_DIR_MISSING", ignoreCase = true) ->
                "Server folder is missing on Termux. Please press Start to rebuild or check Files."
            out.contains("INTERRUPTED_RESTORE_PENDING", ignoreCase = true) ->
                "An interrupted backup restore must be recovered before starting this server."
            out.contains("STALE_FENCING_TOKEN", ignoreCase = true) ->
                "Another device recently controlled this server. Reconnect and try again."
            out.isBlank() -> "No response from Termux supervisor."
            else -> out
        }
    }

    fun emergencyStopAllManaged() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            appendConsoleEvent(ConsoleLevel.WARN, "Emergency stop triggered for all MoonHost servers.")
            when (val res = sshClient.emergencyStopAllManaged()) {
                is SshResult.Success -> {
                    appendConsoleEvent(ConsoleLevel.SUCCESS, "All managed servers stopped.")
                    _uiState.update { it.copy(isLoading = false, serverPhases = emptyMap(), statusBanner = "Emergency stop completed for all MoonHost-managed servers.") }
                }
                is SshResult.Failure -> {
                    appendConsoleEvent(ConsoleLevel.ERROR, "Emergency stop failed: ${res.error.description}")
                    _uiState.update { it.copy(isLoading = false, error = res.error) }
                }
                is SshResult.HostKeyPrompt -> _uiState.update { it.copy(isLoading = false, pendingHostKeyPrompt = res.decision) }
            }
        }
    }

    fun sendConsoleCommand(server: ServerMetadata, command: String) {
        val cleaned = command.trim()
        if (cleaned.isEmpty()) return
        appendConsoleEvent(ConsoleLevel.CMD, "> $cleaned", source = "Command")
        viewModelScope.launch {
            prefsStore.addConsoleCommandHistory(cleaned)
            if (!sshClient.isConnected) {
                appendConsoleEvent(ConsoleLevel.ERROR, "Cannot send '$cleaned' — Termux SSH is disconnected.")
                return@launch
            }
            when (val res = sshClient.sendConsoleCommand(server.directoryName, cleaned)) {
                is SshResult.Success -> {
                    if (res.data.contains("NOT_RUNNING", ignoreCase = true)) {
                        appendConsoleEvent(ConsoleLevel.WARN, "Server '${server.name}' is not running; command not delivered.")
                    }
                }
                is SshResult.Failure -> appendConsoleEvent(ConsoleLevel.ERROR, "Command failed: ${res.error.description}")
                else -> Unit
            }
        }
    }

    fun clearConsole() {
        _uiState.update { it.copy(consoleEntries = emptyList(), consoleLines = emptyList()) }
    }

    fun clearCommandHistory() {
        viewModelScope.launch {
            prefsStore.clearConsoleCommandHistory()
            _uiState.update { it.copy(statusBanner = "Command history cleared.") }
        }
    }

    fun exportConsoleLogText(): String = ConsoleLogParser.formatForExport(_uiState.value.consoleEntries)

    fun startConsoleStream(server: ServerMetadata) {
        stopConsoleStream()
        if (!sshClient.isConnected) {
            appendConsoleEvent(ConsoleLevel.WARN, "Live log stream skipped: Termux SSH is disconnected.")
            return
        }
        _uiState.update { it.copy(isConsoleStreaming = true) }
        consoleJob = viewModelScope.launch {
            appendConsoleEvent(ConsoleLevel.INFO, "Attached to logs/latest.log stream for '${server.name}'.")
            sshClient.streamConsoleLines(server.directoryName).collect { line ->
                appendRawConsoleLine(line)
            }
            _uiState.update { it.copy(isConsoleStreaming = false) }
            appendConsoleEvent(ConsoleLevel.WARN, "Console stream ended.")
        }
    }

    fun stopConsoleStream() {
        consoleJob?.cancel()
        consoleJob = null
        _uiState.update { it.copy(isConsoleStreaming = false) }
    }

    // ---- Real Free Pinggy Tunnel (free.pinggy.io:443 — zero token/password/account) ----
    fun startPinggyTunnel(server: ServerMetadata) {
        if (!sshClient.isConnected) {
            val msg = "Connect Termux SSH first to start free.pinggy.io:443 tunnel."
            appendConsoleEvent(ConsoleLevel.ERROR, msg, source = "Tunnel")
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, msg)) }
            return
        }
        val port = server.serverPort.toInt().coerceIn(1, 65535)
        viewModelScope.launch {
            _uiState.update { it.copy(isTunnelBusy = true, error = null) }
            appendConsoleEvent(ConsoleLevel.INFO, "Starting Pinggy free TCP tunnel: ${FreeNetworkCatalog.pinggyCommand(port)}", source = "Tunnel")
            when (val res = sshClient.startPinggyTunnel(server.directoryName, port)) {
                is SshResult.Success -> {
                    var parsed = ConsoleLogParser.parsePinggyEndpoint(res.data)
                    if (parsed == null) {
                        appendConsoleEvent(ConsoleLevel.INFO, "Waiting for free.pinggy.io:443 to assign TCP address...", source = "Tunnel")
                        for (attempt in 1..6) {
                            delay(1500)
                            val poll = sshClient.fetchTunnelLog(server.directoryName)
                            if (poll is SshResult.Success) {
                                parsed = ConsoleLogParser.parsePinggyEndpoint(poll.data)
                                if (parsed != null) break
                            }
                        }
                    }
                    if (parsed != null) {
                        val endpoint = "${parsed.first}:${parsed.second}"
                        appendConsoleEvent(ConsoleLevel.SUCCESS, "Pinggy tunnel LIVE: $endpoint (no account/token, rotates ~60m).", source = "Tunnel")
                        _uiState.update {
                            it.copy(
                                isTunnelBusy = false,
                                isTunnelRunning = true,
                                activeTunnelAddress = endpoint,
                                statusBanner = "Pinggy LIVE: $endpoint"
                            )
                        }
                        repository.updateServerNetworkConfig(
                            serverId = server.id,
                            networkMode = ServerNetworkMode.PUBLIC_EXTERNAL_IP,
                            publicAddress = parsed.first,
                            publicPort = parsed.second,
                            externalRelayNote = "Pinggy free.pinggy.io:443 (no account/token)"
                        )
                    } else {
                        val cleanOut = ConsoleLogParser.stripAnsi(res.data).trim().take(240)
                        appendConsoleEvent(ConsoleLevel.WARN, "Tunnel started — address not printed yet. Output: $cleanOut", source = "Tunnel")
                        _uiState.update { it.copy(isTunnelBusy = false, isTunnelRunning = true, statusBanner = "Tunnel launched. Tap Refresh to read address.") }
                    }
                }
                is SshResult.Failure -> {
                    appendConsoleEvent(ConsoleLevel.ERROR, "Pinggy tunnel failed: ${res.error.description}", source = "Tunnel")
                    _uiState.update { it.copy(isTunnelBusy = false, isTunnelRunning = false, error = res.error) }
                }
                else -> _uiState.update { it.copy(isTunnelBusy = false) }
            }
        }
    }

    fun stopPinggyTunnel(server: ServerMetadata) {
        if (!sshClient.isConnected) return
        viewModelScope.launch {
            _uiState.update { it.copy(isTunnelBusy = true) }
            sshClient.stopPinggyTunnel(server.directoryName)
            appendConsoleEvent(ConsoleLevel.INFO, "Pinggy tunnel stopped for '${server.name}'.", source = "Tunnel")
            _uiState.update {
                it.copy(
                    isTunnelBusy = false,
                    isTunnelRunning = false,
                    activeTunnelAddress = "",
                    statusBanner = "Pinggy tunnel stopped."
                )
            }
        }
    }

    fun refreshTunnelStatus(server: ServerMetadata) {
        if (!sshClient.isConnected) return
        viewModelScope.launch {
            when (val res = sshClient.fetchTunnelLog(server.directoryName)) {
                is SshResult.Success -> {
                    val running = res.data.contains("TUN_RUNNING:1")
                    val parsed = ConsoleLogParser.parsePinggyEndpoint(res.data)
                    val addr = parsed?.let { "${it.first}:${it.second}" }.orEmpty()
                    _uiState.update { it.copy(isTunnelRunning = running, activeTunnelAddress = addr) }
                    if (addr.isNotBlank()) {
                        appendConsoleEvent(ConsoleLevel.INFO, "Active Pinggy endpoint: $addr", source = "Tunnel")
                    }
                }
                else -> Unit
            }
        }
    }

    // ---- SFTP Files & server.properties ----
    fun refreshRemoteFiles(serverId: String, subPath: String) {
        val srv = _uiState.value.servers.firstOrNull { it.id == serverId } ?: return
        viewModelScope.launch {
            when (val res = sshClient.listRemoteFiles(srv.directoryName, subPath)) {
                is SshResult.Success -> _uiState.update { it.copy(remoteFiles = res.data, currentFileSubPath = subPath) }
                is SshResult.Failure -> _uiState.update { it.copy(error = res.error) }
                else -> Unit
            }
        }
    }

    fun loadServerProperties(serverId: String) {
        val srv = _uiState.value.servers.firstOrNull { it.id == serverId } ?: return
        viewModelScope.launch {
            when (val res = sshClient.readTextFile("MoonHost/servers/${srv.directoryName}/server.properties")) {
                is SshResult.Success -> _uiState.update { it.copy(serverPropertiesText = res.data) }
                else -> Unit
            }
        }
    }

    fun saveServerProperties(server: ServerMetadata, newContent: String) {
        if (!sshClient.isConnected) {
            val msg = "Connect Termux SSH first before saving server.properties."
            appendConsoleEvent(ConsoleLevel.ERROR, msg)
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, msg)) }
            return
        }
        val normalized = newContent.replace("\r\n", "\n").replace("\r", "\n")
        val targetPath = "MoonHost/servers/${server.directoryName}/server.properties"
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingProperties = true, error = null) }
            when (val res = sshClient.writeTextFile(targetPath, normalized)) {
                is SshResult.Success -> {
                    val verifyRes = sshClient.readTextFile(targetPath)
                    val finalContent = if (verifyRes is SshResult.Success) {
                        verifyRes.data.replace("\r\n", "\n").replace("\r", "\n")
                    } else normalized
                    appendConsoleEvent(ConsoleLevel.SUCCESS, "Saved server.properties (${finalContent.toByteArray(Charsets.UTF_8).size} bytes) for '${server.name}'.")
                    _uiState.update {
                        it.copy(
                            isSavingProperties = false,
                            serverPropertiesText = finalContent,
                            statusBanner = "server.properties saved (${finalContent.toByteArray(Charsets.UTF_8).size} bytes)."
                        )
                    }
                }
                is SshResult.Failure -> {
                    appendConsoleEvent(ConsoleLevel.ERROR, "Failed saving server.properties: ${res.error.description}")
                    _uiState.update { it.copy(isSavingProperties = false, error = res.error) }
                }
                is SshResult.HostKeyPrompt -> {
                    _uiState.update { it.copy(isSavingProperties = false, pendingHostKeyPrompt = res.decision) }
                }
            }
        }
    }

    fun readRemoteTextFile(server: ServerMetadata, subPath: String, onLoaded: (String?) -> Unit) {
        if (!Validators.isValidPathInsideRoot("/MoonHost/servers/${server.directoryName}", subPath)) {
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid file path.")) }
            onLoaded(null)
            return
        }
        viewModelScope.launch {
            when (val res = sshClient.readTextFile("MoonHost/servers/${server.directoryName}/$subPath")) {
                is SshResult.Success -> onLoaded(res.data)
                is SshResult.Failure -> {
                    _uiState.update { it.copy(error = res.error) }
                    onLoaded(null)
                }
                else -> onLoaded(null)
            }
        }
    }

    fun saveRemoteTextFile(server: ServerMetadata, subPath: String, content: String) {
        if (!Validators.isValidPathInsideRoot("/MoonHost/servers/${server.directoryName}", subPath)) {
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid file path.")) }
            return
        }
        viewModelScope.launch {
            when (val res = sshClient.writeTextFile("MoonHost/servers/${server.directoryName}/$subPath", content)) {
                is SshResult.Success -> {
                    _uiState.update { it.copy(statusBanner = "Saved /$subPath") }
                    refreshRemoteFiles(server.id, _uiState.value.currentFileSubPath)
                }
                is SshResult.Failure -> _uiState.update { it.copy(error = res.error) }
                else -> Unit
            }
        }
    }

    fun createRemoteFolder(server: ServerMetadata, subPath: String) {
        viewModelScope.launch {
            when (val res = sshClient.createRemoteDirectory(server.directoryName, subPath)) {
                is SshResult.Success -> {
                    _uiState.update { it.copy(statusBanner = "Created folder /$subPath") }
                    refreshRemoteFiles(server.id, _uiState.value.currentFileSubPath)
                }
                is SshResult.Failure -> _uiState.update { it.copy(error = res.error) }
                else -> Unit
            }
        }
    }

    fun deleteRemoteEntry(server: ServerMetadata, subPath: String) {
        viewModelScope.launch {
            when (val res = sshClient.deleteRemoteEntry(server.directoryName, subPath)) {
                is SshResult.Success -> {
                    _uiState.update { it.copy(statusBanner = "Deleted /$subPath") }
                    refreshRemoteFiles(server.id, _uiState.value.currentFileSubPath)
                }
                is SshResult.Failure -> _uiState.update { it.copy(error = res.error) }
                else -> Unit
            }
        }
    }

    private fun sanitizeUploadSegment(raw: String, fallback: String): String {
        val cleaned = raw.trim().substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[\\r\\n\\t/\\\\:*?\"<>|]"), "_")
            .replace("..", "_")
            .trim()
            .take(120)
        return cleaned.ifBlank { fallback }
    }

    private fun resolveDisplayName(uri: Uri, fallback: String): String {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
    }

    /**
     * Mode 1: Upload a single file selected via SAF OpenDocument into ~/MoonHost/servers/<dir>/<subPath>/<name>.
     */
    fun uploadFileUri(server: ServerMetadata, subPath: String, uri: Uri) {
        if (!sshClient.isConnected) {
            val msg = "Connect Termux SSH first to upload files."
            appendConsoleEvent(ConsoleLevel.ERROR, msg, source = "Upload")
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, msg)) }
            return
        }
        val fileName = sanitizeUploadSegment(resolveDisplayName(uri, "uploaded_file"), "uploaded_file")
        val cleanSub = subPath.trim('/')
        val remoteRel = listOf("MoonHost/servers/${server.directoryName}", cleanSub, fileName)
            .filter { it.isNotEmpty() }.joinToString("/")
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingFiles = true, uploadProgressLabel = "Uploading $fileName...", error = null) }
            appendConsoleEvent(ConsoleLevel.INFO, "Uploading file '$fileName' to /$cleanSub...", source = "Upload")
            val res = withContext(Dispatchers.IO) {
                val stream = appContext.contentResolver.openInputStream(uri)
                    ?: return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.UNKNOWN_ERROR, "Cannot open selected file."))
                stream.use { sshClient.uploadLocalStream(remoteRel, it) }
            }
            when (res) {
                is SshResult.Success -> {
                    appendConsoleEvent(ConsoleLevel.SUCCESS, "Uploaded '$fileName' (${res.data} bytes).", source = "Upload")
                    _uiState.update { it.copy(isUploadingFiles = false, uploadProgressLabel = "", statusBanner = "Uploaded $fileName") }
                    refreshRemoteFiles(server.id, cleanSub)
                }
                is SshResult.Failure -> {
                    appendConsoleEvent(ConsoleLevel.ERROR, "Upload failed for '$fileName': ${res.error.description}", source = "Upload")
                    _uiState.update { it.copy(isUploadingFiles = false, uploadProgressLabel = "", error = res.error) }
                }
                else -> _uiState.update { it.copy(isUploadingFiles = false, uploadProgressLabel = "") }
            }
        }
    }

    /**
     * Mode 2: Recursively upload an entire folder picked via SAF OpenDocumentTree (zero extra permissions).
     */
    fun uploadFolderTreeUri(server: ServerMetadata, subPath: String, treeUri: Uri) {
        if (!sshClient.isConnected) {
            val msg = "Connect Termux SSH first to upload folders."
            appendConsoleEvent(ConsoleLevel.ERROR, msg, source = "Upload")
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, msg)) }
            return
        }
        val cleanSub = subPath.trim('/')
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingFiles = true, uploadProgressLabel = "Scanning folder...", error = null) }
            val result = withContext(Dispatchers.IO) {
                val resolver = appContext.contentResolver
                val rootDocId = runCatching { android.provider.DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
                    ?: return@withContext Result.failure<Int>(IllegalStateException("Invalid folder URI."))

                var rootName = "uploaded_folder"
                val rootDocUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
                runCatching {
                    resolver.query(rootDocUri, arrayOf(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) rootName = sanitizeUploadSegment(c.getString(0).orEmpty(), rootName)
                    }
                }

                val baseDest = listOf("MoonHost/servers/${server.directoryName}", cleanSub, rootName)
                    .filter { it.isNotEmpty() }.joinToString("/")
                sshClient.ensureRemoteDir(baseDest)

                var uploadedCount = 0
                val maxFiles = 300
                suspend fun walk(parentDocId: String, remoteDir: String) {
                    if (uploadedCount >= maxFiles) return
                    val childrenUri = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
                    val projection = arrayOf(
                        android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE
                    )
                    val children = mutableListOf<Triple<String, String, Boolean>>()
                    resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                        while (cursor.moveToNext()) {
                            val cid = cursor.getString(0) ?: continue
                            val cname = sanitizeUploadSegment(cursor.getString(1).orEmpty(), "item")
                            val mime = cursor.getString(2).orEmpty()
                            val isDir = mime == android.provider.DocumentsContract.Document.MIME_TYPE_DIR
                            children += Triple(cid, cname, isDir)
                        }
                    }
                    for ((cid, cname, isDir) in children) {
                        if (uploadedCount >= maxFiles) break
                        val targetPath = "$remoteDir/$cname"
                        if (isDir) {
                            sshClient.ensureRemoteDir(targetPath)
                            walk(cid, targetPath)
                        } else {
                            val fileUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, cid)
                            _uiState.update { it.copy(uploadProgressLabel = "Uploading ${uploadedCount + 1}: $cname") }
                            val stream = resolver.openInputStream(fileUri) ?: continue
                            val putRes = stream.use { sshClient.uploadLocalStream(targetPath, it) }
                            if (putRes is SshResult.Success) uploadedCount++
                        }
                    }
                }
                walk(rootDocId, baseDest)
                Result.success(uploadedCount)
            }
            result.onSuccess { count ->
                appendConsoleEvent(ConsoleLevel.SUCCESS, "Folder upload complete: $count file(s) uploaded.", source = "Upload")
                _uiState.update { it.copy(isUploadingFiles = false, uploadProgressLabel = "", statusBanner = "Uploaded $count file(s) from folder.") }
                refreshRemoteFiles(server.id, cleanSub)
            }.onFailure { err ->
                appendConsoleEvent(ConsoleLevel.ERROR, "Folder upload failed: ${err.message}", source = "Upload")
                _uiState.update {
                    it.copy(
                        isUploadingFiles = false,
                        uploadProgressLabel = "",
                        error = MoonHostError.fromCode(MoonHostErrorCode.UNKNOWN_ERROR, err.message)
                    )
                }
            }
        }
    }

    /**
     * Mode 3: Upload a .zip archive, verify Zip-Slip safety, auto-extract into the current server folder
     * inside Termux (non-root), and remove the temporary ZIP.
     */
    fun uploadAndExtractZipUri(server: ServerMetadata, subPath: String, uri: Uri) {
        if (!sshClient.isConnected) {
            val msg = "Connect Termux SSH first to upload & extract ZIP archives."
            appendConsoleEvent(ConsoleLevel.ERROR, msg, source = "Upload")
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, msg)) }
            return
        }
        val rawName = sanitizeUploadSegment(resolveDisplayName(uri, "archive.zip"), "archive.zip")
        val zipName = if (rawName.endsWith(".zip", true)) rawName else "$rawName.zip"
        val tempZipName = "up_${System.currentTimeMillis()}_$zipName"
        val cleanSub = subPath.trim('/')
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingFiles = true, uploadProgressLabel = "Validating $zipName...", error = null) }
            appendConsoleEvent(ConsoleLevel.INFO, "Validating ZIP safety for '$zipName'...", source = "Upload")

            val check = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        ZipSafety.analyzeZipStream(stream)
                    } ?: error("Cannot open selected ZIP file.")
                }
            }
            val report = check.getOrNull()
            if (check.isFailure || report == null) {
                val msg = check.exceptionOrNull()?.message ?: "Invalid ZIP archive."
                appendConsoleEvent(ConsoleLevel.ERROR, "ZIP check failed: $msg", source = "Upload")
                _uiState.update {
                    it.copy(
                        isUploadingFiles = false,
                        uploadProgressLabel = "",
                        error = MoonHostError.fromCode(MoonHostErrorCode.ZIP_INVALID, msg)
                    )
                }
                return@launch
            }
            if (!report.isValidZip || report.blockedUnsafeEntries.isNotEmpty()) {
                val warning = report.blockedUnsafeEntries.firstOrNull()
                    ?: report.warnings.firstOrNull()
                    ?: "Archive contains unsafe paths (Zip-Slip) or is not a valid ZIP."
                appendConsoleEvent(ConsoleLevel.ERROR, "ZIP blocked for safety: $warning", source = "Upload")
                _uiState.update {
                    it.copy(
                        isUploadingFiles = false,
                        uploadProgressLabel = "",
                        error = MoonHostError.fromCode(MoonHostErrorCode.ZIP_INVALID, warning)
                    )
                }
                return@launch
            }

            _uiState.update { it.copy(uploadProgressLabel = "Uploading $zipName...") }
            appendConsoleEvent(ConsoleLevel.INFO, "Uploading '$zipName' to MoonHost/temp/...", source = "Upload")
            val uploadRes = withContext(Dispatchers.IO) {
                val stream = appContext.contentResolver.openInputStream(uri)
                    ?: return@withContext SshResult.Failure(MoonHostError.fromCode(MoonHostErrorCode.UNKNOWN_ERROR, "Cannot reopen ZIP file."))
                stream.use { sshClient.uploadLocalStream("MoonHost/temp/$tempZipName", it) }
            }
            if (uploadRes !is SshResult.Success) {
                val err = (uploadRes as? SshResult.Failure)?.error ?: MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED)
                appendConsoleEvent(ConsoleLevel.ERROR, "ZIP upload failed: ${err.description}", source = "Upload")
                _uiState.update { it.copy(isUploadingFiles = false, uploadProgressLabel = "", error = err) }
                return@launch
            }

            _uiState.update { it.copy(uploadProgressLabel = "Extracting $zipName...") }
            appendConsoleEvent(ConsoleLevel.INFO, "Auto-extracting '$zipName' into /$cleanSub (non-root)...", source = "Upload")
            when (val extRes = sshClient.extractUploadedZip(server.directoryName, cleanSub, tempZipName)) {
                is SshResult.Success -> {
                    appendConsoleEvent(ConsoleLevel.SUCCESS, "Extracted '$zipName' into /$cleanSub and removed temp archive.", source = "Upload")
                    _uiState.update { it.copy(isUploadingFiles = false, uploadProgressLabel = "", statusBanner = "Extracted $zipName") }
                    refreshRemoteFiles(server.id, cleanSub)
                }
                is SshResult.Failure -> {
                    appendConsoleEvent(ConsoleLevel.ERROR, "Extract failed: ${extRes.error.description}", source = "Upload")
                    _uiState.update { it.copy(isUploadingFiles = false, uploadProgressLabel = "", error = extRes.error) }
                }
                else -> _uiState.update { it.copy(isUploadingFiles = false, uploadProgressLabel = "") }
            }
        }
    }

    fun switchServerSoftwareAndVersion(
        server: ServerMetadata,
        softwareId: String,
        mcVersion: String,
        customJarUrl: String,
        backupFirst: Boolean
    ) {
        if (!sshClient.isConnected) {
            _uiState.update {
                it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, "Connect Termux SSH first to switch server software/version."))
            }
            return
        }
        viewModelScope.launch {
            withServerLease(server.id, "SWITCH_VERSION") { token ->
                _uiState.update { it.copy(isLoading = true, error = null) }
                TransferForegroundService.startSafely(appContext, "Switching to $softwareId $mcVersion", "Updating ${server.name}...")
                try {
                    if (server.lastKnownStatus == "RUNNING") {
                        sshClient.stopServer(server.directoryName, token)
                        repository.updateServerStatus(server.id, "STOPPED", verifiedNow = true)
                    }
                    if (backupFirst) {
                        val arc = "pre_switch_${server.directoryName}_${System.currentTimeMillis() / 1000}.tar.gz"
                        val bkp = sshClient.createBackupBlocking(server.directoryName, token, arc)
                        if (bkp !is SshResult.Success || !bkp.data.contains("BACKUP_OK|")) {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    error = MoonHostError.fromCode(MoonHostErrorCode.BACKUP_FAILED, "Backup failed before version switch; server unchanged.")
                                )
                            }
                            return@withServerLease
                        }
                    }
                    val urlRes = MinecraftSoftwareCatalog.resolveSingleJarDownloadUrl(softwareId, mcVersion, customJarUrl.ifBlank { null })
                    if (urlRes.isFailure) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = MoonHostError.fromCode(MoonHostErrorCode.SOFTWARE_DOWNLOAD_FAILED, urlRes.exceptionOrNull()?.message)
                            )
                        }
                        return@withServerLease
                    }
                    val dlRes = sshClient.installSingleServerJar(server.directoryName, softwareId, mcVersion, urlRes.getOrThrow())
                    if (dlRes !is SshResult.Success || !dlRes.data.contains("SINGLE_JAR_OK")) {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                error = MoonHostError.fromCode(
                                    MoonHostErrorCode.SOFTWARE_DOWNLOAD_FAILED,
                                    (dlRes as? SshResult.Failure)?.error?.description ?: "Failed to download selected JAR."
                                )
                            )
                        }
                        return@withServerLease
                    }
                    val newJava = MinecraftSoftwareCatalog.recommendedJavaMajor(mcVersion).toLong()
                    repository.updateServerSoftwareAndVersion(server.id, softwareId, mcVersion, newJava)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            statusBanner = "Updated '${server.name}' to $softwareId $mcVersion (Java $newJava)."
                        )
                    }
                } finally {
                    TransferForegroundService.stopSafely(appContext)
                }
            }
        }
    }

    fun resetOrCreateWorld(
        server: ServerMetadata,
        worldFolder: String,
        worldType: String,
        seed: String,
        backupFirst: Boolean
    ) {
        if (!sshClient.isConnected) {
            _uiState.update {
                it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, "Connect Termux SSH first to reset or generate worlds."))
            }
            return
        }
        val cleanFolder = worldFolder.trim()
        if (!Validators.isValidWorldFolderName(cleanFolder)) {
            _uiState.update {
                it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "Invalid world folder name (use letters, numbers, _ or -)."))
            }
            return
        }
        viewModelScope.launch {
            withServerLease(server.id, "WORLD_RESET") { token ->
                _uiState.update { it.copy(isLoading = true, error = null) }
                if (server.lastKnownStatus == "RUNNING") {
                    sshClient.stopServer(server.directoryName, token)
                    repository.updateServerStatus(server.id, "STOPPED", verifiedNow = true)
                }
                if (backupFirst) {
                    val arc = "pre_world_${cleanFolder}_${System.currentTimeMillis() / 1000}.tar.gz"
                    sshClient.createBackupBlocking(server.directoryName, token, arc)
                }
                val delRes = sshClient.deleteWorldFolder(server.directoryName, cleanFolder)
                if (delRes is SshResult.Failure) {
                    _uiState.update { it.copy(isLoading = false, error = delRes.error) }
                    return@withServerLease
                }
                val existingRaw = _uiState.value.serverPropertiesText
                val currentProps = ServerPropertiesCodec.parse(existingRaw)
                val updatedProps = currentProps.copy(
                    levelName = if (cleanFolder !in setOf("world_nether", "world_the_end")) cleanFolder else currentProps.levelName,
                    levelType = worldType,
                    levelSeed = seed.ifBlank { currentProps.levelSeed }
                )
                val serialized = ServerPropertiesCodec.apply(existingRaw, updatedProps)
                sshClient.writeTextFile("MoonHost/servers/${server.directoryName}/server.properties", serialized)
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        serverPropertiesText = serialized,
                        statusBanner = "World '$cleanFolder' cleared and configured ($worldType). Start server to generate."
                    )
                }
            }
        }
    }

    fun updateServerMapUrl(serverId: String, url: String) {
        viewModelScope.launch {
            prefsStore.setServerMapUrl(serverId, url)
            _uiState.update { it.copy(statusBanner = if (url.isBlank()) "Live map URL cleared." else "Live map URL saved.") }
        }
    }

    // ---- Backups & Termux Scheduler ----
    fun refreshRemoteBackups(serverId: String) {
        val srv = _uiState.value.servers.firstOrNull { it.id == serverId } ?: return
        viewModelScope.launch {
            when (val res = sshClient.listRemoteBackups(srv.directoryName)) {
                is SshResult.Success -> _uiState.update { it.copy(remoteBackups = res.data) }
                else -> Unit
            }
        }
    }

    fun triggerBackup(server: ServerMetadata, destination: BackupDestination = BackupDestination.DEVICE) {
        if (destination == BackupDestination.GOOGLE_DRIVE) {
            prepareGoogleDriveBackup(server, deleteServerAfterSave = false)
            return
        }
        val archiveName = "backup_${server.directoryName}_${System.currentTimeMillis() / 1000}.tar.gz"
        viewModelScope.launch {
            withServerLease(server.id, "BACKUP") { token ->
                TransferForegroundService.startSafely(appContext, "Backing up ${server.name}", "Running independent Termux coordinator...")
                try {
                    when (val res = sshClient.startDetachedBackup(server.directoryName, token, archiveName)) {
                        is SshResult.Success -> {
                            repository.saveBackupMetadata(
                                BackupMetadata(
                                    serverId = server.id,
                                    archiveName = archiveName,
                                    scheduleType = BackupScheduleType.OFF.name,
                                    status = "COMPLETE",
                                    minecraftVersion = server.minecraftVersion,
                                    software = server.software,
                                    storageLocation = BackupDestination.DEVICE.storageLocation
                                )
                            )
                            _uiState.update { it.copy(statusBanner = "Detached backup started on Termux ($archiveName). save-on trap protected.") }
                        }
                        is SshResult.Failure -> _uiState.update { it.copy(error = res.error) }
                        else -> Unit
                    }
                } finally {
                    TransferForegroundService.stopSafely(appContext)
                }
            }
        }
    }

    private fun prepareGoogleDriveBackup(server: ServerMetadata, deleteServerAfterSave: Boolean) {
        if (!sshClient.isConnected) {
            _uiState.update {
                it.copy(
                    error = MoonHostError.fromCode(
                        MoonHostErrorCode.SSH_CONNECTION_FAILED,
                        "Connect Termux SSH first to create and export a backup to Google Drive."
                    )
                )
            }
            return
        }
        val archiveName = "drive_${server.directoryName}_${System.currentTimeMillis() / 1000}.tar.gz"
        viewModelScope.launch {
            withServerLease(server.id, "BACKUP_DRIVE") { token ->
                _uiState.update { it.copy(isBackingUpToDrive = true, error = null) }
                TransferForegroundService.startSafely(appContext, "Preparing Drive Backup", "Archiving ${server.name} on Termux...")
                try {
                    val bkpRes = sshClient.createBackupBlocking(server.directoryName, token, archiveName)
                    if (bkpRes !is SshResult.Success || !bkpRes.data.contains("BACKUP_OK|")) {
                        val msg = (bkpRes as? SshResult.Failure)?.error?.description ?: "Backup creation failed on Termux."
                        _uiState.update { it.copy(isBackingUpToDrive = false, error = MoonHostError.fromCode(MoonHostErrorCode.UNKNOWN_ERROR, msg)) }
                        return@withServerLease
                    }
                    val (verifiedName, verifiedSize, verifiedSha) = parseBackupOk(bkpRes.data, archiveName)
                    val cacheFile = File(appContext.cacheDir, "drive_exports/$verifiedName")
                    val dlRes = sshClient.downloadBackupFile(server.directoryName, verifiedName, cacheFile)
                    when (dlRes) {
                        is SshResult.Success -> {
                            _uiState.update {
                                it.copy(
                                    isBackingUpToDrive = false,
                                    pendingDriveExport = PendingDriveExport(
                                        server = server,
                                        archiveName = verifiedName,
                                        localFile = cacheFile,
                                        sizeBytes = cacheFile.length().takeIf { len -> len > 0L } ?: verifiedSize,
                                        sha256 = verifiedSha,
                                        deleteServerAfterSave = deleteServerAfterSave
                                    )
                                )
                            }
                        }
                        is SshResult.Failure -> {
                            _uiState.update { it.copy(isBackingUpToDrive = false, error = dlRes.error) }
                        }
                        else -> _uiState.update { it.copy(isBackingUpToDrive = false) }
                    }
                } finally {
                    TransferForegroundService.stopSafely(appContext)
                }
            }
        }
    }

    fun completeDriveExport(destinationUri: Uri?) {
        val pending = _uiState.value.pendingDriveExport ?: return
        _uiState.update { it.copy(pendingDriveExport = null) }
        viewModelScope.launch {
            if (destinationUri == null) {
                runCatching { pending.localFile.delete() }
                _uiState.update {
                    it.copy(
                        statusBanner = if (pending.deleteServerAfterSave) {
                            "Google Drive save cancelled — server '${pending.server.name}' was kept safe."
                        } else {
                            "Google Drive backup cancelled."
                        }
                    )
                }
                return@launch
            }
            val writeResult = withContext(Dispatchers.IO) {
                runCatching {
                    val out = appContext.contentResolver.openOutputStream(destinationUri)
                        ?: error("Unable to open selected Google Drive destination.")
                    var bytesWritten = 0L
                    pending.localFile.inputStream().use { input ->
                        out.use { stream ->
                            val buf = ByteArray(16_384)
                            while (true) {
                                val r = input.read(buf)
                                if (r == -1) break
                                stream.write(buf, 0, r)
                                bytesWritten += r
                            }
                            stream.flush()
                        }
                    }
                    if (bytesWritten <= 0L) error("No bytes written to destination.")
                    bytesWritten
                }
            }
            runCatching { pending.localFile.delete() }
            writeResult.onSuccess { written ->
                val isDriveAuthority = destinationUri.authority?.contains("docs.storage", ignoreCase = true) == true ||
                    destinationUri.authority?.contains("drive", ignoreCase = true) == true
                repository.saveBackupMetadata(
                    BackupMetadata(
                        serverId = pending.server.id,
                        archiveName = pending.archiveName,
                        sizeBytes = written,
                        sha256 = pending.sha256,
                        scheduleType = BackupScheduleType.OFF.name,
                        status = "COMPLETE",
                        minecraftVersion = pending.server.minecraftVersion,
                        software = pending.server.software,
                        storageLocation = BackupDestination.GOOGLE_DRIVE.storageLocation,
                        driveFileRef = destinationUri.authority?.take(256)
                    )
                )
                if (pending.deleteServerAfterSave) {
                    executeServerDelete(pending.server)
                } else {
                    _uiState.update {
                        it.copy(
                            statusBanner = "Backup saved to ${if (isDriveAuthority) "Google Drive" else "selected storage"} (${pending.archiveName})."
                        )
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        error = MoonHostError.fromCode(
                            MoonHostErrorCode.UNKNOWN_ERROR,
                            "Drive backup failed (server NOT deleted): ${err.message}"
                        )
                    )
                }
            }
        }
    }

    private fun parseBackupOk(output: String, fallbackName: String): Triple<String, Long, String?> {
        val line = output.lines().firstOrNull { it.startsWith("BACKUP_OK|") } ?: return Triple(fallbackName, 0L, null)
        val parts = line.split('|')
        val name = parts.getOrNull(1)?.takeIf { Validators.isValidArchiveName(it) } ?: fallbackName
        val size = parts.getOrNull(2)?.toLongOrNull() ?: 0L
        val sha = parts.getOrNull(3)?.take(64)?.ifBlank { null }
        return Triple(name, size, sha)
    }

    fun restoreBackup(server: ServerMetadata, archiveName: String) {
        viewModelScope.launch {
            withServerLease(server.id, "RESTORE") { token ->
                when (val res = sshClient.startDetachedRestore(server.directoryName, archiveName, token)) {
                    is SshResult.Success -> _uiState.update { it.copy(statusBanner = "Restore result: ${res.data}") }
                    is SshResult.Failure -> _uiState.update { it.copy(error = res.error) }
                    else -> Unit
                }
            }
        }
    }

    fun updateBackupSchedule(server: ServerMetadata, schedule: BackupScheduleType) {
        viewModelScope.launch {
            repository.updateProfilePreferences(mapOf("autoBackupDefaultInterval" to schedule.name))
            if (sshClient.isConnected) {
                sshClient.installBackupSchedule(server.directoryName, schedule.intervalSeconds)
                _uiState.update { it.copy(statusBanner = "Termux schedule updated: ${schedule.label}.") }
            } else {
                _uiState.update { it.copy(statusBanner = "Saved preferred schedule (${schedule.label}). Connect Termux to sync cron/scheduler.") }
            }
        }
    }

    fun runSchedulerNow() {
        viewModelScope.launch {
            when (val res = sshClient.runSchedulerTick()) {
                is SshResult.Success -> _uiState.update { it.copy(statusBanner = "Scheduler checked: ${res.data}") }
                is SshResult.Failure -> _uiState.update { it.copy(error = res.error) }
                else -> Unit
            }
        }
    }

    // ---- Software Catalog & Mod/Plugin Resolver ----
    fun fetchSoftwareVersions(softwareId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingVersions = true, softwareVersions = emptyList()) }
            val result = MinecraftSoftwareCatalog.fetchVersions(softwareId)
            result.onSuccess { list ->
                _uiState.update { it.copy(isFetchingVersions = false, softwareVersions = list) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isFetchingVersions = false,
                        error = MoonHostError.fromCode(MoonHostErrorCode.SOFTWARE_DOWNLOAD_FAILED, err.message)
                    )
                }
            }
        }
    }

    fun searchAddons(
        query: String,
        targetSoftware: String,
        targetMcVersion: String,
        isPluginTab: Boolean
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingAddons = true, addonError = null) }
            when (val res = ModPluginResolver.searchModrinth(query, targetSoftware, targetMcVersion, isPluginTab)) {
                is ModrinthSearchResult.Success -> {
                    _uiState.update { it.copy(isSearchingAddons = false, addonSearchResults = res.items) }
                }
                is ModrinthSearchResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSearchingAddons = false,
                            addonError = MoonHostError(
                                MoonHostErrorCode.NETWORK_ERROR,
                                "Modrinth Search Failed",
                                res.message,
                                "Check internet connection or paste a direct HTTPS link.",
                                retryable = true
                            )
                        )
                    }
                }
            }
        }
    }

    fun installModrinthProject(
        server: ServerMetadata,
        item: ModrinthSearchItem,
        isPluginTab: Boolean
    ) {
        if (!sshClient.isConnected) {
            val msg = "Connect Termux SSH first to install '${item.title}'."
            appendConsoleEvent(ConsoleLevel.ERROR, msg, source = "Addons")
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, msg)) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(installingAddonKey = item.slug, addonError = null) }
            appendConsoleEvent(ConsoleLevel.INFO, "Resolving best version for '${item.title}' (${server.software} ${server.minecraftVersion})...", source = "Addons")
            val versionRes = ModPluginResolver.resolveModrinthBestVersion(item.slug, server.software, server.minecraftVersion, isPluginTab)
            if (versionRes.isFailure) {
                val msg = versionRes.exceptionOrNull()?.message ?: "No compatible file found."
                appendConsoleEvent(ConsoleLevel.ERROR, "Failed resolving '${item.title}': $msg", source = "Addons")
                _uiState.update {
                    it.copy(
                        installingAddonKey = null,
                        addonError = MoonHostError(MoonHostErrorCode.UNKNOWN_ERROR, "Install Failed", msg, "Try another version or paste a direct JAR link.")
                    )
                }
                return@launch
            }
            installResolvedAddonInternal(server, versionRes.getOrThrow(), isPluginTab, item.slug)
        }
    }

    fun installResolvedAddon(server: ServerMetadata, file: ResolvedAddonFile, isPluginTab: Boolean) {
        if (!sshClient.isConnected) {
            val msg = "Connect Termux SSH first to install '${file.fileName}'."
            appendConsoleEvent(ConsoleLevel.ERROR, msg, source = "Addons")
            _uiState.update { it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.SSH_CONNECTION_FAILED, msg)) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(installingAddonKey = file.downloadUrl, addonError = null) }
            installResolvedAddonInternal(server, file, isPluginTab, file.downloadUrl)
        }
    }

    private suspend fun installResolvedAddonInternal(
        server: ServerMetadata,
        file: ResolvedAddonFile,
        isPluginTab: Boolean,
        busyKey: String
    ) {
        val folder = if (isPluginTab) "plugins" else "mods"
        appendConsoleEvent(ConsoleLevel.INFO, "Downloading '${file.fileName}' into $folder/ via Termux curl (non-root)...", source = "Addons")
        when (val res = sshClient.installAddonJarToServer(server.directoryName, folder, file.fileName, file.downloadUrl)) {
            is SshResult.Success -> {
                if (res.data.contains("ADDON_INSTALL_OK")) {
                    appendConsoleEvent(ConsoleLevel.SUCCESS, "Installed '${file.fileName}' into $folder/. Restart server to load.", source = "Addons")
                    _uiState.update {
                        it.copy(
                            installingAddonKey = null,
                            statusBanner = "Installed ${file.fileName} into $folder/!"
                        )
                    }
                } else {
                    appendConsoleEvent(ConsoleLevel.ERROR, "Addon download returned: ${res.data}", source = "Addons")
                    _uiState.update { it.copy(installingAddonKey = null, error = MoonHostError.fromCode(MoonHostErrorCode.UNKNOWN_ERROR, res.data)) }
                }
            }
            is SshResult.Failure -> {
                appendConsoleEvent(ConsoleLevel.ERROR, "Addon download failed: ${res.error.description}", source = "Addons")
                _uiState.update { it.copy(installingAddonKey = null, error = res.error) }
            }
            else -> _uiState.update { if (it.installingAddonKey == busyKey) it.copy(installingAddonKey = null) else it }
        }
    }

    fun resolveAddonUrl(rawUrl: String, targetSoftware: String, targetMcVersion: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingAddon = true, addonError = null, resolvedAddons = emptyList()) }
            when (val res = ModPluginResolver.resolve(rawUrl, targetSoftware, targetMcVersion)) {
                is AddonResolveResult.Success -> _uiState.update { it.copy(isResolvingAddon = false, resolvedAddons = res.files) }
                is AddonResolveResult.Error -> _uiState.update {
                    it.copy(
                        isResolvingAddon = false,
                        addonError = MoonHostError(MoonHostErrorCode.UNSUPPORTED_SOURCE_URL, res.title, res.message, res.suggestion, retryable = true)
                    )
                }
            }
        }
    }

    // ---- SAF & URL ZIP Server Importer ----
    fun analyzeLocalZipUri(uri: Uri, label: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingImport = true, importReport = null, importSourceLabel = label) }
            val report = withContext(Dispatchers.IO) {
                runCatching {
                    appContext.contentResolver.openInputStream(uri)?.use { stream ->
                        ZipSafety.analyzeZipStream(stream)
                    } ?: error("Cannot open selected archive.")
                }
            }
            report.onSuccess { r ->
                _uiState.update { it.copy(isAnalyzingImport = false, importReport = r) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isAnalyzingImport = false, error = MoonHostError.fromCode(MoonHostErrorCode.ZIP_INVALID, err.message))
                }
            }
        }
    }

    fun analyzeRemoteZipUrl(rawUrl: String, allowExplicitLocalLan: Boolean) {
        val converted = if (!allowExplicitLocalLan) ModPluginResolver.convertGitHubBlobToRaw(rawUrl) else rawUrl.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzingImport = true, importReport = null, importSourceLabel = converted) }
            TransferForegroundService.startSafely(appContext, "Analyzing Server Archive", "Streaming safely with byte cap...")
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val validUrl = SecureUrlValidator.validateHttpsUrl(converted, allowExplicitLocalLan)
                    val client = if (allowExplicitLocalLan) {
                        okhttp3.OkHttpClient()
                    } else {
                        SecureUrlValidator.createHardenedPublicClient("MoonHost-Importer/1.0.0")
                    }
                    val req = Request.Builder().url(validUrl).get().build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code} downloading archive.")
                        val bodyStream = resp.body?.byteStream() ?: error("Empty archive stream.")
                        val limited = SecureUrlValidator.limitedInputStream(bodyStream, 250L * 1024L * 1024L)
                        val bytes = limited.readBytes()
                        ZipSafety.analyzeZipStream(ByteArrayInputStream(bytes))
                    }
                }
            }
            TransferForegroundService.stopSafely(appContext)
            result.onSuccess { r ->
                _uiState.update { it.copy(isAnalyzingImport = false, importReport = r) }
            }.onFailure { err ->
                val code = when (err) {
                    is com.example.core.security.UnsafeUrlException -> MoonHostErrorCode.UNSAFE_URL_BLOCKED
                    is com.example.core.security.DownloadSizeExceededException -> MoonHostErrorCode.DOWNLOAD_SIZE_EXCEEDED
                    else -> MoonHostErrorCode.ZIP_INVALID
                }
                _uiState.update { it.copy(isAnalyzingImport = false, error = MoonHostError.fromCode(code, err.message)) }
            }
        }
    }

    fun clearImportReport() = _uiState.update { it.copy(importReport = null, importSourceLabel = "") }

    fun confirmImportAsServer(report: ZipAnalysisReport, displayName: String) {
        val soft = when {
            report.detectedSoftware.contains("Paper", true) -> "PAPER"
            report.detectedSoftware.contains("Fabric", true) -> "FABRIC"
            report.detectedSoftware.contains("Forge", true) -> "FORGE"
            report.detectedSoftware.contains("Spigot", true) -> "SPIGOT"
            else -> "PAPER"
        }
        createServer(
            name = displayName.ifBlank { "Imported Server" },
            softwareId = soft,
            mcVersion = "1.21.4",
            ramMb = 2048,
            port = 25565,
            eulaAccepted = true
        )
        clearImportReport()
    }

    // ---- Emergency & Diagnostics ----
    fun clearCachedDiagnostics() {
        _uiState.update {
            it.copy(
                consoleLines = emptyList(),
                consoleEntries = emptyList(),
                resolvedAddons = emptyList(),
                importReport = null,
                statusBanner = "Local diagnostics & analyzer caches cleared. Server worlds untouched."
            )
        }
    }

    // ---- Lease Helper with 25s Heartbeat Renewal & Guaranteed Release ----
    private suspend fun withServerLease(serverId: String, operation: String, block: suspend (Long) -> Unit) {
        val deviceId = _uiState.value.activeDeviceId.ifBlank { prefsStore.getOrCreateDeviceId() }
        val leaseRes = repository.acquireServerLease(serverId, deviceId, operation)
        if (leaseRes.isFailure) {
            val msg = leaseRes.exceptionOrNull()?.message.orEmpty()
            val code = if (msg.contains("DEVICE_LOCK_BUSY")) MoonHostErrorCode.DEVICE_LOCK_BUSY else MoonHostErrorCode.STALE_FENCING_TOKEN
            _uiState.update { it.copy(error = MoonHostError.fromCode(code, msg)) }
            return
        }
        val lease = leaseRes.getOrThrow()
        activeLeaseToken = lease.fencingToken
        activeLeaseServerId = serverId
        leaseHeartbeatJob?.cancel()
        leaseHeartbeatJob = viewModelScope.launch {
            while (true) {
                delay(25_000L)
                val renew = repository.renewServerLease(serverId, deviceId, lease.fencingToken)
                if (renew.isFailure) break
            }
        }
        try {
            block(lease.fencingToken)
        } finally {
            leaseHeartbeatJob?.cancel()
            leaseHeartbeatJob = null
            repository.releaseServerLease(serverId, deviceId, lease.fencingToken)
            if (activeLeaseServerId == serverId && activeLeaseToken == lease.fencingToken) {
                activeLeaseServerId = null
                activeLeaseToken = 0L
            }
        }
    }

    override fun onCleared() {
        stopConsoleStream()
        leaseHeartbeatJob?.cancel()
        sshClient.disconnect()
        super.onCleared()
    }

    companion object {
        fun factory(context: Context): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val appCtx = context.applicationContext
                val prefs = LocalPreferencesStore(appCtx)
                val repo = MoonHostRepository(appCtx)
                val ssh = TermuxSshClient(prefs)
                return MoonHostViewModel(appCtx, prefs, repo, ssh) as T
            }
        }
    }
}
