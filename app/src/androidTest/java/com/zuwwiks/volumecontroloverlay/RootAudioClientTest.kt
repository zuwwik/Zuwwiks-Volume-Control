package com.zuwwiks.volumecontroloverlay

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zuwwiks.volumecontroloverlay.audio.RootAudioClient
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RootAudioClientTest {
    @Test
    fun cancelledQueuedReadDoesNotExecuteOrDeliverResult() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val available = AtomicBoolean()
        val decoded = AtomicBoolean()
        val delivered = AtomicBoolean()
        try {
            RootAudioClient.run(context, listOf("probe", "players"), { lines ->
                available.set(lines.singleOrNull() == "ok")
                started.countDown()
                check(release.await(10, TimeUnit.SECONDS))
                lines
            }) { started.countDown() }
            assertTrue(started.await(15, TimeUnit.SECONDS))
            assumeTrue("Root audio is required", available.get())

            val request = RootAudioClient.run(context, listOf("players"), { lines ->
                decoded.set(true)
                lines
            }) { delivered.set(true) }
            request.cancel()
            release.countDown()
            val drained = CountDownLatch(1)
            RootAudioClient.run(context, listOf("probe", "players")) { drained.countDown() }
            assertTrue(drained.await(15, TimeUnit.SECONDS))
            assertFalse(decoded.get())
            assertFalse(delivered.get())
        } finally {
            release.countDown()
        }
    }
}
