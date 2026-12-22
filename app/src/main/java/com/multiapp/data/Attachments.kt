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
 *
 * Phone-calendar events get other numbers on a new phone (p17 6A). So for each event with attachments its fixed
 * identity (UID / sync id, start, title) is kept in [MAP] (goes along in the Sicherung), and after a restore the files
 * are moved to the event's new number. Files whose event can't be found yet are parked ("evp<old id>", shown nowhere)
 * and only removed when it still isn't found [GRACE_DAYS] days after the restore.
 */
object Attachments {
    const val PREFIX = "att_"
    /** event number → fixed identity of the phone-calendar event (in files/images, so it travels with the photos) */
    private const val MAP = "att_map.json"
    /** after a restore, attachments of events that aren't found yet are kept this long (the calendar may still sync) */
    const val GRACE_DAYS = 30
    private const val PARKED = "evp"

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
    }.getOrNull().also { if (it != null) { version++; if (key.startsWith("ev")) key.removePrefix("ev").toLongOrNull()?.let { id -> remember(ctx, id) } } }

    /** Moves the attachments of [from] to [to] (an event that got a new id, e.g. moved to another calendar). */
    fun rekey(ctx: Context, from: String, to: String) {
        if (from == to) return
        list(ctx, from).forEach { f -> f.renameTo(File(f.parentFile, f.name.replaceFirst("$PREFIX${from}_", "$PREFIX${to}_"))) }
        version++
        if (to.startsWith("ev")) to.removePrefix("ev").toLongOrNull()?.let { id -> runCatching { remember(ctx, id) } }
    }

    /** Copies the attachments of [from] to [to] (Duplizieren). */
    fun copy(ctx: Context, from: String, to: String) {
        list(ctx, from).forEach { f -> runCatching { f.copyTo(File(f.parentFile, f.name.replaceFirst("$PREFIX${from}_", "$PREFIX${to}_")), overwrite = true) } }
        version++
        if (to.startsWith("ev")) to.removePrefix("ev").toLongOrNull()?.let { id -> runCatching { remember(ctx, id) } }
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
            (Store.tasks.map { it.id } + Store.taskTrash.map { it.first.id }).toSet() to (Store.localEvents.map { it.id } + Store.itemTrash.map { it.src }).toSet()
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
        // first bring files of events that got a new number home again (p17 6A)
        if (canCal) runCatching { remap(ctx) }
        val inGrace = System.currentTimeMillis() - restoredAt(ctx) < GRACE_DAYS * 86_400_000L
        val limit = System.currentTimeMillis() - 86_400_000L
        var n = 0
        val now = dir(ctx).listFiles()?.filter { it.isFile && it.name.startsWith(PREFIX) && it.name != MAP }.orEmpty()
        for (f in now) {
            if (f.lastModified() > limit) continue
            val key = f.name.removePrefix(PREFIX).substringBefore('_')
            val gone = when {
                // parked files: only when their event wasn't found within the time after a restore
                key.startsWith(PARKED) -> canCal && !inGrace
                key.startsWith("ev") -> key.removePrefix("ev").toLongOrNull()?.let { id -> id !in localIds && canCal && id !in sysIds && !inGrace } ?: false
                key.startsWith("t") -> key.removePrefix("t").toLongOrNull()?.let { id -> id !in taskIds } ?: false
                else -> false
            }
            if (gone && f.delete()) n++
        }
        if (n > 0) version++
    }

    // ---------- fixed identity of phone-calendar events (p17 6A) ----------

    /** UID (or sync id), start and title of a phone-calendar event. */
    private data class Ident(val uid: String, val start: Long, val title: String) {
        fun json() = org.json.JSONObject().put("u", uid).put("s", start).put("n", title)
        fun same(o: Ident) = if (uid.isNotEmpty() || o.uid.isNotEmpty()) uid == o.uid && start == o.start else start == o.start && title == o.title
    }

    private fun mapFile(ctx: Context) = File(dir(ctx), MAP)

    @Synchronized
    private fun readMap(ctx: Context): MutableMap<Long, Ident> {
        val o = SideFiles.readObject(mapFile(ctx), "Anhänge", ctx) ?: return HashMap()
        val m = HashMap<Long, Ident>()
        o.keys().forEach { k -> val x = o.optJSONObject(k) ?: return@forEach; k.toLongOrNull()?.let { m[it] = Ident(x.optString("u"), x.optLong("s"), x.optString("n")) } }
        return m
    }

    @Synchronized
    private fun writeMap(ctx: Context, m: Map<Long, Ident>) {
        val o = org.json.JSONObject()
        m.forEach { (k, v) -> o.put(k.toString(), v.json()) }
        SideFiles.write(mapFile(ctx), o.toString())
    }

    private val EV_COLS = arrayOf(
        android.provider.CalendarContract.Events._ID, android.provider.CalendarContract.Events.UID_2445,
        android.provider.CalendarContract.Events._SYNC_ID, android.provider.CalendarContract.Events.DTSTART,
        android.provider.CalendarContract.Events.TITLE,
    )

    private fun identOf(c: android.database.Cursor) = Ident(c.getString(1)?.takeIf { it.isNotBlank() } ?: c.getString(2).orEmpty(), c.getLong(3), c.getString(4).orEmpty())

    /** Keeps the identity of phone-calendar event [id] (does nothing for Multi-App-calendar events or without access). */
    fun remember(ctx: Context, id: Long) {
        if (!CalendarRepo.canRead(ctx)) return
        val ident = runCatching {
            ctx.contentResolver.query(android.content.ContentUris.withAppendedId(android.provider.CalendarContract.Events.CONTENT_URI, id),
                EV_COLS, null, null, null)?.use { c -> if (c.moveToFirst()) identOf(c) else null }
        }.getOrNull() ?: return
        val m = readMap(ctx)
        if (m[id] == ident) return
        m[id] = ident
        writeMap(ctx, m)
    }

    /** Marks a restore: from now on, attachments whose event isn't found yet are kept for [GRACE_DAYS] days. */
    fun markRestored(ctx: Context) {
        ctx.getSharedPreferences("att", Context.MODE_PRIVATE).edit().putLong("restoredAt", System.currentTimeMillis()).apply()
    }

    private fun restoredAt(ctx: Context) = ctx.getSharedPreferences("att", Context.MODE_PRIVATE).getLong("restoredAt", 0L)

    /**
     * Matches attachments of phone-calendar events to the events as they are numbered on this phone: files of a number
     * that now belongs to another event (or to none) move to the event with the same identity, or are parked until it
     * appears. Not on the main thread; needs calendar access.
     */
    fun remap(ctx: Context) {
        if (!CalendarRepo.canRead(ctx)) return
        val files = dir(ctx).listFiles()?.filter { it.isFile && it.name.startsWith(PREFIX) && it.name != MAP }.orEmpty()
        val keys = files.map { it.name.removePrefix(PREFIX).substringBefore('_') }.filter { it.startsWith("ev") }.toSet()
        if (keys.isEmpty()) return
        val localIds = java.util.concurrent.FutureTask(java.util.concurrent.Callable { Store.localEvents.map { it.id }.toSet() })
            .also { android.os.Handler(android.os.Looper.getMainLooper()).post(it) }.get(10, java.util.concurrent.TimeUnit.SECONDS)
        val rows = HashMap<Long, Ident>()
        ctx.contentResolver.query(android.provider.CalendarContract.Events.CONTENT_URI, EV_COLS,
            "${android.provider.CalendarContract.Events.DELETED} = 0", null, null)?.use { c -> while (c.moveToNext()) rows[c.getLong(0)] = identOf(c) }
            ?: return
        val m = readMap(ctx)
        fun find(want: Ident): Long? {
            val hits = rows.filter { it.value.same(want) }.keys
            return hits.singleOrNull()
        }
        var changed = false
        for (key in keys) {
            val parked = key.startsWith(PARKED)
            val oldId = (if (parked) key.removePrefix(PARKED) else key.removePrefix("ev")).toLongOrNull() ?: continue
            if (!parked && oldId in localIds) continue
            val want = m[oldId]
            val row = if (parked) null else rows[oldId]
            when {
                // the number still belongs to the same event (or there is nothing known to compare): keep, and learn it
                row != null && (want == null || want.same(row)) -> { if (want != row) { m[oldId] = row; changed = true } }
                want == null -> {}
                else -> {
                    val newId = find(want)
                    val target = if (newId != null) eventKey(newId) else "$PARKED$oldId"
                    if (target != key) {
                        files.filter { it.name.startsWith("$PREFIX${key}_") }
                            .forEach { f -> f.renameTo(File(f.parentFile, f.name.replaceFirst("$PREFIX${key}_", "$PREFIX${target}_"))) }
                        changed = true
                    }
                    if (newId != null) { m.remove(oldId); m[newId] = want }
                }
            }
        }
        // identities of numbers without attachments any more are dropped
        val still = dir(ctx).listFiles()?.mapNotNull { f -> f.name.removePrefix(PREFIX).substringBefore('_').let { k ->
            (if (k.startsWith(PARKED)) k.removePrefix(PARKED) else if (k.startsWith("ev")) k.removePrefix("ev") else null)?.toLongOrNull() } }?.toSet().orEmpty()
        if (m.keys.retainAll(still)) changed = true
        writeMap(ctx, m)
        if (changed) version++
    }

    /** Total size of all attachments (Einstellungen › Sicherung). */
    fun totalBytes(ctx: Context): Long = dir(ctx).listFiles()?.filter { it.isFile && it.name.startsWith(PREFIX) }?.sumOf { it.length() } ?: 0L

    /** All attachments of [key] (the event or task is deleted for good). */
    fun removeAll(ctx: Context, key: String) {
        list(ctx, key).forEach { it.delete() }
        version++
    }
}
