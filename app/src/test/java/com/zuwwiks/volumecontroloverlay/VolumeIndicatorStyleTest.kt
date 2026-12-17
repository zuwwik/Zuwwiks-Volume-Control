package com.zuwwiks.volumecontroloverlay

import com.zuwwiks.volumecontroloverlay.settings.VolumeIndicatorStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeIndicatorStyleTest {
    @Test
    fun legacyStylesStillResolve() {
        assertEquals(VolumeIndicatorStyle.PILL, VolumeIndicatorStyle.fromPreference("CAPSULE"))
        assertEquals(VolumeIndicatorStyle.PILL, VolumeIndicatorStyle.fromPreference("DIGITS"))
        assertEquals(VolumeIndicatorStyle.BAR, VolumeIndicatorStyle.fromPreference("RING"))
        assertTrue(VolumeIndicatorStyle.isKnownPreference("RING"))
    }

    @Test
    fun unknownStyleFallsBackAndIsInvalidForImport() {
        val unknown = "UNKNOWN"
        assertEquals(VolumeIndicatorStyle.BAR, VolumeIndicatorStyle.fromPreference(unknown))
        assertFalse(VolumeIndicatorStyle.isKnownPreference(unknown))
    }
}
