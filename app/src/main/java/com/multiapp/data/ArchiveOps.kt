package com.multiapp.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import net.sf.sevenzipjbinding.ArchiveFormat
import net.sf.sevenzipjbinding.ExtractAskMode
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IArchiveExtractCallback
import net.sf.sevenzipjbinding.IArchiveOpenCallback
import net.sf.sevenzipjbinding.IArchiveOpenVolumeCallback
import net.sf.sevenzipjbinding.ICryptoGetTextPassword
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.IInStream
import net.sf.sevenzipjbinding.IOutCreateCallback
import net.sf.sevenzipjbinding.IOutFeatureSetEncryptHeader
import net.sf.sevenzipjbinding.IOutFeatureSetLevel
import net.sf.sevenzipjbinding.IOutItemAllFormats
import net.sf.sevenzipjbinding.ISequentialInStream
import net.sf.sevenzipjbinding.ISequentialOutStream
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.SevenZipException
import net.sf.sevenzipjbinding.impl.InputStreamSequentialInStream
import net.sf.sevenzipjbinding.impl.OutItemFactory
import net.sf.sevenzipjbinding.impl.RandomAccessFileInStream
import net.sf.sevenzipjbinding.impl.RandomAccessFileOutStream
import org.apache.commons.compress.compressors.lzma.LZMACompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.util.Date
import java.io.FileOutputStream
import java.io.OutputStream

/** State of the running archive job, shown in the Archive tool and in Dateien. */
object ArchiveJob {
    var running by mutableStateOf(false)
    var title by mutableStateOf("")
    var detail by mutableStateOf("")
    var progress by mutableStateOf(0f)

    /** set by „Abbrechen“ (picked 6A); the running job stops at its next file and removes what it made */
    var cancelled by mutableStateOf(false)
    fun start(t: String) { running = true; title = t; detail = ""; progress = 0f; cancelled = false }
    fun done() { running = false }
    fun cancel() { if (running) cancelled = true }
    /** throws when „Abbrechen“ was tapped */
    fun check() { if (cancelled) throw ArchiveCancelled() }
}

class ArchiveCancelled : Exception("Abgebrochen")

class NeedsPassword : Exception("Passwort erforderlich")
class WrongPassword : Exception("Falsches Passwort")

/** Formats you can pack into. */
enum class PackFormat(val ext: String, val label: String, val password: Boolean) {
    ZIP("zip", "ZIP", true), SEVEN_Z("7z", "7z", true), TAR("tar", "TAR", false)
}

object ArchiveOps {
    val downloads: File get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    /** Everything the app can open: ZIP via zip4j, XZ/LZMA via Commons Compress, the rest via 7-Zip. */
    val EXTENSIONS = setOf(
        "zip", "apks", "xapk", "jar", "rar", "7z", "tar", "gz", "tgz", "bz2", "tbz", "tbz2", "xz", "txz",
        "lzma", "tlz", "z", "taz", "cab", "iso", "arj", "lzh", "lha", "cpio", "rpm", "deb", "ar", "wim",
        "swm", "xar", "pkg", "chm", "udf", "img", "fat", "ntfs", "hfs", "msi", "001",
    )
    private val ZIP4J = setOf("zip", "apks", "xapk", "jar")
    /** Zip based files that can also be looked into (an .apk is a ZIP too). */
    private val ZIPLIKE = ZIP4J + setOf("apk", "aab", "docx", "xlsx", "pptx", "odt", "ods", "epub", "cbz")
    /** Files whose contents can be browsed in Dateien. */
    fun canBrowse(f: File) = f.isFile && f.extension.lowercase().let { it in EXTENSIONS || it in ZIPLIKE }

    fun isArchive(f: File) = f.isFile && f.extension.lowercase() in EXTENSIONS

