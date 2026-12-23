package com.multiapp.data.cut

import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Turns a small „.mapk“ model (tools/models/pack.py) back into the ONNX file OpenCV reads: the big number tables come as
 * 8 bit with one factor per channel, or as half floats. Everything else is the original file, byte for byte.
 */
object PackedModel {
    private val MAGIC = "MAPK2".toByteArray()

    /** Writes the ONNX file to [out] and returns its size. Throws when [src] is damaged or cut off. */
    fun unpack(src: InputStream, out: OutputStream): Int {
        require(bytes(src, MAGIC.size).contentEquals(MAGIC)) { "Kein gepacktes Modell" }
        val total = int(src); val parts = int(src)
        require(total in 1..MAX && parts in 0..100_000) { "Modell beschädigt" }
        var pos = 0
        repeat(parts) {
            val gap = int(src)
            require(gap in 0..(total - pos)) { "Modell beschädigt" }
            out.write(bytes(src, gap)); pos += gap
            val bits = bytes(src, 1)[0].toInt(); val ch = int(src); val cols = int(src)
            require(ch > 0 && cols > 0 && ch.toLong() * cols * 4 <= total - pos) { "Modell beschädigt" }
            val row = ByteBuffer.allocate(cols * 4).order(ByteOrder.LITTLE_ENDIAN)
            when (bits) {
                8 -> {
                    val k = ByteBuffer.wrap(bytes(src, ch * 4)).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                    for (c in 0 until ch) {
                        val f = k.get(c); val b = bytes(src, cols)
                        row.clear()
                        for (v in b) row.putFloat(v * f)
                        out.write(row.array())
                    }
                }
                16 -> for (c in 0 until ch) {
                    val b = ByteBuffer.wrap(bytes(src, cols * 2)).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    row.clear()
                    for (i in 0 until cols) row.putFloat(half(b.get(i).toInt() and 0xFFFF))
                    out.write(row.array())
                }
                else -> throw IllegalArgumentException("Modell beschädigt")
            }
            pos += ch * cols * 4
        }
        out.write(bytes(src, total - pos))
        return total
    }

    private const val MAX = 400 * 1024 * 1024

    /** A half float (sign, 5 bits exponent, 10 bits number) as a normal one. */
    fun half(h: Int): Float {
        val sign = (h and 0x8000) shl 16
        val e = (h shr 10) and 0x1F; val m = h and 0x3FF
        return when (e) {
            0 -> (if (sign != 0) -1f else 1f) * m / 16_777_216f
            31 -> Float.fromBits(sign or 0x7F800000 or (m shl 13))
            else -> Float.fromBits(sign or ((e + 112) shl 23) or (m shl 13))
        }
    }

    private fun int(s: InputStream) = ByteBuffer.wrap(bytes(s, 4)).order(ByteOrder.LITTLE_ENDIAN).int

    private fun bytes(s: InputStream, n: Int): ByteArray {
        val b = ByteArray(n); var o = 0
        while (o < n) { val r = s.read(b, o, n - o); require(r > 0) { "Modell unvollständig" }; o += r }
        return b
    }
}
