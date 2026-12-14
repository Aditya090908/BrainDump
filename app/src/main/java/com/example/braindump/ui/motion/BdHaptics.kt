package com.example.braindump.ui.motion

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/** The few moments in BrainDump that get a tactile tick. Ordinary taps deliberately have none. */
enum class BdHaptic {
    /** Soft tick for choosing something (navigation tab, filter chip, list selection). */
    Select,

    /** Short confirmation that an action succeeded (thought saved, reminder completed, delete confirmed). */
    Confirm,

    /** A switch or favourite turned on / off. */
    ToggleOn,
    ToggleOff,

    /** A swipe reached the point where letting go will trigger its action. */
    Threshold
}

/** Maps a [BdHaptic] to the lightest suitable platform constant for the running Android version. */
internal fun hapticConstant(kind: BdHaptic, sdk: Int = Build.VERSION.SDK_INT): Int = when (kind) {
    BdHaptic.Select -> when {
        sdk >= 34 -> HapticFeedbackConstants.SEGMENT_TICK
        sdk >= 27 -> HapticFeedbackConstants.TEXT_HANDLE_MOVE
        else -> HapticFeedbackConstants.CLOCK_TICK
    }
    BdHaptic.Confirm -> if (sdk >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
    BdHaptic.ToggleOn -> if (sdk >= 34) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.CLOCK_TICK
    BdHaptic.ToggleOff -> if (sdk >= 34) HapticFeedbackConstants.TOGGLE_OFF else HapticFeedbackConstants.CLOCK_TICK
    BdHaptic.Threshold ->
        if (sdk >= 34) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstants.CLOCK_TICK
}

/**
 * Haptics through `View.performHapticFeedback` without any override flag, so Android's own
 * "touch feedback / haptic feedback" setting is respected (when the user turned it off nothing
 * happens). Calls closer together than [MIN_GAP_MS] are dropped so nothing ever buzzes in bursts.
 */
@Stable
class BdHaptics internal constructor(private val view: View) {
    private var lastAt = 0L

    fun perform(kind: BdHaptic) {
        val now = SystemClock.uptimeMillis()
        if (now - lastAt < MIN_GAP_MS) return
        lastAt = now
        view.performHapticFeedback(hapticConstant(kind))
    }

    companion object {
        const val MIN_GAP_MS = 60L
    }
}

@Composable
fun rememberBdHaptics(): BdHaptics {
    val view = LocalView.current
    return remember(view) { BdHaptics(view) }
}