    /** "Fotos.tar.gz" → "Fotos", "Urlaub.part1.rar" → "Urlaub", "Backup.7z.001" → "Backup". */
    fun baseName(f: File): String {
        var n = f.name
        n = n.replace(Regex("(?i)\\.(tar\\.(gz|bz2|xz|lzma|z)|part\\d+\\.rar|(7z|zip|rar)\\.\\d{3})$"), "")
        if (n == f.name) n = f.nameWithoutExtension
        return n.ifEmpty { f.name }
    }

    /** What the Archive screen says it can open. */
    const val FORMATS_TEXT = "RAR (auch RAR5), 7z, ZIP, TAR, GZ, BZ2, XZ, LZMA, Z, CAB, ISO, ARJ, LZH, CPIO, RPM, DEB, WIM, XAR, CHM, IMG, MSI"

    fun uniqueFile(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var i = 2
        while (f.exists()) { f = File(dir, "$base ($i)$ext"); i++ }
        return f
    }

    fun uniqueDir(parent: File, name: String): File {
        var f = File(parent, name)
        var i = 2
        while (f.exists()) { f = File(parent, "$name ($i)"); i++ }
        return f
    }

    /** Extracts any supported archive into a new folder next to it (or [target]). Returns the folder. Blocking. */
    fun extract(file: File, password: String?, target: File? = null): File {
        val dest = target ?: uniqueDir(file.parentFile ?: downloads, baseName(file))
        ArchiveJob.start("Entpacke ${file.name}")
        try {
            val ext = file.extension.lowercase()
            dest.mkdirs()
            when (ext) {
                in ZIP4J -> zipExtract(file, password, dest, test = false)
                "xz", "txz", "lzma", "tlz" -> streamExtract(file, dest)
                else -> sevenZip(file, password, dest, test = false)
            }
            unpackInnerTar(dest)
            Store.addArchive(ArchiveEntry(file.name, "Entpackt nach ${dest.name}", "extract", path = file.absolutePath, result = dest.absolutePath))
            return dest
        } catch (e: Exception) {
            dest.deleteRecursively()
            if (ArchiveJob.cancelled) throw ArchiveCancelled()
            throw e
        } finally {
            ArchiveJob.done()
        }
    }

    /** Checks every entry by reading it fully (CRC is verified while reading). Returns a summary text. Records the result (ok, bad, pw). */
    fun test(file: File, password: String?): String {
        ArchiveJob.start("Teste ${file.name}")
        fun log(info: String, result: String) = Store.addArchive(ArchiveEntry(file.name, info, "test", path = file.absolutePath, result = result))
        try {
            val n = when (file.extension.lowercase()) {
                in ZIP4J -> zipExtract(file, password, null, test = true)
                "xz", "txz", "lzma", "tlz" -> { streamOpen(file).use { it.copyTo(NullOut) }; 1 }
                else -> sevenZip(file, password, null, test = true)
            }
            val msg = "Getestet · $n ${if (n == 1) "Datei" else "Dateien"}, keine Fehler"
            log(msg, "ok")
            return msg
        } catch (e: NeedsPassword) {
            log("Braucht ein Passwort", "pw"); throw e
        } catch (e: WrongPassword) {
            throw e
        } catch (e: ArchiveCancelled) {
            throw e
        } catch (e: Exception) {
            if (ArchiveJob.cancelled) throw ArchiveCancelled()
            log("Beschädigt: " + ErrorText.of(e), "bad"); throw e
        } finally {
            ArchiveJob.done()
        }
    }

