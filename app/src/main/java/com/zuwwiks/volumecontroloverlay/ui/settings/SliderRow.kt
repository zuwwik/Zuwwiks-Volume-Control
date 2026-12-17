package com.zuwwiks.volumecontroloverlay.ui.settings

import android.content.SharedPreferences
import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.google.android.material.slider.Slider
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.ui.edgeTick

internal class SliderRow(
    view: View,
    @StringRes label: Int,
    @StringRes private val unit: Int,
    private val range: IntRange
) {
    private val slider = view.requireViewById<Slider>(R.id.controlSlider)
    private val valueText = view.requireViewById<TextView>(R.id.controlValue)

    init {
        view.requireViewById<TextView>(R.id.controlLabel).setText(label)
        slider.contentDescription = view.context.getString(label)
        slider.setLabelFormatter { format(it.toInt()) }
        slider.isEnabled = range.first < range.last
        if (slider.isEnabled) {
            slider.valueTo = range.last.toFloat()
            slider.valueFrom = range.first.toFloat()
            slider.stepSize = 1f
        }
    }

    fun bind(preferences: SharedPreferences, key: String, value: Int, onChange: () -> Unit = {}) {
        render(value)
        slider.addOnChangeListener { _, progress, fromUser ->
            if (!fromUser) return@addOnChangeListener
            val selected = progress.toInt()
            preferences.edit { putInt(key, selected) }
            valueText.text = format(selected)
            onChange()
            slider.edgeTick()
        }
    }

    fun render(value: Int) {
        val selected = value.coerceIn(range)
        valueText.text = format(selected)
        if (slider.isEnabled && slider.value != selected.toFloat()) slider.value = selected.toFloat()
    }

    private fun format(value: Int): String = slider.context.getString(unit, value)
}
