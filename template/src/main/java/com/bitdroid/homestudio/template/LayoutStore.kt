package com.bitdroid.homestudio.template

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Where every app sits. Starts from the Studio design, then remembers whatever
 * you drag around on the phone. Rebuilding from Studio with a new design resets it.
 */
class LayoutStore(private val ctx: Context, private val d: Design) {
    val cellsPerPage = d.columns * d.rows
    /** home[page][cell] = package or null */
    val home: Array<Array<String?>> = Array(d.pages) { arrayOfNulls<String>(cellsPerPage) }
    val dock: Array<String?> = arrayOfNulls(d.dockCount)

    private val prefs get() = ctx.getSharedPreferences("layout", 0)

    init {
        val stamp = d.baseRaw.hashCode().toString()
        val saved = prefs.getString("layout", null)
        if (saved != null && prefs.getString("stamp", null) == stamp) {
            try { load(JSONObject(saved)) } catch (e: Exception) { fromDesign() }
        } else {
            fromDesign()
            prefs.edit().putString("stamp", stamp).apply()
            save()
        }
    }

    fun fromDesign() {
        var i = 0
        for (pkg in d.homeApps) {
            val page = i / cellsPerPage
            if (page >= d.pages) break
            home[page][i % cellsPerPage] = pkg
            i++
        }
        d.dockApps.take(d.dockCount).forEachIndexed { k, p -> dock[k] = p }
    }

    private fun load(j: JSONObject) {
        val pages = j.getJSONArray("home")
        val sameShape = j.optInt("cols", -1) == d.columns && j.optInt("rows", -1) == d.rows && j.optInt("pages", -1) == d.pages
        if (sameShape) {
            for (p in 0 until minOf(pages.length(), d.pages)) {
                val a = pages.getJSONArray(p)
                for (c in 0 until minOf(a.length(), cellsPerPage)) home[p][c] = a.optString(c, "").ifBlank { null }
            }
        } else {
            // Grid size changed in Settings: keep the same order, reflow into the new grid.
            val all = ArrayList<String>()
            for (p in 0 until pages.length()) {
                val a = pages.getJSONArray(p)
                for (c in 0 until a.length()) a.optString(c, "").takeIf { it.isNotBlank() }?.let { all.add(it) }
            }
            all.take(cellsPerPage * d.pages).forEachIndexed { i, pkg -> home[i / cellsPerPage][i % cellsPerPage] = pkg }
        }
        val dk = j.getJSONArray("dock")
        if (dk.length() == d.dockCount) {
            for (k in 0 until d.dockCount) dock[k] = dk.optString(k, "").ifBlank { null }
        } else {
            val all = (0 until dk.length()).mapNotNull { dk.optString(it, "").ifBlank { null } }
            all.take(d.dockCount).forEachIndexed { k, pkg -> dock[k] = pkg }
        }
    }

    /** Back to the Studio design's app placement. */
    fun resetLayout() {
        for (p in home.indices) for (c in 0 until cellsPerPage) home[p][c] = null
        for (k in dock.indices) dock[k] = null
        fromDesign()
        save()
    }

    fun save() {
        val j = JSONObject()
        j.put("cols", d.columns); j.put("rows", d.rows); j.put("pages", d.pages)
        j.put("home", JSONArray().apply { home.forEach { page -> put(JSONArray(page.map { it ?: "" })) } })
        j.put("dock", JSONArray(dock.map { it ?: "" }))
        prefs.edit().putString("layout", j.toString()).apply()
    }

    // ---- slot addressing: "h:page:cell" or "d:index"

    fun get(slot: String): String? {
        val p = slot.split(":")
        return when (p[0]) {
            "h" -> home[p[1].toInt()][p[2].toInt()]
            "d" -> dock[p[1].toInt()]
            else -> null
        }
    }

    fun set(slot: String, pkg: String?) {
        val p = slot.split(":")
        when (p[0]) {
            "h" -> home[p[1].toInt()][p[2].toInt()] = pkg
            "d" -> dock[p[1].toInt()] = pkg
        }
    }

    /** Move from a slot (or from the drawer, slot == null) into target. Swaps if target is taken. */
    fun move(from: String?, pkg: String, to: String) {
        if (from == to) return
        val existing = get(to)
        set(to, pkg)
        if (from != null) set(from, existing)
        save()
    }

    fun remove(slot: String) { set(slot, null); save() }

    /** Put an app in the first empty home cell (used by "Add to home"). */
    fun addFirstFree(pkg: String): Boolean {
        for (p in home.indices) for (c in 0 until cellsPerPage) if (home[p][c] == null) {
            home[p][c] = pkg; save(); return true
        }
        return false
    }

    /** Drop apps that got uninstalled. */
    fun prune(installed: Set<String>) {
        var changed = false
        for (p in home.indices) for (c in 0 until cellsPerPage) {
            val v = home[p][c]
            if (v != null && v !in installed) { home[p][c] = null; changed = true }
        }
        for (k in dock.indices) { val v = dock[k]; if (v != null && v !in installed) { dock[k] = null; changed = true } }
        if (changed) save()
    }
}
