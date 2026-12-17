package com.zuwwiks.volumecontroloverlay.ui.mixer

import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.MediaRouter
import android.os.CancellationSignal
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.audio.AudioStreamDetector
import com.zuwwiks.volumecontroloverlay.audio.RootAudioClient
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.ui.edgeTick

internal class MixerOutput(
    private val view: View,
    private val audio: AudioStreamDetector,
    private val locked: Boolean,
    onSelectOutput: () -> Unit
) {
    private val context = view.context
    private val output = view.findViewById<View>(R.id.mixerOutput)
    private val outputName = view.findViewById<TextView>(R.id.mixerOutputName)
    private val outputStatus = view.findViewById<TextView>(R.id.mixerOutputStatus)
    private val outputIcon = view.findViewById<ImageView>(R.id.mixerOutputIcon)
    private var playbackPackage: String? = null
    private var playbackRequest: CancellationSignal? = null
    private val updatePlayback = Runnable(::refreshPlayback)
    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = schedulePlaybackUpdate()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = schedulePlaybackUpdate()
    }
    private val mediaRoutes = object : MediaRouter.SimpleCallback() {
        override fun onRouteSelected(router: MediaRouter, type: Int, info: MediaRouter.RouteInfo) = refreshOutput()

        override fun onRouteChanged(router: MediaRouter, info: MediaRouter.RouteInfo) = refreshOutput()
    }
    private val playback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) =
            schedulePlaybackUpdate()
    }

    init {
        if (locked) {
            output.isClickable = false
            output.isFocusable = false
        } else {
            output.setOnClickListener {
                it.edgeTick()
                onSelectOutput()
            }
        }
    }

    fun attach() {
        refreshOutput()
        audio.registerDeviceCallback(devices)
        audio.legacyMediaRouter?.addCallback(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, mediaRoutes)
        audio.registerPlaybackCallback(playback)
        schedulePlaybackUpdate()
    }

    fun detach() {
        playbackRequest?.cancel()
        playbackRequest = null
        playbackPackage = null
        audio.unregisterDeviceCallback(devices)
        audio.legacyMediaRouter?.removeCallback(mediaRoutes)
        audio.unregisterPlaybackCallback(playback)
        view.removeCallbacks(updatePlayback)
    }

    private fun refreshOutput() {
        val (type, name) = audio.outputDevice()
        val label = context.getString(
            if (type == AudioStreamDetector.AudioOutput.SPEAKER) R.string.system_this_phone else type.label
        )
        outputName.text = if (name.isNullOrBlank()) label else name
        val app = playbackPackage?.let(::appLabel)
        outputStatus.text = when {
            audio.activeStream() == AudioManager.STREAM_VOICE_CALL -> context.getString(R.string.mixer_calling)
            app != null -> context.getString(R.string.mixer_playing, app)
            else -> context.getString(R.string.system_output_header)
        }
        output.contentDescription =
            "${outputStatus.text}. ${context.getString(R.string.output_select, outputName.text)}"
        outputIcon.setImageResource(
            if (type == AudioStreamDetector.AudioOutput.SPEAKER) R.drawable.ic_audio_phone else type.icon
        )
        val playing = app != null || audio.musicActive
        val fill = if (playing) androidx.appcompat.R.attr.colorPrimary else MaterialR.attr.colorSurfaceContainerHighest
        val tint = if (playing) MaterialR.attr.colorOnPrimary else MaterialR.attr.colorOnSurface
        outputIcon.backgroundTintList = ColorStateList.valueOf(MaterialColors.getColor(outputIcon, fill))
        outputIcon.imageTintList = ColorStateList.valueOf(MaterialColors.getColor(outputIcon, tint))
    }

    private fun schedulePlaybackUpdate() {
        if (!view.isAttachedToWindow) return
        view.removeCallbacks(updatePlayback)
        view.postDelayed(updatePlayback, 120L)
    }

    private fun refreshPlayback() {
        refreshOutput()
        if (locked) return
        val prefs = EdgeTouchSettings.preferences(context)
        if (!prefs.getBoolean(EdgeTouchSettings.ROOT_AUDIO_PLAYERS, false) &&
            !prefs.getBoolean(EdgeTouchSettings.ROOT_AUDIO_DEVICES, false)
        ) {
            return
        }
        playbackRequest?.cancel()
        playbackRequest = RootAudioClient.run(context, listOf("now-playing")) { result ->
            playbackRequest = null
            if (view.isAttachedToWindow) {
                playbackPackage = result.getOrNull()?.firstOrNull()
                refreshOutput()
            }
        }
    }

    private fun appLabel(pkg: String): CharSequence = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0))
    } catch (_: PackageManager.NameNotFoundException) {
        pkg
    }
}
