package com.zuwwiks.volumecontroloverlay.settings

import android.content.Context
import android.content.SharedPreferences
import com.zuwwiks.volumecontroloverlay.R

internal enum class MotionPreset(val button: Int) {
    SYSTEM(R.id.motionSystem),
    APP(R.id.motionApp),
    CUSTOM(R.id.motionCustom);

    companion object {
        const val KEY = "motion_preset"
        fun read(prefs: SharedPreferences) = entries.firstOrNull { it.name == prefs.getString(KEY, null) } ?: SYSTEM
    }
}

internal enum class MotionEventDuration(
    val key: String,
    val row: Int,
    val label: Int,
    val appMs: Int,
    val osResource: Int,
    val systemMs: Int? = null
) {
    INDICATOR_IN(
        "motion_indicator_in",
        R.id.motionIndicatorIn,
        R.string.motion_indicator_in,
        165,
        android.R.integer.config_shortAnimTime
    ),
    INDICATOR_OUT(
        "motion_indicator_out",
        R.id.motionIndicatorOut,
        R.string.motion_indicator_out,
        118,
        android.R.integer.config_shortAnimTime
    ),
    MIXER_IN(
        "motion_mixer_in",
        R.id.motionMixerIn,
        R.string.motion_mixer_in,
        170,
        android.R.integer.config_mediumAnimTime
    ),
    MIXER_OUT(
        "motion_mixer_out",
        R.id.motionMixerOut,
        R.string.motion_mixer_out,
        115,
        android.R.integer.config_shortAnimTime
    ),
    PAGE("motion_page", R.id.motionPage, R.string.motion_page, 110, android.R.integer.config_shortAnimTime),
    MIXER_EXPAND("motion_mixer_expand", R.id.motionMixerExpand, R.string.motion_mixer_expand, 280, 0, 500),
    MIXER_COLLAPSE("motion_mixer_collapse", R.id.motionMixerCollapse, R.string.motion_mixer_collapse, 210, 0, 300);

    fun duration(context: Context): Long {
        val prefs = EdgeTouchSettings.preferences(context)
        return when (MotionPreset.read(prefs)) {
            MotionPreset.SYSTEM -> systemMs ?: context.resources.getInteger(osResource)
            MotionPreset.APP -> appMs
            MotionPreset.CUSTOM -> prefs.getInt(key, appMs).coerceIn(DURATION_RANGE)
        }.toLong()
    }

    companion object {
        val DURATION_RANGE = 0..600
    }
}
