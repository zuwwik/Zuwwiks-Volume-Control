package com.zuwwiks.volumecontroloverlay.ui.indicator

import android.animation.ValueAnimator
import android.content.Context
import android.view.Gravity
import android.view.WindowManager
import android.view.animation.AnimationUtils
import android.widget.FrameLayout
import androidx.dynamicanimation.animation.FloatValueHolder
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.overlayTheme
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.settings.IndicatorAppearance
import com.zuwwiks.volumecontroloverlay.settings.MotionEventDuration
import com.zuwwiks.volumecontroloverlay.settings.MotionPreset
import com.zuwwiks.volumecontroloverlay.ui.AudioChannel
import com.zuwwiks.volumecontroloverlay.ui.addOverlay
import com.zuwwiks.volumecontroloverlay.ui.displayBounds
import com.zuwwiks.volumecontroloverlay.ui.indicatorOpacity
import com.zuwwiks.volumecontroloverlay.ui.overlayLayoutParams
import com.zuwwiks.volumecontroloverlay.ui.physicalEdgeGravity
import com.zuwwiks.volumecontroloverlay.ui.pixels
import com.zuwwiks.volumecontroloverlay.ui.removeOverlay

internal class VolumeOverlayWindow(
    private val context: Context,
    private val windowManager: WindowManager,
    private val windowType: Int
) {
    private companion object {
        const val HOLD_MS = 560L
    }

    private val dismiss = Runnable(::animateOut)
    private val container = FrameLayout(context)
    private val enterEasing = AnimationUtils.loadInterpolator(context, android.R.interpolator.linear_out_slow_in)
    private val exitEasing = AnimationUtils.loadInterpolator(context, android.R.interpolator.fast_out_linear_in)
    private var currentAppearance: IndicatorAppearance? = null
    private var indicator: VolumeIndicator? = null
    private var onLeft = false
    private var slideOffset = 0f
    private var attached = false
    private var spring: SpringAnimation? = null

    fun show(
        appearance: IndicatorAppearance,
        onLeft: Boolean,
        zoneCenter: Float,
        stream: Int,
        volume: Int,
        maxVolume: Int
    ) {
        if (this.onLeft != onLeft || currentAppearance != appearance) hide()
        this.onLeft = onLeft
        val current = indicator?.takeIf { currentAppearance?.style == appearance.style } ?: run {
            container.removeAllViews()
            VolumeIndicator(context.overlayTheme(), appearance.style, container).also {
                container.addView(it.view)
                indicator = it
            }
        }
        currentAppearance = appearance
        container.removeCallbacks(dismiss)
        val channel = AudioChannel.entries.firstOrNull { it.stream == stream } ?: AudioChannel.MEDIA
        current.applyAppearance(appearance)
        current.setChannel(channel)
        current.render(volumePercent(volume, maxVolume))
        if (!attached) {
            attach(current, appearance, zoneCenter)
        }
        if (attached) {
            animateVisibility(visible = true)
        }
    }

    private fun attach(current: VolumeIndicator, appearance: IndicatorAppearance, zoneCenter: Float) {
        val bounds = windowManager.displayBounds()
        val width = context.pixels(appearance.width).coerceAtMost(bounds.width())
        val height = context.pixels(appearance.height).coerceAtMost(bounds.height())
        val inset = context.pixels(appearance.gap).coerceAtMost(bounds.width() - width)
        val windowWidth = width + inset

        val indicatorGravity = physicalEdgeGravity(!onLeft)
        current.view.layoutParams = FrameLayout.LayoutParams(width, height, indicatorGravity)
        slideOffset = if (onLeft) -windowWidth.toFloat() else windowWidth.toFloat()
        current.view.alpha = 0.65f
        current.view.translationX = slideOffset
        val params = overlayLayoutParams(
            windowWidth,
            height,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            windowType
        ).apply {
            alpha = context.indicatorOpacity(
                appearance.alpha,
                trusted = windowType == WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            )
            gravity = Gravity.TOP or physicalEdgeGravity(onLeft)
            y = (zoneCenter + context.pixels(appearance.offset) - height / 2f)
                .toInt().coerceIn(0, bounds.height() - height)
        }
        attached = windowManager.addOverlay(container, params)
    }

    fun updateProgress(volume: Float, maxVolume: Int) {
        indicator?.followFinger(if (maxVolume > 0) volume * 100f / maxVolume else 0f)
    }

    fun showValue(volume: Int, maxVolume: Int) {
        indicator?.showValue(volumePercent(volume, maxVolume))
    }

    fun finishSwipe(volume: Int, maxVolume: Int) {
        if (!attached) return
        val percent = if (maxVolume > 0) volume * 100f / maxVolume else 0f
        indicator?.settle(percent, volumePercent(volume, maxVolume))
        container.postDelayed(dismiss, HOLD_MS)
    }

    private fun animateOut() = animateVisibility(visible = false)

    private fun animateVisibility(visible: Boolean) {
        val content = indicator?.view ?: return
        cancelAnimation()
        val preset = MotionPreset.read(EdgeTouchSettings.preferences(context))
        if (preset == MotionPreset.SYSTEM && ValueAnimator.areAnimatorsEnabled()) {
            val current = (1f - content.translationX / slideOffset).coerceIn(0f, 1f)
            spring = SpringAnimation(FloatValueHolder(current)).apply {
                setMinimumVisibleChange(0.01f)
                spring = SpringForce().setStiffness(700f).setDampingRatio(0.9f)
                addUpdateListener { _, fraction, _ ->
                    content.alpha = if (fraction > 0f) 1f else 0f
                    content.translationX = slideOffset * (1f - fraction)
                }
                addEndListener { _, cancelled, _, _ ->
                    if (!cancelled && !visible) hide()
                }
                animateToFinalPosition(if (visible) 1f else 0f)
            }
        } else {
            val event = if (visible) MotionEventDuration.INDICATOR_IN else MotionEventDuration.INDICATOR_OUT
            content.animate()
                .alpha(if (visible) 1f else 0f)
                .translationX(if (visible) 0f else slideOffset)
                .setInterpolator(if (visible) enterEasing else exitEasing)
                .setDuration(event.duration(context))
                .withEndAction { if (!visible) hide() }
                .start()
        }
    }

    private fun cancelAnimation() {
        spring?.cancel()
        spring = null
        indicator?.view?.animate()?.cancel()
    }

    fun hide() {
        if (!attached) return
        container.removeCallbacks(dismiss)
        cancelAnimation()
        indicator?.stopProgress()
        windowManager.removeOverlay(container)
        attached = false
    }
}

internal fun volumePercent(volume: Int, maxVolume: Int): Int = if (maxVolume > 0) volume * 100 / maxVolume else 0
