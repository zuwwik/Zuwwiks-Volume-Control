package com.zuwwiks.volumecontroloverlay.ui.mixer

import android.content.Context
import android.view.View
import androidx.core.view.ViewCompat
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.audio.AudioStreamDetector
import com.zuwwiks.volumecontroloverlay.audio.RootAudioFeature
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.settings.MotionEventDuration

internal class MixerContent(
    private val context: Context,
    audio: AudioStreamDetector,
    onClose: () -> Unit,
    locked: Boolean,
    private val openSystemOutput: () -> Unit,
    openSettings: (String) -> Unit
) {
    val view = MixerSheet(context)
    private val advancedPanels = mutableMapOf<RootAudioFeature, AdvancedAudioPanel>()
    private val mixerPanel = MixerPanel(view.inflatePage(R.layout.mixer_panel), audio, onClose, locked, {
        val preferences = EdgeTouchSettings.preferences(context)
        if (preferences.getBoolean(EdgeTouchSettings.ROOT_AUDIO_DEVICES, false)) {
            showAdvanced(RootAudioFeature.DEVICES)
        } else {
            openSystemOutput()
        }
    }, { showAdvanced(RootAudioFeature.PLAYERS) }, ::animatePageChange, openSettings)

    init {
        ViewCompat.setAccessibilityPaneTitle(view, context.getString(R.string.mixer_title))
        view.setOnClickListener { onClose() }
        view.replace(mixerPanel.view)
    }

    fun back(): Boolean {
        if (view.page === mixerPanel.view) return mixerPanel.back()
        replace(mixerPanel.view)
        return true
    }

    private fun showAdvanced(feature: RootAudioFeature) {
        if (!EdgeTouchSettings.preferences(context).getBoolean(feature.preference, false)) return
        val panel = advancedPanels.getOrPut(feature) {
            AdvancedAudioPanel(view.inflatePage(R.layout.root_audio_panel), feature, { back() }) { update ->
                view.transition(pageDuration(), fade = false, update)
            }
        }
        replace(panel.view)
    }

    private fun replace(page: View) = animatePageChange { view.replace(page) }

    private fun animatePageChange(update: () -> Unit) {
        view.transition(pageDuration(), fade = true, update)
    }

    private fun pageDuration(): Long = MotionEventDuration.PAGE.duration(context)
}
