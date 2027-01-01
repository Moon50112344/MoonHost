package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.common.MoonHostError
import com.example.core.common.MoonHostErrorCode
import com.example.core.common.Validators
import com.example.core.data.AuthBackendResult
import com.example.core.data.AuthManager
import com.example.core.data.AuthOtpBackendClient
import com.example.core.data.BackupMetadata
import com.example.core.data.BackupScheduleType
import com.example.core.data.DeviceRecord
import com.example.core.data.LocalAppPreferences
import com.example.core.data.LocalPreferencesStore
import com.example.core.data.MoonHostRepository
import com.example.core.data.OtpChallenge
import com.example.core.data.PinnedHostKey
import com.example.core.data.ServerMetadata
import com.example.core.data.SshAuthMethod
import com.example.core.data.SyncMode
import com.example.core.data.TermuxConnectionProfile
import com.example.core.data.UserProfile
import com.example.core.network.AddonResolveResult
import com.example.core.network.MinecraftSlpClient
import com.example.core.network.MinecraftSoftwareCatalog
import com.example.core.network.ModPluginResolver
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
    val consoleLines: List<String> = emptyList(),
    val isConsoleStreaming: Boolean = false,
    val remoteFiles: List<RemoteFileEntry> = emptyList(),
    val currentFileSubPath: String = "",
    val remoteBackups: List<RemoteFileEntry> = emptyList(),
    val serverPropertiesText: String = "",
    val softwareVersions: List<SoftwareVersionOption> = emptyList(),
    val isFetchingVersions: Boolean = false,
    val resolvedAddons: List<ResolvedAddonFile> = emptyList(),
    val addonError: MoonHostError? = null,
    val isResolvingAddon: Boolean = false,
    val importReport: ZipAnalysisReport? = null,
    val importSourceLabel: String = "",
    val isAnalyzingImport: Boolean = false,
    val otpChallenge: OtpChallenge? = null,
    val error: MoonHostError? = null,
    val statusBanner: String? = null
) {
    val activeConnection: TermuxConnectionProfile?
        get() = localPrefs.connections.firstOrNull { it.id == localPrefs.activeConnectionId }
            ?: localPrefs.connections.firstOrNull()
    val activeServer: ServerMetadata?
        get() = servers.firstOrNull { it.id == activeServerId }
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

    // ---- Real Minecraft Server List Ping (separate from SSH channel) ----
    fun probeMinecraftReachability(host: String, port: Int = 25565) {
        viewModelScope.launch {
            val result = MinecraftSlpClient.ping(host, port, timeoutMs = 4_500)
            _uiState.update { it.copy(slpStatus = result) }
        }
    }

    fun currentNetworkClassification(host: String) = NetworkClassifier.classifyHost(host)

    // ---- Server Lifecycle with Transactional Lease & Fencing Token ----
    fun selectServer(serverId: String?) {
        _uiState.update { it.copy(activeServerId = serverId, consoleLines = emptyList(), remoteFiles = emptyList(), currentFileSubPath = "") }
        if (serverId != null && sshClient.isConnected) {
            refreshRemoteFiles(serverId, "")
            loadServerProperties(serverId)
            refreshRemoteBackups(serverId)
        }
    }

    fun createServer(
        name: String,
        softwareId: String,
        mcVersion: String,
        ramMb: Int,
        port: Int,
        eulaAccepted: Boolean
    ) {
        if (!eulaAccepted) {
            _uiState.update {
                it.copy(error = MoonHostError.fromCode(MoonHostErrorCode.PERMISSION_DENIED, "You must accept the Minecraft EULA before creating a server."))
            }
            return
        }
        val safeName = name.trim().take(40).ifEmpty { "My Server" }
        val dirName = Validators.sanitizeServerDirName(safeName)
        val javaMajor = MinecraftSoftwareCatalog.recommendedJavaMajor(mcVersion).toLong()
        val devId = _uiState.value.activeDeviceId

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
            if (sshClient.isConnected) {
                val safeDir = Validators.shellQuote(dirName)
                sshClient.exec("mkdir -p \$HOME/MoonHost/servers/$safeDir/logs \$HOME/MoonHost/servers/$safeDir/plugins \$HOME/MoonHost/servers/$safeDir/mods")
                sshClient.writeTextFile("MoonHost/servers/$dirName/eula.txt", "# Accepted by MoonHost user\neula=true\n")
                val props = """
                    server-port=$port
                    motd=$safeName — Hosted via MoonHost
                    max-players=20
                    online-mode=true
                    gamemode=survival
                    difficulty=normal
                    view-distance=8
                    simulation-distance=6
                """.trimIndent() + "\n"
                sshClient.writeTextFile("MoonHost/servers/$dirName/server.properties", props)
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    activeServerId = newId,
                    statusBanner = "Server '$safeName' created ($softwareId $mcVersion, Java $javaMajor)."
                )
            }
        }
    }

    fun startServer(server: ServerMetadata) {
        viewModelScope.launch {
            withServerLease(server.id, "START") { token ->
                when (val res = sshClient.startServer(server.directoryName, token, server.ramMb.toInt())) {
                    is SshResult.Success -> {
                        repository.updateServerStatus(server.id, "RUNNING", verifiedNow = true)
                        _uiState.update { it.copy(statusBanner = "Started '${server.name}' in detached tmux session.") }
                    }
                    is SshResult.Failure -> _uiState.update { it.copy(error = res.error) }
                    is SshResult.HostKeyPrompt -> _uiState.update { it.copy(pendingHostKeyPrompt = res.decision) }
                }
            }
        }
    }

    fun stopServer(server: ServerMetadata) {
        viewModelScope.launch {
            withServerLease(server.id, "STOP") { token ->
                when (val res = sshClient.stopServer(server.directoryName, token)) {
                    is SshResult.Success -> {
                        repository.updateServerStatus(server.id, "STOPPED", verifiedNow = true)
                        _uiState.update { it.copy(statusBanner = "Stopped '${server.name}' gracefully.") }
                    }
                    is SshResult.Failure -> _uiState.update { it.copy(error = res.error) }
                    is SshResult.HostKeyPrompt -> _uiState.update { it.copy(pendingHostKeyPrompt = res.decision) }
                }
            }
        }
    }

    fun emergencyStopAllManaged() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            when (val res = sshClient.emergencyStopAllManaged()) {
                is SshResult.Success -> _uiState.update { it.copy(isLoading = false, statusBanner = "Emergency stop completed for all MoonHost-managed servers.") }
                is SshResult.Failure -> _uiState.update { it.copy(isLoading = false, error = res.error) }
                is SshResult.HostKeyPrompt -> _uiState.update { it.copy(isLoading = false, pendingHostKeyPrompt = res.decision) }
            }
        }
    }

    fun sendConsoleCommand(server: ServerMetadata, command: String) {
        if (command.isBlank()) return
        viewModelScope.launch {
            sshClient.sendConsoleCommand(server.directoryName, command.trim())
            _uiState.update { it.copy(consoleLines = (it.consoleLines + "> $command").takeLast(400)) }
        }
    }

    fun startConsoleStream(server: ServerMetadata) {
        stopConsoleStream()
        if (!sshClient.isConnected) return
        _uiState.update { it.copy(isConsoleStreaming = true) }
        consoleJob = viewModelScope.launch {
            sshClient.streamConsoleLines(server.directoryName).collect { line ->
                _uiState.update { it.copy(consoleLines = (it.consoleLines + line).takeLast(400)) }
            }
            _uiState.update { it.copy(isConsoleStreaming = false) }
        }
    }

    fun stopConsoleStream() {
        consoleJob?.cancel()
        consoleJob = null
        _uiState.update { it.copy(isConsoleStreaming = false) }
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
        viewModelScope.launch {
            when (val res = sshClient.writeTextFile("MoonHost/servers/${server.directoryName}/server.properties", newContent)) {
                is SshResult.Success -> _uiState.update { it.copy(serverPropertiesText = newContent, statusBanner = "server.properties saved.") }
                is SshResult.Failure -> _uiState.update { it.copy(error = res.error) }
                else -> Unit
            }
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

    fun triggerBackup(server: ServerMetadata) {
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
                                    software = server.software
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
