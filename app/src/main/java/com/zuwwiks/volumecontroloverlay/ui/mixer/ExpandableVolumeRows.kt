package com.zuwwiks.volumecontroloverlay.ui.mixer

import android.animation.ValueAnimator
import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import androidx.core.view.children
import kotlin.math.roundToInt

internal class ExpandableVolumeRows(context: Context, attrs: AttributeSet) : LinearLayout(context, attrs) {
    private val easing = PathInterpolator(0.4f, 0f, 0.2f, 1f)
    private var fraction = 0f
    private var animation: ValueAnimator? = null
    var isExpanded = false
        private set

    init {
        orientation = VERTICAL
        gravity = Gravity.BOTTOM
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    fun setExpanded(show: Boolean, duration: Long) {
        isExpanded = show
        animation?.cancel()
        val target = if (show) 1f else 0f
        if (duration == 0L || !ValueAnimator.areAnimatorsEnabled()) {
            render(target)
            return
        }
        animation = ValueAnimator.ofFloat(fraction, target).apply {
            this.duration = duration
            interpolator = easing
            addUpdateListener { render(it.animatedValue as Float) }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        setMeasuredDimension(measuredWidth, resolveSize((measuredHeight * fraction).roundToInt(), heightMeasureSpec))
    }

    override fun onDetachedFromWindow() {
        animation?.cancel()
        animation = null
        render(if (isExpanded) 1f else 0f)
        super.onDetachedFromWindow()
    }

    private fun render(value: Float) {
        fraction = value
        importantForAccessibility = if (value == 1f) {
            IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else {
            IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        children.forEachIndexed { index, child ->
            val delay = (childCount - index).coerceAtMost(5) * 0.02f
            val progress = ((value - delay) / (1f - delay)).coerceIn(0f, 1f)
            child.alpha = progress
            child.scaleX = 0.9f + 0.1f * progress
            child.scaleY = child.scaleX
        }
        requestLayout()
    }
}
