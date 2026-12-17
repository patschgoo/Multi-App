package com.multiapp.data

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.junrar.Archive
import net.lingala.zip4j.ZipFile
import net.lingala.zip4j.io.outputstream.ZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/** State of the running archive job, shown in the Archive tool and in Dateien. */
object ArchiveJob {
    var running by mutableStateOf(false)
    var title by mutableStateOf("")
    var detail by mutableStateOf("")
    var progress by mutableStateOf(0f)

    fun start(t: String) { running = true; title = t; detail = ""; progress = 0f }
    fun done() { running = false }
}

class NeedsPassword : Exception("Passwort erforderlich")

object ArchiveOps {
    val downloads: File get() = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    fun isArchive(f: File) = f.extension.lowercase() in setOf("zip", "rar", "apks", "jar")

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

    /** Extracts ZIP or RAR into a new folder next to the archive (or [target]). Returns the folder. Blocking. */
    fun extract(file: File, password: String?, target: File? = null): File {
        val dest = target ?: uniqueDir(file.parentFile ?: downloads, file.nameWithoutExtension)
        ArchiveJob.start("Entpacke ${file.name}")
        try {
            if (file.extension.lowercase() == "rar") {
                Archive(file).use { a ->
                    if (a.isEncrypted) throw IllegalStateException("Passwortgeschützte RAR-Archive werden nicht unterstützt")
                    val headers = a.fileHeaders
                    headers.forEachIndexed { i, h ->
                        val out = File(dest, h.fileName.replace('\\', '/'))
                        if (!out.canonicalPath.startsWith(dest.canonicalPath)) return@forEachIndexed
                        if (h.isDirectory) out.mkdirs() else {
                            out.parentFile?.mkdirs()
                            FileOutputStream(out).use { a.extractFile(h, it) }
                        }
                        ArchiveJob.progress = (i + 1f) / headers.size
                        ArchiveJob.detail = h.fileName
                    }
                }
            } else {
                val z = ZipFile(file)
                if (z.isEncrypted) {
                    if (password.isNullOrEmpty()) throw NeedsPassword()
                    z.setPassword(password.toCharArray())
                }
                val headers = z.fileHeaders
                dest.mkdirs()
                headers.forEachIndexed { i, h ->
                    z.extractFile(h, dest.absolutePath)
                    ArchiveJob.progress = (i + 1f) / headers.size
                    ArchiveJob.detail = h.fileName
                }
            }
            Store.addArchive(ArchiveEntry(file.name, "Entpackt nach ${dest.name}", "extract"))
            return dest
        } catch (e: Exception) {
            if (e !is NeedsPassword) dest.deleteRecursively()
            throw e
        } finally {
            ArchiveJob.done()
        }
    }

    /** Checks every entry by reading it fully (CRC is verified while reading). Returns a summary text. */
    fun test(file: File, password: String?): String {
        ArchiveJob.start("Teste ${file.name}")
        try {
            var n = 0
            if (file.extension.lowercase() == "rar") {
                Archive(file).use { a ->
                    val headers = a.fileHeaders
                    headers.forEachIndexed { i, h ->
                        if (!h.isDirectory) { a.extractFile(h, NullOut); n++ }
                        ArchiveJob.progress = (i + 1f) / headers.size
                    }
                }
            } else {
                val z = ZipFile(file)
                if (z.isEncrypted) {
                    if (password.isNullOrEmpty()) throw NeedsPassword()
                    z.setPassword(password.toCharArray())
                }
                val headers = z.fileHeaders
                headers.forEachIndexed { i, h ->
                    if (!h.isDirectory) { z.getInputStream(h).use { it.copyTo(NullOut) }; n++ }
                    ArchiveJob.progress = (i + 1f) / headers.size
                }
            }
            val msg = "Getestet · $n Dateien, keine Fehler"
            Store.addArchive(ArchiveEntry(file.name, msg, "test"))
            return msg
        } finally {
            ArchiveJob.done()
        }
    }

    /** Packs files/folders into a ZIP (optional AES-256 password). Blocking. */
    fun packFiles(files: List<File>, dest: File, password: String?) {
        ArchiveJob.start("Packe ${dest.name}")
        try {
            val z = ZipFile(dest, password?.takeIf { it.isNotEmpty() }?.toCharArray())
            val p = params(password)
            files.forEachIndexed { i, f ->
                ArchiveJob.detail = f.name
                if (f.isDirectory) z.addFolder(f, p) else z.addFile(f, p)
                ArchiveJob.progress = (i + 1f) / files.size
            }
            Store.addArchive(ArchiveEntry(dest.name, "Gepackt · ${files.size} Elemente" + if (!password.isNullOrEmpty()) " · Passwort" else "", "pack"))
        } catch (e: Exception) {
            dest.delete(); throw e
        } finally {
            ArchiveJob.done()
        }
    }

    /** Packs documents picked with the system picker. */
    fun packUris(ctx: Context, uris: List<Uri>, dest: File, password: String?) {
        ArchiveJob.start("Packe ${dest.name}")
        try {
            ZipOutputStream(FileOutputStream(dest), password?.takeIf { it.isNotEmpty() }?.toCharArray()).use { zos ->
                val used = mutableSetOf<String>()
                uris.forEachIndexed { i, u ->
                    var name = displayName(ctx, u) ?: "datei_$i"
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
            Store.addArchive(ArchiveEntry(dest.name, "Gepackt · ${uris.size} Dateien" + if (!password.isNullOrEmpty()) " · Passwort" else "", "pack"))
        } catch (e: Exception) {
            dest.delete(); throw e
        } finally {
            ArchiveJob.done()
        }
    }

    private fun params(password: String?) = ZipParameters().apply {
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
        val name = displayName(ctx, u) ?: "archiv.zip"
        val dir = File(ctx.cacheDir, "picked").apply { mkdirs() }
        val f = File(dir, name)
        ctx.contentResolver.openInputStream(u)?.use { ins -> f.outputStream().use { ins.copyTo(it) } }
        return f
    }

    private object NullOut : OutputStream() {
        override fun write(b: Int) {}
        override fun write(b: ByteArray, off: Int, len: Int) {}
    }
}
