package com.multiapp.data.net

import java.net.URI

/**
 * OPDS, the catalogue format that Komga, Kavita, Calibre and other book servers all speak (long-run 19A).
 * Pure reading of one page; unit-tested.
 */
object Opds {
    /** A folder of the catalogue ([href] opens it) or a book ([file] loads it). */
    data class Entry(val id: String, val title: String, val author: String, val text: String, val href: String?, val file: String?, val ext: String, val cover: String?, val size: Long = 0) {
        val isBook get() = file != null
    }
    data class Page(val title: String, val entries: List<Entry>, val next: String?, val search: String?)

    private val TYPES = linkedMapOf("application/epub+zip" to "epub", "application/vnd.comicbook+zip" to "cbz", "application/x-cbz" to "cbz", "application/zip" to "cbz",
        "application/vnd.comicbook-rar" to "cbr", "application/x-cbr" to "cbr", "application/x-rar-compressed" to "cbr", "application/vnd.rar" to "cbr", "application/x-cb7" to "cb7", "application/x-7z-compressed" to "cb7", "application/pdf" to "pdf",
        "application/x-fictionbook+xml" to "fb2", "application/fb2+zip" to "fb2.zip", "image/vnd.djvu" to "djvu", "text/plain" to "txt")
    private val EXTS = TYPES.values.toSet()

    /** The file ending a link leads to, null when the app can't read it (mobi, azw3 …). */
    fun extOf(type: String, href: String): String? {
        val t = type.substringBefore(';').trim().lowercase()
        TYPES[t]?.let { return it }
        val name = href.substringBefore('?').substringBefore('#').substringAfterLast('/').lowercase()
        return EXTS.firstOrNull { name.endsWith(".$it") }
    }

    fun abs(base: String, href: String): String = href.trim().replace(" ", "%20").let { h ->
        // Java's own resolve drops the last part of the address before a „?page=2“
        if (h.startsWith("?")) base.substringBefore('#').substringBefore('?') + h else runCatching { URI(base).resolve(h).toString() }.getOrDefault(h) }

    fun parse(xml: ByteArray, base: String): Page {
        val f = XmlRead.parse(xml)
        if (f.name != "feed") throw java.io.IOException("Unter dieser Adresse antwortet kein Bücher-Server")
        fun links(n: XmlNode) = n.all("link").mapNotNull { l -> l.attrs["href"]?.let { Triple(l.attrs["rel"].orEmpty(), l.attrs["type"].orEmpty(), it) to l.attrs["length"] } }
        val entries = f.all("entry").mapNotNull { e ->
            val ls = links(e)
            // what can be read here, the best form first (a real book before plain text)
            val best = ls.filter { it.first.first.startsWith("http://opds-spec.org/acquisition") && !it.first.first.endsWith("/buy") && !it.first.first.endsWith("/borrow") }
                .mapNotNull { (l, len) -> extOf(l.second, l.third)?.let { x -> Triple(l.third, x, len?.toLongOrNull() ?: 0L) } }.minByOrNull { EXTS.indexOf(it.second) }
            val nav = ls.firstOrNull { it.first.second.contains("application/atom+xml") && !it.first.first.contains("acquisition") && it.first.first != "alternate" && !it.first.second.contains("type=entry") }?.first?.third
            val cover = ls.firstOrNull { it.first.first.endsWith("image/thumbnail") } ?: ls.firstOrNull { it.first.first == "http://opds-spec.org/image" || it.first.first.endsWith("/cover") }
            if (best == null && nav == null) return@mapNotNull null
            Entry(e.str("id").ifEmpty { best?.first ?: nav!! }, e.str("title").ifEmpty { "Ohne Titel" }, e.all("author").joinToString(", ") { it.str("name") }.trim(),
                XmlRead.plain(e.str("summary").ifEmpty { e.str("content") }).take(1500), if (best == null) abs(base, nav!!) else null, best?.let { abs(base, it.first) }, best?.second.orEmpty(),
                cover?.first?.third?.takeIf { !it.startsWith("data:") }?.let { abs(base, it) }, best?.third ?: 0L)
        }
        val top = links(f).map { it.first }
        return Page(f.str("title"), entries, top.firstOrNull { it.first == "next" }?.let { abs(base, it.third) }, top.firstOrNull { it.first == "search" }?.let { abs(base, it.third) })
    }

