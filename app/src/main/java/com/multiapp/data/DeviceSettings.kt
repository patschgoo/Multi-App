package com.multiapp.data

import android.content.Context
import org.json.JSONObject

/**
 * Settings Android keeps outside data.json that travel with the Sicherung: automatic updates, birthdays in the
 * calendar, whether the Einrichtung was done, the voice settings, the Uhr (alarms, timers, world clock) and the Heute card
 * extras (HomeExtras). The app lock (password, fingerprint) is left out on purpose. Widgets are not in it: Android keeps
 * them with the launcher, so they are placed again on a new phone.
 */
object DeviceSettings {
    fun json(ctx: Context): String = JSONObject()
        .put("update", JSONObject().put("auto", Updater.autoEnabled(ctx)).put("hours", Updater.hours(ctx)).put("wifi", Updater.wifiOnly(ctx))
            .put("calm", Updater.calmOnly(ctx)).put("backup", Updater.backupFirst(ctx)))
        .put("birthdays", JSONObject().put("on", Birthdays.enabled(ctx)))
        .put("setup", JSONObject().put("done", Setup.isDone(ctx)))
        .put("voice", Voice.apply { load(ctx) }.toJson())
        .put("clock", Clock.apply { load(ctx) }.toJson())
        // notes pinned in the status bar (re-check 20A)
        .put("notePins", org.json.JSONArray(NotePin.ids(ctx).toList()))
        // Heute card parts, backup reminder, failed-backup notice, tips (picked 9A)
        .put("home", HomeExtras.toJson(ctx))
        .toString()

    /** Applies the settings of a Sicherung (main thread). Missing parts stay as they are. */
    fun apply(ctx: Context, text: String) {
        val o = runCatching { JSONObject(text) }.getOrNull() ?: return
        runCatching {
            o.optJSONObject("update")?.let { u -> Updater.setAuto(ctx, u.optBoolean("auto", false), u.optInt("hours", 12), u.optBoolean("wifi", true))
                Updater.setCalm(ctx, u.optBoolean("calm", false)); Updater.setBackup(ctx, u.optBoolean("backup", true)) }
        }
        runCatching { o.optJSONObject("birthdays")?.let { Birthdays.setEnabled(ctx, it.optBoolean("on", true)) } }
        runCatching { o.optJSONObject("setup")?.let { if (it.optBoolean("done")) Setup.markDone(ctx) } }
        runCatching { o.optJSONArray("notePins")?.let { a -> NotePin.restore(ctx, (0 until a.length()).map { a.optLong(it) }.filter { it != 0L }.toSet()) } }
        runCatching { o.optJSONObject("voice")?.let { Voice.fromJson(it); Voice.save(ctx) } }
        runCatching { o.optJSONObject("home")?.let { HomeExtras.restore(ctx, it) } }
        // Wecker, Timer, Weltuhr and Schlafenszeit; the old alarms are taken off Android first (Backup.apply sets all again)
        runCatching {
            o.optJSONObject("clock")?.let { c ->
                Clock.load(ctx); Clock.alarms.forEach { ClockAlarms.cancel(ctx, it) }
                Clock.fromJson(c); Clock.save(ctx)
            }
        }
    }
}
