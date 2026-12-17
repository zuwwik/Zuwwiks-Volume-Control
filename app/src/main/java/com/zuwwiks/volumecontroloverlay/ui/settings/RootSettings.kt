package com.zuwwiks.volumecontroloverlay.ui.settings

import android.content.SharedPreferences
import android.os.CancellationSignal
import android.view.View
import androidx.core.content.edit
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.snackbar.Snackbar
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.RootAudioCommand
import com.zuwwiks.volumecontroloverlay.audio.RootAudioClient
import com.zuwwiks.volumecontroloverlay.audio.RootAudioFeature
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.settings.SettingsTransfer
import com.zuwwiks.volumecontroloverlay.ui.edgeTick

internal class RootSettings(private val root: View, private val preferences: SharedPreferences) {
    private val requests = mutableMapOf<Int, CancellationSignal>()

    init {
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = Unit
            override fun onViewDetachedFromWindow(view: View) {
                cancelRequests()
            }
        })
    }

    fun bind() {
        cancelRequests()
        bindRootSwitch(R.id.rootDevicesSwitch, RootAudioFeature.DEVICES)
        bindRootSwitch(R.id.rootPlayersSwitch, RootAudioFeature.PLAYERS)
        bindRootSwitch(R.id.rootSilentSwitch, EdgeTouchSettings.ROOT_SILENT_MODE, "silent")
    }

    private fun bindRootSwitch(id: Int, feature: RootAudioFeature) =
        bindRootSwitch(id, feature.preference, feature.command)

    private fun bindRootSwitch(id: Int, preference: String, command: String) {
        val control = root.findViewById<MaterialSwitch>(id)
        control.setOnCheckedChangeListener(null)
        control.isEnabled = !SettingsTransfer.importing
        control.isChecked = preferences.getBoolean(preference, false)
        control.setOnCheckedChangeListener { _, checked ->
            if (!checked) {
                preferences.edit { putBoolean(preference, false) }
                return@setOnCheckedChangeListener
            }
            control.isEnabled = false
            val revision = SettingsTransfer.importRevision
            requests[id] = RootAudioClient.run(root.context, listOf("probe", command)) { result ->
                requests.remove(id)
                if (!control.isAttachedToWindow) return@run
                if (revision != SettingsTransfer.importRevision) {
                    bindRootSwitch(id, preference, command)
                    return@run
                }
                control.isEnabled = true
                val status = result.getOrNull()?.singleOrNull()
                if (status == "ok") {
                    preferences.edit { putBoolean(preference, true) }
                    control.edgeTick()
                } else {
                    control.isChecked = false
                    val message = if (command == "silent" && status == RootAudioCommand.UNSUPPORTED) {
                        R.string.root_silent_unsupported
                    } else {
                        R.string.root_audio_unavailable
                    }
                    Snackbar.make(control, message, Snackbar.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun cancelRequests() {
        requests.values.forEach { it.cancel() }
        requests.clear()
    }
}
