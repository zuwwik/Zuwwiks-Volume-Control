package com.zuwwiks.volumecontroloverlay

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.ParcelFileDescriptor.AutoCloseInputStream
import android.os.ParcelFileDescriptor.AutoCloseOutputStream
import android.os.Process
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.zuwwiks.volumecontroloverlay.audio.AppPlayback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 31)
class AppVolumeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val uid = Process.myUid()

    @Test
    fun zeroGainKeepsThePlayingTrackControllable() {
        assumeTrue("ADB shell root is required", root("id -u") == listOf("0"))
        val playing = track()
        val idle = track()
        try {
            playing.play()
            val player = awaitPlayers().startedIds.single()
            for (gain in listOf(100, 0, 100, 50, 0, 50)) {
                assertEquals(listOf(player.toString()), audio("player-volume $uid $gain"))
                assertEquals(gain, awaitPlayers { gain == 0 || !it.muted }.volume(mapOf(player to gain)))
            }
            playing.stop()
            assertFalse(audio("players").any { it.startsWith("$uid ") })
        } finally {
            playing.release()
            idle.release()
        }
    }

    @Test
    fun pausedMutedTrackDoesNotHideTheGainOfNewPlayback() {
        assumeTrue("ADB shell root is required", root("id -u") == listOf("0"))
        val first = track()
        val next = track()
        try {
            first.play()
            val firstId = awaitPlayers().startedIds.single()
            assertEquals(listOf(firstId.toString()), audio("player-volume $uid 0"))
            first.pause()
            assertEquals(0, awaitPlayers { firstId in it.pausedIds }.volume(mapOf(firstId to 0)))

            next.play()
            val both = awaitPlayers { it.startedIds.isNotEmpty() && firstId in it.pausedIds }
            assertEquals(100, both.volume(mapOf(firstId to 0)))
            val applied = audio("player-volume $uid 50").map(String::toInt).toSet()
            assertEquals(setOf(firstId, both.startedIds.single()), applied)
            val restored = awaitPlayers { it.startedIds.isNotEmpty() && !it.muted }
            assertEquals(50, restored.volume(applied.associateWith { 50 }))
        } finally {
            first.release()
            next.release()
        }
    }

    private fun awaitPlayers(predicate: (AppPlayback) -> Boolean = { it.startedIds.isNotEmpty() }): AppPlayback {
        val deadline = SystemClock.uptimeMillis() + 3_000
        do {
            val app = AppPlayback.decode(audio("players")).singleOrNull { it.uid == uid }
            if (app != null && predicate(app)) return app
            SystemClock.sleep(50)
        } while (SystemClock.uptimeMillis() < deadline)
        error("The test track did not appear in App Volumes")
    }

    private fun track(): AudioTrack {
        val samples = ShortArray(4_800)
        return AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(48_000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
            .build().apply {
                check(write(samples, 0, samples.size) == samples.size)
                check(setLoopPoints(0, samples.size, -1) == AudioTrack.SUCCESS)
            }
    }

    private fun audio(arguments: String): List<String> {
        val apk = instrumentation.targetContext.applicationInfo.sourceDir
        return root(
            "CLASSPATH='${apk.replace("'", "'\\''")}' /system/bin/app_process /system/bin " +
                "${RootAudioCommand::class.java.name} $arguments"
        )
    }

    private fun root(command: String): List<String> {
        val (output, input) = instrumentation.uiAutomation.executeShellCommandRw("sh")
        return AutoCloseInputStream(output).bufferedReader().use { reader ->
            AutoCloseOutputStream(input).bufferedWriter().use { writer ->
                val quoted = command.replace("'", "'\\''")
                writer.write("exec /system/bin/toybox timeout 6 su -c '$quoted'\n")
            }
            reader.readLines()
        }
    }
}
