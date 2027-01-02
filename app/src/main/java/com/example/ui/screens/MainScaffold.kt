package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.common.LocalizationManager
import com.example.ui.components.SkyBackdrop
import com.example.ui.theme.LocalLunarColors
import com.example.ui.viewmodel.MoonHostUiState
import com.example.ui.viewmodel.MoonHostViewModel

enum class MoonHostTab(val key: String, val icon: ImageVector) {
    HOME("nav_home", Icons.Rounded.Home),
    SERVERS("nav_servers", Icons.Rounded.Dns),
    CREATE("nav_create", Icons.Rounded.AddCircle),
    BACKUPS("nav_backups", Icons.Rounded.Backup),
    SETTINGS("nav_settings", Icons.Rounded.Settings)
}

@Composable
fun MainScaffold(
    state: MoonHostUiState,
    viewModel: MoonHostViewModel,
    userEmail: String?,
    hasPasswordProvider: Boolean = false,
    onChangePassword: (String, (Boolean, String?) -> Unit) -> Unit = { _, cb -> cb(false, null) },
    onChangeLinkedEmail: (String, (Boolean, String?) -> Unit) -> Unit = { _, cb -> cb(false, null) },
    onDeleteAccount: ((Boolean, String?) -> Unit) -> Unit = { cb -> cb(false, null) },
    onSignOut: () -> Unit
) {
    val lunar = LocalLunarColors.current
    var currentTab by remember { mutableStateOf(MoonHostTab.HOME) }
    var showTermsPage by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val lang = state.localPrefs.languageCode
    val t = { key: String -> LocalizationManager.string(lang, key) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val driveSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/gzip")
    ) { uri ->
        viewModel.completeDriveExport(uri)
    }

    val consoleExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(viewModel.exportConsoleLogText().toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                viewModel.showBanner("Console log exported.")
            }.onFailure {
                viewModel.showError("Failed to export console log: ${it.message}")
            }
        }
    }

    LaunchedEffect(state.pendingDriveExport) {
        val pending = state.pendingDriveExport
        if (pending != null) {
            driveSaveLauncher.launch(pending.archiveName)
        }
    }

    LaunchedEffect(state.statusBanner) {
        val msg = state.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    if (showTermsPage) {
        TermsPrivacyScreen(onBack = { showTermsPage = false })
        return
    }

    val autoShowGuide = !state.localPrefs.guideCompleted &&
        state.profile?.onboardingCompleted == true &&
        state.servers.isEmpty()
    if (state.showInteractiveGuide || autoShowGuide) {
        InteractiveGuideScreen(
            state = state,
            onConnectTermux = { viewModel.connectToTermux() },
            onSaveTermuxProfile = viewModel::saveTermuxProfile,
            onCreateRealServer = { name, sw, ver, ram, port, eula ->
                viewModel.createServer(name, sw, ver, ram, port, eula)
            },
            onStartRealServer = viewModel::startServer,
            onStartPinggyTunnel = viewModel::startPinggyTunnel,
            onFinish = { viewModel.closeInteractiveGuide(markCompleted = true) },
            onSkip = { viewModel.closeInteractiveGuide(markCompleted = true) }
        )
        return
    }

    val activeServer = state.activeServer

    SkyBackdrop(showMountains = false) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            shape = RoundedCornerShape(16.dp),
                            containerColor = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface
                        )
                    }
                },
                containerColor = Color.Transparent,
                bottomBar = {
                    if (!useRail && activeServer == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(26.dp),
                                color = lunar.glassCard,
                                border = BorderStroke(1.dp, lunar.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(
                                        elevation = 16.dp,
                                        shape = RoundedCornerShape(26.dp),
                                        ambientColor = lunar.cardShadow,
                                        spotColor = lunar.cardShadow
                                    )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MoonHostTab.entries.forEach { tab ->
                                        val selected = currentTab == tab
                                        Surface(
                                            onClick = { currentTab = tab },
                                            shape = RoundedCornerShape(20.dp),
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                            } else {
                                                Color.Transparent
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 54.dp)
                                                .testTag("nav_${tab.name.lowercase()}")
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = tab.icon,
                                                    contentDescription = t(tab.key),
                                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = t(tab.key),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail && activeServer == null) {
                        Surface(
                            color = lunar.glassCard,
                            border = BorderStroke(1.dp, lunar.cardBorder),
                            shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                            shadowElevation = 10.dp,
                            modifier = Modifier
                                .fillMaxHeight()
                                .padding(vertical = 8.dp)
                        ) {
                            NavigationRail(
                                containerColor = Color.Transparent,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                Spacer(Modifier.height(10.dp))
                                MoonHostTab.entries.forEach { tab ->
                                    NavigationRailItem(
                                        selected = currentTab == tab,
                                        onClick = { currentTab = tab },
                                        icon = { Icon(tab.icon, contentDescription = t(tab.key)) },
                                        label = { Text(t(tab.key), maxLines = 1) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        )
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        if (activeServer != null) {
                            ServerManagementScreen(
                                server = activeServer,
                                state = state,
                                onBack = { viewModel.selectServer(null) },
                                onStart = { viewModel.startServer(activeServer) },
                                onStop = { viewModel.stopServer(activeServer) },
                                onRestart = { viewModel.restartServer(activeServer) },
                                onBackup = { dest -> viewModel.triggerBackup(activeServer, dest) },
                                onDeleteServer = { backupFirst, dest -> viewModel.deleteServer(activeServer, backupFirst, dest) },
                                onSaveNetworkConfig = { mode, addr, port, note ->
                                    viewModel.updateServerNetworkConfig(activeServer, mode, addr, port, note)
                                },
                                onSaveCnameTarget = { cname -> viewModel.saveCnameTarget(activeServer.id, cname) },
                                onStartPinggyTunnel = { viewModel.startPinggyTunnel(activeServer) },
                                onStopPinggyTunnel = { viewModel.stopPinggyTunnel(activeServer) },
                                onRefreshPinggyTunnel = { viewModel.refreshTunnelStatus(activeServer) },
                                onDetectPublicIp = { cb -> viewModel.detectPublicIp(cb) },
                                onProbeMinecraft = viewModel::probeMinecraftReachability,
                                onVerifyServerRunning = { host, port -> viewModel.verifyServerRunning(activeServer, host, port) },
                                onCheckDns = viewModel::checkCustomDomainDns,
                                onSendCommand = { viewModel.sendConsoleCommand(activeServer, it) },
                                onStartConsoleStream = { viewModel.startConsoleStream(activeServer) },
                                onStopConsoleStream = { viewModel.stopConsoleStream() },
                                onClearConsole = { viewModel.clearConsole() },
                                onClearCommandHistory = { viewModel.clearCommandHistory() },
                                onExportConsoleLog = {
                                    consoleExportLauncher.launch("moonhost_${activeServer.directoryName}.log")
                                },
                                onRefreshFiles = { viewModel.refreshRemoteFiles(activeServer.id, it) },
                                onReadFile = { path, cb -> viewModel.readRemoteTextFile(activeServer, path, cb) },
                                onSaveFile = { path, content -> viewModel.saveRemoteTextFile(activeServer, path, content) },
                                onCreateFolder = { path -> viewModel.createRemoteFolder(activeServer, path) },
                                onDeleteEntry = { path -> viewModel.deleteRemoteEntry(activeServer, path) },
                                onUploadFile = { uri -> viewModel.uploadFileUri(activeServer, state.currentFileSubPath, uri) },
                                onUploadFolder = { uri -> viewModel.uploadFolderTreeUri(activeServer, state.currentFileSubPath, uri) },
                                onUploadZipExtract = { uri -> viewModel.uploadAndExtractZipUri(activeServer, state.currentFileSubPath, uri) },
                                onLoadProperties = { viewModel.loadServerProperties(activeServer.id) },
                                onSaveProperties = { viewModel.saveServerProperties(activeServer, it) },
                                onFetchVersions = viewModel::fetchSoftwareVersions,
                                onSwitchSoftwareVersion = { sw, ver, jarUrl, bkp ->
                                    viewModel.switchServerSoftwareAndVersion(activeServer, sw, ver, jarUrl, bkp)
                                },
                                onResetOrCreateWorld = { folder, type, seed, bkp ->
                                    viewModel.resetOrCreateWorld(activeServer, folder, type, seed, bkp)
                                },
                                onSaveMapUrl = { url -> viewModel.updateServerMapUrl(activeServer.id, url) },
                                onSearchAddons = { q, sw, mc, isPlugin -> viewModel.searchAddons(q, sw, mc, isPlugin) },
                                onResolveAddon = { url, sw, mc -> viewModel.resolveAddonUrl(url, sw, mc) },
                                onInstallModrinthAddon = { item, isPlugin -> viewModel.installModrinthProject(activeServer, item, isPlugin) },
                                onInstallResolvedAddon = { file, isPlugin -> viewModel.installResolvedAddon(activeServer, file, isPlugin) },
                                onDismissAddonError = viewModel::dismissAddonError
                            )
                        } else {
                            when (currentTab) {
                                MoonHostTab.HOME -> DashboardScreen(
                                    state = state,
                                    onConnectTermux = { viewModel.connectToTermux() },
                                    onRefreshReconcile = viewModel::bootstrapAndReconcile,
                                    onProbeMinecraft = viewModel::probeMinecraftReachability,
                                    onOpenServer = { viewModel.selectServer(it.id) },
                                    onStartServer = viewModel::startServer,
                                    onGoCreate = { currentTab = MoonHostTab.CREATE },
                                    onGoSettings = { currentTab = MoonHostTab.SETTINGS },
                                    onDismissError = viewModel::dismissError
                                )
                                MoonHostTab.SERVERS -> ServersAndImportScreen(
                                    state = state,
                                    onOpenServer = { viewModel.selectServer(it.id) },
                                    onGoCreate = { currentTab = MoonHostTab.CREATE },
                                    onAnalyzeLocalZip = viewModel::analyzeLocalZipUri,
                                    onAnalyzeRemoteZip = viewModel::analyzeRemoteZipUrl,
                                    onConfirmImport = viewModel::confirmImportAsServer,
                                    onClearImportReport = viewModel::clearImportReport
                                )
                                MoonHostTab.CREATE -> CreateServerWizard(
                                    state = state,
                                    onFetchVersions = viewModel::fetchSoftwareVersions,
                                    onDetectPublicIp = { cb -> viewModel.detectPublicIp(cb) },
                                    onCreateServer = { name, sw, ver, ram, port, eula, mode, addr, pPort, note, jarUrl, props ->
                                        viewModel.createServer(name, sw, ver, ram, port, eula, mode, addr, pPort, note, jarUrl, props)
                                    },
                                    onDone = { currentTab = MoonHostTab.HOME }
                                )
                                MoonHostTab.BACKUPS -> BackupsScreen(
                                    state = state,
                                    onCreateBackup = viewModel::triggerBackup,
                                    onRestoreBackup = viewModel::restoreBackup,
                                    onUpdateSchedule = viewModel::updateBackupSchedule,
                                    onRunSchedulerNow = viewModel::runSchedulerNow
                                )
                                MoonHostTab.SETTINGS -> SettingsScreen(
                                    state = state,
                                    userEmail = userEmail,
                                    hasPasswordProvider = hasPasswordProvider,
                                    onLanguageSelected = viewModel::setLanguage,
                                    onThemeSelected = viewModel::setThemeMode,
                                    onAvatarPicked = viewModel::setLocalAvatarUri,
                                    onResetHostKey = viewModel::resetPinnedHostKey,
                                    onDisconnectSsh = viewModel::disconnectSsh,
                                    onConnectSsh = { viewModel.connectToTermux() },
                                    onSaveTermuxProfile = viewModel::saveTermuxProfile,
                                    onEmergencyStopAll = viewModel::emergencyStopAllManaged,
                                    onClearDiagnostics = viewModel::clearCachedDiagnostics,
                                    onOpenGuide = { viewModel.openInteractiveGuide() },
                                    onOpenTerms = { showTermsPage = true },
                                    onChangePassword = onChangePassword,
                                    onChangeLinkedEmail = onChangeLinkedEmail,
                                    onDeleteAccount = onDeleteAccount,
                                    onSignOut = onSignOut
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.pendingHostKeyPrompt != null) {
        HostKeyVerificationDialog(
            decision = state.pendingHostKeyPrompt,
            onApprove = viewModel::approvePendingHostKey,
            onReject = viewModel::rejectPendingHostKey
        )
    }
}
