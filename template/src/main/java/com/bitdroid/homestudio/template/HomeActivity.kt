package com.bitdroid.homestudio.template

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsetsController
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

class HomeActivity : Activity() {

    private class App(val label: String, val pkg: String, val cls: String, val info: ResolveInfo)

    private lateinit var d: Design
    private lateinit var root: FrameLayout
    private lateinit var home: LinearLayout
    private lateinit var homeGrid: LinearLayout
    private lateinit var dock: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var search: EditText
    private lateinit var drawerList: AbsListView
    private lateinit var gestures: GestureDetector

    private var apps: List<App> = emptyList()
    private var filtered: List<App> = emptyList()
    private val iconCache = HashMap<String, Drawable>()

    private val drawerAdapter = object : BaseAdapter() {
        override fun getCount() = filtered.size
        override fun getItem(p: Int) = filtered[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convertView: View?, parent: ViewGroup?): View =
            if (d.drawerStyle == "list") listRow(filtered[p]) else appCell(filtered[p], drawerTextColor())
    }

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { loadApps() }
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        d = Design.load(this)
        setupWindow()

        root = FrameLayout(this)
        when (d.bgType) {
            "color" -> root.setBackgroundColor(d.color1)
            "gradient" -> root.background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(d.color1, d.color2)
            )
        }
        home = buildHome()
        drawer = buildDrawer()
        root.addView(home, FrameLayout.LayoutParams(-1, -1))
        root.addView(drawer, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)

        @Suppress("DEPRECATION")
        root.setOnApplyWindowInsetsListener { _, ins ->
            val top = ins.systemWindowInsetTop
            val bottom = ins.systemWindowInsetBottom
            home.setPadding(dp(20), top + dp(24), dp(20), bottom + dp(12))
            drawer.setPadding(dp(16), top + dp(16), dp(16), bottom + dp(8))
            ins
        }

        gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (abs(vy) < abs(vx) || abs(vy) < 800) return false
                if (vy < 0 && drawer.visibility != View.VISIBLE) { openDrawer(); return true }
                if (vy > 0 && drawer.visibility == View.VISIBLE && !drawerList.canScrollVertically(-1)) {
                    closeDrawer(); return true
                }
                return false
            }
        })

        val f = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(pkgReceiver, f, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(pkgReceiver, f)

        loadApps()
    }

    override fun onDestroy() {
        try { unregisterReceiver(pkgReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (drawer.visibility == View.VISIBLE) closeDrawer()   // Home button closes the drawer
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        gestures.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (drawer.visibility == View.VISIBLE) closeDrawer()
        // A launcher never closes itself on back.
    }

    // ---------------------------------------------------------------- window

    @Suppress("DEPRECATION")
    private fun setupWindow() {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            val light = if (d.darkText)
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            else 0
            window.insetsController?.setSystemBarsAppearance(
                light,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        } else {
            var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            if (d.darkText) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            window.decorView.systemUiVisibility = flags
        }
    }

    // ---------------------------------------------------------------- home screen

    private fun buildHome(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val gravity = if (d.clockAlign == "start") Gravity.START else Gravity.CENTER_HORIZONTAL

        val clockBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            this.gravity = gravity
        }
        val hh = if (d.use24h) "HH" else "h"
        when (d.clockStyle) {
            "big" -> clockBox.addView(clock("$hh:mm", d.clockSize.toFloat(), "sans-serif-light"))
            "stacked" -> {
                clockBox.addView(clock(if (d.use24h) "HH" else "hh", d.clockSize.toFloat(), "sans-serif-black"))
                clockBox.addView(clock("mm", d.clockSize.toFloat(), "sans-serif-black").apply {
                    setTextColor(d.accent)
                    setPadding(0, -dp(d.clockSize / 4), 0, 0)
                })
            }
            "minimal" -> clockBox.addView(clock("$hh:mm", 32f, "sans-serif-medium"))
        }
        if (d.showDate) {
            clockBox.addView(clock("EEEE, MMMM d", 16f, "sans-serif-medium").apply { alpha = 0.85f })
        }
        col.addView(clockBox, LinearLayout.LayoutParams(-1, -2))

        col.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f))

        homeGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(homeGrid, LinearLayout.LayoutParams(-1, -2))

        dock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            this.gravity = Gravity.CENTER
            when (d.dockStyle) {
                "pill" -> {
                    background = GradientDrawable().apply {
                        cornerRadius = dp(40).toFloat()
                        setColor(if (d.darkText) 0x22000000 else 0x33FFFFFF)
                    }
                    setPadding(dp(8), dp(10), dp(8), dp(10))
                }
                "flat" -> setPadding(0, dp(10), 0, dp(4))
            }
        }
        if (d.dockStyle != "none") {
            col.addView(dock, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
        }

        // Handle that opens the app drawer.
        val handle = View(this).apply {
            background = GradientDrawable().apply { cornerRadius = dp(3).toFloat(); setColor(d.textColor) }
            alpha = 0.5f
            setOnClickListener { openDrawer() }
        }
        col.addView(handle, LinearLayout.LayoutParams(dp(40), dp(5)).apply {
            this.gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(14)
        })
        return col
    }

    private fun clock(format: String, sizeSp: Float, family: String) = TextClock(this).apply {
        format12Hour = format
        format24Hour = format
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = Typeface.create(family, Typeface.NORMAL)
        setTextColor(d.textColor)
        includeFontPadding = false
        if (!d.darkText) setShadowLayer(8f, 0f, 2f, 0x55000000)
    }

    private fun fillHome() {
        homeGrid.removeAllViews()
        val byPkg = apps.associateBy { it.pkg }
        val home = d.homeApps.mapNotNull { byPkg[it] }
        home.chunked(d.columns).forEach { row ->
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.forEach { r.addView(appCell(it, d.textColor), LinearLayout.LayoutParams(0, -2, 1f)) }
            repeat(d.columns - row.size) { r.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f)) }
            homeGrid.addView(r, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        }
        dock.removeAllViews()
        d.dockApps.mapNotNull { byPkg[it] }.forEach {
            dock.addView(appCell(it, d.textColor, showLabel = false), LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    // ---------------------------------------------------------------- drawer

    private fun drawerTextColor() = if (d.darkText) 0xFF1C1B1F.toInt() else Color.WHITE

    private fun buildDrawer(): LinearLayout {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor(if (d.darkText) 0xF2F4F2F7.toInt() else 0xF0121216.toInt())
            isClickable = true
        }
        search = EditText(this).apply {
            hint = "Search apps"
            setSingleLine()
            setTextColor(drawerTextColor())
            setHintTextColor((drawerTextColor() and 0x00FFFFFF) or 0x88000000.toInt())
            background = GradientDrawable().apply {
                cornerRadius = dp(28).toFloat()
                setColor(if (d.darkText) 0x14000000 else 0x1FFFFFFF)
            }
            setPadding(dp(20), dp(14), dp(20), dp(14))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { filter(s?.toString() ?: "") }
            })
            setOnEditorActionListener { _, _, _ -> filtered.firstOrNull()?.let { launch(it) }; true }
        }
        col.addView(search, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        drawerList = if (d.drawerStyle == "list") ListView(this).apply {
            divider = null
        } else GridView(this).apply {
            numColumns = d.columns
            verticalSpacing = dp(16)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
        }
        drawerList.isVerticalScrollBarEnabled = false
        drawerList.selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        drawerList.adapter = drawerAdapter
        col.addView(drawerList, LinearLayout.LayoutParams(-1, 0, 1f))
        return col
    }

    private fun filter(q: String) {
        filtered = if (q.isBlank()) apps else apps.filter { it.label.contains(q.trim(), ignoreCase = true) }
        drawerAdapter.notifyDataSetChanged()
    }

    private fun openDrawer() {
        if (drawer.visibility == View.VISIBLE) return
        drawer.visibility = View.VISIBLE
        drawer.alpha = 0f
        drawer.translationY = root.height * 0.15f
        drawer.animate().alpha(1f).translationY(0f).setDuration(220).start()
    }

    private fun closeDrawer() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(search.windowToken, 0)
        drawer.animate().alpha(0f).translationY(root.height * 0.15f).setDuration(180).withEndAction {
            drawer.visibility = View.GONE
            search.setText("")
            drawerList.setSelection(0)
        }.start()
    }

    // ---------------------------------------------------------------- apps

    private fun loadApps() {
        Thread {
            val pm = packageManager
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val list = pm.queryIntentActivities(i, 0)
                .filter { it.activityInfo.packageName != packageName }
                .map { App(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name, it) }
                .sortedBy { it.label.lowercase() }
            runOnUiThread {
                apps = list
                filter(if (::search.isInitialized) search.text.toString() else "")
                fillHome()
            }
        }.start()
    }

    private fun launch(a: App) {
        try {
            startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setClassName(a.pkg, a.cls)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            )
        } catch (e: Exception) {
            Toast.makeText(this, "Couldn't open ${a.label}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun appInfo(a: App) {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {}
    }

    private fun appCell(a: App, textColor: Int, showLabel: Boolean = d.labels): View {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(2), dp(4), dp(2), dp(4))
            setOnClickListener { launch(a) }
            setOnLongClickListener { appInfo(a); true }
        }
        val img = ImageView(this).apply { setImageDrawable(icon(a)) }
        cell.addView(img, LinearLayout.LayoutParams(dp(d.iconSize), dp(d.iconSize)))
        if (showLabel) {
            cell.addView(TextView(this).apply {
                text = a.label
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                if (Color.luminance(textColor) > 0.5f) setShadowLayer(6f, 0f, 1f, 0x88000000.toInt())
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        }
        return cell
    }

    private fun listRow(a: App): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(10))
            setOnClickListener { launch(a) }
            setOnLongClickListener { appInfo(a); true }
        }
        row.addView(ImageView(this).apply { setImageDrawable(icon(a)) }, LinearLayout.LayoutParams(dp(42), dp(42)))
        row.addView(TextView(this).apply {
            text = a.label
            setTextColor(drawerTextColor())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(16) })
        return row
    }

    // ---------------------------------------------------------------- icons

    private fun icon(a: App): Drawable = iconCache.getOrPut("${a.pkg}/${a.cls}") {
        val raw = try { a.info.loadIcon(packageManager) } catch (e: Exception) { packageManager.defaultActivityIcon }
        shaped(raw, dp(d.iconSize))
    }

    private fun shaped(dr: Drawable, size: Int): Drawable {
        if (size <= 0) return dr
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.clipPath(shapePath(size.toFloat()))
        if (dr is AdaptiveIconDrawable) {
            val inset = (size * 0.25f).toInt()
            dr.background?.let { it.setBounds(-inset, -inset, size + inset, size + inset); it.draw(c) }
            dr.foreground?.let { it.setBounds(-inset, -inset, size + inset, size + inset); it.draw(c) }
        } else {
            dr.setBounds(0, 0, size, size)
            dr.draw(c)
        }
        return BitmapDrawable(resources, bmp)
    }

    private fun shapePath(s: Float): Path = Path().apply {
        when (d.iconShape) {
            "square" -> addRect(0f, 0f, s, s, Path.Direction.CW)
            "rounded" -> addRoundRect(0f, 0f, s, s, s * 0.22f, s * 0.22f, Path.Direction.CW)
            "squircle" -> {
                // Superellipse |x|^4 + |y|^4 = 1
                val r = s / 2f
                for (i in 0..120) {
                    val t = Math.toRadians(i * 3.0)
                    val ct = cos(t); val st = sin(t)
                    val x = r + r * Math.signum(ct) * abs(ct).pow(0.5)
                    val y = r + r * Math.signum(st) * abs(st).pow(0.5)
                    if (i == 0) moveTo(x.toFloat(), y.toFloat()) else lineTo(x.toFloat(), y.toFloat())
                }
                close()
            }
            else -> addCircle(s / 2f, s / 2f, s / 2f, Path.Direction.CW)
        }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
}
