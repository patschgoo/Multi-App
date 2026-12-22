package com.multiapp.data.formats

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.ZipFile

// ================================================================================================ vCard

data class Contact(
    val name: String, val org: String = "", val title: String = "",
    val phones: List<Pair<String, String>> = emptyList(), val emails: List<Pair<String, String>> = emptyList(),
    val addresses: List<String> = emptyList(), val birthday: String = "", val note: String = "", val url: String = "",
    val photo: ByteArray? = null,
)

/** vCard 2.1, 3.0 and 4.0 (.vcf), with folded lines, QUOTED-PRINTABLE and CHARSET. */
object VCard {
    fun parse(text: String): List<Contact> {
        // unfold: a line starting with a space continues the one before; QP soft breaks end in "="
        val lines = ArrayList<String>()
        text.replace("\r\n", "\n").replace('\r', '\n').split('\n').forEach { l ->
            when {
                (l.startsWith(" ") || l.startsWith("\t")) && lines.isNotEmpty() -> lines[lines.lastIndex] = lines.last() + l.substring(1)
                lines.isNotEmpty() && lines.last().endsWith("=") && lines.last().contains("QUOTED-PRINTABLE", true) -> lines[lines.lastIndex] = lines.last().dropLast(1) + l
                else -> lines += l
            }
        }
        val out = ArrayList<Contact>()
        var cur: MutableMap<String, MutableList<Pair<Map<String, String>, String>>>? = null
        lines.forEach { line ->
            val up = line.uppercase()
            if (up.startsWith("BEGIN:VCARD")) { cur = LinkedHashMap(); return@forEach }
            if (up.startsWith("END:VCARD")) { cur?.let { out += build(it) }; cur = null; return@forEach }
            val c = cur ?: return@forEach
            val colon = indexOfColon(line)
            if (colon < 0) return@forEach
            val head = line.substring(0, colon)
            var value = line.substring(colon + 1)
            val parts = head.split(';')
            val prop = parts[0].substringAfter('.').uppercase()
            val params = HashMap<String, String>()
            parts.drop(1).forEach { p ->
                val k = p.substringBefore('=', "TYPE").uppercase()
                val v = p.substringAfter('=', p)
                params[k] = (params[k]?.let { "$it," } ?: "") + v
            }
            if (params["ENCODING"]?.equals("QUOTED-PRINTABLE", true) == true) {
                val cs = params["CHARSET"] ?: "UTF-8"
                value = String(Eml.qp(value.toByteArray(Charsets.ISO_8859_1), false), runCatching { charset(cs) }.getOrDefault(Charsets.UTF_8))
            }
            c.getOrPut(prop) { ArrayList() } += params to value
        }
        return out
    }

    private fun indexOfColon(l: String): Int {
        var q = false
        l.forEachIndexed { i, ch -> if (ch == '"') q = !q; if (ch == ':' && !q) return i }
        return -1
    }

    private fun unesc(s: String) = s.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

    private fun type(p: Map<String, String>): String {
        val t = (p["TYPE"] ?: "").uppercase()
        return when {
            "CELL" in t -> "Mobil"
            "HOME" in t -> "Privat"
            "WORK" in t -> "Arbeit"
            "FAX" in t -> "Fax"
            else -> ""
        }
    }

    private fun build(m: Map<String, List<Pair<Map<String, String>, String>>>): Contact {
        fun one(k: String) = m[k]?.firstOrNull()?.second?.let { unesc(it) } ?: ""
        val n = m["N"]?.firstOrNull()?.second?.split(';')?.map { unesc(it) }
        val name = one("FN").ifBlank { n?.let { listOfNotNull(it.getOrNull(3), it.getOrNull(1), it.getOrNull(2), it.getOrNull(0)).filter { s -> s.isNotBlank() }.joinToString(" ") } ?: "" }
            .ifBlank { "Ohne Namen" }
        val photo = m["PHOTO"]?.firstOrNull()?.let { (p, v) ->
            when {
                v.startsWith("data:", true) -> runCatching { java.util.Base64.getMimeDecoder().decode(v.substringAfter(",")) }.getOrNull()
                (p["ENCODING"] ?: "").uppercase().let { it == "B" || it == "BASE64" } -> runCatching { java.util.Base64.getMimeDecoder().decode(v) }.getOrNull()
                else -> null
            }
        }
        return Contact(
            name = name,
            org = one("ORG").replace(";", ", ").trim(',', ' '),
            title = one("TITLE"),
            phones = m["TEL"]?.map { (p, v) -> type(p) to unesc(v).removePrefix("tel:") } ?: emptyList(),
            emails = m["EMAIL"]?.map { (p, v) -> type(p) to unesc(v) } ?: emptyList(),
            addresses = m["ADR"]?.map { (_, v) -> v.split(';').map { unesc(it).trim() }.filter { it.isNotBlank() }.joinToString(", ") }?.filter { it.isNotBlank() } ?: emptyList(),
            birthday = one("BDAY"), note = one("NOTE"), url = one("URL"), photo = photo,
        )
    }
}

