package com.zuwwiks.volumecontroloverlay.settings

import android.content.SharedPreferences
import androidx.core.os.LocaleListCompat
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

internal object SettingsArchive {
    private const val FORMAT = "zuwwiks-volume-settings"
    private const val VERSION = 2
    private const val LIMIT = 262_144
    private val packageName = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)*")

    private val rootSwitches = setOf(
        EdgeTouchSettings.ROOT_AUDIO_DEVICES,
        EdgeTouchSettings.ROOT_AUDIO_PLAYERS,
        EdgeTouchSettings.ROOT_SILENT_MODE
    )
    private val booleans = rootSwitches + setOf(
        EdgeTouchSettings.ENABLED,
        EdgeTouchSettings.HAPTICS,
        EdgeTouchSettings.LOCKSCREEN_GESTURES,
        EdgeTouchSettings.INDICATOR_SHOW_ICON,
        EdgeTouchSettings.INDICATOR_SHOW_PERCENT
    )
    private val indicatorColors = VolumeIndicatorStyle.entries.map(VolumeIndicatorStyle::colorKey).toSet()
    private val strings =
        setOf(EdgeTouchSettings.INDICATOR_STYLE, EdgeTouchSettings.INDICATOR_PLACEMENT, MotionPreset.KEY) +
            indicatorColors
    private val integers = mapOf(
        EdgeTouchSettings.ACTIVE_EDGES to EdgeTouchSettings.LEFT..EdgeTouchSettings.BOTH,
        EdgeTouchSettings.THICKNESS to EdgeTouchSettings.ZONE_WIDTH,
        EdgeTouchSettings.TRANSPARENCY to EdgeTouchSettings.ZONE_OPACITY,
        EdgeTouchSettings.HEIGHT to EdgeTouchSettings.ZONE_HEIGHT,
        EdgeTouchSettings.POSITION to EdgeTouchSettings.ZONE_POSITION,
        EdgeTouchSettings.INDICATOR_WIDTH to IndicatorAppearance.WIDTH,
        EdgeTouchSettings.INDICATOR_HEIGHT to IndicatorAppearance.HEIGHT,
        EdgeTouchSettings.INDICATOR_OFFSET to IndicatorAppearance.OFFSET,
        EdgeTouchSettings.INDICATOR_GAP to IndicatorAppearance.GAP,
        EdgeTouchSettings.INDICATOR_OPACITY to IndicatorAppearance.OPACITY
    ) + MotionEventDuration.entries.associate { it.key to MotionEventDuration.DURATION_RANGE }
    private val keys = booleans + strings + integers.keys

    fun write(prefs: SharedPreferences, locales: LocaleListCompat, output: OutputStream) {
        val values = JSONObject()
        val snapshot = prefs.all
        for ((key, value) in snapshot) {
            if (key in keys) values.put(key, value)
        }
        val exclusions = (snapshot[EdgeTouchSettings.EXCLUDED_PACKAGES] as? Set<*>)
            .orEmpty().filterIsInstance<String>().sorted()
        if (EdgeTouchSettings.EXCLUDED_PACKAGES in snapshot) {
            values.put(EdgeTouchSettings.EXCLUDED_PACKAGES, JSONArray(exclusions))
        }
        val archive = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("app_locales", locales.toLanguageTags())
            .put("settings", values)
        val encoded = archive.toString(2).toByteArray(Charsets.UTF_8)
        require(encoded.size <= LIMIT)
        output.write(encoded)
    }

    fun read(prefs: SharedPreferences, input: InputStream): LocaleListCompat? {
        val archive = JSONObject(readText(input))
        val version = archive.opt("version")
        require(archive.opt("format") == FORMAT && (version == 1 || version == VERSION))
        val locales = if (version == 1) {
            null
        } else {
            val tags = archive.get("app_locales")
            require(tags is String)
            if (tags.isNotEmpty()) for (tag in tags.split(',')) Locale.Builder().setLanguageTag(tag)
            LocaleListCompat.forLanguageTags(tags)
        }
        val values = archive.getJSONObject("settings")
        val editor = prefs.edit()
        editor.putStringSet(EdgeTouchSettings.EXCLUDED_PACKAGES, readExclusions(values))
        for (key in keys) {
            if (version == 1 && key in rootSwitches) continue
            if (!values.has(key)) {
                editor.remove(key)
                continue
            }
            val value = values.get(key)
            when {
                key in booleans -> {
                    require(value is Boolean)
                    editor.putBoolean(key, value)
                }
                key in integers -> {
                    require(value is Int && value in integers.getValue(key))
                    editor.putInt(key, value)
                }
                else -> {
                    require(value is String && isValidString(key, value))
                    editor.putString(key, value)
                }
            }
        }
        check(editor.commit())
        return locales
    }

    private fun isValidString(key: String, value: String): Boolean = when (key) {
        MotionPreset.KEY -> MotionPreset.entries.any { it.name == value }
        EdgeTouchSettings.INDICATOR_STYLE -> VolumeIndicatorStyle.isKnownPreference(value)
        EdgeTouchSettings.INDICATOR_PLACEMENT -> IndicatorPlacement.fromPreference(value) != null
        else -> IndicatorColorPreference.isValid(value)
    }

    private fun readExclusions(values: JSONObject): Set<String>? {
        if (!values.has(EdgeTouchSettings.EXCLUDED_PACKAGES)) return null
        val packages = values.getJSONArray(EdgeTouchSettings.EXCLUDED_PACKAGES)
        return buildSet {
            for (index in 0 until packages.length()) {
                val name = packages.get(index)
                require(name is String && packageName.matches(name))
                add(name)
            }
        }
    }

    private fun readText(input: InputStream): String {
        val buffer = ByteArray(LIMIT + 1)
        var length = 0
        while (length < buffer.size) {
            val count = input.read(buffer, length, buffer.size - length)
            if (count < 0) break
            length += count
        }
        require(length <= LIMIT)
        return buffer.decodeToString(0, length)
    }
}
