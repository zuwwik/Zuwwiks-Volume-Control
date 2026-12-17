package com.zuwwiks.volumecontroloverlay.ui.mixer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.FrameLayout
import androidx.annotation.LayoutRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.animation.doOnEnd
import androidx.core.graphics.withClip
import androidx.core.view.doOnPreDraw
import com.zuwwiks.volumecontroloverlay.R
import kotlin.math.roundToInt

internal class MixerSheet(context: Context) : FrameLayout(context) {
    private val panel = FrameLayout(context).apply { isClickable = true }
    private val surface = requireNotNull(AppCompatResources.getDrawable(context, R.drawable.bg_system_mixer))
    private val easing = AnimationUtils.loadInterpolator(context, android.R.interpolator.fast_out_slow_in)
    private var animation: ValueAnimator? = null
    private var visibleHeight: Float? = null
    private var revision = 0

    val page: View? get() = panel.getChildAt(0)

    init {
        addView(panel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    }

    fun inflatePage(@LayoutRes layout: Int): View = LayoutInflater.from(context).inflate(layout, panel, false)

    fun replace(page: View) {
        panel.removeAllViews()
        panel.addView(page)
    }

    fun transition(duration: Long, fade: Boolean, update: () -> Unit) {
        val startHeight = visibleHeight ?: panel.height.toFloat()
        val startAlpha = if (fade) 0.48f else panel.alpha
        val request = ++revision
        animation?.cancel()
        animation = null
        update()
        if (request != revision) return
        if (!isLaidOut || duration == 0L || !ValueAnimator.areAnimatorsEnabled()) {
            settle()
            return
        }
        visibleHeight = startHeight
        panel.alpha = startAlpha
        doOnPreDraw {
            if (request != revision) return@doOnPreDraw
            val target = panel.height.toFloat()
            animation = ValueAnimator.ofFloat(0f, 1f).apply {
                this.duration = duration
                interpolator = easing
                addUpdateListener {
                    val fraction = it.animatedValue as Float
                    visibleHeight = startHeight + (target - startHeight) * fraction
                    panel.alpha = startAlpha + (1f - startAlpha) * fraction
                    invalidate()
                }
                doOnEnd { if (request == revision) settle() }
                start()
            }
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        val top = panel.bottom - (visibleHeight ?: panel.height.toFloat()).roundToInt()
        surface.setBounds(panel.left, top, panel.right, panel.bottom)
        surface.draw(canvas)
        canvas.withClip(panel.left, top, panel.right, panel.bottom) {
            super.dispatchDraw(this)
        }
    }

    override fun onDetachedFromWindow() {
        revision++
        animation?.cancel()
        settle()
        super.onDetachedFromWindow()
    }

    private fun settle() {
        animation = null
        visibleHeight = null
        panel.alpha = 1f
        invalidate()
    }
}
