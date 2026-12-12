package com.gitplay.app.ui.components

import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/**
 * Wraps the system haptics so one switch in Settings silences every buzz in the app.
 *
 * It is installed once, at the top of the UI (MainActivity), as the value of LocalHapticFeedback. Every screen,
 * the navigation bar and Material's own switches and sliders already ask LocalHapticFeedback, so none of them
 * needed to change. [enabled] is read on every call, so turning the switch takes effect immediately.
 */
class GatedHaptics(
    private val delegate: HapticFeedback,
    private val enabled: () -> Boolean,
) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (enabled()) delegate.performHapticFeedback(hapticFeedbackType)
    }
}
