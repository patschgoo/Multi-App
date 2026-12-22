package com.multiapp.data.net

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import javax.xml.parsers.SAXParserFactory

/** Small XML tree for feeds from the internet: names without their prefix, text joined. Never loads anything the file points to. */
class XmlNode(val name: String, val ns: String, val attrs: Map<String, String>) {
    val kids = ArrayList<XmlNode>()
    internal val sb = StringBuilder()
    val text: String get() = sb.toString().trim()
    fun first(n: String, space: String? = null): XmlNode? = kids.firstOrNull { it.name == n && (space == null || it.ns.contains(space)) }
    fun all(n: String): List<XmlNode> = kids.filter { it.name == n }
    fun str(n: String): String = first(n)?.text.orEmpty()
}

object XmlRead {
    const val MAX = 24 shl 20

    class TooBig : IOException("Die Antwort des Servers ist zu groß")

    fun bytes(i: InputStream, max: Int = MAX): ByteArray {
        val o = java.io.ByteArrayOutputStream(); val b = ByteArray(1 shl 16)
        while (true) { val n = i.read(b); if (n < 0) return o.toByteArray(); o.write(b, 0, n); if (o.size() > max) throw TooBig() }
    }

    /** [keep] = at most so many entries of one kind („item“, „entry“) are kept: long podcasts have thousands. */
    fun parse(data: ByteArray, keep: Int = 1000): XmlNode {
        // entities of its own are never needed in a feed, and can be made to blow up
        val head = String(data, 0, minOf(data.size, 65_536), Charsets.ISO_8859_1)
        if (head.contains("<!ENTITY", true)) throw IOException("Dieses Format wird nicht unterstützt")
        val f = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
        var root: XmlNode? = null
        val stack = ArrayList<XmlNode>()
        val seen = HashMap<String, Int>()
        var skip = 0
        f.newSAXParser().xmlReader.apply {
            val h = object : DefaultHandler() {
                override fun startElement(uri: String?, local: String?, q: String?, a: Attributes) {
                    if (skip > 0) { skip++; return }
                    val n = local?.ifEmpty { null } ?: q.orEmpty().substringAfter(':')
                    if ((n == "item" || n == "entry") && seen.merge(n, 1, Int::plus)!! > keep) { skip = 1; return }
                    val node = XmlNode(n, uri.orEmpty(), (0 until a.length).associate { (a.getLocalName(it)?.ifEmpty { null } ?: a.getQName(it).substringAfter(':')) to a.getValue(it) })
                    if (stack.isEmpty()) root = node else stack.last().kids += node
                    stack += node
                }
                override fun characters(ch: CharArray, s: Int, len: Int) { if (skip == 0) stack.lastOrNull()?.sb?.append(ch, s, len) }
                override fun endElement(uri: String?, local: String?, q: String?) { if (skip > 0) skip-- else stack.removeAt(stack.size - 1) }
                override fun resolveEntity(p: String?, s: String?) = InputSource(ByteArrayInputStream(ByteArray(0)))
            }
            contentHandler = h; entityResolver = h; errorHandler = h
            parse(InputSource(ByteArrayInputStream(data)))
        }
        return root ?: throw IOException("Dieses Format wird nicht unterstützt")
    }

    /** Text of a description without its HTML. */
    fun plain(s: String): String = s.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), "").replace(Regex("(?i)<br\\s*/?>|</p>|</li>|</h\\d>"), "\n").replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace(Regex("&#39;|&apos;"), "'")
        .replace(Regex("&#(\\d{1,6});")) { m -> m.groupValues[1].toIntOrNull()?.takeIf { it in 32..0x10FFFF }?.let { String(Character.toChars(it)) } ?: "" }
        .replace("&amp;", "&").replace(Regex("[ \\t\\u00A0]+"), " ").replace(Regex(" ?\\n ?"), "\n").replace(Regex("\\n{3,}"), "\n\n").trim()
}
