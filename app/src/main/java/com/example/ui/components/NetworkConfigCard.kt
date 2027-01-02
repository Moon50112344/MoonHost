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
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Info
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
import com.example.core.network.CustomDomainDnsHelper
import com.example.core.network.DnsCheckResult
import com.example.core.network.GeneratedDnsRecord
import com.example.core.network.NetworkClassifier
import com.example.ui.theme.LocalLunarColors

/**
 * Reusable Sky-Lunar Glass network connectivity selector supporting:
 * - LAN IP (local Wi-Fi)
 * - Public IP: Device Public IP OR strictly ZERO-ACCOUNT, ZERO-TOKEN TCP Tunnel (Pinggy free.pinggy.io:443)
 * - Custom Domain: Custom root domain or Subdomain ([sub].example.com) wizard with
 *   App -> Termux -> Public IP -> Tunnel -> Domain pipeline, required domain input,
 *   DNS access/permission prompt with copyable A / CNAME / SRV records, and Google DoH check.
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
    dnsCheckResult: DnsCheckResult? = null,
    isCheckingDns: Boolean = false,
    onCheckDns: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val lunar = LocalLunarColors.current
    val clipboard = LocalClipboardManager.current
    val isPublicGroup = mode == ServerNetworkMode.PUBLIC_DEVICE_IP || mode == ServerNetworkMode.PUBLIC_EXTERNAL_IP
    val localPort = portText.toIntOrNull()?.coerceIn(1, 65535) ?: 25565

    // Custom domain state (root vs subdomain, tunnel vs direct IP)
    var domainIsSubdomain by remember { mutableStateOf(false) }
    var subdomainLabel by remember { mutableStateOf("play") }
    var domainUseTunnel by remember { mutableStateOf(true) }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Primary 3-way selector: LAN IP | Public IP (No Account) | Custom Domain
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

        // Public IP 2-mode sub-selector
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
                        ServerNetworkMode.PUBLIC_EXTERNAL_IP -> tr("net_hint_zero_account_tunnel")
                        ServerNetworkMode.CUSTOM_DOMAIN -> tr("net_hint_domain")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // STRICTLY ZERO-ACCOUNT / ZERO-TOKEN PUBLIC TCP TUNNEL (Pinggy free.pinggy.io:443)
        if (mode == ServerNetworkMode.PUBLIC_EXTERNAL_IP) {
            val preset = FreeNetworkCatalog.tunnelPresets.first()
            val resolvedCmd = preset.commandTemplate.replace("{PORT}", localPort.toString())
            PinggyTunnelCard(
                presetName = preset.name,
                hostPort = preset.hostPort,
                command = resolvedCmd,
                isTunnelRunning = isTunnelRunning,
                isTunnelBusy = isTunnelBusy,
                activeTunnelAddress = activeTunnelAddress,
                onCopy = { clipboard.setText(AnnotatedString(it)) },
                onStartPinggyTunnel = onStartPinggyTunnel,
                onStopPinggyTunnel = onStopPinggyTunnel,
                onRefreshPinggyTunnel = onRefreshPinggyTunnel
            )

            // Honest verification badge explaining removed account-based services
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = lunar.fieldSurface,
                border = BorderStroke(1.dp, lunar.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Text(
                        text = tr("tunnel_verified_no_account_note"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Address & Port fields
        FrostedTextField(
            value = address,
            onValueChange = { next ->
                if (mode == ServerNetworkMode.CUSTOM_DOMAIN) {
                    onAddressChange(CustomDomainDnsHelper.normalizeDomain(next).ifBlank { next })
                } else {
                    onAddressChange(next)
                }
            },
            placeholder = when (mode) {
                ServerNetworkMode.LAN_IP -> tr("net_addr_placeholder_lan")
                ServerNetworkMode.PUBLIC_DEVICE_IP -> tr("net_addr_placeholder_public_device")
                ServerNetworkMode.PUBLIC_EXTERNAL_IP -> tr("net_addr_placeholder_external")
                ServerNetworkMode.CUSTOM_DOMAIN -> "example.com"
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

        // CUSTOM DOMAIN WIZARD:
        // App -> Termux -> Public IP -> Tunnel (auto-host) -> Domain
        if (mode == ServerNetworkMode.CUSTOM_DOMAIN) {
            val cleanRoot = CustomDomainDnsHelper.normalizeDomain(address)
            val hasValidRoot = CustomDomainDnsHelper.isValidDomainInput(cleanRoot)
            val cleanSub = CustomDomainDnsHelper.normalizeSubdomainLabel(subdomainLabel)
            val hasValidTarget = hasValidRoot && (!domainIsSubdomain || cleanSub.isNotBlank())
            val displayRoot = cleanRoot.ifBlank { "example.com" }
            val fullDomain = if (hasValidRoot) {
                CustomDomainDnsHelper.composeFullDomain(cleanRoot, domainIsSubdomain, cleanSub)
            } else ""
            val effectiveTunnelEp = activeTunnelAddress.ifBlank { cnameTarget.trim() }

            // 1. Choose Custom Domain (root) vs Subdomain — BOTH require entering the domain above
            Text(tr("domain_type_title"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NetworkChip(
                    label = tr("domain_type_root"),
                    selected = !domainIsSubdomain,
                    onClick = { domainIsSubdomain = false },
                    modifier = Modifier.weight(1f).testTag("domain_type_root")
                )
                NetworkChip(
                    label = tr("domain_type_subdomain"),
                    selected = domainIsSubdomain,
                    onClick = { domainIsSubdomain = true },
                    modifier = Modifier.weight(1f).testTag("domain_type_subdomain")
                )
            }

            if (domainIsSubdomain) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FrostedTextField(
                        value = subdomainLabel,
                        onValueChange = { subdomainLabel = CustomDomainDnsHelper.normalizeSubdomainLabel(it) },
                        placeholder = "sub",
                        leadingIcon = Icons.Rounded.Language,
                        modifier = Modifier.weight(1f),
                        testTag = "domain_subdomain_input"
                    )
                    Text(
                        text = ".$displayRoot",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (hasValidTarget) {
                    Text(
                        text = tr("domain_subdomain_preview", fullDomain),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!hasValidTarget) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = lunar.warning.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, lunar.warning.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = lunar.warning, modifier = Modifier.size(16.dp))
                        Text(
                            text = tr("domain_required_hint"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // 2. Routing pipeline selector: App -> Termux -> Tunnel -> Domain
            Text(tr("domain_route_mode_title"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NetworkChip(
                    label = tr("domain_route_tunnel"),
                    selected = domainUseTunnel,
                    onClick = { domainUseTunnel = true },
                    modifier = Modifier.weight(1f).testTag("domain_route_tunnel")
                )
                NetworkChip(
                    label = tr("domain_route_direct_ip"),
                    selected = !domainUseTunnel,
                    onClick = { domainUseTunnel = false },
                    modifier = Modifier.weight(1f).testTag("domain_route_direct_ip")
                )
            }

            // Visual pipeline summary card: App -> Termux -> Public IP -> Tunnel -> Domain
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(tr("domain_pipeline_title"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPill("App", MaterialTheme.colorScheme.primary, dot = false)
                        Icon(Icons.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        StatusPill("Termux :$localPort", lunar.teal, dot = false)
                        Icon(Icons.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        StatusPill(tr("domain_pipeline_ip_label"), lunar.violet, dot = false)
                        if (domainUseTunnel) {
                            Icon(Icons.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                            StatusPill("Tunnel (Pinggy / trycloudflare)", lunar.online, dot = false)
                        }
                        Icon(Icons.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        StatusPill(fullDomain.ifBlank { "example.com" }, MaterialTheme.colorScheme.primary, dot = false)
                    }
                    if (domainUseTunnel) {
                        Text(
                            text = tr("domain_trycloudflare_note"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (domainUseTunnel) {
                // Inline Tunnel launcher so user can generate the TCP endpoint without leaving Domain setup
                if (onStartPinggyTunnel != null && onStopPinggyTunnel != null) {
                    val preset = FreeNetworkCatalog.tunnelPresets.first()
                    PinggyTunnelCard(
                        presetName = preset.name,
                        hostPort = preset.hostPort,
                        command = preset.commandTemplate.replace("{PORT}", localPort.toString()),
                        isTunnelRunning = isTunnelRunning,
                        isTunnelBusy = isTunnelBusy,
                        activeTunnelAddress = activeTunnelAddress,
                        onCopy = { clipboard.setText(AnnotatedString(it)) },
                        onStartPinggyTunnel = onStartPinggyTunnel,
                        onStopPinggyTunnel = onStopPinggyTunnel,
                        onRefreshPinggyTunnel = onRefreshPinggyTunnel
                    )
                }
                FrostedTextField(
                    value = cnameTarget,
                    onValueChange = onCnameTargetChange,
                    placeholder = tr("domain_tunnel_target_placeholder"),
                    leadingIcon = Icons.Rounded.Dns,
                    testTag = "network_cname_input"
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FrostedTextField(
                        value = cnameTarget,
                        onValueChange = onCnameTargetChange,
                        placeholder = tr("domain_ip_target_placeholder"),
                        leadingIcon = Icons.Rounded.Router,
                        modifier = Modifier.weight(1f),
                        testTag = "network_cname_input"
                    )
                    OutlinedButton(
                        onClick = onDetectPublicIp,
                        enabled = !isDetectingIp,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.heightIn(min = 52.dp)
                    ) {
                        if (isDetectingIp) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Text(tr("net_detect_ip"))
                    }
                }
            }

            // 3. Generated DNS Records (A / CNAME / SRV) — shown ONLY after user enters a valid domain
            if (hasValidTarget) {
                val dnsRecords = remember(cleanRoot, domainIsSubdomain, cleanSub, domainUseTunnel, effectiveTunnelEp, cnameTarget, localPort) {
                    CustomDomainDnsHelper.buildDnsRecords(
                        rootDomain = cleanRoot,
                        isSubdomain = domainIsSubdomain,
                        subdomainLabel = cleanSub,
                        useTunnel = domainUseTunnel,
                        tunnelEndpoint = effectiveTunnelEp,
                        directIp = cnameTarget.trim(),
                        localPort = localPort
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = lunar.fieldSurface,
                    border = BorderStroke(1.dp, lunar.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tr("domain_dns_records_title"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = tr("domain_dns_permission_prompt", fullDomain),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = tr("domain_dns_only_warning"),
                            style = MaterialTheme.typography.labelSmall,
                            color = lunar.warning,
                            fontWeight = FontWeight.SemiBold
                        )
                        dnsRecords.forEach { rec ->
                            DnsRecordCard(record = rec, onCopy = { clipboard.setText(AnnotatedString(it)) })
                        }
                    }
                }
            }

            // 4. Real DNS-over-HTTPS verification button
            if (onCheckDns != null && hasValidTarget) {
                OutlinedButton(
                    onClick = { onCheckDns(fullDomain) },
                    enabled = !isCheckingDns,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("check_dns_button")
                ) {
                    if (isCheckingDns) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(tr("domain_check_dns_button"), fontWeight = FontWeight.Bold)
                }

                when (dnsCheckResult) {
                    is DnsCheckResult.Found -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = lunar.online.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, lunar.online.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = lunar.online, modifier = Modifier.size(16.dp))
                                    Text("DNS OK: ${dnsCheckResult.domain}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = lunar.online)
                                }
                                if (dnsCheckResult.srvAnswers.isNotEmpty()) {
                                    Text("SRV: ${dnsCheckResult.srvAnswers.joinToString()}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                                }
                                if (dnsCheckResult.cnameAnswers.isNotEmpty()) {
                                    Text("CNAME: ${dnsCheckResult.cnameAnswers.joinToString()}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                                }
                                if (dnsCheckResult.aAnswers.isNotEmpty()) {
                                    Text("A: ${dnsCheckResult.aAnswers.joinToString()}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                    is DnsCheckResult.NotConfigured -> {
                        Text(dnsCheckResult.detail, style = MaterialTheme.typography.labelSmall, color = lunar.warning)
                    }
                    is DnsCheckResult.Error -> {
                        Text(dnsCheckResult.message, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                    null -> Unit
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
private fun PinggyTunnelCard(
    presetName: String,
    hostPort: String,
    command: String,
    isTunnelRunning: Boolean,
    isTunnelBusy: Boolean,
    activeTunnelAddress: String,
    onCopy: (String) -> Unit,
    onStartPinggyTunnel: (() -> Unit)?,
    onStopPinggyTunnel: (() -> Unit)?,
    onRefreshPinggyTunnel: (() -> Unit)?
) {
    val lunar = LocalLunarColors.current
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(presetName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        StatusPill(tr("tunnel_no_account_badge"), lunar.online, dot = false)
                    }
                    Text(hostPort, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontFamily = FontFamily.Monospace)
                }
                IconButton(onClick = { onCopy(command) }) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy tunnel command", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                }
            }
            Text(tr("tunnel_note_pinggy"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, lunar.cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = command,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(10.dp)
                )
            }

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
                        IconButton(onClick = { onCopy(activeTunnelAddress) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy live address", tint = lunar.online, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            } else if (isTunnelBusy) {
                Text(
                    text = tr("tunnel_waiting_address"),
                    style = MaterialTheme.typography.labelSmall,
                    color = lunar.warning
                )
            }

            if (onStartPinggyTunnel != null && onStopPinggyTunnel != null) {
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

@Composable
private fun DnsRecordCard(
    record: GeneratedDnsRecord,
    onCopy: (String) -> Unit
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
            StatusPill(record.type, MaterialTheme.colorScheme.primary, dot = false)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Name: ${record.name}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                if (record.type == "SRV" && record.priority != null && record.weight != null && record.port != null) {
                    Text(
                        "Priority: ${record.priority}  Weight: ${record.weight}  Port: ${record.port}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        "Target: ${record.value}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "Value: ${record.value}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (record.note.isNotBlank()) {
                    Text(
                        record.note,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = { onCopy(record.copyPayload()) }) {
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
