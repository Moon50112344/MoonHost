package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.common.AppLanguage
import com.example.core.common.LocalizationManager
import com.example.core.common.MoonHostError
import com.example.core.common.tr
import com.example.ui.theme.LocalLunarColors

/**
 * Luminous Sky-Lunar ambient gradient canvas with sweeping diagonal sky ribbons
 * and optional low-poly mountains (Welcome) or voxel pine trees (Create Account).
 */
@Composable
fun SkyBackdrop(
    modifier: Modifier = Modifier,
    showMountains: Boolean = false,
    showTrees: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val lunar = LocalLunarColors.current
    val previewMountains = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_auth_mountains_1798775737343)
    } else null
    val previewTrees = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_auth_trees_1798776610219)
    } else null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(lunar.canvasTop, lunar.canvasMid, lunar.canvasBottom)
                )
            )
    ) {
        // Layered diagonal translucent icy-blue ribbons matching the reference mockup
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val whiteWave = if (lunar.isDark) Color(0xFF1E4C9A).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.72f)
            val blueWave = if (lunar.isDark) Color(0xFF3E63F4).copy(alpha = 0.16f) else Color(0xFFBFD9FF).copy(alpha = 0.42f)
            val softCyan = if (lunar.isDark) Color(0xFF0EA5E9).copy(alpha = 0.10f) else Color(0xFFD6E9FF).copy(alpha = 0.55f)

            // Diagonal upper sweep
            val upperWave = Path().apply {
                moveTo(0f, h * 0.22f)
                cubicTo(w * 0.28f, h * 0.06f, w * 0.62f, h * 0.24f, w, h * 0.02f)
                lineTo(w, 0f)
                lineTo(0f, 0f)
                close()
            }
            drawPath(upperWave, color = whiteWave)

            // Sweeping translucent ribbon behind logo
            val midRibbon = Path().apply {
                moveTo(w * 0.15f, 0f)
                cubicTo(w * 0.52f, h * 0.12f, w * 0.78f, h * 0.04f, w, h * 0.18f)
                lineTo(w, h * 0.34f)
                cubicTo(w * 0.68f, h * 0.18f, w * 0.36f, h * 0.28f, 0f, h * 0.14f)
                close()
            }
            drawPath(midRibbon, color = blueWave)

            // Soft bottom-right ambient wave
            val lowerWave = Path().apply {
                moveTo(0f, h * 0.76f)
                cubicTo(w * 0.35f, h * 0.88f, w * 0.70f, h * 0.68f, w, h * 0.80f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(lowerWave, color = softCyan)
        }

        if (showMountains) {
            AsyncImage(
                model = R.drawable.img_auth_mountains_1798775737343,
                contentDescription = null,
                placeholder = previewMountains,
                error = previewMountains,
                contentScale = ContentScale.Crop,
                alignment = Alignment.BottomCenter,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(215.dp)
                    .align(Alignment.BottomCenter)
                    .alpha(if (lunar.isDark) 0.14f else 0.90f)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(lunar.canvasMid.copy(alpha = 0.0f), Color.Transparent)
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 110.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(lunar.canvasMid, Color.Transparent)
                        )
                    )
            )
        }

        if (showTrees) {
            AsyncImage(
                model = R.drawable.img_auth_trees_1798776610219,
                contentDescription = null,
                placeholder = previewTrees,
                error = previewTrees,
                contentScale = ContentScale.Crop,
                alignment = Alignment.BottomCenter,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .align(Alignment.BottomCenter)
                    .alpha(if (lunar.isDark) 0.18f else 0.95f)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 116.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(lunar.canvasBottom, Color.Transparent)
                        )
                    )
            )
        }

        content()
    }
}

/**
 * Consistent top navigation bar matching the reference mockup.
 * Use pillBack = true on Welcome screen, false for sleek minimal `< Back` on Sign in / Create / OTP / Onboarding.
 */
