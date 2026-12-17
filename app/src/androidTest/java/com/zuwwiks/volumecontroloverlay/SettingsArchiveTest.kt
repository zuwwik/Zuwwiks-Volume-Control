package com.zuwwiks.volumecontroloverlay

import android.content.Context
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.settings.IndicatorAppearance
import com.zuwwiks.volumecontroloverlay.settings.IndicatorPlacement
import com.zuwwiks.volumecontroloverlay.settings.MotionEventDuration
import com.zuwwiks.volumecontroloverlay.settings.MotionPreset
import com.zuwwiks.volumecontroloverlay.settings.SettingsArchive
import com.zuwwiks.volumecontroloverlay.settings.VolumeIndicatorStyle
import java.io.ByteArrayOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsArchiveTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val preferences = context.getSharedPreferences("archive_test", Context.MODE_PRIVATE)

    @After
    fun deleteTestPreferences() {
        context.deleteSharedPreferences("archive_test")
    }

    @Test
    fun roundTripRestoresAllAppSettings() {
        val locales = LocaleListCompat.forLanguageTags("uk")
        preferences.edit(commit = true) {
            putStringSet(EdgeTouchSettings.EXCLUDED_PACKAGES, setOf("com.android.calculator2", "com.android.deskclock"))
            putBoolean(EdgeTouchSettings.ENABLED, true)
            putBoolean(EdgeTouchSettings.LOCKSCREEN_GESTURES, false)
            putBoolean(EdgeTouchSettings.HAPTICS, false)
            putBoolean(EdgeTouchSettings.INDICATOR_SHOW_ICON, false)
            putBoolean(EdgeTouchSettings.INDICATOR_SHOW_PERCENT, true)
            putBoolean(EdgeTouchSettings.ROOT_AUDIO_DEVICES, true)
            putBoolean(EdgeTouchSettings.ROOT_AUDIO_PLAYERS, true)
            putBoolean(EdgeTouchSettings.ROOT_SILENT_MODE, false)
            putInt(EdgeTouchSettings.ACTIVE_EDGES, EdgeTouchSettings.BOTH)
            putInt(EdgeTouchSettings.THICKNESS, 30)
            putInt(EdgeTouchSettings.TRANSPARENCY, 0)
            putInt(EdgeTouchSettings.HEIGHT, 182)
            putInt(EdgeTouchSettings.POSITION, 29)
            putInt(EdgeTouchSettings.INDICATOR_WIDTH, 48)
            putInt(EdgeTouchSettings.INDICATOR_HEIGHT, 112)
            putInt(EdgeTouchSettings.INDICATOR_OFFSET, -6)
            putInt(EdgeTouchSettings.INDICATOR_GAP, 2)
            putInt(EdgeTouchSettings.INDICATOR_OPACITY, 100)
            putString(EdgeTouchSettings.INDICATOR_STYLE, VolumeIndicatorStyle.LINEAGE.name)
            putString(EdgeTouchSettings.INDICATOR_PLACEMENT, IndicatorPlacement.ACTIVE_EDGE.name)
            for (style in VolumeIndicatorStyle.entries) putString(style.colorKey, "#9182A0")
            putString(MotionPreset.KEY, MotionPreset.CUSTOM.name)
            for (event in MotionEventDuration.entries) putInt(event.key, event.appMs + 10)
        }
        val expected = preferences.all
        val output = ByteArrayOutputStream()
        SettingsArchive.write(preferences, locales, output)
        preferences.edit(commit = true) { clear() }

        assertEquals(locales, SettingsArchive.read(preferences, output.toByteArray().inputStream()))
        assertEquals(expected, preferences.all)
    }

    @Test
    fun explicitlyEmptyExclusionsSurviveExport() {
        preferences.edit(commit = true) {
            putStringSet(EdgeTouchSettings.EXCLUDED_PACKAGES, emptySet())
        }
        val output = ByteArrayOutputStream()
        SettingsArchive.write(preferences, LocaleListCompat.getEmptyLocaleList(), output)
        preferences.edit(commit = true) { clear() }
        SettingsArchive.read(preferences, output.toByteArray().inputStream())

        assertEquals(emptySet<String>(), preferences.getStringSet(EdgeTouchSettings.EXCLUDED_PACKAGES, null))
    }

    @Test
    fun legacyFingerPlacementRestoresAsActiveEdge() {
        val archive = """
            {
              "format": "zuwwiks-volume-settings",
              "version": 1,
              "settings": {
                "indicator_placement": "FOLLOW_FINGER"
              }
            }
        """.trimIndent()

        preferences.edit(commit = true) { putBoolean(EdgeTouchSettings.ROOT_AUDIO_PLAYERS, true) }

        assertNull(SettingsArchive.read(preferences, archive.byteInputStream()))
        assertEquals(IndicatorPlacement.ACTIVE_EDGE, IndicatorAppearance.read(preferences).placement)
        assertEquals(true, preferences.getBoolean(EdgeTouchSettings.ROOT_AUDIO_PLAYERS, false))
    }

    @Test
    fun invalidArchiveLeavesExistingPreferencesIntact() {
        val excluded = setOf("com.android.deskclock")
        preferences.edit(commit = true) {
            putStringSet(EdgeTouchSettings.EXCLUDED_PACKAGES, excluded)
            putInt(EdgeTouchSettings.HEIGHT, 182)
        }
        val invalidArchive = """
            {
              "format": "zuwwiks-volume-settings",
              "version": 1,
              "settings": {
                "gesture_excluded_packages": ["com.android.calculator2"],
                "zone_height": 999
              }
            }
        """.trimIndent()

        assertThrows(IllegalArgumentException::class.java) {
            SettingsArchive.read(preferences, invalidArchive.byteInputStream())
        }
        assertEquals(excluded, EdgeTouchSettings.excludedPackages(preferences))
        assertEquals(182, preferences.getInt(EdgeTouchSettings.HEIGHT, 0))
    }
}
