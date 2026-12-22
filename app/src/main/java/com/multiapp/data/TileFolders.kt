package com.multiapp.data

import org.json.JSONArray
import org.json.JSONObject

/** A folder of start page tiles; [mods] are the areas' names, the first one says where the folder sits. */
data class TileFolder(val name: String, val mods: List<String>)

/** Tile folders on the start page (long run 3B): pure rules, off until switched on in Einstellungen › Startseite. */
object TileFolders {
    /** One place on the start page: [lead] alone, or the folder with the areas [members]. */
    class Cell(val lead: String, val folder: TileFolder? = null, val members: List<String> = listOf(lead))

    /** The start page's places for the shown areas in [order]. A folder with only one shown area is that area's tile. */
    fun cells(order: List<String>, folders: List<TileFolder>, on: Boolean): List<Cell> {
        if (!on || folders.isEmpty()) return order.map { Cell(it) }
        val done = HashSet<TileFolder>()
        return order.mapNotNull { m ->
            val f = folders.firstOrNull { m in it.mods } ?: return@mapNotNull Cell(m)
            val shown = f.mods.filter { it in order }
            if (shown.size < 2) return@mapNotNull Cell(m)
            // the folder stands where its first shown area stands
            if (m != shown.first() || !done.add(f)) null else Cell(m, f, shown)
        }
    }

    /** [m] (with its folder, if it leads one) goes into the folder of [target], or makes a new one named [name]. */
    fun put(folders: List<TileFolder>, m: String, target: String, name: String): List<TileFolder> {
        if (m == target) return folders
        val from = folders.firstOrNull { m in it.mods }
        val to = folders.firstOrNull { target in it.mods }
        if (from != null && from == to) return folders
        val moving = from?.mods ?: listOf(m)
        val rest = folders.filter { it != from }
        return if (to != null) rest.map { if (it == to) it.copy(mods = it.mods + moving) else it }
        else rest + TileFolder(from?.name ?: name, listOf(target) + moving)
    }

    /** Takes [m] out; a folder with one area left is no folder any more. */
    fun remove(folders: List<TileFolder>, m: String): List<TileFolder> =
        folders.map { it.copy(mods = it.mods - m) }.filter { it.mods.size > 1 }

    fun toJson(l: List<TileFolder>): JSONArray = JSONArray(l.map { JSONObject().put("n", it.name).put("m", JSONArray(it.mods)) })
    fun from(a: JSONArray?): List<TileFolder> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i) ?: return@mapNotNull null
        val m = o.optJSONArray("m") ?: return@mapNotNull null
        TileFolder(o.optString("n"), (0 until m.length()).map { m.getString(it) }.distinct()).takeIf { it.mods.size > 1 }
    }
}
