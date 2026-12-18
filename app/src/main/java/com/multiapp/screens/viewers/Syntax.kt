package com.multiapp.screens.viewers

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import java.io.File

/** Simple colouring for JSON, XML/HTML and log files in the text editor. */
object Syntax {
    class Palette(val key: Color, val str: Color, val num: Color, val kw: Color, val tag: Color, val attr: Color, val comment: Color, val err: Color, val warn: Color, val dim: Color)

    fun palette(dark: Boolean) = if (dark) Palette(Color(0xFF8AB4F8), Color(0xFF9CD67C), Color(0xFFF2A65A), Color(0xFFC792EA), Color(0xFF7FDBCA), Color(0xFFFFCB6B),
        Color(0xFF8A8F98), Color(0xFFFF6B6B), Color(0xFFFFB74D), Color(0xFF9AA0A6))
    else Palette(Color(0xFF1A56C4), Color(0xFF2E7D32), Color(0xFFB45309), Color(0xFF8E24AA), Color(0xFF00796B), Color(0xFF9A6700),
        Color(0xFF6B7280), Color(0xFFC62828), Color(0xFFB26A00), Color(0xFF6B7280))

    fun kind(f: File): String? = when (f.extension.lowercase()) {
        "json", "geojson", "jsonl" -> "json"
        "xml", "html", "htm", "xhtml", "svg", "gpx", "kml", "plist" -> "xml"
        "log" -> "log"
        else -> null
    }

    private val JSON = Regex("(\"(?:[^\"\\\\\\n]|\\\\.)*\")(\\s*:)?|\\b(true|false|null)\\b|-?\\b\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b")
    private val XML_COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
    private val XML_TAG = Regex("</?([A-Za-z_][\\w:.-]*)|/?>")
    private val XML_ATTR = Regex("([A-Za-z_][\\w:.-]*)(=)(\"[^\"]*\"|'[^']*')")
    private val LOG_LINE = Regex("(?m)^.*$")
    private val LOG_TIME = Regex("\\b\\d{2,4}[-./]\\d{2}[-./]\\d{2,4}[ T]\\d{2}:\\d{2}(:\\d{2}(\\.\\d+)?)?|\\b\\d{2}:\\d{2}:\\d{2}(\\.\\d+)?")

    fun spans(kind: String, t: String, p: Palette): List<Pair<SpanStyle, IntRange>> {
        val out = ArrayList<Pair<SpanStyle, IntRange>>()
        when (kind) {
            "json" -> JSON.findAll(t).forEach { m ->
                when {
                    m.groups[1] != null -> out += SpanStyle(color = if (m.groups[2] != null) p.key else p.str) to m.groups[1]!!.range
                    m.groups[3] != null -> out += SpanStyle(color = p.kw, fontWeight = FontWeight.Medium) to m.range
                    else -> out += SpanStyle(color = p.num) to m.range
                }
            }
            "xml" -> {
                val comments = XML_COMMENT.findAll(t).map { it.range }.toList()
                comments.forEach { out += SpanStyle(color = p.comment, fontStyle = FontStyle.Italic) to it }
                fun inComment(i: Int) = comments.any { i in it }
                XML_TAG.findAll(t).forEach { m -> if (!inComment(m.range.first)) out += SpanStyle(color = p.tag) to m.range }
                XML_ATTR.findAll(t).forEach { m ->
                    if (inComment(m.range.first)) return@forEach
                    out += SpanStyle(color = p.attr) to m.groups[1]!!.range
                    out += SpanStyle(color = p.str) to m.groups[3]!!.range
                }
            }
            "log" -> LOG_LINE.findAll(t).forEach { m ->
                val l = m.value
                val c = when {
                    Regex("\\b(ERROR|FATAL|SEVERE|CRITICAL|Exception|E/)\\b|\\bE/").containsMatchIn(l) -> p.err
                    Regex("\\b(WARN|WARNING|W/)\\b|\\bW/").containsMatchIn(l) -> p.warn
                    Regex("\\b(DEBUG|TRACE|VERBOSE|D/|V/)\\b|\\b[DV]/").containsMatchIn(l) -> p.dim
                    else -> null
                }
                if (c != null && l.isNotEmpty()) out += SpanStyle(color = c) to m.range
                LOG_TIME.find(l)?.let { tm -> out += SpanStyle(color = p.key) to IntRange(m.range.first + tm.range.first, m.range.first + tm.range.last) }
            }
        }
        return out.filter { it.second.last < t.length && it.second.first <= it.second.last }
    }
}
