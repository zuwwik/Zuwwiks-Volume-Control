package com.zuwwiks.volumecontroloverlay

import com.zuwwiks.volumecontroloverlay.gesture.VolumeDrag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeDragTest {
    @Test
    fun gestureSensitivityUsesDpInsteadOfPixels() {
        val normal = VolumeDrag(3, 5, 0..15, 1f)
        val dense = VolumeDrag(3, 5, 0..15, 4f)
        assertEquals(normal.progress(20f), dense.progress(80f), 0.001f)
        assertEquals(7, normal.request(20f))
        assertEquals(7, dense.request(80f))
    }

    @Test
    fun negativeMovementAndVolumeLimits() {
        val drag = VolumeDrag(3, 5, 1..10, 2f)
        assertNull(drag.request(-15f))
        assertEquals(4, drag.request(-16f))
        assertEquals(1, drag.request(-1000f))
        assertEquals(10, drag.request(1000f))
        assertNull(drag.request(2000f))
        assertEquals(1f, drag.progress(-1000f), 0f)
    }

    @Test
    fun appliedVolumeChangesOnlyWhenAudioServiceAcceptsIt() {
        val drag = VolumeDrag(3, 5, 0..15, 1f)
        assertEquals(6, drag.request(8f))
        assertFalse(drag.accept(5))
        assertTrue(drag.accept(6))
        assertEquals(6, drag.volume)
        assertFalse(drag.accept(6))
    }
}
