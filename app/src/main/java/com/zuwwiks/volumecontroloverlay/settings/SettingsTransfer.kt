package com.zuwwiks.volumecontroloverlay.settings

import android.app.LocaleManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.LocaleList
import android.util.Log
import androidx.annotation.MainThread
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.RootAudioCommand
import com.zuwwiks.volumecontroloverlay.audio.RootAudioClient

internal object SettingsTransfer {
    data class Completion(val message: Int, val reading: Boolean)

    private enum class Operation { IMPORT, EXPORT }

    private val messages = MutableLiveData<Completion?>()
    val result: LiveData<Completion?> = messages
    private var operation: Operation? = null
    val importing: Boolean get() = operation == Operation.IMPORT
    var importRevision = 0
        private set

    @MainThread
    fun start(context: Context, uri: Uri, reading: Boolean): Boolean {
        if (operation != null) return false
        val app = context.applicationContext
        val locales = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LocaleListCompat.wrap(app.getSystemService(LocaleManager::class.java).applicationLocales)
        } else {
            AppCompatDelegate.getApplicationLocales()
        }
        operation = if (reading) Operation.IMPORT else Operation.EXPORT
        if (reading) importRevision++
        Thread({
            val outcome = try {
                val preferences = EdgeTouchSettings.preferences(app)
                val imported = if (reading) {
                    checkNotNull(app.contentResolver.openInputStream(uri)) {
                        "Document provider returned no input stream"
                    }.use { SettingsArchive.read(preferences, it) }.also { locales ->
                        if (locales != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                            check(
                                preferences.edit().putString(
                                    EdgeTouchSettings.PENDING_APP_LOCALES,
                                    locales.toLanguageTags()
                                ).commit()
                            )
                        }
                    }
                } else {
                    checkNotNull(app.contentResolver.openOutputStream(uri, "wt")) {
                        "Document provider returned no output stream"
                    }.use { SettingsArchive.write(preferences, locales, it) }
                    null
                }
                Result.success(imported)
            } catch (error: Exception) {
                Result.failure(error)
            }
            app.mainExecutor.execute {
                completeTransfer(app, reading, outcome)
            }
        }, "SettingsArchive").start()
        return true
    }

    private fun completeTransfer(context: Context, reading: Boolean, outcome: Result<LocaleListCompat?>) {
        try {
            val imported = outcome.getOrThrow()
            if (imported != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.getSystemService(LocaleManager::class.java).applicationLocales =
                        LocaleList.forLanguageTags(imported.toLanguageTags())
                } else {
                    AppCompatDelegate.setApplicationLocales(imported)
                }
            }
        } catch (error: Exception) {
            val action = if (reading) "import" else "export"
            Log.w("SettingsArchive", "Could not $action settings", error)
            finish(R.string.archive_error, reading)
            return
        }
        if (reading) validateRoot(context) else finish(R.string.archive_saved, false)
    }

    private fun validateRoot(context: Context) {
        val preferences = EdgeTouchSettings.preferences(context)
        val enabled = listOf(
            "devices" to EdgeTouchSettings.ROOT_AUDIO_DEVICES,
            "players" to EdgeTouchSettings.ROOT_AUDIO_PLAYERS,
            "silent" to EdgeTouchSettings.ROOT_SILENT_MODE
        ).filter { (_, key) -> preferences.getBoolean(key, false) }
        if (enabled.isEmpty()) {
            finish(R.string.archive_loaded, true)
            return
        }
        RootAudioClient.run(context, listOf("probe") + enabled.map { it.first }, { lines ->
            require(lines.size == enabled.size)
            require(lines.all { it == "ok" || it == RootAudioCommand.UNSUPPORTED })
            lines
        }) { result ->
            val supported = result.getOrNull().orEmpty()
            val unavailable = enabled.filterIndexed { index, _ -> supported.getOrNull(index) != "ok" }
            if (unavailable.isNotEmpty()) {
                preferences.edit {
                    for ((_, key) in unavailable) putBoolean(key, false)
                }
            }
            val message = if (unavailable.isEmpty()) {
                R.string.archive_loaded
            } else {
                R.string.archive_loaded_root_unavailable
            }
            finish(message, true)
        }
    }

    private fun finish(message: Int, reading: Boolean) {
        operation = null
        messages.value = Completion(message, reading)
    }

    @MainThread
    fun clearResult() {
        messages.value = null
    }
}
