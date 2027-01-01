package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.common.LocalizationManager
import com.example.core.common.MoonHostError
import com.example.core.common.tr
import com.example.core.data.SshAuthMethod
import com.example.core.ssh.HostKeyDecision
import com.example.core.ssh.TermuxScripts
import com.example.ui.components.AuthTopBar
import com.example.ui.components.AvatarPortrait
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FrostedTextField
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.SkyBackdrop
import com.example.ui.components.TermuxAppIcon
import com.example.ui.components.TintedIconBadge
import com.example.ui.components.flagEmojiForLanguage
import com.example.ui.theme.LocalLunarColors
import com.example.ui.theme.TerminalViewportBg
import com.example.ui.viewmodel.OnboardingDraft

@Composable
fun OnboardingScreen(
    draft: OnboardingDraft,
    error: MoonHostError?,
    pendingHostKeyPrompt: HostKeyDecision?,
    localAvatarUri: String = "",
    onAvatarPicked: (String) -> Unit = {},
    onUpdateDraft: ((OnboardingDraft) -> OnboardingDraft) -> Unit,
    onLanguageSelected: (String) -> Unit,
    onThemeSelected: (String) -> Unit,
    onComplete: (skipTermux: Boolean) -> Unit,
    onApproveHostKey: () -> Unit,
    onRejectHostKey: () -> Unit,
    onDismissError: () -> Unit
) {
    val context = LocalContext.current
    val lunar = LocalLunarColors.current
    var langQuery by remember { mutableStateOf("") }
    var copiedLabel by remember { mutableStateOf<String?>(null) }
    var showSshPassword by remember { mutableStateOf(false) }
    var showAdvancedTermux by remember { mutableStateOf(false) }
    var showTermuxLinksDialog by remember { mutableStateOf(false) }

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

    BackHandler(enabled = draft.step > 0) {
        onUpdateDraft { it.copy(step = (it.step - 1).coerceAtLeast(0)) }
    }

    SkyBackdrop(showMountains = false) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            AuthTopBar(
                onBack = if (draft.step > 0) {
                    { onUpdateDraft { it.copy(step = (it.step - 1).coerceAtLeast(0)) } }
                } else null,
                pillBack = false,
                stepText = "${draft.step + 1} / 4",
                progress = (draft.step + 1) / 4f
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 500.dp)
                    .align(Alignment.CenterHorizontally)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (error != null) {
                    ErrorBanner(error = error, onDismiss = onDismissError)
                }

                when (draft.step) {
                    // STEP 1 — Exact match to mockup Screen 6 ("Choose Language")
                    0 -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                tr("choose_language_title"),
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                tr("select_preferred_lang"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        FrostedTextField(
                            value = langQuery,
                            onValueChange = { langQuery = it },
                            placeholder = tr("search_languages"),
                            leadingIcon = Icons.Rounded.Search,
                            testTag = "onboarding_language_search"
                        )

                        val filteredLangs = remember(langQuery) {
                            val q = langQuery.trim().lowercase()
                            if (q.isEmpty()) LocalizationManager.allLanguages
                            else LocalizationManager.allLanguages.filter {
                                it.nativeName.lowercase().contains(q) ||
                                    it.englishName.lowercase().contains(q) ||
                                    it.code.lowercase().contains(q)
                            }
                        }

                        GlassCard(cornerRadius = 20.dp, contentPadding = PaddingValues(10.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                filteredLangs.forEach { lang ->
                                    val selected = draft.languageCode.equals(lang.code, ignoreCase = true)
                                    Surface(
                                        onClick = { onLanguageSelected(lang.code) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .testTag("lang_option_${lang.code}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(flagEmojiForLanguage(lang.code), fontSize = 24.sp)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = lang.nativeName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                                    color = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "(${lang.englishName})" + if (lang.isRtl) " • RTL" else "",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (selected) {
                                                Icon(
                                                    Icons.Rounded.Check,
                                                    contentDescription = "Selected",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        GradientPrimaryButton(
                            text = tr("next"),
                            onClick = { onUpdateDraft { it.copy(step = 1) } },
                            pill = true,
                            testTag = "onboarding_next_button"
                        )
                    }

                    // STEP 2 — Exact match to mockup Screen 7 ("What should we call you?")
                    1 -> {
                        Spacer(Modifier.height(24.dp))
                        AvatarPortrait(
                            localAvatarUri = localAvatarUri,
                            size = 132.dp,
                            onEditClick = {
                                avatarPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                        Spacer(Modifier.height(6.dp))
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                tr("what_should_we_call_you"),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                tr("name_hint"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(Modifier.height(6.dp))

                        Column(modifier = Modifier.fillMaxWidth()) {
                            FrostedTextField(
                                value = draft.displayName,
                                onValueChange = { v -> if (v.length <= 20) onUpdateDraft { it.copy(displayName = v) } },
                                placeholder = tr("enter_your_name"),
                                leadingIcon = Icons.Rounded.Person,
                                testTag = "onboarding_display_name_input"
                            )
                            Text(
                                text = "${draft.displayName.length}/20",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .padding(top = 6.dp, end = 6.dp)
                            )
                        }

                        Spacer(Modifier.height(10.dp))
                        GradientPrimaryButton(
                            text = tr("next"),
                            onClick = { onUpdateDraft { it.copy(step = 2) } },
                            pill = true,
                            testTag = "onboarding_next_button"
                        )
                        TextButton(
                            onClick = { onUpdateDraft { it.copy(step = 2) } },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                tr("skip"),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    // STEP 3 — Appearance Swatches
                    2 -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                tr("appearance_title"),
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                tr("appearance_subtitle"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val themeCards = listOf(
                            Triple("LIGHT", tr("theme_light"), Icons.Rounded.LightMode),
                            Triple("DARK", tr("theme_dark"), Icons.Rounded.DarkMode),
                            Triple("SYSTEM", tr("theme_system"), Icons.Rounded.SettingsBrightness)
                        )
                        themeCards.forEach { (mode, label, icon) ->
                            val selected = draft.themeMode == mode
                            val swatchColors = when (mode) {
                                "LIGHT" -> listOf(Color(0xFFECF4FF), Color(0xFF156CF6))
                                "DARK" -> listOf(Color(0xFF09142B), Color(0xFF539BFF))
                                else -> listOf(Color(0xFFCBDDF7), Color(0xFF1F3868))
                            }
                            Surface(
                                onClick = { onThemeSelected(mode) },
                                shape = RoundedCornerShape(20.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else lunar.glassCard,
                                border = BorderStroke(
                                    width = if (selected) 1.8.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else lunar.cardBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("theme_option_${mode.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    TintedIconBadge(icon = icon, tint = MaterialTheme.colorScheme.primary, size = 44.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = when (mode) {
                                                "LIGHT" -> "Bright icy-blue glass & crisp typography"
                                                "DARK" -> "Layered midnight-blue surfaces for night use"
                                                else -> "Matches your device light/dark setting"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        swatchColors.forEach { c ->
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(c)
                                            )
                                        }
                                    }
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }

                        GradientPrimaryButton(
                            text = tr("next"),
                            onClick = { onUpdateDraft { it.copy(step = 3) } },
                            pill = true,
                            testTag = "onboarding_next_button"
                        )
                    }

                    // STEP 4 — Exact match to mockup Screen 8 ("Connect your Termux")
                    3 -> {
                        TermuxAppIcon(size = 76.dp, showCheckBadge = true)

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                tr("connect_termux_title"),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onBackground,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                tr("connect_termux_desc"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }

                        // Stacked white frosted credential card with internal hairline dividers (matching mockup exactly!)
                        GlassCard(cornerRadius = 20.dp, contentPadding = PaddingValues(vertical = 4.dp, horizontal = 16.dp)) {
                            Column {
                                TermuxStackedFieldRow(
                                    icon = Icons.Outlined.Dns,
                                    label = tr("host_ip"),
                                    value = draft.host,
                                    onValueChange = { v -> onUpdateDraft { it.copy(host = v, isLocalhost = v.trim() == "127.0.0.1") } },
                                    placeholder = "127.0.0.1"
                                )
                                HorizontalDivider(color = lunar.cardBorder)
                                TermuxStackedFieldRow(
                                    icon = Icons.Outlined.SettingsEthernet,
                                    label = tr("ssh_port"),
                                    value = draft.port,
                                    onValueChange = { v -> if (v.all(Char::isDigit)) onUpdateDraft { it.copy(port = v) } },
                                    placeholder = "8022",
                                    keyboardType = KeyboardType.Number
                                )
                                HorizontalDivider(color = lunar.cardBorder)
                                TermuxStackedFieldRow(
                                    icon = Icons.Outlined.Person,
                                    label = tr("username"),
                                    value = draft.username,
                                    onValueChange = { v -> onUpdateDraft { it.copy(username = v) } },
                                    placeholder = "u0_a123"
                                )
                                HorizontalDivider(color = lunar.cardBorder)
                                TermuxStackedFieldRow(
                                    icon = Icons.Outlined.Lock,
                                    label = tr("ssh_password_opt"),
                                    value = draft.password,
                                    onValueChange = { v -> onUpdateDraft { it.copy(password = v, authMethod = SshAuthMethod.PASSWORD) } },
                                    placeholder = "••••••••",
                                    visualTransformation = if (showSshPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailing = {
                                        IconButton(onClick = { showSshPassword = !showSshPassword }) {
                                            Icon(
                                                imageVector = if (showSshPassword) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                                contentDescription = "Toggle password visibility",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        GradientPrimaryButton(
                            text = tr("test_connection"),
                            onClick = { onComplete(false) },
                            pill = true,
                            testTag = "onboarding_connect_termux_button"
                        )

                        // Exact bottom Termux card (opens official F-Droid & GitHub Releases — NEVER deprecated Play build)
                        GlassCard(
                            cornerRadius = 18.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            onClick = { showTermuxLinksDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TermuxAppIcon(size = 42.dp, showCheckBadge = false)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        tr("dont_have_termux"),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        tr("install_termux_sub"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "View official download links",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // Compact expandable drawer for SSH Key auth & copyable setup commands
                        Surface(
                            onClick = { showAdvancedTermux = !showAdvancedTermux },
                            shape = RoundedCornerShape(14.dp),
                            color = Color.Transparent,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = if (showAdvancedTermux) tr("hide_advanced_termux") else tr("show_advanced_termux"),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = if (showAdvancedTermux) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (showAdvancedTermux) {
                            GlassCard(cornerRadius = 18.dp, contentPadding = PaddingValues(14.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    listOf(SshAuthMethod.PASSWORD to "Password", SshAuthMethod.PRIVATE_KEY to "SSH Key").forEach { (m, lbl) ->
                                        val active = draft.authMethod == m
                                        Surface(
                                            onClick = { onUpdateDraft { it.copy(authMethod = m) } },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (active) MaterialTheme.colorScheme.primary else lunar.fieldSurface,
                                            border = if (active) null else BorderStroke(1.dp, lunar.cardBorder),
                                            modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    lbl,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                                if (draft.authMethod == SshAuthMethod.PRIVATE_KEY) {
                                    FrostedTextField(
                                        value = draft.privateKey,
                                        onValueChange = { v -> onUpdateDraft { it.copy(privateKey = v) } },
                                        placeholder = "Private Key (PEM/OpenSSH)",
                                        leadingIcon = Icons.Outlined.Key,
                                        singleLine = false
                                    )
                                    FrostedTextField(
                                        value = draft.passphrase,
                                        onValueChange = { v -> onUpdateDraft { it.copy(passphrase = v) } },
                                        placeholder = "Passphrase (optional)",
                                        leadingIcon = Icons.Outlined.Lock,
                                        visualTransformation = PasswordVisualTransformation()
                                    )
                                }
                                Text("Setup Commands (Tap to Copy)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                TermuxScripts.SETUP_COMMANDS.forEach { (title, cmd) ->
                                    Surface(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText(title, cmd))
                                            copiedLabel = title
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = TerminalViewportBg
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(title, style = MaterialTheme.typography.labelSmall, color = Color(0xFF93C5FD))
                                                Text(cmd, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, color = Color(0xFFF1F5F9))
                                            }
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp), tint = Color(0xFF93C5FD))
                                        }
                                    }
                                }
                                if (copiedLabel != null) {
                                    Text("Copied: $copiedLabel", style = MaterialTheme.typography.labelSmall, color = lunar.online)
                                }
                            }
                        }

                        TextButton(
                            onClick = { onComplete(true) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(tr("later_termux"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    if (showTermuxLinksDialog) {
        AlertDialog(
            onDismissRequest = { showTermuxLinksDialog = false },
            shape = RoundedCornerShape(24.dp),
            icon = { TermuxAppIcon(size = 48.dp, showCheckBadge = false) },
            title = { Text("Get Official Termux", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Use the official maintained builds on F-Droid or GitHub Releases (the Google Play Termux build is deprecated and incompatible with modern Android packages).",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        showTermuxLinksDialog = false
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://f-droid.org/packages/com.termux/")))
                    }
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("F-Droid")
                }
            },
            dismissButton = {
                OutlinedButton(
                    shape = RoundedCornerShape(14.dp),
                    onClick = {
                        showTermuxLinksDialog = false
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/termux/termux-app/releases")))
                    }
                ) {
                    Text("GitHub")
                }
            }
        )
    }

    if (pendingHostKeyPrompt != null) {
        HostKeyVerificationDialog(
            decision = pendingHostKeyPrompt,
            onApprove = onApproveHostKey,
            onReject = onRejectHostKey
        )
    }
}

@Composable
private fun TermuxStackedFieldRow(
    icon: ImageVector,
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                visualTransformation = visualTransformation,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                decorationBox = { inner ->
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        )
                    }
                    inner()
                }
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun HostKeyVerificationDialog(
    decision: HostKeyDecision,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val isMismatch = decision is HostKeyDecision.MismatchChanged
    val title = if (isMismatch) "SSH Host Key Changed!" else "Verify SSH Host Key"
    val body = when (decision) {
        is HostKeyDecision.UnknownFirstUse ->
            "First connection to ${decision.host}:${decision.port} (${decision.keyType}).\n\nFingerprint:\n${decision.sha256Fingerprint}\n\nVerify this matches 'ssh-keygen -lf \$PREFIX/etc/ssh/ssh_host_ed25519_key.pub' in Termux."
        is HostKeyDecision.MismatchChanged ->
            "The SSH host key for ${decision.host}:${decision.port} has CHANGED.\n\nExpected:\n${decision.expectedFingerprint}\n\nReceived:\n${decision.actualFingerprint}\n\nOnly trust this if you reinstalled Termux or regenerated SSH keys."
        HostKeyDecision.Trusted -> ""
    }

    AlertDialog(
        onDismissRequest = onReject,
        shape = RoundedCornerShape(24.dp),
        icon = {
            TintedIconBadge(
                icon = Icons.Rounded.Security,
                tint = if (isMismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                size = 48.dp
            )
        },
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(body, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace) },
        confirmButton = {
            Button(
                onClick = onApprove,
                shape = RoundedCornerShape(14.dp),
                colors = if (isMismatch) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error) else ButtonDefaults.buttonColors()
            ) {
                Text(if (isMismatch) "Trust New Key" else "Trust & Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onReject) { Text(tr("cancel")) }
        }
    )
}
