package com.example.braindump.ui.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.TactileSpecs
import com.example.braindump.ui.motion.rememberBdHaptics
import com.example.braindump.ui.motion.rememberTactileState
import com.example.braindump.ui.motion.tactile

/** Material TextButton with the shared tactile press (compresses on touch-down) and Material's ripple. */
@Composable
fun BdTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    haptic: BdHaptic? = null,
    content: @Composable RowScope.() -> Unit
) {
    val tactile = rememberTactileState()
    val haptics = rememberBdHaptics()
    TextButton(
        onClick = {
            if (haptic != null) haptics.perform(haptic)
            onClick()
        },
        modifier = modifier.tactile(tactile, enabled, TactileSpecs.BUTTON_SCALE),
        enabled = enabled,
        content = content
    )
}

/** Material IconButton (48dp touch target) with the shared tactile press. */
@Composable
fun BdIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    haptic: BdHaptic? = null,
    content: @Composable () -> Unit
) {
    val tactile = rememberTactileState()
    val haptics = rememberBdHaptics()
    IconButton(
        onClick = {
            if (haptic != null) haptics.perform(haptic)
            onClick()
        },
        modifier = modifier.tactile(tactile, enabled, TactileSpecs.BUTTON_SCALE),
        enabled = enabled,
        content = content
    )
}
