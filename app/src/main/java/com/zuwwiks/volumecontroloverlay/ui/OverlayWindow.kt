package com.zuwwiks.volumecontroloverlay.ui

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.input.InputManager
import android.os.Build
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.roundToInt

internal fun physicalEdgeGravity(onLeft: Boolean): Int =
    Gravity.getAbsoluteGravity(if (onLeft) Gravity.START else Gravity.END, View.LAYOUT_DIRECTION_LTR)

internal fun Context.indicatorOpacity(requested: Float, trusted: Boolean): Float =
    if (!trusted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        requested.coerceAtMost(getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch)
    } else {
        requested
    }

internal fun overlayLayoutParams(width: Int, height: Int, flags: Int, type: Int) = WindowManager.LayoutParams(
    width,
    height,
    type,
    flags,
    PixelFormat.TRANSLUCENT
).apply {
    layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    } else {
        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
}

internal fun WindowManager.addOverlay(view: View, params: WindowManager.LayoutParams): Boolean {
    try {
        addView(view, params)
        return true
    } catch (error: WindowManager.BadTokenException) {
        Log.w("VolumeOverlay", "Could not attach overlay", error)
    } catch (error: WindowManager.InvalidDisplayException) {
        Log.w("VolumeOverlay", "Overlay display is unavailable", error)
    } catch (error: SecurityException) {
        Log.w("VolumeOverlay", "Overlay permission was denied", error)
    }
    return false
}

internal fun WindowManager.removeOverlay(view: View) {
    if (view.parent == null) return
    try {
        removeView(view)
    } catch (error: IllegalArgumentException) {
        Log.w("VolumeOverlay", "Overlay was already removed", error)
    }
}

internal fun WindowManager.updateOverlay(view: View, params: WindowManager.LayoutParams): Boolean {
    if (view.parent == null) return false
    return try {
        updateViewLayout(view, params)
        true
    } catch (error: IllegalArgumentException) {
        Log.w("VolumeOverlay", "Overlay is no longer registered", error)
        false
    }
}

@Suppress("DEPRECATION")
internal fun WindowManager.displayBounds(): Rect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
    maximumWindowMetrics.bounds
} else {
    val metrics = DisplayMetrics()
    defaultDisplay.getRealMetrics(metrics)
    Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
}

internal fun Context.pixels(dp: Int): Int = (dp * resources.displayMetrics.density).roundToInt()
