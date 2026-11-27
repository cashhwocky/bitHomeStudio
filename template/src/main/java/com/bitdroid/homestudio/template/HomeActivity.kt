package com.bitdroid.homestudio.template

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.Log
import android.util.TypedValue
import android.view.DragEvent
import android.view.GestureDetector
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import kotlin.math.abs
import kotlin.system.exitProcess

class HomeActivity : Activity() {

    private class App(val label: String, val pkg: String, val cls: String, val info: ResolveInfo)

    private lateinit var d: Design
    private lateinit var store: LayoutStore
    private lateinit var icons: Icons
    private lateinit var root: FrameLayout
    private lateinit var homeCol: LinearLayout
    private lateinit var pagerFrame: FrameLayout
    private lateinit var dots: LinearLayout
    private lateinit var dockRow: LinearLayout
    private lateinit var editBar: LinearLayout
    private lateinit var drawer: LinearLayout
    private lateinit var search: EditText
    private lateinit var drawerList: AbsListView
    private var gestures: GestureDetector? = null
    private var started = false
    private var settingsVer = -1

    private val pageViews = ArrayList<LinearLayout>()
    private val cells = ArrayList<FrameLayout>()
    private var page = 0
    private var editMode = false
    private var apps: Map<String, App> = emptyMap()
    private var sorted: List<App> = emptyList()
    private var filtered: List<App> = emptyList()
    private val iconCache = HashMap<String, Drawable>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var edgeFlip: Runnable? = null

