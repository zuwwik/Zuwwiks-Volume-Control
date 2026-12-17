package com.zuwwiks.volumecontroloverlay

import android.net.Uri
import android.os.SystemClock
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.settings.SettingsArchive
import com.zuwwiks.volumecontroloverlay.settings.SettingsTransfer
import java.io.ByteArrayOutputStream
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(maxSdkVersion = 32)
class LegacyLocaleImportTest {
    @Test
    fun importedLocaleSurvivesUntilActivityCanStoreIt() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val preferences = EdgeTouchSettings.preferences(context)
        val previous = AppCompatDelegate.getApplicationLocales()
        val previousPending = preferences.getString(EdgeTouchSettings.PENDING_APP_LOCALES, null)
        val output = ByteArrayOutputStream()
        SettingsArchive.write(preferences, previous, output)
        val archive = JSONObject(output.toString(Charsets.UTF_8.name()))
        val language = if (previous.toLanguageTags() == "uk") "en" else "uk"
        archive.put("app_locales", language)
        val settings = archive.getJSONObject("settings")
        for (key in listOf(
            EdgeTouchSettings.ROOT_AUDIO_DEVICES,
            EdgeTouchSettings.ROOT_AUDIO_PLAYERS,
            EdgeTouchSettings.ROOT_SILENT_MODE
        )) {
            settings.put(key, false)
        }
        val file = File.createTempFile("locale-", ".json", context.cacheDir)
        try {
            file.writeText(archive.toString())
            instrumentation.runOnMainSync {
                SettingsTransfer.clearResult()
                assertTrue(SettingsTransfer.start(context, Uri.fromFile(file), reading = true))
            }
            val deadline = SystemClock.uptimeMillis() + 5_000
            while (SettingsTransfer.result.value == null && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(20)
            }
            assertEquals(R.string.archive_loaded, SettingsTransfer.result.value?.message)
            assertEquals(language, preferences.getString(EdgeTouchSettings.PENDING_APP_LOCALES, null))
            instrumentation.runOnMainSync { SettingsTransfer.clearResult() }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    assertEquals(language, activity.resources.configuration.locales[0].language)
                }
            }
        } finally {
            SettingsArchive.read(preferences, output.toByteArray().inputStream())
            preferences.edit(commit = true) {
                if (previousPending == null) {
                    remove(EdgeTouchSettings.PENDING_APP_LOCALES)
                } else {
                    putString(EdgeTouchSettings.PENDING_APP_LOCALES, previousPending)
                }
            }
            instrumentation.runOnMainSync {
                SettingsTransfer.clearResult()
                AppCompatDelegate.setApplicationLocales(previous)
            }
            file.delete()
        }
    }
}
