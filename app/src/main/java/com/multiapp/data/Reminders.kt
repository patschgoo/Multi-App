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

/**
 * A repeat rule. Stored in [Task.repeat] either as a [Repeat] key (old tasks) or as
 * "c|interval|unit(d,w,m,y)|weekdays(1-7, comma)|end(-, d<epochDay>, n<count>)|fromDone(0/1)".
 */
data class RepeatRule(
    val every: Int = 1,
    val unit: Char = 'd',
    val days: Set<Int> = emptySet(),
    /** last date (epochDay) on which it may still repeat */
    val until: Long? = null,
    /** how many more times it repeats (including the next one) */
    val count: Int? = null,
    /** count from the day it was ticked off instead of the due date */
    val fromDone: Boolean = false,
) {
    fun key(): String = "c|$every|$unit|${days.sorted().joinToString(",")}|" +
        (until?.let { "d$it" } ?: count?.let { "n$it" } ?: "-") + "|" + (if (fromDone) 1 else 0)

    fun next(base: LocalDate): LocalDate = when (unit) {
        'w' -> if (days.isEmpty()) base.plusWeeks(every.toLong()) else {
            val startWeek = base.minusDays((base.dayOfWeek.value - 1).toLong())
            var d = base.plusDays(1)
            while (true) {
                val wk = java.time.temporal.ChronoUnit.WEEKS.between(startWeek, d.minusDays((d.dayOfWeek.value - 1).toLong()))
                if (d.dayOfWeek.value in days && wk % every == 0L) break
                d = d.plusDays(1)
            }
            d
        }
        'm' -> base.plusMonths(every.toLong())
        'y' -> base.plusYears(every.toLong())
        else -> base.plusDays(every.toLong())
    }

    /** Next due date and the rule the next task gets, or null when the series has ended. */
    fun after(due: LocalDate, today: LocalDate): Pair<LocalDate, String>? {
        val n = next(if (fromDone) today else due)
        if (until != null && n.toEpochDay() > until) return null
        if (count != null) { if (count <= 1) return null; return n to copy(count = count - 1).key() }
        return n to key()
    }

    val label: String get() {
        val u = when (unit) { 'w' -> if (every == 1) "Woche" else "Wochen"; 'm' -> if (every == 1) "Monat" else "Monate"; 'y' -> if (every == 1) "Jahr" else "Jahre"; else -> if (every == 1) "Tag" else "Tage" }
        val head = if (every == 1) when (unit) { 'w' -> "Jede Woche"; 'm' -> "Jeden Monat"; 'y' -> "Jedes Jahr"; else -> "Jeden Tag" } else "Alle $every $u"
        val wd = if (unit == 'w' && days.isNotEmpty()) " am " + days.sorted().joinToString(", ") { DOW[it - 1] } else ""
        val end = until?.let { ", bis " + LocalDate.ofEpochDay(it).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")) }
            ?: count?.let { ", noch $it-mal" } ?: ""
        return head + wd + end + if (fromDone) " ab Erledigung" else ""
    }

    companion object {
        val DOW = listOf("Mo.", "Di.", "Mi.", "Do.", "Fr.", "Sa.", "So.")
        fun of(key: String?): RepeatRule? {
            if (key == null) return null
            if (!key.startsWith("c|")) return when (Repeat.of(key)) {
                Repeat.DAILY -> RepeatRule(1, 'd')
                Repeat.WEEKDAYS -> RepeatRule(1, 'w', setOf(1, 2, 3, 4, 5))
                Repeat.WEEKLY -> RepeatRule(1, 'w')
                Repeat.MONTHLY -> RepeatRule(1, 'm')
                Repeat.YEARLY -> RepeatRule(1, 'y')
                null -> null
            }
            val p = key.split("|")
            if (p.size < 6) return null
            val end = p[4]
            return RepeatRule(
                every = p[1].toIntOrNull()?.coerceAtLeast(1) ?: 1, unit = p[2].firstOrNull() ?: 'd',
                days = p[3].split(",").mapNotNull { it.toIntOrNull() }.toSet(),
                until = if (end.startsWith("d")) end.drop(1).toLongOrNull() else null,
                count = if (end.startsWith("n")) end.drop(1).toIntOrNull() else null,
                fromDone = p[5] == "1",
            )
        }
        /** Text for any stored repeat value (old key or custom rule). */
        fun labelOf(key: String?): String? = Repeat.of(key)?.label ?: of(key)?.label
    }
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

    // ---------- morning "Plane deinen Tag" ----------
    private const val PLAN_CHANNEL = "plan"
    private const val PLAN_ID = 0x5150

    private fun planPi(ctx: Context) = PendingIntent.getBroadcast(ctx, PLAN_ID, Intent(ctx, PlanReceiver::class.java).setAction("plan"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedulePlan(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val p = planPi(ctx)
        am.cancel(p)
        val pr = Store.prefs
        if (!pr.planNotif) return
        val now = java.time.LocalDateTime.now()
        var at = LocalDate.now().atTime(pr.planTime / 60, pr.planTime % 60)
        if (!at.isAfter(now)) at = at.plusDays(1)
        val ms = at.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, p)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, p)
    }

    /** Tasks suggested for today: (from yesterday, overdue, due soon). */
    fun suggestions(): Triple<List<Task>, List<Task>, List<Task>> {
        val today = LocalDate.now().toEpochDay()
        val open = Store.tasks.filter { !it.done && !it.inMyDay }
        val yesterday = open.filter { it.myDay != null && it.myDay < today && (it.due == null || it.due >= today) }
        val overdue = open.filter { it.due != null && it.due < today }
        val soon = open.filter { it.due != null && it.due in today + 1..today + 7 && it !in yesterday }
        return Triple(yesterday, overdue, soon)
    }

    /** Adds yesterday's and overdue tasks to today's "Mein Tag". */
    fun takeOver(): Int {
        val (y, o, _) = suggestions()
        val today = LocalDate.now().toEpochDay()
        (y + o).distinctBy { it.id }.forEach { Store.upsertTask(it.copy(myDay = today)) }
        return (y + o).distinctBy { it.id }.size
    }

    fun showPlan(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(PLAN_CHANNEL, "Tag planen", NotificationManager.IMPORTANCE_DEFAULT))
        val (y, o, _) = suggestions()
        val today = LocalDate.now().toEpochDay()
        val dueToday = Store.tasks.count { !it.done && it.due == today }
        val parts = buildList {
            if (y.isNotEmpty()) add("${y.size} von gestern offen")
            if (o.isNotEmpty()) add("${o.size} überfällig")
            if (dueToday > 0) add("$dueToday heute fällig")
        }
        val open = PendingIntent.getActivity(ctx, PLAN_ID,
            OwnIntents.sign(ctx, Intent(ctx, MainActivity::class.java).putExtra("open", "AUFGABEN").putExtra("action", "plan").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val take = PendingIntent.getBroadcast(ctx, PLAN_ID + 1, Intent(ctx, PlanReceiver::class.java).setAction("take"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, PLAN_CHANNEL)
            .setSmallIcon(com.multiapp.R.drawable.ic_stat_reminder)
            .setContentTitle("Plane deinen Tag")
            .setContentText(parts.joinToString(" · ").ifBlank { "Was möchtest du heute erledigen?" })
            .setContentIntent(open).setAutoCancel(true)
            .addAction(0, "Mein Tag öffnen", open)
            .apply { if (y.isNotEmpty() || o.isNotEmpty()) addAction(0, "Alle übernehmen", take) }
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(PLAN_ID, n) }
    }

    fun rescheduleAll(ctx: Context) {
        LocalCal.rescheduleAll(ctx)
        schedulePlan(ctx)
        Store.tasks.filter { it.reminder != null && !it.done }.forEach { schedule(ctx, it) }
        Store.notes.filter { it.reminder != null }.forEach { schedule(ctx, it) }
    }

    fun show(ctx: Context, kind: String, id: Long, title: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Erinnerungen", NotificationManager.IMPORTANCE_HIGH))
        val note = kind == "note"
        val event = kind == "event"
        val open = PendingIntent.getActivity(ctx, (id % 100000).toInt(),
            OwnIntents.sign(ctx, Intent(ctx, MainActivity::class.java).putExtra("open", if (event) "KALENDER" else if (note) "NOTIZEN" else "AUFGABEN").putExtra("action", "open:$id")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // Sperre: no title or details while the lock covers them (Ganze App: all, Nur Notizen: notes)
        val hide = if (note) AppLock.hidesNotes(ctx) else AppLock.hidesAll(ctx)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(com.multiapp.R.drawable.ic_stat_reminder)
            .setContentTitle(if (hide) "Gesperrt" else title)
            .setContentText(if (hide) (if (event) "Termin" else if (note) "Erinnerung an eine Notiz" else "Erinnerung aus deinen Aufgaben") else when {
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

class PlanReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.load(ctx)
        if (intent.action == "take") {
            Reminders.takeOver()
            NotificationManagerCompat.from(ctx).cancel(0x5150)
            return
        }
        Reminders.showPlan(ctx)
        Reminders.schedulePlan(ctx)
    }
}
