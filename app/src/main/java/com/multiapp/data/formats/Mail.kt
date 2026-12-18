package com.multiapp.data.formats

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

data class Attachment(val name: String, val mime: String, val bytes: ByteArray, val cid: String? = null)

data class Mail(
    val subject: String, val from: String, val to: String, val cc: String, val date: String,
    val text: String?, val html: String?, val attachments: List<Attachment>,
)

/** E-mails saved as files: .eml (MIME) and Outlook .msg. Read-only; nothing is loaded from the internet. */
object Mails {
    fun open(f: File): Mail = if (f.extension.equals("msg", true)) Msg.read(f.readBytes()) else Eml.parse(f.readBytes())
}

object Eml {
    private class Part(val headers: Map<String, String>, val body: ByteArray)

    fun parse(raw: ByteArray): Mail {
        val top = split(raw)
        val texts = ArrayList<String>(); val htmls = ArrayList<String>(); val atts = ArrayList<Attachment>()
        walk(top, texts, htmls, atts, 0)
        val h = top.headers
        return Mail(decodeWords(h["subject"] ?: ""), decodeWords(h["from"] ?: ""), decodeWords(h["to"] ?: ""), decodeWords(h["cc"] ?: ""),
            h["date"]?.let { prettyDate(it) } ?: "", texts.joinToString("\n\n").ifBlank { null }, htmls.firstOrNull(), atts)
    }

    private fun prettyDate(d: String): String = runCatching {
        val z = java.time.ZonedDateTime.parse(d.trim().replace(Regex("\\s*\\(.*\\)$"), ""), java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)
        z.withZoneSameInstant(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("EEE, d. MMMM yyyy, HH:mm", java.util.Locale.GERMAN))
    }.getOrDefault(d.trim())

    /** Headers (folded lines joined, names lower-case) and the body after the first empty line. */
    private fun split(raw: ByteArray): Part {
        var i = 0
        var end = -1
        while (i < raw.size - 1) {
            if (raw[i] == '\n'.code.toByte() && raw[i + 1] == '\n'.code.toByte()) { end = i; i += 2; break }
            if (i < raw.size - 3 && raw[i] == '\r'.code.toByte() && raw[i + 1] == '\n'.code.toByte() && raw[i + 2] == '\r'.code.toByte() && raw[i + 3] == '\n'.code.toByte()) { end = i; i += 4; break }
            i++
        }
        if (end < 0) { end = raw.size; i = raw.size }
        val head = String(raw, 0, end, Charsets.ISO_8859_1).replace("\r\n", "\n").replace(Regex("\n[ \t]+"), " ")
        val headers = LinkedHashMap<String, String>()
        head.lines().forEach { l -> val k = l.substringBefore(':', ""); if (k.isNotBlank() && k.trim().lowercase() !in headers) headers[k.trim().lowercase()] = l.substringAfter(':').trim() }
        return Part(headers, raw.copyOfRange(i, raw.size))
    }

    fun param(header: String, name: String): String? {
        // RFC 2231 name*=utf-8''… first, then name="…"
        Regex("(?i)(?:^|;)\\s*$name\\*=([^;]+)").find(header)?.let { m ->
            val v = m.groupValues[1].trim().trim('"')
            val cs = v.substringBefore("'", "utf-8").ifBlank { "utf-8" }
            return runCatching { java.net.URLDecoder.decode(v.substringAfterLast("'").replace("+", "%2B"), cs) }.getOrDefault(v)
        }
        Regex("(?i)(?:^|;)\\s*$name\\*0\\*?=").find(header)?.let {
            val pieces = Regex("(?i)$name\\*(\\d+)(\\*?)=(\"[^\"]*\"|[^;]+)").findAll(header).sortedBy { it.groupValues[1].toInt() }.map { it.groupValues[3].trim('"') }.joinToString("")
            return runCatching { java.net.URLDecoder.decode(pieces.substringAfterLast("'").replace("+", "%2B"), pieces.substringBefore("'", "utf-8").ifBlank { "utf-8" }) }.getOrDefault(pieces)
        }
        return Regex("(?i)(?:^|;)\\s*$name=(\"([^\"]*)\"|([^;\\s]+))").find(header)?.let { m -> decodeWords(m.groupValues[2].ifEmpty { m.groupValues[3] }) }
    }

