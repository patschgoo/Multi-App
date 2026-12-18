package com.multiapp.data.formats

import com.multiapp.data.TextCodec
import org.w3c.dom.Element
import java.io.File
import java.util.zip.ZipFile

data class Sheet(val name: String, val rows: List<List<String>>) {
    val cols: Int get() = rows.maxOfOrNull { it.size } ?: 0
}

/** Read-only tables: Excel (XLSX), OpenDocument (ODS) and CSV/TSV. At most [MAX_ROWS] rows and [MAX_COLS] columns per sheet. */
object Sheets {
    const val MAX_ROWS = 20_000
    const val MAX_COLS = 200

    fun open(f: File): List<Sheet> = when (f.extension.lowercase()) {
        "xlsx", "xlsm" -> xlsx(f)
        "ods" -> ods(f)
        else -> listOf(Sheet(f.nameWithoutExtension, csv(TextCodec.decode(f.readBytes()).text)))
    }

    // ---------------------------------------------------------------------------------------- CSV

    /** The separator used most in the first lines: , ; tab or |. */
    fun separator(text: String): Char {
        val head = text.lineSequence().take(20).toList()
        return listOf(',', ';', '\t', '|').maxByOrNull { c -> head.sumOf { l -> l.count { it == c } } }?.takeIf { c -> head.any { it.contains(c) } } ?: ','
    }

    /** RFC 4180 CSV: quoted fields with "" inside and line breaks; the separator is guessed. */
    fun csv(text: String, sep: Char = separator(text)): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        val s = text.removePrefix("\uFEFF")
        while (i < s.length) {
            val c = s[i]
            if (quoted) {
                if (c == '"') { if (i + 1 < s.length && s[i + 1] == '"') { cell.append('"'); i++ } else quoted = false }
                else cell.append(c)
            } else when (c) {
                '"' -> if (cell.isEmpty()) quoted = true else cell.append(c)
                sep -> { row += cell.toString(); cell.setLength(0) }
                '\r' -> {}
                '\n' -> {
                    row += cell.toString(); cell.setLength(0)
                    if (rows.size < MAX_ROWS) rows += row.take(MAX_COLS)
                    row = ArrayList()
                }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row += cell.toString(); if (rows.size < MAX_ROWS) rows += row.take(MAX_COLS) }
        return rows
    }

    // ---------------------------------------------------------------------------------------- XLSX

    private fun ZipFile.bytes(path: String): ByteArray? = getEntry(path)?.let { e -> getInputStream(e).use { it.readBytes() } }

    /** "C12" → column index 2 */
    fun colIndex(ref: String): Int {
        var n = 0
        for (ch in ref) { if (!ch.isLetter()) break; n = n * 26 + (ch.uppercaseChar() - 'A' + 1) }
        return n - 1
    }

    /** Column name for an index: 0 → A, 27 → AB */
    fun colName(i: Int): String {
        var n = i + 1
        val sb = StringBuilder()
        while (n > 0) { val r = (n - 1) % 26; sb.insert(0, ('A' + r)); n = (n - 1) / 26 }
        return sb.toString()
    }

    /** Whole numbers without ".0", others with up to 10 places. */
    fun num(v: String): String {
        val d = v.toDoubleOrNull() ?: return v
        if (d == Math.floor(d) && kotlin.math.abs(d) < 1e15) return d.toLong().toString()
        return java.math.BigDecimal(d).round(java.math.MathContext(12)).stripTrailingZeros().toPlainString()
    }

