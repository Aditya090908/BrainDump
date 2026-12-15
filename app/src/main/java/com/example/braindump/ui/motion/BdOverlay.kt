package com.example.braindump.ui.motion

import android.os.Build
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Tokens for floating overlays (dialogs and sheets). One progress value 0..1 drives the scrim,
 * the panel and the background blur together, so the three always move as one.
 */
object BdOverlaySpecs {
    /** Blur radius of the screen behind a dialog at full progress. Sheets use [SHEET_BLUR_FRACTION] of it. */
    const val MAX_BLUR_DP = 18f
    const val SHEET_BLUR_FRACTION = 0.7f

    const val DIALOG_START_SCALE = 0.94f
    const val DIALOG_RISE_DP = 12f

    /** The screen behind recedes slightly (up to 2%) as an overlay opens. */
    const val BACKGROUND_PUSH_BACK = 0.02f

    /** Scrim strength: lighter when the real blur is available, heavier when it is not. */
    const val SCRIM_ALPHA_BLUR = 0.34f
    const val SCRIM_ALPHA_NO_BLUR = 0.58f

    /** Opening: a calm spring that settles without a visible bounce (about 0.5% overshoot). */
    val dialogOpen: SpringSpec<Float> = spring(dampingRatio = 0.86f, stiffness = 420f)
    val sheetOpen: SpringSpec<Float> = spring(dampingRatio = 0.9f, stiffness = 380f)

    /** Closing: a quick ease-out, then the overlay is removed. */
    val dialogClose: TweenSpec<Float> = tween(BdMotion.BASE, easing = BdMotion.Exit)
    val sheetClose: TweenSpec<Float> = tween(260, easing = BdMotion.Exit)
}

/** Pure choreography maths (unit-tested). */
object BdOverlayMath {
    fun dialogScale(progress: Float): Float =
        BdOverlaySpecs.DIALOG_START_SCALE + (1f - BdOverlaySpecs.DIALOG_START_SCALE) * progress

    fun scrimAlpha(progress: Float, blurSupported: Boolean): Float =
        (if (blurSupported) BdOverlaySpecs.SCRIM_ALPHA_BLUR else BdOverlaySpecs.SCRIM_ALPHA_NO_BLUR) *
            progress.coerceIn(0f, 1f)

    fun blurRadiusDp(level: Float, blurSupported: Boolean): Float =
        if (!blurSupported) 0f else BdOverlaySpecs.MAX_BLUR_DP * level.coerceIn(0f, 1f)
}

/** Real background blur uses RenderEffect, which exists from Android 12 (API 31). Older versions use the heavier scrim only. */
val BdBlurSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Tracks how open each overlay is. The root of the app reads [level] inside a graphics-layer
 * lambda (draw phase), so opening a dialog never recomposes the app behind it.
 */
@Stable
class BdOverlayController {
    private val levels = mutableStateMapOf<Any, Float>()

    /** 0..1: openness of the strongest open overlay. */
    val level: Float
        get() = levels.values.maxOrNull() ?: 0f

    /** True while any overlay is on screen. Screens use it to pause decorative looping animation. */
    val isActive: Boolean by derivedStateOf { levels.isNotEmpty() }

    fun setLevel(key: Any, value: Float) {
        levels[key] = value
    }

    fun remove(key: Any) {
        levels.remove(key)
    }
}

val LocalBdOverlay = staticCompositionLocalOf { BdOverlayController() }

@Composable
fun rememberBdOverlayController(): BdOverlayController = remember { BdOverlayController() }

/**
 * Put this on the layer that contains the whole app UI. While an overlay is open it blurs (API 31+)
 * and gently pushes back everything beneath it. One RenderEffect, one layer, no recomposition.
 * With reduced motion the push-back is skipped; the blur itself is static and stays.
 */
fun Modifier.bdOverlayBackdrop(controller: BdOverlayController, reduceMotion: Boolean): Modifier =
    this.graphicsLayer {
        val level = controller.level
        if (level > 0.001f) {
            if (!reduceMotion) {
                val s = 1f - BdOverlaySpecs.BACKGROUND_PUSH_BACK * level
                scaleX = s
                scaleY = s
            }
            if (BdBlurSupported) {
                val radius = BdOverlayMath.blurRadiusDp(level, true).dp.toPx()
                if (radius > 0.5f) renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
            }
        }
    }
