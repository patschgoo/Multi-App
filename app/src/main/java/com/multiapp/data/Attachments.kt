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

    /**
     * Attachments whose event or task is gone for good (deleted, purged from Zuletzt gelöscht) are removed at app start
     * (p6 5A). Files younger than a day stay, so a „Rückgängig“ or an event being saved right now keeps them. Phone-calendar
     * events are only checked when the calendar can be read; otherwise their files stay. Not on the main thread.
     */
    fun cleanOrphans(ctx: Context) {
        val files = dir(ctx).listFiles()?.filter { it.isFile && it.name.startsWith(PREFIX) }.orEmpty()
        if (files.isEmpty()) return
        val (taskIds, localIds) = java.util.concurrent.FutureTask(java.util.concurrent.Callable {
            (Store.tasks.map { it.id } + Store.taskTrash.map { it.first.id }).toSet() to Store.localEvents.map { it.id }.toSet()
        }).also { android.os.Handler(android.os.Looper.getMainLooper()).post(it) }.get(10, java.util.concurrent.TimeUnit.SECONDS)
        // nothing loaded (new install or unreadable save file): don't guess, keep everything
        if (taskIds.isEmpty() && localIds.isEmpty() && Store.notes.isEmpty()) return
        val canCal = CalendarRepo.canRead(ctx)
        val sysIds = if (!canCal) emptySet() else runCatching {
            val out = HashSet<Long>()
            ctx.contentResolver.query(android.provider.CalendarContract.Events.CONTENT_URI, arrayOf(android.provider.CalendarContract.Events._ID),
                "${android.provider.CalendarContract.Events.DELETED} = 0", null, null)?.use { c -> while (c.moveToNext()) out += c.getLong(0) }
            out
        }.getOrNull() ?: return
        val limit = System.currentTimeMillis() - 86_400_000L
        var n = 0
        for (f in files) {
            if (f.lastModified() > limit) continue
            val key = f.name.removePrefix(PREFIX).substringBefore('_')
            val gone = when {
                key.startsWith("ev") -> key.removePrefix("ev").toLongOrNull()?.let { id -> id !in localIds && canCal && id !in sysIds } ?: false
                key.startsWith("t") -> key.removePrefix("t").toLongOrNull()?.let { id -> id !in taskIds } ?: false
                else -> false
            }
            if (gone && f.delete()) n++
        }
        if (n > 0) version++
    }

    /** Total size of all attachments (Einstellungen › Sicherung). */
    fun totalBytes(ctx: Context): Long = dir(ctx).listFiles()?.filter { it.isFile && it.name.startsWith(PREFIX) }?.sumOf { it.length() } ?: 0L

    /** All attachments of [key] (the event or task is deleted for good). */
    fun removeAll(ctx: Context, key: String) {
        list(ctx, key).forEach { it.delete() }
        version++
    }
}
