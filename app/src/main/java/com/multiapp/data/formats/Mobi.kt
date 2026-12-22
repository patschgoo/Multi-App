package com.multiapp.data.formats

import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Kindle books without copy protection: MOBI (Mobipocket / KF7), AZW and AZW3 (KF8), also both in one file
 * (then the KF8 part is shown, the older part only when that fails). Pure parser without Android, so it is tested
 * on the JVM: PalmDB records, MOBI header and EXTH, PalmDOC (LZ77) and HUFF/CDIC text compression, the KF8
 * skeleton and fragment tables that rebuild the XHTML files, the table of contents (NCX index) and the pictures.
 *
 * Text is unpacked the first time a chapter is needed, so a cover for the Bibliothek ([cover]) is quick.
 * Books with DRM, Topaz and KFX can't be opened; the message says so.
 */
class Mobi(private val data: ByteArray, private val fallbackTitle: String) : Book {
    constructor(f: File) : this(read(f), f.nameWithoutExtension)

    private val count: Int
    private val starts: IntArray
    private val h0: Header
    private val main: Header

    init {
        if (data.size < 78) error("Keine gültige MOBI-Datei")
        if (ascii(data, 0, 3) == "TPZ") error("Kindle-Topaz-Bücher werden nicht unterstützt")
        if (ascii(data, 0, 4) == "CONT" || ascii(data, 1, 6) == "DRMION") error("Kindle-KFX-Bücher werden nicht unterstützt")
        val type = ascii(data, 60, 8)
        if (type != "BOOKMOBI" && type != "TEXtREAd") error("Keine gültige MOBI-Datei")
        count = u16(data, 76)
        if (count < 2 || 78 + count * 8 > data.size) error("Keine gültige MOBI-Datei")
        starts = IntArray(count + 1)
        for (i in 0 until count) starts[i] = u32(data, 78 + i * 8).toInt().coerceIn(0, data.size)
        starts[count] = data.size
        // broken record lists: never a record with a negative length
        for (i in count - 1 downTo 0) if (starts[i] > starts[i + 1]) starts[i] = starts[i + 1]
        h0 = Header(0, rec(0))
        if (h0.encryption != 0) error(DRM)
        var m = h0
        // a combined file: KF8 after a record "BOUNDARY" (EXTH 121 names it; else looked for)
        val boundary = h0.exthInt(121)?.takeIf { it in 1 until count }
            ?: (1 until count).firstOrNull { starts[it + 1] - starts[it] == 8 && ascii(data, starts[it], 8) == "BOUNDARY" }?.plus(1)
        if (h0.version < 8 && boundary != null && boundary in 1 until count) {
            for (c in listOf(boundary, boundary + 1)) {
                if (c >= count) continue
                val r = rec(c)
                if (r.size > 24 && ascii(r, 16, 4) == "MOBI") { val h = Header(c, r); if (h.version >= 8) { m = h; break } }
            }
        }
        if (m.encryption != 0) error(DRM)
        main = m
    }

    private fun rec(i: Int): ByteArray = if (i in 0 until count) data.copyOfRange(starts[i], starts[i + 1]) else ByteArray(0)

    override val title: String = (h0.exthString(503) ?: h0.fullName() ?: "").trim().ifBlank { fallbackTitle }
    override val author: String = h0.exthAll(100).joinToString(", ") { it.trim() }

    // ---------------------------------------------------------------------------------------- headers

