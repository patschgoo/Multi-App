package com.multiapp.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import java.io.File

/**
 * Files attached to calendar events and tasks. They are copies kept in the app (files/images, named
 * "att_<key>_<time>_<name>"), so they survive when the original is moved or deleted, go into the backup like note
 * photos, and open through the app's file provider. Only Multi-App sees them: the phone's calendar app does not.
 * [key]: "ev<event id>" for events, "t<task id>" for tasks.
 */
object Attachments {
    const val PREFIX = "att_"

    /** bumped on every change, so lists showing attachments read them again */
    var version by mutableIntStateOf(0)

    fun eventKey(id: Long) = "ev$id"
    fun taskKey(id: Long) = "t$id"

    private fun dir(ctx: Context) = File(ctx.filesDir, "images").apply { mkdirs() }

    fun list(ctx: Context, key: String): List<File> =
        dir(ctx).listFiles()?.filter { it.isFile && it.name.startsWith("$PREFIX${key}_") }?.sortedBy { it.name }.orEmpty()

    /** The name the file had when it was attached. */
    fun shownName(f: File): String = f.name.split('_', limit = 4).getOrNull(3) ?: f.name

    /** Name of a picked document (for showing before it is copied). */
    fun displayName(ctx: Context, uri: Uri): String = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Datei"

    /** Copies a picked document into the attachments of [key]. Null when it could not be read. Not on the main thread. */
    fun add(ctx: Context, key: String, uri: Uri): File? = runCatching {
        val name = SafeName.of(displayName(ctx, uri)).replace('_', '-').take(80)
        val out = File(dir(ctx), "$PREFIX${key}_${System.currentTimeMillis()}${(10..99).random()}_$name")
        ctx.contentResolver.openInputStream(uri)?.use { i -> out.outputStream().use { i.copyTo(it) } } ?: return null
        out
    }.getOrNull().also { if (it != null) version++ }

    /** Moves the attachments of [from] to [to] (an event that got a new id, e.g. moved to another calendar). */
    fun rekey(ctx: Context, from: String, to: String) {
        if (from == to) return
        list(ctx, from).forEach { f -> f.renameTo(File(f.parentFile, f.name.replaceFirst("$PREFIX${from}_", "$PREFIX${to}_"))) }
        version++
    }

    /** Copies the attachments of [from] to [to] (Duplizieren). */
    fun copy(ctx: Context, from: String, to: String) {
        list(ctx, from).forEach { f -> runCatching { f.copyTo(File(f.parentFile, f.name.replaceFirst("$PREFIX${from}_", "$PREFIX${to}_")), overwrite = true) } }
        version++
    }

    /**
     * Removes one attachment; it is kept aside in the cache until [restore] or the next start, for „Rückgängig“.
     * Returns the kept copy.
     */
    fun remove(ctx: Context, f: File): File? {
        val keep = File(File(ctx.cacheDir, "att_removed").apply { mkdirs() }, f.name)
        val ok = f.renameTo(keep) || runCatching { f.copyTo(keep, overwrite = true); f.delete() }.getOrDefault(false)
        version++
        return if (ok) keep else null
    }

    fun restore(ctx: Context, kept: File) {
        val back = File(dir(ctx), kept.name)
        if (!kept.renameTo(back)) runCatching { kept.copyTo(back, overwrite = true); kept.delete() }
        version++
    }

    /** All attachments of [key] (the event or task is deleted for good). */
    fun removeAll(ctx: Context, key: String) {
        list(ctx, key).forEach { it.delete() }
        version++
    }
}
