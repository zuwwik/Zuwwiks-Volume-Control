package com.zuwwiks.volumecontroloverlay.audio

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter
import android.os.Build
import android.util.Log
import com.zuwwiks.volumecontroloverlay.R

internal const val STREAM_ASSISTANT = 11

internal class AudioStreamDetector(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val mediaAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
    private val notifications = context.getSystemService(NotificationManager::class.java)
    val legacyMediaRouter by lazy {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            context.getSystemService(MediaRouter::class.java)
        } else {
            null
        }
    }

    val ringerMode: Int get() = audioManager.ringerMode
    val volumeFixed: Boolean get() = audioManager.isVolumeFixed
    val musicActive: Boolean get() = audioManager.isMusicActive
    val hasPolicyAccess: Boolean get() = notifications.isNotificationPolicyAccessGranted
    val dndOff: Boolean get() = notifications.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL

    @Suppress("DiscouragedApi")
    val assistantStream: Int by lazy {
        if (Build.VERSION.SDK_INT > Build.VERSION_CODES.TIRAMISU) {
            STREAM_ASSISTANT
        } else {
            val resources = context.resources
            val config = resources.getIdentifier("config_useAssistantVolume", "bool", "android")
            if (config != 0 && !resources.getBoolean(config)) {
                AudioManager.STREAM_MUSIC
            } else {
                STREAM_ASSISTANT
            }
        }
    }

    fun setRingerMode(mode: Int): Boolean {
        try {
            audioManager.ringerMode = mode
        } catch (_: SecurityException) {
            return false
        }
        return ringerMode == mode
    }

    enum class AudioOutput(val label: Int, val icon: Int) {
        SPEAKER(R.string.output_speaker, R.drawable.ic_speaker),
        HEADPHONES(R.string.output_headphones, R.drawable.ic_headphones),
        BLUETOOTH(R.string.output_bluetooth, R.drawable.ic_bluetooth),
        OTHER(R.string.system_output_header, R.drawable.ic_speaker)
    }

    fun activeStream(): Int = when (audioManager.mode) {
        AudioManager.MODE_RINGTONE -> AudioManager.STREAM_RING
        AudioManager.MODE_IN_CALL,
        AudioManager.MODE_IN_COMMUNICATION -> AudioManager.STREAM_VOICE_CALL
        else -> AudioManager.STREAM_MUSIC
    }

    fun outputDevice(): Pair<AudioOutput, CharSequence?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val route = legacyMediaRouter?.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO)
            val type = when (route?.deviceType) {
                MediaRouter.RouteInfo.DEVICE_TYPE_BLUETOOTH -> AudioOutput.BLUETOOTH
                MediaRouter.RouteInfo.DEVICE_TYPE_SPEAKER -> AudioOutput.SPEAKER
                else -> AudioOutput.OTHER
            }
            return type to route?.name
        }
        val devices = audioManager.getAudioDevicesForAttributes(mediaAttributes)
        val device = devices.firstOrNull {
            it.type != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER &&
                it.type != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE
        } ?: devices.firstOrNull() ?: return AudioOutput.OTHER to null

        return when (device.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> AudioOutput.SPEAKER to null
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST,
            AudioDeviceInfo.TYPE_HEARING_AID -> AudioOutput.BLUETOOTH to device.productName
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET -> AudioOutput.HEADPHONES to null
            else -> AudioOutput.OTHER to device.productName
        }
    }

    fun registerDeviceCallback(callback: AudioDeviceCallback) {
        audioManager.registerAudioDeviceCallback(callback, null)
    }

    fun unregisterDeviceCallback(callback: AudioDeviceCallback) {
        audioManager.unregisterAudioDeviceCallback(callback)
    }

    fun registerPlaybackCallback(callback: AudioManager.AudioPlaybackCallback) {
        audioManager.registerAudioPlaybackCallback(callback, null)
    }

    fun unregisterPlaybackCallback(callback: AudioManager.AudioPlaybackCallback) {
        audioManager.unregisterAudioPlaybackCallback(callback)
    }

    fun volumeRange(stream: Int): IntRange =
        audioManager.getStreamMinVolume(stream)..audioManager.getStreamMaxVolume(stream)

    fun assistantVolumeRange(): IntRange? {
        if (assistantStream == AudioManager.STREAM_MUSIC) return volumeRange(assistantStream)

        return try {
            val max = audioManager.getStreamMaxVolume(STREAM_ASSISTANT)
            val min = try {
                audioManager.getStreamMinVolume(STREAM_ASSISTANT)
            } catch (_: IllegalArgumentException) {
                0
            }
            min..max
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    fun getVolume(stream: Int): Int = audioManager.getStreamVolume(stream)

    fun isMuted(stream: Int): Boolean = audioManager.isStreamMute(stream)

    fun toggleMute(stream: Int) {
        val direction = if (isMuted(stream)) AudioManager.ADJUST_UNMUTE else AudioManager.ADJUST_MUTE
        try {
            audioManager.adjustStreamVolume(stream, direction, 0)
        } catch (error: SecurityException) {
            Log.w("AudioStreamDetector", "Could not toggle mute for stream $stream", error)
        }
    }

    fun setVolume(stream: Int, volume: Int): Int {
        try {
            audioManager.setStreamVolume(stream, volume, 0)
        } catch (error: SecurityException) {
            Log.w("AudioStreamDetector", "Could not set volume for stream $stream", error)
        }
        return getVolume(stream)
    }
}
