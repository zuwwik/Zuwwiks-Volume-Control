package com.zuwwiks.volumecontroloverlay

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import com.zuwwiks.volumecontroloverlay.audio.AudioStreamDetector
import com.zuwwiks.volumecontroloverlay.audio.RootAudioClient
import com.zuwwiks.volumecontroloverlay.gesture.EdgeGestureHandler
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.ui.addOverlay
import com.zuwwiks.volumecontroloverlay.ui.displayBounds
import com.zuwwiks.volumecontroloverlay.ui.indicator.VolumeOverlayWindow
import com.zuwwiks.volumecontroloverlay.ui.mixer.MixerOverlayWindow
import com.zuwwiks.volumecontroloverlay.ui.overlayLayoutParams
import com.zuwwiks.volumecontroloverlay.ui.physicalEdgeGravity
import com.zuwwiks.volumecontroloverlay.ui.removeOverlay
import com.zuwwiks.volumecontroloverlay.ui.updateOverlay

class EdgeTouchService : Service() {
    companion object {
        internal const val ACTION_SHOW_MIXER = "com.zuwwiks.volumecontroloverlay.SHOW_MIXER"
        private const val NOTIFICATION_CHANNEL = "edge_touch_channel"
    }

    private data class EdgeZone(val width: Int, val height: Int, val top: Int, val opacity: Float)

    private lateinit var windowManager: WindowManager
    private lateinit var preferences: SharedPreferences
    private lateinit var audio: AudioStreamDetector
    private lateinit var gestures: EdgeGestureHandler
    private lateinit var volumeOverlay: VolumeOverlayWindow
    private lateinit var mixer: MixerOverlayWindow
    private lateinit var power: PowerManager
    private lateinit var keyguard: KeyguardManager
    private lateinit var appOps: AppOpsManager
    private var destroyed = false
    private var windowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    private var accessibilityHost: LockScreenGestureService? = null
    private var indicatorHost: LockScreenGestureService? = null

