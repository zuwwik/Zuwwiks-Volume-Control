package com.zuwwiks.volumecontroloverlay.gesture

import android.content.Context
import android.content.SharedPreferences
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.zuwwiks.volumecontroloverlay.audio.AudioStreamDetector
import com.zuwwiks.volumecontroloverlay.settings.IndicatorAppearance
import com.zuwwiks.volumecontroloverlay.settings.IndicatorPlacement
import com.zuwwiks.volumecontroloverlay.ui.edgeTick
import com.zuwwiks.volumecontroloverlay.ui.indicator.VolumeOverlayWindow
import com.zuwwiks.volumecontroloverlay.ui.pixels
import kotlin.math.abs

internal class EdgeGestureHandler(
    private val context: Context,
    private val preferences: SharedPreferences,
    private val audio: AudioStreamDetector,
    private val onDoubleTap: () -> Unit
) {
    private class Gesture(val edge: View, val pointerId: Int, val startY: Float, val slop: Int) {
        var drag: VolumeDrag? = null
    }

    private data class Tap(val edge: View, val y: Float, val time: Long)

    private val touchingEdges = mutableSetOf<View>()
    private var gesture: Gesture? = null
    private var previousTap: Tap? = null

    fun handle(
        edge: View,
        event: MotionEvent,
        onLeft: Boolean,
        zoneCenter: Float,
        overlay: VolumeOverlayWindow
    ): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            val firstTouch = touchingEdges.isEmpty()
            touchingEdges.add(edge)
            if (!firstTouch) {
                resetGesture(overlay)
            } else {
                gesture =
                    Gesture(edge, event.getPointerId(0), event.rawY, ViewConfiguration.get(context).scaledTouchSlop)
            }
            return true
        }

        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            touchingEdges.remove(edge)
        }
        val current = gesture ?: return true
        if (event.actionMasked == MotionEvent.ACTION_CANCEL ||
            current.edge !== edge ||
            event.pointerCount != 1 ||
            event.getPointerId(0) != current.pointerId
        ) {
            resetGesture(overlay)
            return true
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> move(current, event.rawY, onLeft, zoneCenter, overlay)
            MotionEvent.ACTION_UP -> {
                gesture = null
                val drag = current.drag
                if (drag != null) {
                    move(current, event.rawY, onLeft, zoneCenter, overlay)
                    overlay.finishSwipe(audio.getVolume(drag.stream), drag.range.last)
                } else if (abs(current.startY - event.rawY) <= current.slop) {
                    edge.performClick()
                    tap(edge, event, overlay)
                } else {
                    previousTap = null
                }
            }
        }
        return true
    }

    private fun move(current: Gesture, y: Float, onLeft: Boolean, zoneCenter: Float, overlay: VolumeOverlayWindow) {
        val deltaY = current.startY - y
        val drag = current.drag ?: run {
            if (abs(deltaY) <= current.slop) return
            previousTap = null
            val stream = audio.activeStream()
            val density = context.resources.displayMetrics.density
            VolumeDrag(stream, audio.getVolume(stream), audio.volumeRange(stream), density).also {
                current.drag = it
                val appearance = IndicatorAppearance.read(preferences)
                val indicatorOnLeft = if (appearance.placement == IndicatorPlacement.ACTIVE_EDGE) onLeft else !onLeft
                overlay.show(appearance, indicatorOnLeft, zoneCenter, stream, it.volume, it.range.last)
            }
        }
        overlay.updateProgress(drag.progress(deltaY), drag.range.last)
        val requested = drag.request(deltaY) ?: return
        val actual = audio.setVolume(drag.stream, requested)
        if (drag.accept(actual)) {
            overlay.showValue(actual, drag.range.last)
            current.edge.edgeTick()
        }
    }

    private fun tap(edge: View, event: MotionEvent, overlay: VolumeOverlayWindow) {
        val previous = previousTap
        val tap = Tap(edge, event.rawY, event.eventTime)
        val doubleTap = previous != null &&
            previous.edge === edge &&
            tap.time - previous.time < ViewConfiguration.getDoubleTapTimeout() &&
            abs(tap.y - previous.y) < context.pixels(DOUBLE_TAP_SLOP_DP)
        previousTap = if (doubleTap) null else tap
        if (doubleTap) {
            edge.edgeTick()
            overlay.hide()
            onDoubleTap()
        }
    }

    fun cancel(overlay: VolumeOverlayWindow) {
        touchingEdges.clear()
        resetGesture(overlay)
    }

    private fun resetGesture(overlay: VolumeOverlayWindow) {
        gesture = null
        previousTap = null
        overlay.hide()
    }

    private companion object {
        const val DOUBLE_TAP_SLOP_DP = 50
    }
}
