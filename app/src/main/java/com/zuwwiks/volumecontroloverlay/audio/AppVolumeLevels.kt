package com.zuwwiks.volumecontroloverlay.audio

internal class AppVolumeLevels {
    private val gainsByUid = mutableMapOf<Int, MutableMap<Int, Int>>()

    fun reconcile(apps: List<AppPlayback>) {
        gainsByUid.keys.retainAll(apps.map { it.uid }.toSet())
        for (app in apps) {
            gainsByUid[app.uid]?.keys?.retainAll(app.startedIds + app.pausedIds)
        }
    }

    fun volume(app: AppPlayback): Int? = app.volume(gainsByUid[app.uid].orEmpty())

    fun record(uid: Int, players: List<Int>, gain: Int) {
        val gains = gainsByUid.getOrPut(uid) { mutableMapOf() }
        for (player in players) gains[player] = gain
    }
}
