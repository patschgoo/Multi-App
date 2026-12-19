package com.multiapp.data.formats

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.util.zip.ZipInputStream

/** FictionBook 2 (.fb2, also zipped as .fb2.zip/.fbz): XML turned into one HTML chapter per top-level section. */
object Fb2 {
    fun open(f: File): Book {
        val bytes = if (f.name.lowercase().let { it.endsWith(".zip") || it.endsWith(".fbz") }) {
            ZipInputStream(f.inputStream().buffered()).use { z ->
                generateSequence { z.nextEntry }.firstOrNull { it.name.lowercase().endsWith(".fb2") }?.let { z.readBytes() }
                    ?: error("Keine FB2-Datei im ZIP")
            }
        } else f.readBytes()
        return parse(bytes, f.nameWithoutExtension.removeSuffix(".fb2"))
    }

    fun parse(bytes: ByteArray, fallbackTitle: String): Book {
        val root = Xml.parse(bytes).documentElement
        val info = Xml.first(root, "title-info")
        val title = info?.let { Xml.text(Xml.child(it, "book-title")) }?.ifBlank { null } ?: fallbackTitle
        val author = info?.let { i ->
            Xml.children(i).filter { Xml.name(it) == "author" }.joinToString(", ") { a ->
                listOf("first-name", "middle-name", "last-name").mapNotNull { Xml.child(a, it)?.let { e -> Xml.text(e) } }.filter { it.isNotBlank() }
                    .joinToString(" ").ifBlank { Xml.text(Xml.child(a, "nickname")) }
            }
        } ?: ""
        val images = HashMap<String, ByteArray>()
        Xml.children(root).filter { Xml.name(it) == "binary" }.forEach { b ->
            runCatching { images["img/" + Xml.attr(b, "id")] = java.util.Base64.getMimeDecoder().decode(b.textContent.trim()) }
        }
        val coverId = info?.let { Xml.child(it, "coverpage") }?.let { Xml.first(it, "image") }?.let { Xml.attr(it, "href").removePrefix("#") }
        val bodies = Xml.children(root).filter { Xml.name(it) == "body" }
        val main = bodies.firstOrNull { Xml.attr(it, "name").isBlank() } ?: bodies.firstOrNull() ?: error("Das Buch hat keinen Text")
        val notes = bodies.filter { it !== main }
        val parts = ArrayList<Pair<String, String>>()
        var anchor = 0
        var notesIdx = 0
        fun conv(n: Node, sb: StringBuilder, depth: Int) {
            if (n.nodeType == Node.TEXT_NODE || n.nodeType == Node.CDATA_SECTION_NODE) { sb.append(Xml.esc(n.nodeValue ?: "")); return }
            if (n !is Element) return
            fun kids() { val l = n.childNodes; for (i in 0 until l.length) conv(l.item(i), sb, depth) }
            val id = Xml.attr(n, "id").let { if (it.isBlank()) "" else " id=\"${Xml.esc(it)}\"" }
            when (Xml.name(n)) {
                "section" -> { sb.append("<div class=\"section\"$id>"); val l = n.childNodes; for (i in 0 until l.length) conv(l.item(i), sb, depth + 1); sb.append("</div>") }
                "title" -> {
                    val h = (depth + 1).coerceIn(1, 4)
                    sb.append("<h$h id=\"t${anchor++}\" style=\"text-align:center\">")
                    Xml.children(n).forEachIndexed { i, p -> if (i > 0) sb.append("<br>"); val l = p.childNodes; for (j in 0 until l.length) conv(l.item(j), sb, depth) }
                    if (Xml.children(n).isEmpty()) sb.append(Xml.esc(Xml.text(n)))
                    sb.append("</h$h>")
                }
                "subtitle" -> { sb.append("<h4$id style=\"text-align:center\">"); kids(); sb.append("</h4>") }
                "p" -> { sb.append("<p$id>"); kids(); sb.append("</p>") }
                "v" -> { sb.append("<p class=\"v\">"); kids(); sb.append("</p>") }
                "stanza" -> { sb.append("<div class=\"stanza\">"); kids(); sb.append("</div>") }
                "poem" -> { sb.append("<div class=\"poem\" style=\"margin-left:2em\">"); kids(); sb.append("</div>") }
                "epigraph" -> { sb.append("<blockquote style=\"font-style:italic\">"); kids(); sb.append("</blockquote>") }
                "cite" -> { sb.append("<blockquote>"); kids(); sb.append("</blockquote>") }
                "text-author" -> { sb.append("<p style=\"text-align:right\"><i>"); kids(); sb.append("</i></p>") }
                "emphasis" -> { sb.append("<em>"); kids(); sb.append("</em>") }
                "strong" -> { sb.append("<b>"); kids(); sb.append("</b>") }
                "strikethrough" -> { sb.append("<s>"); kids(); sb.append("</s>") }
                "sup" -> { sb.append("<sup>"); kids(); sb.append("</sup>") }
                "sub" -> { sb.append("<sub>"); kids(); sb.append("</sub>") }
                "code" -> { sb.append("<code>"); kids(); sb.append("</code>") }
                "empty-line" -> sb.append("<br>")
                "image" -> {
                    val href = Xml.attr(n, "href").removePrefix("#")
                    if (href.isNotBlank()) sb.append("<div style=\"text-align:center\"><img src=\"img/${Xml.esc(href)}\" style=\"max-width:100%\"></div>")
                }
                "a" -> {
                    val href = Xml.attr(n, "href")
                    // links to notes go to the notes chapter
                    val target = if (href.startsWith("#")) "ch$notesIdx.html$href" else href
                    sb.append("<a href=\"${Xml.esc(target)}\"><sup>"); kids(); sb.append("</sup></a>")
                }
                "table" -> { sb.append("<table border=\"1\" style=\"border-collapse:collapse\">"); kids(); sb.append("</table>") }
                "tr" -> { sb.append("<tr>"); kids(); sb.append("</tr>") }
                "td", "th" -> { sb.append("<td>"); kids(); sb.append("</td>") }
                else -> kids()
            }
        }
        val top = Xml.children(main)
        notesIdx = maxOf(top.count { Xml.name(it) == "section" }, 1)
        // text before the first section (title, epigraph) goes with the first chapter
        val lead = StringBuilder()
        top.filter { Xml.name(it) != "section" }.forEach { conv(it, lead, 0) }
        val sections = top.filter { Xml.name(it) == "section" }
        if (sections.isEmpty()) parts += title to lead.toString()
        sections.forEachIndexed { i, s ->
            val sb = StringBuilder()
            if (i == 0) sb.append(lead)
            conv(s, sb, 0)
            val t = Xml.child(s, "title")?.let { Xml.text(it).replace(Regex("\\s+"), " ") }?.ifBlank { null } ?: "Kapitel ${i + 1}"
            parts += t to sb.toString()
        }
        if (notes.isNotEmpty()) {
            val sb = StringBuilder()
            notes.forEach { conv(it, sb, 0) }
            parts += "Anmerkungen" to sb.toString()
        }
        val cover = coverId?.let { images["img/$it"] }
        return object : HtmlBook(title, author, "", null, images, parts) {
            override fun cover(): ByteArray? = cover ?: super.cover()
            override fun listedCover(): ByteArray? = cover
        }
    }
}
