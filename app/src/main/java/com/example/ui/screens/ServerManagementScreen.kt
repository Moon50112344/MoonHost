package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.tr
import com.example.core.data.ServerMetadata
import com.example.core.network.AddonEcosystem
import com.example.core.network.MinecraftSoftwareCatalog
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FrostedPillButton
import com.example.ui.components.FrostedTextField
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalLunarColors
import com.example.ui.theme.TerminalViewportBg
import com.example.ui.viewmodel.MoonHostUiState

@Composable
fun ServerManagementScreen(
    server: ServerMetadata,
    state: MoonHostUiState,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onBackup: () -> Unit,
    onSendCommand: (String) -> Unit,
    onStartConsoleStream: () -> Unit,
    onStopConsoleStream: () -> Unit,
    onRefreshFiles: (String) -> Unit,
    onSaveProperties: (String) -> Unit,
    onResolveAddon: (String, String, String) -> Unit,
    onDismissAddonError: () -> Unit
) {
    BackHandler(onBack = onBack)

    val lunar = LocalLunarColors.current
    val tabs = listOf("Overview", "Console", "Players", "Files", "Software", "Options", "Worlds", "Plugins", "Mods")
    var selectedTab by remember { mutableIntStateOf(0) }
    val def = MinecraftSoftwareCatalog.definitionFor(server.software)

    LaunchedEffect(selectedTab, server.id) {
        if (selectedTab == 1) onStartConsoleStream() else onStopConsoleStream()
        if (selectedTab == 3) onRefreshFiles(state.currentFileSubPath)
    }
    DisposableEffect(Unit) {
        onDispose { onStopConsoleStream() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Frosted Header Bar
        Surface(
            color = lunar.glassCard,
            border = BorderStroke(1.dp, lunar.cardBorder),
            shadowElevation = 6.dp,
            shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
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
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back to servers",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Column {
                            Text(
                                server.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${server.software} ${server.minecraftVersion} • Port ${server.serverPort}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        label = server.lastKnownStatus,
                        color = if (server.lastKnownStatus == "RUNNING") lunar.online else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Rounded Pill Scrollable Tab Selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tabs.forEachIndexed { idx, title ->
                        val active = selectedTab == idx
                        Surface(
                            onClick = { selectedTab = idx },
                            shape = RoundedCornerShape(50),
                            color = if (active) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
                            border = if (active) null else BorderStroke(1.dp, lunar.cardBorder),
                            shadowElevation = if (active) 4.dp else 0.dp,
                            modifier = Modifier.heightIn(min = 42.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        when (selectedTab) {
            0 -> OverviewTab(server, def.subtitle, onStart, onStop, onBackup)
            1 -> ConsoleTab(state, onSendCommand, onStartConsoleStream)
            2 -> PlayersTab(onSendCommand)
            3 -> FilesTab(state, onRefreshFiles)
            4 -> SoftwareTab(server, def)
            5 -> OptionsTab(state.serverPropertiesText, onSaveProperties)
            6 -> WorldsTab(onBackup, onSendCommand)
            7 -> AddonResolverTab("Plugins", def.addonEcosystem == AddonEcosystem.BUKKIT_PLUGIN, server, state, onResolveAddon, onDismissAddonError)
            8 -> AddonResolverTab("Mods", def.addonEcosystem != AddonEcosystem.BUKKIT_PLUGIN && def.addonEcosystem != AddonEcosystem.VANILLA_NONE, server, state, onResolveAddon, onDismissAddonError)
        }
    }
}

@Composable
private fun OverviewTab(
    server: ServerMetadata,
    softwareSubtitle: String,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onBackup: () -> Unit
) {
    val lunar = LocalLunarColors.current
    LazyColumn(
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            GlassCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TintedIconBadge(Icons.Rounded.Terminal, MaterialTheme.colorScheme.primary, 38.dp)
                    Text("Lifecycle Control", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Servers run inside detached Termux tmux sessions protected by flock and PID-start-time verification.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    GradientPrimaryButton(
                        text = tr("start"),
                        icon = Icons.Rounded.PlayArrow,
                        onClick = onStart,
                        modifier = Modifier.weight(1f),
                        testTag = "server_start_button"
                    )
                    Button(
                        onClick = onStop,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("server_stop_button")
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("stop"), fontWeight = FontWeight.Bold)
                    }
                }
                FrostedPillButton(
                    text = tr("create_backup"),
                    leadingContent = {
                        TintedIconBadge(Icons.Rounded.Backup, lunar.teal, 30.dp)
                    },
                    onClick = onBackup
                )
            }
        }
        item {
            GlassCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TintedIconBadge(Icons.Rounded.Dns, lunar.violet, 38.dp)
                    Text("Runtime Details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Directory: ~/MoonHost/servers/${server.directoryName}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace
                )
                Text("Software: ${server.software} — $softwareSubtitle", style = MaterialTheme.typography.bodySmall)
                Text("Recommended Java: OpenJDK ${server.javaMajor}", style = MaterialTheme.typography.bodySmall)
                Text("Heap Allocation: ${server.ramMb} MB (-Xmx)", style = MaterialTheme.typography.bodySmall)
                Text("Fencing Token: #${server.lockFencingToken}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ConsoleTab(
    state: MoonHostUiState,
    onSendCommand: (String) -> Unit,
    onReconnectStream: () -> Unit
) {
    val lunar = LocalLunarColors.current
    var cmd by remember { mutableStateOf("") }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(
                label = if (state.isConsoleStreaming) "Live Tail Active" else "Stream Disconnected",
                color = if (state.isConsoleStreaming) lunar.online else lunar.warning
            )
            Surface(
                onClick = onReconnectStream,
                shape = RoundedCornerShape(14.dp),
                color = lunar.glassCard,
                border = BorderStroke(1.dp, lunar.cardBorder),
                modifier = Modifier.heightIn(min = 44.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(tr("reconnect"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        // High-contrast dark terminal strictly inside the log viewport
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(22.dp),
            color = TerminalViewportBg,
            border = BorderStroke(1.dp, Color(0xFF1F3868)),
            shadowElevation = 6.dp
        ) {
            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (state.consoleLines.isEmpty()) {
                    item {
                        Text(
                            "No live console lines yet. Connect Termux SSH and start the server to stream logs/latest.log.",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFF93C5FD)
                        )
                    }
                } else {
                    items(state.consoleLines) { line ->
                        Text(
                            line,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFFE6EEFF)
                        )
                    }
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FrostedTextField(
                value = cmd,
                onValueChange = { cmd = it },
                placeholder = "Enter command (e.g. list, say hi)",
                leadingIcon = Icons.Rounded.Code,
                modifier = Modifier.weight(1f),
                testTag = "console_command_input"
            )
            Surface(
                onClick = { onSendCommand(cmd); cmd = "" },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(52.dp)
                    .testTag("console_send_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send command",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayersTab(onSendCommand: (String) -> Unit) {
    val lunar = LocalLunarColors.current
    var playerName by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            GlassCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TintedIconBadge(Icons.Rounded.Group, lunar.teal, 38.dp)
                    Text("Player Moderation", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Commands execute directly inside the server tmux session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FrostedTextField(
                    value = playerName,
                    onValueChange = { playerName = it },
                    placeholder = "Player Username",
                    leadingIcon = Icons.Rounded.Group
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { if (playerName.isNotBlank()) onSendCommand("op $playerName") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("OP") }
                    OutlinedButton(onClick = { if (playerName.isNotBlank()) onSendCommand("deop $playerName") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("De-OP") }
                    OutlinedButton(onClick = { if (playerName.isNotBlank()) onSendCommand("whitelist add $playerName") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Whitelist") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { if (playerName.isNotBlank()) onSendCommand("kick $playerName") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Kick") }
                    OutlinedButton(onClick = { if (playerName.isNotBlank()) onSendCommand("ban $playerName") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Ban") }
                    OutlinedButton(onClick = { onSendCommand("list") }, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("List") }
                }
            }
        }
    }
}

@Composable
private fun FilesTab(state: MoonHostUiState, onRefreshFiles: (String) -> Unit) {
    val lunar = LocalLunarColors.current
    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            GlassCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "/${state.currentFileSubPath}",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (state.currentFileSubPath.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    val parent = state.currentFileSubPath.substringBeforeLast('/', "")
                                    onRefreshFiles(parent)
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("Up") }
                        }
                        Surface(
                            onClick = { onRefreshFiles(state.currentFileSubPath) },
                            shape = CircleShape,
                            color = lunar.fieldSurface,
                            modifier = Modifier.minimumInteractiveComponentSize().size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh files", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
        if (state.remoteFiles.isEmpty()) {
            item {
                GlassCard {
                    Text(
                        "No remote files listed. Connect Termux SSH to browse SFTP files.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(state.remoteFiles, key = { it.path }) { entry ->
                GlassCard(
                    onClick = if (entry.isDirectory) { { onRefreshFiles(entry.path) } } else null,
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TintedIconBadge(
                            icon = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                            tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else lunar.teal,
                            size = 38.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            if (!entry.isDirectory) {
                                Text("${entry.sizeBytes} bytes", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SoftwareTab(server: ServerMetadata, def: com.example.core.network.MinecraftSoftwareDef) {
    val lunar = LocalLunarColors.current
    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            GlassCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TintedIconBadge(Icons.Rounded.Code, lunar.violet, 40.dp)
                    Column {
                        Text("${def.displayName} ${server.minecraftVersion}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(def.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(def.supportKind.name, MaterialTheme.colorScheme.primary, dot = false)
                    StatusPill(def.addonEcosystem.name, lunar.teal, dot = false)
                }
                if (def.notice != null) {
                    Text(def.notice, style = MaterialTheme.typography.bodySmall, color = lunar.warning)
                }
            }
        }
    }
}

@Composable
private fun OptionsTab(initialProps: String, onSave: (String) -> Unit) {
    val lunar = LocalLunarColors.current
    var content by remember(initialProps) { mutableStateOf(initialProps) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TintedIconBadge(Icons.Rounded.Tune, MaterialTheme.colorScheme.primary, 36.dp)
            Text("server.properties Editor", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = lunar.fieldSurface,
            border = BorderStroke(1.dp, lunar.cardBorder),
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                modifier = Modifier.fillMaxSize(),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent
                ),
                placeholder = { Text("Connect SSH to load server.properties") }
            )
        }
        GradientPrimaryButton(
            text = tr("save"),
            onClick = { onSave(content) },
            testTag = "save_properties_button"
        )
    }
}

@Composable
private fun WorldsTab(onBackup: () -> Unit, onSendCommand: (String) -> Unit) {
    val lunar = LocalLunarColors.current
    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            GlassCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TintedIconBadge(Icons.Rounded.Public, lunar.online, 38.dp)
                    Text("World Safety Controls", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Flush world chunks safely before copying or restoring world folders (world, world_nether, world_the_end).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FrostedPillButton(text = "Flush World Saves (save-all flush)", onClick = { onSendCommand("save-all flush") })
                FrostedPillButton(text = "Force Restore Saving (save-on)", onClick = { onSendCommand("save-on") })
                GradientPrimaryButton(text = tr("create_backup"), icon = Icons.Rounded.Backup, onClick = onBackup)
            }
        }
    }
}

@Composable
private fun AddonResolverTab(
    label: String,
    isCompatibleServer: Boolean,
    server: ServerMetadata,
    state: MoonHostUiState,
    onResolve: (String, String, String) -> Unit,
    onDismissError: () -> Unit
) {
    val lunar = LocalLunarColors.current
    var url by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            GlassCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TintedIconBadge(Icons.Rounded.Extension, lunar.violet, 38.dp)
                    Text("$label URL Resolver", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Supports Modrinth v2, GitHub Releases, GitLab Releases v4, direct HTTPS .jar/.zip, and CurseForge (when configured in Secrets).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!isCompatibleServer) {
                    Text(
                        "Warning: ${server.software} is not compatible with this addon ecosystem. MoonHost will warn and block incompatible installs.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                FrostedTextField(
                    value = url,
                    onValueChange = { url = it },
                    placeholder = "https://modrinth.com/plugin/...",
                    leadingIcon = Icons.Rounded.Search,
                    testTag = "addon_url_input"
                )
                if (state.isResolvingAddon) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp))
                    }
                } else {
                    GradientPrimaryButton(
                        text = "Inspect & Verify Compatibility",
                        enabled = url.isNotBlank(),
                        onClick = { onResolve(url, server.software, server.minecraftVersion) },
                        testTag = "addon_resolve_button"
                    )
                }
            }
        }
        if (state.addonError != null) {
            item { ErrorBanner(error = state.addonError, onDismiss = onDismissError) }
        }
        items(state.resolvedAddons, key = { it.downloadUrl }) { item ->
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${item.fileName} • ${item.versionLabel} (${item.source.label})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StatusPill(item.ecosystem.name.substringBefore('_'), MaterialTheme.colorScheme.primary, dot = false)
                }
                if (item.compatibilityWarning != null) {
                    Text(
                        item.compatibilityWarning,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (item.compatibilityWarning.startsWith("INCOMPATIBLE")) MaterialTheme.colorScheme.error else lunar.warning
                    )
                }
            }
        }
    }
}
