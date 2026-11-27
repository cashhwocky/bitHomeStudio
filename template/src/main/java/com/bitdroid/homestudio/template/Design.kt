package com.bitdroid.homestudio.template

import android.content.Context
import android.graphics.Color
import org.json.JSONObject

/** The design baked into this launcher by bitHome Studio (assets/design.json). Keys match studio/Design.kt. */
class Design(j: JSONObject, val baseRaw: String = j.toString()) {

    val name = j.optString("name", "bitHome")

    // Background
    val bgType = j.optString("bgType", "wallpaper")          // wallpaper | color | gradient
    val color1 = col(j, "color1", 0xFF1B1B2F)
    val color2 = col(j, "color2", 0xFF6750A4)
    val dim = j.optInt("dim", 0).coerceIn(0, 80)              // % black over wallpaper
    val accent = col(j, "accent", 0xFF6750A4)
    val textColor = col(j, "textColor", 0xFFFFFFFF)
    val font = j.optString("font", "sans-serif")
    val hideStatusBar = j.optBoolean("hideStatusBar", false)

    // Clock
    val clockStyle = j.optString("clockStyle", "big")         // big | stacked | minimal | analog | split | none
    val clockSize = j.optInt("clockSize", 72).coerceIn(24, 140)
    val clockAlign = j.optString("clockAlign", "center")      // center | start
    val clockPosition = j.optString("clockPosition", "top")   // top | center
    val use24h = j.optBoolean("use24h", false)
    val showDate = j.optBoolean("showDate", true)
    val clockAccent = j.optBoolean("clockAccent", false)

    // Grid
    val columns = j.optInt("columns", 4).coerceIn(3, 6)
    val rows = j.optInt("rows", 5).coerceIn(3, 7)
    val pages = j.optInt("pages", 1).coerceIn(1, 3)
    val iconSize = j.optInt("iconSize", 56).coerceIn(36, 80)
    val iconShape = j.optString("iconShape", "circle")        // circle | squircle | rounded | square | teardrop | original
    val iconTheme = j.optString("iconTheme", "original")      // original | mono | bubble
    val labels = j.optBoolean("labels", true)
    val labelSize = j.optInt("labelSize", 12).coerceIn(9, 16)
    val pageDots = j.optBoolean("pageDots", true)
    val homeApps: List<String> = list(j, "homeApps")

    // Search bar
    val searchBar = j.optString("searchBar", "none")          // none | top | bottom

    // Dock
    val dockStyle = j.optString("dockStyle", "pill")          // pill | glass | flat | none
    val dockCount = j.optInt("dockCount", 5).coerceIn(3, 6)
    val dockApps: List<String> = list(j, "dockApps")

    // Drawer
    val drawerStyle = j.optString("drawerStyle", "grid")      // grid | list
    val drawerColumns = j.optInt("drawerColumns", 4).coerceIn(3, 6)
    val drawerOpacity = j.optInt("drawerOpacity", 94).coerceIn(40, 100)
    val drawerKeyboard = j.optBoolean("drawerKeyboard", false)

    // Gestures
    val swipeDown = j.optString("swipeDown", "notifications") // notifications | search | none

    val darkText: Boolean get() = Color.luminance(textColor) < 0.5f

    companion object {
        /** Studio's design, with anything changed in this launcher's Settings on top. */
        fun load(ctx: Context): Design {
            val base = try {
                JSONObject(ctx.assets.open("design.json").bufferedReader().use { it.readText() })
            } catch (e: Exception) { JSONObject() }
            val baseRaw = base.toString()
            val ov = Overrides.get(ctx)
            val keys = ov.keys()
            while (keys.hasNext()) { val k = keys.next(); base.put(k, ov.get(k)) }
            return Design(base, baseRaw)
        }

        private fun col(j: JSONObject, k: String, def: Long): Int =
            try { Color.parseColor(j.getString(k)) } catch (e: Exception) { def.toInt() }

        private fun list(j: JSONObject, k: String): List<String> {
            val a = j.optJSONArray(k) ?: return emptyList()
            return (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotBlank() } }
        }
    }
}

/** Settings changed on the phone, layered over the Studio design. */
object Overrides {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", 0)

    fun get(ctx: Context): JSONObject =
        try { JSONObject(prefs(ctx).getString("overrides", "{}") ?: "{}") } catch (e: Exception) { JSONObject() }

    fun put(ctx: Context, key: String, value: Any) {
        val j = get(ctx).put(key, value)
        prefs(ctx).edit().putString("overrides", j.toString()).putInt("ver", version(ctx) + 1).apply()
    }

    fun clear(ctx: Context) {
        prefs(ctx).edit().remove("overrides").putInt("ver", version(ctx) + 1).apply()
    }

    fun bump(ctx: Context) { prefs(ctx).edit().putInt("ver", version(ctx) + 1).apply() }

    fun version(ctx: Context): Int = prefs(ctx).getInt("ver", 0)
}