    private fun walk(p: Part, texts: MutableList<String>, htmls: MutableList<String>, atts: MutableList<Attachment>, depth: Int) {
        if (depth > 12) return
        val ct = p.headers["content-type"] ?: "text/plain"
        val type = ct.substringBefore(';').trim().lowercase()
        val body = decodeBody(p.body, p.headers["content-transfer-encoding"])
        val disp = p.headers["content-disposition"] ?: ""
        val name = param(disp, "filename") ?: param(ct, "name")
        when {
            type.startsWith("multipart/") -> {
                val b = param(ct, "boundary") ?: return
                val parts = splitMultipart(p.body, b)
                if (type == "multipart/alternative") {
                    // prefer HTML, keep the text too when there is no HTML
                    val sub = parts.map { split(it) }
                    val html = sub.lastOrNull { (it.headers["content-type"] ?: "").lowercase().contains("text/html") }
                    val chosen = html ?: sub.lastOrNull()
                    sub.forEach { if (it === chosen || (it.headers["content-type"] ?: "").lowercase().startsWith("multipart")) walk(it, texts, htmls, atts, depth + 1) }
                } else parts.forEach { walk(split(it), texts, htmls, atts, depth + 1) }
            }
            type == "message/rfc822" && !disp.startsWith("attachment", true) -> {
                val inner = parse(body)
                texts += "---------- Weitergeleitete Nachricht ----------\nVon: ${inner.from}\nBetreff: ${inner.subject}\n\n${inner.text ?: ""}"
                atts += inner.attachments
            }
            (type == "text/plain" || type == "text/html") && !disp.startsWith("attachment", true) && name == null -> {
                val cs = param(ct, "charset")
                val s = String(body, runCatching { Charset.forName(cs ?: "utf-8") }.getOrDefault(Charsets.UTF_8))
                if (type == "text/html") htmls += s else texts += s
            }
            else -> atts += Attachment(name ?: "Anhang", type, body, p.headers["content-id"]?.trim('<', '>', ' '))
        }
    }

    private fun splitMultipart(body: ByteArray, boundary: String): List<ByteArray> {
        val s = String(body, Charsets.ISO_8859_1)
        val delim = "--$boundary"
        val out = ArrayList<ByteArray>()
        var idx = s.indexOf(delim)
        while (idx >= 0) {
            var start = idx + delim.length
            if (s.startsWith("--", start)) break
            start = s.indexOf('\n', start).let { if (it < 0) return out else it + 1 }
            val next = s.indexOf("\n$delim", start).let { if (it < 0) s.length else it }
            var end = next
            if (end > start && s[end - 1] == '\r') end--
            out += s.substring(start, end).toByteArray(Charsets.ISO_8859_1)
            idx = if (next >= s.length) -1 else next + 1
        }
        return out
    }

    fun decodeBody(b: ByteArray, enc: String?): ByteArray = when (enc?.trim()?.lowercase()) {
        "base64" -> runCatching { java.util.Base64.getMimeDecoder().decode(String(b, Charsets.ISO_8859_1).filter { !it.isWhitespace() }) }.getOrDefault(b)
        "quoted-printable" -> qp(b, false)
        else -> b
    }

