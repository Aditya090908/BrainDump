package com.example.braindump.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.LocalBdReduceMotion
import com.example.braindump.ui.motion.rememberBdHaptics
import com.example.braindump.ui.theme.BrainDumpTheme
import kotlin.math.abs
import kotlin.math.exp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Pure maths for the swipe, kept separate so it can be unit-tested. */
object SwipeMath {
    /** Fraction of the width the finger must travel before letting go triggers the action. */
    const val THRESHOLD_FRACTION = 0.32f

    /** The card can never be dragged further than this fraction of its width. */
    const val MAX_TRAVEL_FRACTION = 0.5f

    /**
     * Rubber-band: follows the finger almost 1:1 at first, then resists more and more and never
     * passes [max]. Sign is preserved.
     */
    fun resist(raw: Float, max: Float): Float {
        if (max <= 0f) return 0f
        val travel = max * (1f - exp(-abs(raw) / max))
        return if (raw < 0f) -travel else travel
    }

    /** 0 to 1: how close the drag is to the trigger point (used to fade the action in). */
    fun progress(raw: Float, threshold: Float): Float =
        if (threshold <= 0f) 0f else (abs(raw) / threshold).coerceIn(0f, 1f)

    /** True when a leftward drag has gone far enough to trigger. */
    fun passed(raw: Float, threshold: Float): Boolean = threshold > 0f && raw <= -threshold
}

/**
 * Swipe left to reveal a delete action. Releasing past the threshold calls [onTrigger] (callers
 * open their existing delete confirmation; nothing is deleted by the swipe alone) and the card
 * springs back. Only horizontal drags are claimed, so vertical scrolling is untouched, and the
 * delete button on the card remains the accessible path.
 */
@Composable
fun SwipeToDelete(
    onTrigger: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val c = BrainDumpTheme.colors
    val scope = rememberCoroutineScope()
    val trigger by rememberUpdatedState(onTrigger)
    val haptics = rememberBdHaptics()
    val reduce = LocalBdReduceMotion.current
    var raw by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableIntStateOf(0) }
    var armed by remember { mutableStateOf(false) }
    val settleJob = remember { arrayOfNulls<Job>(1) }

    fun threshold() = widthPx * SwipeMath.THRESHOLD_FRACTION
    fun maxTravel() = widthPx * SwipeMath.MAX_TRAVEL_FRACTION

    fun settle(triggered: Boolean) {
        armed = false
        settleJob[0]?.cancel()
        settleJob[0] = scope.launch {
            animate(
                initialValue = raw,
                targetValue = 0f,
                animationSpec = if (reduce) snap() else spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)
            ) { value, _ -> raw = value }
        }
        if (triggered) trigger()
    }

    Box(modifier.onSizeChanged { widthPx = it.width }) {
        // Action revealed behind the card.
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = SwipeMath.progress(raw, threshold()) }
                .padding(end = 20.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(c.stateDanger.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(BdIcons.Trash, contentDescription = null, tint = c.stateDanger)
            }
        }
        Box(
            Modifier
                .graphicsLayer { translationX = SwipeMath.resist(raw, maxTravel()) }
                .pointerInput(reduce, haptics) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            settleJob[0]?.cancel()
                            armed = false
                        },
                        onDragEnd = { settle(SwipeMath.passed(raw, threshold())) },
                        onDragCancel = { settle(false) },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            raw = (raw + dragAmount).coerceIn(-widthPx.toFloat(), 0f)
                            val nowPassed = SwipeMath.passed(raw, threshold())
                            if (nowPassed && !armed) {
                                armed = true
                                haptics.perform(BdHaptic.Threshold) // letting go now will trigger
                            } else if (!nowPassed && armed) {
                                armed = false
                            }
                        }
                    )
                }
        ) { content() }
    }
}
