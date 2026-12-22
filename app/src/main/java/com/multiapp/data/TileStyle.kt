package com.multiapp.data

import org.json.JSONObject

/*
 * Kachel-Stil (restyle, the person's picks of 2026-12-20): one look for the tiles of every reworked page.
 *
 * API for the pages:
 *  - TileStyle.current            the style in use (reads Store.prefs, so a change recomposes)
 *  - TileStyle.current.start      StartArrangement   (TODAY = the old start page code path)
 *    TileStyle.current.files      FilesArrangement   (TODAY, A everything as tiles, B storage in one tile, C lighter)
 *    TileStyle.current.settings   SettingsArrangement (TODAY list, A tiles 2 per row, B lighter list, C 3 per row)
 *    TileStyle.current.switcher   SwitcherArrangement (A 4 per row filled, B 2 per row, C bright symbols, C_DARK dark squares)
 *    TileStyle.current.albums     AlbumsArrangement  (TODAY, A 3 per row text on picture, C 2 per row wide)
 *    TileStyle.current.recentFiles how many recent files Dateien shows (the preset decides: 4 … 7)
 *  - the style switches: shape, color, symbol, spacing, infoPos, live (see the enums); drawn by ui/StyledTile.kt
 *  - TileStyle.preset(name) / TileStyle.PRESETS: the ten ready-made styles; TileStyle.set(s) saves one
 *  - own styles („Meine Stile“, picked 4B, 2026-12-21): Prefs.ownTileStyles, up to [MAX_OWN], each with a [name];
 *    TileStyle.edit { copy(...) } changes the active own style (a preset in use first becomes a new own style)
 *  - a style = look (shape … live) + the layouts of the pages (start … recentFiles). Tapping a card asks whether the
 *    layouts come along (picked 1C): TileStyle.choose(src, withLayout); page settings use TileStyle.setLayout { … }
 *  - every area (TilePart) can use another look (picked 1B/2C/3C): Prefs.tileAllSame (switch „Alle Bereiche gleich“)
 *    and Prefs.partStyles (part key -> preset name or "own:name"; missing = the main style); TileStyle.forPart(p).
 *    The pages get it through ui/StyledTile.kt LocalTileStyle (InPart in MainActivity).
 */

/** The areas that can have their own Kachel-Stil (picked 1B, 2026-12-21). */
enum class TilePart(val key: String, val label: String) {
    START("start", "Startseite"), TOOLS("tools", "Werkzeuge"), FILES("files", "Dateien"),
    SETTINGS("settings", "Einstellungen"), SWITCHER("switcher", "„Wechseln zu“"), ALBUMS("albums", "Galerie › Alben"),
}

/** Tile shape: big faint symbol (base), coloured header strip, coloured side strip, plain. */
enum class TileShape(val label: String) { BASE("Standard"), HEADER("Kopfleiste"), SIDE("Seitenleiste"), PLAIN("Schlicht") }

/** Tile colour: thin outline in the tile's colour (base), dark see-through without outline, soft tint. */
enum class TileColor(val label: String) { OUTLINE("Umriss"), DARK("Dunkel"), TINT("Getönt") }

/** How several infos are joined. Only the comma was picked; kept as a value so more can follow. */
enum class InfoStyle(val label: String) { COMMA("Komma") }

/** The small symbol: muted square (base), filled square, filled circle. */
enum class SymbolStyle(val label: String) { MUTED("Gedämpft"), FILLED("Gefüllt"), CIRCLE("Kreis") }

/** Gaps between tiles and the page edge; corners follow (tight smaller, airy rounder). */
enum class TileSpacing(val label: String, val gapDp: Int, val padDp: Int) {
    COMPACT("Kompakt", 6, 8), TIGHT("Eng", 3, 4), AIRY("Luftig", 10, 12);

    /** A tile corner of [base] dp in this spacing. */
    fun corner(base: Int): Int = when (this) { TIGHT -> Math.round(base * .6f); AIRY -> base + 4; COMPACT -> base }
}

/** Where the info sits: centred in the free space under the name (base), directly under the name, name and info together in the middle. */
enum class InfoPos(val label: String) { CENTRED("Verteilt"), UNDER("Unter Name"), MIDDLE("Mittig") }

/** What the start tiles show: the short info (base), one live line, two live lines with small symbols. */
enum class LiveContent(val label: String) { SHORT("Kurzinfo"), ONE("1 Zeile live"), TWO("2 Zeilen live") }

/** Start page: TODAY as before, A search next to the +, B + at the top (default), C lighter (symbol left), D 3 per row with „Neu“. */
enum class StartArrangement(val label: String) { TODAY("Wie bisher"), A("Suche neben +"), B("+ oben"), C("Leicht"), D("3 pro Zeile") }