    private fun zipExtract(file: File, password: String?, dest: File?, test: Boolean): Int {
        val z = ZipFile(file)
        if (z.isEncrypted) {
            if (password.isNullOrEmpty()) throw NeedsPassword()
            z.setPassword(password.toCharArray())
        }
        val headers = z.fileHeaders
        var n = 0
        try {
            headers.forEachIndexed { i, h ->
                ArchiveJob.check()
                if (test) { if (!h.isDirectory) { z.getInputStream(h).use { it.copyTo(NullOut) }; n++ } }
                else { z.extractFile(h, dest!!.absolutePath); n++ }
                ArchiveJob.progress = (i + 1f) / headers.size
                ArchiveJob.detail = h.fileName
            }
        } catch (e: net.lingala.zip4j.exception.ZipException) {
            if (e.type == net.lingala.zip4j.exception.ZipException.Type.WRONG_PASSWORD) throw WrongPassword()
            throw e
        }
        return n
    }

    private fun streamOpen(file: File): java.io.InputStream = when (file.extension.lowercase()) {
        "xz", "txz" -> XZCompressorInputStream(FileInputStream(file).buffered())
        else -> LZMACompressorInputStream(FileInputStream(file).buffered())
    }

    /** .xz / .lzma hold one stream: write it out (as .tar for .txz/.tlz). */
    private fun streamExtract(file: File, dest: File) {
        val ext = file.extension.lowercase()
        val name = if (ext == "txz" || ext == "tlz") file.nameWithoutExtension + ".tar" else file.nameWithoutExtension
        ArchiveJob.detail = name
        streamOpen(file).use { ins -> File(dest, name).outputStream().use { ins.copyTo(it) } }
        ArchiveJob.progress = 1f
    }

    /** A .tar.gz / .tgz / .tar.xz first gives a single .tar: unpack that too. */
    private fun unpackInnerTar(dest: File) {
        val inner = dest.listFiles()?.singleOrNull() ?: return
        if (!inner.isFile || inner.extension.lowercase() != "tar") return
        ArchiveJob.title = "Entpacke ${inner.name}"
        sevenZip(inner, null, dest, test = false)
        inner.delete()
    }

    /** Opens [file] with 7-Zip (RAR 4/5, 7z, TAR, GZ, BZ2, ISO, CAB, …) and extracts or tests it. Returns the file count. */
    private fun sevenZip(file: File, password: String?, dest: File?, test: Boolean): Int {
        val volumes = Volumes(file, password)
        val archive: IInArchive = try {
            SevenZip.openInArchive(null, volumes.open(file.absolutePath), volumes)
        } catch (e: SevenZipException) {
            volumes.close()
            if (volumes.askedPassword) throw if (password.isNullOrEmpty()) NeedsPassword() else WrongPassword()
            throw IllegalStateException("Format nicht erkannt oder Archiv beschädigt")
        }
        try {
            val count = archive.numberOfItems
            val encrypted = (0 until count).any { archive.getProperty(it, PropID.ENCRYPTED) == true }
            if (encrypted && password.isNullOrEmpty()) throw NeedsPassword()
            val cb = Extract(archive, file, dest, password, count)
            try {
                archive.extract(null, test, cb)
            } catch (e: SevenZipException) {
                ArchiveJob.check()
                if (encrypted && cb.badPassword) throw WrongPassword()
                throw IllegalStateException("Fehler beim Entpacken", e)
            } finally {
                cb.closeCurrent()
            }
            if (cb.badPassword) throw WrongPassword()
            if (cb.errors > 0) throw IllegalStateException("${cb.errors} Dateien sind beschädigt")
            return cb.files
        } finally {
            runCatching { archive.close() }
            volumes.close()
        }
    }

    /** Opens the archive and, for split archives (.part1.rar, .7z.001, …), its other parts. */
    private class Volumes(val first: File, val password: String?) : IArchiveOpenCallback, IArchiveOpenVolumeCallback, ICryptoGetTextPassword {
        private val opened = mutableMapOf<String, RandomAccessFile>()
        private var current: String = first.absolutePath
        var askedPassword = false

        fun open(path: String): IInStream {
            val raf = opened.getOrPut(path) { RandomAccessFile(path, "r") }
            raf.seek(0)
            return RandomAccessFileInStream(raf)
        }

        override fun getProperty(propID: PropID): Any? = if (propID == PropID.NAME) current else null

