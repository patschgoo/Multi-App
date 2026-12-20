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
 *  - s.change { copy(...) } changes single values and marks the style „Eigene“ (own = true), keeping the preset name
 */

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
    /** true once a single value was changed under „Anpassen“: shown as „Eigene“ */
    val own: Boolean = false,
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
    /** The name shown in Einstellungen: the preset, or „Eigene (Preset)“ after changes. */
    val shownName: String get() = if (own) "Eigene ($preset)" else preset

    /** A changed copy marked „Eigene“; the preset name stays so „Zurücksetzen“ knows where to go back to. */
    fun change(edit: TileStyle.() -> TileStyle): TileStyle = edit(this).copy(preset = preset, own = true)

    /** Back to the preset this style came from. */
    fun reset(): TileStyle = preset(preset)

    fun toJson(): JSONObject = JSONObject()
        .put("preset", preset).put("own", own)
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

        /** The style in use; reading it inside a composable recomposes when it changes. */
        val current: TileStyle get() = Store.prefs.tileStyle

        /** Saves [s] as the style in use. */
        fun set(s: TileStyle) { Store.prefs = Store.prefs.copy(tileStyle = s); Store.save() }

        private inline fun <reified E : Enum<E>> JSONObject.enumOf(key: String, d: E): E =
            optString(key, d.name).let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: d

        fun from(o: JSONObject?): TileStyle {
            if (o == null) return TileStyle()
            val base = preset(o.optString("preset", "Ruhig"))
            // a preset that was not changed always follows the preset's current definition
            if (!o.optBoolean("own", false)) return base
            return TileStyle(
                preset = base.preset, own = true,
                shape = o.enumOf("shape", base.shape), color = o.enumOf("color", base.color),
                infoStyle = o.enumOf("infoStyle", base.infoStyle), symbol = o.enumOf("symbol", base.symbol),
                spacing = o.enumOf("spacing", base.spacing), infoPos = o.enumOf("infoPos", base.infoPos), live = o.enumOf("live", base.live),
                start = o.enumOf("start", base.start), files = o.enumOf("files", base.files), settings = o.enumOf("settings", base.settings),
                switcher = o.enumOf("switcher", base.switcher), albums = o.enumOf("albums", base.albums),
                recentFiles = o.optInt("recentFiles", base.recentFiles).coerceIn(0, 20),
            )
        }
    }
}
