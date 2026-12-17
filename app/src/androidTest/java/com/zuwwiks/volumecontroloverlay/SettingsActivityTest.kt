package com.zuwwiks.volumecontroloverlay

import androidx.core.content.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.settings.IndicatorAppearance
import com.zuwwiks.volumecontroloverlay.settings.IndicatorPlacement
import com.zuwwiks.volumecontroloverlay.settings.MotionPreset
import com.zuwwiks.volumecontroloverlay.settings.VolumeIndicatorStyle
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsActivityTest {
    @Test
    fun recreatedActivityUsesImportedPreferences() {
        val preferences = EdgeTouchSettings.preferences(InstrumentationRegistry.getInstrumentation().targetContext)
        val original = preferences.all
        try {
            preferences.edit(commit = true) {
                putBoolean(EdgeTouchSettings.HAPTICS, true)
                putBoolean(EdgeTouchSettings.INDICATOR_SHOW_ICON, true)
                putBoolean(EdgeTouchSettings.INDICATOR_SHOW_PERCENT, true)
                putBoolean(EdgeTouchSettings.ROOT_AUDIO_PLAYERS, false)
                putString(EdgeTouchSettings.INDICATOR_PLACEMENT, IndicatorPlacement.OPPOSITE_EDGE.name)
                putInt(EdgeTouchSettings.ACTIVE_EDGES, EdgeTouchSettings.RIGHT)
                putString(EdgeTouchSettings.INDICATOR_STYLE, VolumeIndicatorStyle.LINEAGE.name)
                putString(MotionPreset.KEY, MotionPreset.SYSTEM.name)
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                preferences.edit(commit = true) {
                    putBoolean(EdgeTouchSettings.HAPTICS, false)
                    putBoolean(EdgeTouchSettings.INDICATOR_SHOW_ICON, false)
                    putBoolean(EdgeTouchSettings.INDICATOR_SHOW_PERCENT, false)
                    putBoolean(EdgeTouchSettings.ROOT_AUDIO_PLAYERS, true)
                    putString(EdgeTouchSettings.INDICATOR_PLACEMENT, IndicatorPlacement.ACTIVE_EDGE.name)
                    putInt(EdgeTouchSettings.ACTIVE_EDGES, EdgeTouchSettings.BOTH)
                    putString(EdgeTouchSettings.INDICATOR_STYLE, VolumeIndicatorStyle.BAR.name)
                    putString(MotionPreset.KEY, MotionPreset.APP.name)
                }
                scenario.recreate()
                scenario.onActivity { activity ->
                    assertEquals(false, activity.findViewById<MaterialSwitch>(R.id.hapticsSwitch).isChecked)
                    assertEquals(false, activity.findViewById<MaterialSwitch>(R.id.indicatorIconSwitch).isChecked)
                    assertEquals(false, activity.findViewById<MaterialSwitch>(R.id.indicatorPercentSwitch).isChecked)
                    assertEquals(true, activity.findViewById<MaterialSwitch>(R.id.rootPlayersSwitch).isChecked)
                    assertEquals(
                        R.id.indicatorActiveEdge,
                        activity.findViewById<MaterialButtonToggleGroup>(R.id.indicatorPlacement).checkedButtonId
                    )
                    assertEquals(
                        R.id.edgeBoth,
                        activity.findViewById<MaterialButtonToggleGroup>(R.id.edges).checkedButtonId
                    )
                    assertEquals(
                        R.id.indicatorBar,
                        activity.findViewById<ChipGroup>(R.id.indicatorStyles).checkedChipId
                    )
                    assertEquals(R.id.motionApp, activity.findViewById<ChipGroup>(R.id.motionPreset).checkedChipId)
                }
                assertEquals(false, preferences.getBoolean(EdgeTouchSettings.HAPTICS, true))
                assertEquals(false, preferences.getBoolean(EdgeTouchSettings.INDICATOR_SHOW_ICON, true))
                assertEquals(false, preferences.getBoolean(EdgeTouchSettings.INDICATOR_SHOW_PERCENT, true))
                assertEquals(true, preferences.getBoolean(EdgeTouchSettings.ROOT_AUDIO_PLAYERS, false))
                assertEquals(IndicatorPlacement.ACTIVE_EDGE, IndicatorAppearance.read(preferences).placement)
                assertEquals(EdgeTouchSettings.BOTH, EdgeTouchSettings.read(preferences).activeEdges)
                assertEquals(VolumeIndicatorStyle.BAR, IndicatorAppearance.read(preferences).style)
                assertEquals(MotionPreset.APP, MotionPreset.read(preferences))
            }
        } finally {
            preferences.edit(commit = true) {
                for (key in listOf(
                    EdgeTouchSettings.HAPTICS,
                    EdgeTouchSettings.INDICATOR_SHOW_ICON,
                    EdgeTouchSettings.INDICATOR_SHOW_PERCENT,
                    EdgeTouchSettings.ROOT_AUDIO_PLAYERS,
                    EdgeTouchSettings.ACTIVE_EDGES,
                    EdgeTouchSettings.INDICATOR_STYLE,
                    EdgeTouchSettings.INDICATOR_PLACEMENT,
                    MotionPreset.KEY
                )) {
                    when (val value = original[key]) {
                        is Boolean -> putBoolean(key, value)
                        is Int -> putInt(key, value)
                        is String -> putString(key, value)
                        null -> remove(key)
                    }
                }
            }
        }
    }
}
