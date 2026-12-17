package com.zuwwiks.volumecontroloverlay.ui.mixer

import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.CancellationSignal
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isEmpty
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.snackbar.Snackbar
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.VolumeApplication
import com.zuwwiks.volumecontroloverlay.audio.AppPlayback
import com.zuwwiks.volumecontroloverlay.audio.RootAudioClient
import com.zuwwiks.volumecontroloverlay.audio.RootAudioFeature

internal class AdvancedAudioPanel(
    val view: View,
    private val feature: RootAudioFeature,
    onBack: () -> Unit,
    private val animateResize: (() -> Unit) -> Unit
) {
    private val context = view.context
    private val rows = view.findViewById<LinearLayout>(R.id.rootAudioRows)
    private val message = view.findViewById<TextView>(R.id.rootAudioMessage)
    private val refresh = view.findViewById<View>(R.id.rootAudioRefresh)
    private var loadRequest: CancellationSignal? = null

    init {
        view.findViewById<MaterialToolbar>(R.id.rootAudioToolbar).apply {
            setTitle(
                if (feature ==
                    RootAudioFeature.DEVICES
                ) {
                    R.string.root_audio_devices
                } else {
                    R.string.root_audio_players
                }
            )
            setNavigationOnClickListener { onBack() }
        }
        refresh.setOnClickListener { load() }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) = load()
            override fun onViewDetachedFromWindow(view: View) {
                loadRequest?.cancel()
                loadRequest = null
            }
        })
    }

    private fun load() {
        loadRequest?.cancel()
        refresh.isEnabled = false
        when (feature) {
            RootAudioFeature.DEVICES -> loadDevices()
            RootAudioFeature.PLAYERS -> loadPlayers()
        }
    }

    private fun loadDevices() {
        val manager = context.getSystemService(AudioManager::class.java)
        val devices = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter(::isMediaOutput)
            .distinctBy { it.type to it.address }
        if (devices.isEmpty()) {
            replaceRows {}
            message.setText(R.string.root_audio_no_devices)
            refresh.isEnabled = true
            return
        }

        message.setText(R.string.root_audio_per_device)
        val arguments = devices.map { listOf(it.type.toString(), RootAudioClient.address(it.address)) }
        val range = manager.getStreamMinVolume(
            AudioManager.STREAM_MUSIC
        )..manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        runAudio(listOf("devices") + arguments.flatten(), { lines ->
            lines.map { line ->
                val fields = line.split(' ', limit = 2)
                require(fields.size == 2)
                val index = fields[0].toInt()
                require(index in devices.indices)
                index to fields[1].toInt()
            }
        }) { volumes ->
            replaceRows {
                for ((index, value) in volumes) {
                    val device = devices[index]
                    val row = addSlider(
                        if (device.type ==
                            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                        ) {
                            context.getString(R.string.output_speaker)
                        } else {
                            device.productName
                        },
                        range,
                        value,
                        outputIcon(device.type),
                        percent = false
                    )
                    bindLiveVolume(row, value, listOf("device") + arguments[index], {
                        it.single().toInt()
                    }) { _, applied ->
                        applied
                    }
                }
            }
        }
    }

    private fun loadPlayers() {
        message.setText(R.string.root_audio_session)
        runAudio(listOf("players"), AppPlayback::decode) { apps ->
            replaceRows {
                val levels = (context.applicationContext as VolumeApplication).appVolumeLevels
                levels.reconcile(apps)
                for (app in apps) {
                    val initial = levels.volume(app) ?: continue
                    val row = addSlider(appName(app.uid), 0..100, initial, R.drawable.ic_music, percent = true)
                    bindLiveVolume(row, initial, listOf("player-volume", app.uid.toString()), { ids ->
                        ids.map(AppPlayback::playerId)
                    }) { requested, ids ->
                        if (ids.isNotEmpty()) {
                            levels.record(app.uid, ids, requested)
                            requested
                        } else {
                            null
                        }
                    }
                }
                if (rows.isEmpty()) message.setText(R.string.root_audio_no_players)
            }
        }
    }

    private fun replaceRows(addRows: () -> Unit) = animateResize {
        rows.removeAllViews()
        addRows()
    }

    private fun <T> bindLiveVolume(
        row: SystemMixerRow,
        initial: Int,
        command: List<String>,
        decode: (List<String>) -> T,
        appliedValue: (Int, T) -> Int?
    ) {
        val writer = RootAudioClient.SliderWriter(context, decode)
        var applied = initial
        var revision = 0
        row.onUserChange { requested ->
            if (!refresh.isEnabled) {
                row.render(applied)
                return@onUserChange false
            }
            val request = ++revision
            writer.write(command + requested.toString()) { result ->
                val value = result.getOrNull()?.let { appliedValue(requested, it) }
                if (value != null) applied = value
                if (request != revision || !row.view.isAttachedToWindow) return@write

                row.render(applied)
                if (result.isFailure) {
                    showUnavailable()
                } else if (value == null && feature == RootAudioFeature.PLAYERS && refresh.isEnabled) {
                    load()
                }
            }
            true
        }
    }

    private fun <T> runAudio(args: List<String>, decode: (List<String>) -> T, onSuccess: (T) -> Unit) {
        loadRequest = RootAudioClient.run(context, args, decode) { result ->
            if (!view.isAttachedToWindow) return@run
            loadRequest = null
            refresh.isEnabled = true
            result.fold(onSuccess) { showUnavailable() }
        }
    }

    private fun showUnavailable() {
        if (rows.isEmpty()) {
            message.setText(R.string.root_audio_unavailable)
        } else {
            Snackbar.make(rows, R.string.root_audio_unavailable, Snackbar.LENGTH_SHORT).show()
        }
    }

    private fun addSlider(
        label: CharSequence,
        range: IntRange,
        value: Int,
        icon: Int,
        percent: Boolean
    ): SystemMixerRow {
        val rowView = LayoutInflater.from(context).inflate(R.layout.system_mixer_control, rows, false)
        rows.addView(rowView)
        return SystemMixerRow(rowView, label, range, icon).apply {
            if (percent) showValue { context.getString(R.string.zone_value_percent, it) }
            render(value)
        }
    }

    private fun outputIcon(type: Int): Int = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> R.drawable.ic_audio_phone
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> R.drawable.ic_bluetooth
        AudioDeviceInfo.TYPE_HDMI -> R.drawable.ic_speaker
        else -> R.drawable.ic_headphones
    }

    private fun appName(uid: Int): CharSequence {
        val packageManager = context.packageManager
        val name = packageManager.getPackagesForUid(uid)?.firstOrNull()
            ?: return context.getString(R.string.root_audio_uid, uid)
        return try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(name, 0))
        } catch (_: PackageManager.NameNotFoundException) {
            name
        }
    }

    private fun isMediaOutput(device: AudioDeviceInfo): Boolean = when (device.type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_HDMI -> true
        else ->
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET || device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
    }
}
