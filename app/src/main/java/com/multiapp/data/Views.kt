package com.multiapp.data

import org.json.JSONArray
import org.json.JSONObject

/** The lists whose rows can be Kompakt, Normal or Groß, each area for itself. */
enum class RowArea(val key: String) {
    FILES("files"), MUSIC("music"), TASKS("tasks"), NOTES("notes"), DOCS("docs"), APPS("apps"), EVENTS("events"), CHAPTERS("chapters")
}

/** The areas with rows you swipe sideways (Weiterlesen, Zuletzt gespielt, Videos …). */
enum class ShelfArea(val key: String) { BOOKS("books"), MUSIC("music"), GALLERY("gallery"), DOCS("docs") }

/** Kompakt, Normal, Groß: how tall a row is and how much of it. */
object RowSize {
    const val COMPACT = 0
    const val NORMAL = 1
    const val BIG = 2

    /** The size of the pictures in a row, against the normal one. */
    fun icon(size: Int): Float = when (size) { COMPACT -> .68f; BIG -> 1.45f; else -> 1f }

    /** The free space above and below, against the normal one. */
    fun pad(size: Int): Float = when (size) { COMPACT -> .6f; BIG -> 1.4f; else -> 1f }

    /** The width of the tiles in a sideways row, against the normal one: Klein, Mittel, Groß. */
    fun shelf(size: Int): Float = when (size) { COMPACT -> .72f; BIG -> 1.5f; else -> 1f }

    /** Two fingers: together ([d] = 1) smaller, apart ([d] = -1) bigger; null at the end. */
    fun step(now: Int, d: Int): Int? = (now - d).coerceIn(COMPACT, BIG).takeIf { it != now }
}

/** How areas show their things beyond the number per row ([GridArea]); without a choice everything is as it always was. */
data class Views(
    /** the row height all lists start with */
    val rowSize: Int = RowSize.NORMAL,
    /** the row height chosen in an area ([RowArea.key]); it wins over [rowSize] */
    val rows: Map<String, Int> = emptyMap(),
    /** the size of the sideways rows of an area ([ShelfArea.key]) */
    val shelves: Map<String, Int> = emptyMap(),
    /** areas that show the newest one big on top */
    val shelfBig: Set<String> = emptySet(),
    /** screenshots: only the upper part, as a square */
    val shotTop: Boolean = false,
    /** screenshots: app and time below */
    val shotNames: Boolean = false,
    /** Apps sichern: 0 list, 1 icons, 2 tiles */
    val apps: Int = 0,
    /** Musik: artists as round pictures */
    val artistPics: Boolean = false,
    /** Musik: playlists as covers */
    val listCovers: Boolean = false,
    /** Gewohnheiten, 2 per row */
    val habitsTwo: Boolean = false,
    /** Weltuhr, 2 per row */
    val worldTwo: Boolean = false,
) {
    fun row(area: RowArea): Int = rows[area.key] ?: rowSize

    fun shelf(area: ShelfArea): Int = shelves[area.key] ?: RowSize.NORMAL

    fun toJson(): JSONObject = JSONObject()
        .put("rowSize", rowSize).put("rows", JSONObject().also { o -> rows.forEach { (k, v) -> o.put(k, v) } })
        .put("shelves", JSONObject().also { o -> shelves.forEach { (k, v) -> o.put(k, v) } }).put("shelfBig", JSONArray(shelfBig.toList()))
        .put("shotTop", shotTop).put("shotNames", shotNames).put("apps", apps).put("artistPics", artistPics).put("listCovers", listCovers)
        .put("habitsTwo", habitsTwo).put("worldTwo", worldTwo)

    companion object {
        fun fromJson(o: JSONObject?): Views {
            val d = Views()
            if (o == null) return d
            fun sizes(k: String) = o.optJSONObject(k)?.let { m -> m.keys().asSequence().associateWith { m.optInt(it, RowSize.NORMAL) }.filterValues { it in 0..2 } } ?: emptyMap()
            return Views(
                rowSize = o.optInt("rowSize", d.rowSize).coerceIn(0, 2),
                rows = sizes("rows"),
                shelves = sizes("shelves"),
                shelfBig = o.optJSONArray("shelfBig")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() } ?: d.shelfBig,
                shotTop = o.optBoolean("shotTop", d.shotTop),
                shotNames = o.optBoolean("shotNames", d.shotNames),
                apps = o.optInt("apps", d.apps).coerceIn(0, 2),
                artistPics = o.optBoolean("artistPics", d.artistPics),
                listCovers = o.optBoolean("listCovers", d.listCovers),
                habitsTwo = o.optBoolean("habitsTwo", d.habitsTwo),
                worldTwo = o.optBoolean("worldTwo", d.worldTwo),
            )
        }
    }
}
