package com.zuwwiks.volumecontroloverlay

import android.app.LocaleManager
import android.net.Uri
import android.os.SystemClock
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.materialswitch.MaterialSwitch
import com.zuwwiks.volumecontroloverlay.audio.RootAudioClient
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.settings.SettingsArchive
import com.zuwwiks.volumecontroloverlay.settings.SettingsTransfer
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 33)
class SettingsTransferTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val preferences = EdgeTouchSettings.preferences(context)
    private val localeManager = context.getSystemService(LocaleManager::class.java)

    @Test
    fun importCompletesWithoutAnActivity() {
        val original = archive()
        val language = if (localeManager.applicationLocales.toLanguageTags() == "uk") "en" else "uk"
        try {
            val imported = JSONObject(original).put("app_locales", language)
            disableRootControls(imported)
            transfer(imported.toString())
            assertEquals(language, localeManager.applicationLocales.toLanguageTags())
        } finally {
            restore(original)
        }
    }

    @Test
    fun earlierRootProbeCannotOverwriteImportedSettings() {
        val original = archive()
        val archive = JSONObject(original)
        disableRootControls(archive)
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val rootAvailable = AtomicBoolean()
        try {
            transfer(archive.toString())
            RootAudioClient.run(context, listOf("probe", "players"), { lines ->
                rootAvailable.set(lines.singleOrNull() == "ok")
                started.countDown()
                check(release.await(10, TimeUnit.SECONDS))
                lines
            }) {
                started.countDown()
            }
            assertTrue(started.await(15, TimeUnit.SECONDS))
            assumeTrue("Root audio is required", rootAvailable.get())

            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.findViewById<MaterialSwitch>(R.id.rootPlayersSwitch).isChecked = true
                }
                transfer(archive.toString())
                release.countDown()

                val drained = CountDownLatch(1)
                RootAudioClient.run(context, listOf("probe", "players")) { drained.countDown() }
                assertTrue(drained.await(15, TimeUnit.SECONDS))
                assertEquals(false, preferences.getBoolean(EdgeTouchSettings.ROOT_AUDIO_PLAYERS, true))
                scenario.onActivity { activity ->
                    assertEquals(false, activity.findViewById<MaterialSwitch>(R.id.rootPlayersSwitch).isChecked)
                }
            }
        } finally {
            release.countDown()
            restore(original)
        }
    }

    @Test
    fun importedRootControlsMatchAvailableFeatures() {
        val original = archive()
        val features = listOf("devices", "players", "silent")
        val keys = listOf(
            EdgeTouchSettings.ROOT_AUDIO_DEVICES,
            EdgeTouchSettings.ROOT_AUDIO_PLAYERS,
            EdgeTouchSettings.ROOT_SILENT_MODE
        )
        val done = CountDownLatch(1)
        val statuses = AtomicReference<List<String>>()
        RootAudioClient.run(context, listOf("probe") + features) { result ->
            statuses.set(result.getOrNull().orEmpty())
            done.countDown()
        }
        assertTrue(done.await(15, TimeUnit.SECONDS))
        try {
            val imported = JSONObject(original)
            val settings = imported.getJSONObject("settings")
            keys.forEach { settings.put(it, true) }
            transfer(imported.toString())
            for ((index, key) in keys.withIndex()) {
                assertEquals(statuses.get().getOrNull(index) == "ok", preferences.getBoolean(key, false))
            }
        } finally {
            restore(original)
        }
    }

    private fun disableRootControls(archive: JSONObject) {
        val settings = archive.getJSONObject("settings")
        settings.put(EdgeTouchSettings.ROOT_AUDIO_DEVICES, false)
        settings.put(EdgeTouchSettings.ROOT_AUDIO_PLAYERS, false)
        settings.put(EdgeTouchSettings.ROOT_SILENT_MODE, false)
    }

    private fun restore(json: String) {
        val locales = SettingsArchive.read(preferences, json.byteInputStream())
        instrumentation.runOnMainSync {
            if (locales != null) {
                localeManager.applicationLocales =
                    android.os.LocaleList.forLanguageTags(locales.toLanguageTags())
            }
        }
    }

    private fun archive(): String {
        val output = ByteArrayOutputStream()
        SettingsArchive.write(preferences, LocaleListCompat.wrap(localeManager.applicationLocales), output)
        return output.toString(Charsets.UTF_8.name())
    }

    private fun transfer(json: String) {
        val file = File.createTempFile("settings-", ".json", context.cacheDir)
        try {
            file.writeText(json)
            instrumentation.runOnMainSync {
                SettingsTransfer.clearResult()
                assertTrue(SettingsTransfer.start(context, Uri.fromFile(file), reading = true))
            }
            val deadline = SystemClock.uptimeMillis() + 20_000
            do {
                instrumentation.waitForIdleSync()
                var importing = false
                instrumentation.runOnMainSync {
                    importing = SettingsTransfer.importing
                    if (!importing) {
                        SettingsTransfer.result.value?.let { completion ->
                            assertTrue(
                                completion.message == R.string.archive_loaded ||
                                    completion.message == R.string.archive_loaded_root_unavailable
                            )
                        }
                    }
                }
                if (!importing) return
                SystemClock.sleep(20)
            } while (SystemClock.uptimeMillis() < deadline)
            error("Settings import did not finish")
        } finally {
            file.delete()
            instrumentation.runOnMainSync { SettingsTransfer.clearResult() }
        }
    }
}
