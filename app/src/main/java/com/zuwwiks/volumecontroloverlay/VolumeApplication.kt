package com.zuwwiks.volumecontroloverlay

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Build
import android.service.quicksettings.TileService
import android.view.ContextThemeWrapper
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.LocaleManagerCompat
import androidx.core.os.LocaleListCompat
import com.google.android.material.color.DynamicColors
import com.google.android.material.color.DynamicColorsOptions
import com.zuwwiks.volumecontroloverlay.audio.AppVolumeLevels
import com.zuwwiks.volumecontroloverlay.audio.RingerMode
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings

private val dynamicPalette = DynamicColorsOptions.Builder()
    .setThemeOverlay(com.google.android.material.R.style.ThemeOverlay_Material3Expressive_DynamicColors_DayNight)
    .build()

class VolumeApplication : Application() {
    internal val ringerMode by lazy { RingerMode(this) }
    internal val appVolumeLevels = AppVolumeLevels()

    private val tilePreferencesListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == EdgeTouchSettings.ENABLED) {
            TileService.requestListeningState(this, ComponentName(this, QuickSettingsTile::class.java))
        }
    }

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val pending = EdgeTouchSettings.preferences(this).getString(EdgeTouchSettings.PENDING_APP_LOCALES, null)
            val locales = pending?.let(LocaleListCompat::forLanguageTags)
                ?: LocaleManagerCompat.getApplicationLocales(this)
            AppCompatDelegate.setApplicationLocales(locales)
        }
        DynamicColors.applyToActivitiesIfAvailable(this, dynamicPalette)
        EdgeTouchSettings.preferences(this).registerOnSharedPreferenceChangeListener(tilePreferencesListener)
    }
}

internal fun Context.overlayTheme(): Context = DynamicColors.wrapContextIfAvailable(
    ContextThemeWrapper(appLocaleContext(), R.style.Theme_VolumeControlOverlay),
    dynamicPalette
)

internal fun Context.appLocaleContext(): Context {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return this
    val locale = AppCompatDelegate.getApplicationLocales()[0] ?: return this
    return createConfigurationContext(Configuration(resources.configuration).apply { setLocale(locale) })
}
