package com.neekhar.projectortvlauncher.core.theme

import androidx.compose.material3.MaterialTheme as M3MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme as m3DarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.darkColorScheme as tvDarkColorScheme

/**
 * Pure dark tvOS-inspired cinema design tokens for the Lumio Arc 7 projector.
 * True black canvas (#000000), frosted dark glass capsules, crisp specular edge rims,
 * and restrained mint (#3DDC97) indicator accent — zero blue/purple clutter or neon glow.
 */
@Immutable
object ArcColors {
    val canvas = Color(0xFF000000)
    val canvasElevated = Color(0xFF0A0A0A)
    val surface = Color(0xFF141414)
    val surfaceRaised = Color(0xFF1C1C1C)
    val surfaceFocused = Color(0xFF262626)

    // tvOS 26 Liquid Glass-inspired dark translucent surfaces
    val glassDock = Color(0xBA121212)
    val glassDockHighlight = Color(0x26FFFFFF)
    val glassDockEdgeBottom = Color(0x0DFFFFFF)
    val glassPill = Color(0xB8141414)
    val glassPillFocused = Color(0xE6242424)
    val glassDrawer = Color(0xED111111)
    val glassCard = Color(0xCC181818)
    val glassModal = Color(0xF0121212)

    // Crisp specular edge rims (no neon glow)
    val specularTop = Color(0x66FFFFFF)      // 40% white top-lit rim
    val specularBottom = Color(0x1EFFFFFF)   // 12% white bottom rim
    val specularSubtleTop = Color(0x24FFFFFF)
    val specularSubtleBottom = Color(0x0AFFFFFF)
    val hairline = Color(0xFF262626)
    val trackDark = Color(0xFF2C2C2C)

    // Ink hierarchy
    val textPrimary = Color(0xFFF5F5F5)
    val textSecondary = Color(0xFFA8A8A8)
    val textFaint = Color(0xFF707070)

    // Restrained mint accent
    val accent = Color(0xFF3DDC97)
    val accentSoft = Color(0x263DDC97)
    val onAccent = Color(0xFF000000)

    // Semantic indicators
    val warn = Color(0xFFF2B544)
    val warnSoft = Color(0x26F2B544)
    val danger = Color(0xFFF2685A)
    val dangerSoft = Color(0x26F2685A)

    // Scrims
    val scrimHeavy = Color(0xD9000000)
    val scrimDim = Color(0x99000000)
}

@Immutable
object ArcMetrics {
    val SafeHorizontal = 48.dp
    val SafeVertical = 28.dp
    val DockColumns = 6
    val GridColumns = 6
    val CardCornerRadius = 15.dp
    val DockCornerRadius = 24.dp
    val DrawerCornerRadius = 24.dp
    val ModalCornerRadius = 22.dp
    val ColumnGap = 16.dp
    val RowGap = 20.dp
    const val CardAspectRatio = 16f / 9f
    const val FocusScale = 1.09f
}

val TabularNumStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontFeatureSettings = "tnum",
)

val MonoCodeStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum",
)

private val ArcM3ColorScheme = m3DarkColorScheme(
    primary = ArcColors.accent,
    onPrimary = ArcColors.onAccent,
    primaryContainer = ArcColors.accentSoft,
    onPrimaryContainer = ArcColors.accent,
    secondary = ArcColors.textSecondary,
    onSecondary = ArcColors.canvas,
    secondaryContainer = ArcColors.surfaceRaised,
    onSecondaryContainer = ArcColors.textPrimary,
    tertiary = ArcColors.warn,
    onTertiary = ArcColors.canvas,
    background = ArcColors.canvas,
    onBackground = ArcColors.textPrimary,
    surface = ArcColors.surface,
    onSurface = ArcColors.textPrimary,
    surfaceVariant = ArcColors.surfaceRaised,
    onSurfaceVariant = ArcColors.textSecondary,
    outline = ArcColors.hairline,
    outlineVariant = ArcColors.hairline,
    error = ArcColors.danger,
    onError = ArcColors.canvas,
)

private val ArcTvColorScheme = tvDarkColorScheme(
    primary = ArcColors.accent,
    onPrimary = ArcColors.onAccent,
    primaryContainer = ArcColors.accentSoft,
    onPrimaryContainer = ArcColors.accent,
    secondary = ArcColors.textSecondary,
    onSecondary = ArcColors.canvas,
    secondaryContainer = ArcColors.surfaceRaised,
    onSecondaryContainer = ArcColors.textPrimary,
    tertiary = ArcColors.warn,
    onTertiary = ArcColors.canvas,
    background = ArcColors.canvas,
    onBackground = ArcColors.textPrimary,
    surface = ArcColors.surface,
    onSurface = ArcColors.textPrimary,
    surfaceVariant = ArcColors.surfaceRaised,
    onSurfaceVariant = ArcColors.textSecondary,
    border = ArcColors.hairline,
    borderVariant = ArcColors.hairline,
    error = ArcColors.danger,
    onError = ArcColors.canvas,
)

private val ArcTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.6).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
)

@Composable
fun ArcLauncherTheme(content: @Composable () -> Unit) {
    TvMaterialTheme(colorScheme = ArcTvColorScheme) {
        M3MaterialTheme(
            colorScheme = ArcM3ColorScheme,
            typography = ArcTypography,
            content = content,
        )
    }
}
