package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reminders put off with a snooze button (second check 9): kept, so they survive opening the app, editing the task,
 * a restart and an update. They have their own alarm next to the item's normal one. The Heute card shows them.
 */
object Snoozes {
    data class Item(val kind: String, val id: Long, val at: Long, val title: String) { val key get() = "$kind:$id" }

    var all by mutableStateOf<List<Item>>(emptyList())
        private set
    private var loaded = false

    private fun sp(ctx: Context) = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    @Synchronized
    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        all = parse(sp(ctx).getString("snoozes", null))
    }

    private fun save(ctx: Context) { sp(ctx).edit().putString("snoozes", text(all)).apply() }

    fun text(l: List<Item>): String = JSONArray(l.map { JSONObject().put("k", it.kind).put("i", it.id).put("a", it.at).put("t", it.title) }).toString()
    fun parse(s: String?): List<Item> = runCatching {
        val a = JSONArray(s ?: "[]")
        (0 until a.length()).map { a.getJSONObject(it) }.map { Item(it.getString("k"), it.getLong("i"), it.getLong("a"), it.optString("t")) }
    }.getOrDefault(emptyList())

    fun put(ctx: Context, i: Item) { load(ctx); all = (all.filter { it.key != i.key } + i).sortedBy { it.at }; save(ctx) }

    /** Takes it out; true when there was one. */
    fun remove(ctx: Context, kind: String, id: Long): Boolean {
        load(ctx)
        if (all.none { it.kind == kind && it.id == id }) return false
        all = all.filter { it.kind != kind || it.id != id }
        save(ctx)
        return true
    }
}
