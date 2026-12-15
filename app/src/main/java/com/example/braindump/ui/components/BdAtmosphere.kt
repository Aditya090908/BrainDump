package com.example.braindump.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.example.braindump.ui.motion.BdMotion
import com.example.braindump.ui.motion.motionSpec
import com.example.braindump.ui.theme.BdColors
import com.example.braindump.ui.theme.BrainDumpTheme

enum class BdAtmosphereVariant { None, Dump, Assistant }

/**
 * Charcoal canvas with large, softly falling-off ember / amber / burnt-red / purple light
 * sources, drawn with radial gradients. Changing [variant] cross-fades the light sources, so the
 * mood shifts smoothly when moving between screens (for example into the indigo Assistant).
 * The lights themselves are static; only the transition animates.
 */
@Composable
fun BdAtmosphere(
    modifier: Modifier = Modifier,
    variant: BdAtmosphereVariant = BdAtmosphereVariant.Dump,
    content: @Composable BoxScope.() -> Unit
) {
    val c = BrainDumpTheme.colors
    Box(modifier.background(c.bgCanvas)) {
        Crossfade(
            targetState = variant,
            modifier = Modifier.fillMaxSize(),
            animationSpec = motionSpec(tween(BdMotion.EMPHASIZED, easing = BdMotion.Standard)),
            label = "atmosphere"
        ) { v ->
            Box(Modifier.fillMaxSize().drawBehind { drawLights(v, c) })
        }
        content()
    }
}

private fun DrawScope.drawLights(variant: BdAtmosphereVariant, c: BdColors) {
    val a = c.atmAlpha
    when (variant) {
        BdAtmosphereVariant.Dump -> {
            blob(c.atmAmber.copy(alpha = a), 0.01f, 0.07f, 170.dp.toPx())
            blob(c.atmPurple.copy(alpha = a), 0.04f, 0.66f, 170.dp.toPx())
            blob(c.atmEmber.copy(alpha = a), 0.72f, 0.57f, 200.dp.toPx())
            blob(c.atmRed.copy(alpha = a), 0.77f, 0.84f, 200.dp.toPx())
        }
        BdAtmosphereVariant.Assistant -> {
            blob(Color(0xFF5B4BDB).copy(alpha = a), 0.45f, 0.12f, 230.dp.toPx())
            blob(Color(0xFF8B5CF6).copy(alpha = a), 0.02f, 0.40f, 170.dp.toPx())
            blob(c.atmEmber.copy(alpha = a * 0.8f), 0.78f, 0.90f, 180.dp.toPx())
            blob(c.atmRed.copy(alpha = a * 0.8f), 0.05f, 0.95f, 170.dp.toPx())
        }
        BdAtmosphereVariant.None -> Unit
    }
    if (variant != BdAtmosphereVariant.None) {
        // Depth layers over the main lights: two small, soft bokeh lights set apart from them, and a
        // faint vignette that pulls the eye toward the centre. All static, drawn once per frame change.
        blob(c.atmEmber.copy(alpha = a * 0.22f), 0.20f, 0.36f, 64.dp.toPx())
        blob(c.atmAmber.copy(alpha = a * 0.18f), 0.86f, 0.30f, 56.dp.toPx())
        drawRect(
            Brush.radialGradient(
                0.55f to Color.Transparent,
                1f to Color.Black.copy(alpha = if (c.isDark) 0.34f else 0.07f),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = size.maxDimension * 0.75f
            )
        )
    }
}

private fun DrawScope.blob(color: Color, cx: Float, cy: Float, radius: Float) {
    val center = Offset(cx * size.width, cy * size.height)
    drawCircle(
        brush = Brush.radialGradient(
            0f to color,
            0.5f to color.copy(alpha = color.alpha * 0.45f),
            1f to Color.Transparent,
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )
}