    private var leftEdge: View? = null
    private var rightEdge: View? = null
    private var edgeColor = 0
    private var zoneCenterY = 0f
    private val overlayPermissionChanged = AppOpsManager.OnOpChangedListener { _, _ ->
        mainExecutor.execute {
            if (!destroyed) refreshWindows()
        }
    }
    private val screenEvents = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> updateEdges()
                Intent.ACTION_SCREEN_OFF -> {
                    hideWindows()
                    RootAudioClient.endSession()
                }
            }
        }
    }

    private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            null, EdgeTouchSettings.LOCKSCREEN_GESTURES -> refreshWindows()
            EdgeTouchSettings.ENABLED, EdgeTouchSettings.ACTIVE_EDGES,
            EdgeTouchSettings.THICKNESS, EdgeTouchSettings.TRANSPARENCY,
            EdgeTouchSettings.HEIGHT, EdgeTouchSettings.POSITION -> updateEdges()
        }
    }

    override fun onCreate() {
        super.onCreate()
        power = getSystemService(PowerManager::class.java)
        keyguard = getSystemService(KeyguardManager::class.java)
        appOps = getSystemService(AppOpsManager::class.java)
        preferences = EdgeTouchSettings.preferences(this)
        audio = AudioStreamDetector(this)
        gestures = EdgeGestureHandler(this, preferences, audio) { mixer.show() }
        refreshEdgeColor()

        createNotificationChannel()
        startForeground(1, createNotification())

        preferences.registerOnSharedPreferenceChangeListener(settingsListener)
        appOps.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, packageName, overlayPermissionChanged)
        ContextCompat.registerReceiver(
            this,
            screenEvents,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        LockScreenGestureService.connectionChanged = { refreshWindows() }
        LockScreenGestureService.exclusionChanged = ::updateEdges
        refreshWindows()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshEdgeColor()
        refreshWindows(recreate = true)
    }

    private fun refreshWindows(recreate: Boolean = false) {
        val connected = LockScreenGestureService.connected
        val accessibility = connected?.takeIf {
            lockscreenGesturesEnabled() || !Settings.canDrawOverlays(this)
        }
        if (!::windowManager.isInitialized || recreate || accessibilityHost !== accessibility) {
            if (::windowManager.isInitialized) hideWindows()
            accessibilityHost = accessibility
            windowManager = (accessibility ?: this).getSystemService(WindowManager::class.java)
            windowType = if (accessibility == null) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            }
            mixer = MixerOverlayWindow(this, windowManager, audio, windowType)
        }
        if (!::volumeOverlay.isInitialized || recreate || indicatorHost !== connected) {
            if (::volumeOverlay.isInitialized) cancelGesture()
            indicatorHost = connected
            val indicatorWindows = (connected ?: this).getSystemService(WindowManager::class.java)
            val indicatorType = if (connected == null) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
            }
            volumeOverlay = VolumeOverlayWindow(this, indicatorWindows, indicatorType)
        }
        updateEdges()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL,
            getString(R.string.service_channel),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.service_description)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun createNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.service_active))
            .setSmallIcon(R.drawable.ic_mixer)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SHOW_MIXER && canUseEdgeWindows() && canShowMixer()) {
            cancelGesture()
            mixer.show()
        }
        return START_STICKY
    }

    private fun updateEdges() {
        cancelGesture()
        val settings = EdgeTouchSettings.read(preferences)
        if (!settings.enabled || !canUseEdgeWindows()) {
            stopSelf()
            return
        }
        if (!canShowEdgeGestures()) {
            removeEdges()
            return
        }

        val screenHeight = windowManager.displayBounds().height()
        val width = dpToPx(settings.thicknessDp)
        val height = dpToPx(settings.heightDp).coerceAtMost(screenHeight)
        val top = ((screenHeight - height) * settings.positionPercent.coerceIn(0, 100) / 100f)
            .toInt()
        zoneCenterY = top + height / 2f
        val opacity = (settings.transparency / 100f).coerceIn(0f, 1f)

        val zone = EdgeZone(width, height, top, opacity)
        leftEdge = updateEdge(leftEdge, settings.activeEdges != EdgeTouchSettings.RIGHT, true, zone)
        rightEdge = updateEdge(rightEdge, settings.activeEdges != EdgeTouchSettings.LEFT, false, zone)
    }

    private fun lockscreenGesturesEnabled(): Boolean =
        preferences.getBoolean(EdgeTouchSettings.LOCKSCREEN_GESTURES, true)

    private fun canShowMixer(): Boolean =
        power.isInteractive && (!keyguard.isKeyguardLocked || lockscreenGesturesEnabled())

    private fun canShowEdgeGestures(): Boolean {
        if (!power.isInteractive) return false
        if (keyguard.isKeyguardLocked) return lockscreenGesturesEnabled()
        return LockScreenGestureService.connected?.foregroundExcluded != true
    }

    private fun removeEdges() {
        leftEdge?.let(windowManager::removeOverlay)
        rightEdge?.let(windowManager::removeOverlay)
        leftEdge = null
        rightEdge = null
    }

    private fun hideWindows() {
        cancelGesture()
        mixer.hide()
        removeEdges()
    }

    private fun updateEdge(existing: View?, enabled: Boolean, onLeft: Boolean, zone: EdgeZone): View? {
        if (!enabled) {
            existing?.let(windowManager::removeOverlay)
            return null
        }

        val params = overlayLayoutParams(
            zone.width,
            zone.height,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            windowType
        ).apply {
            gravity = Gravity.TOP or physicalEdgeGravity(onLeft)
            y = zone.top
        }
        val attached = existing?.takeIf { it.parent != null }
        val view = attached ?: View(this).apply {
            setOnTouchListener { target, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN && !canShowEdgeGestures()) {
                    false
                } else {
                    gestures.handle(target, event, onLeft, zoneCenterY, volumeOverlay)
                }
            }
        }
        view.setBackgroundColor(edgeColor)
        view.alpha = zone.opacity * zone.opacity
        if (attached != null) {
            if (!windowManager.updateOverlay(view, params)) {
                windowManager.removeOverlay(view)
                return null
            }
        } else if (!windowManager.addOverlay(view, params)) {
            return null
        }
        return view
    }

    private fun cancelGesture() {
        gestures.cancel(volumeOverlay)
    }

    private fun refreshEdgeColor() {
        edgeColor = MaterialColors.getColor(
            overlayTheme(),
            androidx.appcompat.R.attr.colorPrimary,
            0
        )
    }

    private fun dpToPx(dp: Int): Int = (dp * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        destroyed = true
        appOps.stopWatchingMode(overlayPermissionChanged)
        preferences.unregisterOnSharedPreferenceChangeListener(settingsListener)
        unregisterReceiver(screenEvents)
        LockScreenGestureService.connectionChanged = null
        LockScreenGestureService.exclusionChanged = null
        hideWindows()
        RootAudioClient.endSession()
        super.onDestroy()
    }
}
