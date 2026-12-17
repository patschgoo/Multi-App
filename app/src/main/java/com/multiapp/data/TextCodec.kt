package com.multiapp.data

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Reads and writes text files in their own encoding, so the built-in editor never breaks umlauts:
 * a byte-order mark says UTF-8/UTF-16; else UTF-8 if the bytes are valid UTF-8; else Windows-1252
 * (German Excel/Notepad files). Saving writes the same encoding (and mark) back. Pure JVM, unit-tested.
 */
object TextCodec {
    class Decoded(val text: String, val charset: Charset, val bom: ByteArray)

    private val CP1252: Charset = Charset.forName("windows-1252")
    private val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    private val LE_BOM = byteArrayOf(0xFF.toByte(), 0xFE.toByte())
    private val BE_BOM = byteArrayOf(0xFE.toByte(), 0xFF.toByte())

    private fun ByteArray.startsWith(p: ByteArray) = size >= p.size && p.indices.all { this[it] == p[it] }

    fun decode(bytes: ByteArray): Decoded = when {
        bytes.startsWith(UTF8_BOM) -> Decoded(String(bytes, 3, bytes.size - 3, Charsets.UTF_8), Charsets.UTF_8, UTF8_BOM)
        bytes.startsWith(LE_BOM) -> Decoded(String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE), Charsets.UTF_16LE, LE_BOM)
        bytes.startsWith(BE_BOM) -> Decoded(String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE), Charsets.UTF_16BE, BE_BOM)
        else -> try {
            val dec = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
            Decoded(dec.decode(ByteBuffer.wrap(bytes)).toString(), Charsets.UTF_8, ByteArray(0))
        } catch (_: CharacterCodingException) {
            Decoded(String(bytes, CP1252), CP1252, ByteArray(0))
        }
    }

    /** Bytes in the file's own encoding; if a typed character doesn't fit (e.g. an emoji in a Windows-1252 file), UTF-8. */
    fun encode(text: String, d: Decoded): Pair<ByteArray, Charset> {
        val cs = if (d.charset.newEncoder().canEncode(text)) d.charset else Charsets.UTF_8
        val bom = if (cs == d.charset) d.bom else ByteArray(0)
        return (bom + text.toByteArray(cs)) to cs
    }

    /** Writes [bytes] to a hidden file next to [f] first and then swaps it in, so a failed save never leaves half a file. */
    fun writeAtomically(f: File, bytes: ByteArray) {
        val tmp = File(f.parentFile, ".${f.name}.tmp")
        try {
            tmp.outputStream().use { it.write(bytes); it.fd.sync() }
            if (!tmp.renameTo(f)) {
                // some storage (e.g. SD cards) won't replace a file by renaming: write over it after the copy is complete
                f.writeBytes(bytes)
                tmp.delete()
            }
        } catch (e: Exception) {
            tmp.delete(); throw e
        }
    }
}
