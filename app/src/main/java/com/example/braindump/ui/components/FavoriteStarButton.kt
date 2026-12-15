package com.example.braindump.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.BdMotion
import com.example.braindump.ui.motion.LocalBdReduceMotion
import com.example.braindump.ui.motion.motionSpec
import com.example.braindump.ui.motion.rememberBdHaptics
import com.example.braindump.ui.theme.BrainDumpTheme

/**
 * Favourite toggle: the icon cross-fades between outline and filled, the colour animates, and
 * the star pops once when it becomes a favourite (not on first composition, not when un-starring).
 */
@Composable
fun FavoriteStarButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = BrainDumpTheme.colors
    val reduce = LocalBdReduceMotion.current
    val pop = remember { Animatable(1f) }
    var firstRun by remember { mutableStateOf(true) }

    LaunchedEffect(isFavorite) {
        if (firstRun) {
            firstRun = false
        } else if (isFavorite && !reduce) {
            pop.snapTo(0.6f)
            pop.animateTo(1f, BdMotion.popSpring())
        }
    }

    val tint by animateColorAsState(
        targetValue = if (isFavorite) c.accentDefault else c.textSecondary,
        animationSpec = motionSpec(BdMotion.fast()),
        label = "starTint"
    )

    val haptics = rememberBdHaptics()
    BdIconButton(
        onClick = {
            // Subtle selection tick: "on" when it is about to become a favourite, "off" when it is removed.
            haptics.perform(if (isFavorite) BdHaptic.ToggleOff else BdHaptic.ToggleOn)
            onClick()
        },
        modifier = modifier
    ) {
        Crossfade(
            targetState = isFavorite,
            animationSpec = motionSpec(BdMotion.fast()),
            label = "starIcon"
        ) { favorite ->
            Icon(
                imageVector = if (favorite) BdIcons.StarFill else BdIcons.Star,
                contentDescription = if (favorite) "Remove from favourites" else "Add to favourites",
                tint = tint,
                modifier = Modifier.graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                }
            )
        }
    }
}
