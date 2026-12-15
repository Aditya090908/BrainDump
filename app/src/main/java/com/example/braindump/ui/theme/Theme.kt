package com.example.braindump.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.braindump.ui.motion.LocalBdReduceMotion
import com.example.braindump.ui.motion.rememberReduceMotion

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * BrainDump theme.
 *
 * Dynamic (wallpaper) colour is intentionally removed: the approved Ember/Lumen palette is
 * fixed. The Material colour scheme is derived from the tokens so screens that are not
 * redesigned yet stay coherent (solid surfaces, no glass).
 */
@Composable
fun BRAINDUMPTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) BdDarkColors else BdLightColors
    val fonts = rememberBdFonts()
    val reduceMotion = rememberReduceMotion()
    val type = remember(fonts) { bdTypography(fonts) }
    val materialTypography = remember(type) { bdMaterialTypography(type) }

    val scheme = remember(darkTheme) {
        if (darkTheme) darkColorScheme(
            primary = colors.accentDefault,
            onPrimary = colors.textOnAccent,
            secondary = colors.aiDefault,
            onSecondary = colors.aiOn,
            background = colors.bgCanvas,
            onBackground = colors.textPrimary,
            surface = colors.bgSolidSurface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.bgSolidSurface,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.glassBorder
        ) else lightColorScheme(
            primary = colors.accentDefault,
            onPrimary = colors.textOnAccent,
            secondary = colors.aiDefault,
            onSecondary = colors.aiOn,
            background = colors.bgCanvas,
            onBackground = colors.textPrimary,
            surface = colors.bgSolidSurface,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.bgSolidSurface,
            onSurfaceVariant = colors.textSecondary,
            outline = colors.glassBorder
        )
    }

    // Status / navigation bar icon contrast follows the *app* theme (not only the system theme).
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalBdColors provides colors,
        LocalBdFonts provides fonts,
        LocalBdTypography provides type,
        LocalBdReduceMotion provides reduceMotion
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = materialTypography,
            content = content
        )
    }
}
