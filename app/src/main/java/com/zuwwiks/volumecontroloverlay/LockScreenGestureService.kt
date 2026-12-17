package com.zuwwiks.volumecontroloverlay

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings

class LockScreenGestureService : AccessibilityService() {
    companion object {
        internal var connected: LockScreenGestureService? = null
            private set
        internal var connectionChanged: (() -> Unit)? = null
        internal var exclusionChanged: (() -> Unit)? = null
    }

    private lateinit var preferences: SharedPreferences
    private var excludedPackages = emptySet<String>()
    private var foregroundPackage: String? = null
    internal val foregroundExcluded: Boolean
        get() = foregroundPackage in excludedPackages

    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == EdgeTouchSettings.EXCLUDED_PACKAGES) {
            refreshTracking()
        }
    }

    override fun onServiceConnected() {
        if (connected === this) return
        preferences = EdgeTouchSettings.preferences(this)
        preferences.registerOnSharedPreferenceChangeListener(settingsListener)
        refreshTracking()
        connected = this
        val refresh = connectionChanged
        if (refresh != null) {
            refresh()
        } else if (preferences.getBoolean(EdgeTouchSettings.ENABLED, false)) {
            try {
                startForegroundService(Intent(this, EdgeTouchService::class.java))
            } catch (error: IllegalStateException) {
                Log.w("LockScreenGestureService", "Could not start the gesture service", error)
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (excludedPackages.isEmpty() ||
            event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.contentChangeTypes != AccessibilityEvent.CONTENT_CHANGE_TYPE_UNDEFINED
        ) {
            return
        }
        val pkg = event.packageName?.toString() ?: return
        if (pkg == foregroundPackage) return
        val activity = ComponentName(pkg, event.className?.toString() ?: return)
        if (!isActivity(activity)) return

        val wasExcluded = foregroundExcluded
        foregroundPackage = pkg
        if (wasExcluded != foregroundExcluded) exclusionChanged?.invoke()
    }

    private fun refreshTracking() {
        val wasExcluded = foregroundExcluded
        excludedPackages = EdgeTouchSettings.excludedPackages(preferences)
        if (excludedPackages.isEmpty()) foregroundPackage = null
        val events = if (excludedPackages.isEmpty()) 0 else AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        serviceInfo?.let { info ->
            if (info.eventTypes != events) {
                info.eventTypes = events
                serviceInfo = info
            }
        }
        if (wasExcluded != foregroundExcluded) exclusionChanged?.invoke()
    }

    private fun isActivity(component: ComponentName): Boolean = try {
        packageManager.getActivityInfo(component, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    private fun disconnect() {
        if (connected === this) {
            preferences.unregisterOnSharedPreferenceChangeListener(settingsListener)
            foregroundPackage = null
            connected = null
            connectionChanged?.invoke()
        }
    }
}

internal fun Context.canUseEdgeWindows(): Boolean =
    LockScreenGestureService.connected != null || Settings.canDrawOverlays(this)
