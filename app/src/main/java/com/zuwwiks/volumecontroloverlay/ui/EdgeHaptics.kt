package com.zuwwiks.volumecontroloverlay.ui

import android.view.HapticFeedbackConstants
import android.view.View
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings

internal fun View.edgeTick() {
    val preferences = EdgeTouchSettings.preferences(context)
    if (preferences.getBoolean(EdgeTouchSettings.HAPTICS, true)) {
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
}