// ================================================================================================ GPX / KML

data class TrackPoint(val lat: Double, val lon: Double, val ele: Double?, val time: Long?)
data class Waypoint(val lat: Double, val lon: Double, val name: String)
data class Track(val name: String, val segments: List<List<TrackPoint>>, val waypoints: List<Waypoint>) {
    val points: List<TrackPoint> get() = segments.flatten()

    /** metres along the track */
    val distance: Double get() = segments.sumOf { s -> s.zipWithNext().sumOf { (a, b) -> Geo.dist(a.lat, a.lon, b.lat, b.lon) } }
    val climb: Pair<Double, Double> get() {
        var up = 0.0; var down = 0.0
        segments.forEach { s ->
            // light smoothing, so GPS noise is not counted as climbing
            val e = s.mapNotNull { it.ele }
            var last = e.firstOrNull() ?: return@forEach
            e.forEach { v -> val d = v - last; if (kotlin.math.abs(d) >= 3) { if (d > 0) up += d else down -= d; last = v } }
        }
        return up to down
    }
    val durationMs: Long? get() { val t = points.mapNotNull { it.time }; return if (t.size >= 2) t.last() - t.first() else null }
}

object Geo {
    fun dist(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1); val dLon = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(a.coerceIn(0.0, 1.0)))
    }

    private fun time(s: String): Long? = runCatching { java.time.Instant.parse(s.trim()).toEpochMilli() }.getOrNull()
        ?: runCatching { java.time.OffsetDateTime.parse(s.trim()).toInstant().toEpochMilli() }.getOrNull()

    fun open(f: File): Track = when (f.extension.lowercase()) {
        "kmz" -> ZipFile(f).use { z ->
            val e = z.entries().asSequence().firstOrNull { it.name.lowercase().endsWith(".kml") } ?: error("Keine KML-Datei im KMZ")
            kml(z.getInputStream(e).use { it.readBytes() }, f.nameWithoutExtension)
        }
        "kml" -> kml(f.readBytes(), f.nameWithoutExtension)
        else -> gpx(f.readBytes(), f.nameWithoutExtension)
    }

    fun gpx(b: ByteArray, fallback: String): Track {
        val root = Xml.parse(b).documentElement
        val name = Xml.first(root, "trk")?.let { Xml.text(Xml.child(it, "name")) }?.ifBlank { null }
            ?: Xml.first(root, "metadata")?.let { Xml.text(Xml.child(it, "name")) }?.ifBlank { null } ?: fallback
        fun pt(e: org.w3c.dom.Element) = TrackPoint(Xml.attr(e, "lat").toDouble(), Xml.attr(e, "lon").toDouble(),
            Xml.child(e, "ele")?.textContent?.trim()?.toDoubleOrNull(), Xml.child(e, "time")?.textContent?.let { time(it) })
        val segs = ArrayList<List<TrackPoint>>()
        Xml.all(root, "trkseg").forEach { s -> val l = Xml.children(s).filter { Xml.name(it) == "trkpt" }.mapNotNull { runCatching { pt(it) }.getOrNull() }; if (l.isNotEmpty()) segs += l }
        Xml.all(root, "rte").forEach { r -> val l = Xml.children(r).filter { Xml.name(it) == "rtept" }.mapNotNull { runCatching { pt(it) }.getOrNull() }; if (l.isNotEmpty()) segs += l }
        val wpts = Xml.children(root).filter { Xml.name(it) == "wpt" }.mapNotNull { w ->
            runCatching { Waypoint(Xml.attr(w, "lat").toDouble(), Xml.attr(w, "lon").toDouble(), Xml.text(Xml.child(w, "name"))) }.getOrNull()
        }
        if (segs.isEmpty() && wpts.isEmpty()) error("Keine Strecke in der Datei")
        return Track(name, segs, wpts)
    }

    fun kml(b: ByteArray, fallback: String): Track {
        val root = Xml.parse(b).documentElement
        val name = Xml.first(root, "Document")?.let { Xml.text(Xml.child(it, "name")) }?.ifBlank { null } ?: fallback
        val segs = ArrayList<List<TrackPoint>>()
        val wpts = ArrayList<Waypoint>()
        fun coords(s: String) = s.trim().split(Regex("\\s+")).mapNotNull { t ->
            val p = t.split(',')
            if (p.size >= 2) runCatching { TrackPoint(p[1].toDouble(), p[0].toDouble(), p.getOrNull(2)?.toDoubleOrNull(), null) }.getOrNull() else null
        }
        Xml.all(root, "LineString").forEach { ls -> Xml.child(ls, "coordinates")?.let { c -> coords(c.textContent).takeIf { it.isNotEmpty() }?.let { segs += it } } }
        // Google Earth tracks: <gx:Track><when/>…<gx:coord>lon lat alt</gx:coord>
        Xml.all(root, "Track").forEach { t ->
            val whens = Xml.children(t).filter { Xml.name(it) == "when" }.map { time(it.textContent) }
            val pts = Xml.children(t).filter { Xml.name(it) == "coord" }.mapIndexedNotNull { i, c ->
                val p = c.textContent.trim().split(Regex("\\s+"))
                runCatching { TrackPoint(p[1].toDouble(), p[0].toDouble(), p.getOrNull(2)?.toDoubleOrNull(), whens.getOrNull(i)) }.getOrNull()
            }
            if (pts.isNotEmpty()) segs += pts
        }
        Xml.all(root, "Placemark").forEach { pm ->
            val pt = Xml.child(pm, "Point") ?: return@forEach
            val c = coords(Xml.child(pt, "coordinates")?.textContent ?: "").firstOrNull() ?: return@forEach
            wpts += Waypoint(c.lat, c.lon, Xml.text(Xml.child(pm, "name")))
        }
        if (segs.isEmpty() && wpts.isEmpty()) error("Keine Strecke in der Datei")
        return Track(name, segs, wpts)
    }
}