        override fun getStream(filename: String): IInStream? {
            val f = File(filename).let { if (it.isAbsolute) it else File(first.parentFile, filename) }
            if (!f.exists()) return null
            current = f.absolutePath
            return runCatching { open(f.absolutePath) }.getOrNull()
        }

        override fun setTotal(files: Long?, bytes: Long?) {}
        override fun setCompleted(files: Long?, bytes: Long?) {}

        override fun cryptoGetTextPassword(): String {
            askedPassword = true
            return password ?: ""
        }

        fun close() { opened.values.forEach { runCatching { it.close() } }; opened.clear() }
    }

    private class Extract(
        val archive: IInArchive, val file: File, val dest: File?, val password: String?, val count: Int,
        /** Folder prefix inside the archive that is left out of the target paths ("" = keep full paths). */
        val strip: String = "",
    ) : IArchiveExtractCallback, ICryptoGetTextPassword {
        var errors = 0
        var files = 0
        var badPassword = false
        private var out: java.io.OutputStream? = null
        private var index = 0
        private var total = 0L

        override fun getStream(index: Int, extractAskMode: ExtractAskMode): ISequentialOutStream? {
            this.index = index
            val isDir = archive.getProperty(index, PropID.IS_FOLDER) == true
            var path = archive.getStringProperty(index, PropID.PATH)?.replace('\\', '/')?.trimStart('/')
            if (path.isNullOrBlank()) path = file.name.substringBeforeLast('.').let {
                if (file.extension.lowercase() in setOf("tgz", "taz", "tbz", "tbz2")) "$it.tar" else it
            }
            ArchiveJob.detail = path
            if (strip.isNotEmpty() && path.startsWith(strip)) path = path.removePrefix(strip)
            if (dest == null || extractAskMode != ExtractAskMode.EXTRACT) return if (isDir) null else ISequentialOutStream { it.size }
            val target = File(dest, path)
            if (!target.canonicalPath.startsWith(dest.canonicalPath + File.separator)) return null // path outside the folder
            if (isDir) { target.mkdirs(); return null }
            target.parentFile?.mkdirs()
            val o = target.outputStream().buffered()
            out = o
            return ISequentialOutStream { data -> o.write(data); data.size }
        }

        override fun prepareOperation(extractAskMode: ExtractAskMode) {}

        override fun setOperationResult(extractOperationResult: ExtractOperationResult) {
            closeCurrent()
            when (extractOperationResult) {
                ExtractOperationResult.OK -> if (archive.getProperty(index, PropID.IS_FOLDER) != true) files++
                ExtractOperationResult.WRONG_PASSWORD -> { badPassword = true; errors++ }
                ExtractOperationResult.CRCERROR, ExtractOperationResult.DATAERROR ->
                    { if (archive.getProperty(index, PropID.ENCRYPTED) == true) badPassword = true; errors++ }
                else -> errors++
            }
        }

        fun closeCurrent() { out?.let { runCatching { it.close() } }; out = null }

        override fun setTotal(total: Long) { this.total = total }
        override fun setCompleted(complete: Long) {
            if (ArchiveJob.cancelled) throw SevenZipException("Abgebrochen")
            if (total > 0) ArchiveJob.progress = complete.toFloat() / total
        }
        override fun cryptoGetTextPassword(): String = password ?: ""
    }

    /** Packs files/folders into ZIP (AES-256), 7z (AES-256, names hidden too) or TAR. Blocking. */
    // ---------- looking inside without unpacking ----------

    /** One entry of an archive. [path] uses "/" and never starts with one. */
    data class Entry(val index: Int, val path: String, val isDir: Boolean, val size: Long, val time: Long?)

    /** What Dateien › Archive shows per file: how many files and folders, and whether a password is needed. */
    data class Summary(val files: Int, val dirs: Int, val locked: Boolean)

