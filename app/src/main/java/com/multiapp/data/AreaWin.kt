package com.multiapp.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.multiapp.AreaActivity
import com.multiapp.MainActivity
import com.multiapp.ui.Mod

/**
 * Every area can run in its own window, like an app of its own (picked 2026-12-22: 1B, 2A+B+C, 3A, 4A): widgets,
 * reminders, quick tiles and the shortcuts on the app icon open it there. It has its own card with name and symbol in
 * „Letzte Apps“, Back on its first page leaves, and Multi-App itself stays where it was.
 */
object AreaWin {
    private const val ACTION = "com.multiapp.AREA"
    /** „open“ of an intent for the start page of Multi-App; with „search:words“ as action it searches at once. */
    const val START = "START"

    /** One window per area: Android finds the one that is already there by this address. */
    fun uri(m: Mod): Uri = Uri.parse("multiapp://area/${m.name}")

    fun modOf(i: Intent?): Mod? = byName(i?.data?.takeIf { it.scheme == "multiapp" && it.host == "area" }?.lastPathSegment)

    fun byName(name: String?): Mod? = Mod.entries.firstOrNull { it.name == name }

    /**
     * Opens the area [open] in its own window; what is no area (QR scanner, „Sprechen“) opens in Multi-App. [id] keeps
     * two PendingIntents apart, because the address is the same for all that lead to one area. [sign] false only before
     * the first unlock, when the app's key can't be read.
     */
    fun intent(ctx: Context, open: String, action: String? = null, id: String? = null, sign: Boolean = true): Intent {
        val m = byName(open)
        val i = if (m != null) Intent(ctx, AreaActivity::class.java).setAction(ACTION).setData(uri(m))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
        else Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        i.putExtra("open", open)
        if (action != null) i.putExtra("action", action)
        if (id != null) i.identifier = id
        return if (sign) OwnIntents.sign(ctx, i) else i
    }

    /** The start page of Multi-App, coming from an area's own window. */
    fun startPage(ctx: Context, action: String? = null): Intent = OwnIntents.sign(ctx, Intent(ctx, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("open", START)
        .also { if (action != null) it.putExtra("action", action) })
}

/**
 * The open windows of the app: Multi-App itself and the areas' own ones. What the app shows over every screen (scanner,
 * choosers, questions, help …) is kept once for the whole app, so each of them belongs to the window it was opened in.
 */
object Windows {
    /** The window in front (in split screen the one touched last). */
    var active by mutableStateOf<Any?>(null)
    private val alive = mutableSetOf<Any>()
    private var started = 0
    private val owners = HashMap<String, Pair<Any, Any>>()

    /** True when it is the only one. */
    fun created(w: Any): Boolean { alive += w; return alive.size == 1 }

    fun destroyed(w: Any) {
        alive -= w
        owners.values.removeAll { it.second === w }
        if (active === w) active = alive.lastOrNull()
    }

    /** True when the app comes to the front with this window, false when another one was already showing. */
    fun started(): Boolean = ++started == 1

    /** True when no window is showing any more. */
    fun stopped(): Boolean { started = (started - 1).coerceAtLeast(0); return started == 0 }

    /** Whether [w] shows [item] of the kind [key]: something new belongs to the window in front, and stays there. */
    fun shows(key: String, item: Any?, w: Any): Boolean {
        val front = active
        val o = owners[key]
        if (item == null) { if (o?.second === w) owners.remove(key); return true }
        if (o != null && o.first === item) return o.second === w
        if (front != null && front !== w) return false
        owners[key] = item to w
        return true
    }
}
