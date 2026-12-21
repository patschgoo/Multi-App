package com.multiapp.data

import android.content.Context
import org.json.JSONObject

/**
 * Settings Android keeps outside data.json that travel with the Sicherung: automatic updates, birthdays in the
 * calendar, whether the Einrichtung was done, the voice settings and the Uhr (alarms, timers, world clock). The app lock (password, fingerprint) is left out on purpose.
 */
object DeviceSettings {
    fun json(ctx: Context): String = JSONObject()
        .put("update", JSONObject().put("auto", Updater.autoEnabled(ctx)).put("hours", Updater.hours(ctx)).put("wifi", Updater.wifiOnly(ctx)))
        .put("birthdays", JSONObject().put("on", Birthdays.enabled(ctx)))
        .put("setup", JSONObject().put("done", Setup.isDone(ctx)))
        .put("voice", Voice.apply { load(ctx) }.toJson())
        .put("clock", Clock.apply { load(ctx) }.toJson())
        // notes pinned in the status bar (re-check 20A)
        .put("notePins", org.json.JSONArray(NotePin.ids(ctx).toList()))
        .toString()

    /** Applies the settings of a Sicherung (main thread). Missing parts stay as they are. */
    fun apply(ctx: Context, text: String) {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return
        runCatching {
            o.optJSONObject("update")?.let { u -> Updater.setAuto(ctx, u.optBoolean("auto", false), u.optInt("hours", 12), u.optBoolean("wifi", true)) }
        }
        runCatching { o.optJSONObject("birthdays")?.let { Birthdays.setEnabled(ctx, it.optBoolean("on", true)) } }
        runCatching { o.optJSONObject("setup")?.let { if (it.optBoolean("done")) Setup.markDone(ctx) } }
        runCatching { o.optJSONArray("notePins")?.let { a -> NotePin.restore(ctx, (0 until a.length()).map { a.optLong(it) }.filter { it != 0L }.toSet()) } }
        runCatching { o.optJSONObject("voice")?.let { Voice.fromJson(it); Voice.save(ctx) } }
        // Wecker, Timer, Weltuhr and Schlafenszeit; the old alarms are taken off Android first (Backup.apply sets all again)
        runCatching {
            o.optJSONObject("clock")?.let { c ->
                Clock.load(ctx); Clock.alarms.forEach { ClockAlarms.cancel(ctx, it) }
                Clock.fromJson(c); Clock.save(ctx)
            }
        }
    }
}