    private val summaries = java.util.concurrent.ConcurrentHashMap<String, Summary>()

    /** Reads only the list of contents (never unpacks). Packed single streams (gz, xz …) bigger than 200 MB are skipped. Blocking. */
    fun summary(file: File): Summary? {
        val key = file.absolutePath + ":" + file.lastModified()
        summaries[key]?.let { return it }
        val ext = file.extension.lowercase()
        val stream = ext in setOf("gz", "tgz", "bz2", "tbz", "tbz2", "xz", "txz", "lzma", "tlz", "z", "taz")
        if (stream && file.length() > 200L * 1024 * 1024) return null
        val r = runCatching {
            if (ext in ZIPLIKE) {
                val z = ZipFile(file)
                val h = z.fileHeaders
                Summary(h.count { !it.isDirectory }, h.count { it.isDirectory }, z.isEncrypted)
            } else if (ext in setOf("xz", "txz", "lzma", "tlz")) Summary(1, 0, false)
            else {
                val volumes = Volumes(file, null)
                val archive: IInArchive = try {
                    SevenZip.openInArchive(null, volumes.open(file.absolutePath), volumes)
                } catch (e: SevenZipException) {
                    volumes.close()
                    if (volumes.askedPassword) return@runCatching Summary(-1, -1, true)
                    throw e
                }
                try {
                    var f = 0; var d = 0; var enc = false
                    for (i in 0 until archive.numberOfItems) {
                        if (archive.getProperty(i, PropID.IS_FOLDER) == true) d++ else f++
                        if (!enc && archive.getProperty(i, PropID.ENCRYPTED) == true) enc = true
                    }
                    Summary(f, d, enc || volumes.askedPassword)
                } finally {
                    runCatching { archive.close() }
                    volumes.close()
                }
            }
        }.getOrNull() ?: return null
        summaries[key] = r
        return r
    }

    /** Lists what is inside. Throws [NeedsPassword] when even the names are encrypted. Blocking. */
    fun list(file: File, password: String?): List<Entry> {
        val ext = file.extension.lowercase()
        return when (ext) {
            in ZIPLIKE -> {
                val z = ZipFile(file)
                if (z.isEncrypted && !password.isNullOrEmpty()) z.setPassword(password.toCharArray())
                z.fileHeaders.mapIndexed { i, h ->
                    Entry(i, h.fileName.replace('\\', '/').trimStart('/').trimEnd('/'), h.isDirectory, h.uncompressedSize, h.lastModifiedTimeEpoch)
                }
            }
            "xz", "txz", "lzma", "tlz" -> {
                val name = if (ext == "txz" || ext == "tlz") file.nameWithoutExtension + ".tar" else file.nameWithoutExtension
                listOf(Entry(0, name, false, -1, file.lastModified()))
            }
            else -> {
                val volumes = Volumes(file, password)
                val archive: IInArchive = try {
                    SevenZip.openInArchive(null, volumes.open(file.absolutePath), volumes)
                } catch (e: SevenZipException) {
                    volumes.close()
                    if (volumes.askedPassword) throw if (password.isNullOrEmpty()) NeedsPassword() else WrongPassword()
                    throw IllegalStateException("Format nicht erkannt oder Archiv beschädigt")
                }
                try {
                    (0 until archive.numberOfItems).map { i ->
                        var path = archive.getStringProperty(i, PropID.PATH)?.replace('\\', '/')?.trim('/')
                        if (path.isNullOrBlank()) path = file.name.substringBeforeLast('.').let {
                            if (file.extension.lowercase() in setOf("tgz", "taz", "tbz", "tbz2")) "$it.tar" else it
                        }
                        Entry(
                            i, path, archive.getProperty(i, PropID.IS_FOLDER) == true,
                            (archive.getProperty(i, PropID.SIZE) as? Long) ?: -1L,
                            (archive.getProperty(i, PropID.LAST_MODIFICATION_TIME) as? java.util.Date)?.time,
                        )
                    }
                } finally {
                    runCatching { archive.close() }
                    volumes.close()
                }
            }
        }
    }

