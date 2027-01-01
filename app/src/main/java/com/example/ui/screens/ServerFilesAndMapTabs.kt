package com.example.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.common.tr
import com.example.core.data.ServerMetadata
import com.example.core.ssh.RemoteFileEntry
import com.example.ui.components.FrostedPillButton
import com.example.ui.components.FrostedTextField
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalLunarColors
import com.example.ui.viewmodel.MoonHostUiState
import kotlinx.coroutines.delay

@Composable
fun AternosFilesTab(
    state: MoonHostUiState,
    onRefreshFiles: (String) -> Unit,
    onReadFile: (String, (String?) -> Unit) -> Unit,
    onSaveFile: (String, String) -> Unit,
    onCreateFile: (String, String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onUploadFile: (Uri) -> Unit = {},
    onUploadFolder: (Uri) -> Unit = {},
    onUploadZipExtract: (Uri) -> Unit = {}
) {
    val lunar = LocalLunarColors.current
    var editingPath by remember { mutableStateOf<String?>(null) }
    var editingContent by remember { mutableStateOf("") }
    var showCreateFile by remember { mutableStateOf(false) }
    var showCreateFolder by remember { mutableStateOf(false) }
    var showUploadModesDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<RemoteFileEntry?>(null) }
    var newEntryName by remember { mutableStateOf("") }

    val singleFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onUploadFile(uri)
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) onUploadFolder(uri)
    }
    val zipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onUploadZipExtract(uri)
    }

    LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Prominent 3-Mode Upload Hero Bar
        item {
            GlassCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tr("files_upload_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(tr("files_upload_subtitle"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = { showUploadModesDialog = true },
                        enabled = !state.isUploadingFiles,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("files_upload_open_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("files_upload_button"), fontWeight = FontWeight.Bold)
                    }
                }
                if (state.isUploadingFiles) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(5.dp))
                        Text(
                            state.uploadProgressLabel.ifBlank { tr("files_uploading") },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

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
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (state.currentFileSubPath.isNotEmpty()) {
                            OutlinedButton(
                                onClick = { onRefreshFiles(state.currentFileSubPath.substringBeforeLast('/', "")) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) { Text(tr("btn_up")) }
                        }
                        IconButton(onClick = { newEntryName = ""; showCreateFile = true }) {
                            Icon(Icons.Rounded.NoteAdd, contentDescription = tr("files_new_file"), tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { newEntryName = ""; showCreateFolder = true }) {
                            Icon(Icons.Rounded.CreateNewFolder, contentDescription = tr("files_new_folder"), tint = MaterialTheme.colorScheme.primary)
                        }
                        Surface(
                            onClick = { onRefreshFiles(state.currentFileSubPath) },
                            shape = CircleShape,
                            color = lunar.fieldSurface,
                            modifier = Modifier.minimumInteractiveComponentSize().size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Refresh, contentDescription = tr("refresh"), tint = MaterialTheme.colorScheme.primary)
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
                        tr("files_empty_hint"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(state.remoteFiles, key = { it.path }) { entry ->
                val isTextEditable = !entry.isDirectory && listOf(
                    ".properties", ".txt", ".json", ".yml", ".yaml", ".toml", ".log", ".cfg", ".conf", ".sh"
                ).any { entry.name.endsWith(it, ignoreCase = true) }

                GlassCard(
                    onClick = when {
                        entry.isDirectory -> { { onRefreshFiles(entry.path) } }
                        isTextEditable -> {
                            {
                                onReadFile(entry.path) { content ->
                                    if (content != null) {
                                        editingContent = content
                                        editingPath = entry.path
                                    }
                                }
                            }
                        }
                        else -> null
                    },
                    cornerRadius = 18.dp,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TintedIconBadge(
                            icon = if (entry.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                            tint = if (entry.isDirectory) MaterialTheme.colorScheme.primary else lunar.teal,
                            size = 38.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            if (!entry.isDirectory) {
                                Text(
                                    "${entry.sizeBytes} bytes${if (isTextEditable) " • ${tr("files_tap_edit")}" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = { pendingDelete = entry }) {
                            Icon(
                                Icons.Rounded.DeleteForever,
                                contentDescription = tr("delete"),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }

    val editTarget = editingPath
    if (editTarget != null) {
        AlertDialog(
            onDismissRequest = { editingPath = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text(editTarget, style = MaterialTheme.typography.titleSmall, fontFamily = FontFamily.Monospace) },
            text = {
                OutlinedTextField(
                    value = editingContent,
                    onValueChange = { editingContent = it },
                    minLines = 10,
                    maxLines = 16,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        onSaveFile(editTarget, editingContent)
                        editingPath = null
                    }
                ) { Text(tr("save")) }
            },
            dismissButton = { TextButton(onClick = { editingPath = null }) { Text(tr("cancel")) } }
        )
    }

    if (showCreateFile) {
        AlertDialog(
            onDismissRequest = { showCreateFile = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(tr("files_new_file"), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newEntryName,
                    onValueChange = { newEntryName = it },
                    placeholder = { Text("custom.yml") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newEntryName.isNotBlank() && !newEntryName.contains(".."),
                    onClick = {
                        val path = listOf(state.currentFileSubPath, newEntryName.trim()).filter { it.isNotEmpty() }.joinToString("/")
                        onCreateFile(path, "")
                        showCreateFile = false
                    }
                ) { Text(tr("confirm")) }
            },
            dismissButton = { TextButton(onClick = { showCreateFile = false }) { Text(tr("cancel")) } }
        )
    }

    if (showCreateFolder) {
        AlertDialog(
            onDismissRequest = { showCreateFolder = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text(tr("files_new_folder"), fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newEntryName,
                    onValueChange = { newEntryName = it },
                    placeholder = { Text("my_folder") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newEntryName.isNotBlank() && !newEntryName.contains(".."),
                    onClick = {
                        val path = listOf(state.currentFileSubPath, newEntryName.trim()).filter { it.isNotEmpty() }.joinToString("/")
                        onCreateFolder(path)
                        showCreateFolder = false
                    }
                ) { Text(tr("confirm")) }
            },
            dismissButton = { TextButton(onClick = { showCreateFolder = false }) { Text(tr("cancel")) } }
        )
    }

    val delTarget = pendingDelete
    if (delTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            shape = RoundedCornerShape(24.dp),
            title = { Text(tr("files_delete_confirm_title", delTarget.name), fontWeight = FontWeight.Bold) },
            text = { Text(tr("files_delete_confirm_body", delTarget.path)) },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteEntry(delTarget.path)
                        pendingDelete = null
                    }
                ) { Text(tr("delete")) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(tr("cancel")) } }
        )
    }

    if (showUploadModesDialog) {
        AlertDialog(
            onDismissRequest = { showUploadModesDialog = false },
            shape = RoundedCornerShape(24.dp),
            icon = { TintedIconBadge(Icons.Rounded.UploadFile, MaterialTheme.colorScheme.primary, 46.dp) },
            title = { Text(tr("files_upload_dialog_title"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tr("files_upload_dialog_desc", "/${state.currentFileSubPath}"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    UploadModeOptionCard(
                        icon = Icons.Rounded.InsertDriveFile,
                        tint = MaterialTheme.colorScheme.primary,
                        title = tr("files_upload_mode_file"),
                        subtitle = tr("files_upload_mode_file_desc"),
                        testTag = "upload_mode_file",
                        onClick = {
                            showUploadModesDialog = false
                            singleFileLauncher.launch(arrayOf("*/*"))
                        }
                    )
                    UploadModeOptionCard(
                        icon = Icons.Rounded.Folder,
                        tint = lunar.online,
                        title = tr("files_upload_mode_folder"),
                        subtitle = tr("files_upload_mode_folder_desc"),
                        testTag = "upload_mode_folder",
                        onClick = {
                            showUploadModesDialog = false
                            folderLauncher.launch(null)
                        }
                    )
                    UploadModeOptionCard(
                        icon = Icons.Rounded.FolderZip,
                        tint = lunar.violet,
                        title = tr("files_upload_mode_zip"),
                        subtitle = tr("files_upload_mode_zip_desc"),
                        testTag = "upload_mode_zip",
                        onClick = {
                            showUploadModesDialog = false
                            zipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                        }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showUploadModesDialog = false }) { Text(tr("cancel")) }
            }
        )
    }
}

@Composable
private fun UploadModeOptionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    val lunar = LocalLunarColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = lunar.fieldSurface,
        border = BorderStroke(1.dp, lunar.cardBorder),
        modifier = Modifier.fillMaxWidth().heightIn(min = 58.dp).testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TintedIconBadge(icon, tint, 40.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Real-time Live Map viewer (Dynmap :8123 / BlueMap :8100 / Squaremap :8080 / custom URL).
 * Never renders fabricated map tiles — displays real embedded WebView or setup instructions.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LiveMapTab(
    server: ServerMetadata,
    savedMapUrl: String,
    onSaveMapUrl: (String) -> Unit,
    onSendCommand: (String) -> Unit
) {
    val lunar = LocalLunarColors.current
    val hostHint = server.publicAddress.ifBlank { "127.0.0.1" }
    var urlInput by remember(server.id, savedMapUrl) { mutableStateOf(savedMapUrl) }
    var activeUrl by remember(server.id, savedMapUrl) { mutableStateOf(savedMapUrl) }
    var autoRefresh by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var webError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(autoRefresh, activeUrl) {
        while (autoRefresh && activeUrl.isNotBlank()) {
            delay(15_000L)
            refreshKey++
        }
    }

    val isValidWebUrl = remember(activeUrl) {
        activeUrl.startsWith("https://", ignoreCase = true) || activeUrl.startsWith("http://", ignoreCase = true)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassCard(contentPadding = PaddingValues(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TintedIconBadge(Icons.Rounded.Map, lunar.online, 34.dp)
                    Text(tr("map_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                StatusPill(
                    label = if (isValidWebUrl && webError == null) tr("map_live") else tr("map_unconfigured"),
                    color = if (isValidWebUrl && webError == null) lunar.online else lunar.warning
                )
            }
            FrostedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                placeholder = "http://$hostHint:8100",
                leadingIcon = Icons.Rounded.Link,
                testTag = "map_url_input"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                GradientPrimaryButton(
                    text = tr("map_load_button"),
                    onClick = {
                        val cleaned = urlInput.trim()
                        webError = null
                        activeUrl = cleaned
                        onSaveMapUrl(cleaned)
                        refreshKey++
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "map_load_button"
                )
                Surface(
                    onClick = { webError = null; refreshKey++ },
                    shape = CircleShape,
                    color = lunar.fieldSurface,
                    border = BorderStroke(1.dp, lunar.cardBorder),
                    modifier = Modifier.minimumInteractiveComponentSize().size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Refresh, contentDescription = tr("refresh"), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(tr("map_auto_refresh"), style = MaterialTheme.typography.bodySmall)
                Switch(checked = autoRefresh, onCheckedChange = { autoRefresh = it })
            }
        }

        if (!isValidWebUrl) {
            GlassCard {
                Text(tr("map_setup_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(tr("map_setup_desc"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { urlInput = "http://$hostHint:8100" }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("BlueMap :8100", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(onClick = { urlInput = "http://$hostHint:8123" }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("Dynmap :8123", style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(onClick = { urlInput = "http://$hostHint:8080" }, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("Squaremap", style = MaterialTheme.typography.labelSmall)
                    }
                }
                FrostedPillButton(
                    text = tr("map_check_plugins_btn"),
                    onClick = { onSendCommand("plugins") }
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, lunar.cardBorder),
                color = lunar.glassCard,
                modifier = Modifier.fillMaxWidth().weight(1f)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                webViewClient = object : WebViewClient() {
                                    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                        if (request?.isForMainFrame == true) {
                                            webError = error?.description?.toString() ?: "Map server unreachable"
                                        }
                                    }
                                }
                            }
                        },
                        update = { wv ->
                            val targetTag = "$activeUrl#$refreshKey"
                            if (wv.tag != targetTag) {
                                wv.tag = targetTag
                                wv.loadUrl(activeUrl)
                            }
                        }
                    )
                    if (webError != null) {
                        Surface(
                            color = lunar.glassCard.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.align(Alignment.Center).padding(16.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(tr("map_unreachable_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                                Text(webError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(tr("map_unreachable_hint"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