// ================================================================================================ torrent

data class TorrentInfo(
    val name: String, val files: List<Pair<String, Long>>, val total: Long, val pieceLength: Long, val infoHash: String,
    val trackers: List<String>, val comment: String, val createdBy: String, val created: Long?, val private: Boolean,
) {
    val magnet: String get() = "magnet:?xt=urn:btih:$infoHash&dn=" + java.net.URLEncoder.encode(name, "UTF-8") +
        trackers.take(10).joinToString("") { "&tr=" + java.net.URLEncoder.encode(it, "UTF-8") }
}

/** Bencode (.torrent). Only reads the file list; nothing is downloaded. */
object Bencode {
    class Reader(val b: ByteArray) {
        var i = 0
        var infoStart = -1
        var infoEnd = -1
        fun read(depth: Int = 0): Any? {
            if (depth > 64 || i >= b.size) error("Ungültige Torrent-Datei")
            return when (b[i].toInt().toChar()) {
                'i' -> { val e = indexOf('e'.code.toByte(), i); val v = String(b, i + 1, e - i - 1).toLong(); i = e + 1; v }
                'l' -> { i++; val l = ArrayList<Any?>(); while (b[i] != 'e'.code.toByte()) l += read(depth + 1); i++; l }
                'd' -> {
                    i++
                    val m = LinkedHashMap<String, Any?>()
                    while (b[i] != 'e'.code.toByte()) {
                        val k = String(read(depth + 1) as ByteArray, Charsets.UTF_8)
                        val start = i
                        m[k] = read(depth + 1)
                        if (k == "info" && depth == 0) { infoStart = start; infoEnd = i }
                    }
                    i++; m
                }
                in '0'..'9' -> {
                    val c = indexOf(':'.code.toByte(), i)
                    val len = String(b, i, c - i).toInt()
                    if (len < 0 || c + 1 + len > b.size) error("Ungültige Torrent-Datei")
                    val v = b.copyOfRange(c + 1, c + 1 + len); i = c + 1 + len; v
                }
                else -> error("Ungültige Torrent-Datei")
            }
        }
        private fun indexOf(x: Byte, from: Int): Int { var k = from; while (k < b.size && b[k] != x) k++; if (k >= b.size) error("Ungültige Torrent-Datei"); return k }
    }