/** Dateien overview: TODAY, A everything as tiles, B storage in one tile (default), C lighter with bright symbols. */
enum class FilesArrangement(val label: String) { TODAY("Wie bisher"), A("Alles Kacheln"), B("Speicher in einer Kachel"), C("Leicht") }

/** Einstellungen: TODAY list, A tiles 2 per row (default), B lighter list, C 3 per row names only. */
enum class SettingsArrangement(val label: String) { TODAY("Wie bisher"), A("2 pro Zeile"), B("Leichte Liste"), C("3 pro Zeile") }

/** „Wechseln zu“: A 4 per row (open page filled), B 2 per row, C bright symbols, C_DARK dark symbol squares (default). */
enum class SwitcherArrangement(val label: String) { A("4 pro Zeile"), B("2 pro Zeile"), C("Helle Symbole"), C_DARK("Dunkle Symbole") }

/** Galerie › Alben: TODAY (default), A 3 per row text on the picture, C 2 per row wide pictures. */
enum class AlbumsArrangement(val label: String) { TODAY("Wie bisher"), A("3 pro Zeile"), C("2 pro Zeile, breit") }

data class TileStyle(
    /** name of the preset this style comes from (see [PRESETS]) */
    val preset: String = "Ruhig",
    /** true for one of „Meine Stile“ (then [name] is its name and [preset] the preset it started from) */
    val own: Boolean = false,
    /** name of an own style */
    val name: String = "",
    val shape: TileShape = TileShape.BASE,
    val color: TileColor = TileColor.OUTLINE,
    val infoStyle: InfoStyle = InfoStyle.COMMA,
    val symbol: SymbolStyle = SymbolStyle.MUTED,
    val spacing: TileSpacing = TileSpacing.COMPACT,
    val infoPos: InfoPos = InfoPos.CENTRED,
    val live: LiveContent = LiveContent.SHORT,
    val start: StartArrangement = StartArrangement.B,
    val files: FilesArrangement = FilesArrangement.B,
    val settings: SettingsArrangement = SettingsArrangement.A,
    val switcher: SwitcherArrangement = SwitcherArrangement.C_DARK,
    val albums: AlbumsArrangement = AlbumsArrangement.TODAY,
    /** recent files on the Dateien overview */
    val recentFiles: Int = 5,
) {
    /** The name shown in Einstellungen: the preset, or the own style's name. */
    val shownName: String get() = if (own) name.ifBlank { "Eigene" } else preset

    /** This style with the look (form, colour, symbol, spacing, info line, live content) of [src]; the page layouts stay. */
    fun withLook(src: TileStyle): TileStyle = copy(shape = src.shape, color = src.color, infoStyle = src.infoStyle, symbol = src.symbol,
        spacing = src.spacing, infoPos = src.infoPos, live = src.live)

    /** This style with the page layouts of [src]. */
    fun withLayout(src: TileStyle): TileStyle = copy(start = src.start, files = src.files, settings = src.settings,
        switcher = src.switcher, albums = src.albums, recentFiles = src.recentFiles)

    /** True when [o] arranges the pages the same way. */
    fun sameLayout(o: TileStyle): Boolean = withLayout(o) == this

    /** True when [o] looks the same (ignoring names and layouts). */
    fun sameLook(o: TileStyle): Boolean = withLook(o) == this

    fun toJson(): JSONObject = JSONObject()
        .put("v", 2).put("preset", Tr.store(preset)).put("own", own).put("name", name)
        .put("shape", shape.name).put("color", color.name).put("infoStyle", infoStyle.name).put("symbol", symbol.name)
        .put("spacing", spacing.name).put("infoPos", infoPos.name).put("live", live.name)
        .put("start", start.name).put("files", files.name).put("settings", settings.name)
        .put("switcher", switcher.name).put("albums", albums.name).put("recentFiles", recentFiles)

    companion object {
        /** The ten presets, in the order of the cards (picked in the mockup, default Ruhig). */
        val PRESETS: List<TileStyle> = listOf(
            TileStyle(),
            TileStyle("Bunt", shape = TileShape.HEADER, color = TileColor.TINT, symbol = SymbolStyle.FILLED,
                start = StartArrangement.A, files = FilesArrangement.A, switcher = SwitcherArrangement.A, albums = AlbumsArrangement.A, recentFiles = 6),
            TileStyle("Kompakt", shape = TileShape.PLAIN, spacing = TileSpacing.TIGHT, infoPos = InfoPos.UNDER, live = LiveContent.ONE,
                start = StartArrangement.A, files = FilesArrangement.A, switcher = SwitcherArrangement.A, albums = AlbumsArrangement.A, recentFiles = 7),
            // the look of the app before the rework; the style switches have nothing to draw on these pages
            TileStyle("Klassisch", start = StartArrangement.TODAY, files = FilesArrangement.TODAY, settings = SettingsArrangement.TODAY,
                switcher = SwitcherArrangement.C, albums = AlbumsArrangement.TODAY),
            TileStyle("Dunkel", color = TileColor.DARK, infoPos = InfoPos.UNDER, albums = AlbumsArrangement.A),
            TileStyle("Luftig", symbol = SymbolStyle.CIRCLE, spacing = TileSpacing.AIRY, infoPos = InfoPos.MIDDLE,
                switcher = SwitcherArrangement.B, albums = AlbumsArrangement.C, recentFiles = 4),
            TileStyle("Akzent", shape = TileShape.SIDE, symbol = SymbolStyle.FILLED,
                start = StartArrangement.A, switcher = SwitcherArrangement.A, albums = AlbumsArrangement.A),
            TileStyle("Live", live = LiveContent.TWO, files = FilesArrangement.A, albums = AlbumsArrangement.A, recentFiles = 6),
            TileStyle("Leicht", start = StartArrangement.C, files = FilesArrangement.C, settings = SettingsArrangement.B,
                switcher = SwitcherArrangement.C, albums = AlbumsArrangement.C),
            TileStyle("Raster", start = StartArrangement.D, files = FilesArrangement.A, settings = SettingsArrangement.C,
                switcher = SwitcherArrangement.A, albums = AlbumsArrangement.A, recentFiles = 6),
        )

        /** Short line under each preset card. */
        val SUBTITLES: Map<String, String> = mapOf(
            "Ruhig" to "Umriss, dezent", "Bunt" to "Getönt, Leiste", "Kompakt" to "Eng, live", "Klassisch" to "Wie bisher",
            "Dunkel" to "Ohne Umriss", "Luftig" to "Weit, Kreise", "Akzent" to "Seitenstreifen", "Live" to "2 Zeilen live",
            "Leicht" to "Symbol links", "Raster" to "3 pro Zeile",
        )

        fun preset(name: String): TileStyle = PRESETS.firstOrNull { it.preset == name } ?: PRESETS[0]

        /** At most this many own styles. */
        const val MAX_OWN = 6

        /** „Meine Stile“. */
        val mine: List<TileStyle> get() = Store.prefs.ownTileStyles

        /**
         * Uses [src] (a preset or an own style). [withLayout] false keeps how the pages are arranged now
         * and only takes the look („Nur Aussehen“, picked 1C).
         */
        fun choose(src: TileStyle, withLayout: Boolean) {
            if (withLayout) albumsFollow(src)
            set(if (withLayout) src else src.withLayout(current))
        }

        /** Another arrangement of Galerie › Alben is chosen in the style: what „Ansicht …“ said before no longer hides it. */
        private fun albumsFollow(s: TileStyle) {
            if (s.albums != current.albums) Store.prefs = Store.prefs.let { it.copy(albumLook = -1, gridCols = it.gridCols - GridArea.ALBUMS.key) }
        }

        private fun nextName(): String { var n = 1; while (mine.any { it.name == "Eigene $n" }) n++; return "Eigene $n" }

        /** A new own style from [from] (named „Eigene N“), made the active one; null when [MAX_OWN] are taken. */
        fun newOwn(from: TileStyle = current): TileStyle? {
            if (mine.size >= MAX_OWN) return null
            val s = from.copy(own = true, name = nextName())
            Store.prefs = Store.prefs.copy(tileStyle = s, ownTileStyles = mine + s); Store.save()
            return s
        }

        /** Saves [s] (an own style) as the active one and in „Meine Stile“. */
        private fun saveOwn(s: TileStyle) {
            val list = if (mine.any { it.name == s.name }) mine.map { if (it.name == s.name) s else it } else mine + s
            Store.prefs = Store.prefs.copy(tileStyle = s, ownTileStyles = list); Store.save()
        }

        /**
         * Changes single values (Kachel-Stil anpassen). A preset in use first becomes a new own style, so the ten presets
         * never change (picked 4B). False when that is not possible because [MAX_OWN] own styles exist.
         */
        fun edit(e: TileStyle.() -> TileStyle): Boolean {
            val cur = if (current.own) current else newOwn(current) ?: return false
            val s = e(cur).copy(own = true, name = cur.name, preset = cur.preset)
            albumsFollow(s)
            saveOwn(s)
            return true
        }

        /** Changes how a page is arranged (Startseite anpassen, Dateien …) without making a new own style. */
        fun setLayout(e: TileStyle.() -> TileStyle) {
            val s = e(current)
            if (s.own) saveOwn(s) else set(s)
        }

        /** Gives the own style [old] the name [new]; false if the name is empty or taken. */
        fun rename(old: String, new: String): Boolean {
            val n = new.trim()
            if (n.isEmpty() || mine.any { it.name == n && it.name != old }) return false
            val cur = current
            Store.prefs = Store.prefs.copy(
                ownTileStyles = mine.map { if (it.name == old) it.copy(name = n) else it },
                tileStyle = if (cur.own && cur.name == old) cur.copy(name = n) else cur,
                partStyles = Store.prefs.partStyles.mapValues { (_, v) -> if (v == "own:$old") "own:$n" else v },
            ); Store.save()
            return true
        }

        /** Deletes the own style [name]; if it is in use, its preset's look takes over (the layouts stay). */
        fun delete(name: String) {
            val cur = current
            Store.prefs = Store.prefs.copy(
                ownTileStyles = mine.filter { it.name != name },
                tileStyle = if (cur.own && cur.name == name) cur.withLook(preset(cur.preset)).copy(own = false, name = "") else cur,
                partStyles = Store.prefs.partStyles.filterValues { it != "own:$name" },
            ); Store.save()
        }

        /** Puts the look of the active own style back to the preset it started from. */
        fun resetOwn() { val c = current; if (c.own) saveOwn(c.withLook(preset(c.preset))) }

        /** A preset by name or an own style by "own:name". */
        fun resolve(key: String): TileStyle? =
            if (key.startsWith("own:")) mine.firstOrNull { it.name == key.removePrefix("own:") } else PRESETS.firstOrNull { it.preset == key }

        /** The style of one area: the main style, or with „Alle Bereiche gleich“ off its own look (the page layouts stay). */
        fun forPart(p: TilePart): TileStyle {
            val pr = Store.prefs
            if (pr.tileAllSame) return current
            return pr.partStyles[p.key]?.let(::resolve)?.let { current.withLook(it) } ?: current
        }

        /** The style key of an area: "" = like the main style. */
        fun partKey(p: TilePart): String = if (Store.prefs.tileAllSame) "" else Store.prefs.partStyles[p.key]?.takeIf { resolve(it) != null }.orEmpty()

        /** Name of the style an area uses. */
        fun partName(p: TilePart): String = partKey(p).let { k -> if (k.isEmpty()) "Wie Haupt-Stil" else k.removePrefix("own:") }

        /** Gives an area its own style ([key] "" = like the main style); turns „Alle Bereiche gleich“ off. */
        fun setPart(p: TilePart, key: String) {
            val pr = Store.prefs
            // the single choices are kept while „Alle Bereiche gleich“ is on (as its text promises), so start from them
            val m = pr.partStyles
            Store.prefs = pr.copy(tileAllSame = false, partStyles = if (key.isEmpty()) m - p.key else m + (p.key to key)); Store.save()
        }

        /** „Alle Bereiche gleich“: on = one style for every area (the single choices are kept for later). */
        fun setAllSame(on: Boolean) { Store.prefs = Store.prefs.copy(tileAllSame = on); Store.save() }

        /** The style in use; reading it inside a composable recomposes when it changes. */
        val current: TileStyle get() = Store.prefs.tileStyle

        /** Saves [s] as the style in use. */
        fun set(s: TileStyle) { Store.prefs = Store.prefs.copy(tileStyle = s); Store.save() }

        private inline fun <reified E : Enum<E>> JSONObject.enumOf(key: String, d: E): E =
            optString(key, d.name).let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: d

        fun from(o: JSONObject?): TileStyle {
            if (o == null) return TileStyle()
            val base = preset(Tr.load(o.optString("preset", "Ruhig")))
            val own = o.optBoolean("own", false)
            // before own styles (no "v"): a preset that was not changed always follows the preset's current definition
            if (!own && !o.has("v")) return base
            // a preset in use follows the preset's current look; its page layouts are kept (they may differ, picked 1C)
            val look = if (own) TileStyle(
                shape = o.enumOf("shape", base.shape), color = o.enumOf("color", base.color),
                infoStyle = o.enumOf("infoStyle", base.infoStyle), symbol = o.enumOf("symbol", base.symbol),
                spacing = o.enumOf("spacing", base.spacing), infoPos = o.enumOf("infoPos", base.infoPos), live = o.enumOf("live", base.live),
            ) else base
            return TileStyle(
                preset = base.preset, own = own, name = if (own) o.optString("name").ifBlank { "Eigene" } else "",
                shape = look.shape, color = look.color, infoStyle = look.infoStyle, symbol = look.symbol,
                spacing = look.spacing, infoPos = look.infoPos, live = look.live,
                start = o.enumOf("start", base.start), files = o.enumOf("files", base.files), settings = o.enumOf("settings", base.settings),
                switcher = o.enumOf("switcher", base.switcher), albums = o.enumOf("albums", base.albums),
                recentFiles = o.optInt("recentFiles", base.recentFiles).coerceIn(0, 20),
            )
        }
    }
}
