package com.multiapp.data.formats

import android.content.Context
import net.sf.sevenzipjbinding.ExtractAskMode
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IArchiveExtractCallback
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.ISequentialOutStream
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

/** Sorts "Seite 2" before "Seite 10". */
val naturalOrder: Comparator<String> = Comparator { a, b ->
    val ra = Regex("\\d+|\\D+").findAll(a.lowercase()).map { it.value }.toList()
    val rb = Regex("\\d+|\\D+").findAll(b.lowercase()).map { it.value }.toList()
    for (i in 0 until minOf(ra.size, rb.size)) {
        val x = ra[i]; val y = rb[i]
        val c = if (x[0].isDigit() && y[0].isDigit()) (x.trimStart('0').length - y.trimStart('0').length).let { if (it != 0) it else x.trimStart('0').compareTo(y.trimStart('0')) }
            else x.compareTo(y)
        if (c != 0) return@Comparator c
    }
    ra.size - rb.size
}

/**
 * A comic book archive: CBZ (ZIP), CBR (RAR), CB7 (7z) or CBT (TAR). Pages are the pictures inside in natural order.
 * ZIP pages are unpacked one by one when needed; other archives are unpacked once into the cache
 * (RAR and 7z are often "solid" and can only be read from the start).
 */
class Comic private constructor(val file: File, private val dir: File, val pages: List<String>, private val zip: net.lingala.zip4j.ZipFile?) {
    companion object {
        val EXT = setOf("cbz", "cbr", "cb7", "cbt")
        val IMG = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "heic", "heif", "jxl")
        private fun isImg(p: String) = p.substringAfterLast('.', "").lowercase() in IMG && !p.substringAfterLast('/').startsWith(".") && !p.contains("__MACOSX")

        fun cacheDir(ctx: Context, f: File): File {
            val h = MessageDigest.getInstance("SHA-1").digest("${f.absolutePath}:${f.length()}:${f.lastModified()}".toByteArray()).take(8).joinToString("") { "%02x".format(it) }
            return File(ctx.cacheDir, "comics/$h")
        }

        /** Opens the comic; [progress] gets 0…1 while a RAR/7z/TAR is unpacked. Blocking. */
        fun open(ctx: Context, f: File, progress: (Float) -> Unit = {}): Comic {
            val dir = cacheDir(ctx, f).apply { mkdirs(); setLastModified(System.currentTimeMillis()) }
            // keep the 5 comics opened last (the webtoon strip holds up to 3 chapters at once)
            File(ctx.cacheDir, "comics").listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach { it.deleteRecursively() }
            val zipLike = runCatching { RandomAccessFile(f, "r").use { r -> r.readInt() == 0x504B0304 } }.getOrDefault(false)
            if (zipLike) {
                val z = net.lingala.zip4j.ZipFile(f)
                if (z.isEncrypted) error("Der Comic ist mit einem Passwort geschützt. Bitte zuerst unter Archive entpacken.")
                val pages = z.fileHeaders.filter { !it.isDirectory && isImg(it.fileName) }.map { it.fileName }.sortedWith(naturalOrder)
                if (pages.isEmpty()) error("Keine Bilder im Comic gefunden")
                return Comic(f, dir, pages, z)
            }
            val done = File(dir, ".complete")
            val listFile = File(dir, ".pages")
            if (done.exists() && listFile.exists()) return Comic(f, dir, listFile.readLines().filter { it.isNotBlank() }, null)
            RandomAccessFile(f, "r").use { raf ->
                val archive: IInArchive = try { SevenZip.openInArchive(null, RandomAccessFileInStream(raf)) }
                    catch (e: Exception) { error("Das Archiv kann nicht gelesen werden") }
                try {
                    val n = archive.numberOfItems
                    val items = (0 until n).mapNotNull { i ->
                        val p = archive.getStringProperty(i, PropID.PATH)?.replace('\\', '/') ?: return@mapNotNull null
                        if (archive.getProperty(i, PropID.IS_FOLDER) == true || !isImg(p)) return@mapNotNull null
                        if (archive.getProperty(i, PropID.ENCRYPTED) == true) error("Der Comic ist mit einem Passwort geschützt. Bitte zuerst unter Archive entpacken.")
                        i to p
                    }.sortedWith { a, b -> naturalOrder.compare(a.second, b.second) }
                    if (items.isEmpty()) error("Keine Bilder im Comic gefunden")
                    val pageOf = items.withIndex().associate { (k, v) -> v.first to k }
                    var out: FileOutputStream? = null
                    var total = 0L
                    archive.extract(items.map { it.first }.sorted().toIntArray(), false, object : IArchiveExtractCallback {
                        override fun getStream(index: Int, mode: ExtractAskMode): ISequentialOutStream? {
                            out?.close(); out = null
                            if (mode != ExtractAskMode.EXTRACT) return null
                            val k = pageOf[index] ?: return null
                            val o = FileOutputStream(File(dir, name(k, items[k].second)))
                            out = o
                            return ISequentialOutStream { data -> o.write(data); data.size }
                        }
                        override fun prepareOperation(mode: ExtractAskMode) {}
                        override fun setOperationResult(r: ExtractOperationResult) { out?.close(); out = null }
                        override fun setTotal(t: Long) { total = t }
                        override fun setCompleted(c: Long) { if (total > 0) progress(c.toFloat() / total) }
                    })
                    out?.close()
                    val names = items.mapIndexed { k, it -> it.second }
                    listFile.writeText(names.joinToString("\n"))
                    done.writeText("ok")
                    return Comic(f, dir, names, null)
                } finally { runCatching { archive.close() } }
            }
        }

        private fun name(k: Int, path: String) = "%05d.%s".format(k, path.substringAfterLast('.', "jpg").lowercase())
    }

    /** The picture file of page [i] (unpacked into the cache when needed). Blocking. */
    fun page(i: Int): File {
        val f = File(dir, name(i, pages[i]))
        if (f.exists() && f.length() > 0) return f
        val z = zip ?: error("Seite fehlt")
        synchronized(this) {
            val h = z.getFileHeader(pages[i]) ?: error("Seite fehlt")
            dir.mkdirs()
            val tmp = File(f.path + ".part")
            z.getInputStream(h).use { ins -> tmp.outputStream().use { ins.copyTo(it) } }
            tmp.renameTo(f)
        }
        return f
    }

    /** The first page, for covers. */
    fun cover(): File? = runCatching { page(0) }.getOrNull()
}