    @Suppress("UNCHECKED_CAST")
    fun torrent(b: ByteArray): TorrentInfo {
        val r = Reader(b)
        val top = r.read() as? Map<String, Any?> ?: error("Ungültige Torrent-Datei")
        val info = top["info"] as? Map<String, Any?> ?: error("Ungültige Torrent-Datei")
        fun s(v: Any?) = (v as? ByteArray)?.let { String(it, Charsets.UTF_8) } ?: ""
        val name = s(info["name.utf-8"]).ifBlank { s(info["name"]) }
        val files = (info["files"] as? List<Any?>)?.mapNotNull { f ->
            val m = f as? Map<String, Any?> ?: return@mapNotNull null
            val path = ((m["path.utf-8"] ?: m["path"]) as? List<Any?>)?.joinToString("/") { s(it) } ?: return@mapNotNull null
            path to ((m["length"] as? Long) ?: 0L)
        } ?: listOf(name to ((info["length"] as? Long) ?: 0L))
        val trackers = LinkedHashSet<String>()
        s(top["announce"]).takeIf { it.isNotBlank() }?.let { trackers += it }
        (top["announce-list"] as? List<Any?>)?.forEach { tier -> (tier as? List<Any?>)?.forEach { t -> s(t).takeIf { it.isNotBlank() }?.let { trackers += it } } }
        val hash = MessageDigest.getInstance("SHA-1").digest(b.copyOfRange(r.infoStart, r.infoEnd)).joinToString("") { "%02x".format(it) }
        return TorrentInfo(name, files, files.sumOf { it.second }, (info["piece length"] as? Long) ?: 0L, hash, trackers.toList(),
            s(top["comment"]), s(top["created by"]), (top["creation date"] as? Long)?.let { it * 1000 }, (info["private"] as? Long) == 1L)
    }
}

// ================================================================================================ wallet ticket

data class PassField(val label: String, val value: String)
data class Pass(
    val org: String, val description: String, val logoText: String, val style: String,
    val header: List<PassField>, val primary: List<PassField>, val secondary: List<PassField>, val auxiliary: List<PassField>, val back: List<PassField>,
    val barcodeFormat: String?, val barcodeMessage: String?, val barcodeAlt: String?,
    val fg: Int?, val bg: Int?, val label: Int?, val logo: ByteArray?, val strip: ByteArray?, val thumbnail: ByteArray?, val relevantDate: String?,
)

/** Apple Wallet tickets (.pkpass): boarding passes, event tickets, coupons. */
object PkPass {
    fun open(f: File): Pass = ZipFile(f).use { z ->
        fun bytes(n: String) = z.getEntry(n)?.let { e -> z.getInputStream(e).use { it.readBytes() } }
        val json = org.json.JSONObject(String(bytes("pass.json") ?: error("Kein Wallet-Ticket"), Charsets.UTF_8).removePrefix("\uFEFF"))
        // translations: the app's language first, then English
        val lang = listOf(if (com.multiapp.data.Tr.en) "en" else "de", java.util.Locale.getDefault().language, "en", "Base").distinct()
        val strings = HashMap<String, String>()
        lang.reversed().forEach { l ->
            bytes("$l.lproj/pass.strings")?.let { raw ->
                val t = if (raw.size > 1 && raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte()) String(raw, Charsets.UTF_16LE).drop(1)
                    else if (raw.size > 1 && raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte()) String(raw, Charsets.UTF_16BE).drop(1) else String(raw, Charsets.UTF_8)
                Regex("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*=\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s*;").findAll(t).forEach { m -> strings[m.groupValues[1]] = m.groupValues[2].replace("\\n", "\n").replace("\\\"", "\"") }
            }
        }
        fun tr(s: String) = strings[s] ?: s
        val style = listOf("boardingPass", "eventTicket", "coupon", "storeCard", "generic").firstOrNull { json.has(it) } ?: "generic"
        val body = json.optJSONObject(style)
        fun fields(k: String): List<PassField> = body?.optJSONArray(k)?.let { a ->
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { o ->
                val v = o.opt("value")
                val value = when {
                    o.has("dateStyle") || o.has("timeStyle") -> (v as? String)?.let { d ->
                        runCatching {
                            val dt = java.time.OffsetDateTime.parse(d)
                            dt.atZoneSameInstant(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern(
                                if (o.optString("timeStyle") == "PKDateStyleNone") "d. MMM yyyy" else if (o.optString("dateStyle") == "PKDateStyleNone") "HH:mm" else "d. MMM yyyy, HH:mm",
                                java.util.Locale.GERMAN))
                        }.getOrDefault(d)
                    } ?: v.toString()
                    o.has("currencyCode") && v is Number -> java.text.NumberFormat.getCurrencyInstance(java.util.Locale.GERMANY).apply {
                        runCatching { currency = java.util.Currency.getInstance(o.getString("currencyCode")) } }.format(v.toDouble())
                    else -> tr(v?.toString() ?: "")
                }
                PassField(tr(o.optString("label")), value)
            }
        } ?: emptyList()
        val bc = json.optJSONArray("barcodes")?.optJSONObject(0) ?: json.optJSONObject("barcode")
        fun color(k: String): Int? = json.optString(k).takeIf { it.isNotBlank() }?.let { c ->
            Regex("rgba?\\((\\d+),\\s*(\\d+),\\s*(\\d+)").find(c)?.destructured?.let { (r, g, b) -> (0xFF shl 24) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt() }
                ?: runCatching { android.graphics.Color.parseColor(c) }.getOrNull()
        }
        fun img(n: String) = bytes("$n@3x.png") ?: bytes("$n@2x.png") ?: bytes("$n.png")
        Pass(json.optString("organizationName"), tr(json.optString("description")), tr(json.optString("logoText")), style,
            fields("headerFields"), fields("primaryFields"), fields("secondaryFields"), fields("auxiliaryFields"), fields("backFields"),
            bc?.optString("format"), bc?.optString("message"), bc?.optString("altText")?.ifBlank { null },
            color("foregroundColor"), color("backgroundColor"), color("labelColor"), img("logo"), img("strip"), img("thumbnail"),
            json.optString("relevantDate").ifBlank { null })
    }
}

