package com.example.braindump.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * BrainDump design tokens (Phase 1).
 *
 * Names mirror the Figma variable code-syntax (BrainDumpTheme.colors.*) where a
 * token exists in Figma. Glass / atmosphere tokens are new for the glass direction.
 */
@Immutable
data class BdColors(
    val isDark: Boolean,

    // Backgrounds
    val bgCanvas: Color,
    /** Opaque surface used by screens that have not been redesigned yet. */
    val bgSolidSurface: Color,

    // Glass
    val glassFill: Color,
    val glassFillStrong: Color,
    val glassBorder: Color,
    val glassHighlight: Color,
    val glassSheen: Color,
    val navFill: Color,

    // Text
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textOnAccent: Color,

    // Ember (primary action)
    val accentDefault: Color,
    val accentPressed: Color,
    val accentSubtle: Color,
    val accentBorder: Color,
    val emberStart: Color,
    val emberMid: Color,
    val emberEnd: Color,

    // Lumen (AI)
    val aiDefault: Color,
    val aiSubtle: Color,
    val aiBorder: Color,
    val aiOn: Color,

    // Warm (detected-time hint)
    val warmSubtle: Color,
    val warmBorder: Color,

    // State
    val stateSuccess: Color,
    val stateWarning: Color,
    val stateDanger: Color,

    // Atmosphere light sources
    val atmEmber: Color,
    val atmAmber: Color,
    val atmRed: Color,
    val atmPurple: Color,
    val atmAlpha: Float
)

val BdDarkColors = BdColors(
    isDark = true,
    bgCanvas = Color(0xFF0A0908),
    bgSolidSurface = Color(0xFF1B1816),
    glassFill = Color(0x75120E0C),
    glassFillStrong = Color(0xD6221E1C),
    glassBorder = Color(0x1AFFFFFF),
    glassHighlight = Color(0x29FFFFFF),
    glassSheen = Color(0x17FFFFFF),
    navFill = Color(0x9E0E0B0A),
    textPrimary = Color(0xFFF7F5F1),
    textSecondary = Color(0xFFC2BCB1),
    textTertiary = Color(0xFFA8A398),
    textOnAccent = Color(0xFF1B0C05),
    accentDefault = Color(0xFFFF8A5B),
    accentPressed = Color(0xFFF26A32),
    accentSubtle = Color(0x29FF8A5B),
    accentBorder = Color(0x66FF8A5B),
    emberStart = Color(0xFFFFB067),
    emberMid = Color(0xFFFF7A3D),
    emberEnd = Color(0xFFD9441A),
    aiDefault = Color(0xFF8E9BFF),
    aiSubtle = Color(0x248E9BFF),
    aiBorder = Color(0x578E9BFF),
    aiOn = Color(0xFF0F0E0D),
    warmSubtle = Color(0x24FFB03C),
    warmBorder = Color(0x47FFB03C),
    stateSuccess = Color(0xFF5FC79A),
    stateWarning = Color(0xFFE5B25D),
    stateDanger = Color(0xFFF0776B),
    atmEmber = Color(0xFFFF6A28),
    atmAmber = Color(0xFFFFB03C),
    atmRed = Color(0xFFB3261E),
    atmPurple = Color(0xFF6D4AE8),
    atmAlpha = 0.56f
)

val BdLightColors = BdColors(
    isDark = false,
    bgCanvas = Color(0xFFF4EEE7),
    bgSolidSurface = Color(0xFFFFFFFF),
    glassFill = Color(0x8CFFFFFF),
    glassFillStrong = Color(0xE0FFFFFF),
    glassBorder = Color(0xBFFFFFFF),
    glassHighlight = Color(0xF2FFFFFF),
    glassSheen = Color(0xBFFFFFFF),
    navFill = Color(0x9EFFFFFF),
    textPrimary = Color(0xFF171513),
    textSecondary = Color(0xFF5E5A52),
    // Darkened from the original #8A857A to meet WCAG AA for small text.
    textTertiary = Color(0xFF6B665C),
    textOnAccent = Color(0xFF1B0C05),
    accentDefault = Color(0xFFBF3E0B),
    accentPressed = Color(0xFF9C3208),
    accentSubtle = Color(0x1ABF3E0B),
    accentBorder = Color(0x40BF3E0B),
    emberStart = Color(0xFFFFB067),
    emberMid = Color(0xFFFF7A3D),
    emberEnd = Color(0xFFD9441A),
    aiDefault = Color(0xFF3F4BC4),
    aiSubtle = Color(0x173F4BC4),
    aiBorder = Color(0x3D3F4BC4),
    aiOn = Color(0xFFFFFFFF),
    warmSubtle = Color(0x33FFB03C),
    warmBorder = Color(0x59E08A00),
    stateSuccess = Color(0xFF2F7D5B),
    stateWarning = Color(0xFFA86A10),
    stateDanger = Color(0xFFB3392B),
    atmEmber = Color(0xFFFF6A28),
    atmAmber = Color(0xFFFFB03C),
    atmRed = Color(0xFFD9503F),
    atmPurple = Color(0xFF8B6BF0),
    atmAlpha = 0.42f
)

/** Spacing scale (matches Figma Space collection). */
object BdSpace {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
}

/** Corner radii (matches Figma Radius collection). */
object BdRadius {
    val xs = 6.dp
    val sm = 10.dp
    val md = 14.dp
    val lg = 20.dp
    val xl = 28.dp
}

val LocalBdColors = staticCompositionLocalOf { BdDarkColors }
val LocalBdFonts = staticCompositionLocalOf<BdFonts> { error("BdFonts not provided") }
val LocalBdTypography = staticCompositionLocalOf<BdTypography> { error("BdTypography not provided") }

/** Entry point for design tokens: BrainDumpTheme.colors / .type / .fonts */
object BrainDumpTheme {
    val colors: BdColors
        @Composable @ReadOnlyComposable get() = LocalBdColors.current
    val type: BdTypography
        @Composable @ReadOnlyComposable get() = LocalBdTypography.current
    val fonts: BdFonts
        @Composable @ReadOnlyComposable get() = LocalBdFonts.current
}