@Composable
fun AuthTopBar(
    onBack: (() -> Unit)?,
    onOpenLanguage: (() -> Unit)? = null,
    pillBack: Boolean = false,
    stepText: String? = null,
    progress: Float? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val lunar = LocalLunarColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (onBack != null) {
            if (pillBack) {
                Surface(
                    onClick = onBack,
                    shape = RoundedCornerShape(50),
                    color = lunar.glassCard,
                    border = BorderStroke(1.dp, lunar.cardBorder),
                    modifier = Modifier
                        .shadow(4.dp, RoundedCornerShape(50), ambientColor = lunar.cardShadow, spotColor = lunar.cardShadow)
                        .heightIn(min = 48.dp)
                        .testTag("auth_back_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = tr("back"),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = tr("back"),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onBack)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .testTag("auth_back_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = tr("back"),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tr("back"),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        } else {
            Spacer(Modifier.size(48.dp))
        }

        if (stepText != null && progress != null) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = stepText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                )
            }
        } else {
            Spacer(Modifier.weight(1f))
        }

        when {
            trailingAction != null -> trailingAction()
            onOpenLanguage != null -> {
                Surface(
                    onClick = onOpenLanguage,
                    shape = CircleShape,
                    color = lunar.glassCard,
                    border = BorderStroke(1.dp, lunar.cardBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .shadow(4.dp, CircleShape, ambientColor = lunar.cardShadow, spotColor = lunar.cardShadow)
                        .testTag("auth_language_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Language,
                            contentDescription = tr("choose_language_title"),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            else -> Spacer(Modifier.size(48.dp))
        }
    }
}

/**
 * Clean elevated glass card with a single crisp outer shadow and zero inner shadow artifacts.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val lunar = LocalLunarColors.current
    val shape = RoundedCornerShape(cornerRadius)
    val outerMod = modifier
        .fillMaxWidth()
        .shadow(
            elevation = if (lunar.isDark) 8.dp else 10.dp,
            shape = shape,
            ambientColor = lunar.cardShadow,
            spotColor = lunar.cardShadow
        )

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = outerMod,
            shape = shape,
            color = lunar.glassCard,
            border = BorderStroke(1.dp, lunar.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    } else {
        Surface(
            modifier = outerMod,
            shape = shape,
            color = lunar.glassCard,
            border = BorderStroke(1.dp, lunar.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(contentPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
    }
}

/**
 * Glossy 3D metallic sapphire-to-sky-blue MoonHost crescent moon + sparkling 4-point star.
 * Multi-layered vector rendering stays razor-sharp at every DPI with zero box edge on any background.
 */
@Composable
fun MoonHostLogo(
    size: Dp = 76.dp,
    onDarkSky: Boolean = false,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Ambient luminous soft blue halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    (if (onDarkSky) Color(0xFF9AC8FF) else Color(0xFF2B88FF)).copy(alpha = if (onDarkSky) 0.42f else 0.24f),
                    Color.Transparent
                ),
                center = Offset(w * 0.48f, h * 0.54f),
                radius = w * 0.52f
            ),
            radius = w * 0.52f,
            center = Offset(w * 0.48f, h * 0.54f)
        )

        val cx = w * 0.50f
        val cy = h * 0.52f
        val r = w * 0.38f

        // Build clean bold crescent path with rounded inner pocket facing upper-right
        val crescent = Path().apply {
            moveTo(cx + r * 0.05f, cy - r * 0.96f)
            cubicTo(
                cx - r * 0.86f, cy - r * 0.88f,
                cx - r * 1.12f, cy + r * 0.34f,
                cx - r * 0.20f, cy + r * 0.95f
            )
            cubicTo(
                cx + r * 0.44f, cy + r * 1.12f,
                cx + r * 0.98f, cy + r * 0.68f,
                cx + r * 0.96f, cy + r * 0.14f
            )
            cubicTo(
                cx + r * 0.48f, cy + r * 0.54f,
                cx - r * 0.28f, cy + r * 0.24f,
                cx - r * 0.28f, cy - r * 0.38f
            )
            cubicTo(
                cx - r * 0.28f, cy - r * 0.68f,
                cx - r * 0.12f, cy - r * 0.86f,
                cx + r * 0.05f, cy - r * 0.96f
            )
            close()
        }

        // Layer 1: Soft cobalt drop shadow offset slightly down for 3D depth
        drawPath(
            path = crescent,
            color = if (onDarkSky) Color(0xFF0A39A6).copy(alpha = 0.38f) else Color(0xFF0B3EA8).copy(alpha = 0.18f),
            style = Stroke(width = w * 0.05f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Layer 2: Rich glossy 3D metallic fill
        drawPath(
            path = crescent,
            brush = if (onDarkSky) {
                Brush.linearGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFE8F4FF), Color(0xFFB3D7FF)),
                    start = Offset(w * 0.18f, h * 0.16f),
                    end = Offset(w * 0.82f, h * 0.88f)
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(Color(0xFF39A0FF), Color(0xFF156CF6), Color(0xFF0A43B5)),
                    start = Offset(w * 0.16f, h * 0.14f),
                    end = Offset(w * 0.86f, h * 0.90f)
                )
            }
        )

        // Layer 3: Crisp glossy specular rim highlight along inner-top curve
        if (!onDarkSky) {
            val specularArc = Path().apply {
                moveTo(cx + r * 0.02f, cy - r * 0.90f)
                cubicTo(
                    cx - r * 0.72f, cy - r * 0.80f,
                    cx - r * 0.94f, cy + r * 0.16f,
                    cx - r * 0.30f, cy + r * 0.74f
                )
            }
            drawPath(
                path = specularArc,
                brush = Brush.linearGradient(
                    colors = listOf(Color.White.copy(alpha = 0.85f), Color(0xFF93D0FF).copy(alpha = 0.35f), Color.Transparent),
                    start = Offset(w * 0.20f, h * 0.15f),
                    end = Offset(w * 0.45f, h * 0.82f)
                ),
                style = Stroke(width = w * 0.055f, cap = StrokeCap.Round)
            )
            // Inner crisp rim reflection
            val innerRim = Path().apply {
                moveTo(cx - r * 0.16f, cy - r * 0.62f)
                cubicTo(
                    cx - r * 0.24f, cy - r * 0.14f,
                    cx + r * 0.06f, cy + r * 0.38f,
                    cx + r * 0.76f, cy + r * 0.24f
                )
            }
            drawPath(
                path = innerRim,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFBDE3FF).copy(alpha = 0.95f), Color.White.copy(alpha = 0.75f)),
                    start = Offset(cx - r * 0.1f, cy - r * 0.5f),
                    end = Offset(cx + r * 0.7f, cy + r * 0.3f)
                ),
                style = Stroke(width = w * 0.032f, cap = StrokeCap.Round)
            )
        }

        // Layer 4: Sparkling 4-point star nestled inside the crescent pocket
        val sx = cx + r * 0.36f
        val sy = cy - r * 0.28f
        val sr = r * 0.30f
        val star = Path().apply {
            moveTo(sx, sy - sr)
            quadraticTo(sx + sr * 0.20f, sy - sr * 0.20f, sx + sr, sy)
            quadraticTo(sx + sr * 0.20f, sy + sr * 0.20f, sx, sy + sr)
            quadraticTo(sx - sr * 0.20f, sy + sr * 0.20f, sx - sr, sy)
            quadraticTo(sx - sr * 0.20f, sy - sr * 0.20f, sx, sy - sr)
            close()
        }
        drawPath(
            path = star,
            brush = if (onDarkSky) {
                SolidColor(Color.White)
            } else {
                Brush.linearGradient(
                    colors = listOf(Color(0xFF4BA6FF), Color(0xFF0E55DC)),
                    start = Offset(sx - sr, sy - sr),
                    end = Offset(sx + sr, sy + sr)
                )
            }
        )
    }
}

