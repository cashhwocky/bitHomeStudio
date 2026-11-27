package com.bitdroid.homestudio

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A launcher design. Keys match template/Design.kt. */
data class Design(
    val name: String = "My Launcher",
    val preset: String = "Bloom",
    // Background
    val bgType: String = "wallpaper",       // wallpaper | color | gradient
    val color1: Int = 0xFF1B1B2F.toInt(),
    val color2: Int = 0xFF6750A4.toInt(),
    val dim: Int = 0,
    val accent: Int = 0xFF7C4DFF.toInt(),
    val textColor: Int = WHITE,
    val font: String = "sans-serif",
    val hideStatusBar: Boolean = false,
    // Clock
    val clockStyle: String = "big",         // big | stacked | minimal | analog | split | none
    val clockSize: Int = 72,
    val clockAlign: String = "center",      // center | start
    val clockPosition: String = "top",      // top | center
    val use24h: Boolean = false,
    val showDate: Boolean = true,
    val clockAccent: Boolean = false,
    // Grid
    val columns: Int = 4,
    val rows: Int = 5,
    val pages: Int = 2,
    val iconSize: Int = 56,
    val iconShape: String = "circle",       // circle | squircle | rounded | square | teardrop | original
    val iconTheme: String = "original",     // original | mono | bubble
    val labels: Boolean = true,
    val labelSize: Int = 12,
    val pageDots: Boolean = true,
    val homeApps: List<String> = emptyList(),
    // Search
    val searchBar: String = "none",         // none | top | bottom
    // Dock
    val dockStyle: String = "pill",         // pill | glass | flat | none
    val dockCount: Int = 5,
    val dockApps: List<String> = emptyList(),
    // Drawer
    val drawerStyle: String = "grid",       // grid | list
    val drawerColumns: Int = 4,
    val drawerOpacity: Int = 94,
    val drawerKeyboard: Boolean = false,
    // Gestures
    val swipeDown: String = "notifications", // notifications | search | none
    val packageName: String? = null,        // set after first build so rebuilds update the same app
) {
    val darkText get() = textColor != WHITE

    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name); put("preset", preset)
        put("bgType", bgType); put("color1", hex(color1)); put("color2", hex(color2)); put("dim", dim)
        put("accent", hex(accent)); put("textColor", hex(textColor)); put("font", font); put("hideStatusBar", hideStatusBar)
        put("clockStyle", clockStyle); put("clockSize", clockSize); put("clockAlign", clockAlign)
        put("clockPosition", clockPosition); put("use24h", use24h); put("showDate", showDate); put("clockAccent", clockAccent)
        put("columns", columns); put("rows", rows); put("pages", pages); put("iconSize", iconSize)
        put("iconShape", iconShape); put("iconTheme", iconTheme); put("labels", labels); put("labelSize", labelSize)
        put("pageDots", pageDots); put("homeApps", JSONArray(homeApps))
        put("searchBar", searchBar)
        put("dockStyle", dockStyle); put("dockCount", dockCount); put("dockApps", JSONArray(dockApps))
        put("drawerStyle", drawerStyle); put("drawerColumns", drawerColumns); put("drawerOpacity", drawerOpacity)
        put("drawerKeyboard", drawerKeyboard); put("swipeDown", swipeDown)
        packageName?.let { put("packageName", it) }
    }

    /** Apply a preset's look but keep your name, apps and launcher identity. */
    fun withPreset(p: Design): Design = p.copy(
        name = name, homeApps = homeApps, dockApps = dockApps.take(p.dockCount), packageName = packageName
    )

    companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
        const val INK = 0xFF1C1B1F.toInt()

        private fun hex(c: Int) = String.format("#%08X", c)
        private fun col(j: JSONObject, k: String, def: Int) =
            try { android.graphics.Color.parseColor(j.getString(k)) } catch (e: Exception) { def }
        private fun list(j: JSONObject, k: String): List<String> {
            val a = j.optJSONArray(k) ?: return emptyList()
            return (0 until a.length()).map { a.getString(it) }
        }

        fun fromJson(j: JSONObject): Design {
            val d = Design()
            return Design(
                name = j.optString("name", d.name), preset = j.optString("preset", d.preset),
                bgType = j.optString("bgType", d.bgType), color1 = col(j, "color1", d.color1), color2 = col(j, "color2", d.color2),
                dim = j.optInt("dim", d.dim), accent = col(j, "accent", d.accent), textColor = col(j, "textColor", d.textColor),
                font = j.optString("font", d.font), hideStatusBar = j.optBoolean("hideStatusBar", d.hideStatusBar),
                clockStyle = j.optString("clockStyle", d.clockStyle), clockSize = j.optInt("clockSize", d.clockSize),
                clockAlign = j.optString("clockAlign", d.clockAlign), clockPosition = j.optString("clockPosition", d.clockPosition),
                use24h = j.optBoolean("use24h", d.use24h), showDate = j.optBoolean("showDate", d.showDate),
                clockAccent = j.optBoolean("clockAccent", d.clockAccent),
                columns = j.optInt("columns", d.columns), rows = j.optInt("rows", d.rows), pages = j.optInt("pages", d.pages),
                iconSize = j.optInt("iconSize", d.iconSize), iconShape = j.optString("iconShape", d.iconShape),
                iconTheme = j.optString("iconTheme", d.iconTheme), labels = j.optBoolean("labels", d.labels),
                labelSize = j.optInt("labelSize", d.labelSize), pageDots = j.optBoolean("pageDots", d.pageDots),
                homeApps = list(j, "homeApps"), searchBar = j.optString("searchBar", d.searchBar),
                dockStyle = j.optString("dockStyle", d.dockStyle), dockCount = j.optInt("dockCount", d.dockCount),
                dockApps = list(j, "dockApps"),
                drawerStyle = j.optString("drawerStyle", d.drawerStyle), drawerColumns = j.optInt("drawerColumns", d.drawerColumns),
                drawerOpacity = j.optInt("drawerOpacity", d.drawerOpacity), drawerKeyboard = j.optBoolean("drawerKeyboard", d.drawerKeyboard),
                swipeDown = j.optString("swipeDown", d.swipeDown),
                packageName = j.optString("packageName", "").ifBlank { null },
            )
        }

        fun load(ctx: Context): Design = try {
            ctx.getSharedPreferences("studio", 0).getString("design", null)
                ?.let { fromJson(JSONObject(it)) } ?: Design()
        } catch (e: Exception) { Design() }

        fun save(ctx: Context, d: Design) {
            ctx.getSharedPreferences("studio", 0).edit().putString("design", d.toJson().toString()).apply()
        }

        /** Home style presets. Pick one, then tweak anything. */
        val PRESETS: List<Design> = listOf(
            Design(preset = "Bloom", bgType = "wallpaper", accent = 0xFF7C4DFF.toInt(), clockStyle = "big", clockSize = 76,
                iconShape = "circle", dockStyle = "pill", searchBar = "bottom"),
            Design(preset = "Glass", bgType = "wallpaper", dim = 15, accent = 0xFF80D8FF.toInt(), clockStyle = "split",
                clockSize = 64, clockAlign = "start", iconShape = "squircle", dockStyle = "glass", font = "sans-serif-light"),
            Design(preset = "Stacked", bgType = "gradient", color1 = 0xFF1A1033.toInt(), color2 = 0xFF6750A4.toInt(),
                accent = 0xFFFFB74D.toInt(), clockStyle = "stacked", clockSize = 96, clockAlign = "start",
                iconShape = "rounded", font = "sans-serif-black", dockStyle = "pill"),
            Design(preset = "Analog", bgType = "wallpaper", dim = 10, accent = 0xFFFF7043.toInt(), clockStyle = "analog",
                clockSize = 70, clockPosition = "center", iconShape = "teardrop", dockStyle = "glass", pages = 1),
            Design(preset = "Mono", bgType = "color", color1 = 0xFF0F172A.toInt(), accent = 0xFF90CAF9.toInt(),
                iconTheme = "mono", iconShape = "squircle", columns = 5, clockStyle = "big", clockSize = 64, dockStyle = "flat",
                labels = false),
            Design(preset = "Paper", bgType = "color", color1 = 0xFFF4F1EA.toInt(), textColor = INK, accent = 0xFFB23A48.toInt(),
                font = "serif", clockStyle = "minimal", clockAlign = "start", iconShape = "rounded", iconTheme = "bubble",
                dockStyle = "flat", drawerStyle = "list", searchBar = "top"),
            Design(preset = "Minimal", bgType = "color", color1 = 0xFF000000.toInt(), accent = 0xFFFFFFFF.toInt(),
                clockStyle = "minimal", clockAlign = "start", iconShape = "original", labels = false, dockStyle = "none",
                pages = 1, rows = 4, drawerStyle = "list", drawerKeyboard = true, swipeDown = "search", searchBar = "bottom"),
            Design(preset = "Grid Pro", bgType = "wallpaper", dim = 20, accent = 0xFF00E676.toInt(), clockStyle = "minimal",
                columns = 5, rows = 6, pages = 3, iconSize = 48, iconShape = "squircle", labels = true, labelSize = 10,
                searchBar = "top", dockStyle = "pill", dockCount = 6, drawerColumns = 5),
        )
    }
}
