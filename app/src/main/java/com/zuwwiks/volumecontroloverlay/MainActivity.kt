package com.zuwwiks.volumecontroloverlay

import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDialog
import androidx.core.app.LocaleManagerCompat
import androidx.core.content.edit
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.zuwwiks.volumecontroloverlay.audio.AudioStreamDetector
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.settings.MotionEventDuration
import com.zuwwiks.volumecontroloverlay.settings.MotionPreset
import com.zuwwiks.volumecontroloverlay.settings.SettingsTransfer
import com.zuwwiks.volumecontroloverlay.ui.displayBounds
import com.zuwwiks.volumecontroloverlay.ui.edgeTick
import com.zuwwiks.volumecontroloverlay.ui.mixer.MixerContent
import com.zuwwiks.volumecontroloverlay.ui.mixer.mixerHeight
import com.zuwwiks.volumecontroloverlay.ui.mixer.mixerWidth
import com.zuwwiks.volumecontroloverlay.ui.pixels
import com.zuwwiks.volumecontroloverlay.ui.settings.AppPreferencesDialog
import com.zuwwiks.volumecontroloverlay.ui.settings.IndicatorSettings
import com.zuwwiks.volumecontroloverlay.ui.settings.RootSettings
import com.zuwwiks.volumecontroloverlay.ui.settings.SliderRow

class MainActivity : AppCompatActivity() {
    private lateinit var enableSwitch: MaterialSwitch
    private lateinit var preferences: SharedPreferences
    private lateinit var indicatorSettings: IndicatorSettings
    private lateinit var rootSettings: RootSettings
    private var mixerDialog: AppCompatDialog? = null