    fun qp(b: ByteArray, underscoreSpace: Boolean): ByteArray {
        val out = java.io.ByteArrayOutputStream(b.size)
        var i = 0
        while (i < b.size) {
            val c = b[i].toInt() and 0xff
            if (c == '='.code) {
                if (i + 1 < b.size && (b[i + 1] == '\n'.code.toByte())) { i += 2; continue }
                if (i + 2 < b.size && b[i + 1] == '\r'.code.toByte() && b[i + 2] == '\n'.code.toByte()) { i += 3; continue }
                val h = if (i + 2 < b.size) String(byteArrayOf(b[i + 1], b[i + 2]), Charsets.ISO_8859_1).toIntOrNull(16) else null
                if (h != null) { out.write(h); i += 3; continue }
            }
            out.write(if (underscoreSpace && c == '_'.code) ' '.code else c)
            i++
        }
        return out.toByteArray()
    }

    /** "=?UTF-8?Q?Gr=C3=BC=C3=9Fe?=" → "Grüße"; raw 8-bit headers are read as UTF-8. */
    fun decodeWords(s: String): String {
        val raw = runCatching { String(s.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8) }.getOrDefault(s).let { if (it.contains('\uFFFD')) s else it }
        return Regex("=\\?([^?]+)\\?([bBqQ])\\?([^?]*)\\?=(\\s+(?==\\?))?").replace(raw) { m ->
            val cs = runCatching { Charset.forName(m.groupValues[1].substringBefore('*')) }.getOrDefault(Charsets.UTF_8)
            val data = m.groupValues[3]
            val bytes = if (m.groupValues[2].equals("b", true)) runCatching { java.util.Base64.getDecoder().decode(data) }.getOrDefault(ByteArray(0))
                else qp(data.toByteArray(Charsets.ISO_8859_1), true)
            String(bytes, cs)
        }
    }
}

/**
 * Outlook .msg: a Compound File (the old Office container) with the mail's fields as "streams"
 * named __substg1.0_<property><type>. Only the fields shown here are read.
 */
object Msg {
    private class Entry(val name: String, val type: Int, val start: Int, val size: Long, val left: Int, val right: Int, val child: Int)

    fun read(b: ByteArray): Mail {
        val cfb = Cfb(b)
        val root = cfb.entries[0]
        fun streams(dir: Int): Map<String, Int> {
            val out = HashMap<String, Int>()
            fun visit(i: Int) {
                if (i < 0 || i >= cfb.entries.size) return
                val e = cfb.entries[i]
                out[e.name] = i
                visit(e.left); visit(e.right)
            }
            visit(cfb.entries[dir].child)
            return out
        }
        val top = streams(0)
        fun str(map: Map<String, Int>, prop: String): String? {
            map["__substg1.0_${prop}001F"]?.let { return String(cfb.data(it), Charsets.UTF_16LE).trimEnd('\u0000') }
            map["__substg1.0_${prop}001E"]?.let { return String(cfb.data(it), Charset.forName("windows-1252")).trimEnd('\u0000') }
            return null
        }
        fun bin(map: Map<String, Int>, prop: String): ByteArray? = map["__substg1.0_${prop}0102"]?.let { cfb.data(it) }
        val subject = str(top, "0037") ?: ""
        val fromName = str(top, "0C1A") ?: ""
        val fromAddr = str(top, "5D01") ?: str(top, "0C1F") ?: ""
        val to = str(top, "0E04") ?: ""
        val cc = str(top, "0E03") ?: ""
        val body = str(top, "1000")
        val html = bin(top, "1013")?.let { String(it, Charsets.UTF_8) } ?: str(top, "1013")
        // the date is in the headers when there are any
        val headers = str(top, "007D") ?: ""
        val date = Regex("(?im)^Date:\\s*(.+)$").find(headers)?.groupValues?.get(1)?.let { Eml.parse("Date: $it\n\n".toByteArray()).date } ?: ""
        val atts = ArrayList<Attachment>()
        top.filterKeys { it.startsWith("__attach_version1.0_") }.values.forEach { dir ->
            val m = streams(dir)
            val name = str(m, "3707") ?: str(m, "3704") ?: "Anhang"
            val data = bin(m, "3701") ?: return@forEach
            atts += Attachment(name, str(m, "370E") ?: "application/octet-stream", data, str(m, "3712"))
        }
        val from = if (fromAddr.isNotBlank() && fromAddr != fromName) "$fromName <$fromAddr>" else fromName
        return Mail(subject, from, to, cc, date, body, html, atts)
    }

