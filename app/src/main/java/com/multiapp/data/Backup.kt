package com.multiapp.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** All Multi-App data (tasks, notes, settings, note photos) in one ZIP file. */
object Backup {
    private const val DATA = "multiapp-data.json"
    private const val IMAGES = "images/"

    /** Start of a password-protected backup: magic + AES-GCM data (see Crypto). */
    private val MAGIC = "MULTIAPP-ENC1\n".toByteArray()

    class NeedPassword : Exception("Diese Sicherung ist mit einem Passwort geschützt")

    /** Writes the backup (encrypted when [pw] is given); returns how many notes and tasks it holds. */
    fun export(ctx: Context, uri: Uri, pw: String? = null): String {
        val json = Store.json()
        val buf = java.io.ByteArrayOutputStream()
        ZipOutputStream(buf).use { z ->
            z.putNextEntry(ZipEntry(DATA)); z.write(json.toByteArray()); z.closeEntry()
            File(ctx.filesDir, "images").listFiles()?.forEach { f ->
                z.putNextEntry(ZipEntry(IMAGES + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
            }
        }
        val bytes = if (pw.isNullOrEmpty()) buf.toByteArray() else MAGIC + Crypto.encrypt(pw, buf.toByteArray())
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
            ?: throw IllegalStateException("Datei konnte nicht geschrieben werden")
        return "${Store.notes.size} Notizen, ${Store.tasks.size} Aufgaben" + if (pw.isNullOrEmpty()) "" else ", mit Passwort"
    }

    /** Reads a backup. Throws [NeedPassword] for a protected backup without (or with a wrong) [pw]. */
    fun read(ctx: Context, uri: Uri, pw: String? = null): Pair<String, Map<String, ByteArray>> {
        var json: String? = null
        val images = mutableMapOf<String, ByteArray>()
        val raw = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("Datei nicht lesbar")
        val zip = if (raw.size > MAGIC.size && raw.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            if (pw.isNullOrEmpty()) throw NeedPassword()
            Crypto.decrypt(pw, raw.copyOfRange(MAGIC.size, raw.size)) ?: throw NeedPassword()
        } else raw
        java.io.ByteArrayInputStream(zip).use { ins ->
            ZipInputStream(ins).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    when {
                        e.name == DATA -> json = z.readBytes().toString(Charsets.UTF_8)
                        e.name.startsWith(IMAGES) && !e.isDirectory && !e.name.contains("..") -> images[e.name.removePrefix(IMAGES)] = z.readBytes()
                    }
                }
            }
        }
        return (json ?: throw IllegalStateException("Das ist keine Multi-App-Sicherung")) to images
    }

    fun apply(ctx: Context, json: String, images: Map<String, ByteArray>) {
        val dir = File(ctx.filesDir, "images").apply { mkdirs() }
        images.forEach { (name, bytes) -> File(dir, File(name).name).writeBytes(bytes) }
        Store.restore(json)
        Reminders.rescheduleAll(ctx)
    }
}