/**
 * Official 4-color Google "G" vector logo rendered with crisp Canvas arcs.
 * Set showCircle = true inside the blue Welcome button, false on the white Sign in button.
 */
@Composable
fun GoogleLogoMark(
    size: Dp = 24.dp,
    showCircle: Boolean = true
) {
    val gSize = if (showCircle) size * 0.62f else size
    Box(
        modifier = Modifier
            .size(size)
            .let { if (showCircle) it.clip(CircleShape).background(Color.White) else it },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(gSize)) {
            val s = this.size.minDimension
            val strokeW = s * 0.205f
            val inset = strokeW / 2f
            val arcSize = Size(s - strokeW, s - strokeW)
            val topLeft = Offset(inset, inset)
            val stroke = Stroke(width = strokeW, cap = StrokeCap.Butt)

            // Red top arc
            drawArc(
                color = Color(0xFFEA4335),
                startAngle = -142f,
                sweepAngle = 104f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke
            )
            // Yellow left arc
            drawArc(
                color = Color(0xFFFBBC05),
                startAngle = 142f,
                sweepAngle = 78f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke
            )
            // Green bottom arc
            drawArc(
                color = Color(0xFF34A853),
                startAngle = 42f,
                sweepAngle = 103f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke
            )
            // Blue lower-right arc
            drawArc(
                color = Color(0xFF4285F4),
                startAngle = -12f,
                sweepAngle = 57f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = stroke
            )
            // Blue horizontal crossbar
            drawRect(
                color = Color(0xFF4285F4),
                topLeft = Offset(s * 0.50f, s * 0.40f),
                size = Size(s * 0.48f, strokeW * 0.92f)
            )
        }
    }
}

