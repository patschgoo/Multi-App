package com.multiapp.data

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * One thing written into a PDF page while reading (picked 10A). Places are in the page's own points as seen on
 * screen, from the top left (a turned page counts turned).
 */
data class PdfMark(
    val kind: Int,
    val color: Int,
    /** line width; for a [NOTE] how wide the paper is */
    val width: Float,
    /** [TEXT]: left, top, right, bottom of each line; [PEN] and [MARKER]: x, y of each point; [NOTE]: x, y of its corner */
    val pts: List<Float>,
    val text: String = "",
) {
    companion object {
        const val TEXT = 0
        const val PEN = 1
        const val NOTE = 2
        /** highlighter by hand, for pages without text (scans) */
        const val MARKER = 3
    }
}

/** A word on a page, same places as [PdfMark]. [line]: words of one line share it. */
data class PdfWord(val l: Float, val t: Float, val r: Float, val b: Float, val line: Int)

/** Pure helpers around [PdfMark] (unit-tested); reading and writing the file is in [PdfMarkFile]. */
object PdfMarks {
    fun toJson(marks: List<PdfMark>): String = JSONArray(marks.map { m ->
        JSONObject().put("k", m.kind).put("c", m.color).put("w", m.width.toDouble())
            .put("p", JSONArray(m.pts.map { Math.round(it * 100) / 100.0 })).also { if (m.text.isNotEmpty()) it.put("t", m.text) }
    }).toString()

    fun fromJson(s: String?): List<PdfMark> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i); val p = o.getJSONArray("p")
            PdfMark(o.getInt("k"), o.getInt("c"), o.getDouble("w").toFloat(), (0 until p.length()).map { p.getDouble(it).toFloat() }, o.optString("t"))
        }
    }.getOrDefault(emptyList())

    private fun dist(w: PdfWord, x: Float, y: Float): Float {
        val dx = max(0f, max(w.l - x, x - w.r)); val dy = max(0f, max(w.t - y, y - w.b))
        return dx + dy * 4 // rather a word in the same line than one closer above or below
    }

    /** The lines to highlight when the finger went from a to b, or none when no word is near the start. */
    fun pick(words: List<PdfWord>, ax: Float, ay: Float, bx: Float, by: Float, reach: Float): List<Float> {
        val from = words.indices.minByOrNull { dist(words[it], ax, ay) } ?: return emptyList()
        if (dist(words[from], ax, ay) > reach) return emptyList()
        val to = words.indices.minBy { dist(words[it], bx, by) }
        val out = ArrayList<Float>()
        var line = -1
        for (i in min(from, to)..max(from, to)) {
            val w = words[i]
            if (w.line == line) {
                val n = out.size
                out[n - 4] = min(out[n - 4], w.l); out[n - 3] = min(out[n - 3], w.t); out[n - 2] = max(out[n - 2], w.r); out[n - 1] = max(out[n - 1], w.b)
            } else { out += listOf(w.l, w.t, w.r, w.b); line = w.line }
        }
        return out
    }

    private fun toSegment(x: Float, y: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1; val dy = y2 - y1
        val len = dx * dx + dy * dy
        val t = if (len == 0f) 0f else (((x - x1) * dx + (y - y1) * dy) / len).coerceIn(0f, 1f)
        return hypot(x - (x1 + t * dx), y - (y1 + t * dy))
    }

    /** Is the mark under the finger? [noteHeight]: how tall that note is drawn. */
    fun hit(m: PdfMark, x: Float, y: Float, reach: Float, noteHeight: (PdfMark) -> Float): Boolean = when (m.kind) {
        PdfMark.TEXT -> m.pts.chunked(4).any { it.size == 4 && x in it[0] - reach..it[2] + reach && y in it[1] - reach / 2..it[3] + reach / 2 }
        PdfMark.NOTE -> x in m.pts[0]..m.pts[0] + m.width && y in m.pts[1]..m.pts[1] + noteHeight(m)
        else -> {
            val r = reach + m.width / 2
            if (m.pts.size < 4) m.pts.size >= 2 && hypot(x - m.pts[0], y - m.pts[1]) <= r
            else (0..m.pts.size - 4 step 2).any { toSegment(x, y, m.pts[it], m.pts[it + 1], m.pts[it + 2], m.pts[it + 3]) <= r }
        }
    }

    /** Points closer together than [step] are left out: small files, same line. */
    fun thin(p: List<Float>, step: Float): List<Float> {
        if (p.size <= 4) return p
        val out = arrayListOf(p[0], p[1])
        for (i in 2 until p.size - 2 step 2) if (abs(p[i] - out[out.size - 2]) + abs(p[i + 1] - out[out.size - 1]) >= step) { out += p[i]; out += p[i + 1] }
        out += p[p.size - 2]; out += p[p.size - 1]
        return out
    }

    /**
     * From places as seen on screen (top left, points) to the PDF's own ones: x' = a·x + c·y + e, y' = b·x + d·y + f.
     * [left], [bottom], [w], [h]: the visible box of the page before it is turned by [rotation] degrees.
     */
    fun matrix(rotation: Int, left: Float, bottom: Float, w: Float, h: Float): FloatArray = when (((rotation % 360) + 360) % 360) {
        90 -> floatArrayOf(0f, 1f, 1f, 0f, left, bottom)
        180 -> floatArrayOf(-1f, 0f, 0f, 1f, left + w, bottom)
        270 -> floatArrayOf(0f, -1f, -1f, 0f, left + w, bottom + h)
        else -> floatArrayOf(1f, 0f, 0f, -1f, left, bottom + h)
    }

    /** „Vertrag.pdf“ → „Vertrag (markiert).pdf“ */
    fun markedName(name: String): String = name.substringBeforeLast('.', name) + " (markiert).pdf"
}
