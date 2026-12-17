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

    /** Writes the backup; returns how many notes and tasks it holds. */
    fun export(ctx: Context, uri: Uri): String {
        val json = Store.json()
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { os ->
            ZipOutputStream(os).use { z ->
                z.putNextEntry(ZipEntry(DATA)); z.write(json.toByteArray()); z.closeEntry()
                File(ctx.filesDir, "images").listFiles()?.forEach { f ->
                    z.putNextEntry(ZipEntry(IMAGES + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
                }
            }
        } ?: throw IllegalStateException("Datei konnte nicht geschrieben werden")
        return "${Store.notes.size} Notizen, ${Store.tasks.size} Aufgaben"
    }

    /** Reads a backup and replaces the current data. Must be called on the main thread after [read]. */
    fun read(ctx: Context, uri: Uri): Pair<String, Map<String, ByteArray>> {
        var json: String? = null
        val images = mutableMapOf<String, ByteArray>()
        ctx.contentResolver.openInputStream(uri)?.use { ins ->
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
