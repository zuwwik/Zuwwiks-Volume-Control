package com.zuwwiks.volumecontroloverlay.ui.mixer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.snackbar.Snackbar
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.VolumeApplication
import com.zuwwiks.volumecontroloverlay.audio.AudioStreamDetector
import com.zuwwiks.volumecontroloverlay.audio.RootAudioClient
import com.zuwwiks.volumecontroloverlay.audio.STREAM_ASSISTANT
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.settings.MotionEventDuration
import com.zuwwiks.volumecontroloverlay.ui.AudioChannel
import com.zuwwiks.volumecontroloverlay.ui.edgeTick

internal class MixerPanel(
    val view: View,
    private val audio: AudioStreamDetector,
    onClose: () -> Unit,
    private val locked: Boolean,
    onSelectOutput: () -> Unit,
    onSelectApps: () -> Unit,
    private val animatePageChange: (() -> Unit) -> Unit,
    private val openSettings: (String) -> Unit
) {
    private val context = view.context
    private val inflater = LayoutInflater.from(context)
    private val modes = view.findViewById<MaterialButtonToggleGroup>(R.id.ringerModes)
    private val controls = view.findViewById<LinearLayout>(R.id.streamControls)
    private val collapsedMedia = view.findViewById<LinearLayout>(R.id.mediaControl)
    private val expandable = view.findViewById<ExpandableVolumeRows>(R.id.expandableStreams)
    private val expandButton = view.findViewById<View>(R.id.mixerExpand)
    private val extras = view.findViewById<LinearLayout>(R.id.extraStreams)
    private val morePanel = view.findViewById<LinearLayout>(R.id.mixerMoreControls)
    private val moreButton = view.findViewById<TextView>(R.id.mixerMore)
    private val scroll = view.findViewById<NestedScrollView>(R.id.mixerScroll)
    private val ringer = (context.applicationContext as VolumeApplication).ringerMode
    private val notificationHint = TextView(context).apply {
        setText(R.string.ring_muted_hint)
        setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
    }
    private val rows = buildMap {
        put(AudioChannel.MEDIA, addChannel(AudioChannel.MEDIA, collapsedMedia))
        for (channel in listOf(
            AudioChannel.CALLS,
            AudioChannel.RING,
            AudioChannel.NOTIFICATIONS,
            AudioChannel.ALARMS
        )) {
            put(channel, addChannel(channel, expandable))
            if (channel == AudioChannel.NOTIFICATIONS) expandable.addView(notificationHint)
        }
    }
    private val extraRows by lazy {
        buildMap {
            for (channel in listOf(AudioChannel.SYSTEM, AudioChannel.DIALPAD)) {
                put(channel, addChannel(channel, extras))
            }
            audio.assistantVolumeRange()?.let { range ->
                put(AudioChannel.ASSISTANT, addChannel(AudioChannel.ASSISTANT, extras, range))
            }
        }
    }
    private var renderingMode = false
    private var pendingAssistantVolume = false
    private val mixerOutput = MixerOutput(view, audio, locked, onSelectOutput)
    private val refreshVolumes = Runnable(::refresh)
    private val ringerChanged: () -> Unit = ::refresh
    private val volumeChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = scheduleVolumeRefresh()
    }

    init {
        view.findViewById<View>(R.id.closeMixer).setOnClickListener { onClose() }
        moreButton.setOnClickListener {
            it.edgeTick()
            setMore(!morePanel.isVisible)
        }
        expandButton.setOnClickListener {
            it.edgeTick()
            setExpanded(!expandable.isExpanded)
        }
        view.findViewById<View>(R.id.appVolumes).apply {
            isVisible =
                !locked &&
                EdgeTouchSettings.preferences(context).getBoolean(EdgeTouchSettings.ROOT_AUDIO_PLAYERS, false)
            setOnClickListener {
                edgeTick()
                onSelectApps()
            }
        }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                ringer.addListener(ringerChanged)
                mixerOutput.attach()
                refresh()
                ContextCompat.registerReceiver(
                    context,
                    volumeChanges,
                    IntentFilter().apply {
                        addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
                        addAction("android.media.VOLUME_CHANGED_ACTION")
                        addAction("android.media.STREAM_MUTE_CHANGED_ACTION")
                    },
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                if (ringer.usesRoot) {
                    RootAudioClient.run(context, listOf("probe", "silent")) {}
                }
            }

            override fun onViewDetachedFromWindow(view: View) {
                mixerOutput.detach()
                ringer.removeListener(ringerChanged)
                context.unregisterReceiver(volumeChanges)
                view.removeCallbacks(refreshVolumes)
            }
        })

        view.findViewById<View>(R.id.fixedVolume).isVisible = audio.volumeFixed
        modes.children.filterIsInstance<MaterialButton>().forEach { it.maxLines = 2 }
        modes.addOnButtonCheckedListener { _, id, checked ->
            if (checked && !renderingMode) changeRingerMode(id)
        }
        refresh()
    }

    private fun scheduleVolumeRefresh() {
        view.removeCallbacks(refreshVolumes)
        view.postDelayed(refreshVolumes, 48L)
    }

    private fun setExpanded(show: Boolean) {
        val event = if (show) MotionEventDuration.MIXER_EXPAND else MotionEventDuration.MIXER_COLLAPSE
        val duration = event.duration(context)
        expandable.setExpanded(show, duration)
        expandButton.animate().rotation(if (show) 180f else 0f).setDuration(duration.coerceAtMost(220L)).start()
        expandButton.contentDescription =
            context.getString(if (show) R.string.mixer_collapse else R.string.mixer_expand)
        ViewCompat.setStateDescription(
            expandButton,
            context.getString(if (show) R.string.mixer_expanded else R.string.mixer_collapsed)
        )
        refresh()
    }

    fun back(): Boolean {
        if (!morePanel.isVisible) return false
        setMore(false)
        return true
    }

    private fun setMore(show: Boolean) = animatePageChange { renderMore(show) }

    private fun renderMore(show: Boolean) {
        morePanel.isVisible = show
        controls.isVisible = !show
        moreButton.setText(if (show) R.string.back_to_mixer else R.string.mixer_more)
        scroll.scrollTo(0, 0)
        refresh()
    }

    private fun mixerStream(channel: AudioChannel): Int =
        if (channel == AudioChannel.ASSISTANT) audio.assistantStream else channel.stream

    private fun addChannel(
        channel: AudioChannel,
        parent: LinearLayout,
        range: IntRange = audio.volumeRange(channel.stream)
    ): SystemMixerRow {
        val stream = mixerStream(channel)
        val label = if (channel == AudioChannel.ASSISTANT && stream == AudioManager.STREAM_MUSIC) {
            R.string.stream_assistant_shared
        } else {
            channel.label
        }
        val rowView = inflater.inflate(R.layout.system_mixer_control, parent, false)
        parent.addView(rowView)
        val row = SystemMixerRow(rowView, context.getText(label), range, channel.icon)
        if (stream == STREAM_ASSISTANT) {
            if (!locked) bindAssistantVolume(row)
            return row
        }
        return row.apply {
            onUserChange { requested ->
                val before = audio.getVolume(stream)
                val applied = audio.setVolume(stream, requested)
                val policyControlled = channel == AudioChannel.RING || channel == AudioChannel.NOTIFICATIONS
                if (applied != requested && requested == 0 && policyControlled && !audio.hasPolicyAccess) {
                    showPolicyAccess()
                }
                render(applied)
                scheduleVolumeRefresh()
                applied != before
            }
            if (channel == AudioChannel.MEDIA ||
                channel == AudioChannel.RING ||
                channel == AudioChannel.NOTIFICATIONS
            ) {
                onMute {
                    if (channel == AudioChannel.RING && ringer.silent) {
                        changeRingerMode(R.id.ringerNormal)
                    } else {
                        audio.toggleMute(stream)
                        refresh()
                    }
                }
            }
        }
    }

    private fun bindAssistantVolume(row: SystemMixerRow) {
        val writer = RootAudioClient.SliderWriter(context) { it.single().toInt() }
        var latest = 0
        row.onUserChange { requested ->
            val request = ++latest
            pendingAssistantVolume = true
            writer.write(listOf("assistant-volume", requested.toString())) { result ->
                if (request != latest) return@write
                pendingAssistantVolume = false
                if (!view.isAttachedToWindow) return@write

                val applied = result.getOrNull()
                row.render(applied ?: audio.getVolume(STREAM_ASSISTANT))
                if (applied == null && morePanel.isVisible) {
                    Snackbar.make(view, R.string.root_audio_unavailable, Snackbar.LENGTH_SHORT).show()
                } else {
                    scheduleVolumeRefresh()
                }
            }
            true
        }
    }

    private fun changeRingerMode(buttonId: Int) {
        val mode = when (buttonId) {
            R.id.ringerNormal -> AudioManager.RINGER_MODE_NORMAL
            R.id.ringerVibrate -> AudioManager.RINGER_MODE_VIBRATE
            R.id.ringerSilent -> AudioManager.RINGER_MODE_SILENT
            else -> return
        }
        ringer.change(mode) { applied ->
            if (view.isAttachedToWindow) {
                if (applied) {
                    modes.findViewById<View>(buttonId).edgeTick()
                } else {
                    Snackbar.make(view, R.string.ringer_mode_unavailable, Snackbar.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun refresh() {
        val volumeFixed = audio.volumeFixed
        refreshRingerMode(volumeFixed)
        refreshRows(volumeFixed)
    }

    private fun refreshRingerMode(volumeFixed: Boolean) {
        renderingMode = true
        modes.check(
            when (ringer.displayedMode) {
                AudioManager.RINGER_MODE_SILENT -> R.id.ringerSilent
                AudioManager.RINGER_MODE_VIBRATE -> R.id.ringerVibrate
                else -> R.id.ringerNormal
            }
        )
        for (i in 0 until modes.childCount) {
            modes.getChildAt(i).apply {
                isEnabled = !volumeFixed && ringer.pending == null
            }
        }
        renderingMode = false
    }

    private fun refreshRows(volumeFixed: Boolean) {
        val ringMuted = audio.isMuted(AudioManager.STREAM_RING)
        notificationHint.isVisible = ringMuted
        val visibleRows = if (morePanel.isVisible) extraRows else rows
        for ((channel, row) in visibleRows) {
            val stream = mixerStream(channel)
            val changingRinger = ringer.pending != null &&
                (channel == AudioChannel.RING || channel == AudioChannel.NOTIFICATIONS)
            val blocked = channel == AudioChannel.NOTIFICATIONS && ringMuted || stream == STREAM_ASSISTANT && locked
            row.setEnabled(!volumeFixed && !changingRinger && !blocked)
            row.setMuted(audio.isMuted(stream))
            if (stream != STREAM_ASSISTANT || !pendingAssistantVolume) row.render(audio.getVolume(stream))
        }
    }

    private fun showPolicyAccess() {
        Snackbar.make(view, R.string.policy_help, Snackbar.LENGTH_LONG)
            .setAction(R.string.open_settings) { openSettings(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS) }
            .show()
    }
}
