package com.zuwwiks.volumecontroloverlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs = EdgeTouchSettings.preferences(context)
        if (prefs.getBoolean(EdgeTouchSettings.ENABLED, false) && context.canUseEdgeWindows()) {
            context.startForegroundService(Intent(context, EdgeTouchService::class.java))
        }
    }
}
