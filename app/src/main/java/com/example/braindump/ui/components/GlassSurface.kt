package com.example.braindump.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.braindump.ui.motion.BdBlurSupported
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.BdMotion
import com.example.braindump.ui.motion.TactileSpecs
import com.example.braindump.ui.motion.motionSpec
import com.example.braindump.ui.motion.rememberTactileState
import com.example.braindump.ui.motion.tactileClickable
import com.example.braindump.ui.motion.tactileHighlight
import com.example.braindump.ui.motion.tactileScale
import com.example.braindump.ui.motion.tactileTouch
import com.example.braindump.ui.theme.BdRadius
import com.example.braindump.ui.theme.BrainDumpTheme

enum class GlassTint { Neutral, Ai, Warm }

/**
 * How present a glass surface is. Not everything is equally transparent:
 *  - Primary: main cards and panels (composer, thought cards).
 *  - Secondary: small supporting pieces (chips, status pills); lighter and flatter.
 *  - Floating: dialogs and sheets; a denser frosted fill with brighter edge lighting and a deeper shadow.
 * Interactive surfaces (anything with onClick) and AI surfaces (tint = Ai, with an indigo ambient glow)
 * are layered on top of these through the other parameters.
 */
enum class GlassLevel { Primary, Secondary, Floating }

/**
 * Translucent glass panel: tinted fill, diagonal reflection, a border that is brighter along
 * the top edge (inner highlight) and a soft drop shadow.
 *
 * Pass [onClick] to make the whole panel tactile: it compresses from the instant the finger
 * touches it, a soft light follows the finger, its shadow lowers while pressed, and it springs
 * back on release (or calmly if the touch is cancelled). The compression, enabled-fade and shadow
 * all live in ONE graphics layer. [edgeColor] lets callers animate the border (for example on focus).
 *
 * Note: Compose has no built-in live backdrop blur, so the "glass" here is translucency over
 * the atmosphere gradients rather than a true blur of whatever is behind it.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(BdRadius.lg),
    tint: GlassTint = GlassTint.Neutral,
    level: GlassLevel = GlassLevel.Primary,
    fill: Color? = null,
    elevation: Dp = 10.dp,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    edgeColor: Color? = null,
    pressedScale: Float = TactileSpecs.CARD_SCALE,
    haptic: BdHaptic? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val c = BrainDumpTheme.colors
    val blurOk = BdBlurSupported
    val floating = level == GlassLevel.Floating
    val baseFill = fill ?: when (level) {
        GlassLevel.Primary -> c.glassFill
        GlassLevel.Secondary -> c.glassFill.copy(alpha = c.glassFill.alpha * 0.7f)
        // Floating panels sit over a really blurred screen when blur exists, so they can be
        // more translucent; without blur they become dense so text stays readable.
        GlassLevel.Floating ->
            if (c.isDark) Color(0xFF17130F).copy(alpha = if (blurOk) 0.62f else 0.94f)
            else Color.White.copy(alpha = if (blurOk) 0.68f else 0.96f)
    }
    val tintFill = when (tint) {
        GlassTint.Neutral -> Color.Transparent
        GlassTint.Ai -> c.aiSubtle
        GlassTint.Warm -> c.warmSubtle
    }
    val edge = edgeColor ?: when (tint) {
        GlassTint.Neutral -> c.glassBorder
        GlassTint.Ai -> c.aiBorder
        GlassTint.Warm -> c.warmBorder
    }

    val interactive = onClick != null
    val tactile = rememberTactileState()
    val fade by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.45f,
        animationSpec = motionSpec(BdMotion.base()),
        label = "glassEnabled"
    )

    Box(
        modifier = modifier
            .then(if (interactive) Modifier.graphicsLayer {
                tactileScale(tactile, pressedScale)
                alpha = fade
            } else Modifier)
            // Platform elevation shadows can leave a rectangular cutout visible through
            // translucent panels. Keep the shadow shape stable and animate its offset.
            .then(if (elevation > 0.dp) Modifier.dropShadow(shape) {
                val lift = if (interactive) 1f - 0.55f * tactile.progress.coerceIn(0f, 1f) else 1f
                radius = elevation.coerceAtMost(16.dp).toPx()
                offset = Offset(0f, elevation.toPx() * 0.45f * lift)
                color = Color.Black
                alpha = (if (c.isDark) 0.24f else 0.08f) * lift
            } else Modifier)
            .clip(shape)
            .background(baseFill)
            .background(tintFill)
            .background(
                Brush.linearGradient(
                    0f to c.glassSheen,
                    0.45f to Color.Transparent,
                    start = Offset.Zero,
                    end = Offset.Infinite
                )
            )
            .then(
                if (tint == GlassTint.Ai || floating) {
                    // Static lighting drawn once: an indigo ambient glow for AI surfaces and a soft
                    // specular wash along the top of floating panels.
                    Modifier.drawBehind {
                        if (tint == GlassTint.Ai) {
                            drawRect(
                                Brush.radialGradient(
                                    0f to c.aiDefault.copy(alpha = if (c.isDark) 0.16f else 0.10f),
                                    1f to Color.Transparent,
                                    center = Offset(size.width * 0.12f, size.height * 0.05f),
                                    radius = size.maxDimension * 0.85f
                                )
                            )
                        }
                        if (floating) {
                            drawRect(
                                Brush.verticalGradient(
                                    0f to Color.White.copy(alpha = if (c.isDark) 0.09f else 0.45f),
                                    1f to Color.Transparent,
                                    endY = 36.dp.toPx()
                                )
                            )
                        }
                    }
                } else Modifier
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        if (floating) Color.White.copy(alpha = if (c.isDark) 0.30f else 0.95f) else c.glassHighlight,
                        edge
                    )
                ),
                shape = shape
            )
            .then(
                if (interactive) {
                    Modifier
                        .tactileHighlight(
                            tactile,
                            color = if (c.isDark) Color.White else c.textPrimary,
                            maxAlpha = if (c.isDark) 0.12f else 0.07f
                        )
                        .tactileTouch(tactile, enabled)
                        .tactileClickable(
                            enabled = enabled,
                            role = role,
                            onClickLabel = onClickLabel,
                            haptic = haptic,
                            onClick = onClick!!
                        )
                } else Modifier
            ),
        content = content
    )
}
