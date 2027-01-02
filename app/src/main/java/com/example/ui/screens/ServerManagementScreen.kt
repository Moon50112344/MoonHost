package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.common.ServerRuntimePhase
import com.example.core.common.tr
import com.example.core.data.BackupDestination
import com.example.core.data.ServerMetadata
import com.example.core.data.ServerNetworkMode
import com.example.core.network.AddonEcosystem
import com.example.core.network.MinecraftSoftwareCatalog
import com.example.core.network.ModrinthSearchItem
import com.example.core.network.ResolvedAddonFile
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FrostedPillButton
import com.example.ui.components.FrostedTextField
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.NetworkModeEditor
import com.example.ui.components.ServerOptionsEditor
import com.example.ui.components.StatusPill
import com.example.ui.components.TintedIconBadge
import com.example.ui.components.labelKey
import com.example.ui.theme.LocalLunarColors
import com.example.ui.viewmodel.MoonHostUiState

private data class AternosMenuItem(val index: Int, val labelKey: String, val icon: ImageVector)

private val ATERNOS_MENU_ITEMS = listOf(
    AternosMenuItem(0, "srv_tab_overview", Icons.Rounded.Home),
    AternosMenuItem(1, "srv_tab_options", Icons.Rounded.Tune),
    AternosMenuItem(2, "srv_tab_console", Icons.Rounded.Terminal),
    AternosMenuItem(3, "srv_tab_players", Icons.Rounded.Group),
    AternosMenuItem(4, "srv_tab_software", Icons.Rounded.Dns),
    AternosMenuItem(5, "srv_tab_worlds", Icons.Rounded.Public),
    AternosMenuItem(6, "srv_tab_files", Icons.Rounded.Folder),
    AternosMenuItem(7, "srv_tab_map", Icons.Rounded.Map),
    AternosMenuItem(8, "srv_tab_plugins", Icons.Rounded.Extension),
    AternosMenuItem(9, "srv_tab_mods", Icons.Rounded.Extension)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerManagementScreen(
    server: ServerMetadata,
    state: MoonHostUiState,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit = {},
    onBackup: (BackupDestination) -> Unit,
    onDeleteServer: (backupFirst: Boolean, destination: BackupDestination) -> Unit,
    onSaveNetworkConfig: (ServerNetworkMode, String, Int, String) -> Unit,
    onSaveCnameTarget: (String) -> Unit = {},
    onStartPinggyTunnel: () -> Unit = {},
    onStopPinggyTunnel: () -> Unit = {},
    onRefreshPinggyTunnel: () -> Unit = {},
    onDetectPublicIp: (((String) -> Unit) -> Unit),
    onProbeMinecraft: (String, Int) -> Unit,
    onVerifyServerRunning: (String, Int) -> Unit = { _, _ -> },
    onCheckDns: (String) -> Unit = {},
    onSendCommand: (String) -> Unit,
    onStartConsoleStream: () -> Unit,
    onStopConsoleStream: () -> Unit,
    onClearConsole: () -> Unit = {},
    onClearCommandHistory: () -> Unit = {},
    onExportConsoleLog: () -> Unit = {},
    onRefreshFiles: (String) -> Unit,
    onReadFile: (String, (String?) -> Unit) -> Unit = { _, cb -> cb(null) },
    onSaveFile: (String, String) -> Unit = { _, _ -> },
    onCreateFolder: (String) -> Unit = {},
    onDeleteEntry: (String) -> Unit = {},
    onUploadFile: (Uri) -> Unit = {},
    onUploadFolder: (Uri) -> Unit = {},
    onUploadZipExtract: (Uri) -> Unit = {},
    onLoadProperties: () -> Unit = {},
    onSaveProperties: (String) -> Unit,
    onFetchVersions: (String) -> Unit = {},
    onSwitchSoftwareVersion: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onResetOrCreateWorld: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onSaveMapUrl: (String) -> Unit = {},
    onSearchAddons: (String, String, String, Boolean) -> Unit = { _, _, _, _ -> },
    onResolveAddon: (String, String, String) -> Unit,
    onInstallModrinthAddon: (ModrinthSearchItem, Boolean) -> Unit = { _, _ -> },
    onInstallResolvedAddon: (ResolvedAddonFile, Boolean) -> Unit = { _, _ -> },
    onDismissAddonError: () -> Unit
) {
    BackHandler(onBack = onBack)

    val lunar = LocalLunarColors.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var showMenuSheet by remember { mutableStateOf(false) }
    val def = MinecraftSoftwareCatalog.definitionFor(server.software)

    LaunchedEffect(selectedTab, server.id) {
        if (selectedTab == 1) onLoadProperties()
        if (selectedTab == 2) onStartConsoleStream() else onStopConsoleStream()
        if (selectedTab == 6) onRefreshFiles(state.currentFileSubPath)
    }
    DisposableEffect(Unit) {
        onDispose { onStopConsoleStream() }
    }

    val phase = state.phaseFor(server.id)
    val isRunning = server.lastKnownStatus == "RUNNING" || phase == ServerRuntimePhase.RUNNING
    val statusColor = when {
        phase == ServerRuntimePhase.DOWNLOADING_JAR ||
            phase == ServerRuntimePhase.CHECKING ||
            phase == ServerRuntimePhase.STARTING -> Color(0xFFF59E0B)
        phase == ServerRuntimePhase.STOPPING -> Color(0xFFF97316)
        phase == ServerRuntimePhase.ERROR -> MaterialTheme.colorScheme.error
        isRunning -> lunar.online
        else -> MaterialTheme.colorScheme.error
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Clean Aternos-style Frosted Header + Compact Quick Navigation Bar
        Surface(
            color = lunar.glassCard,
            border = BorderStroke(1.dp, lunar.cardBorder),
            shadowElevation = 6.dp,
            shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            onClick = onBack,
                            shape = CircleShape,
                            color = lunar.fieldSurface,
                            border = BorderStroke(1.dp, lunar.cardBorder),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .testTag("server_manage_back_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                server.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${server.software} ${server.minecraftVersion} • :${server.serverPort}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    StatusPill(
                        label = when (phase) {
                            ServerRuntimePhase.CHECKING -> tr("srv_status_checking")
                            ServerRuntimePhase.DOWNLOADING_JAR -> tr("srv_status_downloading")
                            ServerRuntimePhase.STARTING -> tr("srv_status_starting")
                            ServerRuntimePhase.STOPPING -> tr("srv_status_stopping")
                            ServerRuntimePhase.ERROR -> tr("srv_status_error")
                            ServerRuntimePhase.RUNNING -> tr("srv_status_online")
                            ServerRuntimePhase.IDLE -> if (isRunning) tr("srv_status_online") else tr("srv_status_offline")
                        },
                        color = statusColor,
                        dot = true
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Compact Aternos quick-bar: Server | Console | Options | Menu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickNavPill(
                        label = tr("srv_tab_overview"),
                        icon = Icons.Rounded.Home,
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier.weight(1f).testTag("srv_quick_server")
                    )
                    QuickNavPill(
                        label = tr("srv_tab_console"),
                        icon = Icons.Rounded.Terminal,
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        modifier = Modifier.weight(1f).testTag("srv_quick_console")
                    )
                    QuickNavPill(
                        label = tr("srv_tab_options"),
                        icon = Icons.Rounded.Tune,
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier.weight(1f).testTag("srv_quick_options")
                    )
                    QuickNavPill(
                        label = tr("srv_menu_more"),
                        icon = Icons.Rounded.Apps,
                        selected = selectedTab !in setOf(0, 1, 2),
                        onClick = { showMenuSheet = true },
                        modifier = Modifier.weight(1f).testTag("srv_quick_menu")
                    )
                }
            }
        }

        // Current section indicator when user opens a section from the Aternos Menu
        if (selectedTab !in setOf(0, 1, 2)) {
            val activeItem = ATERNOS_MENU_ITEMS.firstOrNull { it.index == selectedTab }
            if (activeItem != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(activeItem.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Text(tr(activeItem.labelKey), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { showMenuSheet = true }) {
                        Text(tr("srv_menu_switch"))
                    }
                }
            }
        }

        when (selectedTab) {
            0 -> AternosServerHomeTab(
                server = server,
                state = state,
                softwareSubtitle = def.subtitle,
                phase = phase,
                isRunning = isRunning,
                statusColor = statusColor,
                onStart = onStart,
                onStop = onStop,
                onRestart = onRestart,
                onOpenTab = { selectedTab = it },
                onBackup = onBackup,
                onDeleteServer = onDeleteServer,
                onSaveNetworkConfig = onSaveNetworkConfig,
                onSaveCnameTarget = onSaveCnameTarget,
                onStartPinggyTunnel = onStartPinggyTunnel,
                onStopPinggyTunnel = onStopPinggyTunnel,
                onRefreshPinggyTunnel = onRefreshPinggyTunnel,
                onDetectPublicIp = onDetectPublicIp,
                onProbeMinecraft = onProbeMinecraft,
                onVerifyServerRunning = onVerifyServerRunning,
                onCheckDns = onCheckDns
            )
            1 -> ServerOptionsEditor(
                rawProperties = state.serverPropertiesText,
                onSave = onSaveProperties,
                serverId = server.id,
                isSaving = state.isSavingProperties
            )
            2 -> ProConsoleTab(
                state = state,
                onSendCommand = onSendCommand,
                onReconnectStream = onStartConsoleStream,
                onClearConsole = onClearConsole,
                onClearHistory = onClearCommandHistory,
                onExportLog = onExportConsoleLog
            )
            3 -> AternosPlayersTab(onSendCommand)
            4 -> AternosSoftwareTab(server, def, state, onFetchVersions, onSwitchSoftwareVersion)
            5 -> AternosWorldsTab({ onBackup(BackupDestination.DEVICE) }, onSendCommand, onResetOrCreateWorld)
            6 -> AternosFilesTab(
                state = state,
                onRefreshFiles = onRefreshFiles,
                onReadFile = onReadFile,
                onSaveFile = onSaveFile,
                onCreateFile = onSaveFile,
                onCreateFolder = onCreateFolder,
                onDeleteEntry = onDeleteEntry,
                onUploadFile = onUploadFile,
                onUploadFolder = onUploadFolder,
                onUploadZipExtract = onUploadZipExtract
            )
            7 -> LiveMapTab(
                server = server,
                savedMapUrl = state.localPrefs.serverMapUrls[server.id].orEmpty(),
                onSaveMapUrl = onSaveMapUrl,
                onSendCommand = onSendCommand
            )
            8 -> ServerAddonsBrowserTab(
                isPluginTab = true,
                isCompatibleServer = def.addonEcosystem == AddonEcosystem.BUKKIT_PLUGIN ||
                    def.addonEcosystem == AddonEcosystem.HYBRID_PLUGIN_MOD ||
                    def.id == "CUSTOM",
                server = server,
                state = state,
                onSearchAddons = onSearchAddons,
                onResolveUrl = onResolveAddon,
                onInstallModrinth = onInstallModrinthAddon,
                onInstallResolvedFile = onInstallResolvedAddon,
                onDismissError = onDismissAddonError
            )
            9 -> ServerAddonsBrowserTab(
                isPluginTab = false,
                isCompatibleServer = def.addonEcosystem == AddonEcosystem.MOD_FABRIC_QUILT ||
                    def.addonEcosystem == AddonEcosystem.MOD_FORGE_NEOFORGE ||
                    def.addonEcosystem == AddonEcosystem.HYBRID_PLUGIN_MOD ||
                    def.id == "CUSTOM",
                server = server,
                state = state,
                onSearchAddons = onSearchAddons,
                onResolveUrl = onResolveAddon,
                onInstallModrinth = onInstallModrinthAddon,
                onInstallResolvedFile = onInstallResolvedAddon,
                onDismissError = onDismissAddonError
            )
        }
    }

    if (showMenuSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMenuSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = lunar.glassCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(tr("srv_menu_title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                val rows = ATERNOS_MENU_ITEMS.chunked(2)
                rows.forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { item ->
                            val active = selectedTab == item.index
                            Surface(
                                onClick = {
                                    selectedTab = item.index
                                    showMenuSheet = false
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (active) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
                                border = if (active) null else BorderStroke(1.dp, lunar.cardBorder),
                                modifier = Modifier.weight(1f).heightIn(min = 54.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        item.icon,
                                        contentDescription = null,
                                        tint = if (active) Color.White else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        tr(item.labelKey),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) Color.White else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun QuickNavPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lunar = LocalLunarColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
        border = if (selected) null else BorderStroke(1.dp, lunar.cardBorder),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AternosServerHomeTab(
    server: ServerMetadata,
    state: MoonHostUiState,
    softwareSubtitle: String,
    phase: ServerRuntimePhase,
    isRunning: Boolean,
    statusColor: Color,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onOpenTab: (Int) -> Unit,
    onBackup: (BackupDestination) -> Unit,
    onDeleteServer: (backupFirst: Boolean, destination: BackupDestination) -> Unit,
    onSaveNetworkConfig: (ServerNetworkMode, String, Int, String) -> Unit,
    onSaveCnameTarget: (String) -> Unit,
    onStartPinggyTunnel: () -> Unit,
    onStopPinggyTunnel: () -> Unit,
    onRefreshPinggyTunnel: () -> Unit,
    onDetectPublicIp: (((String) -> Unit) -> Unit),
    onProbeMinecraft: (String, Int) -> Unit,
    onVerifyServerRunning: (String, Int) -> Unit,
    onCheckDns: (String) -> Unit
) {
    val lunar = LocalLunarColors.current
    val clipboard = LocalClipboardManager.current
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteBackupDest by remember { mutableStateOf(BackupDestination.DEVICE) }
    var netMode by remember(server.id, server.networkMode) { mutableStateOf(ServerNetworkMode.fromKey(server.networkMode)) }
    var netAddress by remember(server.id, server.publicAddress) { mutableStateOf(server.publicAddress) }
    var netPortText by remember(server.id, server.publicPort) { mutableStateOf(server.effectivePlayerPort().toString()) }
    var netNote by remember(server.id, server.externalRelayNote) { mutableStateOf(server.externalRelayNote) }
    var cnameTarget by remember(server.id, state.localPrefs.serverCnameTargets[server.id]) {
        mutableStateOf(state.localPrefs.serverCnameTargets[server.id].orEmpty())
    }
    var cnameError by remember { mutableStateOf<String?>(null) }

    val displayAddress = when {
        state.activeTunnelAddress.isNotBlank() -> state.activeTunnelAddress
        else -> {
            val h = server.effectivePlayerHost(state.activeConnection?.host ?: "127.0.0.1")
            "$h:${server.effectivePlayerPort()}"
        }
    }
    val isBusy = phase == ServerRuntimePhase.CHECKING ||
        phase == ServerRuntimePhase.DOWNLOADING_JAR ||
        phase == ServerRuntimePhase.STARTING ||
        phase == ServerRuntimePhase.STOPPING
    val statusDetail = state.detailFor(server.id)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ATERNOS HERO CARD: Address + Status Bar + Big Start/Stop/Restart Buttons
        item {
            GlassCard {
                // Copyable Player Address Pill
                Surface(
                    onClick = { clipboard.setText(AnnotatedString(displayAddress)) },
                    shape = RoundedCornerShape(14.dp),
                    color = lunar.fieldSurface,
                    border = BorderStroke(1.dp, lunar.cardBorder),
                    modifier = Modifier.fillMaxWidth().testTag("server_copy_address_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("srv_player_address"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = displayAddress,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy address", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                }

                // Big Aternos Status Bar
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.42f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = statusColor, strokeWidth = 2.5.dp)
                            } else {
                                Box(modifier = Modifier.size(12.dp).background(statusColor, CircleShape))
                            }
                            Text(
                                text = when (phase) {
                                    ServerRuntimePhase.CHECKING -> tr("srv_status_checking")
                                    ServerRuntimePhase.DOWNLOADING_JAR -> tr("srv_status_downloading")
                                    ServerRuntimePhase.STARTING -> tr("srv_status_starting")
                                    ServerRuntimePhase.STOPPING -> tr("srv_status_stopping")
                                    ServerRuntimePhase.ERROR -> tr("srv_status_error")
                                    ServerRuntimePhase.RUNNING -> tr("srv_status_online")
                                    ServerRuntimePhase.IDLE -> if (isRunning) tr("srv_status_online") else tr("srv_status_offline")
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = statusColor
                            )
                        }
                        if (isBusy) {
                            LinearProgressIndicator(
                                color = statusColor,
                                trackColor = statusColor.copy(alpha = 0.2f),
                                modifier = Modifier.fillMaxWidth().height(5.dp)
                            )
                        }
                        if (statusDetail.isNotBlank()) {
                            Text(
                                text = statusDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Primary Aternos Action Row
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (!isRunning) {
                        Button(
                            onClick = onStart,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = lunar.online),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .testTag("server_start_button")
                        ) {
                            if (isBusy) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.5.dp)
                            else {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(24.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(tr("start"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    } else {
                        Button(
                            onClick = onStop,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .testTag("server_stop_button")
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("stop"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                        }
                        OutlinedButton(
                            onClick = onRestart,
                            enabled = !isBusy,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.heightIn(min = 56.dp).testTag("server_restart_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = tr("restart"), modifier = Modifier.size(22.dp))
                        }
                    }
                }

                // Quick link directly into Console to see live colored [INFO]/[ERROR] logs
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FrostedPillButton(
                        text = tr("srv_open_console_logs"),
                        leadingContent = {
                            Icon(Icons.Rounded.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        },
                        onClick = { onOpenTab(2) },
                        modifier = Modifier.weight(1f),
                        testTag = "srv_open_console_button"
                    )
                    OutlinedButton(
                        onClick = {
                            val checkHost = netAddress.trim().ifBlank { "127.0.0.1" }
                            val checkPort = netPortText.toIntOrNull() ?: server.serverPort.toInt()
                            onVerifyServerRunning(checkHost, checkPort)
                        },
                        enabled = !state.isCheckingPort,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.heightIn(min = 50.dp).testTag("srv_verify_port_button")
                    ) {
                        if (state.isCheckingPort) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text(tr("srv_check_port_btn"), maxLines = 1)
                        }
                    }
                }

                // Live `nc -zv` + SLP verification result badge
                val nc = state.portCheckResult
                if (nc != null) {
                    val ncColor = if (nc.isOpen) lunar.online else MaterialTheme.colorScheme.error
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ncColor.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, ncColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "${nc.toolUsed} -zv ${nc.host} ${nc.port}: ${if (nc.isOpen) tr("port_open") else tr("port_closed")}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = ncColor
                            )
                            Text(
                                text = nc.rawOutput,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }

        // Aternos 2x2 Info Tiles (Software, Version, RAM, Port)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoTile(tr("software_label"), server.software, Icons.Rounded.Dns, MaterialTheme.colorScheme.primary, Modifier.weight(1f)) { onOpenTab(4) }
                InfoTile(tr("version_label"), server.minecraftVersion, Icons.Rounded.Refresh, lunar.violet, Modifier.weight(1f)) { onOpenTab(4) }
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                InfoTile("RAM", "${server.ramMb} MB", Icons.Rounded.Memory, lunar.teal, Modifier.weight(1f)) { onOpenTab(1) }
                InfoTile("Port", server.serverPort.toString(), Icons.Rounded.Public, lunar.online, Modifier.weight(1f)) { onOpenTab(1) }
            }
        }

        // Quick Backups Strip
        item {
            GlassCard {
                Text(tr("nav_backups"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FrostedPillButton(
                        text = tr("backup_dest_device"),
                        leadingContent = { TintedIconBadge(Icons.Rounded.PhoneAndroid, lunar.online, 28.dp) },
                        onClick = { onBackup(BackupDestination.DEVICE) },
                        modifier = Modifier.weight(1f),
                        testTag = "server_backup_device_button"
                    )
                    FrostedPillButton(
                        text = tr("backup_dest_drive"),
                        leadingContent = { TintedIconBadge(Icons.Rounded.CloudUpload, MaterialTheme.colorScheme.primary, 28.dp) },
                        onClick = { onBackup(BackupDestination.GOOGLE_DRIVE) },
                        modifier = Modifier.weight(1f),
                        testTag = "server_backup_drive_button"
                    )
                }
            }
        }

        // Network Connectivity (LAN / Pinggy free.pinggy.io:443 / Domain CNAME+SRV)
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        TintedIconBadge(Icons.Rounded.Public, lunar.teal, 38.dp)
                        Text(tr("net_section_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    StatusPill(tr(netMode.labelKey()), MaterialTheme.colorScheme.primary, dot = false)
                }
                NetworkModeEditor(
                    mode = netMode,
                    address = netAddress,
                    portText = netPortText,
                    note = netNote,
                    isDetectingIp = state.isDetectingPublicIp,
                    onModeChange = { netMode = it; cnameError = null },
                    onAddressChange = { netAddress = it },
                    onPortChange = { netPortText = it },
                    onNoteChange = { netNote = it },
                    onDetectPublicIp = { onDetectPublicIp { detected -> netAddress = detected } },
                    cnameTarget = cnameTarget,
                    onCnameTargetChange = { cnameTarget = it; cnameError = null },
                    isTunnelRunning = state.isTunnelRunning,
                    isTunnelBusy = state.isTunnelBusy,
                    activeTunnelAddress = state.activeTunnelAddress,
                    onStartPinggyTunnel = onStartPinggyTunnel,
                    onStopPinggyTunnel = onStopPinggyTunnel,
                    onRefreshPinggyTunnel = onRefreshPinggyTunnel,
                    dnsCheckResult = state.dnsCheckResult,
                    isCheckingDns = state.isCheckingDns,
                    onCheckDns = onCheckDns
                )
                if (!cnameError.isNullOrBlank()) {
                    Text(cnameError!!, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
                val domainRequiredHint = tr("domain_required_hint")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    GradientPrimaryButton(
                        text = tr("save"),
                        onClick = {
                            if (netMode == ServerNetworkMode.CUSTOM_DOMAIN &&
                                !com.example.core.network.CustomDomainDnsHelper.isValidDomainInput(netAddress)
                            ) {
                                cnameError = domainRequiredHint
                                return@GradientPrimaryButton
                            }
                            cnameError = null
                            onSaveCnameTarget(cnameTarget.trim())
                            onSaveNetworkConfig(
                                netMode,
                                netAddress.trim(),
                                netPortText.toIntOrNull() ?: server.serverPort.toInt(),
                                netNote.trim()
                            )
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "save_network_config_button"
                    )
                    OutlinedButton(
                        onClick = {
                            val host = netAddress.trim().ifBlank { state.activeConnection?.host ?: "127.0.0.1" }
                            val port = netPortText.toIntOrNull() ?: server.effectivePlayerPort()
                            onVerifyServerRunning(host, port)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.heightIn(min = 52.dp)
                    ) {
                        Text(tr("net_ping_short"))
                    }
                }
            }
        }

        // Runtime Info + Danger Zone
        item {
            GlassCard {
                Text("Runtime: $softwareSubtitle", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("Directory: ~/MoonHost/servers/${server.directoryName}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                Text("Java: OpenJDK ${server.javaMajor} • Fencing #${server.lockFencingToken}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TintedIconBadge(Icons.Rounded.DeleteForever, MaterialTheme.colorScheme.error, 38.dp)
                    Text(tr("delete_server_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(tr("delete_server_card_desc"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    onClick = { showDeleteDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("server_delete_button")
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(tr("delete_server_button"), fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            shape = RoundedCornerShape(24.dp),
            icon = { TintedIconBadge(Icons.Rounded.WarningAmber, MaterialTheme.colorScheme.error, 46.dp) },
            title = { Text(tr("delete_server_dialog_title", server.name), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr("delete_server_dialog_warning"), style = MaterialTheme.typography.bodySmall)
                    Text(tr("delete_server_backup_choice"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            BackupDestination.DEVICE to tr("backup_dest_device"),
                            BackupDestination.GOOGLE_DRIVE to tr("backup_dest_drive")
                        ).forEach { (dest, label) ->
                            val selected = deleteBackupDest == dest
                            Surface(
                                onClick = { deleteBackupDest = dest },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
                                border = if (selected) null else BorderStroke(1.dp, lunar.cardBorder),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
                    GradientPrimaryButton(
                        text = tr("delete_backup_first"),
                        icon = if (deleteBackupDest == BackupDestination.GOOGLE_DRIVE) Icons.Rounded.CloudUpload else Icons.Rounded.Backup,
                        onClick = { showDeleteDialog = false; onDeleteServer(true, deleteBackupDest) },
                        testTag = "delete_with_backup_button"
                    )
                    Button(
                        onClick = { showDeleteDialog = false; onDeleteServer(false, deleteBackupDest) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("delete_without_backup_button")
                    ) {
                        Text(tr("delete_without_backup"), fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text(tr("cancel")) } }
        )
    }
}

@Composable
private fun InfoTile(
    label: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val lunar = LocalLunarColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = lunar.glassCard,
        border = BorderStroke(1.dp, lunar.cardBorder),
        modifier = modifier.heightIn(min = 66.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TintedIconBadge(icon, tint, 34.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
