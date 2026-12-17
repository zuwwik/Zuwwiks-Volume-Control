package com.zuwwiks.volumecontroloverlay.ui.mixer

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AnimationUtils
import android.widget.FrameLayout
import android.window.OnBackInvokedDispatcher
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach
import androidx.core.view.updatePadding
import com.zuwwiks.volumecontroloverlay.AudioOutputActivity
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.audio.AudioStreamDetector
import com.zuwwiks.volumecontroloverlay.overlayTheme
import com.zuwwiks.volumecontroloverlay.settings.MotionEventDuration
import com.zuwwiks.volumecontroloverlay.ui.addOverlay
import com.zuwwiks.volumecontroloverlay.ui.displayBounds
import com.zuwwiks.volumecontroloverlay.ui.overlayLayoutParams
import com.zuwwiks.volumecontroloverlay.ui.pixels
import com.zuwwiks.volumecontroloverlay.ui.removeOverlay

internal class MixerOverlayWindow(
    private val context: Context,
    private val windowManager: WindowManager,
    private val audio: AudioStreamDetector,
    private val windowType: Int
) {
    private val easing = AnimationUtils.loadInterpolator(context, android.R.interpolator.fast_out_slow_in)
    private data class Overlay(val window: FrameLayout, val content: MixerContent)
    private var overlay: Overlay? = null

    fun show() {
        hide()
        val theme = context.overlayTheme()
        val locked = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val content = MixerContent(theme, audio, ::dismiss, locked, {
            hide()
            context.startActivity(
                Intent(context, AudioOutputActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }) { action ->
            hide()
            context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        val back = { if (!content.back()) dismiss() }
        val bounds = windowManager.displayBounds()
        val panelParams = FrameLayout.LayoutParams(
            mixerWidth(theme, bounds.width()),
            mixerHeight(theme, bounds.height()),
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        )
        val container = object : FrameLayout(theme) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) back()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            setBackgroundColor(Color.argb(82, 0, 0, 0))
            alpha = 0f
            setOnClickListener { dismiss() }
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            content.view.translationY = theme.pixels(48).toFloat()
            addView(content.view, panelParams)
        }
        ViewCompat.setOnApplyWindowInsetsListener(container) { root, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            root.updatePadding(left = safe.left, right = safe.right, top = safe.top, bottom = safe.bottom)
            panelParams.width = mixerWidth(theme, bounds.width() - safe.left - safe.right)
            panelParams.height = mixerHeight(theme, bounds.height() - root.paddingTop - root.paddingBottom)
            content.view.layoutParams = panelParams
            insets
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            container.doOnAttach { root ->
                root.findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    back
                )
            }
        }

        val params = overlayLayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            windowType
        ).apply {
            gravity = Gravity.TOP
        }
        if (windowManager.addOverlay(container, params)) {
            overlay = Overlay(container, content)
            container.animate().alpha(
                1f
            ).setInterpolator(easing).setDuration(MotionEventDuration.MIXER_IN.duration(theme)).start()
            content.view.animate().translationY(
                0f
            ).setInterpolator(easing).setDuration(MotionEventDuration.MIXER_IN.duration(theme)).start()
        }
    }

    private fun dismiss() {
        val current = overlay ?: return
        current.content.view.animate()
            .translationY(
                context.pixels(20).toFloat()
            ).setInterpolator(easing).setDuration(MotionEventDuration.MIXER_OUT.duration(context)).start()
        current.window.animate().alpha(
            0f
        ).setInterpolator(easing).setDuration(MotionEventDuration.MIXER_OUT.duration(context))
            .withEndAction { if (overlay === current) hide() }.start()
    }

    fun hide() {
        val current = overlay ?: return
        overlay = null
        current.window.animate().cancel()
        current.content.view.animate().cancel()
        windowManager.removeOverlay(current.window)
    }
}

internal fun mixerWidth(context: Context, availableWidth: Int): Int = availableWidth.coerceIn(1, context.pixels(520))

internal fun mixerHeight(context: Context, availableHeight: Int): Int = availableHeight.coerceIn(1, context.pixels(660))
