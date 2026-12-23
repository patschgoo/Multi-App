package com.multiapp.data

import com.multiapp.ui.Mod

/**
 * Which areas „Wechseln zu“ (▦) lists (picked 2026-12-23): the ones the start page shows, all, or an own selection with
 * its own order. Kept in [Prefs]: switchMode, switchOrder, switchOff, switchSettings.
 */
object Switcher {
    const val START = 0
    const val ALL = 1
    const val OWN = 2

    /** The areas to list. [tiles] is the start page's order with the hidden ones, [hidden] the names it does not show. */
    fun shown(tiles: List<Mod>, hidden: Set<String>, p: Prefs): List<Mod> = when (p.switchMode) {
        ALL -> tiles
        OWN -> order(tiles, p.switchOrder).filter { it.name !in p.switchOff || locked(it, p) }
        else -> tiles.filter { it.name !in hidden || locked(it, p) }
    }

    /** Einstellungen stays in every list while „Einstellungen immer zeigen“ is on. */
    fun locked(m: Mod, p: Prefs): Boolean = m == Mod.EINSTELLUNGEN && p.switchSettings

    /** Every area in the own order; without one like the start page. Areas added by an update come before Einstellungen at the end. */
    fun order(tiles: List<Mod>, saved: List<String>): List<Mod> {
        if (saved.isEmpty()) return tiles
        val known = saved.mapNotNull { n -> tiles.firstOrNull { it.name == n } }.distinct()
        val added = tiles.filter { it !in known }
        return if (known.lastOrNull() == Mod.EINSTELLUNGEN) known.dropLast(1) + added + Mod.EINSTELLUNGEN else known + added
    }

    /** Changes the kind of list. The first own selection starts with what is listed at the moment. */
    fun mode(tiles: List<Mod>, hidden: Set<String>, p: Prefs, mode: Int): Prefs =
        if (mode == OWN && p.switchMode != OWN && p.switchOrder.isEmpty()) own(tiles, hidden, p) else p.copy(switchMode = mode)

    /** Takes [m] into the list or out of it. From the other two kinds this starts an own selection with what is listed now. */
    fun toggle(tiles: List<Mod>, hidden: Set<String>, p: Prefs, m: Mod): Prefs {
        if (locked(m, p)) return p
        val o = if (p.switchMode == OWN) p else own(tiles, hidden, p)
        return o.copy(switchOff = if (m.name in o.switchOff) o.switchOff - m.name else o.switchOff + m.name)
    }

    /** Moves the area at [from] of the own order to [to]. */
    fun move(tiles: List<Mod>, p: Prefs, from: Int, to: Int): Prefs {
        val l = order(tiles, p.switchOrder).map { it.name }.toMutableList()
        if (from !in l.indices || to !in l.indices) return p
        l.add(to, l.removeAt(from))
        return p.copy(switchOrder = l)
    }

    private fun own(tiles: List<Mod>, hidden: Set<String>, p: Prefs): Prefs {
        val on = shown(tiles, hidden, p)
        return p.copy(switchMode = OWN, switchOrder = order(tiles, p.switchOrder).map { it.name }, switchOff = tiles.filter { it !in on }.map { it.name }.toSet())
    }
}
