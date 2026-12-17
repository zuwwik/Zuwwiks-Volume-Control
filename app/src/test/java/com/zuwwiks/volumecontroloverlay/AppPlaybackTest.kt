package com.zuwwiks.volumecontroloverlay

import com.zuwwiks.volumecontroloverlay.audio.AppPlayback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AppPlaybackTest {
    @Test
    fun gainIsTakenFromStartedTracksWhenPresent() {
        val playing = AppPlayback(10_001, false, listOf(12), listOf(11))
        assertEquals(100, playing.volume(mapOf(11 to 0)))
        assertEquals(50, playing.volume(mapOf(11 to 0, 12 to 50)))
        assertEquals(0, playing.volume(mapOf(12 to 0)))
        assertEquals(0, playing.copy(muted = true).volume(emptyMap()))
    }

    @Test
    fun mutedPausedTrackCanStillBeRestored() {
        val paused = AppPlayback(10_001, false, emptyList(), listOf(11))
        assertEquals(0, paused.volume(mapOf(11 to 0)))
        assertNull(paused.volume(mapOf(11 to 50)))
        assertEquals(listOf(paused), AppPlayback.decode(listOf(paused.encode())))
    }

    @Test
    fun rejectsMalformedPlaybackReplies() {
        for (line in listOf("10001", "10001 2 11 -", "10001 0 bad -", "10001 0 - -")) {
            assertThrows(IllegalArgumentException::class.java) { AppPlayback.decode(listOf(line)) }
        }
    }
}
