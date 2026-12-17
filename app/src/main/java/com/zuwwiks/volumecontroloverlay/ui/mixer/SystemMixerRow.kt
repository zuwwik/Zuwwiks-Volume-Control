package com.zuwwiks.volumecontroloverlay.ui.mixer

import android.content.res.ColorStateList
import android.view.View
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.color.MaterialColors
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.ui.edgeTick

internal class SystemMixerRow(
    val view: View,
    private val title: CharSequence,
    private val range: IntRange,
    private val iconResource: Int
) {
    private val slider = view.findViewById<SystemVolumeSlider>(R.id.controlSlider)
    private val icon = view.findViewById<ImageView>(R.id.controlIcon)
    private val valueText = view.findViewById<TextView>(R.id.controlValue)
    private var muted = false
    private var formatValue: ((Int) -> String)? = null
    private val primary = ColorStateList.valueOf(
        MaterialColors.getColor(icon, androidx.appcompat.R.attr.colorPrimary)
    )
    private val onPrimary = ColorStateList.valueOf(
        MaterialColors.getColor(icon, com.google.android.material.R.attr.colorOnPrimary)
    )

    init {
        view.findViewById<TextView>(R.id.controlLabel).text = title
        slider.contentDescription = title
        slider.max = range.last
        slider.min = range.first
        icon.setImageResource(iconResource)
    }

    fun render(value: Int) {
        val actual = value.coerceIn(range)
        slider.progress = actual
        updateValue(actual)
    }

    fun showValue(format: (Int) -> String) {
        formatValue = format
        valueText.isVisible = true
        updateValue(slider.progress)
    }

    fun setEnabled(enabled: Boolean) {
        slider.isEnabled = enabled && range.first < range.last
        icon.isEnabled = enabled
        icon.alpha = if (enabled) 1f else 0.4f
    }

    fun onMute(callback: () -> Unit) {
        icon.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        icon.isFocusable = true
        icon.setOnClickListener {
            it.edgeTick()
            callback()
        }
        updateMuteDescription()
    }

    fun setMuted(value: Boolean) {
        if (muted == value) return
        muted = value
        icon.setImageResource(if (muted) R.drawable.ic_volume_muted else iconResource)
        updateMuteDescription()
    }

    private fun updateMuteDescription() {
        if (icon.isClickable) {
            icon.contentDescription =
                icon.context.getString(if (muted) R.string.mixer_unmute else R.string.mixer_mute, title)
        }
    }

    fun onUserChange(callback: (Int) -> Boolean) {
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                updateValue(progress)
                if (callback(progress)) slider.edgeTick()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
        })
    }

    private fun updateValue(value: Int) {
        val fraction = if (range.first <
            range.last
        ) {
            (value - range.first).toFloat() / (range.last - range.first)
        } else {
            0f
        }
        icon.imageTintList = if (fraction >= 0.96f) onPrimary else primary
        formatValue?.let { valueText.text = it(value) }
        slider.invalidate()
    }
}
