package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.LocalizationManager
import com.example.core.common.tr
import com.example.ui.components.AvatarPortrait
import com.example.ui.components.FrostedPillButton
import com.example.ui.components.GlassCard
import com.example.ui.components.LanguagePickerSheet
import com.example.ui.components.MoonHostLogo
import com.example.ui.components.SectionHeader
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalLunarColors
import com.example.ui.viewmodel.MoonHostUiState

@Composable
fun SettingsScreen(
    state: MoonHostUiState,
    userEmail: String?,
    onLanguageSelected: (String) -> Unit,
    onThemeSelected: (String) -> Unit,
    onAvatarPicked: (String) -> Unit = {},
    onResetHostKey: () -> Unit,
    onDisconnectSsh: () -> Unit,
    onEmergencyStopAll: () -> Unit,
    onClearDiagnostics: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val lunar = LocalLunarColors.current
    var showLangPicker by remember { mutableStateOf(false) }
    var confirmEmergencyStop by remember { mutableStateOf(false) }
    var confirmResetHostKey by remember { mutableStateOf(false) }
    val currentLang = LocalizationManager.languageForCode(state.localPrefs.languageCode)

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onAvatarPicked(uri.toString())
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
            Text(
                tr("nav_settings"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // Account Hero Card with AvatarPortrait picker
        item {
            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AvatarPortrait(
                        localAvatarUri = state.localPrefs.localAvatarUri,
                        size = 58.dp,
                        onEditClick = {
                            avatarPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.profile?.displayName?.ifBlank { "MoonHost Explorer" } ?: "MoonHost Explorer",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = userEmail ?: "Signed in",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Device: ${state.activeDeviceId}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FrostedPillButton(
                    text = tr("sign_out"),
                    leadingContent = {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = onSignOut,
                    testTag = "settings_sign_out_button"
                )
            }
        }

        item {
            SectionHeader(tr("settings_general"))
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
                        TintedIconBadge(Icons.Rounded.Language, MaterialTheme.colorScheme.primary, 38.dp)
                        Column {
                            Text(tr("step_language"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "${currentLang.nativeName} (${currentLang.englishName})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { showLangPicker = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_language_button")
                    ) {
                        Text(tr("change"))
                    }
                }

                HorizontalDivider(color = lunar.cardBorder)

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TintedIconBadge(Icons.Rounded.Palette, lunar.violet, 38.dp)
                    Text(tr("step_appearance"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "LIGHT" to tr("theme_light_short"),
                        "DARK" to tr("theme_dark_short"),
                        "SYSTEM" to tr("theme_system_short")
                    ).forEach { (mode, label) ->
                        val selected = state.localPrefs.themeMode == mode
                        Surface(
                            onClick = { onThemeSelected(mode) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
                            border = if (selected) null else BorderStroke(1.dp, lunar.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_theme_${mode.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionHeader(tr("settings_termux"))
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TintedIconBadge(Icons.Rounded.Security, lunar.teal, 38.dp)
                    Text("Pinned Host Key & Session", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                val conn = state.activeConnection
                Text(
                    if (conn != null) "Active profile: ${conn.username}@${conn.host}:${conn.port}" else "No active Termux profile configured.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onDisconnectSsh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text(tr("disconnect")) }
                    OutlinedButton(
                        onClick = { confirmResetHostKey = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) { Text("Reset Key") }
                }
            }
        }

        item {
            SectionHeader(tr("settings_background"))
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TintedIconBadge(Icons.Rounded.BatterySaver, lunar.warning, 38.dp)
                    Text("Android 13–15 Background Behavior", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Minecraft servers run independently inside Termux (tmux), NOT inside MoonHost's UI process. MoonHost uses only a short-lived transfer foreground service to comply with Android 15 limits. For uninterrupted hosting, disable battery optimization for Termux and run 'termux-wake-lock'.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            SectionHeader(tr("settings_emergency"))
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TintedIconBadge(Icons.Rounded.WarningAmber, MaterialTheme.colorScheme.error, 38.dp)
                    Text(tr("emergency_stop"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Emergency stop only terminates MoonHost-managed tmux sessions (mh_*). Unrelated Termux processes are never touched.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { confirmEmergencyStop = true },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("settings_emergency_stop_button")
                ) {
                    Text(tr("stop_all_servers"), fontWeight = FontWeight.Bold)
                }
                FrostedPillButton(
                    text = "Clear Local Diagnostics Cache",
                    leadingContent = {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    onClick = onClearDiagnostics
                )
            }
        }

        item {
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MoonHostLogo(size = 42.dp)
                    Column {
                        Text("MoonHost v1.0.0", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Built by Moon Studio • Self-hosted Minecraft management over Termux SSH/SFTP.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showLangPicker) {
        LanguagePickerSheet(
            selectedCode = state.localPrefs.languageCode,
            onSelect = { onLanguageSelected(it.code) },
            onDismiss = { showLangPicker = false }
        )
    }

    if (confirmEmergencyStop) {
        AlertDialog(
            onDismissRequest = { confirmEmergencyStop = false },
            shape = RoundedCornerShape(24.dp),
            icon = { TintedIconBadge(Icons.Rounded.WarningAmber, MaterialTheme.colorScheme.error, 46.dp) },
            title = { Text("Emergency Stop All?", fontWeight = FontWeight.Bold) },
            text = { Text("This sends graceful stop followed by verified PID termination ONLY to MoonHost-managed Minecraft servers (mh_*).") },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = { onEmergencyStopAll(); confirmEmergencyStop = false }
                ) { Text(tr("confirm")) }
            },
            dismissButton = { TextButton(onClick = { confirmEmergencyStop = false }) { Text(tr("cancel")) } }
        )
    }

    if (confirmResetHostKey) {
        AlertDialog(
            onDismissRequest = { confirmResetHostKey = false },
            shape = RoundedCornerShape(24.dp),
            icon = { TintedIconBadge(Icons.Rounded.Security, MaterialTheme.colorScheme.primary, 46.dp) },
            title = { Text("Reset Pinned Host Key?", fontWeight = FontWeight.Bold) },
            text = { Text("On the next SSH connection, MoonHost will prompt you to verify and approve the server's host fingerprint again.") },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(14.dp),
                    onClick = { onResetHostKey(); confirmResetHostKey = false }
                ) { Text(tr("confirm")) }
            },
            dismissButton = { TextButton(onClick = { confirmResetHostKey = false }) { Text(tr("cancel")) } }
        )
    }
}
