package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.tr
import com.example.core.data.ServerMetadata
import com.example.core.network.NetworkClassifier
import com.example.core.network.SlpResult
import com.example.ui.components.AvatarPortrait
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FrostedPillButton
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.MetricTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalLunarColors
import com.example.ui.viewmodel.MoonHostUiState
import com.example.ui.viewmodel.SshConnectionStatus

@Composable
fun DashboardScreen(
    state: MoonHostUiState,
    onConnectTermux: () -> Unit,
    onRefreshReconcile: () -> Unit,
    onProbeMinecraft: (String, Int) -> Unit,
    onOpenServer: (ServerMetadata) -> Unit,
    onStartServer: (ServerMetadata) -> Unit,
    onGoCreate: () -> Unit,
    onGoSettings: () -> Unit,
    onDismissError: () -> Unit
) {
    val lunar = LocalLunarColors.current
    val greetingName = state.profile?.displayName?.ifBlank { "Explorer" } ?: "Explorer"
    val sshConnected = state.sshStatus is SshConnectionStatus.Connected
    val primaryServer = state.servers.firstOrNull()
    val hostForReachability = primaryServer?.effectivePlayerHost(state.activeConnection?.host)
        ?: state.activeConnection?.host ?: "127.0.0.1"
    val portForReachability = primaryServer?.effectivePlayerPort() ?: 25565
    val netClass = NetworkClassifier.classifyHost(hostForReachability)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Greeting Header with AvatarPortrait + Frosted Refresh Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AvatarPortrait(
                        localAvatarUri = state.localPrefs.localAvatarUri,
                        size = 48.dp
                    )
                    Column {
                        Text(
                            text = tr("welcome_user", greetingName),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = tr("control_center"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    onClick = onRefreshReconcile,
                    shape = CircleShape,
                    color = lunar.glassCard,
                    border = BorderStroke(1.dp, lunar.cardBorder),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .testTag("dashboard_refresh_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh status",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        if (state.error != null) {
            item { ErrorBanner(error = state.error, onDismiss = onDismissError) }
        }

        // 1. SSH Control Channel Glass Card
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
                        TintedIconBadge(
                            icon = Icons.Rounded.Terminal,
                            tint = MaterialTheme.colorScheme.primary,
                            size = 38.dp
                        )
                        Column {
                            Text(
                                tr("ssh_channel"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            val conn = state.activeConnection
                            Text(
                                text = if (conn != null) "${conn.username}@${conn.host}:${conn.port}" else tr("configure_termux"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    when (val ssh = state.sshStatus) {
                        is SshConnectionStatus.Connected -> StatusPill("${ssh.latencyMs}ms", lunar.online)
                        is SshConnectionStatus.Connecting -> StatusPill(tr("status_connecting"), lunar.warning)
                        is SshConnectionStatus.Failed -> StatusPill(tr("status_error"), MaterialTheme.colorScheme.error)
                        SshConnectionStatus.Disconnected -> StatusPill(tr("status_disconnected"), MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val conn = state.activeConnection
                if (!sshConnected) {
                    GradientPrimaryButton(
                        text = if (conn != null) tr("connect_ssh") else tr("configure_termux"),
                        icon = Icons.Rounded.Terminal,
                        onClick = if (conn != null) onConnectTermux else onGoSettings,
                        testTag = "dashboard_connect_ssh_button"
                    )
                } else {
                    FrostedPillButton(
                        text = tr("reconcile_servers"),
                        onClick = onRefreshReconcile
                    )
                }
            }
        }

        // 2. Real Minecraft Player Reachability Card (VarInt Server List Ping)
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
                        TintedIconBadge(
                            icon = Icons.Rounded.NetworkCheck,
                            tint = lunar.teal,
                            size = 38.dp
                        )
                        Text(
                            tr("player_reachability"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    when (state.slpStatus) {
                        is SlpResult.VerifiedMinecraft -> StatusPill(tr("verified_minecraft"), lunar.online)
                        is SlpResult.ProtocolError -> StatusPill(tr("status_error"), lunar.warning)
                        is SlpResult.Timeout -> StatusPill(tr("status_error"), MaterialTheme.colorScheme.error)
                        is SlpResult.Offline -> StatusPill(tr("status_disconnected"), MaterialTheme.colorScheme.onSurfaceVariant)
                        is SlpResult.Unverified -> StatusPill(tr("unverified_status"), MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    text = when (val slp = state.slpStatus) {
                        is SlpResult.VerifiedMinecraft -> "${slp.versionName} • ${slp.onlinePlayers}/${slp.maxPlayers} • ${slp.latencyMs}ms"
                        is SlpResult.ProtocolError -> slp.reason
                        is SlpResult.Timeout -> "TCP 25565 timed out on ${slp.host}."
                        is SlpResult.Offline -> "Port ${slp.port} closed or unreachable (${slp.reason})."
                        is SlpResult.Unverified -> "${netClass.summary}. Run a real status ping to verify Minecraft protocol."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = netClass.playerGuidance,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FrostedPillButton(
                    text = tr("ping_mc_server"),
                    onClick = { onProbeMinecraft(hostForReachability, portForReachability) },
                    testTag = "dashboard_probe_slp_button"
                )
            }
        }

        // 3. Hardware Metrics with rounded progress bars (honest Termux probe values only)
        item {
            SectionHeader(tr("termux_hardware"))
            val hw = state.hardwareMetrics
            val ramProgress = if (hw != null && hw.totalRamMb > 0) {
                ((hw.totalRamMb - hw.availableRamMb).toFloat() / hw.totalRamMb.toFloat()).coerceIn(0f, 1f)
            } else null
            val diskProgress = if (hw != null && hw.totalDiskMb > 0) {
                ((hw.totalDiskMb - hw.availableDiskMb).toFloat() / hw.totalDiskMb.toFloat()).coerceIn(0f, 1f)
            } else null

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                MetricTile(
                    label = tr("ram_free"),
                    value = if (hw != null && hw.totalRamMb > 0) "${hw.availableRamMb} MB" else "—",
                    subtitle = if (hw != null && hw.totalRamMb > 0) "/ ${hw.totalRamMb} MB" else tr("connect_ssh"),
                    icon = Icons.Rounded.Memory,
                    tint = MaterialTheme.colorScheme.primary,
                    progress = ramProgress,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = tr("disk_free"),
                    value = if (hw != null && hw.totalDiskMb > 0) "${hw.availableDiskMb / 1024} GB" else "—",
                    subtitle = if (hw != null) "${hw.cpuCores} cores • ${hw.architecture}" else tr("unverified_status"),
                    icon = Icons.Rounded.Storage,
                    tint = lunar.violet,
                    progress = diskProgress,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 4. Servers List
        item {
            SectionHeader(
                title = tr("your_servers", state.servers.size),
                actionLabel = tr("nav_create"),
                onAction = onGoCreate
            )
        }

        if (state.servers.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Dns,
                    title = tr("no_servers_title"),
                    subtitle = tr("no_servers_desc"),
                    actionLabel = tr("create_server"),
                    onAction = onGoCreate
                )
            }
        } else {
            items(state.servers, key = { it.id }) { srv ->
                val isRunning = srv.lastKnownStatus == "RUNNING"
                val isStale = state.lastVerifiedEpochMs == 0L || !sshConnected
                GlassCard(onClick = { onOpenServer(srv) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            TintedIconBadge(
                                icon = Icons.Rounded.Dns,
                                tint = if (isRunning) lunar.online else MaterialTheme.colorScheme.primary,
                                size = 42.dp
                            )
                            Column {
                                Text(srv.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${srv.software} ${srv.minecraftVersion} • ${srv.ramMb} MB • :${srv.serverPort}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (srv.publicAddress.isNotBlank()) {
                                    Text(
                                        "${srv.publicAddress}:${srv.effectivePlayerPort()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        StatusPill(
                            label = if (isStale) tr("stale_badge") else if (isRunning) tr("running_servers") else tr("stopped_servers"),
                            color = when {
                                isStale -> lunar.warning
                                isRunning -> lunar.online
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    if (!isRunning && sshConnected) {
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            Surface(
                                onClick = { onStartServer(srv) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        tr("start"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
