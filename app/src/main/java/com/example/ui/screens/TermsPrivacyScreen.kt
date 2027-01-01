package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.tr
import com.example.ui.components.AuthTopBar
import com.example.ui.components.GlassCard
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.SkyBackdrop
import com.example.ui.components.TintedIconBadge
import com.example.ui.theme.LocalLunarColors

/**
 * Full-screen Terms of Service & Privacy Policy page with a persistent Back button.
 * Explicitly prohibits gambling, betting, scam, fraud, phishing, and illegal server hosting.
 */
@Composable
fun TermsPrivacyScreen(
    onBack: () -> Unit,
    onOpenLanguage: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val lunar = LocalLunarColors.current

    SkyBackdrop(showMountains = false, showTrees = false) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            AuthTopBar(
                onBack = onBack,
                onOpenLanguage = onOpenLanguage,
                pillBack = false
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = tr("terms_page_title"),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = tr("terms_page_subtitle"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    PolicyCard(
                        icon = Icons.Rounded.Block,
                        tint = MaterialTheme.colorScheme.error,
                        title = tr("terms_prohibited_title"),
                        body = tr("terms_prohibited_body")
                    )

                    PolicyCard(
                        icon = Icons.Rounded.Gavel,
                        tint = lunar.warning,
                        title = tr("terms_enforcement_title"),
                        body = tr("terms_enforcement_body")
                    )

                    PolicyCard(
                        icon = Icons.Rounded.Lock,
                        tint = MaterialTheme.colorScheme.primary,
                        title = tr("terms_privacy_title"),
                        body = tr("terms_privacy_body")
                    )

                    PolicyCard(
                        icon = Icons.Rounded.Security,
                        tint = lunar.online,
                        title = tr("terms_account_title"),
                        body = tr("terms_account_body")
                    )

                    Spacer(Modifier.height(4.dp))

                    GradientPrimaryButton(
                        text = tr("back"),
                        onClick = onBack,
                        pill = true,
                        testTag = "terms_back_confirm_button"
                    )

                    Spacer(Modifier.height(18.dp))
                }
            }
        }
    }
}

@Composable
private fun PolicyCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    body: String
) {
    GlassCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TintedIconBadge(icon = icon, tint = tint, size = 38.dp)
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