    fun xlsx(f: File): List<Sheet> = ZipFile(f).use { z ->
        val shared = z.bytes("xl/sharedStrings.xml")?.let { b ->
            Xml.all(Xml.parse(b).documentElement, "si").map { si -> Xml.all(si, "t").filter { t -> (t.parentNode as? Element)?.let { Xml.name(it) } != "rPh" }.joinToString("") { it.textContent ?: "" } }
        } ?: emptyList()
        // which number formats are dates
        val dateStyles = HashSet<Int>()
        z.bytes("xl/styles.xml")?.let { runCatching { Xml.parse(it).documentElement }.getOrNull() }?.let { st ->
            val custom = Xml.all(st, "numFmt").associate { Xml.attr(it, "numFmtId").toIntOrNull() to Xml.attr(it, "formatCode").lowercase() }
            Xml.first(st, "cellXfs")?.let { x ->
                Xml.children(x).forEachIndexed { i, xf ->
                    val id = Xml.attr(xf, "numFmtId").toIntOrNull() ?: 0
                    val code = custom[id] ?: ""
                    if (id in 14..22 || id in 45..47 || (code.isNotEmpty() && Regex("[dmy]").containsMatchIn(code.replace(Regex("\"[^\"]*\"|\\[[^\\]]*\\]"), "")) && !code.contains("0"))) dateStyles += i
                }
            }
        }
        val wb = Xml.parse(z.bytes("xl/workbook.xml") ?: error("Keine Excel-Datei")).documentElement
        val rels = z.bytes("xl/_rels/workbook.xml.rels")?.let { b -> Xml.all(Xml.parse(b).documentElement, "Relationship").associate { Xml.attr(it, "Id") to resolvePath("xl/workbook.xml", Xml.attr(it, "Target")) } } ?: emptyMap()
        Xml.all(wb, "sheet").mapNotNull { s ->
            val path = rels[Xml.attr(s, "id")] ?: return@mapNotNull null
            val doc = z.bytes(path)?.let { Xml.parse(it).documentElement } ?: return@mapNotNull null
            val rows = ArrayList<List<String>>()
            Xml.all(doc, "row").forEach rows@{ r ->
                val idx = (Xml.attr(r, "r").toIntOrNull() ?: (rows.size + 1)) - 1
                if (idx >= MAX_ROWS) return@rows
                while (rows.size < idx) rows.add(emptyList())
                val cells = ArrayList<String>()
                Xml.children(r).filter { Xml.name(it) == "c" }.forEach { c ->
                    val col = Xml.attr(c, "r").let { if (it.isBlank()) cells.size else colIndex(it) }
                    if (col >= MAX_COLS) return@forEach
                    while (cells.size < col) cells += ""
                    val t = Xml.attr(c, "t")
                    val v = Xml.child(c, "v")?.textContent ?: ""
                    val style = Xml.attr(c, "s").toIntOrNull() ?: 0
                    cells += when (t) {
                        "s" -> shared.getOrNull(v.toIntOrNull() ?: -1) ?: ""
                        "inlineStr" -> Xml.all(c, "t").joinToString("") { it.textContent ?: "" }
                        "b" -> if (v == "1") "WAHR" else "FALSCH"
                        "str", "e" -> v
                        else -> if (style in dateStyles) excelDate(v) else num(v)
                    }
                }
                rows += cells
            }
            Sheet(Xml.attr(s, "name").ifBlank { "Tabelle" }, rows.dropLastWhile { it.all { c -> c.isBlank() } })
        }.ifEmpty { error("Keine Tabellen gefunden") }
    }

    /** Excel serial date (days since 1899-12-30) → "31.12.2024" or with time. */
    fun excelDate(v: String): String {
        val d = v.toDoubleOrNull() ?: return v
        val days = Math.floor(d).toLong()
        val date = java.time.LocalDate.of(1899, 12, 30).plusDays(days)
        val secs = Math.round((d - days) * 86400).toInt()
        val ds = "%02d.%02d.%d".format(date.dayOfMonth, date.monthValue, date.year)
        if (days == 0L && secs > 0) return "%02d:%02d".format(secs / 3600, secs / 60 % 60)
        return if (secs > 0) ds + " %02d:%02d".format(secs / 3600, secs / 60 % 60) else ds
    }

    // ---------------------------------------------------------------------------------------- ODS

    fun ods(f: File): List<Sheet> = ZipFile(f).use { z ->
        val doc = Xml.parse(z.bytes("content.xml") ?: error("Keine OpenDocument-Tabelle")).documentElement
        Xml.all(doc, "table").map { t ->
            val rows = ArrayList<List<String>>()
            Xml.all(t, "table-row").forEach { r ->
                val rep = (Xml.attr(r, "number-rows-repeated").toIntOrNull() ?: 1)
                val cells = ArrayList<String>()
                Xml.children(r).filter { Xml.name(it) == "table-cell" || Xml.name(it) == "covered-table-cell" }.forEach { c ->
                    val n = (Xml.attr(c, "number-columns-repeated").toIntOrNull() ?: 1)
                    val type = Xml.attr(c, "value-type")
                    val v = when (type) {
                        "float", "percentage", "currency" -> Xml.children(c).filter { Xml.name(it) == "p" }.joinToString("\n") { it.textContent ?: "" }.ifBlank { num(Xml.attr(c, "value")) }
                        else -> Xml.children(c).filter { Xml.name(it) == "p" }.joinToString("\n") { it.textContent ?: "" }
                    }
                    // a row often ends with "1000 empty cells": only real cells are added
                    repeat(if (v.isEmpty()) minOf(n, MAX_COLS) else minOf(n, MAX_COLS)) { if (cells.size < MAX_COLS) cells += v }
                }
                val trimmed = cells.dropLastWhile { it.isEmpty() }
                repeat(if (trimmed.isEmpty()) minOf(rep, 50) else minOf(rep, 1000)) { if (rows.size < MAX_ROWS) rows += trimmed }
            }
            Sheet(Xml.attr(t, "name").ifBlank { "Tabelle" }, rows.dropLastWhile { it.isEmpty() })
        }.ifEmpty { error("Keine Tabellen gefunden") }
    }
}