// ================================================================================================ certificates

data class CertInfo(
    val subject: String, val issuer: String, val from: java.util.Date, val until: java.util.Date, val serial: String,
    val sha256: String, val sha1: String, val keyAlg: String, val keyBits: Int?, val sigAlg: String, val altNames: List<String>, val isCa: Boolean,
)

/** X.509 certificates (.crt, .cer, .pem, .der); a PEM file can hold a whole chain. */
object Certs {
    fun open(f: File): List<CertInfo> {
        val cf = java.security.cert.CertificateFactory.getInstance("X.509")
        val bytes = f.readBytes()
        val certs = runCatching { cf.generateCertificates(bytes.inputStream()).toList() }.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: error("Kein Zertifikat gefunden")
        return certs.filterIsInstance<java.security.cert.X509Certificate>().map { c ->
            fun hash(a: String) = MessageDigest.getInstance(a).digest(c.encoded).joinToString(":") { "%02X".format(it) }
            val key = c.publicKey
            val bits = when (key) {
                is java.security.interfaces.RSAPublicKey -> key.modulus.bitLength()
                is java.security.interfaces.ECPublicKey -> key.params.order.bitLength()
                else -> null
            }
            CertInfo(c.subjectX500Principal.getName("RFC1779"), c.issuerX500Principal.getName("RFC1779"), c.notBefore, c.notAfter,
                c.serialNumber.toString(16).uppercase(), hash("SHA-256"), hash("SHA-1"), key.algorithm, bits, c.sigAlgName,
                runCatching { c.subjectAlternativeNames?.map { it[1].toString() } }.getOrNull() ?: emptyList(), c.basicConstraints >= 0)
        }
    }
}

// ================================================================================================ 3D models

/** Triangles of a model: 9 floats per triangle (x,y,z of three corners). */
class Mesh(val tris: FloatArray, val name: String) {
    val count get() = tris.size / 9
}

/** STL (text and binary), OBJ and GLB (binary glTF, positions only). */
object Models {
    const val MAX_TRIS = 800_000

    fun open(f: File): Mesh {
        val b = f.readBytes()
        return when (f.extension.lowercase()) {
            "stl" -> stl(b, f.nameWithoutExtension)
            "obj" -> obj(String(b, Charsets.UTF_8), f.nameWithoutExtension)
            "glb" -> glb(b, f.nameWithoutExtension)
            else -> error("Format nicht unterstützt")
        }
    }

