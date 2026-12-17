package com.zuwwiks.volumecontroloverlay

import android.media.AudioManager
import android.os.DeadObjectException
import android.os.Process
import android.util.Base64
import com.zuwwiks.volumecontroloverlay.audio.FIRST_APP_UID
import com.zuwwiks.volumecontroloverlay.audio.PrivilegedAudio
import java.lang.reflect.InvocationTargetException

object RootAudioCommand {
    internal const val REJECTED = "error"
    internal const val UNSUPPORTED = "unsupported"

    @JvmStatic
    fun main(args: Array<String>) {
        try {
            check(Process.myUid() == 0)
            val system = PrivilegedAudio()
            if (args.size == 1 && args[0] == "session") {
                serve(system)
            } else {
                execute(system, args).forEach(::println)
            }
        } catch (error: Exception) {
            reportError(args.firstOrNull(), error)
            kotlin.system.exitProcess(1)
        }
    }

    private fun serve(system: PrivilegedAudio) {
        System.`in`.bufferedReader().use { reader ->
            while (true) {
                val request = reader.readLine() ?: return
                val args = request.split(' ').toTypedArray()
                try {
                    val reply = execute(system, args)
                    println(reply.size)
                    reply.forEach(::println)
                } catch (error: Exception) {
                    if (reportError(args.firstOrNull(), error) is DeadObjectException) return
                    println(REJECTED)
                }
                System.out.flush()
            }
        }
    }

    private fun reportError(command: String?, error: Exception): Throwable {
        val cause = if (error is InvocationTargetException) error.targetException else error
        System.err.println("$command: ${cause.javaClass.simpleName}: ${cause.message}")
        return cause
    }

    private fun execute(system: PrivilegedAudio, args: Array<String>): List<String> = when (args.firstOrNull()) {
        "probe" -> {
            val features = args.drop(1)
            require(features.isNotEmpty() && features.size <= 3)
            require(features.all { it in setOf("devices", "players", "silent") })
            features.map { probe(system, it) }
        }
        "devices" -> {
            require(args.size > 1 && args.size % 2 == 1)
            args.drop(1).chunked(2).mapIndexed { index, device ->
                val value = system.deviceVolume(device[0].toInt(), decode(device[1]))
                "$index $value"
            }
        }
        "device" -> {
            require(args.size == 4)
            val index = args[3].toInt().also { require(it in 0..100) }
            listOf(system.deviceVolume(args[1].toInt(), decode(args[2]), index).toString())
        }
        "players" -> {
            require(args.size == 1)
            system.players()
        }
        "now-playing" -> {
            require(args.size == 1)
            system.nowPlaying()?.let(::listOf).orEmpty()
        }
        "player-volume" -> {
            require(args.size == 3)
            val uid = args[1].toInt().also { require(it >= FIRST_APP_UID) }
            val gain = args[2].toInt().also { require(it in 0..100) }
            system.setPlayerVolume(uid, gain)
        }
        "assistant-volume" -> {
            require(args.size == 2)
            val index = args[1].toInt().also { require(it in 0..100) }
            listOf(system.setAssistantVolume(index).toString())
        }
        "ringer-mode" -> {
            require(args.size == 2)
            val mode = args[1].toInt()
            require(mode in AudioManager.RINGER_MODE_SILENT..AudioManager.RINGER_MODE_NORMAL)
            listOf(system.setRingerMode(mode).toString())
        }
        else -> error("Unknown audio command")
    }

    private fun probe(system: PrivilegedAudio, feature: String): String = try {
        if (system.probe(feature)) "ok" else UNSUPPORTED
    } catch (error: ReflectiveOperationException) {
        if (reportError("probe $feature", error) is DeadObjectException) throw error
        UNSUPPORTED
    } catch (error: SecurityException) {
        reportError("probe $feature", error)
        UNSUPPORTED
    } catch (error: UnsupportedOperationException) {
        reportError("probe $feature", error)
        UNSUPPORTED
    }

    private fun decode(value: String): String = if (value == "-") {
        ""
    } else {
        String(Base64.decode(value, Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)
    }
}