    /**
     * Extracts only [entries] (files, and everything below folders) into [dest].
     * Paths keep their place below [strip], the folder being looked at. Blocking.
     */
    fun extractEntries(file: File, password: String?, all: List<Entry>, entries: List<Entry>, strip: String, dest: File) {
        val chosen = all.filter { e -> entries.any { s -> e.index == s.index || (s.isDir && e.path.startsWith(s.path + "/")) } }
        ArchiveJob.start("Entpacke aus ${file.name}")
        try {
            dest.mkdirs()
            when (file.extension.lowercase()) {
                in ZIPLIKE -> {
                    val z = ZipFile(file)
                    if (z.isEncrypted) {
                        if (password.isNullOrEmpty()) throw NeedsPassword()
                        z.setPassword(password.toCharArray())
                    }
                    val headers = z.fileHeaders
                    try {
                        chosen.forEachIndexed { i, e ->
                            ArchiveJob.check()
                            val h = headers[e.index]
                            val rel = e.path.removePrefix(strip)
                            val target = File(dest, rel)
                            if (!target.canonicalPath.startsWith(dest.canonicalPath + File.separator)) return@forEachIndexed
                            if (h.isDirectory) target.mkdirs()
                            else { target.parentFile?.mkdirs(); z.getInputStream(h).use { ins -> target.outputStream().use { ins.copyTo(it) } } }
                            ArchiveJob.progress = (i + 1f) / chosen.size
                            ArchiveJob.detail = e.path
                        }
                    } catch (ex: net.lingala.zip4j.exception.ZipException) {
                        if (ex.type == net.lingala.zip4j.exception.ZipException.Type.WRONG_PASSWORD) throw WrongPassword()
                        throw ex
                    }
                }
                "xz", "txz", "lzma", "tlz" -> streamExtract(file, dest)
                else -> {
                    val volumes = Volumes(file, password)
                    val archive = try { SevenZip.openInArchive(null, volumes.open(file.absolutePath), volumes) }
                    catch (e: SevenZipException) { volumes.close(); throw if (password.isNullOrEmpty()) NeedsPassword() else WrongPassword() }
                    try {
                        val idx = chosen.map { it.index }.sorted().toIntArray()
                        val encrypted = idx.any { archive.getProperty(it, PropID.ENCRYPTED) == true }
                        if (encrypted && password.isNullOrEmpty()) throw NeedsPassword()
                        val cb = Extract(archive, file, dest, password, idx.size, strip)
                        try { archive.extract(idx, false, cb) }
                        catch (e: SevenZipException) { ArchiveJob.check(); if (encrypted && cb.badPassword) throw WrongPassword(); throw IllegalStateException("Fehler beim Entpacken", e) }
                        finally { cb.closeCurrent() }
                        if (cb.badPassword) throw WrongPassword()
                        if (cb.errors > 0) throw IllegalStateException("${cb.errors} Dateien sind beschädigt")
                    } finally {
                        runCatching { archive.close() }
                        volumes.close()
                    }
                }
            }
        } catch (e: Exception) {
            // stopped by „Abbrechen“: what was already unpacked goes again
            if (ArchiveJob.cancelled) { runCatching { chosen.forEach { File(dest, it.path.removePrefix(strip)).deleteRecursively() } }; throw ArchiveCancelled() }
            throw e
        } finally {
            ArchiveJob.done()
        }
    }

    /** Unpacks one file into the cache so it can be opened with another app. */
    fun extractToCache(ctx: Context, file: File, password: String?, all: List<Entry>, e: Entry): File {
        val dir = File(ctx.cacheDir, "archive-view/" + System.nanoTime()).apply { mkdirs() }
        val strip = e.path.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        extractEntries(file, password, all, listOf(e), strip, dir)
        return File(dir, e.path.removePrefix(strip))
    }

