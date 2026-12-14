package com.example.braindump.ui

import com.example.braindump.AppRoute
import com.example.braindump.ui.components.SwipeMath
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.BdMotion
import com.example.braindump.ui.motion.TactileSpecs
import com.example.braindump.ui.motion.hapticConstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/** Pure JVM checks on the motion tokens, tactile springs, swipe maths and haptic mapping. */
class MotionSpecTest {

    @Test fun durationsMatchTheApprovedTokens() {
        assertEquals(120, BdMotion.FAST)
        assertEquals(220, BdMotion.BASE)
        assertEquals(360, BdMotion.SLOW)
        assertEquals(520, BdMotion.EMPHASIZED)
    }

    @Test fun screenTransitionsStayWithinTheRequestedBudget() {
        assertTrue(BdMotion.SLOW in 250..400)
    }

    // ---- tactile press ----

    @Test fun pressedScalesAreInsideTheRequestedRange() {
        assertTrue(TactileSpecs.BUTTON_SCALE in 0.94f..0.97f)
        assertTrue(TactileSpecs.CARD_SCALE in 0.94f..0.98f)
        assertTrue(TactileSpecs.NAV_SCALE in 0.92f..0.97f)
        // Large panels compress less than small controls.
        assertTrue(TactileSpecs.CARD_SCALE > TactileSpecs.BUTTON_SCALE)
    }

    @Test fun pressInSpringFollowsTheFingerWithoutBouncing() {
        assertTrue(TactileSpecs.pressIn.dampingRatio >= 0.85f)
        assertTrue(TactileSpecs.pressIn.stiffness >= 1000f)
    }

    @Test fun releaseSpringSettlesSoftlyWithAnInvisibleOvershoot() {
        val zeta = TactileSpecs.release.dampingRatio
        assertTrue(zeta in 0.45f..0.7f) // soft, not robotic and not cartoonish
        // Overshoot of a damped spring is exp(-pi * zeta / sqrt(1 - zeta^2)) of the travel.
        val overshootFraction = exp(-PI * zeta / sqrt(1.0 - zeta * zeta))
        val travel = 1f - TactileSpecs.BUTTON_SCALE
        assertTrue("overshoot ${overshootFraction * travel} of the element's size", overshootFraction * travel < 0.01)
    }

    @Test fun cancelledPressReturnsWithoutOvershoot() {
        assertTrue(TactileSpecs.cancel.dampingRatio >= 0.75f)
    }

    // ---- swipe maths ----

    @Test fun swipeFollowsTheFingerThenResistsAndNeverPassesTheLimit() {
        val max = 300f
        assertEquals(0f, SwipeMath.resist(0f, max), 0.0001f)
        assertEquals(-9.9f, SwipeMath.resist(-10f, max), 0.1f) // about 1:1 at the start
        var previous = 0f
        for (raw in listOf(-50f, -100f, -200f, -400f, -2000f)) {
            val shown = abs(SwipeMath.resist(raw, max))
            assertTrue(shown > previous)          // keeps moving
            assertTrue(shown < max)               // but never reaches the cap
            assertTrue(shown < abs(raw))          // always lags the finger once it moves
            previous = shown
        }
        assertEquals(0f, SwipeMath.resist(-100f, 0f), 0f)
        assertTrue(SwipeMath.resist(80f, max) > 0f) // sign preserved
    }

    @Test fun swipeTriggersOnlyPastTheThresholdToTheLeft() {
        val width = 400f
        val threshold = width * SwipeMath.THRESHOLD_FRACTION
        assertFalse(SwipeMath.passed(-threshold + 1f, threshold))
        assertTrue(SwipeMath.passed(-threshold, threshold))
        assertFalse(SwipeMath.passed(threshold * 2, threshold)) // rightward drags never trigger
        assertFalse(SwipeMath.passed(-500f, 0f))
        assertEquals(0.5f, SwipeMath.progress(-threshold / 2, threshold), 0.0001f)
        assertEquals(1f, SwipeMath.progress(-threshold * 3, threshold), 0f)
        assertTrue(SwipeMath.THRESHOLD_FRACTION < SwipeMath.MAX_TRAVEL_FRACTION)
    }

    // ---- haptics ----

    @Test fun hapticMappingPicksNewerConstantsWhereAvailable() {
        assertNotEquals(hapticConstant(BdHaptic.Confirm, 29), hapticConstant(BdHaptic.Confirm, 30))
        assertNotEquals(hapticConstant(BdHaptic.Select, 26), hapticConstant(BdHaptic.Select, 34))
        assertNotEquals(hapticConstant(BdHaptic.ToggleOn, 33), hapticConstant(BdHaptic.ToggleOn, 34))
        assertNotEquals(hapticConstant(BdHaptic.ToggleOn, 34), hapticConstant(BdHaptic.ToggleOff, 34))
        for (kind in BdHaptic.values()) {
            for (sdk in listOf(26, 27, 29, 30, 33, 34, 36)) {
                assertTrue("$kind at $sdk", hapticConstant(kind, sdk) >= 0)
            }
        }
    }

    // ---- navigation direction ----

    @Test fun tabsTravelByTheirOrder() {
        assertTrue(AppRoute.Dump.isForwardTo(AppRoute.Library))
        assertTrue(AppRoute.Library.isForwardTo(AppRoute.Settings))
        assertFalse(AppRoute.Settings.isForwardTo(AppRoute.Dump))
        assertFalse(AppRoute.Library.isForwardTo(AppRoute.Dump))
    }

    @Test fun pushedScreensOpenForwardAndReturnBackward() {
        assertTrue(AppRoute.Dump.isForwardTo(AppRoute.Assistant))
        assertTrue(AppRoute.Settings.isForwardTo(AppRoute.Reminders))
        assertFalse(AppRoute.Assistant.isForwardTo(AppRoute.Dump))
        assertFalse(AppRoute.Reminders.isForwardTo(AppRoute.Settings))
    }

    @Test fun onlyDumpLibraryAndSettingsAreTabs() {
        assertEquals(
            listOf(AppRoute.Dump, AppRoute.Library, AppRoute.Settings),
            AppRoute.values().filter { it.isTab }
        )
    }
}
