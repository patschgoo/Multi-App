package com.multiapp.data.formats

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.util.zip.ZipFile

/**
 * Read-only previews of office documents, turned into simple HTML: Word (DOCX), OpenDocument text (ODT),
 * PowerPoint (PPTX), OpenDocument slides (ODP) and RTF. Layout is approximate; text, headings, lists,
 * tables and pictures are kept.
 */
object Office {
    fun open(f: File): Book = when (f.extension.lowercase()) {
        "docx" -> docx(f)
        "odt" -> odf(f, slides = false)
        "pptx" -> pptx(f)
        "odp" -> odf(f, slides = true)
        "rtf" -> HtmlBook(f.nameWithoutExtension, "", Rtf.toHtml(f.readBytes()))
        else -> error("Dieses Format kann nicht angezeigt werden")
    }

    private fun ZipFile.bytes(path: String): ByteArray? = getEntry(path)?.let { e -> if (e.size > 64L * 1024 * 1024) null else getInputStream(e).use { it.readBytes() } }

    private fun rels(z: ZipFile, path: String): Map<String, String> {
        val relPath = path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" } + "_rels/" + path.substringAfterLast('/') + ".rels"
        val doc = z.bytes(relPath)?.let { Xml.parse(it) } ?: return emptyMap()
        return Xml.all(doc.documentElement, "Relationship").associate { Xml.attr(it, "Id") to resolvePath(path, Xml.attr(it, "Target")) }
    }

    private fun coreTitle(z: ZipFile): Pair<String?, String> {
        val d = z.bytes("docProps/core.xml")?.let { runCatching { Xml.parse(it).documentElement }.getOrNull() } ?: return null to ""
        return Xml.text(Xml.first(d, "title")).ifBlank { null } to Xml.text(Xml.first(d, "creator"))
    }

    // ---------------------------------------------------------------------------------------- DOCX

