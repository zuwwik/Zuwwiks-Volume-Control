package com.zuwwiks.volumecontroloverlay

import com.zuwwiks.volumecontroloverlay.audio.RootSession
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RootSessionTest {
    @Test
    fun framedRepliesAndRejectionsCanShareASession() {
        withSession("IFS= read -r request; printf '2\nfirst\nsecond\n'; IFS= read -r request; printf 'error\n'") {
            assertEquals(listOf("first", "second"), it.request(listOf("players"), deadline()))
            assertNull(it.request(listOf("players"), deadline()))
        }
    }

    @Test
    fun malformedOrIncompleteFramesAreRejected() {
        withSession("IFS= read -r request; printf '1025\n'") {
            assertThrows(IllegalStateException::class.java) {
                it.request(listOf("players"), deadline())
            }
        }
        withSession("IFS= read -r request; printf '2\nonly-one\n'") {
            assertThrows(IllegalStateException::class.java) {
                it.request(listOf("players"), deadline())
            }
        }
    }

    @Test
    fun watchdogTerminatesUnresponsiveProcess() {
        withSession("IFS= read -r request; exec sleep 30") {
            assertThrows(TimeoutException::class.java) {
                it.request(listOf("players"), System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(200))
            }
        }
    }

    private fun deadline(): Long = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)

    private fun withSession(command: String, test: (RootSession) -> Unit) {
        val watchdog = Executors.newSingleThreadScheduledExecutor()
        try {
            val process = ProcessBuilder("sh", "-c", command).start()
            RootSession(process, watchdog) { _, _ -> }.use(test)
        } finally {
            watchdog.shutdownNow()
        }
    }
}