    private val drawerAdapter = object : BaseAdapter() {
        override fun getCount() = filtered.size
        override fun getItem(p: Int): Any = filtered[p]
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convertView: View?, parent: ViewGroup?): View =
            if (d.drawerStyle == "list") drawerRow(filtered[p]) else appView(filtered[p], null, true, drawerText())
    }

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { loadApps() }
    }

    // ================================================================ lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val crashPrefs = getSharedPreferences("crash", 0)
        val last = crashPrefs.getString("trace", null)
        if (last != null) {
            crashPrefs.edit().remove("trace").apply()
            showCrash(last)
            return
        }
        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            try {
                getSharedPreferences("crash", 0).edit().putString("trace", Log.getStackTraceString(e)).commit()
            } catch (_: Throwable) {}
            android.os.Process.killProcess(android.os.Process.myPid())
            exitProcess(10)
        }
        try {
            start()
            started = true
        } catch (t: Throwable) {
            showCrash(Log.getStackTraceString(t))
        }
    }

    /** If anything goes wrong, show it instead of a black screen. */
    private fun showCrash(trace: String) {
        val sv = ScrollView(this).apply { setBackgroundColor(Color.BLACK) }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(56), dp(24), dp(32))
        }
        col.addView(TextView(this).apply {
            text = "This launcher hit an error"
            setTextColor(Color.WHITE); setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        })
        col.addView(TextView(this).apply {
            text = "Screenshot this screen and send it so it can be fixed."
            setTextColor(0xFFBBBBBB.toInt()); setPadding(0, dp(8), 0, dp(16))
        })
        col.addView(Button(this).apply {
            text = "Try again"
            setOnClickListener { recreate() }
        })
        col.addView(Button(this).apply {
            text = "Pick another launcher"
            setOnClickListener {
                try { startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
            }
        })
        col.addView(TextView(this).apply {
            text = trace
            setTextColor(0xFFFF8A80.toInt())
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextIsSelectable(true)
            setPadding(0, dp(16), 0, 0)
        })
        sv.addView(col)
        setContentView(sv)
    }

    private fun start() {
        settingsVer = Overrides.version(this)
        d = Design.load(this)
        store = LayoutStore(this, d)
        icons = Icons(resources, d)
        setupWindow()

        root = FrameLayout(this)
        val bg = View(this)
        when (d.bgType) {
            "color" -> bg.setBackgroundColor(d.color1)
            "gradient" -> bg.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(d.color1, d.color2))
        }
        root.addView(bg, FrameLayout.LayoutParams(-1, -1))
        if (d.dim > 0) {
            root.addView(View(this).apply { setBackgroundColor(Color.argb(d.dim * 255 / 100, 0, 0, 0)) },
                FrameLayout.LayoutParams(-1, -1))
        }

        homeCol = buildHome()
        root.addView(homeCol, FrameLayout.LayoutParams(-1, -1))
        root.addView(edgeZone(-1), FrameLayout.LayoutParams(dp(24), -1, Gravity.START))
        root.addView(edgeZone(1), FrameLayout.LayoutParams(dp(24), -1, Gravity.END))
        editBar = buildEditBar()
        root.addView(editBar, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        drawer = buildDrawer()
        root.addView(drawer, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)

        @Suppress("DEPRECATION")
        root.setOnApplyWindowInsetsListener { _, ins ->
            val top = if (d.hideStatusBar) dp(12) else ins.systemWindowInsetTop
            val bottom = ins.systemWindowInsetBottom
            homeCol.setPadding(dp(14), top + dp(16), dp(14), bottom + dp(10))
            editBar.setPadding(dp(14), top + dp(6), dp(14), dp(6))
            drawer.setPadding(dp(16), top + dp(16), dp(16), bottom + dp(8))
            ins
        }
        if (d.hideStatusBar) root.post { hideStatusBar() }

        pagerFrame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> placePages(false) }

        gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (drawer.visibility == View.VISIBLE) {
                    if (vy > 800 && abs(vy) > abs(vx) && !drawerList.canScrollVertically(-1)) { closeDrawer(); return true }
                    return false
                }
                if (abs(vy) > abs(vx)) {
                    if (editMode || abs(vy) < 800) return false
                    if (vy < 0) openDrawer(false) else swipeDown()
                    return true
                }
                if (abs(vx) < 800) return false
                if (vx < 0) showPage(page + 1) else showPage(page - 1)
                return true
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

    override fun onResume() {
        super.onResume()
        // Came back from Settings with changes: rebuild with the new look.
        if (started && Overrides.version(this) != settingsVer) recreate()
    }

    private fun openSettings() {
        if (editMode) exitEdit()
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    override fun onDestroy() {
        if (started) try { unregisterReceiver(pkgReceiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!started) return
        if (drawer.visibility == View.VISIBLE) closeDrawer()
        if (editMode) exitEdit()
        showPage(0)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        gestures?.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!started) return
        when {
            drawer.visibility == View.VISIBLE -> closeDrawer()
            editMode -> exitEdit()
        }
    }

    // ================================================================ window

    @Suppress("DEPRECATION")
    private fun setupWindow() {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            var flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            if (d.darkText) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            window.decorView.systemUiVisibility = flags
        }
    }

    @Suppress("DEPRECATION")
    private fun hideStatusBar() {
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.statusBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!started || !hasFocus) return
        if (Build.VERSION.SDK_INT >= 30) {
            val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (d.darkText) mask else 0, mask)
        }
        if (d.hideStatusBar) hideStatusBar()
    }

    // ================================================================ home

    private fun tf(bold: Boolean = false): Typeface = Typeface.create(d.font, if (bold) Typeface.BOLD else Typeface.NORMAL)

    private fun buildHome(): LinearLayout {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (d.searchBar == "top") col.addView(searchPill(), LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })

        val centered = d.clockPosition == "center"
        val clock = buildClock()
        if (clock != null) {
            if (centered) col.addView(View(this), LinearLayout.LayoutParams(-1, 0, 0.55f))
            col.addView(clock, LinearLayout.LayoutParams(-1, -2))
        }

        pagerFrame = FrameLayout(this).apply { clipChildren = true }
        col.addView(pagerFrame, LinearLayout.LayoutParams(-1, 0, if (centered) 1.45f else 1f).apply { topMargin = dp(10) })
        for (p in 0 until d.pages) {
            val pv = buildPage(p)
            pageViews.add(pv)
            pagerFrame.addView(pv, FrameLayout.LayoutParams(-1, -1))
        }

        dots = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        if (d.pages > 1 && d.pageDots) {
            for (i in 0 until d.pages) dots.addView(View(this), LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                marginStart = dp(4); marginEnd = dp(4)
            })
            col.addView(dots, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4); bottomMargin = dp(4) })
            updateDots()
        }

        if (d.searchBar == "bottom") col.addView(searchPill(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        dockRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            when (d.dockStyle) {
                "pill" -> {
                    background = GradientDrawable().apply {
                        cornerRadius = dp(40).toFloat()
                        setColor(if (d.darkText) 0x22000000 else 0x33FFFFFF)
                    }
                    setPadding(dp(6), dp(8), dp(6), dp(8))
                }
                "glass" -> {
                    background = GradientDrawable().apply {
                        cornerRadius = dp(30).toFloat()
                        setColor(if (d.darkText) 0x55FFFFFF else 0x2EFFFFFF)
                        setStroke(dp(1), if (d.darkText) 0x22000000 else 0x55FFFFFF)
                    }
                    setPadding(dp(6), dp(10), dp(6), dp(10))
                }
                "flat" -> setPadding(0, dp(8), 0, dp(2))
            }
        }
        for (k in 0 until d.dockCount) {
            dockRow.addView(makeCell("d:$k"), LinearLayout.LayoutParams(0, dp(d.iconSize + 12), 1f))
        }
        if (d.dockStyle != "none") col.addView(dockRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        val handle = View(this).apply {
            background = GradientDrawable().apply { cornerRadius = dp(3).toFloat(); setColor(d.textColor) }
            alpha = 0.45f
            setOnClickListener { openDrawer(false) }
        }
        col.addView(handle, LinearLayout.LayoutParams(dp(40), dp(5)).apply {
            gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(12)
        })
        return col
    }

    private fun buildPage(p: Int): LinearLayout {
        val pageView = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (r in 0 until d.rows) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (c in 0 until d.columns) {
                row.addView(makeCell("h:$p:${r * d.columns + c}"), LinearLayout.LayoutParams(0, -1, 1f))
            }
            pageView.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        return pageView
    }

    private fun makeCell(slot: String): FrameLayout {
        val cell = FrameLayout(this)
        cell.tag = slot
        cell.setOnDragListener(dropListener)
        cell.setOnLongClickListener {
            if (store.get(slot) == null) { enterEdit(); true } else false
        }
        cells.add(cell)
        return cell
    }

    /** Puts every app in its cell. */
    private fun fillCells() {
        for (cell in cells) {
            cell.removeAllViews()
            val slot = cell.tag as String
            val app = store.get(slot)?.let { apps[it] }
            if (app != null) {
                val label = slot.startsWith("h:") && d.labels
                cell.addView(appView(app, slot, label, d.textColor), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            }
            cellBg(cell)
        }
    }

    private fun cellBg(cell: View) {
        cell.background = if (editMode) GradientDrawable().apply {
            cornerRadius = dp(16).toFloat()
            setStroke(dp(1), (d.textColor and 0x00FFFFFF) or 0x55000000, dp(6).toFloat(), dp(4).toFloat())
        } else null
    }

    private fun placePages(animate: Boolean) {
        val w = pagerFrame.width.toFloat()
        if (w <= 0f) return
        pageViews.forEachIndexed { i, v ->
            val x = (i - page) * w
            if (animate) v.animate().translationX(x).setDuration(240).start() else v.translationX = x
        }
    }

    private fun showPage(n: Int) {
        if (n < 0 || n >= pageViews.size || n == page) return
        page = n
        placePages(true)
        updateDots()
    }

    private fun updateDots() {
        for (i in 0 until dots.childCount) {
            dots.getChildAt(i).background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (i == page) d.textColor else (d.textColor and 0x00FFFFFF) or 0x55000000)
            }
        }
    }

    // ---- clock

    private fun buildClock(): View? {
        if (d.clockStyle == "none" && !d.showDate) return null
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = if (d.clockAlign == "start") Gravity.START else Gravity.CENTER_HORIZONTAL
            setPadding(dp(6), 0, dp(6), 0)
        }
        val color = if (d.clockAccent) d.accent else d.textColor
        val hh = if (d.use24h) "HH" else "h"
        val size = d.clockSize.toFloat()
        when (d.clockStyle) {
            "big" -> box.addView(clockText("$hh:mm", size, color, tf()))
            "stacked" -> {
                box.addView(clockText(if (d.use24h) "HH" else "hh", size, color, tf(true)))
                box.addView(clockText("mm", size, d.accent, tf(true)).apply { setPadding(0, -dp(d.clockSize / 4), 0, 0) })
            }
            "minimal" -> box.addView(clockText("$hh:mm", 30f, color, tf(true)))
            "analog" -> {
                val face = (d.textColor and 0x00FFFFFF) or 0x26000000
                box.addView(AnalogClockView(this, face, color, d.accent),
                    LinearLayout.LayoutParams(dp(d.clockSize * 2), dp(d.clockSize * 2)).apply { bottomMargin = dp(8) })
            }
            "split" -> {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                row.addView(clockText("$hh:mm", size, color, tf(true)))
                val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
                right.addView(clockText("EEEE", 16f, d.accent, tf(true)))
                right.addView(clockText("MMMM d", 16f, d.textColor, tf()))
                row.addView(right)
                box.addView(row)
            }
        }
        if (d.showDate && d.clockStyle != "split") {
            box.addView(clockText("EEEE, MMMM d", 16f, d.textColor, tf()).apply { alpha = 0.85f })
        }
        return box
    }

    private fun clockText(format: String, sizeSp: Float, color: Int, face: Typeface) = TextClock(this).apply {
        format12Hour = format
        format24Hour = format
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        typeface = face
        setTextColor(color)
        includeFontPadding = false
        if (!d.darkText) setShadowLayer(8f, 0f, 2f, 0x55000000)
    }

    private fun searchPill(): View = TextView(this).apply {
        text = "Search apps"
        setTextColor((d.textColor and 0x00FFFFFF) or 0xCC000000.toInt())
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        typeface = tf()
        background = GradientDrawable().apply {
            cornerRadius = dp(28).toFloat()
            setColor(if (d.darkText) 0x1A000000 else 0x2EFFFFFF)
        }
        setPadding(dp(20), dp(14), dp(20), dp(14))
        setOnClickListener { openDrawer(true) }
    }

    // ================================================================ edit mode + drag and drop

    private fun buildEditBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setBackgroundColor(0xCC000000.toInt())
        }
        fun chip(label: String, tag: String?, onClick: (() -> Unit)?): TextView = TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            maxLines = 1
            background = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(0x33FFFFFF) }
            setPadding(dp(11), dp(10), dp(11), dp(10))
            if (tag != null) { this.tag = tag; setOnDragListener(dropListener) }
            if (onClick != null) setOnClickListener { onClick() }
        }
        bar.addView(chip("Remove", "remove", null))
        bar.addView(chip("App info", "info", null), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(chip("Settings", null) { openSettings() })
        bar.addView(chip("+ Apps", null) { openDrawer(false) }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        bar.addView(chip("Done", null) { exitEdit() }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(6) })
        return bar
    }

    private fun enterEdit() {
        if (editMode) return
        editMode = true
        editBar.visibility = View.VISIBLE
        cells.forEach { cellBg(it) }
    }

    private fun exitEdit() {
        editMode = false
        editBar.visibility = View.GONE
        cells.forEach { cellBg(it) }
    }

    private fun startDrag(v: View, pkg: String, from: String?) {
        enterEdit()
        v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val clip = ClipData.newPlainText("bithome", "${from ?: "-"}|$pkg")
        v.startDragAndDrop(clip, View.DragShadowBuilder(v), null, 0)
    }

    private val dropListener = View.OnDragListener { v, e ->
        when (e.action) {
            DragEvent.ACTION_DRAG_STARTED -> e.clipDescription?.label?.toString() == "bithome"
            DragEvent.ACTION_DRAG_ENTERED -> {
                v.background = GradientDrawable().apply {
                    cornerRadius = dp(16).toFloat()
                    setColor((d.accent and 0x00FFFFFF) or 0x66000000)
                }
                true
            }
            DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> {
                restoreBg(v); true
            }
            DragEvent.ACTION_DROP -> {
                val txt = e.clipData?.getItemAt(0)?.text?.toString()
                if (txt == null) false else {
                    handleDrop(v.tag as String, txt)
                    restoreBg(v)
                    true
                }
            }
            else -> true
        }
    }

    private fun restoreBg(v: View) {
        when (v.tag) {
            "remove", "info" -> v.background = GradientDrawable().apply { cornerRadius = dp(20).toFloat(); setColor(0x33FFFFFF) }
            else -> cellBg(v)
        }
    }

    private fun handleDrop(target: String, txt: String) {
        val from = txt.substringBefore("|").let { if (it == "-") null else it }
        val pkg = txt.substringAfter("|")
        when (target) {
            "remove" -> if (from != null) store.remove(from)
            "info" -> apps[pkg]?.let { appInfo(it) }
            else -> store.move(from, pkg, target)
        }
        fillCells()
    }

    /** Hold a dragged app at the screen edge to flip pages. */
    private fun edgeZone(dir: Int): View = View(this).apply {
        setOnDragListener { _, e ->
            when (e.action) {
                DragEvent.ACTION_DRAG_STARTED -> e.clipDescription?.label?.toString() == "bithome"
                DragEvent.ACTION_DRAG_ENTERED -> {
                    edgeFlip?.let { mainHandler.removeCallbacks(it) }
                    val r = Runnable { showPage(page + dir) }
                    edgeFlip = r
                    mainHandler.postDelayed(r, 550)
                    true
                }
                DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED, DragEvent.ACTION_DROP -> {
                    edgeFlip?.let { mainHandler.removeCallbacks(it) }
                    edgeFlip = null
                    e.action != DragEvent.ACTION_DROP
                }
                else -> true
            }
        }
    }

    // ================================================================ drawer

    private fun drawerText() = if (d.darkText) 0xFF1C1B1F.toInt() else Color.WHITE

    private fun buildDrawer(): LinearLayout {
        val bgAlpha = d.drawerOpacity * 255 / 100
        val base = if (d.darkText) 0xF4F2F7 else 0x121216
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setBackgroundColor((bgAlpha shl 24) or base)
            isClickable = true
        }
        search = EditText(this).apply {
            hint = "Search apps"
            setSingleLine()
            setTextColor(drawerText())
            setHintTextColor((drawerText() and 0x00FFFFFF) or 0x88000000.toInt())
            typeface = tf()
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
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(search, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(TextView(this).apply {
            text = "⚙"
            setTextColor(drawerText())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (d.darkText) 0x14000000 else 0x1FFFFFFF)
            }
            contentDescription = "Launcher settings"
            setOnClickListener { closeDrawer(instant = true); openSettings() }
        }, LinearLayout.LayoutParams(dp(50), dp(50)).apply { marginStart = dp(10) })
        col.addView(top, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        drawerList = if (d.drawerStyle == "list") ListView(this).apply { divider = null }
        else GridView(this).apply {
            numColumns = d.drawerColumns
            verticalSpacing = dp(18)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
        }
        drawerList.isVerticalScrollBarEnabled = false
        drawerList.selector = ColorDrawable(Color.TRANSPARENT)
        drawerList.adapter = drawerAdapter
        col.addView(drawerList, LinearLayout.LayoutParams(-1, 0, 1f))
        return col
    }

    private fun filter(q: String) {
        filtered = if (q.isBlank()) sorted else sorted.filter { it.label.contains(q.trim(), ignoreCase = true) }
        drawerAdapter.notifyDataSetChanged()
    }

    private fun openDrawer(focusSearch: Boolean) {
        if (drawer.visibility == View.VISIBLE) return
        drawer.visibility = View.VISIBLE
        drawer.alpha = 0f
        drawer.translationY = root.height * 0.12f
        drawer.animate().alpha(1f).translationY(0f).setDuration(220).start()
        if (focusSearch || d.drawerKeyboard) {
            search.requestFocus()
            search.postDelayed({
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(search, InputMethodManager.SHOW_IMPLICIT)
            }, 150)
        }
    }

    private fun hideKeyboard() {
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(search.windowToken, 0)
    }

    private fun closeDrawer(instant: Boolean = false) {
        hideKeyboard()
        if (instant) {
            drawer.visibility = View.GONE; search.setText(""); return
        }
        drawer.animate().alpha(0f).translationY(root.height * 0.12f).setDuration(180).withEndAction {
            drawer.visibility = View.GONE
            search.setText("")
            drawerList.setSelection(0)
        }.start()
    }

    // ================================================================ gestures

    private fun swipeDown() {
        when (d.swipeDown) {
            "search" -> openDrawer(true)
            "notifications" -> try {
                @Suppress("WrongConstant")
                val sb = getSystemService("statusbar")
                sb?.javaClass?.getMethod("expandNotificationsPanel")?.invoke(sb)
            } catch (_: Throwable) {}
        }
    }

    // ================================================================ apps

    private fun loadApps() {
        Thread {
            try {
                val pm = packageManager
                val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val list = pm.queryIntentActivities(i, 0)
                    .filter { it.activityInfo.packageName != packageName }
                    .map { App(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name, it) }
                    .sortedBy { it.label.lowercase() }
                runOnUiThread {
                    sorted = list
                    apps = list.associateBy { it.pkg }
                    if (list.isNotEmpty()) store.prune(apps.keys)
                    filter(search.text.toString())
                    fillCells()
                }
            } catch (t: Throwable) {
                runOnUiThread { Toast.makeText(this, "Couldn't load apps: ${t.message}", Toast.LENGTH_LONG).show() }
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

    private fun appView(a: App, slot: String?, showLabel: Boolean, textColor: Int): View {
        val v = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(2), dp(4), dp(2), dp(4))
        }
        v.setOnTouchListener(pressFeedback)
        v.setOnClickListener { if (!editMode || slot == null) launch(a) }
        v.setOnLongClickListener {
            if (slot == null) {
                // From the drawer: drag it onto the home screen.
                startDrag(v, a.pkg, null)
                closeDrawer(instant = true)
            } else startDrag(v, a.pkg, slot)
            true
        }
        v.addView(ImageView(this).apply { setImageDrawable(icon(a)) }, LinearLayout.LayoutParams(dp(d.iconSize), dp(d.iconSize)))
        if (showLabel) {
            v.addView(TextView(this).apply {
                text = a.label
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, d.labelSize.toFloat())
                typeface = tf()
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                if (Color.luminance(textColor) > 0.5f) setShadowLayer(6f, 0f, 1f, 0x88000000.toInt())
            }, LinearLayout.LayoutParams(dp(d.iconSize + 24), -2).apply { topMargin = dp(5) })
        }
        return v
    }

    /** Little squish when you press an app. Doesn't eat the touch. */
    private val pressFeedback = View.OnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.9f).scaleY(0.9f).setDuration(90).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
        }
        false
    }

    private fun drawerRow(a: App): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        row.setOnTouchListener(pressFeedback)
        row.setOnClickListener { launch(a) }
        row.setOnLongClickListener { startDrag(row, a.pkg, null); closeDrawer(instant = true); true }
        row.addView(ImageView(this).apply { setImageDrawable(icon(a)) }, LinearLayout.LayoutParams(dp(42), dp(42)))
        row.addView(TextView(this).apply {
            text = a.label
            setTextColor(drawerText())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = tf()
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(16) })
        return row
    }

    private fun icon(a: App): Drawable = iconCache.getOrPut("${a.pkg}/${a.cls}") {
        val raw = try { a.info.loadIcon(packageManager) } catch (e: Exception) { packageManager.defaultActivityIcon }
        try { icons.make(raw, dp(d.iconSize)) } catch (e: Exception) { raw }
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()
}
