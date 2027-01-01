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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.FreeNetworkCatalog
import com.example.core.common.ServerRuntimePhase
import com.example.core.common.tr
import com.example.core.data.ServerMetadata
import com.example.core.data.SshAuthMethod
import com.example.ui.components.FrostedTextField
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.MoonHostLogo
import com.example.ui.components.SkyBackdrop
import com.example.ui.components.StatusPill
import com.example.ui.components.TermuxSetupDialog
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalLunarColors
import com.example.ui.theme.TerminalViewportBg
import com.example.ui.viewmodel.MoonHostUiState
import com.example.ui.viewmodel.SshConnectionStatus

/**
 * REAL interactive first-time setup guide (skippable anytime, also accessible from Settings).
 * Every button executes real Termux SSH, server creation, JAR download, startup, and Pinggy tunnel actions.
 */
@Composable
fun InteractiveGuideScreen(
    state: MoonHostUiState,
    onConnectTermux: () -> Unit,
    onSaveTermuxProfile: (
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
    ) -> Unit,
    onCreateRealServer: (name: String, software: String, version: String, ramMb: Int, port: Int, eulaAccepted: Boolean) -> Unit,
    onStartRealServer: (ServerMetadata) -> Unit,
    onStartPinggyTunnel: (ServerMetadata) -> Unit,
    onFinish: () -> Unit,
    onSkip: () -> Unit
) {
    BackHandler(onBack = onSkip)
    val lunar = LocalLunarColors.current
    val clipboard = LocalClipboardManager.current
    var step by remember { mutableIntStateOf(0) }
    var showTermuxDialog by remember { mutableStateOf(false) }

    // Real server creation form fields
    var serverName by remember { mutableStateOf("My MoonHost SMP") }
    var selectedSoftware by remember { mutableStateOf("PAPER") }
    var selectedVersion by remember { mutableStateOf("1.21.4") }
    var portText by remember { mutableStateOf("25565") }
    var ramMbText by remember { mutableStateOf("2048") }
    var eulaAccepted by remember { mutableStateOf(false) }

    val isSshConnected = state.sshStatus is SshConnectionStatus.Connected
    val targetServer = state.activeServer ?: state.servers.firstOrNull()
    val phase = targetServer?.let { state.phaseFor(it.id) } ?: ServerRuntimePhase.IDLE

    SkyBackdrop(showMountains = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            // Header with logo, progress, and Skip button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoonHostLogo(size = 38.dp)
                    Column {
                        Text(tr("guide_title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(tr("guide_step_label", step + 1, 4), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier.testTag("guide_skip_button")
                ) {
                    Text(tr("skip"), fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (step + 1) / 4f },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            )
            Spacer(Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (step) {
                    0 -> item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TintedIconBadge(Icons.Rounded.Terminal, MaterialTheme.colorScheme.primary, 42.dp)
                                Text(tr("guide_step1_title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Text(tr("guide_step1_desc"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            StatusPill(
                                label = if (isSshConnected) tr("status_connected") else tr("status_disconnected"),
                                color = if (isSshConnected) lunar.online else lunar.warning,
                                dot = true
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { showTermuxDialog = true },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text(tr("termux_setup_button"))
                                }
                                Button(
                                    onClick = onConnectTermux,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("guide_connect_termux_button")
                                ) {
                                    Text(tr("connect_termux"), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    1 -> item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TintedIconBadge(Icons.Rounded.Dns, lunar.violet, 42.dp)
                                Text(tr("guide_step2_title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Text(tr("guide_step2_desc"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            FrostedTextField(
                                value = serverName,
                                onValueChange = { serverName = it },
                                placeholder = "Server name",
                                leadingIcon = Icons.Rounded.Dns,
                                testTag = "guide_server_name_input"
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("PAPER", "FABRIC", "PURPUR", "VANILLA").forEach { sw ->
                                    val active = selectedSoftware == sw
                                    Surface(
                                        onClick = { selectedSoftware = sw },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (active) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
                                        border = if (active) null else BorderStroke(1.dp, lunar.cardBorder),
                                        modifier = Modifier.heightIn(min = 44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                            Text(sw, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                FrostedTextField(
                                    value = selectedVersion,
                                    onValueChange = { selectedVersion = it },
                                    placeholder = "1.21.4",
                                    leadingIcon = Icons.Rounded.Dns,
                                    modifier = Modifier.weight(1f)
                                )
                                FrostedTextField(
                                    value = portText,
                                    onValueChange = { if (it.all(Char::isDigit) && it.length <= 5) portText = it },
                                    placeholder = "25565",
                                    leadingIcon = Icons.Rounded.Public,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            FrostedTextField(
                                value = ramMbText,
                                onValueChange = { if (it.all(Char::isDigit) && it.length <= 5) ramMbText = it },
                                placeholder = "RAM (MB)",
                                leadingIcon = Icons.Rounded.Dns
                            )

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = eulaAccepted, onCheckedChange = { eulaAccepted = it })
                                Text(tr("guide_eula_accept"), style = MaterialTheme.typography.bodySmall)
                            }

                            if (targetServer != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = lunar.online.copy(alpha = 0.14f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = lunar.online, modifier = Modifier.size(18.dp))
                                        Text("${targetServer.name} (${targetServer.software} ${targetServer.minecraftVersion})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            GradientPrimaryButton(
                                text = tr("guide_create_real_button"),
                                enabled = eulaAccepted && !state.isLoading,
                                onClick = {
                                    onCreateRealServer(
                                        serverName.ifBlank { "My MoonHost SMP" },
                                        selectedSoftware,
                                        selectedVersion.ifBlank { "1.21.4" },
                                        ramMbText.toIntOrNull()?.coerceIn(512, 8192) ?: 2048,
                                        portText.toIntOrNull()?.coerceIn(1024, 65535) ?: 25565,
                                        eulaAccepted
                                    )
                                },
                                testTag = "guide_create_server_button"
                            )
                        }
                    }

                    2 -> item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TintedIconBadge(Icons.Rounded.PlayArrow, lunar.online, 42.dp)
                                Text(tr("guide_step3_title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Text(tr("guide_step3_desc"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            if (targetServer != null) {
                                Text(
                                    "${targetServer.name} • ${targetServer.software} ${targetServer.minecraftVersion}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Button(
                                    onClick = { onStartRealServer(targetServer) },
                                    enabled = phase != ServerRuntimePhase.DOWNLOADING_JAR && phase != ServerRuntimePhase.STARTING,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = lunar.online),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("guide_start_server_button")
                                ) {
                                    if (phase == ServerRuntimePhase.DOWNLOADING_JAR || phase == ServerRuntimePhase.STARTING || phase == ServerRuntimePhase.CHECKING) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(state.detailFor(targetServer.id).ifBlank { tr("srv_status_starting") })
                                    } else {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(tr("start"), fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                Text(tr("guide_no_server_yet"), style = MaterialTheme.typography.bodySmall, color = lunar.warning)
                            }

                            // Mini live colored console preview
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = TerminalViewportBg,
                                border = BorderStroke(1.dp, Color(0xFF1F3868)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    val preview = state.consoleEntries.takeLast(8)
                                    if (preview.isEmpty()) {
                                        Text(
                                            tr("console_empty_hint"),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = Color(0xFF93C5FD)
                                        )
                                    } else {
                                        preview.forEach { ColoredConsoleLine(it) }
                                    }
                                }
                            }
                        }
                    }

                    else -> item {
                        GlassCard {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                TintedIconBadge(Icons.Rounded.Public, MaterialTheme.colorScheme.primary, 42.dp)
                                Text(tr("guide_step4_title"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            Text(tr("guide_step4_desc"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                            val port = targetServer?.serverPort?.toInt() ?: 25565
                            val cmd = FreeNetworkCatalog.pinggyCommand(port)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = lunar.fieldSurface,
                                border = BorderStroke(1.dp, lunar.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(cmd, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { clipboard.setText(AnnotatedString(cmd)) }) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Pinggy command", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            if (targetServer != null) {
                                OutlinedButton(
                                    onClick = { onStartPinggyTunnel(targetServer) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Text(tr("tunnel_start_pinggy"), fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (state.activeTunnelAddress.isNotBlank()) {
                                StatusPill(state.activeTunnelAddress, lunar.online, dot = true)
                            }
                        }
                    }
                }
            }

            // Bottom Navigation Row
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (step > 0) {
                    OutlinedButton(
                        onClick = { step -= 1 },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) {
                        Text(tr("back"))
                    }
                }
                GradientPrimaryButton(
                    text = if (step < 3) tr("next") else tr("guide_finish_button"),
                    onClick = {
                        if (step < 3) step += 1 else onFinish()
                    },
                    modifier = Modifier.weight(1f),
                    testTag = if (step < 3) "guide_next_button" else "guide_finish_button"
                )
            }
        }
    }

    if (showTermuxDialog) {
        TermuxSetupDialog(
            existingProfile = state.activeConnection,
            onDismiss = { showTermuxDialog = false },
            onSave = onSaveTermuxProfile
        )
    }
}
