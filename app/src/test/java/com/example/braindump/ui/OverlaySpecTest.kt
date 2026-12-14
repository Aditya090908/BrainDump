package com.example.braindump.ui

import com.example.braindump.ui.motion.BdOverlayController
import com.example.braindump.ui.motion.BdOverlayMath
import com.example.braindump.ui.motion.BdOverlaySpecs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sqrt

/** Pure JVM checks on the frosted-overlay choreography and its blur budget. */
class OverlaySpecTest {

    @Test fun dialogScalesFromPointNineFourToOne() {
        assertEquals(0.94f, BdOverlayMath.dialogScale(0f), 0.0001f)
        assertEquals(1f, BdOverlayMath.dialogScale(1f), 0.0001f)
        assertTrue(BdOverlayMath.dialogScale(0.5f) in 0.94f..1f)
    }

    @Test fun openingSpringsSettleWithoutAVisibleBounce() {
        for (spring in listOf(BdOverlaySpecs.dialogOpen, BdOverlaySpecs.sheetOpen)) {
            val zeta = spring.dampingRatio
            val overshoot = exp(-PI * zeta / sqrt(1.0 - zeta * zeta))
            assertTrue("overshoot $overshoot", overshoot < 0.01) // under 1% of the travel
        }
        // 6% of scale travel at under 1% overshoot is far below anything visible.
        assertTrue((1f - BdOverlaySpecs.DIALOG_START_SCALE) < 0.08f)
    }

    @Test fun closingIsQuickAndWithinTheRequestedWindow() {
        assertTrue(BdOverlaySpecs.dialogClose.durationMillis in 150..400)
        assertTrue(BdOverlaySpecs.sheetClose.durationMillis in 150..400)
    }

    @Test fun scrimIsStrongerWhenThereIsNoRealBlur() {
        assertEquals(0f, BdOverlayMath.scrimAlpha(0f, true), 0f)
        assertEquals(BdOverlaySpecs.SCRIM_ALPHA_BLUR, BdOverlayMath.scrimAlpha(1f, true), 0.0001f)
        assertEquals(BdOverlaySpecs.SCRIM_ALPHA_NO_BLUR, BdOverlayMath.scrimAlpha(1f, false), 0.0001f)
        assertEquals(BdOverlaySpecs.SCRIM_ALPHA_BLUR, BdOverlayMath.scrimAlpha(3f, true), 0.0001f) // clamped
        assertTrue(BdOverlaySpecs.SCRIM_ALPHA_NO_BLUR > BdOverlaySpecs.SCRIM_ALPHA_BLUR)
    }

    @Test fun blurFollowsTheOverlayAndRespectsTheBudget() {
        assertEquals(0f, BdOverlayMath.blurRadiusDp(0f, true), 0f)
        assertEquals(BdOverlaySpecs.MAX_BLUR_DP, BdOverlayMath.blurRadiusDp(1f, true), 0.0001f)
        assertEquals(BdOverlaySpecs.MAX_BLUR_DP / 2f, BdOverlayMath.blurRadiusDp(0.5f, true), 0.0001f)
        assertEquals(BdOverlaySpecs.MAX_BLUR_DP, BdOverlayMath.blurRadiusDp(5f, true), 0.0001f) // clamped
        assertEquals(0f, BdOverlayMath.blurRadiusDp(1f, false), 0f)                              // no blur below API 31
        // Performance guard: a modest radius, and sheets blur less than dialogs.
        assertTrue(BdOverlaySpecs.MAX_BLUR_DP <= 24f)
        assertTrue(BdOverlaySpecs.SHEET_BLUR_FRACTION < 1f)
        assertTrue(BdOverlaySpecs.BACKGROUND_PUSH_BACK <= 0.03f)
    }

    @Test fun controllerReportsTheStrongestOpenOverlay() {
        val controller = BdOverlayController()
        assertEquals(0f, controller.level, 0f)
        assertFalse(controller.isActive)

        val dialog = Any()
        val sheet = Any()
        controller.setLevel(dialog, 0.4f)
        controller.setLevel(sheet, 0.7f)
        assertTrue(controller.isActive)
        assertEquals(0.7f, controller.level, 0.0001f)

        controller.remove(sheet)
        assertEquals(0.4f, controller.level, 0.0001f)
        controller.remove(dialog)
        assertEquals(0f, controller.level, 0f)
        assertFalse(controller.isActive)
    }
}
