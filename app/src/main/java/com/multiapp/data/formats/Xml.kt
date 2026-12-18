package com.multiapp.data.formats

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory

/** Small helpers around the platform's DOM parser (works on Android and in plain JVM unit tests). */
object Xml {
    fun parse(bytes: ByteArray): Document = parse(ByteArrayInputStream(stripDoctype(bytes)))

    fun parse(input: InputStream): Document {
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = true
        runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", false) }
        runCatching { f.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { f.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        f.isExpandEntityReferences = false
        return f.newDocumentBuilder().parse(input)
    }

    /** XHTML chapters often name a DTD with entities like &nbsp;; the DTD is never loaded, so those are replaced first. */
    private fun stripDoctype(b: ByteArray): ByteArray {
        val head = String(b, 0, minOf(b.size, 2048), Charsets.ISO_8859_1)
        val hasDoctype = head.contains("<!DOCTYPE", true)
        // only UTF-8 files are rewritten (an FB2 in windows-1251 keeps its own declared encoding)
        Regex("encoding=[\"']([^\"']+)").find(head)?.groupValues?.get(1)?.let { if (!it.equals("utf-8", true)) return b }
        val s = String(b, Charsets.UTF_8)
        if (!hasDoctype && !s.contains("&nbsp;") && !s.contains("&shy;")) return b
        var t = s.replace(Regex("<!DOCTYPE[^>\\[]*(\\[[^\\]]*\\])?\\s*>", RegexOption.IGNORE_CASE), "")
        ENTITIES.forEach { (k, v) -> t = t.replace("&$k;", v) }
        return t.toByteArray(Charsets.UTF_8)
    }

    private val ENTITIES = mapOf("nbsp" to "&#160;", "shy" to "&#173;", "mdash" to "&#8212;", "ndash" to "&#8211;", "hellip" to "&#8230;",
        "laquo" to "&#171;", "raquo" to "&#187;", "bdquo" to "&#8222;", "ldquo" to "&#8220;", "rdquo" to "&#8221;", "lsquo" to "&#8216;",
        "rsquo" to "&#8217;", "copy" to "&#169;", "reg" to "&#174;", "auml" to "ä", "ouml" to "ö", "uuml" to "ü", "Auml" to "Ä", "Ouml" to "Ö",
        "Uuml" to "Ü", "szlig" to "ß", "eacute" to "é", "egrave" to "è", "agrave" to "à", "middot" to "·", "bull" to "•", "times" to "×", "deg" to "°")

    fun children(e: Node): List<Element> {
        val out = ArrayList<Element>()
        val l = e.childNodes
        for (i in 0 until l.length) (l.item(i) as? Element)?.let { out += it }
        return out
    }

    fun name(e: Node): String = (e.localName ?: e.nodeName).substringAfter(':')

    /** All descendants with this local name, in document order. */
    fun all(e: Node, local: String): List<Element> {
        val out = ArrayList<Element>()
        fun walk(n: Node) {
            val l = n.childNodes
            for (i in 0 until l.length) {
                val c = l.item(i)
                if (c is Element) { if (name(c) == local) out += c; walk(c) }
            }
        }
        walk(e)
        return out
    }

    fun first(e: Node, local: String): Element? {
        val l = e.childNodes
        for (i in 0 until l.length) {
            val c = l.item(i)
            if (c is Element) { if (name(c) == local) return c; first(c, local)?.let { return it } }
        }
        return null
    }

    fun child(e: Node, local: String): Element? = children(e).firstOrNull { name(it) == local }

    /** Attribute by local name, whatever its namespace prefix. */
    fun attr(e: Element, local: String): String {
        val a = e.attributes
        for (i in 0 until a.length) {
            val n = a.item(i)
            if ((n.localName ?: n.nodeName).substringAfter(':') == local) return n.nodeValue ?: ""
        }
        return ""
    }

    fun text(e: Node?): String = e?.textContent?.trim() ?: ""

    fun esc(s: String): String = buildString(s.length + 16) {
        s.forEach { c ->
            when (c) {
                '<' -> append("&lt;"); '>' -> append("&gt;"); '&' -> append("&amp;"); '"' -> append("&quot;")
                else -> append(c)
            }
        }
    }
}

/** Resolves [rel] against the folder of [base] inside a ZIP ("OEBPS/text/ch1.xhtml" + "../img/a.jpg" → "OEBPS/img/a.jpg"). */
fun resolvePath(base: String, rel: String): String {
    val r = java.net.URLDecoder.decode(rel.substringBefore('#').substringBefore('?').replace("+", "%2B"), "UTF-8")
    if (r.startsWith("/")) return r.trimStart('/')
    val parts = base.substringBeforeLast('/', "").split('/').filter { it.isNotEmpty() }.toMutableList()
    r.split('/').forEach { p ->
        when (p) { "", "." -> {}; ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex); else -> parts += p }
    }
    return parts.joinToString("/")
}
