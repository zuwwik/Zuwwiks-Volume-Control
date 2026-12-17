package com.zuwwiks.volumecontroloverlay.ui.indicator

import android.graphics.Color
import android.view.View
import androidx.appcompat.R as AppCompatR
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.toColorInt
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import com.zuwwiks.volumecontroloverlay.settings.IndicatorTone

internal fun IndicatorTone.accent(view: View): Int =
    MaterialColors.getColor(view, if (colorAttribute != 0) colorAttribute else AppCompatR.attr.colorPrimary)

internal object IndicatorColor {
    fun resolve(view: View, value: String): IndicatorPalette? {
        if (value == IndicatorTone.DEFAULT.name) return null
        val tone = IndicatorTone.entries.firstOrNull { it.name == value }
        val accent = tone?.accent(view) ?: value.toColorInt()
        val surface = MaterialColors.getColor(view, MaterialR.attr.colorSurface)
        if (tone == IndicatorTone.LINEAGE) {
            return IndicatorPalette(
                accent,
                surface,
                MaterialColors.getColor(view, MaterialR.attr.colorSurfaceContainerHigh),
                MaterialColors.getColor(view, MaterialR.attr.colorOnSurface),
                MaterialColors.getColor(view, MaterialR.attr.colorOnPrimary)
            )
        }
        val background = ColorUtils.blendARGB(surface, accent, 0.29f)
        val onBackground = readableOn(background)
        return IndicatorPalette(
            accent,
            background,
            ColorUtils.blendARGB(background, onBackground, 0.23f),
            onBackground,
            readableOn(accent)
        )
    }

    private fun readableOn(background: Int): Int = if (ColorUtils.calculateContrast(Color.WHITE, background) >=
        ColorUtils.calculateContrast(Color.BLACK, background)
    ) {
        Color.WHITE
    } else {
        Color.BLACK
    }
}

internal data class IndicatorPalette(
    val accent: Int,
    val background: Int,
    val track: Int,
    val onBackground: Int,
    val onAccent: Int
)
