package com.bitdroid.homestudio.template

import android.content.Context
import android.graphics.Color
import org.json.JSONObject

/** The design baked into this launcher by bitHome Studio (assets/design.json). */
class Design(j: JSONObject) {
    val name: String = j.optString("name", "bitHome")
    val bgType: String = j.optString("bgType", "wallpaper")       // wallpaper | color | gradient
    val color1: Int = col(j, "color1", 0xFF1B1B2F)
    val color2: Int = col(j, "color2", 0xFF6750A4)
    val accent: Int = col(j, "accent", 0xFF6750A4)
    val textColor: Int = col(j, "textColor", 0xFFFFFFFF)
    val clockStyle: String = j.optString("clockStyle", "big")      // big | stacked | minimal | none
    val clockSize: Int = j.optInt("clockSize", 72)
    val clockAlign: String = j.optString("clockAlign", "center")   // center | start
    val use24h: Boolean = j.optBoolean("use24h", false)
    val showDate: Boolean = j.optBoolean("showDate", true)
    val columns: Int = j.optInt("columns", 4).coerceIn(3, 6)
    val iconSize: Int = j.optInt("iconSize", 56).coerceIn(36, 80)
    val iconShape: String = j.optString("iconShape", "circle")     // circle | squircle | rounded | square
    val labels: Boolean = j.optBoolean("labels", true)
    val homeApps: List<String> = list(j, "homeApps")
    val dockApps: List<String> = list(j, "dockApps").take(5)
    val dockStyle: String = j.optString("dockStyle", "pill")       // pill | flat | none
    val drawerStyle: String = j.optString("drawerStyle", "grid")   // grid | list

    val darkText: Boolean get() = Color.luminance(textColor) < 0.5f

    companion object {
        fun load(ctx: Context): Design = try {
            Design(JSONObject(ctx.assets.open("design.json").bufferedReader().use { it.readText() }))
        } catch (e: Exception) {
            Design(JSONObject())
        }

        private fun col(j: JSONObject, k: String, def: Long): Int =
            try { Color.parseColor(j.getString(k)) } catch (e: Exception) { def.toInt() }

        private fun list(j: JSONObject, k: String): List<String> {
            val a = j.optJSONArray(k) ?: return emptyList()
            return (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotBlank() } }
        }
    }
}
