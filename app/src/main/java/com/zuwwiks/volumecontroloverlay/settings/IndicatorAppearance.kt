package com.zuwwiks.volumecontroloverlay.settings

import android.content.SharedPreferences
import com.zuwwiks.volumecontroloverlay.R

internal enum class VolumeIndicatorStyle(val layout: Int, val button: Int, val widthDp: Int, val heightDp: Int) {
    LINE(R.layout.volume_overlay_line, R.id.indicatorLine, 38, 114),
    BAR(R.layout.volume_overlay_bar, R.id.indicatorBar, 56, 132),
    PILL(R.layout.volume_overlay_pill, R.id.indicatorPill, 52, 140),
    WAVE(R.layout.volume_overlay_wave, R.id.indicatorWave, 52, 132),
    SEGMENTS(R.layout.volume_overlay_meter, R.id.indicatorSegments, 44, 128),
    DOT(R.layout.volume_overlay_meter, R.id.indicatorDot, 36, 114),
    LINEAGE(R.layout.volume_overlay_system, R.id.indicatorSystem, 56, 254);

    val colorKey: String get() = "indicator_color_${name.lowercase()}"

    companion object {
        private val legacyStyles = mapOf("CAPSULE" to PILL, "DIGITS" to PILL, "RING" to BAR)

        fun isKnownPreference(value: String): Boolean = value in legacyStyles || entries.any { it.name == value }

        fun fromPreference(value: String?): VolumeIndicatorStyle =
            legacyStyles[value] ?: entries.firstOrNull { it.name == value } ?: BAR
    }
}

internal enum class IndicatorPlacement(val button: Int) {
    OPPOSITE_EDGE(R.id.indicatorOppositeEdge),
    ACTIVE_EDGE(R.id.indicatorActiveEdge);

    companion object {
        fun fromPreference(value: String?): IndicatorPlacement? =
            if (value == "FOLLOW_FINGER") ACTIVE_EDGE else entries.firstOrNull { it.name == value }
    }
}

internal data class IndicatorAppearance(
    val style: VolumeIndicatorStyle,
    val width: Int,
    val height: Int,
    val offset: Int,
    val gap: Int,
    val opacity: Int,
    val showIcon: Boolean,
    val showPercent: Boolean,
    val color: String,
    val placement: IndicatorPlacement
) {
    val alpha: Float get() = opacity / 100f

    companion object {
        val WIDTH = 32..88
        val HEIGHT = 88..300
        val OFFSET = -160..160
        val GAP = 0..16
        val OPACITY = 0..100
        private const val DEFAULT_OPACITY = 78

        fun read(prefs: SharedPreferences): IndicatorAppearance {
            val style = VolumeIndicatorStyle.fromPreference(prefs.getString(EdgeTouchSettings.INDICATOR_STYLE, null))
            val placement = prefs.getString(EdgeTouchSettings.INDICATOR_PLACEMENT, null)
            return IndicatorAppearance(
                style,
                prefs.getInt(EdgeTouchSettings.INDICATOR_WIDTH, style.widthDp).coerceIn(WIDTH),
                prefs.getInt(EdgeTouchSettings.INDICATOR_HEIGHT, style.heightDp).coerceIn(HEIGHT),
                prefs.getInt(EdgeTouchSettings.INDICATOR_OFFSET, 0).coerceIn(OFFSET),
                prefs.getInt(EdgeTouchSettings.INDICATOR_GAP, 1).coerceIn(GAP),
                prefs.getInt(EdgeTouchSettings.INDICATOR_OPACITY, DEFAULT_OPACITY).coerceIn(OPACITY),
                prefs.getBoolean(EdgeTouchSettings.INDICATOR_SHOW_ICON, true),
                prefs.getBoolean(EdgeTouchSettings.INDICATOR_SHOW_PERCENT, style != VolumeIndicatorStyle.LINEAGE),
                prefs.getString(style.colorKey, null)?.takeIf(IndicatorColorPreference::isValid)
                    ?: IndicatorTone.DEFAULT.name,
                IndicatorPlacement.fromPreference(placement) ?: IndicatorPlacement.OPPOSITE_EDGE
            )
        }
    }
}
