package com.multiapp.data

import android.content.Context
import org.json.JSONArray
import java.io.File

/**
 * Tabs in Dateien (features 19A): each tab remembers its folder, also after a restart. Kept in a small preferences
 * file of this phone (the folders only exist here, so they are not part of a Sicherung).
 */
object FileTabs {
    private const val PREFS = "files_tabs"
    const val MAX = 6

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Tabs shown above the folder path (on unless switched off in Einstellungen › Dateien). */
    fun isOn(ctx: Context) = p(ctx).getBoolean("on", true)
    fun setOn(ctx: Context, on: Boolean) { p(ctx).edit().putBoolean("on", on).apply() }

    fun list(ctx: Context): List<File> = runCatching {
        val a = JSONArray(p(ctx).getString("tabs", "[]"))
        (0 until a.length()).map { File(a.getString(it)) }.filter { it.isDirectory }
    }.getOrDefault(emptyList()).take(MAX)

    fun index(ctx: Context): Int = p(ctx).getInt("at", 0)

    fun save(ctx: Context, tabs: List<File>, at: Int) {
        p(ctx).edit().putString("tabs", JSONArray(tabs.map { it.absolutePath }).toString()).putInt("at", at).apply()
    }

    /** Short name of a tab: the folder, with its parent when that helps („Download/Comics“). */
    fun label(f: File, root: File = FileOps.root): String = when {
        f == root -> "Interner Speicher"
        f.parentFile == null || f.parentFile == root -> f.name
        else -> (f.parentFile?.name ?: "") + "/" + f.name
    }
}
