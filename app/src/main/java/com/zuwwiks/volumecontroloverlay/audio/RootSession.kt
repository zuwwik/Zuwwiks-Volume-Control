package com.zuwwiks.volumecontroloverlay.audio

import com.zuwwiks.volumecontroloverlay.RootAudioCommand
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

internal class RootSession(
    val process: Process,
    private val watchdog: ScheduledExecutorService,
    private val diagnostic: (String, Throwable?) -> Unit
) : Closeable {
    private val requests = process.outputStream.bufferedWriter()
    private val replies = process.inputStream.bufferedReader()

    init {
        Thread({
            try {
                process.errorStream.bufferedReader().useLines { lines ->
                    lines.forEach { diagnostic(it, null) }
                }
            } catch (error: IOException) {
                if (process.isAlive) diagnostic("Could not read root audio diagnostics", error)
            }
        }, "RootAudio-stderr").start()
    }

    fun request(args: List<String>, deadline: Long): List<String>? {
        val remaining = deadline - System.nanoTime()
        if (remaining <= 0) throw TimeoutException("Root audio request timed out")
        val finished = AtomicBoolean()
        val timeout = watchdog.schedule({
            if (finished.compareAndSet(false, true)) process.destroyForcibly()
        }, remaining, TimeUnit.NANOSECONDS)
        val reply = try {
            Result.success(exchange(args))
        } catch (error: Exception) {
            Result.failure(error)
        }
        val completedInTime = finished.compareAndSet(false, true)
        timeout.cancel(false)
        if (!completedInTime) throw TimeoutException("Root audio command timed out")
        return reply.getOrThrow()
    }

    private fun exchange(args: List<String>): List<String>? {
        requests.write(args.joinToString(" "))
        requests.newLine()
        requests.flush()
        val header = checkNotNull(replies.readLine()) { "Root audio process closed" }
        if (header == RootAudioCommand.REJECTED) return null
        val count = header.toInt()
        check(count in 0..MAX_REPLY_LINES) { "Invalid root audio reply length" }
        return List(count) { checkNotNull(replies.readLine()) { "Incomplete audio reply" } }
    }

    override fun close() {
        process.destroyForcibly()
        for (stream in listOf(requests, replies)) {
            try {
                stream.close()
            } catch (error: IOException) {
                diagnostic("Could not close root audio stream", error)
            }
        }
    }

    private companion object {
        const val MAX_REPLY_LINES = 1024
    }
}