    private inner class Header(val base: Int, val r0: ByteArray) {
        val compression = u16(r0, 0)
        val textRecords = u16(r0, 8)
        val hasMobi = r0.size >= 24 && ascii(r0, 16, 4) == "MOBI"
        /** 0 = none; PalmDOC files keep the reading position there instead */
        val encryption = if (hasMobi) u16(r0, 12) else 0
        val headerLen = if (hasMobi) u32(r0, 20).toInt() else 0
        val encoding = if (hasMobi) u32(r0, 28).toInt() else 1252
        val version = if (hasMobi) field(0x24).toInt() else 0
        val extraFlags = if (hasMobi && headerLen >= 0xE4 && r0.size >= 0xF4 && u32(r0, 0x68) >= 5) u16(r0, 0xF2) else 0
        private val exth: List<Pair<Int, ByteArray>> = readExth()

        fun field(off: Int): Long = if (hasMobi && off + 4 <= 16 + headerLen && off + 4 <= r0.size) u32(r0, off) else NONE

        /** a record number from the header, counted from this header's record (KF8 in a combined file) */
        fun index(off: Int): Int? = field(off).takeIf { it != NONE && it < Int.MAX_VALUE }?.let { (it + base).toInt() }?.takeIf { it in 0 until count }

        val charset get() = if (encoding == 65001) Charsets.UTF_8 else charset("windows-1252")

        fun fullName(): String? {
            val o = field(0x54); val l = field(0x58)
            if (o == NONE || l == NONE || o + l > r0.size || l <= 0) return null
            return String(r0, o.toInt(), l.toInt(), charset)
        }

        private fun readExth(): List<Pair<Int, ByteArray>> {
            if (!hasMobi || field(0x80) == NONE || field(0x80) and 0x40 == 0L) return emptyList()
            val s = 16 + headerLen
            if (s + 12 > r0.size || ascii(r0, s, 4) != "EXTH") return emptyList()
            val n = u32(r0, s + 8).toInt()
            val out = ArrayList<Pair<Int, ByteArray>>()
            var p = s + 12
            repeat(n.coerceAtMost(10_000)) {
                if (p + 8 > r0.size) return out
                val t = u32(r0, p).toInt(); val l = u32(r0, p + 4).toInt()
                if (l < 8 || p + l > r0.size) return out
                out += t to r0.copyOfRange(p + 8, p + l)
                p += l
            }
            return out
        }

        fun exthAll(t: Int): List<String> = exth.filter { it.first == t }.map { String(it.second, charset) }
        fun exthString(t: Int): String? = exthAll(t).firstOrNull()?.ifBlank { null }
        fun exthInt(t: Int): Int? = exth.firstOrNull { it.first == t && it.second.size >= 4 }?.let { u32(it.second, 0).toInt() }
    }

    // ---------------------------------------------------------------------------------------- text

    /** The whole text of the book as unpacked bytes. */
    private fun rawText(h: Header): ByteArray {
        val out = ByteArrayOutputStream()
        val huff = if (h.compression == HUFF) {
            val first = h.index(0x70) ?: error("HUFF-Tabelle fehlt")
            val n = h.field(0x74).toInt().coerceIn(1, 64)
            Huff(rec(first), (1 until n).map { rec(first + it) })
        } else null
        for (i in 1..h.textRecords) {
            val r = trimTrailing(rec(h.base + i), h.extraFlags)
            when (h.compression) {
                1 -> out.write(r)
                2 -> out.write(palmDoc(r))
                HUFF -> out.write(huff!!.unpack(r))
                else -> error("Unbekannte Komprimierung (${h.compression})")
            }
        }
        return out.toByteArray()
    }

    private class Part(val title: String, val html: String)

    private class Built(val parts: List<Part>, val toc: List<TocItem>, val flows: List<String>)

    private val built: Built by lazy {
        if (main !== h0) runCatching { kf8(main) }.getOrNull()?.let { return@lazy it }
        if (h0.version >= 8) kf8(h0) else if (h0.hasMobi) mobi7(h0) else palm(h0)
    }

    override val chapters: List<Chapter> by lazy { built.parts.mapIndexed { i, p -> Chapter(p.title, "part$i.html") } }
    override val toc: List<TocItem> by lazy { built.toc }

    /** PalmDOC without MOBI header: plain text. */
    private fun palm(h: Header): Built {
        val text = String(rawText(h), h.charset)
        val parts = TextBook.split(text).map { (t, body) -> Part(t, page(t, body)) }
        return Built(parts, parts.mapIndexed { i, p -> TocItem(p.title, i, null, 0) }, emptyList())
    }

