package com.multiapp.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.multiapp.MainActivity
import java.time.DayOfWeek
import java.time.LocalDate

/** How a task repeats (like Microsoft To Do). */
enum class Repeat(val key: String, val label: String) {
    DAILY("daily", "Täglich"), WEEKDAYS("weekdays", "Werktags"), WEEKLY("weekly", "Wöchentlich"),
    MONTHLY("monthly", "Monatlich"), YEARLY("yearly", "Jährlich");

    fun next(d: LocalDate): LocalDate = when (this) {
        DAILY -> d.plusDays(1)
        WEEKDAYS -> { var n = d.plusDays(1); while (n.dayOfWeek == DayOfWeek.SATURDAY || n.dayOfWeek == DayOfWeek.SUNDAY) n = n.plusDays(1); n }
        WEEKLY -> d.plusWeeks(1)
        MONTHLY -> d.plusMonths(1)
        YEARLY -> d.plusYears(1)
    }

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } }
}

object Reminders {
    private const val CHANNEL = "reminders"

    private fun pi(ctx: Context, kind: String, id: Long, title: String): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).putExtra("id", id).putExtra("title", title).putExtra("kind", kind)
            .setAction("$kind:$id")
        val code = ((id % Int.MAX_VALUE).toInt()) xor (when (kind) { "note" -> 0x40000000; "event" -> 0x20000000; else -> 0 })
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun set(ctx: Context, at: Long?, p: PendingIntent, active: Boolean) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(p)
        if (at == null || !active || at < System.currentTimeMillis()) return
        // On the minute when Android allows exact alarms (always for this app on Android 13+), else close to it.
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p)
    }

    /** Snooze: shows the same reminder again in [minutes]. */
    fun snooze(ctx: Context, kind: String, id: Long, title: String, minutes: Int = 10) =
        set(ctx, System.currentTimeMillis() + minutes * 60_000L, pi(ctx, kind, id, title), true)

    private fun action(ctx: Context, what: String, kind: String, id: Long, title: String): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).setAction("$what:$kind:$id")
            .putExtra("id", id).putExtra("title", title).putExtra("kind", kind).putExtra("do", what)
        return PendingIntent.getBroadcast(ctx, ("$what$kind$id").hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun notifId(id: Long) = (id % Int.MAX_VALUE).toInt()

    fun schedule(ctx: Context, t: Task) = set(ctx, t.reminder, pi(ctx, "task", t.id, t.title), !t.done)
    fun cancel(ctx: Context, t: Task) { ctx.getSystemService(AlarmManager::class.java)?.cancel(pi(ctx, "task", t.id, t.title)) }

    fun schedule(ctx: Context, n: Note) = set(ctx, n.reminder, pi(ctx, "note", n.id, n.displayTitle), true)
    fun cancel(ctx: Context, n: Note) { ctx.getSystemService(AlarmManager::class.java)?.cancel(pi(ctx, "note", n.id, n.displayTitle)) }

    fun scheduleEvent(ctx: Context, e: LocalEvent, at: Long?) = set(ctx, at, pi(ctx, "event", e.id, e.title), true)
    fun cancelEvent(ctx: Context, e: LocalEvent) { ctx.getSystemService(AlarmManager::class.java)?.cancel(pi(ctx, "event", e.id, e.title)) }

    fun rescheduleAll(ctx: Context) {
        LocalCal.rescheduleAll(ctx)
        Store.tasks.filter { it.reminder != null && !it.done }.forEach { schedule(ctx, it) }
        Store.notes.filter { it.reminder != null }.forEach { schedule(ctx, it) }
    }

    fun show(ctx: Context, kind: String, id: Long, title: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Erinnerungen", NotificationManager.IMPORTANCE_HIGH))
        val note = kind == "note"
        val event = kind == "event"
        val open = PendingIntent.getActivity(ctx, (id % 100000).toInt(),
            Intent(ctx, MainActivity::class.java).putExtra("open", if (event) "KALENDER" else if (note) "NOTIZEN" else "AUFGABEN").putExtra("action", "open:$id")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(com.multiapp.R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(when {
                event -> LocalCal.find(id)?.let { e -> if (e.allDay) "Termin" else "Termin um " + java.time.Instant.ofEpochMilli(
                    LocalCal.occurrences(e, System.currentTimeMillis() - 3_600_000L, System.currentTimeMillis() + 8 * 86_400_000L).firstOrNull() ?: e.begin)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalTime().toString().take(5) + (if (e.location.isNotBlank()) " · ${e.location}" else "") } ?: "Termin"
                note -> "Erinnerung an deine Notiz"
                else -> "Erinnerung aus deinen Aufgaben"
            })
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .apply { if (!note && !event) addAction(0, "Erledigt", action(ctx, "done", kind, id, title)) }
            .addAction(0, "10 Min. später", action(ctx, "snooze", kind, id, title))
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(notifId(id), n) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val kind = intent.getStringExtra("kind") ?: "task"
        val id = intent.getLongExtra("id", 0)
        val title = intent.getStringExtra("title") ?: ""
        when (intent.getStringExtra("do")) {
            "done" -> {
                NotificationManagerCompat.from(ctx).cancel(Reminders.notifId(id))
                Store.load(ctx)
                Store.tasks.firstOrNull { it.id == id }?.let { t ->
                    Store.upsertTask(t.copy(done = true, doneAt = System.currentTimeMillis()))
                    Reminders.cancel(ctx, t)
                }
                return
            }
            "snooze" -> {
                NotificationManagerCompat.from(ctx).cancel(Reminders.notifId(id))
                Reminders.snooze(ctx, kind, id, title)
                return
            }
        }
        Reminders.show(ctx, kind, id, intent.getStringExtra("title") ?: if (kind == "note") "Notiz" else "Aufgabe")
        if (kind == "event") {
            Store.load(ctx)
            LocalCal.find(id)?.let { e -> LocalCal.scheduleNext(ctx, e) }
        }
        if (kind == "note") {
            // A note reminder fires once: clear it so the bell disappears.
            Store.load(ctx)
            Store.notes.firstOrNull { it.id == id }?.let { n -> Store.setNoteReminder(n, null) }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        Store.load(ctx)
        Reminders.rescheduleAll(ctx)
    }
}
