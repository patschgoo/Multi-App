package com.multiapp.data.cut

import java.io.ByteArrayOutputStream

/**
 * Moving stickers (pick 14A+B): Android can only write still WebP pictures, so this puts still frames together into one
 * animated file, as the WebP format describes (VP8X, ANIM, one ANMF per frame).
 */
object WebpAnim {
    class Frame(val webp: ByteArray, val ms: Int)

    /** All [frames] are whole [w] × [h] pictures; the clip repeats for ever. */
    fun join(w: Int, h: Int, frames: List<Frame>): ByteArray {
        require(frames.isNotEmpty() && w in 1..16384 && h in 1..16384)
        val body = ByteArrayOutputStream()
        val x = ByteArray(10)
        x[0] = 0x12 // animation, transparency
        put24(x, 4, w - 1); put24(x, 7, h - 1)
        chunk(body, "VP8X", x)
        chunk(body, "ANIM", byteArrayOf(0, 0, 0, 0, 0, 0))
        for (f in frames) {
            val d = ByteArrayOutputStream()
            val head = ByteArray(16)
            put24(head, 6, w - 1); put24(head, 9, h - 1); put24(head, 12, f.ms.coerceIn(8, 0xFFFFFF))
            head[15] = 2 // each frame replaces the one before (no blending)
            d.write(head)
            var any = false
            for ((name, data) in chunks(f.webp)) if (name == "ALPH" || name == "VP8 " || name == "VP8L") { chunk(d, name, data); any = any || name != "ALPH" }
            require(any) { "Kein WebP-Bild" }
            chunk(body, "ANMF", d.toByteArray())
        }
        val b = body.toByteArray()
        val out = ByteArrayOutputStream(b.size + 12)
        out.write("RIFF".toByteArray()); out.write(le32(b.size + 4)); out.write("WEBP".toByteArray()); out.write(b)
        return out.toByteArray()
    }

    /** The parts of a WebP file by name. */
    fun chunks(f: ByteArray): List<Pair<String, ByteArray>> {
        require(f.size > 12 && String(f, 0, 4, Charsets.ISO_8859_1) == "RIFF" && String(f, 8, 4, Charsets.ISO_8859_1) == "WEBP") { "Kein WebP-Bild" }
        val out = ArrayList<Pair<String, ByteArray>>(); var p = 12
        while (p + 8 <= f.size) {
            val n = (f[p + 4].toInt() and 255) or (f[p + 5].toInt() and 255 shl 8) or (f[p + 6].toInt() and 255 shl 16) or (f[p + 7].toInt() and 255 shl 24)
            if (n < 0 || p + 8 + n > f.size) break
            out += String(f, p, 4, Charsets.ISO_8859_1) to f.copyOfRange(p + 8, p + 8 + n)
            p += 8 + n + (n and 1)
        }
        return out
    }

    fun animated(f: ByteArray) = runCatching { chunks(f).any { it.first == "ANMF" } }.getOrDefault(false)

    private fun chunk(o: ByteArrayOutputStream, name: String, d: ByteArray) {
        o.write(name.toByteArray(Charsets.ISO_8859_1)); o.write(le32(d.size)); o.write(d); if (d.size % 2 == 1) o.write(0)
    }
    private fun le32(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())
    private fun put24(b: ByteArray, at: Int, v: Int) { b[at] = v.toByte(); b[at + 1] = (v shr 8).toByte(); b[at + 2] = (v shr 16).toByte() }
}
