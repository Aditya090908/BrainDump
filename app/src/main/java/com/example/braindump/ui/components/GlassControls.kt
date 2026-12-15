package com.example.braindump.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.BdMotion
import com.example.braindump.ui.motion.TactileSpecs
import com.example.braindump.ui.motion.motionSpec
import com.example.braindump.ui.theme.BrainDumpTheme

/** Round glass icon button. 40dp glass, 48dp touch target, spring press feedback. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
        GlassSurface(
            Modifier.size(40.dp),
            shape = CircleShape,
            elevation = 0.dp,
            onClick = onClick,
            enabled = enabled,
            role = Role.Button,
            pressedScale = TactileSpecs.BUTTON_SCALE
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    icon,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(22.dp),
                    tint = BrainDumpTheme.colors.textPrimary
                )
            }
        }
    }
}

/** Indigo (Lumen) glass chip for assistant prompts. */
@Composable
fun AiPromptChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val c = BrainDumpTheme.colors
    Box(modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
        GlassSurface(
            shape = RoundedCornerShape(50),
            tint = GlassTint.Ai,
            elevation = 0.dp,
            onClick = onClick,
            enabled = enabled,
            role = Role.Button,
            pressedScale = TactileSpecs.BUTTON_SCALE
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(BdIcons.Sparkle, contentDescription = null, modifier = Modifier.size(16.dp), tint = c.aiDefault)
                Text(
                    text = text,
                    modifier = Modifier.padding(start = 6.dp),
                    style = BrainDumpTheme.type.labelLarge,
                    color = c.aiDefault,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Neutral glass chip. Selection cross-fades an Ember gradient over the glass and animates the
 * label colour, so switching between chips is a smooth change rather than a swap.
 */
@Composable
fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = BrainDumpTheme.colors
    val progress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = motionSpec(BdMotion.base()),
        label = "chipSelected"
    )
    Box(modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
        GlassSurface(
            shape = RoundedCornerShape(50),
            modifier = Modifier.semantics { this.selected = selected },
            level = GlassLevel.Secondary,
            elevation = 0.dp,
            onClick = onClick,
            role = Role.Tab,
            pressedScale = TactileSpecs.BUTTON_SCALE,
            haptic = if (selected) null else BdHaptic.Select
        ) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = progress }
                    .background(Brush.linearGradient(listOf(c.emberStart, c.emberMid, c.emberEnd)))
            )
            Text(
                text,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                style = BrainDumpTheme.type.labelLarge,
                color = lerp(c.textSecondary, c.textOnAccent, progress),
                maxLines = 1
            )
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(text.uppercase(), Modifier.semantics { heading() },
        style = BrainDumpTheme.type.overline, color = BrainDumpTheme.colors.textTertiary)
}
