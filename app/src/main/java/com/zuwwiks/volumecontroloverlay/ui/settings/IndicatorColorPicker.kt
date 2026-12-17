package com.zuwwiks.volumecontroloverlay.ui.settings

import android.content.Context
import android.content.DialogInterface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.LifecycleOwner
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.zuwwiks.volumecontroloverlay.R
import com.zuwwiks.volumecontroloverlay.settings.IndicatorColorPreference
import com.zuwwiks.volumecontroloverlay.settings.IndicatorTone
import com.zuwwiks.volumecontroloverlay.ui.indicator.IndicatorColor
import com.zuwwiks.volumecontroloverlay.ui.indicator.accent
import com.zuwwiks.volumecontroloverlay.ui.pixels

internal fun indicatorColorDot(context: Context, color: Int): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setSize(context.pixels(18), context.pixels(18))
    setColor(color)
}

internal class IndicatorColorPicker(private val anchor: View, private val owner: LifecycleOwner) {
    private val context = anchor.context

    fun show(current: String, onSelected: (String) -> Unit) {
        val tones = IndicatorTone.entries
        val selected = tones.indexOfFirst { it.name == current }.let { if (it >= 0) it else tones.size }
        val choices = tones.map { context.getString(it.label) } + context.getString(R.string.indicator_color_custom)
        val colors = tones.map { it.accent(anchor) } +
            (IndicatorColor.resolve(anchor, current)?.accent ?: IndicatorTone.PRIMARY.accent(anchor))
        val adapter = object : ArrayAdapter<String>(context, android.R.layout.select_dialog_singlechoice, choices) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View =
                (super.getView(position, convertView, parent) as TextView).apply {
                    compoundDrawablePadding = context.pixels(12)
                    setCompoundDrawablesRelativeWithIntrinsicBounds(
                        indicatorColorDot(context, colors[position]),
                        null,
                        null,
                        null
                    )
                }
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.indicator_color)
            .setSingleChoiceItems(adapter, selected) { dialog, index ->
                dialog.dismiss()
                if (index < tones.size) {
                    onSelected(tones[index].name)
                } else {
                    showCustom(current, onSelected)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .showFor(owner)
    }

    private fun showCustom(current: String, onSelected: (String) -> Unit) {
        val input = TextInputEditText(context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            setSingleLine()
            setText(IndicatorColorPreference.customCode(current))
        }
        val field = TextInputLayout(context).apply {
            hint = context.getString(R.string.indicator_color_hex)
            addView(input)
        }
        val content = LinearLayout(context).apply {
            setPadding(context.pixels(24), context.pixels(12), context.pixels(24), 0)
            addView(
                field,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.indicator_color_custom)
            .setView(content)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.apply_settings, null)
            .showFor(owner)
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val chosen = IndicatorColorPreference.customCode(input.text.toString())
            if (chosen == null) {
                field.error = context.getString(R.string.indicator_color_invalid)
            } else {
                onSelected(chosen)
                dialog.dismiss()
            }
        }
    }
}