    private val exportSettings = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) transferSettings(it, reading = false)
    }

    private val importSettings = registerForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) transferSettings(it, reading = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        preferences = EdgeTouchSettings.preferences(this)
        bindContent()
        SettingsTransfer.result.observe(this) { completion ->
            if (completion == null) return@observe
            SettingsTransfer.clearResult()
            if (completion.reading) {
                bindContent()
                refreshGestureSettings()
            }
            Toast.makeText(this, completion.message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun bindContent() {
        mixerDialog?.dismiss()
        setContentView(R.layout.activity_main)
        val content = findViewById<View>(R.id.main)
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            val safe = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.updatePadding(left = safe.left, top = safe.top, right = safe.right, bottom = safe.bottom)
            insets
        }

        bindSettings()
        indicatorSettings = IndicatorSettings(content, preferences, this)
        indicatorSettings.bind()
        bindMotionSettings()
        findViewById<View>(R.id.settingsExport).setOnClickListener { exportSettings.launch("zuwwiks-settings.json") }
        findViewById<View>(R.id.settingsImport).setOnClickListener {
            importSettings.launch(arrayOf("application/json", "application/octet-stream"))
        }
        rootSettings = RootSettings(content, preferences)
        rootSettings.bind()
        findViewById<View>(R.id.openMixer).setOnClickListener {
            it.edgeTick()
            showMixer()
        }
        findViewById<View>(R.id.overlayPermission).setOnClickListener { openOverlaySettings() }
        findViewById<MaterialToolbar>(R.id.settingsToolbar).setOnMenuItemClickListener { item ->
            if (item.itemId != R.id.openAppSettings) return@setOnMenuItemClickListener false
            AppPreferencesDialog(this, preferences).show()
            true
        }
    }

    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val pending = preferences.getString(EdgeTouchSettings.PENDING_APP_LOCALES, null)
            if (pending != null && LocaleManagerCompat.getApplicationLocales(this).toLanguageTags() == pending) {
                preferences.edit { remove(EdgeTouchSettings.PENDING_APP_LOCALES) }
            }
        }
        refreshGestureSettings()
    }

    private fun refreshGestureSettings() {
        indicatorSettings.refreshOpacity()
        val allowed = canUseEdgeWindows()
        val enabled = preferences.getBoolean(EdgeTouchSettings.ENABLED, false)
        findViewById<View>(R.id.overlayPermission).isVisible = !allowed
        enableSwitch.setOnCheckedChangeListener(null)
        enableSwitch.isChecked = enabled && allowed
        enableSwitch.setOnCheckedChangeListener { _, checked -> setGesturesEnabled(checked) }
        if (enabled && allowed) startService(Intent(this, EdgeTouchService::class.java))
    }

    private fun setGesturesEnabled(enabled: Boolean) {
        if (enabled && !canUseEdgeWindows()) {
            enableSwitch.isChecked = false
            openOverlaySettings()
            return
        }
        preferences.edit { putBoolean(EdgeTouchSettings.ENABLED, enabled) }
        enableSwitch.edgeTick()
        val service = Intent(this, EdgeTouchService::class.java)
        if (enabled) startService(service) else stopService(service)
    }

    private fun openOverlaySettings() {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:$packageName".toUri()))
    }

    private fun bindSettings() {
        val settings = EdgeTouchSettings.read(preferences)
        enableSwitch = findViewById(R.id.enableSwitch)
        val edges = findViewById<MaterialButtonToggleGroup>(R.id.edges)
        edges.check(
            when (settings.activeEdges) {
                EdgeTouchSettings.LEFT -> R.id.edgeLeft
                EdgeTouchSettings.BOTH -> R.id.edgeBoth
                else -> R.id.edgeRight
            }
        )
        edges.addOnButtonCheckedListener { _, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            val choice = when (id) {
                R.id.edgeLeft -> EdgeTouchSettings.LEFT
                R.id.edgeRight -> EdgeTouchSettings.RIGHT
                R.id.edgeBoth -> EdgeTouchSettings.BOTH
                else -> return@addOnButtonCheckedListener
            }
            preferences.edit { putInt(EdgeTouchSettings.ACTIVE_EDGES, choice) }
            edges.findViewById<View>(id).edgeTick()
        }

        bindZone(
            R.id.zoneWidth,
            R.string.zone_thickness,
            EdgeTouchSettings.THICKNESS,
            EdgeTouchSettings.ZONE_WIDTH,
            settings.thicknessDp,
            R.string.zone_value_dp
        )
        bindZone(
            R.id.zoneHeight,
            R.string.zone_height,
            EdgeTouchSettings.HEIGHT,
            EdgeTouchSettings.ZONE_HEIGHT,
            settings.heightDp,
            R.string.zone_value_dp
        )
        bindZone(
            R.id.zonePosition,
            R.string.zone_position,
            EdgeTouchSettings.POSITION,
            EdgeTouchSettings.ZONE_POSITION,
            settings.positionPercent,
            R.string.zone_value_percent
        )
        bindZone(
            R.id.zoneOpacity,
            R.string.zone_transparency,
            EdgeTouchSettings.TRANSPARENCY,
            EdgeTouchSettings.ZONE_OPACITY,
            settings.transparency,
            R.string.zone_value_percent
        )
    }

    private fun bindZone(id: Int, label: Int, key: String, range: IntRange, value: Int, unit: Int) {
        SliderRow(findViewById(id), label, unit, range).bind(preferences, key, value)
    }

    private fun bindMotionSettings() {
        val profiles = findViewById<ChipGroup>(R.id.motionPreset)
        val sliders = findViewById<View>(R.id.customMotion)
        val preset = MotionPreset.read(preferences)
        profiles.check(preset.button)
        sliders.isVisible = preset == MotionPreset.CUSTOM
        profiles.setOnCheckedStateChangeListener { _, ids ->
            val chosen = MotionPreset.entries.firstOrNull { it.button == ids.firstOrNull() }
                ?: return@setOnCheckedStateChangeListener
            preferences.edit { putString(MotionPreset.KEY, chosen.name) }
            sliders.isVisible = chosen == MotionPreset.CUSTOM
            profiles.findViewById<View>(chosen.button).edgeTick()
        }
        for (event in MotionEventDuration.entries) {
            SliderRow(findViewById(event.row), event.label, R.string.motion_ms, MotionEventDuration.DURATION_RANGE)
                .bind(preferences, event.key, preferences.getInt(event.key, event.appMs))
        }
    }

    private fun transferSettings(uri: Uri, reading: Boolean) {
        if (!SettingsTransfer.start(this, uri, reading)) {
            Toast.makeText(this, R.string.archive_busy, Toast.LENGTH_SHORT).show()
        } else if (reading) {
            rootSettings.bind()
        }
    }

    private fun showMixer() {
        if (canUseEdgeWindows() && preferences.getBoolean(EdgeTouchSettings.ENABLED, false)) {
            startService(
                Intent(this, EdgeTouchService::class.java).setAction(EdgeTouchService.ACTION_SHOW_MIXER)
            )
            return
        }
        if (mixerDialog?.isShowing == true) return
        val dialog = AppCompatDialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val content = MixerContent(this, AudioStreamDetector(this), dialog::dismiss, false, {
            dialog.dismiss()
            startActivity(Intent(this, AudioOutputActivity::class.java))
        }) { action ->
            dialog.dismiss()
            startActivity(Intent(action))
        }
        dialog.onBackPressedDispatcher.addCallback(object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!content.back()) dialog.dismiss()
            }
        })
        dialog.setContentView(content.view)
        dialog.window?.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        dialog.setOnDismissListener { mixerDialog = null }
        mixerDialog = dialog
        dialog.show()

        val display = getSystemService(WindowManager::class.java).displayBounds()
        val safe = ViewCompat.getRootWindowInsets(findViewById(R.id.main))?.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val width = mixerWidth(this, display.width() - (safe?.left ?: 0) - (safe?.right ?: 0) - pixels(24))
        val height = display.height() - (safe?.top ?: 0) - (safe?.bottom ?: 0) - pixels(24)
        dialog.window?.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        dialog.window?.setLayout(width, mixerHeight(this, height))
    }

    override fun onDestroy() {
        mixerDialog?.dismiss()
        super.onDestroy()
    }
}
