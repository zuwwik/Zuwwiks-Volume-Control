package com.zuwwiks.volumecontroloverlay.ui.settings

import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.edit
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.zuwwiks.volumecontroloverlay.LockScreenGestureService
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.settings.EdgeTouchSettings
import com.zuwwiks.volumecontroloverlay.settings.IndicatorAppearance
import com.zuwwiks.volumecontroloverlay.settings.IndicatorPlacement
import com.zuwwiks.volumecontroloverlay.settings.IndicatorTone
import com.zuwwiks.volumecontroloverlay.settings.VolumeIndicatorStyle
import com.zuwwiks.volumecontroloverlay.ui.AudioChannel
import com.zuwwiks.volumecontroloverlay.ui.edgeTick
import com.zuwwiks.volumecontroloverlay.ui.indicator.IndicatorColor
import com.zuwwiks.volumecontroloverlay.ui.indicator.VolumeIndicator
import com.zuwwiks.volumecontroloverlay.ui.indicator.accent
import com.zuwwiks.volumecontroloverlay.ui.indicatorOpacity
import com.zuwwiks.volumecontroloverlay.ui.pixels

internal class IndicatorSettings(
    root: View,
    private val preferences: SharedPreferences,
    private val owner: LifecycleOwner
) {
    private val context = root.context
    private val preview = root.requireViewById<FrameLayout>(R.id.indicatorPreview)
    private val opacityPermission = root.requireViewById<View>(R.id.indicatorOpacityPermission)
    private val styles = root.requireViewById<ChipGroup>(R.id.indicatorStyles)
    private val placement = root.requireViewById<MaterialButtonToggleGroup>(R.id.indicatorPlacement)
    private val colorButton = root.requireViewById<MaterialButton>(R.id.indicatorColor)
    private val geometry = root.requireViewById<View>(R.id.indicatorGeometry)
    private val geometryButton = root.requireViewById<TextView>(R.id.indicatorGeometryToggle)
    private val iconSwitch = root.requireViewById<MaterialSwitch>(R.id.indicatorIconSwitch)
    private val percentSwitch = root.requireViewById<MaterialSwitch>(R.id.indicatorPercentSwitch)
    private val haptics = root.requireViewById<MaterialSwitch>(R.id.hapticsSwitch)
    private val width = SliderRow(
        root.requireViewById(R.id.indicatorWidth),
        R.string.indicator_width,
        R.string.zone_value_dp,
        IndicatorAppearance.WIDTH
    )
    private val height = SliderRow(
        root.requireViewById(R.id.indicatorHeight),
        R.string.indicator_height,
        R.string.zone_value_dp,
        IndicatorAppearance.HEIGHT
    )
    private val offset = SliderRow(
        root.requireViewById(R.id.indicatorOffset),
        R.string.indicator_offset,
        R.string.zone_value_dp,
        IndicatorAppearance.OFFSET
    )
    private val gap = SliderRow(
        root.requireViewById(R.id.indicatorGap),
        R.string.indicator_gap,
        R.string.zone_value_dp,
        IndicatorAppearance.GAP
    )
    private val opacity = SliderRow(
        root.requireViewById(R.id.indicatorOpacity),
        R.string.indicator_opacity,
        R.string.zone_value_percent,
        IndicatorAppearance.OPACITY
    )
    private var indicator: VolumeIndicator? = null
    private var displayedColor: String? = null

    fun bind() {
        val appearance = IndicatorAppearance.read(preferences)
        width.bind(preferences, EdgeTouchSettings.INDICATOR_WIDTH, appearance.width, ::refresh)
        height.bind(preferences, EdgeTouchSettings.INDICATOR_HEIGHT, appearance.height, ::refresh)
        offset.bind(preferences, EdgeTouchSettings.INDICATOR_OFFSET, appearance.offset)
        gap.bind(preferences, EdgeTouchSettings.INDICATOR_GAP, appearance.gap)
        opacity.bind(preferences, EdgeTouchSettings.INDICATOR_OPACITY, appearance.opacity, ::refresh)
        opacityPermission.setOnClickListener {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        bindLabel(iconSwitch, EdgeTouchSettings.INDICATOR_SHOW_ICON, appearance.showIcon)
        bindLabel(percentSwitch, EdgeTouchSettings.INDICATOR_SHOW_PERCENT, appearance.showPercent)
        placement.check(appearance.placement.button)
        placement.addOnButtonCheckedListener { group, id, checked ->
            if (!checked) return@addOnButtonCheckedListener
            val choice = IndicatorPlacement.entries.firstOrNull { it.button == id }
                ?: return@addOnButtonCheckedListener
            preferences.edit { putString(EdgeTouchSettings.INDICATOR_PLACEMENT, choice.name) }
            group.requireViewById<View>(id).edgeTick()
        }
        styles.check(appearance.style.button)
        styles.setOnCheckedStateChangeListener { _, ids ->
            val style = VolumeIndicatorStyle.entries.firstOrNull { it.button == ids.firstOrNull() }
                ?: return@setOnCheckedStateChangeListener
            preferences.edit { putString(EdgeTouchSettings.INDICATOR_STYLE, style.name) }
            styles.requireViewById<View>(style.button).edgeTick()
            val updated = IndicatorAppearance.read(preferences)
            width.render(updated.width)
            height.render(updated.height)
            render(updated)
        }
        geometryButton.setOnClickListener {
            geometry.isVisible = !geometry.isVisible
            geometryButton.setText(
                if (geometry.isVisible) R.string.indicator_geometry_hide else R.string.indicator_geometry_show
            )
            it.edgeTick()
        }
        colorButton.setOnClickListener { showColors() }
        haptics.isChecked = preferences.getBoolean(EdgeTouchSettings.HAPTICS, true)
        haptics.setOnCheckedChangeListener { button, checked ->
            preferences.edit { putBoolean(EdgeTouchSettings.HAPTICS, checked) }
            button.edgeTick()
        }
        render(appearance)
    }

    private fun bindLabel(control: MaterialSwitch, key: String, value: Boolean) {
        control.isChecked = value
        control.setOnCheckedChangeListener { button, checked ->
            preferences.edit { putBoolean(key, checked) }
            refresh()
            button.edgeTick()
        }
    }

    private fun showColors() {
        val selected = IndicatorAppearance.read(preferences)
        IndicatorColorPicker(colorButton, owner).show(selected.color) { color ->
            preferences.edit {
                if (color == IndicatorTone.DEFAULT.name) {
                    remove(selected.style.colorKey)
                } else {
                    putString(selected.style.colorKey, color)
                }
            }
            refresh()
        }
    }

    private fun refresh() = render(IndicatorAppearance.read(preferences))

    fun refreshOpacity() = renderOpacity(IndicatorAppearance.read(preferences).alpha)

    private fun renderOpacity(requested: Float) {
        val opacity = context.indicatorOpacity(requested, trusted = LockScreenGestureService.connected != null)
        opacityPermission.isVisible = opacity < requested
        indicator?.view?.alpha = opacity
    }

    private fun render(appearance: IndicatorAppearance) {
        updateColorButton(appearance.color)

        val current = indicator?.takeIf { it.style == appearance.style }
            ?: VolumeIndicator(context, appearance.style, preview).also {
                preview.removeAllViews()
                it.setChannel(AudioChannel.MEDIA)
                it.render(64)
                preview.addView(it.view, FrameLayout.LayoutParams(0, 0, Gravity.CENTER))
                indicator = it
            }
        val previewHeight = context.pixels(maxOf(184, appearance.height + 8))
        if (preview.layoutParams.height != previewHeight) preview.updateLayoutParams { height = previewHeight }

        val indicatorWidth = context.pixels(appearance.width)
        val indicatorHeight = context.pixels(appearance.height)
        val params = current.view.layoutParams
        if (params.width != indicatorWidth || params.height != indicatorHeight) {
            current.view.updateLayoutParams {
                width = indicatorWidth
                height = indicatorHeight
            }
        }
        renderOpacity(appearance.alpha)
        current.applyAppearance(appearance)
    }

    private fun updateColorButton(color: String) {
        if (displayedColor == color) return
        displayedColor = color
        val tone = IndicatorTone.entries.firstOrNull { it.name == color }
        val label = tone?.let { context.getText(it.label) } ?: color
        colorButton.text = context.getString(R.string.indicator_color_value, label)
        val accent = IndicatorColor.resolve(colorButton, color)?.accent ?: IndicatorTone.DEFAULT.accent(colorButton)
        colorButton.icon = indicatorColorDot(context, accent)
    }
}
