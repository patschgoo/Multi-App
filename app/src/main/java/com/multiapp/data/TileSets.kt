package com.multiapp.data

import com.multiapp.ui.Mod

/** Ready-made choices of start page tiles for the first start (picked 2B, 2026-12-23). They only show and hide, the order stays. */
enum class TileSet(val title: String, private val only: Set<Mod>?) {
    /** what a fresh install shows */
    STANDARD("Vorschlag", null),
    DAILY("Alltag", setOf(Mod.AUFGABEN, Mod.NOTIZEN, Mod.KALENDER, Mod.UHR, Mod.RECHNER, Mod.GALERIE, Mod.EINSTELLUNGEN)),
    MEDIA("Dateien und Medien", setOf(Mod.DATEIEN, Mod.GALERIE, Mod.BIBLIOTHEK, Mod.MUSIK, Mod.ARCHIVE, Mod.WERKZEUGE, Mod.EINSTELLUNGEN)),
    EMPTY("Fast leer", setOf(Mod.EINSTELLUNGEN));

    /** The tiles it hides, as kept in [Settings.hiddenTiles]. */
    val hidden: Set<String> get() = if (only == null) Settings().hiddenTiles else Mod.entries.filter { it !in only }.map { it.name }.toSet()

    /** The tiles it shows, in the standard order. */
    val shown: List<Mod> get() = Switcher.STANDARD.filter { it.name !in hidden }

    companion object {
        /** The set that is on; null when the ticks were changed by hand. */
        fun of(hiddenTiles: Set<String>): TileSet? = entries.firstOrNull { it.hidden == hiddenTiles }
    }
}
