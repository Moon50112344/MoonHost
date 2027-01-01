package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.common.FreeNetworkCatalog
import com.example.core.common.tr
import com.example.core.data.ServerNetworkMode
import com.example.core.network.NetworkClassifier
import com.example.ui.theme.LocalLunarColors

/**
 * Reusable Sky-Lunar Glass network connectivity selector supporting:
 * - LAN IP (local Wi-Fi)
 * - Public IP: Device Public IP OR Free External Tunnel (Pinggy free.pinggy.io:443 one-tap on Termux, Portwarp, Portmap.io, Tailscale)
 * - Custom Domain: Required CNAME target + auto-generated _minecraft._tcp SRV record + free subdomain presets (ClouDNS, DuckDNS, FreeDNS)
 */
@Composable
fun NetworkModeEditor(
    mode: ServerNetworkMode,
    address: String,
    portText: String,
    note: String,
    isDetectingIp: Boolean,
    onModeChange: (ServerNetworkMode) -> Unit,
    onAddressChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onDetectPublicIp: () -> Unit,
    cnameTarget: String = "",
    onCnameTargetChange: (String) -> Unit = {},
    isTunnelRunning: Boolean = false,
    isTunnelBusy: Boolean = false,
    activeTunnelAddress: String = "",
    onStartPinggyTunnel: (() -> Unit)? = null,
    onStopPinggyTunnel: (() -> Unit)? = null,
    onRefreshPinggyTunnel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val lunar = LocalLunarColors.current
    val clipboard = LocalClipboardManager.current
    val isPublicGroup = mode == ServerNetworkMode.PUBLIC_DEVICE_IP || mode == ServerNetworkMode.PUBLIC_EXTERNAL_IP
    var selectedTunnelId by remember { mutableStateOf("pinggy") }
    val localPort = portText.toIntOrNull()?.coerceIn(1, 65535) ?: 25565

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Primary 3-way selector: LAN IP | Free Public/Domain (Zero Setup) | Custom Domain
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NetworkChip(
                label = tr("net_mode_lan"),
                selected = mode == ServerNetworkMode.LAN_IP,
                onClick = { onModeChange(ServerNetworkMode.LAN_IP) },
                modifier = Modifier.weight(1f).testTag("net_mode_lan")
            )
            NetworkChip(
                label = tr("net_mode_free_domain"),
                selected = isPublicGroup,
                onClick = {
                    if (!isPublicGroup) onModeChange(ServerNetworkMode.PUBLIC_EXTERNAL_IP)
                },
                modifier = Modifier.weight(1f).testTag("net_mode_public")
            )
            NetworkChip(
                label = tr("net_mode_domain"),
                selected = mode == ServerNetworkMode.CUSTOM_DOMAIN,
                onClick = { onModeChange(ServerNetworkMode.CUSTOM_DOMAIN) },
                modifier = Modifier.weight(1f).testTag("net_mode_domain")
            )
        }

        // Public IP / Free Auto-URL 2-mode sub-selector
        if (isPublicGroup) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NetworkChip(
                    label = tr("net_public_external"),
                    selected = mode == ServerNetworkMode.PUBLIC_EXTERNAL_IP,
                    onClick = { onModeChange(ServerNetworkMode.PUBLIC_EXTERNAL_IP) },
                    modifier = Modifier.weight(1f).testTag("net_public_external")
                )
                NetworkChip(
                    label = tr("net_public_device"),
                    selected = mode == ServerNetworkMode.PUBLIC_DEVICE_IP,
                    onClick = { onModeChange(ServerNetworkMode.PUBLIC_DEVICE_IP) },
                    modifier = Modifier.weight(1f).testTag("net_public_device")
                )
            }
        }

        // Contextual hint card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (mode == ServerNetworkMode.PUBLIC_EXTERNAL_IP) {
                lunar.online.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
            },
            border = BorderStroke(
                1.dp,
                if (mode == ServerNetworkMode.PUBLIC_EXTERNAL_IP) {
                    lunar.online.copy(alpha = 0.30f)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = when (mode) {
                        ServerNetworkMode.LAN_IP -> Icons.Rounded.Wifi
                        ServerNetworkMode.PUBLIC_DEVICE_IP -> Icons.Rounded.Router
                        ServerNetworkMode.PUBLIC_EXTERNAL_IP -> Icons.Rounded.Public
                        ServerNetworkMode.CUSTOM_DOMAIN -> Icons.Rounded.Language
                    },
                    contentDescription = null,
                    tint = if (mode == ServerNetworkMode.PUBLIC_EXTERNAL_IP) lunar.online else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = when (mode) {
                        ServerNetworkMode.LAN_IP -> tr("net_hint_lan")
                        ServerNetworkMode.PUBLIC_DEVICE_IP -> tr("net_hint_public_device")
                        ServerNetworkMode.PUBLIC_EXTERNAL_IP -> tr("net_hint_public_external")
                        ServerNetworkMode.CUSTOM_DOMAIN -> tr("net_hint_domain")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // FREE PUBLIC TUNNELS (Pinggy free.pinggy.io:443 & alternatives — zero token/password/account!)
        if (mode == ServerNetworkMode.PUBLIC_EXTERNAL_IP) {
            Text(
                tr("tunnel_presets_title"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FreeNetworkCatalog.tunnelPresets.forEach { preset ->
                    val selected = selectedTunnelId == preset.id
                    Surface(
                        onClick = { selectedTunnelId = preset.id },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
                        border = if (selected) null else BorderStroke(1.dp, lunar.cardBorder),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            val preset = FreeNetworkCatalog.tunnelPresets.firstOrNull { it.id == selectedTunnelId }
                ?: FreeNetworkCatalog.tunnelPresets.first()
            val resolvedCmd = preset.commandTemplate.replace("{PORT}", localPort.toString())

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = lunar.fieldSurface,
                border = BorderStroke(1.dp, lunar.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(preset.hostPort, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontFamily = FontFamily.Monospace)
                        }
                        IconButton(onClick = { clipboard.setText(AnnotatedString(resolvedCmd)) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy tunnel command", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(tr(preset.noteKey), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, lunar.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = resolvedCmd,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    // One-tap real Termux launch for free.pinggy.io:443
                    if (preset.supportsOneTapTermux && onStartPinggyTunnel != null && onStopPinggyTunnel != null) {
                        if (activeTunnelAddress.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = lunar.online.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, lunar.online.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tr("tunnel_live_label"), style = MaterialTheme.typography.labelSmall, color = lunar.online, fontWeight = FontWeight.Bold)
                                        Text(activeTunnelAddress, style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                    }
                                    IconButton(onClick = { clipboard.setText(AnnotatedString(activeTunnelAddress)) }) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy live address", tint = lunar.online, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (isTunnelRunning) {
                                Button(
                                    onClick = onStopPinggyTunnel,
                                    enabled = !isTunnelBusy,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("stop_pinggy_button")
                                ) {
                                    if (isTunnelBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                    else {
                                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(tr("tunnel_stop_pinggy"), fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (onRefreshPinggyTunnel != null) {
                                    OutlinedButton(
                                        onClick = onRefreshPinggyTunnel,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = tr("refresh"), modifier = Modifier.size(18.dp))
                                    }
                                }
                            } else {
                                Button(
                                    onClick = onStartPinggyTunnel,
                                    enabled = !isTunnelBusy,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = lunar.online),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("start_pinggy_button")
                                ) {
                                    if (isTunnelBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                    else {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(tr("tunnel_start_pinggy"), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Address & Port fields
        FrostedTextField(
            value = address,
            onValueChange = onAddressChange,
            placeholder = when (mode) {
                ServerNetworkMode.LAN_IP -> tr("net_addr_placeholder_lan")
                ServerNetworkMode.PUBLIC_DEVICE_IP -> tr("net_addr_placeholder_public_device")
                ServerNetworkMode.PUBLIC_EXTERNAL_IP -> tr("net_addr_placeholder_external")
                ServerNetworkMode.CUSTOM_DOMAIN -> tr("net_addr_placeholder_domain")
            },
            leadingIcon = when (mode) {
                ServerNetworkMode.LAN_IP -> Icons.Rounded.Wifi
                ServerNetworkMode.CUSTOM_DOMAIN -> Icons.Rounded.Language
                else -> Icons.Rounded.Dns
            },
            testTag = "network_address_input"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FrostedTextField(
                value = portText,
                onValueChange = { if (it.all(Char::isDigit) && it.length <= 5) onPortChange(it) },
                placeholder = tr("net_port_label"),
                leadingIcon = Icons.Rounded.Public,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
                testTag = "network_port_input"
            )
            if (mode == ServerNetworkMode.PUBLIC_DEVICE_IP) {
                OutlinedButton(
                    onClick = onDetectPublicIp,
                    enabled = !isDetectingIp,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .testTag("detect_public_ip_button")
                ) {
                    if (isDetectingIp) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text(tr("net_detect_ip"), maxLines = 1)
                    }
                }
            }
        }

        // CUSTOM DOMAIN: Required CNAME target + auto-computed _minecraft._tcp SRV + Free 3rd-party subdomain presets
        if (mode == ServerNetworkMode.CUSTOM_DOMAIN) {
            FrostedTextField(
                value = cnameTarget,
                onValueChange = onCnameTargetChange,
                placeholder = tr("domain_cname_placeholder"),
                leadingIcon = Icons.Rounded.Dns,
                testTag = "network_cname_input"
            )
            val displayDomain = address.trim().ifBlank { "play.yourdomain.com" }
            val displayTarget = cnameTarget.trim().ifBlank { activeTunnelAddress.substringBefore(':').ifBlank { "target.example.net" } }
            val srvName = "_minecraft._tcp.$displayDomain"

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = lunar.fieldSurface,
                border = BorderStroke(1.dp, lunar.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("domain_dns_records_title"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    DnsRecordRow("CNAME", displayDomain, displayTarget, clipboard::setText)
                    DnsRecordRow("SRV", srvName, "0 5 $localPort $displayTarget", clipboard::setText)
                    Text(tr("domain_cname_required_hint"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Text(tr("domain_free_providers_title"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FreeNetworkCatalog.domainPresets.forEach { provider ->
                    Surface(
                        onClick = {
                            if (address.isBlank()) onAddressChange(provider.suffixHint)
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = lunar.fieldSurface,
                        border = BorderStroke(1.dp, lunar.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(provider.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    StatusPill(
                                        label = if (provider.supportsSrv) "CNAME + SRV" else "Port 25565",
                                        color = if (provider.supportsSrv) lunar.online else MaterialTheme.colorScheme.primary,
                                        dot = false
                                    )
                                }
                                Text(provider.suffixHint, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                                Text(tr(provider.noteKey), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        // Optional free-text label ONLY (never asks for token, password, or account!)
        if (mode == ServerNetworkMode.PUBLIC_EXTERNAL_IP) {
            FrostedTextField(
                value = note,
                onValueChange = { if (it.length <= 120) onNoteChange(it) },
                placeholder = tr("net_external_note_placeholder"),
                leadingIcon = Icons.Rounded.Public,
                testTag = "network_external_note_input"
            )
        }

        if (address.isNotBlank()) {
            val classified = NetworkClassifier.classifyHost(address)
            Text(
                text = "${classified.summary} — ${classified.playerGuidance}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DnsRecordRow(
    type: String,
    host: String,
    value: String,
    onCopy: (AnnotatedString) -> Unit
) {
    val lunar = LocalLunarColors.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, lunar.cardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatusPill(type, MaterialTheme.colorScheme.primary, dot = false)
            Column(modifier = Modifier.weight(1f)) {
                Text(host, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Text(value, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { onCopy(AnnotatedString("$type $host -> $value")) }) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy DNS record", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun NetworkChip(
    label: String,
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
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
        }
    }
}

fun ServerNetworkMode.labelKey(): String = when (this) {
    ServerNetworkMode.LAN_IP -> "net_mode_lan"
    ServerNetworkMode.PUBLIC_DEVICE_IP -> "net_public_device"
    ServerNetworkMode.PUBLIC_EXTERNAL_IP -> "net_public_external"
    ServerNetworkMode.CUSTOM_DOMAIN -> "net_mode_domain"
}
