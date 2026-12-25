package com.multiapp.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.AlarmClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.multiapp.data.scan.Ocr

/**
 * Alarms from other clock apps (2026-12-22): out of screenshots and pictures, or read off the other app's own screen by
 * AlarmReadService. Everything stays on the phone. What was found waits in [found] until it was checked in Uhr.
 */
object AlarmImport {
    /** What the list „Wecker gefunden“ shows; null = no list. */
    var found by mutableStateOf<List<AlarmText.Found>?>(null)
    /** They come from a clock app (then the old alarms should be switched off there), not from a plan. */
    var fromClock by mutableStateOf(false)
    var pictures by mutableStateOf(0)
    var busy by mutableStateOf(false)

    /** Reads all [uris] as one list. Background thread. Null = no picture could be read. */
    fun read(ctx: Context, uris: List<Uri>): List<AlarmText.Found>? {
        var ok = 0; var clock = false
        val all = ArrayList<AlarmText.Found>()
        uris.forEach { u ->
            val b = Gallery.decode(ctx, u, 3000) ?: return@forEach
            try {
                val pieces = Ocr.read(b).lines.map { AlarmText.Piece(it.text, it.box.left, it.box.top, it.box.right, it.box.bottom) }
                ok++
                if (AlarmText.isClock(pieces)) { clock = true; all += AlarmText.clock(pieces, toggles(b, pieces)) }
                else all += AlarmText.plan(AlarmText.rows(pieces))
            } finally { b.recycle() }
        }
        if (ok == 0) return null
        fromClock = clock; pictures = ok
        return if (uris.size == 1 && !clock) all else AlarmText.merge(all)
    }

    private fun toggles(b: Bitmap, pieces: List<AlarmText.Piece>): List<AlarmText.Toggle> {
        val (times, step) = AlarmText.timeRows(pieces)
        val x = b.width * 7 / 10
        return times.map { t ->
            val reach = minOf(t.h * 13 / 10, step / 2)
            val y0 = (t.cy - reach).coerceIn(0, b.height - 1); val y1 = (t.cy + reach).coerceIn(y0 + 1, b.height)
            val w = b.width - x; val h = y1 - y0
            val px = IntArray(w * h)
            b.getPixels(px, 0, w, x, y0, w, h)
            AlarmText.Toggle(t.cy, AlarmText.switchOn(w, h, b.width) { i, j -> px[j * w + i] })
        }
    }

    /** Shows [list] for checking; alarms that Multi-App has already are not ticked. */
    fun show(list: List<AlarmText.Found>) {
        found = list.map { f ->
            if (Clock.alarms.any { it.hour == f.hour && it.minute == f.minute && it.days == f.days && it.date == f.date && it.repeat == AlarmRepeat.WEEKDAYS })
                f.copy(pick = false, doubt = "Gibt es hier schon") else f
        }
    }

    // ------------------------------------------------------------------------------------------------ other clock apps

    class ClockApp(val pkg: String, val name: String)

    /** Clock apps on this phone, without Multi-App. */
    fun apps(ctx: Context): List<ClockApp> {
        val pm = ctx.packageManager
        return pm.queryIntentActivities(Intent(AlarmClock.ACTION_SHOW_ALARMS), 0).map { it.activityInfo }
            .filter { it.packageName != ctx.packageName }.distinctBy { it.packageName }
            .map { ClockApp(it.packageName, it.applicationInfo.loadLabel(pm).toString()) }.sortedBy { it.name.lowercase() }
    }

    /** The alarm list of the clock app [pkg], or the app itself. */
    fun open(ctx: Context, pkg: String): Boolean {
        fun go(i: Intent?) = i != null && runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        return go(Intent(AlarmClock.ACTION_SHOW_ALARMS).setPackage(pkg)) || go(ctx.packageManager.getLaunchIntentForPackage(pkg))
    }

    // ------------------------------------------------------------------------------------------------ reading the other app's screen

    private const val PREFS = "alarm_read"
    /** The request counts for a few minutes only: the reader never does anything without a fresh one. */
    private const val VALID_MS = 10 * 60_000L

    /** the clock app that was read last */
    var lastPkg: String? = null; private set

    fun request(ctx: Context, pkg: String) {
        lastPkg = pkg
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("pkg", pkg).putLong("until", System.currentTimeMillis() + VALID_MS).commit()
        setReader(ctx, true)
    }

    /** The clock app to read now, or null when nothing was asked for. */
    fun requested(ctx: Context): String? = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let { p ->
        p.getString("pkg", null)?.takeIf { System.currentTimeMillis() < p.getLong("until", 0) }
    }

    /** Done or cancelled: the reader leaves Android's list of accessibility services again. */
    fun endRequest(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        setReader(ctx, false)
    }

    private fun setReader(ctx: Context, on: Boolean) {
        ctx.packageManager.setComponentEnabledSetting(android.content.ComponentName(ctx, com.multiapp.AlarmReadService::class.java),
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }
}
