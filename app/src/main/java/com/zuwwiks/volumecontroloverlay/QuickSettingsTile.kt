package com.zuwwiks.volumecontroloverlay

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.edit
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings

class QuickSettingsTile : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()

        if (!canUseEdgeWindows()) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            openOverlaySettings(intent)
            return
        }

        val prefs = EdgeTouchSettings.preferences(this)
        val newState = !prefs.getBoolean(EdgeTouchSettings.ENABLED, false)
        prefs.edit { putBoolean(EdgeTouchSettings.ENABLED, newState) }

        val serviceIntent = Intent(this, EdgeTouchService::class.java)
        if (newState) {
            startForegroundService(serviceIntent)
        } else {
            stopService(serviceIntent)
        }

        updateTileState()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openOverlaySettings(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            )
        } else {
            startActivityAndCollapse(intent)
        }
    }

    private fun updateTileState() {
        val prefs = EdgeTouchSettings.preferences(this)
        val isEnabled = prefs.getBoolean(EdgeTouchSettings.ENABLED, false)

        qsTile?.apply {
            state = if (isEnabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = getString(R.string.settings_title)
            icon = Icon.createWithResource(this@QuickSettingsTile, R.drawable.ic_mixer)
            subtitle = getString(if (isEnabled) R.string.tile_enabled else R.string.tile_disabled)
            updateTile()
        }
    }
}
