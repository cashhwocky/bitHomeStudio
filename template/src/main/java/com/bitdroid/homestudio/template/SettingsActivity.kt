package com.bitdroid.homestudio.template

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/** Every generated launcher's own settings. Changes apply when you go back home. */
class SettingsActivity : Activity() {

    private lateinit var d: Design
    private var dark = true
    private var scrollY = 0
    private var scroll: ScrollView? = null

    private val bg get() = if (dark) 0xFF111114.toInt() else 0xFFF6F4FA.toInt()
    private val cardBg get() = if (dark) 0xFF1D1D23.toInt() else Color.WHITE
    private val fg get() = if (dark) Color.WHITE else 0xFF1C1B1F.toInt()
    private val fg2 get() = if (dark) 0xFFA9A7B0.toInt() else 0xFF5F5C66.toInt()
    private val accent get() = if (Color.luminance(d.accent) < 0.08f && dark) 0xFFB39DDB.toInt() else d.accent

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        @Suppress("DEPRECATION")
        window.statusBarColor = if (dark) 0xFF111114.toInt() else 0xFFF6F4FA.toInt()
        build()
    }

    private fun change(key: String, value: Any) {
        Overrides.put(this, key, value)
        build()
    }

    private fun build() {
        scrollY = scroll?.scrollY ?: 0
        d = Design.load(this)
        val sv = ScrollView(this).apply { setBackgroundColor(bg); fitsSystemWindows = true; isVerticalScrollBarEnabled = false }
        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(40))
        }
        list.addView(TextView(this).apply {
            text = "Settings"
            setTextColor(fg); setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(8), dp(8), 0, 0)
        })
        list.addView(TextView(this).apply {
            text = d.name
            setTextColor(fg2); setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(8), dp(2), 0, dp(18))
        })

        section(list, "Look").apply {
            choice(this, "Text", "textColor", listOf("#FFFFFFFF" to "Light", "#FF1C1B1F" to "Dark"),
                if (d.darkText) "#FF1C1B1F" else "#FFFFFFFF")
            choice(this, "Accent color", "accent", ACCENTS, hex(d.accent))
            choice(this, "Font", "font", FONTS, d.font)
            choice(this, "Background", "bgType", listOf("wallpaper" to "Wallpaper", "color" to "Solid color", "gradient" to "Gradient"), d.bgType)
            if (d.bgType != "wallpaper") choice(this, "Background color", "color1", BGS, hex(d.color1))
            if (d.bgType == "gradient") choice(this, "Second color", "color2", BGS + ACCENTS, hex(d.color2))
            seek(this, "Darken wallpaper", "dim", 0, 80, d.dim, "%")
            toggle(this, "Hide status bar", "hideStatusBar", d.hideStatusBar)
        }

        section(list, "Clock").apply {
            choice(this, "Style", "clockStyle", listOf("big" to "Big", "stacked" to "Stacked", "split" to "Split",
                "analog" to "Analog", "minimal" to "Minimal", "none" to "None"), d.clockStyle)
            seek(this, "Size", "clockSize", 40, 130, d.clockSize, "")
            choice(this, "Position", "clockPosition", listOf("top" to "Top", "center" to "Middle"), d.clockPosition)
            choice(this, "Alignment", "clockAlign", listOf("center" to "Centered", "start" to "Left"), d.clockAlign)
            toggle(this, "Accent-colored clock", "clockAccent", d.clockAccent)
            toggle(this, "24-hour time", "use24h", d.use24h)
            toggle(this, "Show date", "showDate", d.showDate)
        }

        section(list, "Home screen").apply {
            seek(this, "Columns", "columns", 3, 6, d.columns, "")
            seek(this, "Rows", "rows", 3, 7, d.rows, "")
            seek(this, "Pages", "pages", 1, 3, d.pages, "")
            toggle(this, "Page dots", "pageDots", d.pageDots)
            choice(this, "Search bar", "searchBar", listOf("none" to "None", "top" to "Top", "bottom" to "Above dock"), d.searchBar)
        }

        section(list, "Icons").apply {
            choice(this, "Shape", "iconShape", listOf("circle" to "Circle", "squircle" to "Squircle", "rounded" to "Rounded",
                "square" to "Square", "teardrop" to "Teardrop", "original" to "App's own"), d.iconShape)
            choice(this, "Style", "iconTheme", listOf("original" to "Full color", "mono" to "Themed", "bubble" to "Bubble"), d.iconTheme)
            seek(this, "Icon size", "iconSize", 36, 80, d.iconSize, "")
            toggle(this, "App names", "labels", d.labels)
            seek(this, "Name size", "labelSize", 9, 16, d.labelSize, "")
        }

        section(list, "Dock").apply {
            choice(this, "Style", "dockStyle", listOf("pill" to "Pill", "glass" to "Glass", "flat" to "Flat", "none" to "No dock"), d.dockStyle)
            seek(this, "Slots", "dockCount", 3, 6, d.dockCount, "")
        }

        section(list, "App drawer").apply {
            choice(this, "Layout", "drawerStyle", listOf("grid" to "Grid", "list" to "List"), d.drawerStyle)
            seek(this, "Columns", "drawerColumns", 3, 6, d.drawerColumns, "")
            seek(this, "Background", "drawerOpacity", 40, 100, d.drawerOpacity, "%")
            toggle(this, "Open keyboard automatically", "drawerKeyboard", d.drawerKeyboard)
        }

        section(list, "Gestures").apply {
            info(this, "Swipe up", "Open app drawer")
            info(this, "Swipe left / right", "Change page")
            choice(this, "Swipe down", "swipeDown", listOf("notifications" to "Notifications", "search" to "Search apps", "none" to "Nothing"), d.swipeDown)
        }

        section(list, "More").apply {
            action(this, "Reset home layout", "Put apps back where the design had them") {
                LayoutStore(this@SettingsActivity, d).resetLayout()
                Overrides.bump(this@SettingsActivity)
                toast("Home layout reset")
            }
            action(this, "Reset all settings", "Back to the look you built in bitHome Studio") {
                AlertDialog.Builder(this@SettingsActivity, dialogTheme())
                    .setTitle("Reset all settings?")
                    .setMessage("Your app layout stays. Everything else goes back to the Studio design.")
                    .setPositiveButton("Reset") { _, _ -> Overrides.clear(this@SettingsActivity); build(); toast("Settings reset") }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            action(this, "Default home app", "Switch which launcher your phone uses") {
                try { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) } catch (_: Exception) {}
            }
            info(this, "Made with bitHome Studio", "by Alex Desrosier")
        }

        sv.addView(list)
        setContentView(sv)
        scroll = sv
        sv.post { sv.scrollTo(0, scrollY) }
    }

    // ---------------------------------------------------------------- rows

    private fun section(list: LinearLayout, title: String): LinearLayout {
        list.addView(TextView(this).apply {
            text = title
            setTextColor(accent); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(12), dp(18), 0, dp(8))
        })
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(cardBg) }
            setPadding(0, dp(6), 0, dp(6))
        }
        list.addView(card)
        return card
    }

    private fun row(card: LinearLayout, title: String, subtitle: String?, end: View?, onClick: (() -> Unit)?): LinearLayout {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(14), dp(16), dp(14))
            minimumHeight = dp(60)
            if (onClick != null) {
                isClickable = true
                val out = TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
                setBackgroundResource(out.resourceId)
                setOnClickListener { onClick() }
            }
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(this).apply {
            text = title; setTextColor(fg); setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        })
        if (subtitle != null) texts.addView(TextView(this).apply {
            text = subtitle; setTextColor(fg2); setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        })
        r.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        if (end != null) r.addView(end)
        card.addView(r)
        return r
    }

    private fun toggle(card: LinearLayout, title: String, key: String, value: Boolean) {
        val sw = Switch(this).apply {
            isChecked = value
            thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(accent, if (dark) 0xFF8E8C94.toInt() else 0xFFFFFFFF.toInt()))
            trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf((accent and 0x00FFFFFF) or 0x80000000.toInt(), if (dark) 0xFF3A3940.toInt() else 0xFFC9C6CF.toInt()))
            setOnCheckedChangeListener { _, on -> Overrides.put(this@SettingsActivity, key, on) }
        }
        row(card, title, null, sw) { sw.toggle() }
    }

    private fun choice(card: LinearLayout, title: String, key: String, options: List<Pair<String, String>>, current: String) {
        val label = options.firstOrNull { it.first.equals(current, ignoreCase = true) }?.second ?: "Custom"
        row(card, title, label, null) {
            val idx = options.indexOfFirst { it.first.equals(current, ignoreCase = true) }
            AlertDialog.Builder(this, dialogTheme())
                .setTitle(title)
                .setSingleChoiceItems(options.map { it.second }.toTypedArray(), idx) { dlg, which ->
                    dlg.dismiss()
                    change(key, options[which].first)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun seek(card: LinearLayout, title: String, key: String, min: Int, max: Int, value: Int, suffix: String) {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(16), dp(10))
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        head.addView(TextView(this).apply { text = title; setTextColor(fg); setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f) },
            LinearLayout.LayoutParams(0, -2, 1f))
        val valueText = TextView(this).apply {
            text = "$value$suffix"; setTextColor(accent); setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        head.addView(valueText)
        wrap.addView(head)
        wrap.addView(SeekBar(this).apply {
            this.max = max - min
            progress = value.coerceIn(min, max) - min
            progressTintList = ColorStateList.valueOf(accent)
            thumbTintList = ColorStateList.valueOf(accent)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { valueText.text = "${p + min}$suffix" }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {
                    Overrides.put(this@SettingsActivity, key, (s?.progress ?: 0) + min)
                }
            })
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        card.addView(wrap)
    }

    private fun action(card: LinearLayout, title: String, subtitle: String, onClick: () -> Unit) {
        row(card, title, subtitle, null, onClick)
    }

    private fun info(card: LinearLayout, title: String, subtitle: String) {
        row(card, title, subtitle, null, null)
    }

    private fun dialogTheme() =
        if (dark) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun hex(c: Int) = String.format("#%08X", c)

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        private val ACCENTS = listOf(
            "#FF7C4DFF" to "Violet", "#FF6750A4" to "Purple", "#FF2962FF" to "Blue", "#FF80D8FF" to "Sky",
            "#FF00897B" to "Teal", "#FF00E676" to "Mint", "#FF43A047" to "Green", "#FFF9A825" to "Yellow",
            "#FFFFB74D" to "Amber", "#FFFF7043" to "Orange", "#FFE53935" to "Red", "#FFD81B60" to "Pink",
            "#FFB23A48" to "Wine", "#FF8D6E63" to "Brown", "#FF90CAF9" to "Ice", "#FFFFFFFF" to "White",
        )
        private val BGS = listOf(
            "#FF000000" to "Black", "#FF1B1B2F" to "Midnight", "#FF0F172A" to "Navy", "#FF1A1033" to "Deep purple",
            "#FF263238" to "Slate", "#FFF4F1EA" to "Paper", "#FFE8EAF6" to "Lavender", "#FFFFFFFF" to "White",
        )
        private val FONTS = listOf(
            "sans-serif" to "Default", "sans-serif-light" to "Light", "sans-serif-medium" to "Medium",
            "sans-serif-black" to "Heavy", "sans-serif-condensed" to "Condensed", "serif" to "Serif",
            "monospace" to "Mono", "casual" to "Casual", "cursive" to "Cursive",
        )
    }
}
