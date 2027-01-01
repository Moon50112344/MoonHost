package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.tr
import com.example.core.data.ServerMetadata
import com.example.core.security.ZipAnalysisReport
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FrostedPillButton
import com.example.ui.components.FrostedTextField
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalLunarColors
import com.example.ui.viewmodel.MoonHostUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServersAndImportScreen(
    state: MoonHostUiState,
    onOpenServer: (ServerMetadata) -> Unit,
    onGoCreate: () -> Unit,
    onAnalyzeLocalZip: (Uri, String) -> Unit,
    onAnalyzeRemoteZip: (String, Boolean) -> Unit,
    onConfirmImport: (ZipAnalysisReport, String) -> Unit,
    onClearImportReport: () -> Unit
) {
    val lunar = LocalLunarColors.current
    var query by remember { mutableStateOf("") }
    var showImportSheet by remember { mutableStateOf(false) }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onAnalyzeLocalZip(uri, uri.lastPathSegment ?: "local-server.zip")
        }
    }
    val filtered = remember(state.servers, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) state.servers
        else state.servers.filter {
            it.name.lowercase().contains(q) || it.software.lowercase().contains(q) || it.minecraftVersion.contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        tr("nav_servers"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        tr("your_servers", state.servers.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = { showImportSheet = true },
                        shape = RoundedCornerShape(16.dp),
                        color = lunar.glassCard,
                        border = BorderStroke(1.dp, lunar.cardBorder),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("servers_import_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.FolderZip, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(tr("import_word"), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Button(
                        onClick = onGoCreate,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("servers_create_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(tr("new_word"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            FrostedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = tr("search_servers_hint"),
                leadingIcon = Icons.Rounded.Search,
                testTag = "servers_search_input"
            )
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.FolderZip,
                    title = tr("no_servers_title"),
                    subtitle = tr("no_servers_desc"),
                    actionLabel = tr("import_word"),
                    onAction = { showImportSheet = true }
                )
            }
        } else {
            items(filtered, key = { it.id }) { srv ->
                val isLocked = !srv.lockOwnerDeviceId.isNullOrBlank() &&
                    (srv.lockExpiresAtMs ?: 0L) > System.currentTimeMillis()
                val isRunning = srv.lastKnownStatus == "RUNNING"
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
                                    "${srv.software} ${srv.minecraftVersion} • Java ${srv.javaMajor} • ${srv.ramMb} MB",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (isLocked) {
                                TintedIconBadge(
                                    icon = Icons.Rounded.Lock,
                                    tint = lunar.warning,
                                    size = 30.dp
                                )
                            }
                            StatusPill(
                                label = srv.lastKnownStatus,
                                color = if (isRunning) lunar.online else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showImportSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var remoteUrl by remember { mutableStateOf("") }
        var allowLocalLan by remember { mutableStateOf(false) }
        var serverName by remember { mutableStateOf("Imported Server") }

        ModalBottomSheet(
            onDismissRequest = { showImportSheet = false; onClearImportReport() },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(tr("import_server"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Choose a local ZIP via Android Storage Access Framework or stream an archive from HTTPS. GitHub blob URLs auto-convert to raw downloads.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FrostedPillButton(
                    text = "Select Local .ZIP Archive (SAF)",
                    leadingContent = {
                        TintedIconBadge(icon = Icons.Rounded.UploadFile, tint = MaterialTheme.colorScheme.primary, size = 32.dp)
                    },
                    onClick = { zipPicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                    testTag = "import_pick_zip_button"
                )

                FrostedTextField(
                    value = remoteUrl,
                    onValueChange = { remoteUrl = it },
                    placeholder = "https://github.com/owner/repo/blob/main/server.zip",
                    leadingIcon = Icons.Rounded.Link,
                    testTag = "import_url_input"
                )

                GlassCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Explicit Local-LAN Import", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Only enable for your own trusted LAN HTTP server.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = allowLocalLan, onCheckedChange = { allowLocalLan = it })
                    }
                }

                if (state.isAnalyzingImport) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                } else {
                    GradientPrimaryButton(
                        text = "Download & Analyze Structure",
                        icon = Icons.Rounded.CloudDownload,
                        enabled = remoteUrl.isNotBlank(),
                        onClick = { onAnalyzeRemoteZip(remoteUrl, allowLocalLan) },
                        testTag = "import_analyze_url_button"
                    )
                }

                val report = state.importReport
                if (report != null) {
                    GlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Analysis Report", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            StatusPill(
                                label = if (report.isValidZip) report.detectedSoftware else "Invalid",
                                color = if (report.isValidZip) lunar.online else MaterialTheme.colorScheme.error
                            )
                        }
                        Text(
                            "Entries: ${report.totalEntries} • Detected: ${report.detectedFiles.joinToString().ifBlank { "none" }}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (report.blockedUnsafeEntries.isNotEmpty()) {
                            Text(
                                "Blocked unsafe ZIP-Slip entries: ${report.blockedUnsafeEntries.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        if (report.hasMissingItems) {
                            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = lunar.warning, modifier = Modifier.size(16.dp))
                                Column {
                                    Text(
                                        "Optional/missing items (non-fatal):",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = lunar.warning
                                    )
                                    Text(
                                        (report.missingRecommended + report.missingOptional).joinToString(", "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        FrostedTextField(
                            value = serverName,
                            onValueChange = { if (it.length <= 40) serverName = it },
                            placeholder = "Server Display Name"
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { zipPicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) { Text(tr("upload_missing_files")) }
                            GradientPrimaryButton(
                                text = tr("continue_anyway"),
                                enabled = report.isValidZip,
                                onClick = {
                                    onConfirmImport(report, serverName)
                                    showImportSheet = false
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "import_continue_anyway_button"
                            )
                        }
                    }
                }
            }
        }
    }
}
