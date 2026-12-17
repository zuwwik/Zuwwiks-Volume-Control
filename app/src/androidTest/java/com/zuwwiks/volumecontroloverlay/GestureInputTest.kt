package com.zuwwiks.volumecontroloverlay

import android.content.Intent
import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import android.view.InputDevice
import android.view.MotionEvent
import android.view.WindowManager
import androidx.core.content.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.ui.displayBounds
import com.zuwwiks.volumecontroloverlay.ui.pixels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GestureInputTest {
    @Test
    fun secondPointerCancelsVolumeChange() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue("Overlay permission is required", Settings.canDrawOverlays(context))
        val audio = context.getSystemService(AudioManager::class.java)
        assumeTrue(!audio.isVolumeFixed)
        val stream = AudioManager.STREAM_MUSIC
        val original = audio.getStreamVolume(stream)
        val preferences = EdgeTouchSettings.preferences(context)
        val previousEnabled = preferences.all[EdgeTouchSettings.ENABLED]
        val previousEdges = preferences.all[EdgeTouchSettings.ACTIVE_EDGES]
        try {
            preferences.edit(commit = true) {
                putBoolean(EdgeTouchSettings.ENABLED, true)
                putInt(EdgeTouchSettings.ACTIVE_EDGES, EdgeTouchSettings.BOTH)
            }
            ActivityScenario.launch(MainActivity::class.java).use {
                instrumentation.waitForIdleSync()
                SystemClock.sleep(500)
                val bounds = context.getSystemService(WindowManager::class.java).displayBounds()
                val settings = EdgeTouchSettings.read(preferences)
                val height = context.pixels(settings.heightDp).coerceAtMost(bounds.height())
                val y = (bounds.height() - height) * settings.positionPercent / 100f + height / 2f
                val x = context.pixels(6).toFloat()
                val delta = context.pixels(32).toFloat()
                val end = if (original < audio.getStreamMaxVolume(stream)) y - delta else y + delta

                val single = SystemClock.uptimeMillis()
                send(single, MotionEvent.ACTION_DOWN, listOf(x to y))
                send(single, MotionEvent.ACTION_MOVE, listOf(x to end))
                send(single, MotionEvent.ACTION_UP, listOf(x to end))
                instrumentation.waitForIdleSync()
                assertNotEquals(original, audio.getStreamVolume(stream))

                audio.setStreamVolume(stream, original, 0)
                val multi = SystemClock.uptimeMillis()
                val secondX = x + context.pixels(4)
                send(multi, MotionEvent.ACTION_DOWN, listOf(x to y))
                send(
                    multi,
                    MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                    listOf(x to y, secondX to y)
                )
                send(multi, MotionEvent.ACTION_MOVE, listOf(x to end, secondX to end))
                send(
                    multi,
                    MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                    listOf(x to end, secondX to end)
                )
                send(multi, MotionEvent.ACTION_UP, listOf(x to end))
                instrumentation.waitForIdleSync()
                assertEquals(original, audio.getStreamVolume(stream))
            }
        } finally {
            audio.setStreamVolume(stream, original, 0)
            preferences.edit(commit = true) {
                if (previousEnabled is Boolean) {
                    putBoolean(EdgeTouchSettings.ENABLED, previousEnabled)
                } else {
                    remove(EdgeTouchSettings.ENABLED)
                }
                if (previousEdges is Int) {
                    putInt(EdgeTouchSettings.ACTIVE_EDGES, previousEdges)
                } else {
                    remove(EdgeTouchSettings.ACTIVE_EDGES)
                }
            }
            if (previousEnabled != true) context.stopService(Intent(context, EdgeTouchService::class.java))
        }
    }

    private fun send(down: Long, action: Int, points: List<Pair<Float, Float>>) {
        val properties = Array(points.size) { index ->
            MotionEvent.PointerProperties().apply {
                id = index
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }
        val coordinates = Array(points.size) { index ->
            MotionEvent.PointerCoords().apply {
                x = points[index].first
                y = points[index].second
                pressure = 1f
                size = 1f
            }
        }
        val event = MotionEvent.obtain(
            down, SystemClock.uptimeMillis(), action, points.size, properties, coordinates,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        try {
            assertTrue(InstrumentationRegistry.getInstrumentation().uiAutomation.injectInputEvent(event, true))
        } finally {
            event.recycle()
        }
        SystemClock.sleep(30)
    }
}
