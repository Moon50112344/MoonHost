package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.common.LocalizationManager
import com.example.core.common.MoonHostError
import com.example.core.common.tr
import com.example.ui.components.AuthTopBar
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FrostedPillButton
import com.example.ui.components.FrostedTextField
import com.example.ui.components.GoogleLogoMark
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.LanguagePickerSheet
import com.example.ui.components.MoonHostLogo
import com.example.ui.components.RoundedCheckbox
import com.example.ui.components.SkyBackdrop
import com.example.ui.theme.LocalLunarColors
import kotlinx.coroutines.delay

private enum class AuthSubScreen { WELCOME, EMAIL_SIGN_IN, CREATE_ACCOUNT, FORGOT_PASSWORD, TERMS_PRIVACY }

@Composable
fun AuthScreen(
    languageCode: String,
    isLoading: Boolean,
    pendingVerificationEmail: String?,
    error: MoonHostError?,
    statusBanner: String?,
    rememberedEmail: String = "",
    initialRememberMe: Boolean = false,
    onRememberMeChanged: (Boolean, String) -> Unit = { _, _ -> },
    onLanguageSelected: (String) -> Unit = {},
    onBackFromWelcome: (() -> Unit)? = null,
    onGoogleSignIn: () -> Unit,
    onEmailLogin: (String, String) -> Unit,
    onEmailRegister: (String, String, String) -> Unit,
    onForgotPassword: (String) -> Unit,
    onCheckEmailVerified: () -> Unit,
    onResendVerificationLink: () -> Unit,
    onCancelVerification: () -> Unit,
    onDismissError: () -> Unit
) {
    val lunar = LocalLunarColors.current

    // Hoisted above AnimatedContent so Back preserves typed inputs safely without accidental submissions
    var subScreen by remember { mutableStateOf(AuthSubScreen.WELCOME) }
    var previousSubScreen by remember { mutableStateOf(AuthSubScreen.CREATE_ACCOUNT) }
    var email by remember(rememberedEmail) { mutableStateOf(rememberedEmail) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var rememberMe by remember(initialRememberMe) { mutableStateOf(initialRememberMe) }
    var showLangPicker by remember { mutableStateOf(false) }

    val awaitingVerification = !pendingVerificationEmail.isNullOrBlank()

    if (subScreen == AuthSubScreen.TERMS_PRIVACY && !awaitingVerification) {
        TermsPrivacyScreen(
            onBack = { subScreen = previousSubScreen },
            onOpenLanguage = { showLangPicker = true }
        )
        if (showLangPicker) {
            LanguagePickerSheet(
                selectedCode = languageCode,
                onSelect = { onLanguageSelected(it.code) },
                onDismiss = { showLangPicker = false }
            )
        }
        return
    }

    BackHandler(enabled = awaitingVerification || subScreen != AuthSubScreen.WELCOME) {
        when {
            awaitingVerification -> onCancelVerification()
            subScreen == AuthSubScreen.FORGOT_PASSWORD -> subScreen = AuthSubScreen.EMAIL_SIGN_IN
            else -> subScreen = AuthSubScreen.WELCOME
        }
    }

    val activeRoute = if (awaitingVerification) "VERIFY_LINK" else subScreen.name
    val showMountains = !awaitingVerification && subScreen == AuthSubScreen.WELCOME
    val showTrees = !awaitingVerification && subScreen == AuthSubScreen.CREATE_ACCOUNT

    SkyBackdrop(showMountains = showMountains, showTrees = showTrees) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            AuthTopBar(
                onBack = when {
                    awaitingVerification -> onCancelVerification
                    subScreen == AuthSubScreen.FORGOT_PASSWORD -> { { subScreen = AuthSubScreen.EMAIL_SIGN_IN } }
                    subScreen != AuthSubScreen.WELCOME -> { { subScreen = AuthSubScreen.WELCOME } }
                    else -> onBackFromWelcome
                },
                onOpenLanguage = { showLangPicker = true },
                pillBack = subScreen == AuthSubScreen.WELCOME && !awaitingVerification
            )

            AnimatedContent(
                targetState = activeRoute,
                transitionSpec = {
                    (fadeIn() + slideInHorizontally { it / 10 }) togetherWith
                        (fadeOut() + slideOutHorizontally { -it / 10 })
                },
                label = "auth_flow_transition",
                modifier = Modifier.weight(1f)
            ) { route ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 440.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (error != null) {
                            ErrorBanner(error = error, onDismiss = onDismissError)
                        }

                        if (!statusBanner.isNullOrBlank()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = lunar.online.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, lunar.online.copy(alpha = 0.32f))
                            ) {
                                Text(
                                    text = statusBanner,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = lunar.online,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        when {
                            route == "VERIFY_LINK" && !pendingVerificationEmail.isNullOrBlank() -> {
                                EmailVerificationLinkView(
                                    email = pendingVerificationEmail,
                                    isLoading = isLoading,
                                    onCheckVerified = onCheckEmailVerified,
                                    onResend = onResendVerificationLink,
                                    onChangeEmail = onCancelVerification
                                )
                            }

                            // Screen 1 — Welcome method selector (exact match to mockup Screen 2)
                            route == AuthSubScreen.WELCOME.name -> {
                                Spacer(Modifier.height(22.dp))
                                MoonHostLogo(size = 94.dp)
                                Text(
                                    text = "MoonHost",
                                    style = MaterialTheme.typography.headlineLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(Modifier.height(4.dp))
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = tr("welcome_back"),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = tr("choose_sign_in_method"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                Spacer(Modifier.height(14.dp))

                                GradientPrimaryButton(
                                    text = tr("continue_google"),
                                    subtitle = tr("fast_and_secure"),
                                    enabled = !isLoading,
                                    leadingContent = { GoogleLogoMark(size = 38.dp, showCircle = true) },
                                    onClick = onGoogleSignIn,
                                    pill = true,
                                    testTag = "google_sign_in_button"
                                )

                                FrostedPillButton(
                                    text = tr("sign_in_email"),
                                    subtitle = tr("use_gmail_account"),
                                    enabled = !isLoading,
                                    leadingContent = {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Email,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                    },
                                    onClick = { subScreen = AuthSubScreen.EMAIL_SIGN_IN },
                                    pill = true,
                                    testTag = "open_email_sign_in_button"
                                )

                                if (isLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                                }

                                Spacer(Modifier.height(10.dp))

                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = tr("dont_have_account"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        onClick = { subScreen = AuthSubScreen.CREATE_ACCOUNT },
                                        modifier = Modifier.testTag("welcome_create_account_link")
                                    ) {
                                        Text(
                                            text = tr("create_account"),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            // Screen 2 — Email Sign In (exact spotless match to mockup Screen 3)
                            route == AuthSubScreen.EMAIL_SIGN_IN.name -> {
                                Spacer(Modifier.height(10.dp))
                                MoonHostLogo(size = 78.dp)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = tr("sign_in"),
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = tr("sign_in_subtitle"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(Modifier.height(4.dp))

                                FrostedTextField(
                                    value = email,
                                    onValueChange = { email = it },
                                    placeholder = tr("email_label"),
                                    leadingIcon = Icons.Outlined.Email,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    testTag = "auth_email_input"
                                )

                                FrostedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    placeholder = tr("password_label"),
                                    leadingIcon = Icons.Outlined.Lock,
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                imageVector = if (showPassword) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                                contentDescription = "Toggle password visibility",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    testTag = "auth_password_input"
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clickable {
                                                rememberMe = !rememberMe
                                                onRememberMeChanged(rememberMe, email.trim())
                                            }
                                            .testTag("remember_me_row")
                                    ) {
                                        RoundedCheckbox(
                                            checked = rememberMe,
                                            onCheckedChange = {
                                                rememberMe = it
                                                onRememberMeChanged(it, email.trim())
                                            }
                                        )
                                        Text(
                                            text = tr("remember_me"),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    TextButton(
                                        onClick = { subScreen = AuthSubScreen.FORGOT_PASSWORD },
                                        modifier = Modifier.testTag("forgot_password_button")
                                    ) {
                                        Text(
                                            text = tr("forgot_password"),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                if (isLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(30.dp))
                                } else {
                                    GradientPrimaryButton(
                                        text = tr("sign_in"),
                                        onClick = {
                                            onRememberMeChanged(rememberMe, email.trim())
                                            onEmailLogin(email.trim(), password)
                                        },
                                        pill = true,
                                        testTag = "auth_submit_button"
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    HorizontalDivider(modifier = Modifier.weight(1f), color = lunar.cardBorder)
                                    Text(
                                        text = tr("or_divider"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    HorizontalDivider(modifier = Modifier.weight(1f), color = lunar.cardBorder)
                                }

                                FrostedPillButton(
                                    text = tr("continue_google"),
                                    enabled = !isLoading,
                                    leadingContent = { GoogleLogoMark(size = 22.dp, showCircle = false) },
                                    onClick = onGoogleSignIn,
                                    pill = true,
                                    testTag = "inline_google_sign_in_button"
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Text(
                                        text = tr("dont_have_account"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    TextButton(
                                        onClick = { subScreen = AuthSubScreen.CREATE_ACCOUNT },
                                        modifier = Modifier.testTag("switch_to_create_account_button")
                                    ) {
                                        Text(
                                            text = tr("create_account"),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }

                            // Screen 3 — Create Account (exact match to mockup Screen 4 with voxel trees)
                            route == AuthSubScreen.CREATE_ACCOUNT.name -> {
                                Spacer(Modifier.height(8.dp))
                                MoonHostLogo(size = 74.dp)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = tr("create_account"),
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = tr("join_moonhost_today"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Spacer(Modifier.height(4.dp))

                                FrostedTextField(
                                    value = email,
                                    onValueChange = { email = it },
                                    placeholder = tr("email_label"),
                                    leadingIcon = Icons.Outlined.Email,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    testTag = "auth_email_input"
                                )

                                FrostedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    placeholder = tr("password_label"),
                                    leadingIcon = Icons.Outlined.Lock,
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                imageVector = if (showPassword) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                                contentDescription = "Toggle password visibility",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    testTag = "auth_password_input"
                                )

                                FrostedTextField(
                                    value = confirmPassword,
                                    onValueChange = { confirmPassword = it },
                                    placeholder = tr("confirm_password"),
                                    leadingIcon = Icons.Outlined.Lock,
                                    trailingIcon = {
                                        IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                                            Icon(
                                                imageVector = if (showConfirmPassword) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                                contentDescription = "Toggle confirm password visibility",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    testTag = "auth_confirm_password_input"
                                )

                                Spacer(Modifier.height(2.dp))

                                if (isLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(30.dp))
                                } else {
                                    GradientPrimaryButton(
                                        text = tr("sign_up"),
                                        onClick = { onEmailRegister(email.trim(), password, confirmPassword) },
                                        pill = true,
                                        testTag = "auth_submit_button"
                                    )
                                }

                                val agreePrefix = tr("agree_terms_prefix")
                                val tosLabel = tr("terms_of_service")
                                val andWord = tr("and_word")
                                val privacyLabel = tr("privacy_policy")
                                val legalText = buildAnnotatedString {
                                    append(agreePrefix)
                                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)) {
                                        append(tosLabel)
                                    }
                                    append(andWord)
                                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)) {
                                        append(privacyLabel)
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                    border = BorderStroke(1.dp, lunar.cardBorder.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            previousSubScreen = AuthSubScreen.CREATE_ACCOUNT
                                            subScreen = AuthSubScreen.TERMS_PRIVACY
                                        }
                                        .testTag("open_terms_page_button")
                                ) {
                                    Text(
                                        text = legalText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                    )
                                }
                                Spacer(Modifier.height(128.dp))
                            }

                            route == AuthSubScreen.FORGOT_PASSWORD.name -> {
                                var resetCooldownSec by remember {
                                    mutableLongStateOf(com.example.core.data.AuthManager.PasswordResetCooldown.remainingSeconds())
                                }
                                LaunchedEffect(isLoading, statusBanner, resetCooldownSec > 0L) {
                                    val live = com.example.core.data.AuthManager.PasswordResetCooldown.remainingSeconds()
                                    if (live > resetCooldownSec) resetCooldownSec = live
                                    while (resetCooldownSec > 0L) {
                                        delay(1_000L)
                                        resetCooldownSec = com.example.core.data.AuthManager.PasswordResetCooldown.remainingSeconds()
                                    }
                                }

                                Spacer(Modifier.height(14.dp))
                                MoonHostLogo(size = 74.dp)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = tr("reset_password_title"),
                                        style = MaterialTheme.typography.headlineLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = tr("reset_password_desc"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                FrostedTextField(
                                    value = email,
                                    onValueChange = { email = it },
                                    placeholder = tr("email_label"),
                                    leadingIcon = Icons.Outlined.Email,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    testTag = "forgot_email_input"
                                )

                                if (isLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(30.dp))
                                } else {
                                    GradientPrimaryButton(
                                        text = if (resetCooldownSec > 0L) {
                                            tr("resend_in_sec", resetCooldownSec)
                                        } else {
                                            tr("send_reset_link")
                                        },
                                        onClick = {
                                            if (resetCooldownSec <= 0L) {
                                                onForgotPassword(email.trim())
                                            }
                                        },
                                        enabled = resetCooldownSec <= 0L,
                                        pill = true,
                                        testTag = "forgot_submit_button"
                                    )
                                }

                                if (resetCooldownSec > 0L) {
                                    Text(
                                        text = tr("auth_err_reset_cooldown", resetCooldownSec),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(20.dp))
                    }
                }
            }
        }
    }

    if (showLangPicker) {
        LanguagePickerSheet(
            selectedCode = languageCode,
            onSelect = { onLanguageSelected(it.code) },
            onDismiss = { showLangPicker = false }
        )
    }
}

@Composable
private fun EmailVerificationLinkView(
    email: String,
    isLoading: Boolean,
    onCheckVerified: () -> Unit,
    onResend: () -> Unit,
    onChangeEmail: () -> Unit
) {
    val lunar = LocalLunarColors.current
    var cooldownSec by remember(email) { mutableLongStateOf(60L) }
    var resendTrigger by remember { mutableLongStateOf(0L) }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_otp_envelope_1798775736742)
    } else null

    LaunchedEffect(email, resendTrigger) {
        cooldownSec = 60L
        while (cooldownSec > 0L) {
            delay(1_000L)
            cooldownSec -= 1L
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(134.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(Color(0xFFDCEBFF), Color.Transparent)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = R.drawable.img_otp_envelope_1798775736742,
                contentDescription = tr("verify_email_title"),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(126.dp)
                    .clip(CircleShape)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = tr("verify_email_title"),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Text(
                text = tr("verify_link_sent_desc"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Text(
                text = email,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = lunar.fieldSurface,
            border = BorderStroke(1.dp, lunar.cardBorder)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = tr("verify_link_spam_hint"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(30.dp))
        } else {
            GradientPrimaryButton(
                text = tr("verify_link_confirm_button"),
                onClick = onCheckVerified,
                pill = true,
                testTag = "verify_link_confirm_button"
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = tr("didnt_receive_link"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = {
                    onResend()
                    resendTrigger += 1L
                },
                enabled = cooldownSec == 0L && !isLoading,
                modifier = Modifier.testTag("verify_link_resend_button")
            ) {
                Text(
                    text = if (cooldownSec > 0L) tr("resend_in_sec", cooldownSec) else tr("resend_verification_link"),
                    fontWeight = FontWeight.Bold
                )
            }
            TextButton(onClick = onChangeEmail, modifier = Modifier.testTag("verify_link_change_email_button")) {
                Text(
                    text = tr("change_email"),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
