package com.example.braindump.ui.motion

import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.example.braindump.ui.common.AppSignals

/**
 * BrainDump motion system. Every animation in the app takes its durations, easings and springs
 * from here so the whole app moves with one personality.
 *
 *  - Durations: FAST 120 (press, toggles), BASE 220 (fades, chips), SLOW 360 (screens, cards),
 *    EMPHASIZED 520 (celebrations, atmosphere).
 *  - Easing: Standard for most movement, Emphasized for entrances, Exit for leaving.
 *  - Springs: press (quick, small overshoot), settle (calm), pop (playful, used once per action).
 */
object BdMotion {
    const val FAST = 120
    const val BASE = 220
    const val SLOW = 360
    const val EMPHASIZED = 520

    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Emphasized = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val Exit = CubicBezierEasing(0.3f, 0f, 1f, 1f)

    fun <T> fast(): TweenSpec<T> = tween(FAST, easing = Standard)
    fun <T> base(): TweenSpec<T> = tween(BASE, easing = Standard)
    fun <T> slow(): TweenSpec<T> = tween(SLOW, easing = Standard)
    fun <T> enter(): TweenSpec<T> = tween(SLOW, easing = Emphasized)
    fun <T> leave(): TweenSpec<T> = tween(BASE, easing = Exit)

    /** Quick return with a hint of overshoot for pressed controls. */
    fun <T> pressSpring(): SpringSpec<T> =
        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)

    /** Calm spring for position and size changes (navigation indicator, layout shifts). */
    fun <T> settleSpring(): SpringSpec<T> =
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)

    /** Playful spring used once per action (favourite star, success tick). */
    fun <T> popSpring(): SpringSpec<T> =
        spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium)
}

/**
 * True when the user turned system animations off ("Remove animations" / animator duration
 * scale 0). All BrainDump motion then becomes instant: state changes still happen, only the
 * movement is removed, so the UI never depends on animation to be understood.
 */
val LocalBdReduceMotion = staticCompositionLocalOf { false }

@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    val tick by AppSignals.resumed.collectAsState() // re-read after returning from system settings
    return remember(tick) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** Returns [spec] normally and an instant snap when reduced motion is on. */
@Composable
fun <T> motionSpec(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
    if (LocalBdReduceMotion.current) snap() else spec

// ---- shared enter/exit transitions for appearing and disappearing content ----

@Composable
fun bdEnter(): EnterTransition =
    if (LocalBdReduceMotion.current) EnterTransition.None
    else fadeIn(BdMotion.enter()) + slideInVertically(BdMotion.enter()) { it / 12 }

@Composable
fun bdExit(): ExitTransition =
    if (LocalBdReduceMotion.current) ExitTransition.None
    else fadeOut(BdMotion.leave()) + slideOutVertically(BdMotion.leave()) { it / 16 }

@Composable
fun bdEnterExpand(): EnterTransition =
    if (LocalBdReduceMotion.current) EnterTransition.None
    else fadeIn(BdMotion.enter()) + expandVertically(BdMotion.enter())

@Composable
fun bdExitShrink(): ExitTransition =
    if (LocalBdReduceMotion.current) ExitTransition.None
    else fadeOut(BdMotion.leave()) + shrinkVertically(BdMotion.leave())
