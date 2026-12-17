package com.zuwwiks.volumecontroloverlay.audio

import android.content.Context
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import com.zuwwiks.volumecontroloverlay.RootAudioCommand
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicReference

internal enum class RootAudioFeature(val command: String, val preference: String) {
    DEVICES("devices", EdgeTouchSettings.ROOT_AUDIO_DEVICES),
    PLAYERS("players", EdgeTouchSettings.ROOT_AUDIO_PLAYERS)
}

internal object RootAudioClient {
    private const val IDLE_SECONDS = 20L
    private const val REQUEST_TIMEOUT_MS = 12_000L
    private const val TAG = "RootAudioClient"
    private val argument = Regex("[A-Za-z0-9_-]+")
    private val executor = ScheduledThreadPoolExecutor(1).apply {
        removeOnCancelPolicy = true
        setKeepAliveTime(IDLE_SECONDS, TimeUnit.SECONDS)
        allowCoreThreadTimeOut(true)
    }
    private val watchdog by lazy {
        ScheduledThreadPoolExecutor(1).apply {
            removeOnCancelPolicy = true
            setKeepAliveTime(IDLE_SECONDS, TimeUnit.SECONDS)
            allowCoreThreadTimeOut(true)
        }
    }
    private val main = Handler(Looper.getMainLooper())
    private var session: RootSession? = null
    private var idle: ScheduledFuture<*>? = null

    fun address(value: String): String = if (value.isEmpty()) {
        "-"
    } else {
        Base64.encodeToString(
            value.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
    }

    fun run(context: Context, args: List<String>, callback: (Result<List<String>>) -> Unit): CancellationSignal =
        run(context, args, { it }, callback)

    fun <T> run(
        context: Context,
        args: List<String>,
        decode: (List<String>) -> T,
        callback: (Result<T>) -> Unit
    ): CancellationSignal {
        val cancellation = CancellationSignal()
        val request = Request(args, callback, cancellation)
        submit(context.applicationInfo.sourceDir, decode) { request }
        return cancellation
    }

    fun endSession() {
        executor.execute {
            idle?.cancel(false)
            close()
        }
    }

    private fun <T> submit(apk: String, decode: (List<String>) -> T, takeRequest: () -> Request<T>) {
        executor.execute {
            val request = takeRequest()
            if (request.cancellation?.isCanceled == true) return@execute
            idle?.cancel(false)
            val result = try {
                Result.success(decode(execute(apk, request.args, request.deadline)))
            } catch (error: Exception) {
                Log.w(TAG, "Root audio command ${request.args.firstOrNull()} failed", error)
                Result.failure(error)
            }
            idle = executor.schedule(::close, IDLE_SECONDS, TimeUnit.SECONDS)
            main.post {
                if (request.cancellation?.isCanceled != true) request.callback(result)
            }
        }
    }

    private data class Request<T>(
        val args: List<String>,
        val callback: (Result<T>) -> Unit,
        val cancellation: CancellationSignal? = null,
        val deadline: Long = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(REQUEST_TIMEOUT_MS)
    )

    class SliderWriter<T>(context: Context, private val decode: (List<String>) -> T) {
        private val apk = context.applicationInfo.sourceDir
        private val pending = AtomicReference<Request<T>?>()

        fun write(args: List<String>, callback: (Result<T>) -> Unit) {
            if (pending.getAndSet(Request(args, callback)) == null) {
                submit(apk, decode) { checkNotNull(pending.getAndSet(null)) }
            }
        }
    }

    private fun execute(apk: String, args: List<String>, deadline: Long): List<String> {
        require(args.isNotEmpty() && args.all(argument::matches))
        if (deadline - System.nanoTime() <= 0) throw TimeoutException("Root audio request expired in queue")
        val current = session?.takeIf { it.process.isAlive } ?: open(apk)
        val reply = try {
            current.request(args, deadline)
        } catch (error: Exception) {
            close()
            throw error
        }
        return checkNotNull(reply) { "Root audio API rejected the command" }
    }

    private fun open(apk: String): RootSession {
        close()
        val classpath = "'" + apk.replace("'", "'\\''") + "'"
        val command = "export CLASSPATH=$classpath; exec /system/bin/app_process /system/bin " +
            RootAudioCommand::class.java.name + " session"
        return RootSession(ProcessBuilder("su", "-c", command).start(), watchdog) { message, error ->
            Log.w(TAG, message, error)
        }.also { session = it }
    }

    private fun close() {
        val current = session ?: return
        session = null
        current.close()
    }
}
