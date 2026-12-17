package com.zuwwiks.volumecontroloverlay.audio

import android.app.Application
import android.media.AudioManager
import androidx.annotation.MainThread
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings

internal class RingerMode(private val context: Application) {
    private val audio = AudioStreamDetector(context)
    private val quiet = QuietMode(context)
    private val listeners = mutableSetOf<() -> Unit>()

    var pending: Int? = null
        private set

    val usesRoot: Boolean
        get() = EdgeTouchSettings.preferences(context).getBoolean(EdgeTouchSettings.ROOT_SILENT_MODE, false)

    val silent: Boolean
        get() = quiet.enabled || audio.ringerMode == AudioManager.RINGER_MODE_SILENT

    val displayedMode: Int
        get() {
            pending?.let { return it }
            val mode = audio.ringerMode
            return when {
                quiet.enabled || mode == AudioManager.RINGER_MODE_SILENT && audio.dndOff ->
                    AudioManager.RINGER_MODE_SILENT
                mode == AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_VIBRATE
                else -> AudioManager.RINGER_MODE_NORMAL
            }
        }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    @MainThread
    fun change(mode: Int, onResult: (Boolean) -> Unit) {
        if (pending != null) return
        val changingSilent = mode == AudioManager.RINGER_MODE_SILENT ||
            audio.ringerMode == AudioManager.RINGER_MODE_SILENT
        if (usesRoot && changingSilent && audio.dndOff) {
            pending = mode
            listeners.forEach { it() }
            RootAudioClient.run(context, listOf("ringer-mode", mode.toString()), { it.single().toInt() }) { result ->
                val applied = try {
                    result.getOrNull() == mode || applyMode(mode)
                } finally {
                    pending = null
                    listeners.forEach { it() }
                }
                onResult(applied)
            }
        } else {
            val applied = applyMode(mode)
            listeners.forEach { it() }
            onResult(applied)
        }
    }

    private fun applyMode(mode: Int): Boolean {
        if (mode == AudioManager.RINGER_MODE_SILENT) {
            quiet.enable()
            return quiet.enabled
        }
        quiet.disable()
        return audio.ringerMode == mode || (audio.dndOff && audio.setRingerMode(mode))
    }
}
