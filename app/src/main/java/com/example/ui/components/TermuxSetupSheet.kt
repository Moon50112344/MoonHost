package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.common.tr
import com.example.core.data.SshAuthMethod
import com.example.core.data.TermuxConnectionProfile
import com.example.core.ssh.TermuxScripts
import com.example.ui.theme.LocalLunarColors

/**
 * Editable Termux SSH setup dialog used in Settings so users who skipped
 * Termux onboarding (or want to change host/user/password) can configure it anytime.
 */
@Composable
fun TermuxSetupDialog(
    existingProfile: TermuxConnectionProfile?,
    onDismiss: () -> Unit,
    onSave: (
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
    ) -> Unit
) {
    val context = LocalContext.current
    val lunar = LocalLunarColors.current

    var host by remember(existingProfile?.id) {
        mutableStateOf(existingProfile?.host?.ifBlank { "127.0.0.1" } ?: "127.0.0.1")
    }
    var portStr by remember(existingProfile?.id) {
        mutableStateOf((existingProfile?.port ?: 8022).toString())
    }
    var username by remember(existingProfile?.id) {
        mutableStateOf(existingProfile?.username.orEmpty())
    }
    var authMethod by remember(existingProfile?.id) {
        mutableStateOf(existingProfile?.authMethod ?: SshAuthMethod.PASSWORD)
    }
    var password by remember(existingProfile?.id) {
        mutableStateOf(runCatching { existingProfile?.decryptedPassword().orEmpty() }.getOrDefault(""))
    }
    var privateKey by remember(existingProfile?.id) {
        mutableStateOf(runCatching { existingProfile?.decryptedPrivateKey().orEmpty() }.getOrDefault(""))
    }
    var passphrase by remember(existingProfile?.id) {
        mutableStateOf(runCatching { existingProfile?.decryptedPassphrase().orEmpty() }.getOrDefault(""))
    }
    var showPassword by remember { mutableStateOf(false) }
    var showPassphrase by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val errInvalidUser = tr("termux_err_invalid_user")
    val errInvalidPort = tr("termux_err_invalid_port")
    val copiedMsg = tr("copied_to_clipboard")

    fun submit(connectNow: Boolean) {
        val port = portStr.toIntOrNull()
        if (username.trim().isEmpty()) {
            validationError = errInvalidUser
            return
        }
        if (port == null || port !in 1..65535) {
            validationError = errInvalidPort
            return
        }
        val cleanHost = host.trim().ifBlank { "127.0.0.1" }
        val isLocal = cleanHost == "127.0.0.1" || cleanHost.equals("localhost", ignoreCase = true)
        onSave(
            existingProfile?.label ?: if (isLocal) "This Device (Termux)" else cleanHost,
            cleanHost,
            port.toString(),
            username.trim(),
            authMethod,
            password,
            privateKey,
            passphrase,
            isLocal,
            connectNow
        )
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        icon = { TintedIconBadge(Icons.Rounded.Terminal, MaterialTheme.colorScheme.primary, 46.dp) },
        title = {
            Text(tr("termux_setup_title"), fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    tr("termux_setup_desc"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it; validationError = null },
                        label = { Text(tr("termux_host_label")) },
                        placeholder = { Text("127.0.0.1") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Router, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier
                            .weight(1.7f)
                            .testTag("termux_setup_host_input")
                    )
                    OutlinedTextField(
                        value = portStr,
                        onValueChange = { if (it.all(Char::isDigit) && it.length <= 5) { portStr = it; validationError = null } },
                        label = { Text(tr("termux_port_label")) },
                        placeholder = { Text("8022") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("termux_setup_port_input")
                    )
                }

                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; validationError = null },
                    label = { Text(tr("termux_user_label")) },
                    placeholder = { Text("u0_a123") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("termux_setup_user_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        SshAuthMethod.PASSWORD to tr("termux_auth_password"),
                        SshAuthMethod.PRIVATE_KEY to tr("termux_auth_key")
                    ).forEach { (method, label) ->
                        val selected = authMethod == method
                        Surface(
                            onClick = { authMethod = method },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
                            border = if (selected) null else BorderStroke(1.dp, lunar.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (authMethod == SshAuthMethod.PASSWORD) {
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(tr("termux_pass_label")) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                    contentDescription = tr("toggle_password_visibility")
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("termux_setup_password_input")
                    )
                } else {
                    OutlinedTextField(
                        value = privateKey,
                        onValueChange = { privateKey = it },
                        label = { Text(tr("termux_private_key_label")) },
                        placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----") },
                        minLines = 3,
                        maxLines = 5,
                        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text(tr("termux_passphrase_label")) },
                        singleLine = true,
                        visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                Icon(
                                    if (showPassphrase) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                    contentDescription = tr("toggle_password_visibility")
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!validationError.isNullOrBlank()) {
                    Text(
                        validationError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Non-root & Official Google Play Store link
                Surface(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://play.google.com/store/apps/details?id=com.termux")
                                )
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = lunar.online.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, lunar.online.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Terminal, contentDescription = null, tint = lunar.online, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tr("termux_open_gplay"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = lunar.online)
                            Text(tr("termux_nonroot_note"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                // Collapsible Setup Guide commands (tap to copy)
                Surface(
                    onClick = { showGuide = !showGuide },
                    shape = RoundedCornerShape(14.dp),
                    color = lunar.fieldSurface,
                    border = BorderStroke(1.dp, lunar.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tr("termux_setup_guide"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Icon(
                            if (showGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                AnimatedVisibility(visible = showGuide) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        TermuxScripts.SETUP_COMMANDS.forEach { (title, cmd) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = lunar.fieldSurface,
                                border = BorderStroke(1.dp, lunar.cardBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Termux command", cmd))
                                        Toast.makeText(context, copiedMsg, Toast.LENGTH_SHORT).show()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(cmd, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = tr("copy"), modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { submit(connectNow = false) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("termux_setup_save_only_button")
                    ) {
                        Text(tr("save"))
                    }
                    Button(
                        onClick = { submit(connectNow = true) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("termux_setup_connect_button")
                    ) {
                        Text(tr("termux_save_and_test"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(tr("cancel")) }
        }
    )
}
