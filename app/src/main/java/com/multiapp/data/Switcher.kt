package com.multiapp.data

import com.multiapp.ui.Mod

/**
 * Which areas „Wechseln zu“ (▦) lists (picked 2026-12-23): the ones the start page shows, all, or an own selection with
 * its own order. Kept in [Prefs]: the fields that begin with switch.
 */
object Switcher {
    const val START = 0
    const val ALL = 1
    const val OWN = 2

    /** The areas in the standard order (the person's own arrangement, 2026-12-23), for the start page and for „Wechseln zu“. */
    val STANDARD = listOf(
        Mod.AUFGABEN, Mod.GEWOHNHEITEN, Mod.NOTIZEN, Mod.KALENDER, Mod.UHR, Mod.RECHNER, Mod.DATEIEN, Mod.TRESOR,
        Mod.GALERIE, Mod.BIBLIOTHEK, Mod.MUSIK, Mod.ARCHIVE, Mod.WERKZEUGE, Mod.APPS, Mod.EINSTELLUNGEN,
    )

    /** The areas without a tick in the standard own selection. */
    val STANDARD_OFF = setOf(Mod.GEWOHNHEITEN, Mod.TRESOR, Mod.BIBLIOTHEK, Mod.ARCHIVE, Mod.WERKZEUGE)

    /** The areas to list. [tiles] is the start page's order with the hidden ones, [hidden] the names it does not show. */
    fun shown(tiles: List<Mod>, hidden: Set<String>, p: Prefs): List<Mod> = when (p.switchMode) {
        ALL -> tiles
        OWN -> order(tiles, p).filter { it.name !in p.switchOff || locked(it, p) }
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

    /** The own order, or the start page's while „Gleiche Reihenfolge wie die Startseite“ is on. */
    fun order(tiles: List<Mod>, p: Prefs): List<Mod> = if (p.switchSame) tiles else order(tiles, p.switchOrder)

    /** What „Bereiche wählen“ shows: every area, the ones without a tick at the end while „Ausgewählte zuerst“ is on. */
    fun choose(tiles: List<Mod>, hidden: Set<String>, p: Prefs): List<Mod> {
        val all = if (p.switchMode == OWN) order(tiles, p) else tiles
        if (!p.switchOffLast) return all
        val on = shown(tiles, hidden, p)
        return all.filter { it in on } + all.filter { it !in on }
    }

    /** [p] with the standard own selection, as after a fresh install. */
    fun standard(p: Prefs): Prefs = Prefs().let { d -> p.copy(switchMode = d.switchMode, switchOrder = d.switchOrder, switchOff = d.switchOff, switchSame = d.switchSame) }

    /** Whether [p] is an own selection that differs from the standard one. */
    fun custom(p: Prefs): Boolean = p.switchMode == OWN && p != standard(p)

    /**
     * „Selbst wählen“ of the first start: the own selection made before ([kept]), else the ticks start with what is listed now.
     */
    fun ownAgain(tiles: List<Mod>, hidden: Set<String>, p: Prefs, kept: Prefs?): Prefs =
        if (kept != null) p.copy(switchMode = OWN, switchOrder = kept.switchOrder, switchOff = kept.switchOff, switchSame = kept.switchSame)
        else own(tiles, hidden, p)

    /** Changes the kind of list. The first own selection starts with what is listed at the moment. */
    fun mode(tiles: List<Mod>, hidden: Set<String>, p: Prefs, mode: Int): Prefs =
        if (mode == OWN && p.switchMode != OWN && p.switchOrder.isEmpty()) own(tiles, hidden, p) else p.copy(switchMode = mode)

    /** Takes [m] into the list or out of it. From the other two kinds this starts an own selection with what is listed now. */
    fun toggle(tiles: List<Mod>, hidden: Set<String>, p: Prefs, m: Mod): Prefs {
        if (locked(m, p)) return p
        val o = own(tiles, hidden, p)
        if (m.name !in o.switchOff) return o.copy(switchOff = o.switchOff + m.name)
        val on = o.copy(switchOff = o.switchOff - m.name)
        if (!p.switchOffLast || p.switchSame) return on
        // it joins the end of the ticked ones, before Einstellungen when that is the last
        val ticked = shown(tiles, hidden, o)
        val last = ticked.lastOrNull() ?: return on
        val rest = order(tiles, o).filter { it != m }
        val at = rest.indexOf(last) + if (last == Mod.EINSTELLUNGEN) 0 else 1
        return on.copy(switchOrder = (rest.take(at) + m + rest.drop(at)).map { it.name })
    }

    /**
     * [m] was dragged and [seen] is the list as it stands now: [all] with [m] next to the same neighbour. Areas that stand
     * elsewhere in [seen] only because they have no tick keep their place.
     */
    fun settle(all: List<Mod>, m: Mod, seen: List<Mod>): List<Mod> {
        val k = seen.indexOf(m)
        val rest = all.filter { it != m }
        val before = seen.getOrNull(k - 1); val after = seen.getOrNull(k + 1)
        val at = if (before != null) rest.indexOf(before) + 1 else if (after != null) rest.indexOf(after).coerceAtLeast(0) else 0
        return rest.take(at) + m + rest.drop(at)
    }

    /** Lets go of [m] in „Bereiche wählen“ (own order); from the other two kinds this starts an own selection. */
    fun drop(tiles: List<Mod>, hidden: Set<String>, p: Prefs, m: Mod, seen: List<Mod>): Prefs {
        val o = own(tiles, hidden, p)
        return o.copy(switchOrder = settle(order(tiles, o.switchOrder), m, seen).map { it.name })
    }

    /** Moves the area at [from] of the own order to [to]. */
    fun move(tiles: List<Mod>, p: Prefs, from: Int, to: Int): Prefs {
        val l = order(tiles, p.switchOrder).map { it.name }.toMutableList()
        if (from !in l.indices || to !in l.indices) return p
        l.add(to, l.removeAt(from))
        return p.copy(switchOrder = l)
    }

    /** [p] with an own selection: the one there is, or what is listed now in the order it stands there. */
    private fun own(tiles: List<Mod>, hidden: Set<String>, p: Prefs): Prefs {
        if (p.switchMode == OWN) return p
        val on = shown(tiles, hidden, p)
        return p.copy(switchMode = OWN, switchOrder = tiles.map { it.name }, switchOff = tiles.filter { it !in on }.map { it.name }.toSet())
    }
}
