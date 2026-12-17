package com.zuwwiks.volumecontroloverlay.ui.indicator

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.R as AppCompatR
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.google.android.material.R as MaterialR
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.settings.IndicatorAppearance
import com.zuwwiks.volumecontroloverlay.settings.IndicatorTone
import com.zuwwiks.volumecontroloverlay.settings.VolumeIndicatorStyle
import com.zuwwiks.volumecontroloverlay.ui.AudioChannel
import com.zuwwiks.volumecontroloverlay.ui.pixels
import kotlin.math.roundToInt

internal class VolumeIndicator(context: Context, val style: VolumeIndicatorStyle, parent: ViewGroup) {
    val view: View = LayoutInflater.from(context).inflate(style.layout, parent, false)
    private val card = view as MaterialCardView
    private val icon = view.findViewById<ImageView>(R.id.volumeIcon)
    private val level = view.findViewById<TextView>(R.id.volumeText)
    private val progress = view.findViewById<LinearProgressIndicator>(R.id.volumeProgress)
    private val meter = view.findViewById<VolumeMeter>(R.id.volumeMeter)
    private val defaultBackground = card.cardBackgroundColor
    private val defaultIconTint = icon.imageTintList
    private val defaultLabelTint = level?.textColors
    private val defaultFill = progress?.indicatorColor
    private val defaultTrack = progress?.trackColor
    private var appliedColor = IndicatorTone.DEFAULT.name
    private var palette: IndicatorPalette? = null
    private var displayed = 0f
    private var displayedLabel = -1
    private var iconOnFill = false
    private var labelOnFill = false
    private val progressAnimation = SpringAnimation(FloatValueHolder()).apply {
        minimumVisibleChange = 0.25f
        spring = SpringForce().apply {
            dampingRatio = SpringForce.DAMPING_RATIO_NO_BOUNCY
            stiffness = SpringForce.STIFFNESS_HIGH
        }
        addUpdateListener { _, value, _ -> drawProgress(value) }
    }

    init {
        meter?.style = style
        if (style == VolumeIndicatorStyle.LINEAGE) {
            card.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
                card.radius = minOf(context.pixels(17).toFloat(), (right - left) * 0.3f, (bottom - top) * 0.17f)
                updateLineageIcon()
            }
        }
        progress?.let { track ->
            track.max = 10_000
            (track.parent as View).addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
                val length = bottom - top
                if (length > 0 && track.layoutParams.width != length) {
                    track.updateLayoutParams { width = length }
                }
            }
        }
    }

    fun setChannel(channel: AudioChannel) {
        icon.setImageResource(channel.icon)
    }

    fun applyAppearance(appearance: IndicatorAppearance) {
        icon.isVisible = appearance.showIcon
        level?.isVisible = appearance.showPercent
        if (appliedColor == appearance.color) return
        appliedColor = appearance.color
        val selected = IndicatorColor.resolve(view, appearance.color)
        palette = selected
        card.setCardBackgroundColor(selected?.let { ColorStateList.valueOf(it.background) } ?: defaultBackground)
        icon.imageTintList = selected?.let { ColorStateList.valueOf(it.onBackground) } ?: defaultIconTint
        level?.setTextColor(selected?.let { ColorStateList.valueOf(it.onBackground) } ?: defaultLabelTint)
        progress?.apply {
            setIndicatorColor(*(selected?.let { intArrayOf(it.accent) } ?: checkNotNull(defaultFill)))
            trackColor = selected?.track ?: checkNotNull(defaultTrack)
        }
        meter?.setPalette(selected)
        if (style == VolumeIndicatorStyle.LINEAGE) updateLineageIcon(force = true)
    }

    fun render(percent: Int) {
        followFinger(percent.toFloat())
        showValue(percent)
    }

    fun followFinger(percent: Float) {
        if (progressAnimation.isRunning) progressAnimation.cancel()
        drawProgress(percent)
    }

    fun showValue(percent: Int) {
        if (percent == displayedLabel) return
        displayedLabel = percent
        level?.text = view.context.getString(R.string.zone_value_percent, percent)
    }

    fun settle(percent: Float, label: Int) {
        showValue(label)
        if (view.isAttachedToWindow && ValueAnimator.areAnimatorsEnabled() && displayed != percent) {
            if (!progressAnimation.isRunning) progressAnimation.setStartValue(displayed)
            progressAnimation.animateToFinalPosition(percent)
        } else {
            followFinger(percent)
        }
    }

    private fun drawProgress(value: Float) {
        displayed = value.coerceIn(0f, 100f)
        progress?.setProgressCompat((displayed * 100).roundToInt(), false)
        meter?.setProgress(displayed / 100f)
        if (style == VolumeIndicatorStyle.LINEAGE) updateLineageIcon()
    }

    private fun updateLineageIcon(force: Boolean = false) {
        val track = meter ?: return
        if (track.height == 0) return
        val level = track.height * (1f - displayed / 100f)
        val filled = (icon.top + icon.bottom) / 2f > level
        if (filled != iconOnFill || force) {
            iconOnFill = filled
            icon.imageTintList = ColorStateList.valueOf(labelColor(icon, filled))
        }
        this.level?.let { label ->
            val filledLabel = (label.top + label.bottom) / 2f > level
            if (filledLabel != labelOnFill || force) {
                labelOnFill = filledLabel
                label.setTextColor(labelColor(label, filledLabel))
            }
        }
    }

    private fun labelColor(label: View, filled: Boolean): Int =
        palette?.let { if (filled) it.onAccent else it.onBackground }
            ?: MaterialColors.getColor(
                label,
                if (filled) MaterialR.attr.colorOnPrimary else AppCompatR.attr.colorPrimary
            )

    fun stopProgress() {
        progressAnimation.cancel()
    }
}
