package com.multiapp.data

/**
 * "Nach Nutzung sortieren" for several places. Start tiles and the Plus-Menü keep their own switch and
 * counts in Settings; the others (Dateien tiles, Umrechner, Werkzeuge, Notiz-Vorlagen) live in Prefs.
 * Pins: when the person moves something while sorting by use is on and keeps it on, that item stays
 * at the place it was moved to and the rest keeps sorting around it.
 */
object ByUse {
    const val TILES = "tiles"
    const val PLUS = "plus"
    const val FILES = "files"
    const val CONV = "conv"
    const val TOOLS = "tools"
    const val TPL = "tpl"

    fun on(area: String): Boolean = when (area) {
        TILES -> Store.settings.tilesByUse
        PLUS -> Store.settings.plusByUse
        else -> area in Store.prefs.byUse
    }

    /** Switches one place on or off; off forgets its counts and pins. */
    fun set(area: String, on: Boolean) {
        when (area) {
            TILES -> Store.settings = Store.settings.copy(tilesByUse = on, tileUse = if (on) Store.settings.tileUse else emptyMap())
            PLUS -> Store.settings = Store.settings.copy(plusByUse = on, plusUse = if (on) Store.settings.plusUse else emptyMap())
            else -> Store.prefs = Store.prefs.copy(byUse = if (on) Store.prefs.byUse + area else Store.prefs.byUse - area,
                useCount = if (on) Store.prefs.useCount else Store.prefs.useCount - area)
        }
        if (!on) clearPins(area)
        Store.save()
    }

    /** Counts one use of [key] (only while that place sorts by use). */
    fun count(area: String, key: String) {
        if (!on(area) || area == TILES || area == PLUS) return
        val p = Store.prefs
        val m = p.useCount[area].orEmpty()
        Store.prefs = p.copy(useCount = p.useCount + (area to (m + (key to (m[key] ?: 0) + 1))))
        Store.save()
    }

    fun uses(area: String, key: String): Int = Store.prefs.useCount[area]?.get(key) ?: 0

    /** [list] most used first (ties keep their order), pinned items at their place; unchanged when the place is off. */
    fun <T> sort(area: String, list: List<T>, key: (T) -> String): List<T> {
        if (!on(area)) return list
        return arrange(list.sortedByDescending { uses(area, key(it)) }, key, pins(area))
    }

    fun pins(area: String): Map<String, Int> = Store.prefs.usePins[area].orEmpty()
    fun pinned(area: String, key: String) = key in pins(area)

    /** Puts the pinned items of [sorted] back at their places. */
    fun <T> arrange(sorted: List<T>, key: (T) -> String, pins: Map<String, Int>): List<T> {
        if (pins.isEmpty()) return sorted
        val fixed = sorted.filter { key(it) in pins }.sortedBy { pins[key(it)] }
        val out = sorted.filter { key(it) !in pins }.toMutableList()
        fixed.forEach { out.add(pins.getValue(key(it)).coerceIn(0, out.size), it) }
        return out
    }

    /** [shown] is the list as the person sees it; the item at [from] was moved to [to] and stays there. */
    fun pin(area: String, shown: List<String>, from: Int, to: Int) {
        val k = shown.getOrNull(from) ?: return
        val m = pins(area).filterKeys { it in shown }.toMutableMap()
        // something already pinned at the target takes the free place
        m.entries.firstOrNull { it.key != k && it.value == to }?.let { m[it.key] = from }
        m[k] = to
        setPins(area, m)
    }

    fun unpin(area: String, key: String) = setPins(area, pins(area) - key)
    fun clearPins(area: String) { if (area in Store.prefs.usePins) setPins(area, emptyMap()) }

    private fun setPins(area: String, m: Map<String, Int>) {
        val p = Store.prefs
        Store.prefs = p.copy(usePins = if (m.isEmpty()) p.usePins - area else p.usePins + (area to m))
        Store.save()
    }
}
