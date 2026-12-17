package com.zuwwiks.volumecontroloverlay.settings

import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR
import com.zuwwiks.volumecontroloverlay.R

internal enum class IndicatorTone(val label: Int, val colorAttribute: Int) {
    DEFAULT(R.string.indicator_color_default, 0),
    LINEAGE(R.string.indicator_color_lineage, AppCompatR.attr.colorPrimary),
    PRIMARY(R.string.indicator_color_primary, AppCompatR.attr.colorPrimary),
    SECONDARY(R.string.indicator_color_secondary, MaterialR.attr.colorSecondary),
    TERTIARY(R.string.indicator_color_tertiary, MaterialR.attr.colorTertiary),
    NEUTRAL(R.string.indicator_color_neutral, MaterialR.attr.colorOnSurfaceVariant)
}

internal object IndicatorColorPreference {
    private val hexColor = Regex("#[0-9a-fA-F]{6}")

    fun isValid(value: String): Boolean = IndicatorTone.entries.any { it.name == value } || hexColor.matches(value)

    fun customCode(value: String): String? = value.trim().let { if (it.startsWith("#")) it else "#$it" }
        .takeIf(hexColor::matches)?.uppercase()
}