/**
 * Exact mockup black rounded terminal icon with bold `>_` prompt and optional green checkmark badge.
 */
@Composable
fun TermuxAppIcon(
    size: Dp = 74.dp,
    showCheckBadge: Boolean = false
) {
    val lunar = LocalLunarColors.current
    val corner = size * 0.26f
    Box(modifier = Modifier.size(if (showCheckBadge) size + 14.dp else size)) {
        Surface(
            shape = RoundedCornerShape(corner),
            color = Color(0xFF0E131E),
            modifier = Modifier
                .size(size)
                .align(Alignment.Center)
                .shadow(10.dp, RoundedCornerShape(corner), ambientColor = Color(0xFF09142B).copy(alpha = 0.25f), spotColor = Color(0xFF09142B).copy(alpha = 0.25f))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = this.size.width
                val h = this.size.height
                val stroke = Stroke(width = w * 0.115f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                // `>` chevron
                val chevron = Path().apply {
                    moveTo(w * 0.24f, h * 0.30f)
                    lineTo(w * 0.46f, h * 0.50f)
                    lineTo(w * 0.24f, h * 0.70f)
                }
                drawPath(chevron, color = Color.White, style = stroke)
                // `_` underscore
                drawLine(
                    color = Color.White,
                    start = Offset(w * 0.52f, h * 0.68f),
                    end = Offset(w * 0.76f, h * 0.68f),
                    strokeWidth = w * 0.105f,
                    cap = StrokeCap.Round
                )
            }
        }
        if (showCheckBadge) {
            Surface(
                shape = CircleShape,
                color = lunar.online,
                border = BorderStroke(2.5.dp, Color.White),
                modifier = Modifier
                    .size(28.dp)
                    .align(Alignment.BottomEnd)
                    .shadow(4.dp, CircleShape)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

/**
 * Compact rounded-square checkbox matching the mockup's crisp iOS-style Remember me control.
 * Reserves a full 48.dp touch target via the surrounding row or minimumInteractiveComponentSize.
 */
@Composable
fun RoundedCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val lunar = LocalLunarColors.current
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (checked) MaterialTheme.colorScheme.primary else lunar.fieldSurface)
                .border(
                    width = if (checked) 0.dp else 1.5.dp,
                    color = if (checked) Color.Transparent else Color(0xFFB5C4DB),
                    shape = RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Checked",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * Primary luminous blue pill button with clean single outer shadow (zero inner box artifact).
 */
@Composable
fun GradientPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    pill: Boolean = true,
    testTag: String? = null
) {
    val lunar = LocalLunarColors.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "btn_scale"
    )
    val shape = RoundedCornerShape(if (pill) 50 else 18)
    val minH = if (subtitle != null) 60.dp else 52.dp

    val containerBrush = if (enabled) {
        Brush.verticalGradient(listOf(lunar.primaryEnd, lunar.primaryStart))
    } else {
        Brush.verticalGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceVariant,
                MaterialTheme.colorScheme.surfaceVariant
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minH)
            .scale(scale)
            .shadow(
                elevation = if (enabled) 12.dp else 0.dp,
                shape = shape,
                ambientColor = lunar.primaryGlow,
                spotColor = lunar.primaryGlow
            )
            .clip(shape)
            .background(containerBrush)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(color = Color.White),
                onClick = onClick
            )
            .let { if (testTag != null) it.testTag(testTag) else it },
        contentAlignment = Alignment.Center
    ) {
        val textColor = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        if (leadingContent != null && subtitle != null) {
            // Exact Welcome mockup alignment: badge anchored on the left, text centered across the pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.align(Alignment.CenterStart)) {
                    leadingContent()
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingContent != null) {
                    leadingContent()
                    Spacer(Modifier.width(10.dp))
                } else if (icon != null) {
                    Icon(imageVector = icon, contentDescription = null, tint = textColor, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.86f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Spotless white frosted pill button with ZERO inner double-box shadow artifact.
 */
@Composable
fun FrostedPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    leadingContent: (@Composable () -> Unit)? = null,
    pill: Boolean = true,
    testTag: String? = null
) {
    val lunar = LocalLunarColors.current
    val shape = RoundedCornerShape(if (pill) 50 else 18)
    val bgColor = if (lunar.isDark) lunar.glassCard else Color(0xFFFDFEFF)

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = bgColor,
        border = BorderStroke(1.dp, lunar.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (subtitle != null) 60.dp else 52.dp)
            .shadow(
                elevation = if (enabled) 6.dp else 0.dp,
                shape = shape,
                ambientColor = lunar.cardShadow,
                spotColor = lunar.cardShadow
            )
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        if (leadingContent != null && subtitle != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(modifier = Modifier.align(Alignment.CenterStart)) {
                    leadingContent()
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (leadingContent != null) {
                    leadingContent()
                    Spacer(Modifier.width(10.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Clean soft icy-white rounded input field matching the reference mockup.
 */
@Composable
fun FrostedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val lunar = LocalLunarColors.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (focused) 6.dp else 2.dp,
                shape = shape,
                ambientColor = if (focused) lunar.primaryGlow else lunar.cardShadow,
                spotColor = if (focused) lunar.primaryGlow else lunar.cardShadow
            ),
        shape = shape,
        color = lunar.fieldSurface,
        border = BorderStroke(
            width = if (focused) 1.5.dp else 1.dp,
            color = if (focused) MaterialTheme.colorScheme.primary else lunar.cardBorder
        )
    ) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )
            },
            leadingIcon = leadingIcon?.let {
                {
                    Icon(
                        imageVector = it,
                        contentDescription = null,
                        tint = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            },
            trailingIcon = trailingIcon,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            singleLine = singleLine,
            enabled = enabled,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                disabledContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                cursorColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .let { if (testTag != null) it.testTag(testTag) else it }
        )
    }
}

/**
 * Signature 6 individual rounded OTP digit boxes matching the reference mockup.
 */
@Composable
fun OtpCodeBoxes(
    code: String,
    onCodeChange: (String) -> Unit,
    enabled: Boolean = true,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val lunar = LocalLunarColors.current
    var focused by remember { mutableStateOf(false) }

    BasicTextField(
        value = code,
        onValueChange = { raw ->
            val digits = raw.filter(Char::isDigit).take(6)
            onCodeChange(digits)
        },
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        cursorBrush = SolidColor(Color.Transparent),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .testTag("otp_code_input"),
        decorationBox = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                repeat(6) { index ->
                    val char = code.getOrNull(index)?.toString().orEmpty()
                    val isActiveSlot = (focused || code.isEmpty()) && (index == code.length || (code.length == 6 && index == 5))
                    val borderColor = when {
                        isError -> MaterialTheme.colorScheme.error
                        isActiveSlot -> MaterialTheme.colorScheme.primary
                        char.isNotEmpty() -> lunar.cardBorderStrong
                        else -> lunar.cardBorder
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isActiveSlot) Color.White else lunar.fieldSurface,
                        border = BorderStroke(if (isActiveSlot || isError) 1.8.dp else 1.dp, borderColor),
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .shadow(
                                elevation = if (isActiveSlot) 6.dp else 2.dp,
                                shape = RoundedCornerShape(14.dp),
                                ambientColor = if (isActiveSlot) lunar.primaryGlow else lunar.cardShadow,
                                spotColor = if (isActiveSlot) lunar.primaryGlow else lunar.cardShadow
                            )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = char,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    )
}

/**
 * Rounded profile avatar showing optional local Photo Picker URI or default voxel explorer artwork.
 */
@Composable
fun AvatarPortrait(
    localAvatarUri: String,
    size: Dp = 44.dp,
    onEditClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val lunar = LocalLunarColors.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_default_avatar_1798775738140)
    } else null
    val model: Any = if (localAvatarUri.isNotBlank()) localAvatarUri else R.drawable.img_default_avatar_1798775738140

    Box(modifier = modifier.size(if (onEditClick != null) size + 10.dp else size)) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(3.dp, Color.White),
            modifier = Modifier
                .size(size)
                .align(Alignment.Center)
                .shadow(10.dp, CircleShape, ambientColor = lunar.cardShadow, spotColor = lunar.cardShadow)
        ) {
            AsyncImage(
                model = model,
                contentDescription = "Profile avatar",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        }
        if (onEditClick != null) {
            Surface(
                onClick = onEditClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, lunar.cardBorder),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .minimumInteractiveComponentSize()
                    .size(38.dp)
                    .shadow(4.dp, CircleShape, ambientColor = lunar.cardShadow, spotColor = lunar.cardShadow)
                    .testTag("avatar_edit_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = "Choose avatar photo",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun TintedIconBadge(
    icon: ImageVector,
    tint: Color,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(11.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.56f)
        )
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    dot: Boolean = true
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.13f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (dot) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ErrorBanner(
    error: MoonHostError,
    onDismiss: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val errorColor = MaterialTheme.colorScheme.error
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, errorColor.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = "Error",
                    tint = errorColor,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = error.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = error.code.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.72f)
                    )
                }
                if (onDismiss != null) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss error",
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
            Text(
                text = error.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = error.suggestion,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f),
                fontWeight = FontWeight.Medium
            )
            if (onRetry != null && error.retryable) {
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onRetry, modifier = Modifier.testTag("error_retry_button")) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("retry"))
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TintedIconBadge(icon = icon, tint = MaterialTheme.colorScheme.primary, size = 56.dp)
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(4.dp))
                GradientPrimaryButton(
                    text = actionLabel,
                    onClick = onAction,
                    modifier = Modifier.fillMaxWidth(0.76f),
                    testTag = "empty_state_action"
                )
            }
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, start = 2.dp, end = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun MetricTile(
    label: String,
    value: String,
    subtitle: String? = null,
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary,
    progress: Float? = null,
    modifier: Modifier = Modifier
) {
    GlassCard(
        modifier = modifier,
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TintedIconBadge(icon = icon, tint = tint, size = 32.dp)
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = tint,
                trackColor = tint.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
            )
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun flagEmojiForLanguage(code: String): String = when (code.lowercase()) {
    "en" -> "🇺🇸"
    "vi" -> "🇻🇳"
    "es" -> "🇪🇸"
    "ja" -> "🇯🇵"
    "zh-hans" -> "🇨🇳"
    "zh-hant" -> "🇹🇼"
    "ko" -> "🇰🇷"
    "fr" -> "🇫🇷"
    "de" -> "🇩🇪"
    "pt" -> "🇧🇷"
    "ar" -> "🇸🇦"
    "hi" -> "🇮🇳"
    "ru" -> "🇷🇺"
    "id" -> "🇮🇩"
    "th" -> "🇹🇭"
    "tr" -> "🇹🇷"
    "it" -> "🇮🇹"
    "nl" -> "🇳🇱"
    "pl" -> "🇵🇱"
    "uk" -> "🇺🇦"
    "he" -> "🇮🇱"
    "fa" -> "🇮🇷"
    "ur" -> "🇵🇰"
    "sv" -> "🇸🇪"
    "tl" -> "🇵🇭"
    "ms" -> "🇲🇾"
    "bn" -> "🇧🇩"
    else -> "🌐"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagePickerSheet(
    selectedCode: String,
    onSelect: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val lunar = LocalLunarColors.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) LocalizationManager.allLanguages
        else LocalizationManager.allLanguages.filter {
            it.nativeName.lowercase().contains(q) ||
                it.englishName.lowercase().contains(q) ||
                it.code.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = tr("choose_language_title"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            FrostedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = tr("search_languages"),
                leadingIcon = Icons.Rounded.Search,
                testTag = "language_search_input"
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(filtered, key = { it.code }) { lang ->
                    val isSelected = lang.code.equals(selectedCode, ignoreCase = true)
                    Surface(
                        onClick = { onSelect(lang); onDismiss() },
                        shape = RoundedCornerShape(16.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f) else lunar.fieldSurface,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else lunar.cardBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(flagEmojiForLanguage(lang.code), fontSize = 22.sp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lang.nativeName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = lang.englishName + if (lang.isRtl) " • RTL" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