    fun docx(f: File): Book = ZipFile(f).use { z ->
        val doc = Xml.parse(z.bytes("word/document.xml") ?: error("Kein Word-Dokument")).documentElement
        val rels = rels(z, "word/document.xml")
        val images = HashMap<String, ByteArray>()
        // style ids of headings ("Heading1", "berschrift1", …) from styles.xml
        val headStyles = HashMap<String, Int>()
        z.bytes("word/styles.xml")?.let { runCatching { Xml.parse(it).documentElement } .getOrNull() }?.let { st ->
            Xml.all(st, "style").forEach { s ->
                val id = Xml.attr(s, "styleId")
                val name = Xml.child(s, "name")?.let { Xml.attr(it, "val") }?.lowercase() ?: ""
                val lvl = Regex("(heading|überschrift|titre|título|kop)\\s*(\\d)").find(name)?.groupValues?.get(2)?.toIntOrNull()
                    ?: if (name == "title" || name == "titel") 1 else null
                if (lvl != null) headStyles[id] = lvl
            }
        }
        val sb = StringBuilder()
        var hn = 0
        fun run(r: Element, out: StringBuilder) {
            val pr = Xml.child(r, "rPr")
            val b = pr?.let { Xml.child(it, "b") }?.let { Xml.attr(it, "val") != "0" && Xml.attr(it, "val") != "false" } == true
            val i = pr?.let { Xml.child(it, "i") }?.let { Xml.attr(it, "val") != "0" && Xml.attr(it, "val") != "false" } == true
            val u = pr?.let { Xml.child(it, "u") }?.let { Xml.attr(it, "val") != "none" } == true
            val s = pr?.let { Xml.child(it, "strike") } != null
            val inner = StringBuilder()
            Xml.children(r).forEach { c ->
                when (Xml.name(c)) {
                    "t" -> inner.append(Xml.esc(c.textContent ?: ""))
                    "tab" -> inner.append("&emsp;")
                    "br", "cr" -> inner.append("<br>")
                    "drawing", "pict" -> Xml.all(c, "blip").plus(Xml.all(c, "imagedata")).forEach { bl ->
                        val id = Xml.attr(bl, "embed").ifBlank { Xml.attr(bl, "id") }
                        rels[id]?.let { p -> z.bytes(p)?.let { bytes -> images[p] = bytes; inner.append("<img src=\"${Xml.esc(p)}\" style=\"max-width:100%\">") } }
                    }
                }
            }
            var t = inner.toString()
            if (b) t = "<b>$t</b>"; if (i) t = "<i>$t</i>"; if (u) t = "<u>$t</u>"; if (s) t = "<s>$t</s>"
            out.append(t)
        }
        fun para(p: Element, out: StringBuilder) {
            val pr = Xml.child(p, "pPr")
            val style = pr?.let { Xml.child(it, "pStyle") }?.let { Xml.attr(it, "val") } ?: ""
            val level = headStyles[style] ?: Regex("(?i)heading(\\d)").find(style)?.groupValues?.get(1)?.toIntOrNull()
            val list = pr?.let { Xml.child(it, "numPr") } != null
            val align = pr?.let { Xml.child(it, "jc") }?.let { Xml.attr(it, "val") }?.let { if (it == "both") "justify" else if (it == "start") "left" else if (it == "end") "right" else it }
            val inner = StringBuilder()
            Xml.children(p).forEach { c ->
                when (Xml.name(c)) {
                    "r" -> run(c, inner)
                    "hyperlink" -> {
                        val href = rels[Xml.attr(c, "id")]
                        val t = StringBuilder(); Xml.children(c).filter { Xml.name(it) == "r" }.forEach { run(it, t) }
                        if (href != null && (href.startsWith("http") || href.startsWith("mailto"))) inner.append("<a href=\"${Xml.esc(href)}\">$t</a>") else inner.append(t)
                    }
                    "ins", "smartTag", "sdt" -> Xml.all(c, "r").forEach { run(it, inner) }
                }
            }
            val st = if (align != null && align != "left") " style=\"text-align:$align\"" else ""
            when {
                level != null -> out.append("<h${level.coerceIn(1, 6)} id=\"d${hn++}\"$st>$inner</h${level.coerceIn(1, 6)}>")
                list -> out.append("<p class=\"li\"$st>• $inner</p>")
                inner.isEmpty() -> out.append("<p>&nbsp;</p>")
                else -> out.append("<p$st>$inner</p>")
            }
        }
        fun block(e: Element, out: StringBuilder) {
            Xml.children(e).forEach { c ->
                when (Xml.name(c)) {
                    "p" -> para(c, out)
                    "tbl" -> {
                        out.append("<table>")
                        Xml.children(c).filter { Xml.name(it) == "tr" }.forEach { tr ->
                            out.append("<tr>")
                            Xml.children(tr).filter { Xml.name(it) == "tc" }.forEach { tc ->
                                val span = Xml.child(tc, "tcPr")?.let { Xml.child(it, "gridSpan") }?.let { Xml.attr(it, "val") }?.toIntOrNull()
                                out.append(if (span != null && span > 1) "<td colspan=\"$span\">" else "<td>")
                                block(tc, out)
                                out.append("</td>")
                            }
                            out.append("</tr>")
                        }
                        out.append("</table>")
                    }
                    "sdt", "sdtContent", "customXml" -> block(c, out)
                }
            }
        }
        Xml.first(doc, "body")?.let { block(it, sb) }
        val (t, a) = coreTitle(z)
        HtmlBook(t ?: f.nameWithoutExtension, a, sb.toString(), null, images)
    }

    // ---------------------------------------------------------------------------------------- PPTX

