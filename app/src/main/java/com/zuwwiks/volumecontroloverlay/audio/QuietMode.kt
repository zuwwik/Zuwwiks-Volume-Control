package com.zuwwiks.volumecontroloverlay.audio

import android.content.Context
import android.media.AudioManager
import android.util.Log
import androidx.core.content.edit
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings

internal class QuietMode(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val prefs = EdgeTouchSettings.preferences(context)
    private val streams = intArrayOf(AudioManager.STREAM_RING, AudioManager.STREAM_NOTIFICATION)
    private val allStreams = (1 shl streams.size) - 1

    val enabled: Boolean
        get() = prefs.contains(MUTED_BY_APP) && streams.all(audio::isStreamMute)

    fun enable() {
        val before = mutedStreams()
        if (before == allStreams && prefs.contains(MUTED_BY_APP)) return

        streams.forEach { adjust(it, AudioManager.ADJUST_MUTE) }
        val muted = mutedStreams()
        val changed = muted and (before.inv() or prefs.getInt(MUTED_BY_APP, 0))
        if (muted == allStreams) {
            prefs.edit { putInt(MUTED_BY_APP, changed) }
        } else {
            restore(changed)
        }
    }

    fun disable() {
        restore(prefs.getInt(MUTED_BY_APP, 0))
    }

    private fun restore(changed: Int) {
        streams.forEachIndexed { index, stream ->
            if (changed and (1 shl index) != 0) {
                adjust(stream, AudioManager.ADJUST_UNMUTE)
            }
        }
        val remaining = changed and mutedStreams()
        prefs.edit {
            if (remaining == 0) remove(MUTED_BY_APP) else putInt(MUTED_BY_APP, remaining)
        }
    }

    private fun mutedStreams(): Int = streams.foldIndexed(0) { index, flags, stream ->
        if (audio.isStreamMute(stream)) flags or (1 shl index) else flags
    }

    private fun adjust(stream: Int, action: Int) {
        try {
            audio.adjustStreamVolume(stream, action, 0)
        } catch (error: SecurityException) {
            Log.w("QuietMode", "Could not adjust mute for stream $stream", error)
        }
    }

    private companion object {
        const val MUTED_BY_APP = "quiet_muted_streams"
    }
}
