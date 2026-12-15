package com.example.braindump.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.BdMotion
import com.example.braindump.ui.motion.LocalBdReduceMotion
import com.example.braindump.ui.motion.LocalBdOverlay
import com.example.braindump.ui.motion.TactileSpecs
import com.example.braindump.ui.motion.motionSpec
import com.example.braindump.ui.motion.rememberTactileState
import com.example.braindump.ui.motion.tactileClickable
import com.example.braindump.ui.motion.tactileScale
import com.example.braindump.ui.motion.tactileTouch
import com.example.braindump.ui.theme.BrainDumpTheme

/**
 * Primary action: Ember gradient pill.
 *
 * Pressed look (still orange and amber): the button compresses from the instant of touch, the
 * gradient deepens toward burnt orange, a warm pool of light appears under the finger, the top
 * specular edge stays and the glow shadow lowers as if the button is pushed into the glass. It
 * springs back softly on release. [success] morphs the label into a green "done" state and
 * [loading] swaps it for a small spinner (Send while Gemma works). All press visuals are read in
 * the draw phase, so touching the button causes no recomposition. The glow shadow needs API 28+.
 */
@Composable
fun EmberButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    success: Boolean = false,
    successText: String = "Saved",
    loading: Boolean = false,
    loadingText: String = "Thinking",
    haptic: BdHaptic? = null
) {
    val c = BrainDumpTheme.colors
    val reduce = LocalBdReduceMotion.current
    val shape = RoundedCornerShape(50)
    val tactile = rememberTactileState()
    val active = enabled && !success && !loading

    val fade by animateFloatAsState(
        targetValue = if (enabled || success || loading) 1f else 0.45f,
        animationSpec = motionSpec(BdMotion.base()),
        label = "emberAlpha"
    )
    val successAlpha by animateFloatAsState(
        targetValue = if (success) 1f else 0f,
        animationSpec = motionSpec(BdMotion.base()),
        label = "emberSuccess"
    )
    val mode = when {
        success -> 2
        loading -> 1
        else -> 0
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                tactileScale(tactile, TactileSpecs.BUTTON_SCALE)
                alpha = fade
                val p = tactile.progress.coerceIn(0f, 1f)
                shadowElevation = if (enabled || success || loading) (14.dp.toPx() * (1f - 0.6f * p)) else 0f
                this.shape = shape
                clip = false
                ambientShadowColor = c.emberMid.copy(alpha = 0.5f)
                spotShadowColor = c.emberMid
            }
            .clip(shape)
            .background(Brush.linearGradient(listOf(c.emberStart, c.emberMid, c.emberEnd)))
            .background(c.stateSuccess.copy(alpha = successAlpha))
            .drawWithContent {
                // Pressed appearance, drawn under the label.
                val p = tactile.progress.coerceIn(0f, 1f)
                if (p > 0.01f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color.Transparent, c.emberEnd.copy(alpha = 0.38f * p))
                        )
                    )
                    val t = tactile.touch
                    val center = if (t == Offset.Unspecified) Offset(size.width / 2f, size.height / 2f) else t
                    drawRect(
                        brush = Brush.radialGradient(
                            0f to c.emberStart.copy(alpha = 0.40f * p),
                            1f to Color.Transparent,
                            center = center,
                            radius = size.maxDimension * 0.7f
                        )
                    )
                }
                drawContent()
            }
            .border(
                1.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.45f), Color.Transparent)),
                shape
            )
            .tactileTouch(tactile, active)
            .tactileClickable(enabled = active, role = Role.Button, haptic = haptic, onClick = onClick)
            .animateContentSize(animationSpec = motionSpec(BdMotion.settleSpring()))
            .padding(horizontal = 20.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = mode,
            transitionSpec = {
                if (reduce) {
                    fadeIn(snap()) togetherWith fadeOut(snap())
                } else {
                    (fadeIn(BdMotion.base()) + scaleIn(BdMotion.popSpring(), initialScale = 0.7f)) togetherWith
                        (fadeOut(BdMotion.fast()) + scaleOut(BdMotion.fast(), targetScale = 0.8f))
                }
            },
            label = "emberContent"
        ) { m ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val label = when (m) {
                    2 -> successText
                    1 -> loadingText
                    else -> text
                }
                val ink = if (m == 2) Color.White else c.textOnAccent
                when {
                    m == 2 -> Icon(BdIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = ink)
                    m == 1 && !reduce && !LocalBdOverlay.current.isActive -> CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = ink)
                    leadingIcon != null -> Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(18.dp), tint = ink)
                }
                Text(
                    text = label,
                    style = BrainDumpTheme.type.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = ink,
                    maxLines = 1
                )
            }
        }
    }
}
