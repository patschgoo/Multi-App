package com.multiapp.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Files the Werkzeuge saved lately (tile „Zuletzt erstellt“): newest first, at most 100, kept in files/tool_recent.json (a [SideFiles] file). */
object ToolRecent {
    class Entry(val name: String, val uri: Uri, val path: String?, val where: String, val mime: String, val time: Long) {
        fun saved() = ToolFiles.Saved(path?.let { File(it) }, uri, where, name, mime)
    }

    private const val MAX = 100
    private fun file(ctx: Context) = File(ctx.filesDir, "tool_recent.json")

    @Synchronized
    fun load(ctx: Context): List<Entry> = runCatching {
        // read like the other side files: a damaged file is kept aside and its last good state loaded (picked 11A)
        val a = SideFiles.readArray(file(ctx), "Zuletzt erstellt", ctx) ?: return emptyList()
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            Entry(o.optString("n"), Uri.parse(o.optString("u")), o.optString("p").ifEmpty { null }, o.optString("w"), o.optString("m"), o.optLong("t"))
        }
    }.getOrDefault(emptyList())

    @Synchronized
    private fun write(ctx: Context, list: List<Entry>) {
        val a = JSONArray()
        list.take(MAX).forEach { e ->
            a.put(JSONObject().put("n", e.name).put("u", e.uri.toString()).put("p", e.path ?: "").put("w", e.where).put("m", e.mime).put("t", e.time))
        }
        // crash-safe like the other side files: temp file, flushed, renamed
        SideFiles.write(file(ctx), a.toString())
    }

    /** Called by [ToolFiles.save] for every result. */
    fun add(ctx: Context, s: ToolFiles.Saved) {
        val e = Entry(s.name, s.uri, s.file?.absolutePath, s.where, s.mime, System.currentTimeMillis())
        // read and write in one step, so two results saved at the same moment don't drop each other
        synchronized(this) { write(ctx, listOf(e) + load(ctx).filter { it.uri != s.uri }) }
    }

    fun remove(ctx: Context, e: Entry) = synchronized(this) { write(ctx, load(ctx).filter { it.uri != e.uri }) }

    fun clear(ctx: Context) { synchronized(this) { runCatching { file(ctx).delete(); SideFiles.good(file(ctx)).delete() } } }

    /** Entries whose file still exists (a plain file is checked directly, a MediaStore item by a query). */
    fun present(ctx: Context): List<Entry> {
        val all = load(ctx)
        val keep = all.filter { e ->
            if (e.path != null) File(e.path).exists()
            else runCatching { ctx.contentResolver.query(e.uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { it.moveToFirst() } == true }.getOrDefault(true)
        }
        if (keep.size != all.size) write(ctx, keep)
        return keep
    }

    /** How many were made today (for the tile). */
    fun today(ctx: Context): Int {
        val start = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        return load(ctx).count { it.time >= start }
    }
}
