package com.zuwwiks.volumecontroloverlay.audio

internal const val FIRST_APP_UID = 10_000

internal data class AppPlayback(val uid: Int, val muted: Boolean, val startedIds: List<Int>, val pausedIds: List<Int>) {
    fun volume(gains: Map<Int, Int>): Int? = when {
        muted -> 0
        startedIds.isNotEmpty() -> startedIds.maxOf { gains[it] ?: 100 }
        pausedIds.any { gains[it] == 0 } -> 0
        else -> null
    }

    fun encode(): String {
        val started = startedIds.joinToString(",").ifEmpty { "-" }
        val paused = pausedIds.joinToString(",").ifEmpty { "-" }
        return "$uid ${if (muted) 1 else 0} $started $paused"
    }

    companion object {
        fun decode(lines: List<String>): List<AppPlayback> = lines.map { line ->
            val fields = line.split(' ', limit = 4)
            require(fields.size == 4) { "Invalid app playback reply" }
            val (uid, muted, started, paused) = fields
            require(muted == "0" || muted == "1") { "Invalid playback mute flag" }
            AppPlayback(
                uid.toInt().also { require(it >= FIRST_APP_UID) },
                muted == "1",
                decodeIds(started),
                decodeIds(paused)
            ).also { require(it.startedIds.isNotEmpty() || it.pausedIds.isNotEmpty()) }
        }

        private fun decodeIds(value: String): List<Int> =
            if (value == "-") emptyList() else value.split(',').map(::playerId)

        fun playerId(value: String): Int = value.toInt().also { require(it > 0) }
    }
}
