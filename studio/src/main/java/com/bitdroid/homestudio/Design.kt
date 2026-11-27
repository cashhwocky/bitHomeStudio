package com.bitdroid.homestudio

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A launcher design. Same keys as template/Design.kt. */
data class Design(
    val name: String = "My Launcher",
    val bgType: String = "wallpaper",     // wallpaper | color | gradient
    val color1: Int = 0xFF1B1B2F.toInt(),
    val color2: Int = 0xFF6750A4.toInt(),
    val accent: Int = 0xFF6750A4.toInt(),
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val clockStyle: String = "big",       // big | stacked | minimal | none
    val clockSize: Int = 72,
    val clockAlign: String = "center",    // center | start
    val use24h: Boolean = false,
    val showDate: Boolean = true,
    val columns: Int = 4,
    val iconSize: Int = 56,
    val iconShape: String = "circle",     // circle | squircle | rounded | square
    val labels: Boolean = true,
    val homeApps: List<String> = emptyList(),
    val dockApps: List<String> = emptyList(),
    val dockStyle: String = "pill",       // pill | flat | none
    val drawerStyle: String = "grid",     // grid | list
    val packageName: String? = null,      // set after the first build so rebuilds update the same app
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name); put("bgType", bgType)
        put("color1", hex(color1)); put("color2", hex(color2)); put("accent", hex(accent)); put("textColor", hex(textColor))
        put("clockStyle", clockStyle); put("clockSize", clockSize); put("clockAlign", clockAlign)
        put("use24h", use24h); put("showDate", showDate)
        put("columns", columns); put("iconSize", iconSize); put("iconShape", iconShape); put("labels", labels)
        put("homeApps", JSONArray(homeApps)); put("dockApps", JSONArray(dockApps))
        put("dockStyle", dockStyle); put("drawerStyle", drawerStyle)
        packageName?.let { put("packageName", it) }
    }

    companion object {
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
                name = j.optString("name", d.name),
                bgType = j.optString("bgType", d.bgType),
                color1 = col(j, "color1", d.color1), color2 = col(j, "color2", d.color2),
                accent = col(j, "accent", d.accent), textColor = col(j, "textColor", d.textColor),
                clockStyle = j.optString("clockStyle", d.clockStyle),
                clockSize = j.optInt("clockSize", d.clockSize),
                clockAlign = j.optString("clockAlign", d.clockAlign),
                use24h = j.optBoolean("use24h", d.use24h),
                showDate = j.optBoolean("showDate", d.showDate),
                columns = j.optInt("columns", d.columns),
                iconSize = j.optInt("iconSize", d.iconSize),
                iconShape = j.optString("iconShape", d.iconShape),
                labels = j.optBoolean("labels", d.labels),
                homeApps = list(j, "homeApps"), dockApps = list(j, "dockApps"),
                dockStyle = j.optString("dockStyle", d.dockStyle),
                drawerStyle = j.optString("drawerStyle", d.drawerStyle),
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
    }
}
