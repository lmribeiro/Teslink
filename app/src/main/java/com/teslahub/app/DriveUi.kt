package com.teslahub.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.widget.*

/** Shared native components and visual tokens for the controller screens. */
object DriveUi {
    fun installTheme(a: Activity) {
        a.setTheme(if (colors(a).dark) R.style.TeslinkDark else R.style.TeslinkLight)
    }
    data class Colors(val dark: Boolean, val bg: Int, val card: Int, val text: Int, val muted: Int,
        val border: Int, val accent: Int, val good: Int, val secondary: Int, val warning: Int, val inactive: Int,
        val accentContainer: Int, val onAccentContainer: Int, val error: Int)
    fun dp(c: Context, n: Int) = (n * c.resources.displayMetrics.density + .5f).toInt()
    fun colors(c: Context): Colors {
        val mode = HubPreferences(c).theme
        val dark = mode == "dark" || mode == "system" && c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        return if (dark) Colors(true, c.getColor(R.color.teslink_dark_background), c.getColor(R.color.teslink_dark_card),
            c.getColor(R.color.teslink_dark_text), c.getColor(R.color.teslink_dark_muted), c.getColor(R.color.teslink_dark_border),
            c.getColor(R.color.teslink_dark_action), c.getColor(R.color.teslink_dark_success), c.getColor(R.color.teslink_dark_surface),
            c.getColor(R.color.teslink_dark_warning), c.getColor(R.color.teslink_inactive),
            c.getColor(R.color.teslink_dark_action_container), c.getColor(R.color.teslink_dark_on_action_container), c.getColor(R.color.teslink_dark_error))
        else Colors(false, c.getColor(R.color.teslink_light_background), c.getColor(R.color.teslink_light_card),
            c.getColor(R.color.teslink_light_text), c.getColor(R.color.teslink_light_muted), c.getColor(R.color.teslink_light_border),
            c.getColor(R.color.teslink_light_action), c.getColor(R.color.teslink_light_success), c.getColor(R.color.teslink_light_surface),
            c.getColor(R.color.teslink_light_warning), c.getColor(R.color.teslink_light_muted),
            c.getColor(R.color.teslink_light_action_container), c.getColor(R.color.teslink_light_on_action_container), c.getColor(R.color.teslink_light_error))
    }
    fun round(c: Context, color: Int, radius: Int = 12, border: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(c, radius).toFloat()
        if (border != null) setStroke(dp(c, 1), border)
    }
    fun interactive(c: Context, color: Int, radius: Int = 12, border: Int? = null): RippleDrawable {
        val p = colors(c)
        val states = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), round(c, color, radius, p.text).apply { setStroke(dp(c, 2), p.text) })
            addState(intArrayOf(), round(c, color, radius, border))
        }
        return RippleDrawable(ColorStateList.valueOf(if (p.dark) 0x24FFFFFF else 0x14000000), states, round(c, Color.WHITE, radius))
    }
    fun text(c: Context, value: String, size: Float = 15f, color: Int = colors(c).text, bold: Boolean = false) = TextView(c).apply {
        text = value; textSize = size; setTextColor(color)
        typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        includeFontPadding = false
        setLineSpacing(dp(c, 2).toFloat(), 1f)
    }
    fun column(c: Context) = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL }
    fun row(c: Context) = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
    fun gap(c: Context, parent: LinearLayout, height: Int = 12) { parent.addView(View(c), LinearLayout.LayoutParams(1, dp(c, height))) }
    fun card(c: Context, parent: LinearLayout): LinearLayout = column(c).apply {
        setPadding(dp(c, 16), dp(c, 16), dp(c, 16), dp(c, 16))
        background = round(c, colors(c).card, 16, colors(c).border)
        parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(c, 12) })
    }
    fun button(c: Context, label: String, primary: Boolean = false, action: () -> Unit): Button {
        return Button(c).apply {
            text = label; isAllCaps = false; textSize = 15f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            minHeight = dp(c, 48); minimumHeight = dp(c, 48)
            stateListAnimator = null; elevation = 0f
            buttonStyle(this, primary)
            setOnClickListener { action() }
        }
    }
    fun buttonStyle(button: Button, primary: Boolean, compact: Boolean = false) {
        val style = primary to compact
        if (button.tag == style) return
        button.tag = style
        val c = button.context
        val p = colors(c)
        button.setTextColor(ColorStateList(arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
            intArrayOf(p.inactive, if (primary) Color.WHITE else p.text)))
        val ripple = interactive(c, if (primary) p.accent else p.secondary, 12)
        button.background = if (compact) InsetDrawable(ripple, 0, dp(c, 5), 0, dp(c, 5)) else ripple
        button.minWidth = dp(c, 64); button.minimumWidth = dp(c, 64)
        button.textSize = if (compact) 14f else 15f
        val horizontal = dp(c, if (compact) 14 else 20)
        button.setPadding(horizontal, dp(c, 8), horizontal, dp(c, 8))
    }
    fun toggle(c: Context, label: String, checked: Boolean, action: (Boolean) -> Unit) = Switch(c).apply {
        val p = colors(c)
        contentDescription = label; isChecked = checked; showText = false
        minHeight = dp(c, 48); minimumHeight = dp(c, 48); minimumWidth = dp(c, 48)
        val width = dp(c, 50)
        val height = dp(c, 26)
        val inset = dp(c, 3)
        val diameter = height - 2 * inset
        switchMinWidth = width; splitTrack = false
        thumbTintList = null; trackTintList = null
        val knob = round(c, Color.WHITE, 10).apply { setSize(diameter, diameter) }
        thumbDrawable = LayerDrawable(arrayOf(knob)).apply {
            setLayerInset(0, inset, inset, inset, inset)
        }
        trackDrawable = round(c, p.secondary, 13).apply {
            setSize(width, height)
            setColor(ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(p.border, p.accent, androidx.core.graphics.ColorUtils.blendARGB(p.card, p.muted, 0.65f))
            ))
        }
        background = interactive(c, Color.TRANSPARENT, 8)
        setOnCheckedChangeListener { _, value -> action(value) }
    }
    fun setting(c: Context, parent: LinearLayout, title: String, detail: String, action: () -> Unit): LinearLayout {
        val row = row(c).apply {
            minimumHeight = dp(c, 76); setPadding(dp(c, 4), dp(c, 10), dp(c, 4), dp(c, 10))
            isClickable = true; isFocusable = true
            background = interactive(c, Color.TRANSPARENT)
            setOnClickListener { action() }
        }
        val copy = column(c).apply { setPadding(0, 0, dp(c, 12), 0) }
        copy.addView(text(c, title, 16f, bold = true))
        copy.addView(text(c, detail, 13f, colors(c).muted))
        row.addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(PremiumUi.icon(c, "chevron", colors(c).muted), LinearLayout.LayoutParams(dp(c, 20), dp(c, 20)))
        parent.addView(row, LinearLayout.LayoutParams(-1, -2)); return row
    }
    fun switchRow(c: Context, parent: LinearLayout, title: String, detail: String, checked: Boolean, change: (Boolean) -> Unit) {
        val row = row(c); val copy = column(c).apply { setPadding(0, 0, dp(c, 16), 0) }
        copy.addView(text(c, title, 16f, bold = true)); copy.addView(text(c, detail, 13f, colors(c).muted))
        row.addView(copy, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(toggle(c, title, checked, change)); row.setPadding(0, dp(c, 12), 0, dp(c, 12))
        parent.addView(row)
    }
    fun choose(a: Activity, title: String, choices: Array<String>, selected: Int, change: (Int) -> Unit) {
        AlertDialog.Builder(a)
            .setTitle(title).setSingleChoiceItems(choices, selected) { dialog, index -> change(index); dialog.dismiss() }
            .setNegativeButton("Cancel", null).show()
    }
}
