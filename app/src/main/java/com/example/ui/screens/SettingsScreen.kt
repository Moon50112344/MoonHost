package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.common.LocalizationManager
import com.example.core.common.tr
import com.example.ui.components.AvatarPortrait
import com.example.ui.components.FrostedPillButton
import com.example.ui.components.GlassCard
import com.example.ui.components.LanguagePickerSheet
import com.example.ui.components.MoonHostLogo
import com.example.core.data.SshAuthMethod
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.TermuxSetupDialog
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalLunarColors
import com.example.ui.viewmodel.MoonHostUiState

@Composable
fun SettingsScreen(
    state: MoonHostUiState,
    userEmail: String?,
    hasPasswordProvider: Boolean = false,
    onLanguageSelected: (String) -> Unit,
    onThemeSelected: (String) -> Unit,
    onAvatarPicked: (String) -> Unit = {},
    onResetHostKey: () -> Unit,
    onDisconnectSsh: () -> Unit,
    onConnectSsh: () -> Unit = {},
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
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onEmergencyStopAll: () -> Unit,
    onClearDiagnostics: () -> Unit,
    onOpenGuide: () -> Unit = {},
    onOpenTerms: () -> Unit = {},
    onChangePassword: (String, (Boolean, String?) -> Unit) -> Unit = { _, cb -> cb(false, null) },
    onChangeLinkedEmail: (String, (Boolean, String?) -> Unit) -> Unit = { _, cb -> cb(false, null) },
    onDeleteAccount: ((Boolean, String?) -> Unit) -> Unit = { cb -> cb(false, null) },
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val lunar = LocalLunarColors.current
    var showLangPicker by remember { mutableStateOf(false) }
    var confirmEmergencyStop by remember { mutableStateOf(false) }
    var confirmResetHostKey by remember { mutableStateOf(false) }
    var showTermuxSetup by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showChangeEmailDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }
    var deleteAccountBusy by remember { mutableStateOf(false) }

    val currentLang = LocalizationManager.languageForCode(state.localPrefs.languageCode)

    fun isNotifGranted(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isIgnoringBattery(): Boolean {
        val pm = context.getSystemService(PowerManager::class.java)
        return pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
    }

    var notifGranted by remember { mutableStateOf(isNotifGranted()) }
    var batteryUnrestricted by remember { mutableStateOf(isIgnoringBattery()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = isNotifGranted()
                batteryUnrestricted = isIgnoringBattery()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                )
            }
        }
    }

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

    fun openAppDetails() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
            )
        }
    }

    fun openNotificationSettings() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
            )
        }.onFailure { openAppDetails() }
    }

    fun openBatterySettings() {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }.onFailure { openAppDetails() }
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

        // Account Hero Card + Management Controls
        item {
            SectionHeader(tr("settings_account"))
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
                            text = userEmail ?: tr("status_connected"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = tr("settings_device_id", state.activeDeviceId),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = lunar.cardBorder)

                FrostedPillButton(
                    text = if (hasPasswordProvider) tr("account_change_password") else tr("account_set_password"),
                    leadingContent = {
                        Icon(
                            Icons.Rounded.LockReset,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = { showChangePasswordDialog = true },
                    testTag = "settings_change_password_button"
                )

                FrostedPillButton(
                    text = tr("account_change_email"),
                    leadingContent = {
                        Icon(
                            Icons.Rounded.AlternateEmail,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = { showChangeEmailDialog = true },
                    testTag = "settings_change_email_button"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_sign_out_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(tr("sign_out"), fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            deleteAccountError = null
                            showDeleteAccountDialog = true
                        },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_delete_account_button")
                    ) {
                        Icon(
                            Icons.Rounded.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(tr("delete_account"), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Permissions Card (Notifications + Battery + App Settings)
        item {
            SectionHeader(tr("settings_permissions"))
            GlassCard {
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
                        TintedIconBadge(
                            Icons.Rounded.NotificationsActive,
                            if (notifGranted) lunar.online else lunar.warning,
                            38.dp
                        )
                        Column {
                            Text(tr("perm_notifications_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                tr("perm_notifications_desc"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        label = if (notifGranted) tr("perm_granted") else tr("perm_missing"),
                        color = if (notifGranted) lunar.online else lunar.warning,
                        dot = true
                    )
                }

                if (!notifGranted) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openNotificationSettings()
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_grant_notif_button")
                        ) {
                            Text(tr("perm_grant_button"), fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = ::openNotificationSettings,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(tr("perm_open_settings"))
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = ::openNotificationSettings,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text(tr("perm_open_settings"))
                    }
                }

                HorizontalDivider(color = lunar.cardBorder)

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
                        TintedIconBadge(
                            Icons.Rounded.BatterySaver,
                            if (batteryUnrestricted) lunar.online else lunar.warning,
                            38.dp
                        )
                        Column {
                            Text(tr("perm_battery_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                tr("perm_battery_desc"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        label = if (batteryUnrestricted) tr("perm_granted") else tr("perm_restricted"),
                        color = if (batteryUnrestricted) lunar.online else lunar.warning,
                        dot = true
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = ::openBatterySettings,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text(tr("perm_battery_button"))
                    }
                    OutlinedButton(
                        onClick = ::openAppDetails,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("settings_app_permissions_button")
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text(tr("perm_all_button"))
                    }
                }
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
                    Text(tr("settings_host_key_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                val conn = state.activeConnection
                Text(
                    if (conn != null) tr("settings_active_profile", "${conn.username}@${conn.host}:${conn.port}")
                    else tr("settings_no_profile"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FrostedPillButton(
                    text = if (conn != null) tr("termux_edit_setup_button") else tr("termux_setup_button"),
                    leadingContent = {
                        Icon(
                            Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = { showTermuxSetup = true },
                    testTag = "settings_termux_setup_button"
                )
                if (conn != null) {
                    Button(
                        onClick = onConnectSsh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_termux_connect_button")
                    ) {
                        Text(tr("connect_termux"), fontWeight = FontWeight.Bold)
                    }
                }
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
                    ) { Text(tr("settings_reset_key")) }
                }
            }
        }

        item {
            SectionHeader(tr("settings_background"))
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TintedIconBadge(Icons.Rounded.BatterySaver, lunar.warning, 38.dp)
                    Text(tr("settings_bg_title"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    tr("settings_bg_desc"),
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
                    tr("settings_emergency_desc"),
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
                    text = tr("settings_clear_cache"),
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
                            tr("settings_about_desc"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                FrostedPillButton(
                    text = tr("guide_open_button"),
                    leadingContent = {
                        Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    },
                    onClick = onOpenGuide,
                    testTag = "settings_guide_button"
                )
                FrostedPillButton(
                    text = "${tr("terms_of_service")} & ${tr("privacy_policy")}",
                    leadingContent = {
                        Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    },
                    onClick = onOpenTerms,
                    testTag = "settings_terms_button"
                )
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

    if (showTermuxSetup) {
        TermuxSetupDialog(
            existingProfile = state.activeConnection,
            onDismiss = { showTermuxSetup = false },
            onSave = onSaveTermuxProfile
        )
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            hasPasswordProvider = hasPasswordProvider,
            onDismiss = { showChangePasswordDialog = false },
            onSubmit = onChangePassword
        )
    }

    if (showChangeEmailDialog) {
        ChangeEmailDialog(
            currentEmail = userEmail.orEmpty(),
            onDismiss = { showChangeEmailDialog = false },
            onSubmit = onChangeLinkedEmail
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { if (!deleteAccountBusy) showDeleteAccountDialog = false },
            shape = RoundedCornerShape(24.dp),
            icon = { TintedIconBadge(Icons.Rounded.DeleteForever, MaterialTheme.colorScheme.error, 46.dp) },
            title = { Text(tr("delete_account_dialog_title"), fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("delete_account_dialog_body"), style = MaterialTheme.typography.bodySmall)
                    if (!deleteAccountError.isNullOrBlank()) {
                        Text(
                            deleteAccountError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !deleteAccountBusy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        deleteAccountBusy = true
                        deleteAccountError = null
                        onDeleteAccount { ok, err ->
                            deleteAccountBusy = false
                            if (ok) showDeleteAccountDialog = false
                            else deleteAccountError = err
                        }
                    }
                ) {
                    if (deleteAccountBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    } else {
                        Text(tr("delete_account"), fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !deleteAccountBusy,
                    onClick = { showDeleteAccountDialog = false }
                ) { Text(tr("cancel")) }
            }
        )
    }

    if (confirmEmergencyStop) {
        AlertDialog(
            onDismissRequest = { confirmEmergencyStop = false },
            shape = RoundedCornerShape(24.dp),
            icon = { TintedIconBadge(Icons.Rounded.WarningAmber, MaterialTheme.colorScheme.error, 46.dp) },
            title = { Text(tr("settings_emergency_dialog_title"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("settings_emergency_dialog_body")) },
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
            title = { Text(tr("settings_reset_key_title"), fontWeight = FontWeight.Bold) },
            text = { Text(tr("settings_reset_key_body")) },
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

@Composable
private fun ChangePasswordDialog(
    hasPasswordProvider: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String, (Boolean, String?) -> Unit) -> Unit
) {
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val mismatchText = tr("auth_err_password_mismatch")

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        icon = { TintedIconBadge(Icons.Rounded.LockReset, MaterialTheme.colorScheme.primary, 46.dp) },
        title = {
            Text(
                if (hasPasswordProvider) tr("account_change_password") else tr("account_set_password"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (hasPasswordProvider) tr("account_change_password_desc") else tr("account_set_password_desc"),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it; errorMsg = null },
                    label = { Text(tr("password_label")) },
                    singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(
                                if (showPass) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                contentDescription = null
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("change_password_input")
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it; errorMsg = null },
                    label = { Text(tr("confirm_password")) },
                    singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().testTag("change_password_confirm_input")
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && newPassword.isNotBlank() && confirmPassword.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                onClick = {
                    if (newPassword != confirmPassword) {
                        errorMsg = mismatchText
                        return@Button
                    }
                    busy = true
                    errorMsg = null
                    onSubmit(newPassword) { ok, err ->
                        busy = false
                        if (ok) onDismiss() else errorMsg = err
                    }
                }
            ) {
                if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Text(tr("save"))
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text(tr("cancel")) }
        }
    )
}

@Composable
private fun ChangeEmailDialog(
    currentEmail: String,
    onDismiss: () -> Unit,
    onSubmit: (String, (Boolean, String?) -> Unit) -> Unit
) {
    var newEmail by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        icon = { TintedIconBadge(Icons.Rounded.AlternateEmail, MaterialTheme.colorScheme.primary, 46.dp) },
        title = { Text(tr("account_change_email"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tr("account_change_email_desc", currentEmail),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = newEmail,
                    onValueChange = { newEmail = it; errorMsg = null },
                    label = { Text(tr("email_label")) },
                    placeholder = { Text("example@gmail.com") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth().testTag("change_email_input")
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && newEmail.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                onClick = {
                    busy = true
                    errorMsg = null
                    onSubmit(newEmail.trim()) { ok, err ->
                        busy = false
                        if (ok) onDismiss() else errorMsg = err
                    }
                }
            ) {
                if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Text(tr("confirm"))
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text(tr("cancel")) }
        }
    )
}