    /** Mobipocket (KF7): one HTML stream with <mbp:pagebreak/>, links as filepos=, pictures as recindex=. */
    private fun mobi7(h: Header): Built {
        val raw = rawText(h)
        // ISO-8859-1 keeps every byte as one character, so positions in the text stay byte positions
        var s = String(raw, Charsets.ISO_8859_1)
        val ncx = runCatching { ncx(h) }.getOrDefault(emptyList())
        val targets = (Regex("""filepos\s*=\s*["']?0*(\d+)""", RegexOption.IGNORE_CASE).findAll(s).mapNotNull { it.groupValues[1].toIntOrNull() } +
            ncx.map { it.pos }).filter { it in 0 until s.length }.distinct().sortedDescending()
        val sb = StringBuilder(s)
        for (t in targets) {
            var p = t
            // inside a tag: in front of it instead
            val lt = s.lastIndexOf('<', p); val gt = s.lastIndexOf('>', p - 1)
            if (lt > gt && s.getOrNull(p) != '<') p = lt
            sb.insert(p, "<a id=\"fp$t\"></a>")
        }
        s = sb.toString()
        s = Regex("""filepos\s*=\s*["']?0*(\d+)["']?""", RegexOption.IGNORE_CASE).replace(s) { "href=\"@fp:${it.groupValues[1]}\"" }
        val firstImage = h.index(0x6C)
        s = Regex("""(<img\b[^>]*?)\b(?:hi|lo)?recindex\s*=\s*["']?0*(\d+)["']?""", RegexOption.IGNORE_CASE).replace(s) { m ->
            val n = m.groupValues[2].toIntOrNull() ?: 0
            val r = if (firstImage != null && n > 0) firstImage + n - 1 else -1
            "${m.groupValues[1]}src=\"${imagePath(r)}\""
        }
        s = Regex("<guide>.*?</guide>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).replace(s, "")
        val bodyAt = Regex("<body[^>]*>", RegexOption.IGNORE_CASE).find(s)?.range?.last?.plus(1) ?: 0
        val bodyEnd = s.lastIndexOf("</body>", ignoreCase = true).takeIf { it >= bodyAt } ?: s.length
        val body = s.substring(bodyAt, bodyEnd)
        // pages without text or pictures (only anchors) join the next page
        val pieces = ArrayList<String>()
        var carry = ""
        for (piece in body.split(Regex("<mbp:pagebreak[^>]*>", RegexOption.IGNORE_CASE))) {
            val p = carry + String(piece.toByteArray(Charsets.ISO_8859_1), h.charset)
            if (p.contains("<img", true) || p.replace(Regex("<[^>]*>"), "").replace("&nbsp;", " ").isNotBlank()) { pieces += p; carry = "" } else carry = p
        }
        if (carry.isNotEmpty()) { if (pieces.isEmpty()) pieces += carry else pieces[pieces.lastIndex] = pieces.last() + carry }
        if (pieces.isEmpty()) pieces += "<p></p>"
        val where = HashMap<String, Int>()
        pieces.forEachIndexed { i, p -> Regex("id=\"fp(\\d+)\"").findAll(p).forEach { where[it.groupValues[1]] = i } }
        val ncxByChapter = ncx.groupBy { where[it.pos.toString()] }
        val parts = pieces.mapIndexed { i, p ->
            val html = p.replace(Regex("href=\"@fp:0*(\\d+)\"")) { m ->
                val id = m.groupValues[1]
                where[id]?.let { "href=\"part$it.html#fp$id\"" } ?: "href=\"#\""
            }
            val t = heading(html) ?: ncxByChapter[i]?.firstOrNull()?.label ?: "Abschnitt ${i + 1}"
            Part(t, page(t, html))
        }
        val toc = ncx.filter { it.pos >= 0 }.mapNotNull { e -> where[e.pos.toString()]?.let { TocItem(e.label.ifBlank { "…" }, it, "fp${e.pos}", e.depth) } }
        return Built(parts, toc.ifEmpty { parts.mapIndexed { i, p -> TocItem(p.title, i, null, 0) } }, emptyList())
    }

    /** KF8 (AZW3): the text is rebuilt from skeletons with their fragments put in; CSS lives in further flows. */
    private fun kf8(h: Header): Built {
        val raw = String(rawText(h), Charsets.ISO_8859_1)
        // with one flow or none the FDST number can be anything
        val fdst = h.index(0xC0)?.takeIf { h.field(0xC4).let { n -> n != NONE && n > 1 } }?.let { rec(it) }
        val flowStarts = if (fdst != null && fdst.size >= 12 && ascii(fdst, 0, 4) == "FDST") {
            val n = u32(fdst, 8).toInt().coerceAtMost((fdst.size - 12) / 8)
            (0 until n).map { u32(fdst, 12 + it * 8).toInt() }
        } else listOf(0)
        val flows = flowStarts.mapIndexed { i, st -> raw.substring(st.coerceIn(0, raw.length), (flowStarts.getOrNull(i + 1) ?: raw.length).coerceIn(st.coerceIn(0, raw.length), raw.length)) }
        val text = flows.firstOrNull() ?: raw
        val skel = index(h.index(0xFC) ?: error("KF8: Skelett-Tabelle fehlt"))
        val frag = index(h.index(0xF8) ?: error("KF8: Fragment-Tabelle fehlt"))
        class Frag(val insert: Int, val selector: String, val start: Int, val length: Int)
        val frags = frag.entries.map { e ->
            Frag(e.text.toIntOrNull() ?: 0, e.tags[2]?.firstOrNull()?.let { frag.ctoc[it] } ?: "", e.tags[6]?.getOrNull(0) ?: 0, e.tags[6]?.getOrNull(1) ?: 0)
        }
        val parts = ArrayList<String>()
        val ranges = ArrayList<IntRange>()
        val fragPart = IntArray(frags.size)
        val ncx = runCatching { ncx(h) }.getOrDefault(emptyList())
        // places inside a fragment that links or the contents point to (fragment → offsets), so they get an anchor there
        val wanted = HashMap<Int, MutableSet<Int>>()
        KF8_LINK.findAll(text).forEach { m -> wanted.getOrPut(base32(m.groupValues[1])) { sortedSetOf() } += base32(m.groupValues[2]) }
        ncx.forEach { e -> if (e.fid != null) wanted.getOrPut(e.fid) { sortedSetOf() } += e.off }
        val anchored = HashSet<String>()
        var fp = 0
        for (e in skel.entries) {
            val fragCount = e.tags[1]?.firstOrNull() ?: 0
            val skelPos = e.tags[6]?.getOrNull(0) ?: continue
            val skelLen = e.tags[6]?.getOrNull(1) ?: 0
            var baseptr = skelPos + skelLen
            var sk = text.substring(skelPos.coerceIn(0, text.length), baseptr.coerceIn(0, text.length))
            val marks = ArrayList<Pair<Int, String>>()
            repeat(fragCount) { nth ->
                val f = frags.getOrNull(fp) ?: return@repeat
                val slice = text.substring(baseptr.coerceIn(0, text.length), (baseptr + f.length).coerceIn(0, text.length))
                var ins = f.insert - skelPos
                val head = sk.substring(0, ins.coerceIn(0, sk.length)); val tail = sk.substring(ins.coerceIn(0, sk.length))
                if (ins !in 0..sk.length || tail.indexOf('>') < tail.indexOf('<') || head.lastIndexOf('>') < head.lastIndexOf('<')) {
                    // broken insert position: after the opening tag the selector names (aid='…')
                    val aid = Regex("aid='([^']+)'").find(f.selector)?.groupValues?.get(1)
                    val at = aid?.let { a -> Regex("<[^>]*\\said=['\"]${Regex.escape(a)}['\"][^>]*>").find(sk) }
                    ins = at?.range?.last?.plus(1) ?: ins.coerceIn(0, sk.length)
                }
                sk = sk.substring(0, ins) + slice + sk.substring(ins)
                for (i in marks.indices) if (marks[i].first >= ins) marks[i] = marks[i].first + slice.length to marks[i].second
                wanted[fp]?.forEach { off -> if (off in 0..slice.length && (nth > 0 || off > 0)) marks += ins + off to "kp${fp}_$off" }
                baseptr += f.length
                fragPart[fp] = parts.size
                fp++
            }
            ranges += skelPos until baseptr
            // from the end, so the places before stay right; never inside a tag
            for ((p, id) in marks.sortedByDescending { it.first }) {
                val lt = sk.lastIndexOf('<', p - 1)
                val at = if (p > 0 && lt >= 0 && sk.indexOf('>', lt) >= p) lt else p
                sk = sk.substring(0, at) + "<a id=\"$id\"></a>" + sk.substring(at)
                anchored += id
            }
            parts += sk
        }
        if (parts.isEmpty()) error("KF8: keine Kapitel")
        val cs = h.charset
        val firstImage = h.index(0x6C)
        fun rewrite(s: String, prefix: String): String {
            var x = Regex("kindle:embed:([0-9A-Va-v]{4})(\\?mime=[^\"')\\s]*)?").replace(s) { m ->
                val n = base32(m.groupValues[1])
                imagePath(embedRecord(firstImage, n), prefix)
            }
            x = Regex("kindle:flow:([0-9A-Va-v]{4})(\\?mime=([^\"')\\s]*))?").replace(x) { m ->
                "${prefix}flow/${base32(m.groupValues[1])}.${if (m.groupValues[3].contains("svg")) "svg" else "css"}"
            }
            x = KF8_LINK.replace(x) { m ->
                val fid = base32(m.groupValues[1])
                val id = "kp${fid}_${base32(m.groupValues[2])}"
                "${prefix}part${fragPart.getOrElse(fid) { 0 }}.html" + if (id in anchored) "#$id" else ""
            }
            return x
        }
        val out = parts.mapIndexed { i, p ->
            val html = openTags(rewrite(String(p.toByteArray(Charsets.ISO_8859_1), cs), "").replaceFirst(Regex("^\\s*<\\?xml[^>]*\\?>"), ""))
            Part(heading(html) ?: "Abschnitt ${i + 1}", html)
        }
        val css = flows.map { rewrite(String(it.toByteArray(Charsets.ISO_8859_1), cs), "../") }
        val toc = ncx.mapNotNull { e ->
            val part = e.fid?.let { fragPart.getOrNull(it) } ?: ranges.indexOfFirst { e.pos in it }.takeIf { it >= 0 }
            part?.let { TocItem(e.label.ifBlank { "…" }, it, e.fid?.let { f -> "kp${f}_${e.off}" }?.takeIf { a -> a in anchored }, e.depth) }
        }
        return Built(out, toc.ifEmpty { out.mapIndexed { i, p -> TocItem(p.title, i, null, 0) } }, css)
    }

    /** KF8 picture n (counted from 1): in a combined file the pictures may be counted from the older part's first picture. */
    private fun embedRecord(firstImage: Int?, n: Int): Int {
        val cands = listOfNotNull(firstImage, h0.index(0x6C)).distinct().map { it + n - 1 }
        return cands.firstOrNull { imageExt(rec(it)) != null } ?: cands.firstOrNull() ?: -1
    }

    private fun imagePath(r: Int, prefix: String = ""): String = "${prefix}img/$r.${if (r >= 0) imageExt(rec(r)) ?: "bin" else "bin"}"

    /** One entry of the table of contents: a place in the text ([pos]) or, in KF8, a fragment ([fid]). */
    private class NcxEntry(val pos: Int, val fid: Int?, val label: String, val depth: Int, val off: Int = 0)

    private fun ncx(h: Header): List<NcxEntry> {
        val i = h.index(0xF4) ?: return emptyList()
        val idx = index(i)
        val es = idx.entries
        fun entry(e: IndexEntry, depth: Int): NcxEntry? {
            val pos = e.tags[1]?.firstOrNull() ?: -1
            val fid = e.tags[6]?.firstOrNull()
            if (pos < 0 && fid == null) return null
            val label = e.tags[3]?.firstOrNull()?.let { idx.ctoc[it] } ?: ""
            return NcxEntry(pos, fid, String(label.toByteArray(Charsets.ISO_8859_1), h.charset).trim(), depth, e.tags[6]?.getOrNull(1) ?: 0)
        }
        // entries are not always stored in reading order: walk parents and their children when the index says so
        if (es.none { it.tags[22] != null }) return es.mapNotNull { entry(it, it.tags[4]?.firstOrNull() ?: 0) }
        val out = ArrayList<NcxEntry>()
        val seen = HashSet<Int>()
        fun visit(k: Int, depth: Int) {
            if (k !in es.indices || !seen.add(k) || depth > 20) return
            entry(es[k], depth)?.let { out += it }
            val a = es[k].tags[22]?.firstOrNull(); val b = es[k].tags[23]?.firstOrNull()
            if (a != null && b != null) for (c in a..b) visit(c, depth + 1)
        }
        es.indices.filter { es[it].tags[21] == null }.forEach { visit(it, 0) }
        return out
    }

    // ---------------------------------------------------------------------------------------- INDX tables

    private class IndexEntry(val text: String, val tags: Map<Int, List<Int>>)
    private class Index(val entries: List<IndexEntry>, val ctoc: Map<Int, String>)

    private fun index(at: Int): Index {
        val d = rec(at)
        if (d.size < 56 || ascii(d, 0, 4) != "INDX") error("INDX fehlt")
        val hlen = u32(d, 4).toInt()
        val n = u32(d, 24).toInt().coerceIn(0, 10_000)
        val nctoc = u32(d, 52).toInt().coerceIn(0, 1000)
        val ctoc = HashMap<Int, String>()
        for (j in 0 until nctoc) {
            val c = rec(at + n + 1 + j)
            var off = 0
            while (off < c.size && c[off].toInt() != 0) {
                val start = off
                val (used, len) = vwi(c, off)
                off += used
                if (off + len > c.size) break
                ctoc[start + j * 0x10000] = String(c, off, len, Charsets.ISO_8859_1)
                off += len
            }
        }
        // TAGX: which tags each entry has
        if (hlen + 12 > d.size || ascii(d, hlen, 4) != "TAGX") error("TAGX fehlt")
        val first = u32(d, hlen + 4).toInt()
        val cbCount = u32(d, hlen + 8).toInt()
        val table = (12 until first step 4).filter { hlen + it + 3 < d.size }.map { o -> IntArray(4) { k -> d[hlen + o + k].toInt() and 0xFF } }
        val entries = ArrayList<IndexEntry>()
        for (r in at + 1..at + n) {
            val x = rec(r)
            if (x.size < 28 || ascii(x, 0, 4) != "INDX") continue
            val idxt = u32(x, 20).toInt(); val cnt = u32(x, 24).toInt()
            val pos = IntArray(cnt + 1) { j -> if (j == cnt) idxt else u16(x, idxt + 4 + 2 * j) }
            for (j in 0 until cnt) {
                val sp = pos[j]; val ep = pos[j + 1]
                if (sp >= x.size) continue
                val tl = x[sp].toInt() and 0xFF
                val text = String(x, sp + 1, tl.coerceAtMost(x.size - sp - 1), Charsets.ISO_8859_1)
                entries += IndexEntry(text, tagMap(cbCount, table, x, sp + 1 + tl, ep))
            }
        }
        return Index(entries, ctoc)
    }

    private fun tagMap(cbCount: Int, table: List<IntArray>, d: ByteArray, start: Int, end: Int): Map<Int, List<Int>> {
        class T(val tag: Int, val count: Int?, val bytes: Int?, val per: Int)
        val tags = ArrayList<T>()
        var cbi = 0
        var dataStart = start + cbCount
        for ((tag, per, mask0, endFlag) in table.map { listOf(it[0], it[1], it[2], it[3]) }) {
            if (endFlag == 1) { cbi++; continue }
            if (start + cbi >= d.size) break
            var mask = mask0
            var value = (d[start + cbi].toInt() and 0xFF) and mask
            if (value == 0) continue
            if (value == mask) {
                if (Integer.bitCount(mask) > 1) {
                    val (used, v) = vwi(d, dataStart); dataStart += used
                    tags += T(tag, null, v, per)
                } else tags += T(tag, 1, null, per)
            } else {
                while (mask and 1 == 0) { mask = mask shr 1; value = value shr 1 }
                tags += T(tag, value, null, per)
            }
        }
        val out = HashMap<Int, List<Int>>()
        for (t in tags) {
            val values = ArrayList<Int>()
            if (t.count != null) {
                repeat(t.count * t.per) { if (dataStart < end) { val (used, v) = vwi(d, dataStart); dataStart += used; values += v } }
            } else {
                var used = 0
                while (used < t.bytes!! && dataStart < end) { val (u, v) = vwi(d, dataStart); dataStart += u; used += u; values += v }
            }
            out[t.tag] = values
        }
        return out
    }

    // ---------------------------------------------------------------------------------------- files for the reader

    override fun resource(path: String): ByteArray? {
        val p = path.substringAfterLast('/', path).let { if (path.contains("img/")) "img/$it" else if (path.contains("flow/")) "flow/$it" else it }
        return when {
            p.startsWith("part") && p.endsWith(".html") -> built.parts.getOrNull(p.removePrefix("part").removeSuffix(".html").toIntOrNull() ?: -1)?.html?.toByteArray()
            p.startsWith("img/") -> p.removePrefix("img/").substringBefore('.').toIntOrNull()?.let { r -> rec(r).takeIf { imageExt(it) != null } }
            p.startsWith("flow/") -> p.removePrefix("flow/").substringBefore('.').toIntOrNull()?.let { built.flows.getOrNull(it)?.toByteArray() }
            else -> null
        }
    }

    override fun listedCover(): ByteArray? {
        val first = h0.index(0x6C) ?: return null
        val off = h0.exthInt(201) ?: return null
        return rec(first + off).takeIf { imageExt(it) != null }
    }

    override fun cover(): ByteArray? = listedCover() ?: h0.index(0x6C)?.let { first ->
        (first until minOf(count, first + 8)).asSequence().map { rec(it) }.firstOrNull { imageExt(it) != null && it.size > 2000 }
    }

    companion object {
        val EXT = setOf("mobi", "azw", "azw3")
        const val DRM = "Mit DRM geschützt – kann nicht geöffnet werden"
        private const val NONE = 0xFFFFFFFFL
        private const val HUFF = 17480

        private fun read(f: File): ByteArray {
            if (f.length() > 300L * 1024 * 1024) error("Die Datei ist zu groß zum Anzeigen.")
            return f.readBytes()
        }

        /** Title and author from the first record only (for the Bibliothek), without reading the whole file. */
        fun info(f: File): Pair<String, String>? = runCatching {
            f.inputStream().use { ins ->
                fun take(n: Int): ByteArray {
                    val b = ByteArray(n); var got = 0
                    while (got < n) { val r = ins.read(b, got, n - got); if (r < 0) break; got += r }
                    return if (got == n) b else b.copyOf(got)
                }
                val head = take(78 + 8 * 2)
                if (head.size < 78 + 16) return null
                val end = u32(head, 78 + 8).toInt().coerceIn(0, 4 * 1024 * 1024)
                val rest = if (end > head.size) take(end - head.size) else ByteArray(0)
                Mobi(head + rest, f.nameWithoutExtension).let { it.title to it.author }
            }
        }.getOrNull()

        /** Just the cover (for the Bibliothek), without unpacking the text. */
        fun cover(f: File): ByteArray? = runCatching { Mobi(f).cover() }.getOrNull()

        internal fun u16(b: ByteArray, o: Int): Int = if (o + 2 > b.size || o < 0) 0 else ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
        internal fun u32(b: ByteArray, o: Int): Long = if (o + 4 > b.size || o < 0) 0 else
            ((b[o].toLong() and 0xFF) shl 24) or ((b[o + 1].toLong() and 0xFF) shl 16) or ((b[o + 2].toLong() and 0xFF) shl 8) or (b[o + 3].toLong() and 0xFF)
        private fun ascii(b: ByteArray, o: Int, n: Int): String = if (o < 0 || o + n > b.size) "" else String(b, o, n, Charsets.ISO_8859_1)

        /** Forward variable-width number of the INDX tables (the last byte has the top bit): bytes used and value. */
        private fun vwi(b: ByteArray, o: Int): Pair<Int, Int> {
            var v = 0; var used = 0
            while (o + used < b.size) {
                val c = b[o + used].toInt() and 0xFF
                used++
                v = (v shl 7) or (c and 0x7F)
                if (c and 0x80 != 0 || used >= 5) break
            }
            return used to v
        }

        private val KF8_LINK = Regex("kindle:pos:fid:([0-9A-Va-v]{4}):off:([0-9A-Va-v]{10})")
        private val VOID = setOf("area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "source", "track", "wbr")
        private val SELF_CLOSED = Regex("<([A-Za-z][A-Za-z0-9:]*)((?:\\s[^<>]*?)?)\\s*/>")

        /**
         * KF8 pages are XHTML but shown as HTML, where „<a id="x"/>“ stays open and swallows the text after it:
         * written as „<a id="x"></a>“ (second check 23).
         */
        fun openTags(html: String): String = SELF_CLOSED.replace(html) { m ->
            val (tag, attrs) = m.destructured
            if (tag.lowercase() in VOID) m.value else "<$tag$attrs></$tag>"
        }

        fun base32(s: String): Int = s.uppercase().fold(0) { a, c -> a * 32 + "0123456789ABCDEFGHIJKLMNOPQRSTUV".indexOf(c).coerceAtLeast(0) }

        fun imageExt(b: ByteArray): String? = when {
            b.size > 3 && b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() -> "jpg"
            b.size > 8 && b[0] == 0x89.toByte() && b[1] == 'P'.code.toByte() && b[2] == 'N'.code.toByte() -> "png"
            b.size > 6 && b[0] == 'G'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte() -> "gif"
            b.size > 2 && b[0] == 'B'.code.toByte() && b[1] == 'M'.code.toByte() && b.size > 54 -> "bmp"
            b.size > 12 && ascii(b, 0, 4) == "RIFF" && ascii(b, 8, 4) == "WEBP" -> "webp"
            else -> null
        }

        /**
         * Removes the extra entries at the end of a text record ([flags] from the MOBI header): one backwards-counted
         * size per set bit above the lowest, then the multibyte overlap when the lowest bit is set.
         */
        fun trimTrailing(r: ByteArray, flags: Int): ByteArray {
            if (flags == 0) return r
            var size = r.size
            var f = flags shr 1
            while (f != 0) {
                if (f and 1 != 0 && size > 0) {
                    var v = 0; var bit = 0; var p = size
                    while (p > 0) {
                        val c = r[p - 1].toInt() and 0xFF
                        v = v or ((c and 0x7F) shl bit)
                        bit += 7; p--
                        if (c and 0x80 != 0 || bit >= 28) break
                    }
                    size -= v.coerceIn(0, size)
                }
                f = f shr 1
            }
            if (flags and 1 != 0 && size > 0) size -= ((r[size - 1].toInt() and 3) + 1).coerceAtMost(size)
            return if (size == r.size) r else r.copyOf(size)
        }

        /** PalmDOC compression (a simple LZ77): literals, runs of up to 8 raw bytes, „space + letter“ and back references. */
        fun palmDoc(src: ByteArray): ByteArray {
            var out = ByteArray(maxOf(4096, src.size * 2))
            var o = 0
            fun put(b: Int) { if (o >= out.size) out = out.copyOf(out.size * 2); out[o++] = b.toByte() }
            var i = 0
            while (i < src.size) {
                val c = src[i++].toInt() and 0xFF
                when {
                    c in 1..8 -> repeat(c) { if (i < src.size) put(src[i++].toInt()) }
                    c < 0x80 -> put(c)
                    c >= 0xC0 -> { put(' '.code); put(c xor 0x80) }
                    else -> {
                        if (i >= src.size) break
                        val x = (c shl 8) or (src[i++].toInt() and 0xFF)
                        val dist = (x shr 3) and 0x7FF
                        val len = (x and 7) + 3
                        if (dist in 1..o) repeat(len) { put(out[o - dist].toInt()) }
                    }
                }
            }
            return out.copyOf(o)
        }

        private fun heading(html: String): String? =
            Regex("<h[1-4][^>]*>(.*?)</h[1-4]>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(html)?.groupValues?.get(1)
                ?.replace(Regex("<[^>]+>"), " ")?.let { unescape(it) }?.replace(Regex("\\s+"), " ")?.trim()?.take(80)?.ifBlank { null }

        private fun unescape(s: String) = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'")

        private fun page(t: String, body: String) =
            "<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>${Xml.esc(t)}</title></head><body>$body</body></html>"
    }

    /** HUFF/CDIC compression (Mobipocket's Huffman coding with a phrase dictionary). */
    private class Huff(huff: ByteArray, cdics: List<ByteArray>) {
        private val dict1 = LongArray(256)
        private val term = BooleanArray(256)
        private val codeLen = IntArray(256)
        private val minCode = LongArray(33)
        private val maxCode = LongArray(33)
        private val dict = ArrayList<ByteArray?>()
        private val done = ArrayList<Boolean>()

        init {
            if (huff.size < 16 || String(huff, 0, 4, Charsets.ISO_8859_1) != "HUFF") error("HUFF-Tabelle beschädigt")
            val off1 = u32(huff, 8).toInt(); val off2 = u32(huff, 12).toInt()
            for (i in 0 until 256) {
                val v = u32(huff, off1 + i * 4)
                codeLen[i] = (v and 0x1F).toInt()
                term[i] = v and 0x80 != 0L
                val mc = v ushr 8
                dict1[i] = if (codeLen[i] == 0) 0 else ((mc + 1) shl (32 - codeLen[i])) - 1
            }
            for (l in 1..32) {
                val mn = u32(huff, off2 + (l - 1) * 8); val mx = u32(huff, off2 + (l - 1) * 8 + 4)
                minCode[l] = mn shl (32 - l)
                maxCode[l] = ((mx + 1) shl (32 - l)) - 1
            }
            for (c in cdics) {
                if (c.size < 16 || String(c, 0, 4, Charsets.ISO_8859_1) != "CDIC") continue
                val phrases = u32(c, 8).toInt(); val bits = u32(c, 12).toInt()
                val n = minOf(1 shl bits.coerceIn(0, 20), phrases - dict.size)
                for (k in 0 until n) {
                    val off = u16(c, 16 + k * 2)
                    val bl = u16(c, 16 + off)
                    val len = bl and 0x7FFF
                    val from = (18 + off).coerceAtMost(c.size)
                    dict += c.copyOfRange(from, (from + len).coerceAtMost(c.size))
                    done += bl and 0x8000 != 0
                }
            }
        }

        fun unpack(src: ByteArray, depth: Int = 0): ByteArray {
            val out = ByteArrayOutputStream()
            val d = src.copyOf(src.size + 8)
            var bitsLeft = src.size * 8L
            var pos = 0
            fun q(p: Int): Long { var v = 0L; for (k in 0 until 8) v = (v shl 8) or (d.getOrElse(p + k) { 0 }.toLong() and 0xFF); return v }
            var x = q(pos)
            var n = 32
            while (true) {
                if (n <= 0) { pos += 4; x = q(pos); n += 32 }
                val code = (x ushr n) and 0xFFFFFFFFL
                val top = (code ushr 24).toInt()
                var cl = codeLen[top]
                var mx = dict1[top]
                if (cl == 0) break
                if (!term[top]) {
                    while (cl < 32 && code < minCode[cl]) cl++
                    mx = maxCode[cl]
                }
                n -= cl
                bitsLeft -= cl
                if (bitsLeft < 0) break
                val r = ((mx - code) ushr (32 - cl)).toInt()
                if (r !in dict.indices) break
                var slice = dict[r] ?: break
                if (!done[r]) {
                    if (depth > 32) break
                    dict[r] = null
                    slice = unpack(slice, depth + 1)
                    dict[r] = slice; done[r] = true
                }
                out.write(slice)
            }
            return out.toByteArray()
        }
    }
}
