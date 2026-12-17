package com.zuwwiks.volumecontroloverlay

import android.media.AudioManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zuwwiks.volumecontroloverlay.audio.AudioStreamDetector
import com.zuwwiks.volumecontroloverlay.audio.RootAudioClient
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RingerModeTest {
    @Test
    fun pendingModeIsSharedAcrossMixerInstances() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as VolumeApplication
        val audio = AudioStreamDetector(app)
        val ringer = app.ringerMode
        assumeTrue("The test keeps the original silent mode", audio.ringerMode == AudioManager.RINGER_MODE_SILENT)
        assumeTrue(ringer.usesRoot && audio.dndOff)

        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val completed = CountDownLatch(1)
        val rootSupported = AtomicBoolean()
        val applied = AtomicBoolean()
        val secondApplied = AtomicBoolean()
        val firstChanges = mutableListOf<Int?>()
        val reopenedChanges = mutableListOf<Int?>()
        val firstMixer: () -> Unit = { firstChanges.add(ringer.pending) }
        val reopenedMixer: () -> Unit = { reopenedChanges.add(ringer.pending) }
        try {
            RootAudioClient.run(app, listOf("probe", "silent"), { lines ->
                rootSupported.set(lines.singleOrNull() == "ok")
                started.countDown()
                check(release.await(10, TimeUnit.SECONDS))
                lines
            }) {
                started.countDown()
            }
            assertTrue(started.await(15, TimeUnit.SECONDS))
            assumeTrue("Root silent mode is required", rootSupported.get())
            instrumentation.runOnMainSync {
                ringer.addListener(firstMixer)
                ringer.change(AudioManager.RINGER_MODE_SILENT) {
                    applied.set(it)
                    completed.countDown()
                }
                assertEquals(AudioManager.RINGER_MODE_SILENT, ringer.pending)
                ringer.removeListener(firstMixer)
                ringer.addListener(reopenedMixer)
                app.ringerMode.change(AudioManager.RINGER_MODE_NORMAL) { secondApplied.set(true) }
                assertEquals(AudioManager.RINGER_MODE_SILENT, app.ringerMode.pending)
            }
            release.countDown()
            assertTrue(completed.await(15, TimeUnit.SECONDS))
            assertTrue(applied.get())
            assertFalse(secondApplied.get())
            instrumentation.runOnMainSync {
                assertNull(ringer.pending)
                assertEquals(listOf(AudioManager.RINGER_MODE_SILENT), firstChanges)
                assertEquals(listOf<Int?>(null), reopenedChanges)
            }
            assertEquals(AudioManager.RINGER_MODE_SILENT, audio.ringerMode)
        } finally {
            release.countDown()
            instrumentation.runOnMainSync {
                ringer.removeListener(firstMixer)
                ringer.removeListener(reopenedMixer)
            }
        }
    }
}
