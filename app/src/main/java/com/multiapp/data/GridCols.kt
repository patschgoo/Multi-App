package com.multiapp.data

import kotlin.math.roundToInt

/**
 * The grids whose number per row can be chosen (⋮ › „Ansicht …“, two fingers, Einstellungen).
 * [fixed] > 0: that many on every phone. [cell] > 0: as many as fit, each at least [cell] dp wide ([pad] = both sides
 * together, [gap] between two).
 */
enum class GridArea(val key: String, val label: String, val min: Int, val max: Int, val fixed: Int = 0, val cell: Int = 0, val pad: Int = 0, val gap: Int = 0) {
    ALBUMS("albums", "Alben pro Reihe", 1, 4, cell = 150, pad = 24, gap = 12),
    PHOTOS("photos", "Fotos pro Reihe", 2, 6, fixed = 4),
    BOOKS("books", "Bücher pro Reihe", 2, 5, cell = 104, pad = 28, gap = 10),
    CHAPTERS("chapters", "Kapitel pro Reihe", 2, 6, cell = 84, pad = 28, gap = 8),
    MUSIC("music", "Musikalben pro Reihe", 2, 4, cell = 150, pad = 28, gap = 12),
    NOTES("notes", "Notizen pro Reihe", 1, 3, fixed = 2),
    FILES("files", "Dateien pro Reihe", 2, 5, cell = 108, pad = 16, gap = 6),
    DOCS("docs", "Dokumente pro Reihe", 2, 5, cell = 104, pad = 28, gap = 10),
    SCANS("scans", "Seiten pro Reihe", 1, 4, fixed = 2),
    SAFE("safe", "Dateien pro Reihe", 2, 5, cell = 108, pad = 20, gap = 8),
    SHOTS("shots", "Screenshots pro Reihe", 2, 6, fixed = 3),
    PICKER("picker", "Fotos pro Reihe in „Fotos wählen“", 2, 6, cell = 104),
    BIN("bin", "Dateien pro Reihe im Papierkorb", 2, 6, cell = 108, pad = 6, gap = 3),
    APPS("apps", "Symbole pro Reihe", 3, 5, fixed = 4),
    ARTISTS("artists", "Künstler pro Reihe", 2, 4, fixed = 3),
    PLAYLISTS("playlists", "Playlists pro Reihe", 1, 3, fixed = 2),
}

/** How many tiles go in a row: the number chosen by hand, else as many as fit in the size for all grids. */
object GridCols {
    const val BIG = 0
    const val NORMAL = 1
    const val SMALL = 2

    /** The tile width [cell] (dp) in the size for all grids. */
    fun cell(cell: Int, size: Int): Float = when (size) { BIG -> cell * 1.4f; SMALL -> cell * .72f; else -> cell.toFloat() }

    /**
     * Columns of [area] on a screen [width] dp wide whose shorter side is [narrow] dp.
     * [own] is the number chosen by hand: it counts upright, sideways it grows with the width.
     * [fixed] = the number without an own one (the Kachel-Stil brings one for the albums), 0 = as many as fit.
     */
    fun columns(area: GridArea, width: Int, narrow: Int, own: Int?, size: Int = NORMAL, fixed: Int = area.fixed): Int {
        val wider = if (narrow > 0) (width.toFloat() / narrow).coerceAtLeast(1f) else 1f
        fun wide(n: Int) = (n * wider).roundToInt().coerceAtLeast(n)
        if (own != null) return wide(own.coerceIn(area.min, area.max))
        if (fixed > 0) return wide((fixed + size.coerceIn(BIG, SMALL) - NORMAL).coerceIn(area.min, area.max))
        fun fit(cell: Float) = ((width - area.pad + area.gap) / (cell + area.gap)).toInt().coerceAtLeast(1)
        val std = fit(area.cell.toFloat())
        return when (size) {
            BIG -> fit(cell(area.cell, BIG)).coerceAtMost((std - 1).coerceAtLeast(1))
            SMALL -> fit(cell(area.cell, SMALL)).coerceAtLeast(std + 1)
            else -> std
        }
    }

    /** One step to more ([d] = 1) or fewer ([d] = -1) from [now], as two fingers do; null at the end of what [area] allows. */
    fun step(area: GridArea, now: Int, d: Int): Int? = (now + d).coerceIn(area.min, area.max).takeIf { it != now }

    /** One photo in a row of uncut photos: its share of the row's [TRACKS] and the height in dp. */
    data class Fit(val span: Int, val height: Float)

    /** A row of uncut photos is split into this many equal parts. */
    const val TRACKS = 120

    /**
     * Rows of whole photos: every photo keeps its shape, every full row fills [width] dp. [ratios] = width / height,
     * [perRow] = how many square photos would stand in a row. The last row may stay short.
     */
    fun justify(ratios: List<Float>, width: Float, perRow: Int): List<Fit> {
        val out = ArrayList<Fit>(ratios.size)
        val n = perRow.coerceAtLeast(1)
        val aim = width / n
        var from = 0
        var sum = 0f
        val shape = ratios.map { (if (it.isFinite() && it > 0f) it else 1f).coerceIn(.5f, 2.5f) }
        shape.forEachIndexed { i, r ->
            sum += r
            val last = i == shape.lastIndex
            if (sum >= n * .92f || last) {
                val full = sum >= n * .92f
                val h = if (full) width / sum else aim
                val row = shape.subList(from, i + 1)
                val spans = row.map { (it * h / width * TRACKS).roundToInt().coerceAtLeast(1) }.toMutableList()
                if (full) {
                    // rounding must neither leave a gap nor push the last photo into the next row
                    val at = spans.indices.maxBy { spans[it] }
                    spans[at] = (spans[at] + TRACKS - spans.sum()).coerceAtLeast(1)
                }
                spans.forEach { out += Fit(it, h) }
                from = i + 1; sum = 0f
            }
        }
        return out
    }
}
