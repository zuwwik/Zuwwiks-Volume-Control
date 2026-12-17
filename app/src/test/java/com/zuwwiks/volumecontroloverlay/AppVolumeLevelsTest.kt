package com.zuwwiks.volumecontroloverlay

import com.zuwwiks.volumecontroloverlay.audio.AppPlayback
import com.zuwwiks.volumecontroloverlay.audio.AppVolumeLevels
import org.junit.Assert.assertEquals
import org.junit.Test

class AppVolumeLevelsTest {
    @Test
    fun reusedPlayerIdDoesNotInheritGainFromAnotherUid() {
        val levels = AppVolumeLevels()
        val first = AppPlayback(10001, false, listOf(12), emptyList())
        val second = first.copy(uid = 10002)
        levels.record(first.uid, first.startedIds, 0)
        assertEquals(0, levels.volume(first))
        levels.reconcile(listOf(second))
        assertEquals(100, levels.volume(second))
    }

    @Test
    fun releasedPlayerGainIsDiscarded() {
        val levels = AppVolumeLevels()
        val first = AppPlayback(10001, false, listOf(12), emptyList())
        levels.record(first.uid, first.startedIds, 50)
        levels.reconcile(listOf(first.copy(startedIds = listOf(13))))
        assertEquals(100, levels.volume(first))
    }
}