    fun packFiles(files: List<File>, dest: File, password: String?, format: PackFormat = PackFormat.ZIP) {
        ArchiveJob.start("Packe ${dest.name}")
        try {
            if (format == PackFormat.ZIP) {
                val z = ZipFile(dest, password?.takeIf { it.isNotEmpty() }?.toCharArray())
                val p = params(password)
                files.forEachIndexed { i, f ->
                    ArchiveJob.check()
                    ArchiveJob.detail = f.name
                    if (f.isDirectory) z.addFolder(f, p) else z.addFile(f, p)
                    ArchiveJob.progress = (i + 1f) / files.size
                }
            } else sevenPack(files, dest, password, format)
            Store.addArchive(ArchiveEntry(dest.name, "Gepackt · ${files.size} Elemente" + if (!password.isNullOrEmpty()) " · Passwort" else "", "pack", path = dest.absolutePath))
        } catch (e: Exception) {
            dest.delete(); if (ArchiveJob.cancelled) throw ArchiveCancelled(); throw e
        } finally {
            ArchiveJob.done()
        }
    }

    /** Feeds files to 7-Zip. A callback that also implements ICryptoGetTextPassword makes 7-Zip encrypt. */
    private open class Pack(val items: List<Pair<String, File>>) : IOutCreateCallback<IOutItemAllFormats> {
        private var stream: InputStreamSequentialInStream? = null
        private var total = 0L
        override fun setOperationResult(operationResultOk: Boolean) { stream?.let { runCatching { it.close() } }; stream = null }
        override fun getItemInformation(index: Int, outItemFactory: OutItemFactory<IOutItemAllFormats>): IOutItemAllFormats {
            val (path, f) = items[index]
            val item = outItemFactory.createOutItem()
            item.setPropertyPath(path)
            item.setPropertyIsDir(f.isDirectory)
            item.setPropertyLastModificationTime(Date(f.lastModified()))
            if (!f.isDirectory) item.setDataSize(f.length())
            return item
        }
        override fun getStream(index: Int): ISequentialInStream? {
            val f = items[index].second
            ArchiveJob.detail = f.name
            if (f.isDirectory) return null
            return InputStreamSequentialInStream(FileInputStream(f)).also { stream = it }
        }
        override fun setTotal(total: Long) { this.total = total }
        override fun setCompleted(complete: Long) {
            if (ArchiveJob.cancelled) throw SevenZipException("Abgebrochen")
            if (total > 0) ArchiveJob.progress = complete.toFloat() / total
        }
    }

    private class PackWithPassword(items: List<Pair<String, File>>, val pw: String) : Pack(items), ICryptoGetTextPassword {
        override fun cryptoGetTextPassword(): String = pw
    }

    private fun sevenPack(files: List<File>, dest: File, password: String?, format: PackFormat) {
        val items = mutableListOf<Pair<String, File>>()
        fun walk(f: File, path: String) {
            items += path to f
            if (f.isDirectory) f.listFiles()?.sortedBy { it.name }?.forEach { walk(it, "$path/${it.name}") }
        }
        files.forEach { walk(it, it.name) }
        val pw = password?.takeIf { it.isNotEmpty() && format.password }
        RandomAccessFile(dest, "rw").use { raf ->
            val out = SevenZip.openOutArchive(if (format == PackFormat.SEVEN_Z) ArchiveFormat.SEVEN_ZIP else ArchiveFormat.TAR)
            try {
                (out as? IOutFeatureSetLevel)?.setLevel(level.coerceIn(0, 9))
                if (pw != null) (out as? IOutFeatureSetEncryptHeader)?.setHeaderEncryption(true)
                val cb = if (pw != null) PackWithPassword(items, pw) else Pack(items)
                out.createArchive(RandomAccessFileOutStream(raf), items.size, cb)
            } finally {
                runCatching { out.close() }
            }
        }
    }

