package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * Files opened in the app, any type, with the time they were opened: the "Zuletzt geöffnet" row on top of the Dateien
 * categories (Bilder, Videos, Archive, Installierbar …). Kept on the phone only (filesDir/opened.json), at most 200 entries.
 * Documents are also recorded in [Docs] (their overview has its own row).
 */
object Opened {
    private const val MAX = 200
    private val io = Executors.newSingleThreadExecutor()
    private var file: File? = null

    /** path → when it was opened (ms) */
    var all by mutableStateOf<Map<String, Long>>(emptyMap())
        private set

    @Synchronized
    fun load(ctx: Context) {
        if (file != null) return
        val f = File(ctx.filesDir, "opened.json")
        file = f
        all = SideFiles.readObject(f, "Zuletzt geöffnet", ctx)?.let { o -> o.keys().asSequence().associateWith { o.optLong(it) } } ?: emptyMap()
    }

    /** Records that [f] was opened now (documents also go to the Dokumente overview). */
    fun add(ctx: Context, f: File) {
        load(ctx)
        if (!f.isFile) return
        all = trim(all + (f.absolutePath to System.currentTimeMillis()))
        if (Docs.isDoc(f)) Docs.opened(ctx, f)
        save()
    }

    fun moved(ctx: Context, m: PathMap) { load(ctx); val n = m.keys(all); if (n != all) { all = n; save() } }

    /** The most recently opened of [files], newest first. */
    fun recentOf(files: List<File>, limit: Int = 12): List<File> {
        val m = all
        if (m.isEmpty()) return emptyList()
        return files.filter { it.absolutePath in m }.sortedByDescending { m[it.absolutePath] ?: 0L }.take(limit)
    }

    fun time(f: File): Long = all[f.absolutePath] ?: 0L

    internal fun trim(m: Map<String, Long>): Map<String, Long> =
        if (m.size <= MAX) m else m.entries.sortedByDescending { it.value }.take(MAX).associate { it.key to it.value }

    private fun save() {
        val f = file ?: return
        val text = JSONObject(all).toString()
        io.execute { SideFiles.write(f, text) }
    }

    /** Reads opened.json again (after a Sicherung was merged into it). */
    @Synchronized
    fun reload(ctx: Context) { file = null; load(ctx) }
}
