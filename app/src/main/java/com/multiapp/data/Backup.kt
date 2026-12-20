package com.multiapp.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** All Multi-App data (tasks, notes, settings, note history, note photos) in one ZIP file. */
object Backup {
    private const val DATA = "multiapp-data.json"
    private const val VERSIONS = "multiapp-versions.json"
    private const val SETTINGS = "multiapp-settings.json"
    private const val IMAGES = "images/"
    /** Protected backups hold only app data and are decrypted in memory; anything bigger is not one of ours. */
    private const val MAX_ENCRYPTED = 256L * 1024 * 1024

    /** Start of a password-protected backup: magic + AES-GCM data (see Crypto). */
    private val MAGIC = "MULTIAPP-ENC1\n".toByteArray()

    class NeedPassword : Exception("Diese Sicherung ist mit einem Passwort geschützt")

    /**
     * A backup that was read: the app data, the note history and the phone settings (when the backup has them),
     * and the note photos unpacked into the folder [images] (null when not unpacked).
     */
    class Content(val json: String, val versions: String?, val settings: String?, val images: File?)

    /** Writes the backup (encrypted when [pw] is given); returns how many notes and tasks it holds. */
    fun export(ctx: Context, uri: Uri, pw: String? = null): String {
        // Built and checked completely first; the chosen file is only written once that worked.
        val tmp = build(ctx, pw)
        try {
            (openTruncating(ctx, uri) ?: throw IllegalStateException("Datei konnte nicht geschrieben werden"))
                .use { o -> tmp.inputStream().use { it.copyTo(o) } }
        } finally { tmp.delete() }
        return summary(pw)
    }

    /** "wt" (truncate) where the provider supports it, otherwise "w" (some cloud apps only know "w"). */
    fun openTruncating(ctx: Context, uri: Uri): java.io.OutputStream? =
        runCatching { ctx.contentResolver.openOutputStream(uri, "wt") }.getOrNull() ?: ctx.contentResolver.openOutputStream(uri, "w")

    fun summary(pw: String?) = "${Store.notes.size} Notizen, ${Store.tasks.size} Aufgaben" + if (pw.isNullOrEmpty()) "" else ", mit Passwort"

    /** Folder in the app's cache for backups being built or read. */
    fun workDir(ctx: Context) = File(ctx.cacheDir, "backup").apply { mkdirs() }

    /**
     * Builds the backup into a temp file and reads it back to check it. The caller deletes the file.
     * Throws (and leaves nothing behind) when it could not be built completely.
     */
    fun build(ctx: Context, pw: String?): File {
        val f = File.createTempFile("sicherung", ".zip", workDir(ctx))
        try {
            FileOutputStream(f).use { o ->
                write(o, pw, Store.jsonForBackup(), runCatching { NoteVersions.backupText(ctx) }.getOrNull(),
                    runCatching { DeviceSettings.json(ctx) }.getOrNull(),
                    File(ctx.filesDir, "images").listFiles()?.filter { it.isFile }.orEmpty())
                o.fd.sync()
            }
            verify(f, pw)
            return f
        } catch (e: Throwable) {
            f.delete()
            throw e
        }
    }

    /** Reads a built backup back; throws when it is damaged. */
    fun verify(f: File, pw: String?) {
        val c = f.inputStream().use { parse(it, pw, null) }
        org.json.JSONObject(c.json)
    }

    /**
     * Writes a backup ZIP to [out] (not closed): app data, note history, phone settings, photos.
     * With [pw] the ZIP is encrypted (MAGIC + salt | iv | AES-GCM), the same format as always.
     */
    fun write(out: OutputStream, pw: String?, json: String, versions: String?, settings: String?, images: List<File>) {
        if (pw.isNullOrEmpty()) { zip(out, json, versions, settings, images); return }
        val buf = Buf()
        zip(buf, json, versions, settings, images)
        out.write(MAGIC)
        out.write(Crypto.encrypt(pw, buf.bytes()))
        out.flush()
    }

    private class Buf : ByteArrayOutputStream() { fun bytes(): ByteArray = if (buf.size == count) buf else toByteArray() }

