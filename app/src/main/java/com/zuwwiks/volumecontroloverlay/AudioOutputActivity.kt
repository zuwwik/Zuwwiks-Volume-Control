package com.zuwwiks.volumecontroloverlay

import android.app.Activity
import android.content.Intent
import android.media.MediaRouter2
import android.os.Build
import android.provider.Settings

class AudioOutputActivity : Activity() {
    private var opened = false

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || opened) return
        opened = true
        val pickerShown = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            MediaRouter2.getInstance(this).showSystemOutputSwitcher()
        if (!pickerShown) startActivity(Intent(Settings.Panel.ACTION_VOLUME))
        finish()
    }
}