    /** Packs documents picked with the system picker. */
    fun packUris(ctx: Context, uris: List<Uri>, dest: File, password: String?, format: PackFormat = PackFormat.ZIP) {
        if (format != PackFormat.ZIP) {
            val dir = File(ctx.cacheDir, "pack").apply { deleteRecursively(); mkdirs() }
            val copies = uris.mapIndexed { i, u ->
                // The name comes from the other app: only its last part, never "..", so the copy stays in the folder
                val f = uniqueFile(dir, SafeName.of(displayName(ctx, u), "datei_$i"))
                ctx.contentResolver.openInputStream(u)?.use { ins -> f.outputStream().use { ins.copyTo(it) } }
                f
            }
            try { packFiles(copies, dest, password, format) } finally { dir.deleteRecursively() }
            return
        }
        ArchiveJob.start("Packe ${dest.name}")
        try {
            ZipOutputStream(FileOutputStream(dest), password?.takeIf { it.isNotEmpty() }?.toCharArray()).use { zos ->
                val used = mutableSetOf<String>()
                uris.forEachIndexed { i, u ->
                    ArchiveJob.check()
                    var name = SafeName.of(displayName(ctx, u), "datei_$i")
                    var k = 2
                    while (!used.add(name)) { name = "${name.substringBeforeLast('.')}_$k.${name.substringAfterLast('.')}"; k++ }
                    ArchiveJob.detail = name
                    val p = params(password).also { it.fileNameInZip = name }
                    zos.putNextEntry(p)
                    ctx.contentResolver.openInputStream(u)?.use { it.copyTo(zos) }
                    zos.closeEntry()
                    ArchiveJob.progress = (i + 1f) / uris.size
                }
            }
            Store.addArchive(ArchiveEntry(dest.name, "Gepackt · ${uris.size} Dateien" + if (!password.isNullOrEmpty()) " · Passwort" else "", "pack", path = dest.absolutePath))
        } catch (e: Exception) {
            dest.delete(); if (ArchiveJob.cancelled) throw ArchiveCancelled(); throw e
        } finally {
            ArchiveJob.done()
        }
    }

    /** Compression chosen in the Packen dialog: 0 Speichern, 1 Schnell, 5 Normal, 9 Beste. */
    @Volatile var level = 5

    private fun params(password: String?) = ZipParameters().apply {
        when {
            level <= 0 -> compressionMethod = net.lingala.zip4j.model.enums.CompressionMethod.STORE
            level <= 2 -> compressionLevel = net.lingala.zip4j.model.enums.CompressionLevel.FASTEST
            level >= 8 -> compressionLevel = net.lingala.zip4j.model.enums.CompressionLevel.ULTRA
            else -> compressionLevel = net.lingala.zip4j.model.enums.CompressionLevel.NORMAL
        }
        if (!password.isNullOrEmpty()) {
            isEncryptFiles = true
            encryptionMethod = EncryptionMethod.AES
            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
        }
    }

    fun displayName(ctx: Context, u: Uri): String? = runCatching {
        ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    /** Copies a picked document into the cache so it can be opened as a file. */
    fun cacheCopy(ctx: Context, u: Uri): File {
        // The name comes from the other app (document provider): only its last part, so it can't point at the app's own files
        val name = SafeName.of(displayName(ctx, u), "archiv.zip")
        val dir = File(ctx.cacheDir, "picked").apply { mkdirs() }
        val f = File(dir, name)
        if (!SafeName.inside(dir, f)) error("Ungültiger Dateiname")
        ctx.contentResolver.openInputStream(u)?.use { ins -> f.outputStream().use { ins.copyTo(it) } }
        return f
    }

    private object NullOut : OutputStream() {
        override fun write(b: Int) {}
        override fun write(b: ByteArray, off: Int, len: Int) {}
    }
}