    fun stl(b: ByteArray, name: String): Mesh {
        val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        val n = if (b.size >= 84) bb.getInt(80) else -1
        val isBinary = n >= 0 && 84L + n.toLong() * 50 == b.size.toLong()
        if (isBinary) {
            val cnt = minOf(n, MAX_TRIS)
            val out = FloatArray(cnt * 9)
            for (t in 0 until cnt) { val o = 84 + t * 50 + 12; for (k in 0 until 9) out[t * 9 + k] = bb.getFloat(o + k * 4) }
            return Mesh(out, name)
        }
        val v = ArrayList<Float>()
        Regex("vertex\\s+(\\S+)\\s+(\\S+)\\s+(\\S+)").findAll(String(b, Charsets.ISO_8859_1)).forEach { m ->
            if (v.size < MAX_TRIS * 9) { v += m.groupValues[1].toFloat(); v += m.groupValues[2].toFloat(); v += m.groupValues[3].toFloat() }
        }
        if (v.isEmpty()) error("Keine Dreiecke in der STL-Datei")
        return Mesh(v.toFloatArray().let { it.copyOf(it.size / 9 * 9) }, name)
    }

    fun obj(text: String, name: String): Mesh {
        val verts = ArrayList<Float>()
        val out = ArrayList<Float>()
        text.lineSequence().forEach { l ->
            val p = l.trim().split(Regex("\\s+"))
            when (p[0]) {
                "v" -> if (p.size >= 4) { verts += p[1].toFloat(); verts += p[2].toFloat(); verts += p[3].toFloat() }
                "f" -> {
                    val idx = p.drop(1).mapNotNull { it.substringBefore('/').toIntOrNull() }.map { if (it < 0) verts.size / 3 + it else it - 1 }
                    for (k in 1 until idx.size - 1) {
                        if (out.size >= MAX_TRIS * 9) break
                        listOf(idx[0], idx[k], idx[k + 1]).forEach { vi -> if (vi in 0 until verts.size / 3) { out += verts[vi * 3]; out += verts[vi * 3 + 1]; out += verts[vi * 3 + 2] } else { out += 0f; out += 0f; out += 0f } }
                    }
                }
            }
        }
        if (out.isEmpty()) error("Keine Flächen in der OBJ-Datei")
        return Mesh(out.toFloatArray(), name)
    }

    /** GLB: JSON chunk + binary chunk; every mesh primitive's POSITION (and indices), node transforms are ignored. */
    fun glb(b: ByteArray, name: String): Mesh {
        val bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
        if (b.size < 20 || bb.getInt(0) != 0x46546C67) error("Keine GLB-Datei")
        val jsonLen = bb.getInt(12)
        val json = org.json.JSONObject(String(b, 20, jsonLen, Charsets.UTF_8))
        val binStart = 20 + jsonLen + 8
        val views = json.optJSONArray("bufferViews") ?: error("Keine Daten im Modell")
        val accessors = json.optJSONArray("accessors") ?: error("Keine Daten im Modell")
        fun view(acc: org.json.JSONObject): Pair<Int, Int> {
            val v = views.getJSONObject(acc.getInt("bufferView"))
            return binStart + v.optInt("byteOffset") + acc.optInt("byteOffset") to v.optInt("byteStride", 0)
        }
        val out = ArrayList<Float>()
        val meshes = json.optJSONArray("meshes") ?: error("Keine Meshes im Modell")
        for (mi in 0 until meshes.length()) {
            val prims = meshes.getJSONObject(mi).optJSONArray("primitives") ?: continue
            for (pi in 0 until prims.length()) {
                val pr = prims.getJSONObject(pi)
                if (pr.optInt("mode", 4) != 4) continue
                val pa = accessors.getJSONObject(pr.getJSONObject("attributes").getInt("POSITION"))
                if (!pa.has("bufferView")) continue
                val (po, ps) = view(pa)
                val stride = if (ps == 0) 12 else ps
                fun pos(i: Int) { val o = po + i * stride; out += bb.getFloat(o); out += bb.getFloat(o + 4); out += bb.getFloat(o + 8) }
                if (pr.has("indices")) {
                    val ia = accessors.getJSONObject(pr.getInt("indices"))
                    val (io, _) = view(ia)
                    val ct = ia.getInt("componentType")
                    for (k in 0 until ia.getInt("count")) {
                        if (out.size >= MAX_TRIS * 9) break
                        pos(when (ct) { 5121 -> b[io + k].toInt() and 0xff; 5123 -> bb.getShort(io + k * 2).toInt() and 0xffff; else -> bb.getInt(io + k * 4) })
                    }
                } else for (k in 0 until pa.getInt("count")) { if (out.size >= MAX_TRIS * 9) break; pos(k) }
            }
        }
        if (out.isEmpty()) error("Keine Dreiecke im Modell")
        return Mesh(out.toFloatArray().let { it.copyOf(it.size / 9 * 9) }, name)
    }
}
