package com.zuwwiks.volumecontroloverlay

import android.provider.Settings
import android.view.View
import android.view.WindowManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zuwwiks.volumecontroloverlay.ui.addOverlay
import com.zuwwiks.volumecontroloverlay.ui.overlayLayoutParams
import com.zuwwiks.volumecontroloverlay.ui.removeOverlay
import com.zuwwiks.volumecontroloverlay.ui.updateOverlay
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OverlayWindowTest {
    @Test
    fun removalIsSafeAndUpdatesStopAfterDetachment() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assumeTrue("Overlay permission is required", Settings.canDrawOverlays(context))
        val manager = context.getSystemService(WindowManager::class.java)
        val view = View(context)
        val params = overlayLayoutParams(
            1,
            1,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        )
        instrumentation.runOnMainSync {
            assertTrue(manager.addOverlay(view, params))
        }
        try {
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                assertTrue(manager.updateOverlay(view, params))
                manager.removeOverlay(view)
            }
            instrumentation.waitForIdleSync()
            instrumentation.runOnMainSync {
                manager.removeOverlay(view)
                assertFalse(manager.updateOverlay(view, params))
            }
        } finally {
            instrumentation.runOnMainSync { manager.removeOverlay(view) }
        }
    }
}
