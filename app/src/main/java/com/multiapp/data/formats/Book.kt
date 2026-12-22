package com.multiapp.data.formats

import com.multiapp.data.TextCodec
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.Closeable
import java.io.File
import java.util.zip.ZipFile

data class Chapter(val title: String, val path: String)
data class TocItem(val title: String, val chapter: Int, val anchor: String?, val depth: Int)

/**
 * Something the book reader shows chapter by chapter in a web view: EPUB, MOBI/AZW3, FB2, Markdown, text and converted documents.
 * Every chapter and picture is served from [resource] under one made-up address, so nothing is loaded from the internet.
 */
interface Book : Closeable {
    val title: String
    val author: String
    val chapters: List<Chapter>
    val toc: List<TocItem>
    /** a file of the book by its path (chapter, picture, style sheet), or null */
    fun resource(path: String): ByteArray?
    fun cover(): ByteArray?
    /** only a picture the book itself names as its cover (no first picture as a stand-in) */
    fun listedCover(): ByteArray? = null
    /** right-to-left books (Arabic, Hebrew, Japanese EPUBs) */
    val rtl: Boolean get() = false
    override fun close() {}

    companion object {
        // later than this class: Mobi is a Book, so the two would wait for each other when a Kindle book is touched first (crash)
        val EXT: Set<String> by lazy { setOf("epub", "fb2", "fbz", "md", "markdown", "txt", "docx", "odt", "rtf", "pptx", "odp") + Mobi.EXT }

        /** Opens [f] as a book; throws with a readable message when it can't. Blocking. */
        fun open(f: File): Book {
            val e = f.extension.lowercase()
            val n = f.name.lowercase()
            return when {
                e == "epub" -> Epub(f)
                e in Mobi.EXT -> Mobi(f)
                e == "fb2" || e == "fbz" || n.endsWith(".fb2.zip") -> Fb2.open(f)
                e == "md" || e == "markdown" -> HtmlBook(f.nameWithoutExtension, "", Markdown.toHtml(TextCodec.decode(f.readBytes()).text), f.parentFile)
                e == "txt" -> TextBook(f)
                else -> Office.open(f)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ EPUB

class Epub(file: File) : Book {
    private val zip = ZipFile(file)
    override val title: String
    override val author: String
    override val chapters: List<Chapter>
    override val toc: List<TocItem>
    override val rtl: Boolean
    private val coverPath: String?

    init {
        val container = bytes("META-INF/container.xml") ?: error("Keine gültige EPUB-Datei (container.xml fehlt)")
        val opfPath = Xml.all(Xml.parse(container).documentElement, "rootfile").firstOrNull()?.let { Xml.attr(it, "full-path") }
            ?: error("Keine gültige EPUB-Datei")
        val opf = Xml.parse(bytes(opfPath) ?: error("Inhaltsverzeichnis fehlt ($opfPath)")).documentElement
        val meta = Xml.first(opf, "metadata")
        title = meta?.let { Xml.text(Xml.first(it, "title")) }?.ifBlank { null } ?: file.nameWithoutExtension
        author = meta?.let { Xml.all(it, "creator").joinToString(", ") { c -> Xml.text(c) } } ?: ""
        class Item(val id: String, val href: String, val type: String, val props: String)
        val items = Xml.first(opf, "manifest")?.let { m -> Xml.all(m, "item").map {
            Item(Xml.attr(it, "id"), resolvePath(opfPath, Xml.attr(it, "href")), Xml.attr(it, "media-type"), Xml.attr(it, "properties"))
        } } ?: emptyList()
        val byId = items.associateBy { it.id }
        val spine = Xml.first(opf, "spine")
        rtl = spine?.let { Xml.attr(it, "page-progression-direction") } == "rtl"
        val refs = spine?.let { s -> Xml.all(s, "itemref").mapNotNull { byId[Xml.attr(it, "idref")] } } ?: emptyList()
        val ch = refs.filter { it.type.contains("html") || it.href.endsWith("htm", true) || it.href.endsWith("html", true) }
        val tocList = ArrayList<TocItem>()
        val index = ch.withIndex().associate { it.value.href to it.index }
        fun add(t: String, href: String, depth: Int) {
            val p = resolvePath("", href)
            val i = index[p] ?: return
            tocList += TocItem(t.replace(Regex("\\s+"), " ").trim().ifBlank { "Kapitel ${i + 1}" }, i, href.substringAfter('#', "").ifBlank { null }, depth)
        }
        // EPUB 3: the nav document; EPUB 2: toc.ncx
        val nav = items.firstOrNull { it.props.split(' ').contains("nav") }
        runCatching {
            if (nav != null) {
                val doc = Xml.parse(bytes(nav.href)!!).documentElement
                val tocNav = Xml.all(doc, "nav").firstOrNull { Xml.attr(it, "type") == "toc" } ?: Xml.all(doc, "nav").firstOrNull()
                fun walk(ol: Element, depth: Int) {
                    Xml.children(ol).filter { Xml.name(it) == "li" }.forEach { li ->
                        Xml.children(li).firstOrNull { Xml.name(it) == "a" || Xml.name(it) == "span" }?.let { a ->
                            val href = Xml.attr(a, "href")
                            if (href.isNotBlank()) add(Xml.text(a), resolvePath(nav.href, href) + (href.substringAfter('#', "").let { if (it.isEmpty()) "" else "#$it" }), depth)
                        }
                        Xml.children(li).firstOrNull { Xml.name(it) == "ol" }?.let { walk(it, depth + 1) }
                    }
                }
                tocNav?.let { n -> Xml.first(n, "ol")?.let { walk(it, 0) } }
            }
        }
        if (tocList.isEmpty()) runCatching {
            val ncx = spine?.let { byId[Xml.attr(it, "toc")] } ?: items.firstOrNull { it.type == "application/x-dtbncx+xml" }
            if (ncx != null) {
                val doc = Xml.parse(bytes(ncx.href)!!).documentElement
                fun walk(e: Element, depth: Int) {
                    Xml.children(e).filter { Xml.name(it) == "navPoint" }.forEach { np ->
                        val label = Xml.child(np, "navLabel")?.let { Xml.text(Xml.first(it, "text")) } ?: ""
                        val src = Xml.child(np, "content")?.let { Xml.attr(it, "src") } ?: ""
                        if (src.isNotBlank()) add(label, resolvePath(ncx.href, src) + (src.substringAfter('#', "").let { if (it.isEmpty()) "" else "#$it" }), depth)
                        walk(np, depth + 1)
                    }
                }
                Xml.first(doc, "navMap")?.let { walk(it, 0) }
            }
        }
        chapters = ch.mapIndexed { i, it -> Chapter(tocList.firstOrNull { t -> t.chapter == i }?.title ?: "Abschnitt ${i + 1}", it.href) }
        toc = tocList.ifEmpty { chapters.mapIndexed { i, c -> TocItem(c.title, i, null, 0) } }
        val coverId = meta?.let { m -> Xml.all(m, "meta").firstOrNull { Xml.attr(it, "name") == "cover" }?.let { Xml.attr(it, "content") } }
        coverPath = (items.firstOrNull { it.props.split(' ').contains("cover-image") }
            ?: coverId?.let { byId[it] }?.takeIf { it.type.startsWith("image") }
            ?: items.firstOrNull { it.type.startsWith("image") && it.id.contains("cover", true) }
            ?: items.firstOrNull { it.type.startsWith("image") && it.href.contains("cover", true) })?.href
        if (chapters.isEmpty()) error("Die EPUB-Datei hat keine Kapitel")
    }

    private fun bytes(path: String): ByteArray? {
        val e = zip.getEntry(path) ?: zip.getEntry(java.net.URLDecoder.decode(path, "UTF-8")) ?: return null
        if (e.size > 64L * 1024 * 1024) return null
        return zip.getInputStream(e).use { it.readBytes() }
    }

    override fun resource(path: String) = runCatching { bytes(path) }.getOrNull()

    override fun listedCover(): ByteArray? = coverPath?.let { resource(it) }

    override fun cover(): ByteArray? = coverPath?.let { resource(it) } ?: run {
        // no cover listed: the first picture of the first chapter
        val first = chapters.firstOrNull()?.path ?: return null
        val html = resource(first)?.toString(Charsets.UTF_8) ?: return null
        Regex("""(?:src|xlink:href|href)=["']([^"']+\.(?:jpe?g|png|gif|webp))["']""", RegexOption.IGNORE_CASE).find(html)
            ?.groupValues?.get(1)?.let { resource(resolvePath(first, it)) }
    }

    override fun close() { runCatching { zip.close() } }
}

// ------------------------------------------------------------------------------------------------ generated HTML

/**
 * A book made of HTML that the app wrote itself (Markdown, converted documents). Pictures come from [images] or,
 * for Markdown, from the folder [dir] the file is in (never above it).
 */
open class HtmlBook(
    override val title: String,
    override val author: String,
    html: String,
    private val dir: File? = null,
    private val images: Map<String, ByteArray> = emptyMap(),
    chapterHtml: List<Pair<String, String>>? = null,
) : Book {
    private val parts: List<Pair<String, String>> = chapterHtml ?: listOf(title to html)
    override val chapters = parts.mapIndexed { i, p -> Chapter(p.first, "ch$i.html") }
    override val toc: List<TocItem> = buildToc()
    override fun cover(): ByteArray? = images.values.firstOrNull()

    private fun buildToc(): List<TocItem> {
        val out = ArrayList<TocItem>()
        val h = Regex("<h([1-3])[^>]*id=\"([^\"]+)\"[^>]*>(.*?)</h\\1>", RegexOption.DOT_MATCHES_ALL)
        parts.forEachIndexed { i, (t, body) ->
            val found = h.findAll(body).toList()
            if (found.isEmpty() || parts.size > 1) out += TocItem(t, i, null, 0)
            found.forEach { m ->
                val text = m.groupValues[3].replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
                if (parts.size > 1 && text == t.trim()) return@forEach
                out += TocItem(text.ifBlank { "…" }, i, m.groupValues[2], m.groupValues[1].toInt() - 1 + if (parts.size > 1) 1 else 0)
            }
        }
        return out.ifEmpty { listOf(TocItem(title, 0, null, 0)) }
    }

    override fun resource(path: String): ByteArray? {
        val i = path.removePrefix("ch").removeSuffix(".html").toIntOrNull()
        if (path.startsWith("ch") && path.endsWith(".html") && i != null) return parts.getOrNull(i)?.let { page(it.first, it.second) }
        images[path]?.let { return it }
        val d = dir ?: return null
        val f = File(d, path)
        return if (f.isFile && f.canonicalPath.startsWith(d.canonicalPath + File.separator) && f.length() < 64L * 1024 * 1024) f.readBytes() else null
    }

    private fun page(t: String, body: String) =
        "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>${Xml.esc(t)}</title></head><body>$body</body></html>".toByteArray()
}

/** Plain text as a book: split into parts of about 150 KB, lines like "Kapitel 3" become the contents. */
class TextBook(f: File) : HtmlBook(f.nameWithoutExtension, "", "", null, emptyMap(), split(TextCodec.decode(f.readBytes()).text)) {
    companion object {
        private val HEAD = Regex("^\\s*((kapitel|chapter|teil|part|buch|book|prolog|epilog|prologue|epilogue)\\b.{0,60}|[IVXLC]+\\.?|\\d{1,3}\\.?)\\s*$", RegexOption.IGNORE_CASE)

        fun split(text: String): List<Pair<String, String>> {
            val paras = text.replace("\r\n", "\n").split(Regex("\n\\s*\n"))
            val out = ArrayList<Pair<String, String>>()
            val sb = StringBuilder()
            var n = 0
            var head: String? = null
            var anchor = 0
            fun flush() {
                if (sb.isEmpty()) return
                out += (head ?: "Teil ${out.size + 1}") to sb.toString()
                sb.setLength(0); head = null
            }
            paras.forEach { p ->
                val line = p.trim()
                if (line.isEmpty()) return@forEach
                val isHead = !line.contains('\n') && line.length < 70 && HEAD.matches(line)
                if (isHead && sb.length > 2000) flush()
                if (isHead) {
                    if (head == null && sb.isEmpty()) head = line
                    sb.append("<h2 id=\"h${anchor++}\">").append(Xml.esc(line)).append("</h2>")
                } else sb.append("<p>").append(Xml.esc(line).replace("\n", "<br>")).append("</p>")
                n++
                if (sb.length > 150_000) flush()
            }
            flush()
            return out.ifEmpty { listOf("Text" to "<p></p>") }
        }
    }
}
