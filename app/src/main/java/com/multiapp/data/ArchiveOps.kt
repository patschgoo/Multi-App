package com.multiapp.data

import com.multiapp.ui.anz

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
import net.sf.sevenzipjbinding.IOutStream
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
    ZIP("zip", "ZIP", true), SEVEN_Z("7z", "7z", true), TAR("tar", "TAR", false),
    // picked feature 16A: packed TAR (Linux, NAS, servers)
    TAR_GZ("tar.gz", "TAR.GZ", false), TAR_XZ("tar.xz", "TAR.XZ", false);

    /** ZIP and 7z can be split into parts */
    val splits: Boolean get() = this == ZIP || this == SEVEN_Z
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
        // a split 7z is Name.7z.001 …: the name counts as taken when its first part is there
        fun taken(x: File) = x.exists() || (x.name.endsWith(".7z", true) && File(x.path + ".001").exists())
        if (!taken(f)) return f
        // "Fotos.tar.gz" → "Fotos (2).tar.gz"
        val double = Regex("(?i)\\.tar\\.(gz|xz|bz2)$").find(name)
        val base = if (double != null) name.substring(0, double.range.first) else name.substringBeforeLast('.', name)
        val ext = if (double != null) double.value else name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        var i = 2
        while (taken(f)) { f = File(dir, "$base ($i)$ext"); i++ }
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
                else -> seven(file, password, dest, test = false)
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
                else -> seven(file, password, null, test = true)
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
        seven(inner, null, dest, test = false)
        inner.delete()
    }

    /** 7-Zip, but a TAR whose long or umlaut names 7-Zip can't read goes through [TarFiles]. */
    private fun seven(file: File, password: String?, dest: File?, test: Boolean): Int =
        if (TarFiles.pax(file)) TarFiles.extract(file, dest, check = ArchiveJob::check) { p, name -> ArchiveJob.progress = p; ArchiveJob.detail = name }
        else sevenZip(file, password, dest, test)

    /** Opens [file] with 7-Zip (RAR 4/5, 7z, TAR, GZ, BZ2, ISO, CAB, …) and extracts or tests it. Returns the file count. */
    private fun sevenZip(file: File, password: String?, dest: File?, test: Boolean): Int {
        val volumes = Volumes(file, password)
        val archive: IInArchive = try {
            openIn(file, volumes)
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
            if (cb.errors > 0) throw IllegalStateException("${anz(cb.errors, "Datei")} sind beschädigt")
            return cb.files
        } finally {
            runCatching { archive.close() }
            volumes.close()
        }
    }

    /**
     * Opens [file] with 7-Zip. A split 7z (Name.7z.001, .002 …, picked feature 16A) is read as one stream over all its
     * parts (7-Zip-JBinding's VolumedArchiveInStream asks [volumes] for each next part); RAR parts come by the callback.
     */
    private fun openIn(file: File, volumes: Volumes): IInArchive {
        if (file.name.endsWith(".7z.001")) {
            runCatching {
                return SevenZip.openInArchive(ArchiveFormat.SEVEN_ZIP, net.sf.sevenzipjbinding.impl.VolumedArchiveInStream(file.absolutePath, volumes), volumes)
            }
        }
        return SevenZip.openInArchive(null, volumes.open(file.absolutePath), volumes)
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
            else if (TarFiles.pax(file)) TarFiles.open(file) { t -> Summary(t.entries.count { !it.isDirectory }, t.entries.count { it.isDirectory }, false) }
            else {
                val volumes = Volumes(file, null)
                val archive: IInArchive = try {
                    openIn(file, volumes)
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
            else -> if (TarFiles.pax(file)) TarFiles.open(file) { t ->
                t.entries.mapIndexed { i, e -> Entry(i, TarFiles.path(e), e.isDirectory, if (e.isDirectory) 0 else e.realSize, e.lastModifiedDate?.time) }.filter { it.path.isNotEmpty() }
            } else {
                val volumes = Volumes(file, password)
                val archive: IInArchive = try {
                    openIn(file, volumes)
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
                else -> if (TarFiles.pax(file)) TarFiles.extract(file, dest, chosen.mapTo(HashSet()) { it.index }, strip, ArchiveJob::check) { p, name ->
                    ArchiveJob.progress = p; ArchiveJob.detail = name
                } else {
                    val volumes = Volumes(file, password)
                    val archive = try { openIn(file, volumes) }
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
                        if (cb.errors > 0) throw IllegalStateException("${anz(cb.errors, "Datei")} sind beschädigt")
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
            val split = splitMb.takeIf { format.splits && it > 0 }
            val note = comment.trim().takeIf { format == PackFormat.ZIP && it.isNotEmpty() }
            if (split != null && format == PackFormat.SEVEN_Z) sevenPack(files, dest, password, format, split.toLong() * 1024 * 1024)
            else if (split != null) zipSplit(files, dest, password, split.toLong() * 1024 * 1024, note)
            else if (format == PackFormat.TAR_GZ || format == PackFormat.TAR_XZ) tarPack(files, dest, format)
            else if (format == PackFormat.ZIP) {
                val z = ZipFile(dest, password?.takeIf { it.isNotEmpty() }?.toCharArray())
                val p = params(password)
                files.forEachIndexed { i, f ->
                    ArchiveJob.check()
                    ArchiveJob.detail = f.name
                    if (f.isDirectory) z.addFolder(f, p) else z.addFile(f, p)
                    ArchiveJob.progress = (i + 1f) / files.size
                }
                if (note != null) z.setComment(note)
            } else sevenPack(files, dest, password, format)
            val first = if (dest.exists()) dest else sevenParts(dest).firstOrNull() ?: dest
            Store.addArchive(ArchiveEntry(first.name, "Gepackt · ${anz(files.size, "Element")}" + (if (!password.isNullOrEmpty()) " · Passwort" else "") +
                (sevenParts(dest).size.takeIf { it > 1 }?.let { " · $it Teile" } ?: ""), "pack", path = first.absolutePath))
        } catch (e: Exception) {
            dest.delete(); partsOf(dest).forEach { it.delete() }; sevenParts(dest).forEach { it.delete() }
            if (ArchiveJob.cancelled) throw ArchiveCancelled(); throw e
        } finally {
            splitMb = 0; comment = ""
            ArchiveJob.done()
        }
    }

    /** Set by the Packen dialog for the next ZIP (picked 9B): part size in MB (0 = one file) and an archive comment. */
    @Volatile var splitMb = 0
    @Volatile var comment = ""

    /** The parts of a split 7z: Name.7z.001, Name.7z.002 … */
    fun sevenParts(sevenZ: File): List<File> =
        sevenZ.parentFile?.listFiles { f -> f.name.matches(Regex(Regex.escape(sevenZ.name) + "\\.\\d{3}")) }?.sortedBy { it.name }.orEmpty()

    /** The other parts of a split ZIP: Name.z01, Name.z02 … (the last part is the .zip itself). */
    fun partsOf(zip: File): List<File> {
        val base = zip.name.substringBeforeLast('.')
        return zip.parentFile?.listFiles { f -> f.name.matches(Regex(Regex.escape(base) + "\\.z\\d{2,}", RegexOption.IGNORE_CASE)) }?.toList().orEmpty()
    }

    /** Packs into a ZIP split into parts of [partBytes] (Name.z01, Name.z02 …, Name.zip). Folders keep their paths. */
    private fun zipSplit(files: List<File>, dest: File, password: String?, partBytes: Long, note: String?) {
        val items = mutableListOf<Pair<String, File>>()
        fun walk(f: File, path: String) {
            if (f.isDirectory) {
                val kids = f.listFiles()?.sortedBy { it.name }.orEmpty()
                if (kids.isEmpty()) items += "$path/" to f
                kids.forEach { walk(it, "$path/${it.name}") }
            } else items += path to f
        }
        files.forEach { walk(it, it.name) }
        val split = net.lingala.zip4j.io.outputstream.SplitOutputStream(dest, partBytes.coerceAtLeast(65_536L))
        ZipOutputStream(split, password?.takeIf { it.isNotEmpty() }?.toCharArray()).use { zos ->
            items.forEachIndexed { i, (path, f) ->
                ArchiveJob.check()
                ArchiveJob.detail = f.name
                val p = params(password).also { it.fileNameInZip = path; it.lastModifiedFileTime = f.lastModified() }
                if (f.isDirectory) { p.isEncryptFiles = false; p.compressionMethod = net.lingala.zip4j.model.enums.CompressionMethod.STORE }
                zos.putNextEntry(p)
                if (f.isFile) FileInputStream(f).use { it.copyTo(zos) }
                zos.closeEntry()
                ArchiveJob.progress = (i + 1f) / items.size
            }
            if (note != null) zos.setComment(note)
        }
    }

    /** ZIP-type archives can be changed in place; 7z by packing it again. Everything else only converts (picked 8A). */
    fun canEdit(f: File) = f.isFile && f.extension.lowercase().let { it in ZIP4J || it == "7z" }

    /**
     * Adds [add] (files or folders) into [inside] („“ = top) and/or removes [remove] (with everything below folders).
     * A copy of the old archive goes into the Papierkorb first. Blocking.
     */
    fun edit(ctx: Context, file: File, password: String?, add: List<File>, inside: String, remove: List<Entry>, all: List<Entry>) {
        ArchiveJob.start(if (add.isNotEmpty()) "Füge zu ${file.name} hinzu" else "Entferne aus ${file.name}")
        val work = File(ctx.cacheDir, "archive-edit/" + System.nanoTime())
        try {
            if (!file.inputStream().use { FileTrash.keepCopy(ctx, it, file.absolutePath) }) throw IllegalStateException("Sicherungskopie im Papierkorb ging nicht")
            val gone = all.filter { e -> remove.any { r -> e.index == r.index || (r.isDir && e.path.startsWith(r.path + "/")) } }
            if (file.extension.lowercase() in ZIP4J) {
                // changed on a copy: cancelling or an error half-way leaves the ZIP exactly as it was
                val copy = File(work.apply { mkdirs() }, "neu." + file.extension.lowercase())
                file.copyTo(copy, overwrite = true)
                val z = ZipFile(copy)
                password?.takeIf { it.isNotEmpty() }?.let { z.setPassword(it.toCharArray()) }
                if (gone.isNotEmpty()) {
                    val headers = z.fileHeaders
                    val names = gone.mapNotNull { e -> headers.getOrNull(e.index)?.fileName }
                    z.removeFiles(names)
                }
                val p = params(password).also { if (inside.isNotEmpty()) it.rootFolderNameInZip = inside.trim('/') }
                add.forEachIndexed { i, f ->
                    ArchiveJob.check(); ArchiveJob.detail = f.name
                    if (f.isDirectory) z.addFolder(f, p) else z.addFile(f, p)
                    ArchiveJob.progress = (i + 1f) / add.size.coerceAtLeast(1)
                }
                runCatching { z.close() }
                ArchiveJob.check()
                if (!copy.renameTo(file)) copy.copyTo(file, overwrite = true)
            } else {
                // 7z: unpack all, change, pack again into a new file, then swap
                val tmp = File(work, "inhalt").apply { mkdirs() }
                extractAllInto(file, password, tmp)
                gone.forEach { File(tmp, it.path).deleteRecursively() }
                val into = if (inside.isEmpty()) tmp else File(tmp, inside.trim('/')).apply { mkdirs() }
                add.forEach { f -> ArchiveJob.check(); ArchiveJob.detail = f.name; f.copyRecursively(if (f.isDirectory) uniqueDir(into, f.name) else uniqueFile(into, f.name)) }
                val out = File(work, "neu.7z")
                ArchiveJob.title = "Packe ${file.name} neu"
                sevenPack(tmp.listFiles()?.toList().orEmpty(), out, password, PackFormat.SEVEN_Z)
                ArchiveJob.check()
                if (!out.renameTo(file)) { out.copyTo(file, overwrite = true) }
            }
            Store.addArchive(ArchiveEntry(file.name, buildString {
                if (add.isNotEmpty()) append("${add.size} hinzugefügt")
                if (gone.isNotEmpty()) { if (isNotEmpty()) append(" · "); append("${remove.size} entfernt") }
            }, "pack", path = file.absolutePath))
        } catch (e: Exception) {
            if (ArchiveJob.cancelled) throw ArchiveCancelled()
            throw e
        } finally {
            work.deleteRecursively()
            ArchiveJob.done()
        }
    }

    /** Unpacks every entry (keeps the job running; used by edit and convert). */
    private fun extractAllInto(file: File, password: String?, dest: File) {
        val ext = file.extension.lowercase()
        when (ext) {
            in ZIP4J -> zipExtract(file, password, dest, test = false)
            "xz", "txz", "lzma", "tlz" -> streamExtract(file, dest)
            else -> seven(file, password, dest, test = false)
        }
    }

    /** Turns any readable archive (also RAR) into a new ZIP or 7z next to it; the original stays. Blocking. Returns the new file. */
    fun convert(ctx: Context, file: File, password: String?, format: PackFormat, newPassword: String?): File {
        val dest = uniqueFile(file.parentFile ?: downloads, baseName(file) + "." + format.ext)
        ArchiveJob.start("Wandle ${file.name} in ${format.label} um")
        val work = File(ctx.cacheDir, "archive-convert/" + System.nanoTime()).apply { mkdirs() }
        try {
            extractAllInto(file, password, work)
            unpackInnerTar(work)
            ArchiveJob.check()
            ArchiveJob.title = "Packe ${dest.name}"; ArchiveJob.progress = 0f
            val kids = work.listFiles()?.toList().orEmpty()
            if (format == PackFormat.ZIP) {
                val z = ZipFile(dest, newPassword?.takeIf { it.isNotEmpty() }?.toCharArray())
                val p = params(newPassword)
                kids.forEachIndexed { i, f -> ArchiveJob.check(); ArchiveJob.detail = f.name; if (f.isDirectory) z.addFolder(f, p) else z.addFile(f, p); ArchiveJob.progress = (i + 1f) / kids.size }
            } else sevenPack(kids, dest, newPassword, format)
            Store.addArchive(ArchiveEntry(dest.name, "Umgewandelt aus ${file.name}", "pack", path = dest.absolutePath))
            return dest
        } catch (e: Exception) {
            dest.delete()
            if (ArchiveJob.cancelled) throw ArchiveCancelled()
            throw e
        } finally {
            work.deleteRecursively()
            ArchiveJob.done()
        }
    }

    /**
     * „Reparieren“ for damaged ZIPs (picked 9B): reads entry by entry from the start and copies every readable file into
     * „Name (repariert).zip“. Returns the new file and how many entries were rescued. Not possible for RAR.
     */
    fun repairZip(file: File, password: String?): Pair<File, Int> {
        val dest = uniqueFile(file.parentFile ?: downloads, baseName(file) + " (repariert).zip")
        ArchiveJob.start("Repariere ${file.name}")
        var saved = 0
        try {
            val buf = ByteArray(64 * 1024)
            val pw = password?.takeIf { it.isNotEmpty() }
            // a ZIP with a password stays protected: the rescued copy gets the same password (AES)
            ZipOutputStream(FileOutputStream(dest), pw?.toCharArray()).use { out ->
                net.lingala.zip4j.io.inputstream.ZipInputStream(FileInputStream(file), pw?.toCharArray()).use { zin ->
                    while (true) {
                        ArchiveJob.check()
                        val h = runCatching { zin.nextEntry }.getOrNull() ?: break
                        ArchiveJob.detail = h.fileName
                        if (h.isEncrypted && pw == null) throw NeedsPassword()
                        val tmp = File.createTempFile("rep", null)
                        try {
                            // read the whole entry first: a broken one must not end up half in the new ZIP
                            val read = runCatching { tmp.outputStream().use { o -> while (true) { val n = zin.read(buf); if (n < 0) break; o.write(buf, 0, n) } } }
                            val err = read.exceptionOrNull()
                            if (err != null) {
                                val wrong = err is net.lingala.zip4j.exception.ZipException && err.type == net.lingala.zip4j.exception.ZipException.Type.WRONG_PASSWORD
                                if (h.isEncrypted && saved == 0 && wrong) throw WrongPassword()
                                break
                            }
                            val p = ZipParameters().also {
                                it.fileNameInZip = h.fileName; it.lastModifiedFileTime = h.lastModifiedTimeEpoch
                                if (pw != null && !h.isDirectory) { it.isEncryptFiles = true; it.encryptionMethod = EncryptionMethod.AES; it.aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256 }
                            }
                            if (h.isDirectory) { p.compressionMethod = net.lingala.zip4j.model.enums.CompressionMethod.STORE; out.putNextEntry(p); out.closeEntry() }
                            else { out.putNextEntry(p); FileInputStream(tmp).use { it.copyTo(out) }; out.closeEntry(); saved++ }
                        } finally { tmp.delete() }
                    }
                }
            }
            if (saved == 0) { dest.delete(); throw IllegalStateException("Keine lesbaren Dateien gefunden") }
            Store.addArchive(ArchiveEntry(dest.name, "Repariert · ${anz(saved, "Datei")} gerettet", "test", path = dest.absolutePath))
            return dest to saved
        } catch (e: Exception) {
            if (ArchiveJob.cancelled) { dest.delete(); throw ArchiveCancelled() }
            if (saved == 0) dest.delete()
            throw e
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

    /**
     * Writes a 7z straight into parts of [part] bytes: Name.7z.001, .002 … (picked feature 16A). 7-Zip goes back to the
     * start to write the header at the end, so every part stays open until the archive is done.
     */
    private class SplitOutStream(val base: File, val part: Long) : IOutStream, java.io.Closeable {
        private val parts = ArrayList<RandomAccessFile>()
        private var pos = 0L
        private var size = 0L
        private fun name(i: Int) = File(base.path + "." + (i + 1).toString().padStart(3, '0'))
        private fun raf(i: Int): RandomAccessFile {
            while (parts.size <= i) parts += RandomAccessFile(name(parts.size), "rw").also { it.setLength(0) }
            return parts[i]
        }
        override fun write(data: ByteArray): Int {
            var off = 0
            while (off < data.size) {
                val i = (pos / part).toInt(); val at = pos % part
                val n = minOf(part - at, (data.size - off).toLong()).toInt()
                raf(i).apply { seek(at); write(data, off, n) }
                off += n; pos += n
            }
            if (pos > size) size = pos
            return data.size
        }
        override fun seek(offset: Long, seekOrigin: Int): Long {
            pos = when (seekOrigin) { 0 -> offset; 1 -> pos + offset; 2 -> size + offset; else -> throw SevenZipException("seek $seekOrigin") }
            return pos
        }
        override fun setSize(newSize: Long) {
            size = newSize
            val last = if (newSize <= 0) -1 else ((newSize - 1) / part).toInt()
            while (parts.size - 1 > last) { val i = parts.lastIndex; runCatching { parts.removeAt(i).close() }; name(i).delete() }
            if (last >= 0) raf(last).setLength(newSize - last * part)
        }
        override fun close() { parts.forEach { runCatching { it.close() } } }
    }

    /** TAR packed with gzip or xz (picked feature 16A), written in one go with Commons Compress. */
    private fun tarPack(files: List<File>, dest: File, format: PackFormat) {
        val items = mutableListOf<Pair<String, File>>()
        fun walk(f: File, path: String) {
            items += path to f
            if (f.isDirectory) f.listFiles()?.sortedBy { it.name }?.forEach { walk(it, "$path/${it.name}") }
        }
        files.forEach { walk(it, it.name) }
        val total = items.sumOf { if (it.second.isFile) it.second.length() else 0L }.coerceAtLeast(1L)
        var done = 0L
        val raw = FileOutputStream(dest).buffered(256 * 1024)
        val packed: OutputStream = if (format == PackFormat.TAR_GZ)
            org.apache.commons.compress.compressors.gzip.GzipCompressorOutputStream(raw,
                org.apache.commons.compress.compressors.gzip.GzipParameters().apply { compressionLevel = level.coerceIn(0, 9) })
        // xz: „Beste“ stops at preset 5 (about 94 MB while packing; 9 would need about 670 MB)
        else org.apache.commons.compress.compressors.xz.XZCompressorOutputStream(raw, when { level <= 0 -> 0; level <= 2 -> 1; level >= 8 -> 5; else -> 3 })
        org.apache.commons.compress.archivers.tar.TarArchiveOutputStream(packed).use { tar ->
            tar.setLongFileMode(org.apache.commons.compress.archivers.tar.TarArchiveOutputStream.LONGFILE_POSIX)
            tar.setBigNumberMode(org.apache.commons.compress.archivers.tar.TarArchiveOutputStream.BIGNUMBER_POSIX)
            items.forEach { (path, f) ->
                ArchiveJob.check()
                ArchiveJob.detail = f.name
                val e = org.apache.commons.compress.archivers.tar.TarArchiveEntry(f, if (f.isDirectory) "$path/" else path)
                tar.putArchiveEntry(e)
                if (f.isFile) FileInputStream(f).use { ins ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val n = ins.read(buf); if (n < 0) break
                        tar.write(buf, 0, n); done += n
                        ArchiveJob.progress = done.toFloat() / total
                        ArchiveJob.check()
                    }
                }
                tar.closeArchiveEntry()
            }
            tar.finish()
        }
    }

    private fun sevenPack(files: List<File>, dest: File, password: String?, format: PackFormat, partBytes: Long? = null) {
        val items = mutableListOf<Pair<String, File>>()
        fun walk(f: File, path: String) {
            items += path to f
            if (f.isDirectory) f.listFiles()?.sortedBy { it.name }?.forEach { walk(it, "$path/${it.name}") }
        }
        files.forEach { walk(it, it.name) }
        val pw = password?.takeIf { it.isNotEmpty() && format.password }
        fun write(stream: IOutStream) {
            val out = SevenZip.openOutArchive(if (format == PackFormat.SEVEN_Z) ArchiveFormat.SEVEN_ZIP else ArchiveFormat.TAR)
            try {
                (out as? IOutFeatureSetLevel)?.setLevel(level.coerceIn(0, 9))
                if (pw != null) (out as? IOutFeatureSetEncryptHeader)?.setHeaderEncryption(true)
                val cb = if (pw != null) PackWithPassword(items, pw) else Pack(items)
                out.createArchive(stream, items.size, cb)
            } finally {
                runCatching { out.close() }
            }
        }
        // split 7z (picked feature 16A): straight into Name.7z.001, .002 …, at least 64 KB each
        if (partBytes != null && format == PackFormat.SEVEN_Z) SplitOutStream(dest, partBytes.coerceAtLeast(65_536L)).use { write(it) }
        else RandomAccessFile(dest, "rw").use { raf -> write(RandomAccessFileOutStream(raf)) }
    }

    /** Packs documents picked with the system picker. */
    fun packUris(ctx: Context, uris: List<Uri>, dest: File, password: String?, format: PackFormat = PackFormat.ZIP) {
        if (format != PackFormat.ZIP || splitMb > 0 || comment.isNotBlank()) {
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
            Store.addArchive(ArchiveEntry(dest.name, "Gepackt · ${anz(uris.size, "Datei")}" + if (!password.isNullOrEmpty()) " · Passwort" else "", "pack", path = dest.absolutePath))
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
            level >= 8 -> compressionLevel = net.lingala.zip4j.model.enums.CompressionLevel.MAXIMUM
            else -> compressionLevel = net.lingala.zip4j.model.enums.CompressionLevel.NORMAL
        }
        if (!password.isNullOrEmpty()) {
            isEncryptFiles = true
            encryptionMethod = EncryptionMethod.AES
            aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
        }
    }

    fun displayName(ctx: Context, u: Uri): String? = runCatching {
        // file uris come from the own file chooser (SD cards and sticks)
        if (u.scheme == "file") return@runCatching u.lastPathSegment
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
