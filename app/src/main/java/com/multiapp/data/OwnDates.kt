package com.multiapp.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * „Datum ändern“ for files that keep no writable date (HEIC photos, videos, GIFs): the new date is remembered here,
 * by path, and used in the Galerie only (second check 15B). Other apps go on showing the old one. Part of the backup.
 */
object OwnDates {
    const val FILE = "photo_dates.json"
    @Volatile private var map: Map<String, Long>? = null

    fun all(ctx: Context): Map<String, Long> = map ?: synchronized(this) {
        map ?: runCatching {
            val o = JSONObject(File(ctx.filesDir, FILE).readText())
            o.keys().asSequence().associateWith { o.getLong(it) }
        }.getOrDefault(emptyMap()).also { map = it }
    }

    /** null = the file has its own date again. */
    @Synchronized
    fun set(ctx: Context, dates: Map<String, Long?>) {
        val n = LinkedHashMap(all(ctx))
        dates.forEach { (p, t) -> if (p.isNotEmpty()) { if (t == null) n.remove(p) else n[p] = t } }
        write(ctx, n)
    }

    @Synchronized
    fun moved(ctx: Context, m: PathMap) { val o = all(ctx); if (o.isNotEmpty()) write(ctx, m.keys(o)) }

    fun reload(ctx: Context) { map = null; Gallery.touch() }

    private fun write(ctx: Context, n: Map<String, Long>) {
        if (n == map) return
        map = n
        runCatching { SafeFile.write(File(ctx.filesDir, FILE), JSONObject(n).toString().toByteArray()) }
    }
}
