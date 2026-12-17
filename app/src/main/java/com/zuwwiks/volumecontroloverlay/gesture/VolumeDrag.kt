package com.zuwwiks.volumecontroloverlay.gesture

internal class VolumeDrag(val stream: Int, private val startVolume: Int, val range: IntRange, density: Float) {
    private val pixelsPerStep = VOLUME_STEP_DP * density
    private var requestedVolume = startVolume

    var volume = startVolume
        private set

    fun progress(deltaY: Float): Float =
        (startVolume + deltaY / pixelsPerStep).coerceIn(range.first.toFloat(), range.last.toFloat())

    fun request(deltaY: Float): Int? {
        val requested = (startVolume + (deltaY / pixelsPerStep).toInt()).coerceIn(range)
        if (requested == requestedVolume) return null
        requestedVolume = requested
        return requested
    }

    fun accept(actual: Int): Boolean {
        if (volume == actual) return false
        volume = actual
        return true
    }

    private companion object {
        const val VOLUME_STEP_DP = 8f
    }
}
