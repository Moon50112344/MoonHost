package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class LunarExtendedColors(
    val online: Color,
    val warning: Color,
    val teal: Color,
    val violet: Color,
    val canvasTop: Color,
    val canvasMid: Color,
    val canvasBottom: Color,
    val glassCard: Color,
    val fieldSurface: Color,
    val cardBorder: Color,
    val cardBorderStrong: Color,
    val primaryGlow: Color,
    val primaryStart: Color,
    val primaryEnd: Color,
    val cardShadow: Color,
    val isDark: Boolean
)

val LocalLunarColors = staticCompositionLocalOf {
    LunarExtendedColors(
        online = StatusEmeraldLight,
        warning = StatusAmberLight,
        teal = StatusTealLight,
        violet = StatusVioletLight,
        canvasTop = LunarLightCanvasTop,
        canvasMid = LunarLightCanvasMid,
        canvasBottom = LunarLightCanvasBottom,
        glassCard = LunarLightGlass,
        fieldSurface = LunarLightField,
        cardBorder = LunarLightBorder,
        cardBorderStrong = LunarLightBorderStrong,
        primaryGlow = LunarLightShadow,
        primaryStart = LunarLightPrimary,
        primaryEnd = LunarLightPrimaryBright,
        cardShadow = LunarLightCardShadow,
        isDark = false
    )
}

private val MoonHostLightColorScheme = lightColorScheme(
    primary = LunarLightPrimary,
    onPrimary = LunarLightOnPrimary,
    primaryContainer = LunarLightPrimaryContainer,
    onPrimaryContainer = LunarLightOnPrimaryContainer,
    secondary = LunarLightSecondary,
    onSecondary = LunarLightOnSecondary,
    secondaryContainer = LunarLightSecondaryContainer,
    onSecondaryContainer = LunarLightTextPrimary,
    background = LunarLightCanvasTop,
    onBackground = LunarLightTextPrimary,
    surface = LunarLightSurface,
    onSurface = LunarLightTextPrimary,
    surfaceVariant = LunarLightSurfaceHigh,
    onSurfaceVariant = LunarLightTextSecondary,
    surfaceContainerLowest = LunarLightSurface,
    surfaceContainerLow = LunarLightCanvasTop,
    surfaceContainer = LunarLightSurfaceHigh,
    surfaceContainerHigh = LunarLightSurfaceHighest,
    outline = LunarLightBorder,
    outlineVariant = Color(0xFFE3ECFA),
    error = StatusCoralLight,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val MoonHostDarkColorScheme = darkColorScheme(
    primary = LunarDarkPrimary,
    onPrimary = LunarDarkOnPrimary,
    primaryContainer = LunarDarkPrimaryContainer,
    onPrimaryContainer = LunarDarkOnPrimaryContainer,
    secondary = LunarDarkSecondary,
    onSecondary = LunarDarkOnSecondary,
    secondaryContainer = LunarDarkSecondaryContainer,
    onSecondaryContainer = Color(0xFFE0EAFF),
    background = LunarDarkCanvasBottom,
    onBackground = LunarDarkTextPrimary,
    surface = LunarDarkSurface,
    onSurface = LunarDarkTextPrimary,
    surfaceVariant = LunarDarkSurfaceHigh,
    onSurfaceVariant = LunarDarkTextSecondary,
    surfaceContainerLowest = LunarDarkCanvasBottom,
    surfaceContainerLow = LunarDarkSurface,
    surfaceContainer = LunarDarkSurfaceHigh,
    surfaceContainerHigh = LunarDarkSurfaceHighest,
    outline = LunarDarkBorder,
    outlineVariant = Color(0xFF1A2E52),
    error = StatusCoralDark,
    onError = Color(0xFF2D0606),
    errorContainer = Color(0xFF421922),
    onErrorContainer = Color(0xFFFECACA)
)

val MoonHostShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Composable
fun MoonHostTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (darkTheme) MoonHostDarkColorScheme else MoonHostLightColorScheme
    val extendedColors = if (darkTheme) {
        LunarExtendedColors(
            online = StatusEmeraldDark,
            warning = StatusAmberDark,
            teal = StatusTealDark,
            violet = StatusVioletDark,
            canvasTop = LunarDarkCanvasTop,
            canvasMid = LunarDarkCanvasMid,
            canvasBottom = LunarDarkCanvasBottom,
            glassCard = LunarDarkGlass,
            fieldSurface = LunarDarkField,
            cardBorder = LunarDarkBorder,
            cardBorderStrong = LunarDarkBorderStrong,
            primaryGlow = LunarDarkShadow,
            primaryStart = LunarDarkPrimary,
            primaryEnd = LunarDarkPrimaryIndigo,
            cardShadow = LunarDarkCardShadow,
            isDark = true
        )
    } else {
        LunarExtendedColors(
            online = StatusEmeraldLight,
            warning = StatusAmberLight,
            teal = StatusTealLight,
            violet = StatusVioletLight,
            canvasTop = LunarLightCanvasTop,
            canvasMid = LunarLightCanvasMid,
            canvasBottom = LunarLightCanvasBottom,
            glassCard = LunarLightGlass,
            fieldSurface = LunarLightField,
            cardBorder = LunarLightBorder,
            cardBorderStrong = LunarLightBorderStrong,
            primaryGlow = LunarLightShadow,
            primaryStart = LunarLightPrimary,
            primaryEnd = LunarLightPrimaryBright,
            cardShadow = LunarLightCardShadow,
            isDark = false
        )
    }

    CompositionLocalProvider(LocalLunarColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MoonHostTypography,
            shapes = MoonHostShapes,
            content = content
        )
    }
}