    private fun zip(out: OutputStream, json: String, versions: String?, settings: String?, images: List<File>) {
        val z = ZipOutputStream(out)
        z.putNextEntry(ZipEntry(DATA)); z.write(json.toByteArray()); z.closeEntry()
        if (versions != null) { z.putNextEntry(ZipEntry(VERSIONS)); z.write(versions.toByteArray()); z.closeEntry() }
        if (settings != null) { z.putNextEntry(ZipEntry(SETTINGS)); z.write(settings.toByteArray()); z.closeEntry() }
        images.forEach { f ->
            z.putNextEntry(ZipEntry(IMAGES + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
        }
        // scan pages for "Scan bearbeiten" (p6 item 11)
        runCatching { com.multiapp.data.scan.ScanStore.toZip(z) }
        z.finish()
        z.flush()
    }

    /**
     * Reads a backup piece by piece (also very large cloud backups with folders): only the app data is kept in memory,
     * photos are unpacked into the cache. Throws [NeedPassword] for a protected backup without (or with a wrong) [pw].
     */
    fun read(ctx: Context, uri: Uri, pw: String? = null): Content {
        val stage = File(workDir(ctx), "restore").apply { deleteRecursively(); mkdirs() }
        val ins = ctx.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Datei nicht lesbar")
        return ins.use { parse(it, pw, stage) }
    }

    /** Name of the app data inside a cloud backup ZIP that also holds folders. */
    const val NESTED = "Multi-App-Sicherung.zip"

    /**
     * Reads a backup from [input] (which is not closed). Photos are written to [stage]/images when [stage] is given,
     * otherwise skipped. Folder files of a cloud backup ("Dateien/…") are skipped without keeping them.
     */
    fun parse(input: InputStream, pw: String?, stage: File?): Content {
        val b = BufferedInputStream(input, 64 * 1024)
        b.mark(MAGIC.size + 1)
        val head = ByteArray(MAGIC.size)
        var got = 0
        while (got < head.size) { val r = b.read(head, got, head.size - got); if (r < 0) break; got += r }
        val zipIn: InputStream = if (got == head.size && head.contentEquals(MAGIC)) {
            if (pw.isNullOrEmpty()) throw NeedPassword()
            val raw = readLimited(b, MAX_ENCRYPTED)
            java.io.ByteArrayInputStream(Crypto.decrypt(pw, raw) ?: throw NeedPassword())
        } else { b.reset(); b }
        var json: String? = null
        var versions: String? = null
        var settings: String? = null
        var nested: Content? = null
        val imgDir = stage?.let { File(it, "images").apply { mkdirs() } }
        val z = ZipInputStream(zipIn)
        while (true) {
            val e = z.nextEntry ?: break
            when {
                e.name == DATA -> json = z.readBytes().toString(Charsets.UTF_8)
                e.name == VERSIONS -> versions = z.readBytes().toString(Charsets.UTF_8)
                e.name == SETTINGS -> settings = z.readBytes().toString(Charsets.UTF_8)
                e.name == NESTED && json == null && nested == null -> nested = parse(KeepOpen(z), pw, stage)
                e.name.startsWith(com.multiapp.data.scan.ScanStore.ZIP) && !e.isDirectory && stage != null ->
                    com.multiapp.data.scan.ScanStore.fromZip(z, e.name, stage)
                e.name.startsWith(IMAGES) && !e.isDirectory && imgDir != null -> {
                    val name = File(e.name).name
                    if (name.isNotEmpty() && name != "." && name != "..") FileOutputStream(File(imgDir, name)).use { z.copyTo(it) }
                }
            }
        }
        if (json == null) nested?.let { return it }
        return Content(json ?: throw IllegalStateException("Das ist keine Multi-App-Sicherung"), versions, settings, imgDir)
    }

    private fun readLimited(i: InputStream, max: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val r = i.read(buf)
            if (r < 0) break
            total += r
            if (total > max) throw IllegalStateException("Die Sicherung ist zu groß")
            out.write(buf, 0, r)
        }
        return out.toByteArray()
    }

    /** Reading a ZIP inside a ZIP must not close the outer one. */
    private class KeepOpen(i: InputStream) : FilterInputStream(i) { override fun close() {} }

    /**
     * Puts a read backup in place: photos, then app data, note history and phone settings. Returns how many
     * entries of the app data could not be read (0 = all).
     */
    suspend fun apply(ctx: Context, c: Content): Int {
        withContext(Dispatchers.IO) {
            val dir = File(ctx.filesDir, "images").apply { mkdirs() }
            c.images?.listFiles()?.forEach { f ->
                val d = File(dir, f.name)
                if (!f.renameTo(d)) { f.copyTo(d, overwrite = true); f.delete() }
            }
            c.images?.parentFile?.let { runCatching { com.multiapp.data.scan.ScanStore.restore(ctx, it) } }
        }
        return withContext(Dispatchers.Main) {
            val bad = Store.restore(c.json)
            c.versions?.let { NoteVersions.restore(ctx, it) }
            c.settings?.let { DeviceSettings.apply(ctx, it) }
            Reminders.rescheduleAll(ctx)
            bad
        }
    }
}