    fun pptx(f: File): Book = ZipFile(f).use { z ->
        val pres = z.bytes("ppt/presentation.xml")?.let { Xml.parse(it).documentElement }
        val presRels = rels(z, "ppt/presentation.xml")
        // slide order from presentation.xml, else by number
        val order = pres?.let { p -> Xml.all(p, "sldId").mapNotNull { presRels[Xml.attr(it, "id")] } }?.ifEmpty { null }
            ?: z.entries().asSequence().map { it.name }.filter { Regex("ppt/slides/slide\\d+\\.xml").matches(it) }
                .sortedBy { it.removePrefix("ppt/slides/slide").removeSuffix(".xml").toInt() }.toList()
        val images = HashMap<String, ByteArray>()
        val parts = order.mapIndexedNotNull { i, path ->
            val s = z.bytes(path)?.let { runCatching { Xml.parse(it).documentElement }.getOrNull() } ?: return@mapIndexedNotNull null
            val r = rels(z, path)
            val body = StringBuilder()
            var title: String? = null
            val shapes = ArrayList<Element>()
            fun walk(n: Node) { val l = n.childNodes; for (k in 0 until l.length) { val c = l.item(k); if (c is Element) { if (Xml.name(c) == "sp" || Xml.name(c) == "pic") shapes += c else walk(c) } } }
            walk(s)
            shapes.forEach { sh ->
                if (Xml.name(sh) == "pic") {
                    Xml.first(sh, "blip")?.let { b -> r[Xml.attr(b, "embed")]?.let { p -> z.bytes(p)?.let { bytes -> images[p] = bytes; body.append("<img src=\"${Xml.esc(p)}\" style=\"max-width:100%\">") } } }
                    return@forEach
                }
                val ph = Xml.first(sh, "ph")?.let { Xml.attr(it, "type") } ?: ""
                val isTitle = ph == "title" || ph == "ctrTitle"
                Xml.all(sh, "p").forEach { p ->
                    val t = Xml.all(p, "t").joinToString("") { it.textContent ?: "" }
                    if (t.isBlank()) return@forEach
                    if (isTitle && title == null) title = t.trim()
                    else if (isTitle) body.append("<h3>${Xml.esc(t)}</h3>")
                    else {
                        val lvl = Xml.child(p, "pPr")?.let { Xml.attr(it, "lvl") }?.toIntOrNull() ?: 0
                        body.append("<p style=\"margin-left:${lvl * 1.2}em\">• ${Xml.esc(t)}</p>")
                    }
                }
            }
            // speaker notes
            r.values.firstOrNull { it.contains("notesSlide") }?.let { np -> z.bytes(np)?.let { runCatching { Xml.parse(it).documentElement }.getOrNull() } }?.let { n ->
                val notes = Xml.all(n, "p").map { p -> Xml.all(p, "t").joinToString("") { it.textContent ?: "" } }.filter { it.isNotBlank() && !it.trim().matches(Regex("\\d+")) }
                if (notes.isNotEmpty()) body.append("<div class=\"notes\"><b>Notizen:</b> ${notes.joinToString("<br>") { Xml.esc(it) }}</div>")
            }
            "<div class=\"slide\"><h2 id=\"s$i\" class=\"slideno\">Folie ${i + 1}${title?.let { ": " + Xml.esc(it) } ?: ""}</h2>$body</div>"
        }
        if (parts.isEmpty()) error("Keine Folien gefunden")
        val (t, a) = coreTitle(z)
        HtmlBook(t ?: f.nameWithoutExtension, a, parts.joinToString(""), null, images)
    }

    // ---------------------------------------------------------------------------------------- ODT / ODP

