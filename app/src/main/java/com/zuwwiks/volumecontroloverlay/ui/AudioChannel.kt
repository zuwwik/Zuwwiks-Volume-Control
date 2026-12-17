package com.zuwwiks.volumecontroloverlay.ui

import android.media.AudioManager
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.audio.STREAM_ASSISTANT

internal enum class AudioChannel(val stream: Int, val label: Int, val icon: Int) {
    MEDIA(AudioManager.STREAM_MUSIC, R.string.stream_music, R.drawable.ic_music),
    RING(AudioManager.STREAM_RING, R.string.stream_ring, R.drawable.ic_ring),
    NOTIFICATIONS(AudioManager.STREAM_NOTIFICATION, R.string.stream_notification, R.drawable.ic_notification),
    ALARMS(AudioManager.STREAM_ALARM, R.string.stream_alarm, R.drawable.ic_alarm),
    CALLS(AudioManager.STREAM_VOICE_CALL, R.string.stream_call, R.drawable.ic_voice),
    SYSTEM(AudioManager.STREAM_SYSTEM, R.string.stream_system, R.drawable.ic_system),
    DIALPAD(AudioManager.STREAM_DTMF, R.string.stream_dtmf, R.drawable.ic_keypad),
    ASSISTANT(STREAM_ASSISTANT, R.string.stream_assistant, R.drawable.ic_assistant)
}
