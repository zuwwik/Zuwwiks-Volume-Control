package com.zuwwiks.volumecontroloverlay.ui.indicator

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.google.android.material.color.MaterialColors
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.settings.VolumeIndicatorStyle
import com.zuwwiks.volumecontroloverlay.ui.pixels

internal class VolumeMeter(context: Context, attrs: AttributeSet) : View(context, attrs) {
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(this@VolumeMeter, com.google.android.material.R.attr.colorOutlineVariant)
    }
    private val active = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(this@VolumeMeter, androidx.appcompat.R.attr.colorPrimary)
    }
    private val systemTrack = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MaterialColors.getColor(this@VolumeMeter, com.google.android.material.R.attr.colorSurfaceContainerHigh)
    }
    private val defaultTrackColor = track.color
    private val defaultSystemTrackColor = systemTrack.color
    private val defaultFillColor = active.color
    private val segment = RectF()
    private val segmentPath = Path()
    private val corners = FloatArray(8)
    var style = VolumeIndicatorStyle.DOT
    private var progress = 0f

    fun setPalette(palette: IndicatorPalette?) {
        track.color = palette?.track ?: defaultTrackColor
        systemTrack.color = palette?.track ?: defaultSystemTrackColor
        active.color = palette?.accent ?: defaultFillColor
        invalidate()
    }

    fun setProgress(value: Float) {
        if (progress == value) return
        progress = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val center = width / 2f
        when (style) {
            VolumeIndicatorStyle.LINEAGE -> drawSystemSlider(canvas, center)
            VolumeIndicatorStyle.SEGMENTS -> drawSegments(canvas, center)
            else -> drawDot(canvas, center)
        }
    }

    private fun drawSegments(canvas: Canvas, center: Float) {
        val gap = context.pixels(2).toFloat()
        val segmentHeight = (height - (SEGMENT_COUNT - 1) * gap) / SEGMENT_COUNT
        if (segmentHeight <= 0) return
        val halfWidth = context.pixels(7).toFloat()
        val radius = minOf(gap, segmentHeight / 2)
        val left = center - halfWidth
        val right = center + halfWidth
        for (index in 0 until SEGMENT_COUNT) {
            val bottom = height - index * (segmentHeight + gap)
            canvas.drawRoundRect(left, bottom - segmentHeight, right, bottom, radius, radius, track)
            val fill = (progress * SEGMENT_COUNT - index).coerceIn(0f, 1f)
            if (fill > 0) {
                canvas.drawRoundRect(left, bottom - segmentHeight * fill, right, bottom, radius, radius, active)
            }
        }
    }

    private fun drawDot(canvas: Canvas, center: Float) {
        val radius = context.pixels(5).toFloat()
        val halfWidth = context.pixels(1).toFloat()
        val bottom = height - radius
        if (bottom <= radius) return
        val level = bottom - (bottom - radius) * progress
        canvas.drawRoundRect(center - halfWidth, radius, center + halfWidth, bottom, halfWidth, halfWidth, track)
        canvas.drawRoundRect(center - halfWidth, level, center + halfWidth, bottom, halfWidth, halfWidth, active)
        canvas.drawCircle(center, level, radius, active)
    }

    private fun drawSystemSlider(canvas: Canvas, center: Float) {
        val halfWidth = minOf(context.pixels(21).toFloat(), width / 2f - context.pixels(4))
        if (halfWidth <= 0f) return
        val thumb = context.pixels(2).toFloat()
        val gap = context.pixels(5).toFloat()
        val level = thumb + (height - 2 * thumb) * (1f - progress)
        val endRadius = minOf(context.pixels(9).toFloat(), halfWidth * 0.45f)
        val joinRadius = context.pixels(2).toFloat()
        segment.set(center - halfWidth, 0f, center + halfWidth, level - gap)
        drawSegment(canvas, endRadius, joinRadius, systemTrack)
        segment.top = level + gap
        segment.bottom = height.toFloat()
        drawSegment(canvas, joinRadius, endRadius, active)
        val thumbHalfWidth = minOf(halfWidth + context.pixels(4), width / 2f)
        canvas.drawRoundRect(
            center - thumbHalfWidth,
            level - thumb,
            center + thumbHalfWidth,
            level + thumb,
            thumb,
            thumb,
            active
        )
    }

    private fun drawSegment(canvas: Canvas, topRadius: Float, bottomRadius: Float, paint: Paint) {
        if (segment.height() <= 0f) return
        corners.fill(topRadius, 0, 4)
        corners.fill(bottomRadius, 4, 8)
        segmentPath.rewind()
        segmentPath.addRoundRect(segment, corners, Path.Direction.CW)
        canvas.drawPath(segmentPath, paint)
    }

    private companion object {
        const val SEGMENT_COUNT = 7
    }
}
