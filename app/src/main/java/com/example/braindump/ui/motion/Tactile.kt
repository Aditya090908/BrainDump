package com.example.braindump.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * BrainDump's single tactile interaction system.
 *
 * Why it exists: Compose's `clickable` reports a press to its InteractionSource only after the
 * system tap timeout (about 100 ms) when it sits inside a scrollable container, such as the Dump
 * screen, so feedback driven by that source starts late. [tactileTouch] reads the raw pointer
 * stream instead and starts the animation on finger-down. It never consumes events, so clicks,
 * scrolling and swipes behave exactly as before.
 *
 * Pieces: [TactileState] (an Animatable "pressed amount"), [tactileTouch] (finger tracking),
 * [tactileScale] / [tactile] (compression), [tactileHighlight] (soft light under the finger) and
 * [tactileClickable] (semantics + click, without a ripple).
 */
object TactileSpecs {
    /** Buttons, chips, icon buttons. */
    const val BUTTON_SCALE = 0.95f

    /** Large panels compress less than small controls. */
    const val CARD_SCALE = 0.975f

    /** Navigation items. */
    const val NAV_SCALE = 0.93f

    /** Follows the finger: nearly critically damped, so it feels attached rather than bouncy. */
    val pressIn: SpringSpec<Float> = spring(dampingRatio = 0.9f, stiffness = 1400f)

    /** Release: a soft settle with a barely visible overshoot (well under 1% of size). */
    val release: SpringSpec<Float> = spring(dampingRatio = 0.55f, stiffness = 520f)

    /** Gesture cancelled (finger slid away or a scroll took over): return calmly, no overshoot. */
    val cancel: SpringSpec<Float> = spring(dampingRatio = 0.8f, stiffness = 700f)
}

@Stable
class TactileState internal constructor(
    private val scope: CoroutineScope,
    internal val reduceMotion: Boolean
) {
    private val press = Animatable(0f)
    private var touchX by mutableFloatStateOf(Float.NaN)
    private var touchY by mutableFloatStateOf(Float.NaN)

    /** 0 at rest, 1 fully pressed. Dips just below 0 while the release spring settles. Read it in draw/layer lambdas only. */
    val progress: Float get() = press.value

    /** Where the finger is, or [Offset.Unspecified]. */
    val touch: Offset get() = if (touchX.isNaN()) Offset.Unspecified else Offset(touchX, touchY)

    internal fun onDown(position: Offset) {
        touchX = position.x
        touchY = position.y
        val spec: AnimationSpec<Float> = if (reduceMotion) snap() else TactileSpecs.pressIn
        scope.launch(start = CoroutineStart.UNDISPATCHED) { press.animateTo(1f, spec) }
    }

    internal fun onMove(position: Offset) {
        touchX = position.x
        touchY = position.y
    }

    internal fun onRelease(cancelled: Boolean) {
        val spec: AnimationSpec<Float> = when {
            reduceMotion -> snap()
            cancelled -> TactileSpecs.cancel
            else -> TactileSpecs.release
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) { press.animateTo(0f, spec) }
    }
}

@Composable
fun rememberTactileState(): TactileState {
    val scope = rememberCoroutineScope()
    val reduce = LocalBdReduceMotion.current
    return remember(scope, reduce) { TactileState(scope, reduce) }
}

/** Applies the press compression inside an existing `graphicsLayer {}` so only one layer is created. */
fun GraphicsLayerScope.tactileScale(state: TactileState, pressedScale: Float) {
    if (state.reduceMotion) return
    val s = 1f - (1f - pressedScale) * state.progress
    scaleX = s
    scaleY = s
}

/**
 * Tracks the finger from the moment it touches down until it lifts, slides out of the element or
 * a parent (a scroll or a swipe) takes the gesture over. Never consumes anything.
 */
fun Modifier.tactileTouch(state: TactileState, enabled: Boolean = true): Modifier =
    if (!enabled) this else this.pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            state.onDown(down.position)
            // Let the finger wander a little before the press is treated as cancelled.
            val slop = viewConfiguration.touchSlop * 3f
            var cancelled = true
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                        cancelled = false
                        break
                    }
                    if (change.isConsumed && change.positionChangeIgnoreConsumed() != Offset.Zero) break
                    val p = change.position
                    if (p.x < -slop || p.y < -slop || p.x > size.width + slop || p.y > size.height + slop) break
                    state.onMove(p)
                }
            } finally {
                state.onRelease(cancelled)
            }
        }
    }

/** Compression + finger tracking for components that already handle their own click (Material buttons). */
fun Modifier.tactile(
    state: TactileState,
    enabled: Boolean = true,
    pressedScale: Float = TactileSpecs.BUTTON_SCALE
): Modifier =
    this
        .graphicsLayer { tactileScale(state, pressedScale) }
        .tactileTouch(state, enabled)

/**
 * A soft pool of light under the finger that grows with the press and fades on release. Place it
 * after the shape's clip so it stays inside the element. Drawn in the draw phase only.
 */
fun Modifier.tactileHighlight(state: TactileState, color: Color, maxAlpha: Float = 0.14f): Modifier =
    this.drawWithContent {
        drawContent()
        val p = state.progress.coerceIn(0f, 1f)
        if (p > 0.01f) {
            val t = state.touch
            val center = if (t == Offset.Unspecified) Offset(size.width / 2f, size.height / 2f) else t
            drawRect(
                brush = Brush.radialGradient(
                    0f to color.copy(alpha = maxAlpha * p),
                    1f to Color.Transparent,
                    center = center,
                    radius = size.maxDimension * 0.9f
                )
            )
        }
    }

/**
 * Click + accessibility semantics (role, label, disabled state) without a ripple: the press
 * feedback comes from [TactileState]. Optionally plays a haptic when the click completes.
 */
@Composable
fun Modifier.tactileClickable(
    enabled: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    haptic: BdHaptic? = null,
    onClick: () -> Unit
): Modifier {
    val haptics = rememberBdHaptics()
    val source = remember { MutableInteractionSource() }
    return this.clickable(
        interactionSource = source,
        indication = null,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role
    ) {
        if (haptic != null) haptics.perform(haptic)
        onClick()
    }
}
