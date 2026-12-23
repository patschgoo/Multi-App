package com.multiapp.data

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarFile
import java.io.File
import java.io.RandomAccessFile

/**
 * TAR files with extended ("pax") headers: names with umlauts or over 100 characters, files over 8 GB. The app's own TAR.GZ
 * and TAR.XZ have them, GNU tar with --format=posix, Python and git too. 7-Zip 16 takes these headers for files of their own
 * ("./PaxHeaders.X/…|.txt"), which Android's storage refuses, so such a TAR is read with Commons Compress (quality 7A).
 * Every other TAR stays with 7-Zip.
 */
internal object TarFiles {
    private const val BLOCK = 512

    /** Is this a TAR with pax headers? Looks only at the 512-byte headers, never at the contents. */
    fun pax(f: File): Boolean = runCatching {
        if (!f.isFile || f.extension.lowercase() != "tar") return false
        RandomAccessFile(f, "r").use { r ->
            val h = ByteArray(BLOCK)
            var at = 0L
            while (at + BLOCK <= r.length()) {
                r.seek(at); r.readFully(h)
                if (h.all { it.toInt() == 0 }) return false
                if (String(h, 257, 5, Charsets.ISO_8859_1) != "ustar") return false
                if (h[156].toInt().toChar() in "xXg") return true
                val size = size(h) ?: return false
                at += BLOCK + (size + BLOCK - 1) / BLOCK * BLOCK
            }
            false
        }
    }.getOrDefault(false)

    /** The size field: octal digits, or a big-endian number when the first bit is set (over 8 GB). */
    private fun size(h: ByteArray): Long? {
        if (h[124].toInt() and 0x80 != 0) {
            var n = 0L
            for (i in 128..135) n = (n shl 8) or (h[i].toLong() and 255)
            return n.takeIf { it in 0..(1L shl 50) }
        }
        return String(h, 124, 12, Charsets.ISO_8859_1).trim { it <= ' ' }.ifEmpty { "0" }.toLongOrNull(8)
    }

    fun path(e: TarArchiveEntry): String = e.name.replace('\\', '/').removePrefix("./").trim('/')

    fun <T> open(f: File, block: (TarFile) -> T): T = TarFile(f, "UTF-8").use { block(it) }

    /**
     * Unpacks the entries at [only] (null = all) into [dest], or only reads them ([dest] null, for „Testen“). [strip] is left out in front of
     * the paths. Nothing is written outside of [dest]. Returns the number of files.
     */
    fun extract(f: File, dest: File?, only: Set<Int>? = null, strip: String = "", check: () -> Unit = {}, step: (Float, String) -> Unit = { _, _ -> }): Int = open(f) { tar ->
        val list = tar.entries.withIndex().filter { only == null || it.index in only }.map { it.value }
        val all = list.sumOf { it.size.coerceAtLeast(0) }.coerceAtLeast(1)
        val root = dest?.canonicalPath?.let { it + File.separator }
        fun target(path: String): File? = File(dest!!, path.removePrefix(strip)).takeIf { path.isNotEmpty() && it.canonicalPath.startsWith(root!!) }
        val buf = ByteArray(1 shl 16)
        var read = 0L; var files = 0
        for (e in list) {
            check()
            val path = path(e)
            step(read.toFloat() / all, path)
            val to = if (dest == null) null else target(path)
            if (e.isDirectory) { to?.mkdirs(); continue }
            if (dest != null && to == null) continue // path outside the folder
            to?.parentFile?.mkdirs()
            if (e.isLink) { // a second name for a file earlier in the archive
                if (to != null) target(e.linkName.replace('\\', '/').removePrefix("./").trim('/'))?.takeIf { it.isFile && it != to }?.copyTo(to, overwrite = true)
                files++; continue
            }
            // a shortcut to another path is a small text file with that path, as before (Android's storage has no links)
            if (e.isSymbolicLink) { to?.writeText(e.linkName); files++; continue }
            if (!e.isFile) continue // devices and pipes
            tar.getInputStream(e).use { ins ->
                val out = to?.outputStream()?.buffered()
                try {
                    var left = e.realSize
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        check()
                        out?.write(buf, 0, n); read += n; left -= n
                        step((read.toFloat() / all).coerceAtMost(1f), path)
                    }
                    if (left > 0) throw java.io.IOException("Archiv beschädigt")
                } finally { out?.close() }
            }
            files++
        }
        files
    }
}
