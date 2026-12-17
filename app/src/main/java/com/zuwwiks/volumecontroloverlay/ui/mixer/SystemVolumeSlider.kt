package com.zuwwiks.volumecontroloverlay.ui.mixer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import androidx.appcompat.R as AppCompatR
import androidx.appcompat.widget.AppCompatSeekBar
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import com.zuwwiks.volumecontroloverlay.ui.pixels

internal class SystemVolumeSlider(context: Context, attrs: AttributeSet) : AppCompatSeekBar(context, attrs) {
    private val active = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(this@SystemVolumeSlider, AppCompatR.attr.colorPrimary)
    }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(this@SystemVolumeSlider, MaterialR.attr.colorSurfaceContainerHigh)
    }
    private val path = Path()
    private val rectangle = RectF()
    private val outerRadius = context.pixels(12).toFloat()
    private val innerRadius = context.pixels(2).toFloat()
    private val leftCap =
        floatArrayOf(
            outerRadius,
            outerRadius,
            innerRadius,
            innerRadius,
            innerRadius,
            innerRadius,
            outerRadius,
            outerRadius
        )
    private val rightCap =
        floatArrayOf(
            innerRadius,
            innerRadius,
            outerRadius,
            outerRadius,
            outerRadius,
            outerRadius,
            innerRadius,
            innerRadius
        )
    private val edges = context.pixels(2)
    private val gap = context.pixels(6).toFloat()
    private val trackHalfHeight = context.pixels(20).toFloat()
    private val thumbHalfHeight = context.pixels(25).toFloat()

    init {
        progressDrawable = null
        thumb = null
        background = null
        splitTrack = false
        setPadding(edges, 0, edges, 0)
    }

    override fun onDraw(canvas: Canvas) {
        val left = paddingLeft.toFloat()
        val right = (width - paddingRight).toFloat()
        val center = height / 2f
        val ratio = if (max > min) (progress - min).toFloat() / (max - min) else 0f
        val handle = left + (right - left) * if (layoutDirection == LAYOUT_DIRECTION_RTL) 1f - ratio else ratio

        active.alpha = if (isEnabled) 255 else 112
        track.alpha = if (isEnabled) 255 else 154
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val leftEnd = (handle - gap).coerceAtLeast(left)
        val rightStart = (handle + gap).coerceAtMost(right)
        drawTrack(canvas, left, leftEnd, center, leftCap, if (rtl) track else active)
        drawTrack(canvas, rightStart, right, center, rightCap, if (rtl) active else track)

        val thumbHeight = minOf(thumbHalfHeight, center)
        val thumbWidth = if (isPressed || (isFocused && !isInTouchMode)) edges * 2 else edges
        canvas.drawRoundRect(
            (handle - thumbWidth).coerceAtLeast(0f),
            center - thumbHeight,
            (handle + thumbWidth).coerceAtMost(width.toFloat()),
            center + thumbHeight,
            edges.toFloat(),
            edges.toFloat(),
            active
        )
    }

    override fun drawableStateChanged() {
        super.drawableStateChanged()
        invalidate()
    }

    private fun drawTrack(canvas: Canvas, start: Float, end: Float, center: Float, radii: FloatArray, paint: Paint) {
        if (start >= end) return
        val halfHeight = minOf(trackHalfHeight, center)
        rectangle.set(start, center - halfHeight, end, center + halfHeight)
        path.rewind()
        path.addRoundRect(rectangle, radii, Path.Direction.CW)
        canvas.drawPath(path, paint)
    }
}