    /** The address to ask for [words]: a template in the link itself, or in the small description file it points to ([desc]). */
    fun searchUrl(link: String, desc: ByteArray?, base: String, words: String): String? {
        val t = if (link.contains("{searchTerms", true) || link.contains("%7BsearchTerms", true)) link
            else desc?.let { d -> runCatching { XmlRead.parse(d).all("Url").let { l -> l.firstOrNull { it.attrs["type"].orEmpty().contains("atom") } ?: l.firstOrNull() }?.attrs?.get("template") }.getOrNull() } ?: return null
        val q = java.net.URLEncoder.encode(words, "UTF-8").replace("+", "%20")
        val filled = t.replace("%7B", "{", true).replace("%7D", "}", true).replace(Regex("\\{searchTerms\\??\\}", RegexOption.IGNORE_CASE), java.util.regex.Matcher.quoteReplacement(q)).replace(Regex("\\{[^}]*\\}"), "")
        return abs(base, filled)
    }

    enum class Kind(val label: String, val path: String, val hint: String) {
        KOMGA("Komga", "/opds/v1.2/catalog", "Adresse wie im Browser, dazu Benutzer und Passwort"),
        KAVITA("Kavita", "", "Die OPDS-Adresse aus Kavita › Einstellungen › Konto › „OPDS URL“ (Benutzer und Passwort leer lassen)"),
        CALIBRE("Calibre", "/opds", "Adresse des Calibre-Inhaltsservers oder von Calibre-Web"),
        OTHER("Anderer", "", "Die OPDS-Adresse des Servers"),
    }

    /** What the person typed as the address of the first page. */
    fun start(kind: Kind, typed: String): String {
        var a = typed.trim().trimEnd('/')
        if (!a.contains("://")) a = (if (LocalNet.isLocalHost(a.substringBefore('/').substringBeforeLast(':', a.substringBefore('/')))) "http://" else "https://") + a
        return if (kind.path.isEmpty() || a.contains("/opds")) a else a + kind.path
    }

    // ---- sign-in with „Digest“ (Calibre's own server) ----

    fun digest(header: String, user: String, pw: String, method: String, uri: String, cnonce: String): String? {
        val p = Regex("(\\w+)\\s*=\\s*(?:\"([^\"]*)\"|([^\\s,]+))").findAll(header.trim().removePrefix("Digest")).associate { it.groupValues[1].lowercase() to (it.groupValues[2].ifEmpty { it.groupValues[3] }) }
        val alg = p["algorithm"] ?: "MD5"
        val md = when (alg.uppercase()) { "MD5", "MD5-SESS" -> "MD5"; "SHA-256", "SHA-256-SESS" -> "SHA-256"; else -> return null }
        fun h(s: String) = java.security.MessageDigest.getInstance(md).digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
        val realm = p["realm"] ?: return null; val nonce = p["nonce"] ?: return null
        val qop = p["qop"]?.split(',')?.map { it.trim() }?.firstOrNull { it == "auth" }
        if (p["qop"] != null && qop == null) return null
        var a1 = h("$user:$realm:$pw"); if (alg.endsWith("-sess", true)) a1 = h("$a1:$nonce:$cnonce")
        val a2 = h("$method:$uri")
        val r = if (qop != null) h("$a1:$nonce:00000001:$cnonce:$qop:$a2") else h("$a1:$nonce:$a2")
        fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        return "Digest username=${q(user)}, realm=${q(realm)}, nonce=${q(nonce)}, uri=${q(uri)}, response=\"$r\", algorithm=$alg" +
            (if (qop != null) ", qop=$qop, nc=00000001, cnonce=\"$cnonce\"" else "") + (p["opaque"]?.let { ", opaque=${q(it)}" } ?: "")
    }
}