    fun odf(f: File, slides: Boolean): Book = ZipFile(f).use { z ->
        val doc = Xml.parse(z.bytes("content.xml") ?: error("Keine OpenDocument-Datei")).documentElement
        val meta = z.bytes("meta.xml")?.let { runCatching { Xml.parse(it).documentElement }.getOrNull() }
        val title = meta?.let { Xml.text(Xml.first(it, "title")) }?.ifBlank { null } ?: f.nameWithoutExtension
        val author = meta?.let { Xml.text(Xml.first(it, "initial-creator")).ifBlank { Xml.text(Xml.first(it, "creator")) } } ?: ""
        // automatic styles: which are bold / italic
        val bold = HashSet<String>(); val italic = HashSet<String>(); val under = HashSet<String>()
        Xml.first(doc, "automatic-styles")?.let { a ->
            Xml.children(a).forEach { s ->
                val name = Xml.attr(s, "name")
                Xml.child(s, "text-properties")?.let { tp ->
                    if (Xml.attr(tp, "font-weight") == "bold") bold += name
                    if (Xml.attr(tp, "font-style") == "italic") italic += name
                    if (Xml.attr(tp, "text-underline-style").let { it.isNotBlank() && it != "none" }) under += name
                }
            }
        }
        val images = HashMap<String, ByteArray>()
        var hn = 0
        var slide = 0
        fun conv(n: Node, out: StringBuilder) {
            if (n.nodeType == Node.TEXT_NODE) { out.append(Xml.esc(n.nodeValue ?: "")); return }
            if (n !is Element) return
            fun kids(o: StringBuilder = out) { val l = n.childNodes; for (i in 0 until l.length) conv(l.item(i), o) }
            val st = Xml.attr(n, "style-name")
            when (Xml.name(n)) {
                "h" -> { val lv = Xml.attr(n, "outline-level").toIntOrNull()?.coerceIn(1, 6) ?: 2; out.append("<h$lv id=\"o${hn++}\">"); kids(); out.append("</h$lv>") }
                "p" -> { out.append("<p>"); kids(); out.append("</p>") }
                "span" -> {
                    val t = StringBuilder(); kids(t)
                    var s = t.toString()
                    if (st in bold) s = "<b>$s</b>"; if (st in italic) s = "<i>$s</i>"; if (st in under) s = "<u>$s</u>"
                    out.append(s)
                }
                "s" -> out.append("&nbsp;".repeat(Xml.attr(n, "c").toIntOrNull()?.coerceIn(1, 50) ?: 1))
                "tab" -> out.append("&emsp;")
                "line-break" -> out.append("<br>")
                "a" -> { val href = Xml.attr(n, "href"); if (href.startsWith("http")) { out.append("<a href=\"${Xml.esc(href)}\">"); kids(); out.append("</a>") } else kids() }
                "list" -> { out.append("<ul>"); kids(); out.append("</ul>") }
                "list-item" -> { out.append("<li>"); kids(); out.append("</li>") }
                "table" -> { out.append("<table>"); kids(); out.append("</table>") }
                "table-row" -> { out.append("<tr>"); kids(); out.append("</tr>") }
                "table-cell" -> { out.append("<td>"); kids(); out.append("</td>") }
                "image" -> {
                    val href = Xml.attr(n, "href")
                    if (href.isNotBlank() && !href.startsWith("http")) z.bytes(href.removePrefix("./"))?.let { b -> images[href.removePrefix("./")] = b; out.append("<img src=\"${Xml.esc(href.removePrefix("./"))}\" style=\"max-width:100%\">") }
                }
                "page" -> {
                    val name = Xml.attr(n, "name").ifBlank { "Folie ${slide + 1}" }
                    out.append("<div class=\"slide\"><h2 id=\"o${hn++}\" class=\"slideno\">Folie ${++slide}${if (name.startsWith("page")) "" else ": " + Xml.esc(name)}</h2>"); kids(); out.append("</div>")
                }
                "notes", "annotation", "tracked-changes", "sequence-decls", "forms" -> {}
                else -> kids()
            }
        }
        val sb = StringBuilder()
        Xml.first(doc, "body")?.let { conv(it, sb) }
        if (slides && slide == 0) error("Keine Folien gefunden")
        HtmlBook(title, author, sb.toString(), null, images)
    }
}
