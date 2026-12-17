package com.zuwwiks.volumecontroloverlay.settings

import android.content.Context
import android.content.SharedPreferences

internal data class EdgeTouchSettings(
    val enabled: Boolean,
    val activeEdges: Int,
    val thicknessDp: Int,
    val transparency: Int,
    val heightDp: Int,
    val positionPercent: Int
) {
    companion object {
        const val ENABLED = "enabled"
        const val PENDING_APP_LOCALES = "pending_app_locales"
        const val LOCKSCREEN_GESTURES = "lockscreen_gestures"
        const val EXCLUDED_PACKAGES = "gesture_excluded_packages"
        const val ACTIVE_EDGES = "active_edges"
        const val THICKNESS = "zone_thickness"
        const val TRANSPARENCY = "zone_transparency"
        const val HEIGHT = "zone_height"
        const val POSITION = "zone_position"
        const val HAPTICS = "haptic_feedback"
        const val INDICATOR_STYLE = "indicator_style"
        const val INDICATOR_PLACEMENT = "indicator_placement"
        const val INDICATOR_WIDTH = "indicator_width"
        const val INDICATOR_HEIGHT = "indicator_height"
        const val INDICATOR_OFFSET = "indicator_offset"
        const val INDICATOR_GAP = "indicator_gap"
        const val INDICATOR_OPACITY = "indicator_opacity"
        const val INDICATOR_SHOW_ICON = "indicator_show_icon"
        const val INDICATOR_SHOW_PERCENT = "indicator_show_percent"
        const val ROOT_AUDIO_DEVICES = "root_audio_devices"
        const val ROOT_AUDIO_PLAYERS = "root_audio_players"
        const val ROOT_SILENT_MODE = "root_silent_mode"

        const val LEFT = 0
        const val RIGHT = 1
        const val BOTH = 2

        private const val DEFAULT_ZONE_WIDTH_DP = 30
        private const val DEFAULT_ZONE_HEIGHT_DP = 182
        private const val DEFAULT_ZONE_POSITION_PERCENT = 29

        val ZONE_WIDTH = 20..50
        val ZONE_HEIGHT = 100..450
        val ZONE_OPACITY = 0..100
        val ZONE_POSITION = 0..100

        fun preferences(context: Context): SharedPreferences =
            context.getSharedPreferences("EdgeTouchPrefs", Context.MODE_PRIVATE)

        fun excludedPackages(preferences: SharedPreferences): Set<String> =
            preferences.getStringSet(EXCLUDED_PACKAGES, null).orEmpty()

        fun read(prefs: SharedPreferences) = EdgeTouchSettings(
            enabled = prefs.getBoolean(ENABLED, false),
            activeEdges = prefs.getInt(ACTIVE_EDGES, RIGHT),
            thicknessDp = prefs.getInt(THICKNESS, DEFAULT_ZONE_WIDTH_DP),
            transparency = prefs.getInt(TRANSPARENCY, 0),
            heightDp = prefs.getInt(HEIGHT, DEFAULT_ZONE_HEIGHT_DP),
            positionPercent = prefs.getInt(POSITION, DEFAULT_ZONE_POSITION_PERCENT)
        )
    }
}
