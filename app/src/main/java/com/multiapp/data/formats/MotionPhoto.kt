package com.multiapp.data.formats

/**
 * Motion photos (picked feature 13A): a still picture with a short MP4 glued to its end. Pure, so it is unit tested.
 *
 * Found by, in this order:
 * - Google Motion Photo 1.0 (Pixel, newer Samsung, Xiaomi …): XMP `Camera:MotionPhoto="1"` and a container directory
 *   (`Container:Directory` with `Item:Mime` / `Item:Length`, older `GContainer:Directory` / `GContainerItem:…`).
 *   The video is the item with a video mime; it is the last one, so it starts at file size − its length (− padding after it).
 * - MicroVideo (older Pixel): `GCamera:MicroVideo="1"` and `GCamera:MicroVideoOffset` = bytes from the end.
 * - Samsung without XMP: the marker `MotionPhoto_Data`, the video right after it (only looked for when the start of
 *   the file names Samsung, so other photos are not read to the end).
 * Every hit is checked: an MP4 starts with a box whose type is `ftyp`.
 */
object MotionPhoto {
    /** Where the video lies: [offset] from the start, [length] bytes; [stillUs] = moment of the still in the video, if known. */
    data class Clip(val offset: Long, val length: Long, val stillUs: Long? = null)

    /** How much of the start of the file holds the XMP (JPEG APP1 and HEIC 'mime' item are near the start). */
    const val HEAD = 256 * 1024
    /** How much of the end is searched for Samsung's marker. */
    const val TAIL = 16 * 1024 * 1024

    private const val SAMSUNG = "MotionPhoto_Data"

    /** The XMP packet in [bytes] (as Latin-1 text), or null. */
    fun xmpOf(bytes: ByteArray, len: Int = bytes.size): String? {
        val s = String(bytes, 0, len.coerceAtMost(bytes.size), Charsets.ISO_8859_1)
        val a = s.indexOf("<x:xmpmeta").takeIf { it >= 0 } ?: s.indexOf("<rdf:RDF").takeIf { it >= 0 } ?: return null
        val endTag = if (s.startsWith("<x:xmpmeta", a)) "</x:xmpmeta>" else "</rdf:RDF>"
        val b = s.indexOf(endTag, a).takeIf { it >= 0 } ?: return null
        // XMP is UTF-8; names don't matter here, numbers and mime types are ASCII
        return s.substring(a, b + endTag.length)
    }

    /** A value written as attribute `ns:Name="v"` or as element `<ns:Name>v</ns:Name>`; any prefix. */
    private fun value(x: String, name: String): String? {
        Regex("""\b[\w-]+:$name\s*=\s*["']([^"']*)["']""").find(x)?.let { return it.groupValues[1].trim() }
        Regex("""<[\w-]+:$name>\s*([^<]*?)\s*</[\w-]+:$name>""").find(x)?.let { return it.groupValues[1].trim() }
        return null
    }

    /** Where the video is, from the XMP alone ([size] = file size), or null when the XMP says it's no motion photo. */
    fun fromXmp(xmp: String, size: Long): Clip? {
        val still = (value(xmp, "MotionPhotoPresentationTimestampUs") ?: value(xmp, "MicroVideoPresentationTimestampUs"))?.toLongOrNull()?.takeIf { it >= 0 }
        // MicroVideo: bytes from the end
        if (value(xmp, "MicroVideo") == "1") {
            val off = value(xmp, "MicroVideoOffset")?.toLongOrNull()
            if (off != null && off in 1 until size) return Clip(size - off, off, still)
        }
        val motion = value(xmp, "MotionPhoto") == "1"
        // the container items, in order; the video one is used
        val items = xmp.split(Regex("<rdf:li\\b")).drop(1).map { seg ->
            val part = seg.substringBefore("</rdf:li>")
            Triple(value(part, "Mime").orEmpty(), value(part, "Length")?.toLongOrNull() ?: 0L, value(part, "Padding")?.toLongOrNull() ?: 0L)
        }
        val vi = items.indexOfFirst { it.first.startsWith("video/") }
        if (vi >= 0 && (motion || items.size >= 2)) {
            val len = items[vi].second
            if (len in 1 until size) {
                // items after the video (rare) and its own padding come off the end too
                val after = items.drop(vi + 1).sumOf { it.second + it.third } + items[vi].third
                val off = size - len - after
                if (off > 0) return Clip(off, len, still)
            }
        }
        return null
    }

    /** Samsung: where [SAMSUNG] ends in [tail] (which starts at [tailStart] in the file), i.e. where the video starts. */
    fun samsungStart(tail: ByteArray, tailStart: Long, len: Int = tail.size): Long? {
        val s = String(tail, 0, len.coerceAtMost(tail.size), Charsets.ISO_8859_1)
        val i = s.lastIndexOf(SAMSUNG).takeIf { it >= 0 } ?: return null
        return tailStart + i + SAMSUNG.length
    }

    /** True when the 8 bytes [box] are the start of an MP4 (size, then `ftyp`). */
    fun isMp4Start(box: ByteArray?): Boolean = box != null && box.size >= 8 &&
        box[4] == 'f'.code.toByte() && box[5] == 't'.code.toByte() && box[6] == 'y'.code.toByte() && box[7] == 'p'.code.toByte()

    /**
     * Finds the video. [read] gives up to `len` bytes at `pos` (null on error); [size] is the file size.
     * Samsung files sometimes have a trailer after the video: then the length runs to the trailer's marker `SEFH`,
     * which an MP4 player ignores anyway, so the clip simply runs to the end.
     */
    fun locate(size: Long, read: (pos: Long, len: Int) -> ByteArray?): Clip? {
        if (size < 64) return null
        val head = read(0, minOf(HEAD.toLong(), size).toInt()) ?: return null
        xmpOf(head)?.let { x -> fromXmp(x, size) }?.let { c -> if (isMp4Start(read(c.offset, 8))) return c }
        // Samsung's marker only in Samsung photos (the camera's name is in the EXIF near the start): other photos
        // are not read to the end
        if (!String(head, Charsets.ISO_8859_1).contains("samsung", ignoreCase = true)) return null
        val tailStart = (size - TAIL).coerceAtLeast(0)
        val tail = read(tailStart, (size - tailStart).toInt()) ?: return null
        samsungStart(tail, tailStart)?.let { st -> if (st < size && isMp4Start(read(st, 8))) return Clip(st, size - st) }
        return null
    }
}