    /** Minimal reader of the Compound File Binary format (v3 and v4). */
    private class Cfb(val b: ByteArray) {
        val bb: ByteBuffer = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        val sectorSize = 1 shl bb.getShort(30).toInt()
        val miniSize = 1 shl bb.getShort(32).toInt()
        val fat = ArrayList<Int>()
        val entries = ArrayList<Entry>()
        val miniFat = ArrayList<Int>()
        val miniCutoff = bb.getInt(56)
        var miniStream = ByteArray(0)

        init {
            if (bb.getLong(0) != 0xE11AB1A1E011CFD0uL.toLong()) error("Keine Outlook-Nachricht")
            val difat = ArrayList<Int>()
            for (i in 0 until 109) bb.getInt(76 + i * 4).let { if (it >= 0) difat += it }
            var difSec = bb.getInt(68)
            var guard = 0
            while (difSec >= 0 && guard++ < 10_000) {
                val off = (difSec + 1) * sectorSize
                for (i in 0 until sectorSize / 4 - 1) bb.getInt(off + i * 4).let { if (it >= 0) difat += it }
                difSec = bb.getInt(off + sectorSize - 4)
            }
            difat.forEach { s -> val off = (s + 1) * sectorSize; for (i in 0 until sectorSize / 4) if (off + i * 4 + 4 <= b.size) fat += bb.getInt(off + i * 4) }
            val dir = chain(bb.getInt(48))
            dir.forEach { s ->
                val off = (s + 1) * sectorSize
                for (k in 0 until sectorSize / 128) {
                    val o = off + k * 128
                    if (o + 128 > b.size) break
                    val nameLen = bb.getShort(o + 64).toInt()
                    val name = if (nameLen >= 2) String(b, o, minOf(nameLen - 2, 62), Charsets.UTF_16LE) else ""
                    entries += Entry(name, b[o + 66].toInt(), bb.getInt(o + 116), bb.getInt(o + 120).toLong() and 0xffffffffL,
                        bb.getInt(o + 68), bb.getInt(o + 72), bb.getInt(o + 76))
                }
            }
            chain(bb.getInt(60)).forEach { s -> val off = (s + 1) * sectorSize; for (i in 0 until sectorSize / 4) miniFat += bb.getInt(off + i * 4) }
            entries.firstOrNull()?.let { r -> miniStream = readChain(r.start, r.size) }
        }

        fun chain(start: Int): List<Int> {
            val out = ArrayList<Int>()
            var s = start
            while (s >= 0 && s < fat.size && out.size < 1_000_000) { out += s; s = fat[s] }
            return out
        }

        fun readChain(start: Int, size: Long): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            chain(start).forEach { s -> val off = (s + 1) * sectorSize; if (off < b.size) out.write(b, off, minOf(sectorSize, b.size - off)) }
            return out.toByteArray().copyOf(minOf(size, out.size().toLong()).toInt())
        }

        fun data(i: Int): ByteArray {
            val e = entries[i]
            if (e.size >= miniCutoff) return readChain(e.start, e.size)
            val out = java.io.ByteArrayOutputStream()
            var s = e.start
            var n = 0
            while (s >= 0 && s < miniFat.size && n++ < 1_000_000) {
                val off = s * miniSize
                if (off + miniSize <= miniStream.size) out.write(miniStream, off, miniSize)
                s = miniFat[s]
            }
            return out.toByteArray().copyOf(minOf(e.size, out.size().toLong()).toInt())
        }
    }
}
