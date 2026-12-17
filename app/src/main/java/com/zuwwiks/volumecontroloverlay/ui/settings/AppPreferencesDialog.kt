package com.zuwwiks.volumecontroloverlay.ui.settings

import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import androidx.core.view.isVisible
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.zuwwiks.volumecontroloverlay.LockScreenGestureService
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.ui.edgeTick
import java.text.Collator

internal class AppPreferencesDialog(
    private val activity: AppCompatActivity,
    private val preferences: SharedPreferences
) {
    fun show() {
        val settings = activity.layoutInflater.inflate(R.layout.app_preferences, null)
        val lockscreen = settings.findViewById<MaterialSwitch>(R.id.lockscreenGestureSwitch)
        val permission = settings.findViewById<View>(R.id.lockscreenGesturePermission)
        lockscreen.isChecked = preferences.getBoolean(EdgeTouchSettings.LOCKSCREEN_GESTURES, true)
        permission.isVisible = lockscreen.isChecked && LockScreenGestureService.connected == null
        lockscreen.setOnCheckedChangeListener { button, checked ->
            preferences.edit { putBoolean(EdgeTouchSettings.LOCKSCREEN_GESTURES, checked) }
            permission.isVisible = checked && LockScreenGestureService.connected == null
            button.edgeTick()
        }
        val dialog = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.app_preferences)
            .setView(settings)
            .setPositiveButton(R.string.mixer_done, null)
            .showFor(activity)
        permission.setOnClickListener {
            dialog.dismiss()
            activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        settings.findViewById<MaterialButton>(R.id.appGestureExceptions).setOnClickListener {
            it.edgeTick()
            chooseGestureExceptions()
        }
        settings.findViewById<MaterialButton>(R.id.appLanguage).setOnClickListener {
            dialog.dismiss()
            chooseAppLanguage()
        }
    }

    private fun chooseGestureExceptions() {
        val selected = EdgeTouchSettings.excludedPackages(preferences).toMutableSet()
        val packages = activity.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val labels = packages.queryIntentActivities(launcher, 0)
            .distinctBy { it.activityInfo.packageName }
            .associate { it.activityInfo.packageName to it.activityInfo.loadLabel(packages).toString() }
        val collator = Collator.getInstance(activity.resources.configuration.locales[0])
        val byLabel = compareBy(collator) { pkg: String -> labels[pkg] ?: pkg }.thenBy { it }
        val apps = (labels.keys + selected - activity.packageName).sortedWith(byLabel)
        val duplicates = labels.values.groupingBy { it }.eachCount()
        val names = apps.map { pkg ->
            val label = labels[pkg] ?: return@map pkg
            if (duplicates.getValue(label) == 1) label else "$label ($pkg)"
        }.toTypedArray()

        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.gesture_exceptions)
            .setMultiChoiceItems(names, BooleanArray(apps.size) { apps[it] in selected }) { dialog, index, checked ->
                if (checked) selected.add(apps[index]) else selected.remove(apps[index])
                (dialog as AlertDialog).listView.edgeTick()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.mixer_done) { _, _ ->
                preferences.edit { putStringSet(EdgeTouchSettings.EXCLUDED_PACKAGES, selected) }
                if (selected.isNotEmpty() && LockScreenGestureService.connected == null) {
                    showExceptionsPermission()
                }
            }
            .showFor(activity)
    }

    private fun showExceptionsPermission() {
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.gesture_exceptions)
            .setMessage(R.string.gesture_exceptions_permission)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.open_settings) { _, _ ->
                activity.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            .showFor(activity)
    }

    private fun chooseAppLanguage() {
        val languages = listOf("", "uk", "en", "ru")
        val labels = arrayOf(activity.getString(R.string.language_system), "Українська", "English", "Русский")
        val current = AppCompatDelegate.getApplicationLocales()[0]?.language.orEmpty()
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.app_language)
            .setSingleChoiceItems(labels, languages.indexOf(current)) { dialog, index ->
                dialog.dismiss()
                preferences.edit { remove(EdgeTouchSettings.PENDING_APP_LOCALES) }
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languages[index]))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .showFor(activity)
    }
}

internal fun MaterialAlertDialogBuilder.showFor(owner: LifecycleOwner): AlertDialog {
    val dialog = create()
    val observer = object : DefaultLifecycleObserver {
        override fun onDestroy(owner: LifecycleOwner) {
            dialog.dismiss()
        }
    }
    owner.lifecycle.addObserver(observer)
    dialog.setOnDismissListener { owner.lifecycle.removeObserver(observer) }
    dialog.show()
    return dialog
}
