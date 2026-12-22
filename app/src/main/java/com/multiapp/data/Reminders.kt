package com.multiapp.data

import com.multiapp.data.NotifLook.look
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
    /** day of month the series is on (monthly/yearly), so "on the 31st" stays at the month's end after February */
    val anchor: Int? = null,
) {
    fun key(): String = "c|$every|$unit|${days.sorted().joinToString(",")}|" +
        (until?.let { "d$it" } ?: count?.let { "n$it" } ?: "-") + "|" + (if (fromDone) 1 else 0) +
        (anchor?.let { "|a$it" } ?: "")

    private fun onAnchor(d: LocalDate): LocalDate = anchor?.let { d.withDayOfMonth(minOf(it, d.lengthOfMonth())) } ?: d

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
        'm' -> onAnchor(base.plusMonths(every.toLong()))
        'y' -> onAnchor(base.plusYears(every.toLong()))
        else -> base.plusDays(every.toLong())
    }

    /** Next due date and the rule the next task gets, or null when the series has ended. */
    fun after(due: LocalDate, today: LocalDate): Pair<LocalDate, String>? {
        // monthly/yearly series remember their day of month (31st stays at the month's end)
        val r = if ((unit == 'm' || unit == 'y') && anchor == null && !fromDone) copy(anchor = due.dayOfMonth) else this
        var n = r.next(if (fromDone) today else due)
        // an overdue task ticked off late: the next one is the first date from today on, not one that is already overdue
        // dates skipped that way still count for „N-mal“, like in a calendar (an end after 5 times stays at 5 dates)
        var guard = 0; var skipped = 0
        while (n.isBefore(today) && guard++ < 5000) { n = r.next(n); skipped++ }
        if (until != null && n.toEpochDay() > until) return null
        if (count != null) { val left = count - 1 - skipped; if (left < 1) return null; return n to r.copy(count = left).key() }
        return n to r.key()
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
                anchor = p.getOrNull(6)?.takeIf { it.startsWith("a") }?.drop(1)?.toIntOrNull()?.takeIf { it in 1..31 },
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
        return PendingIntent.getBroadcast(ctx, code(kind, id), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Request code per item, tagged by kind (also used for the tap on the notification). */
    private fun code(kind: String, id: Long) = ((id % Int.MAX_VALUE).toInt()) xor (when (kind) { "note" -> 0x40000000; "event" -> 0x20000000; else -> 0 })

    private fun set(ctx: Context, at: Long?, p: PendingIntent, active: Boolean) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(p)
        if (at == null || !active || at < System.currentTimeMillis()) return
        // On the minute when Android allows exact alarms (always for this app on Android 13+), else close to it.
        // (A time that already passed comes as „Verpasst“ instead, see checkMissed.)
        WakeAt.set(am, AlarmManager.RTC_WAKEUP, at, p)
    }

    /** Snooze: shows the same reminder again in [minutes]. */
    fun snooze(ctx: Context, kind: String, id: Long, title: String, minutes: Int = 10) =
        snoozeAt(ctx, kind, id, title, System.currentTimeMillis() + minutes * 60_000L)

    /** Snooze until [at] (features 13A: the snooze buttons you choose, e.g. „Morgen 9:00“). */
    fun snoozeAt(ctx: Context, kind: String, id: Long, title: String, at: Long) {
        val t = at.coerceAtLeast(System.currentTimeMillis() + 30_000L)
        Snoozes.put(ctx, Snoozes.Item(kind, id, t, title))
        set(ctx, t, snoozePi(ctx, kind, id, title), true)
    }

    /** Its own alarm next to the item's normal one, so setting one never drops the other. */
    private fun snoozePi(ctx: Context, kind: String, id: Long, title: String): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).putExtra("id", id).putExtra("title", title).putExtra("kind", kind)
            .putExtra("again", true).setAction("again:$kind:$id")
        return PendingIntent.getBroadcast(ctx, code(kind, id) xor 0x10000000, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** The put-off reminder of this item is over: shown, done, deleted, or it got a new time. */
    fun dropSnooze(ctx: Context, kind: String, id: Long) {
        if (Snoozes.remove(ctx, kind, id)) ctx.getSystemService(AlarmManager::class.java)?.cancel(snoozePi(ctx, kind, id, ""))
    }

    /** After a restart, an update or a restore: every put-off reminder again; one whose time passed comes now. */
    private fun snoozesAgain(ctx: Context) {
        Snoozes.load(ctx)
        Snoozes.all.forEach { s ->
            val there = when (s.kind) { "event" -> LocalCal.find(s.id) != null; "note" -> Store.notes.any { it.id == s.id }; else -> Store.tasks.any { it.id == s.id && !it.done } }
            if (there) set(ctx, s.at.coerceAtLeast(System.currentTimeMillis() + 5_000L), snoozePi(ctx, s.kind, s.id, s.title), true) else dropSnooze(ctx, s.kind, s.id)
        }
    }

    private fun action(ctx: Context, what: String, kind: String, id: Long, title: String, key: String = ""): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).setAction("$what:$kind:$id:$key")
            .putExtra("id", id).putExtra("title", title).putExtra("kind", kind).putExtra("do", what).putExtra("key", key)
        return PendingIntent.getBroadcast(ctx, ("$what$kind$id$key").hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun notifId(id: Long) = (id % Int.MAX_VALUE).toInt()

    fun schedule(ctx: Context, t: Task) {
        noteZone(ctx)
        // done, or a new time was chosen: the put-off reminder is over
        if (t.done || (t.reminder ?: 0L) > System.currentTimeMillis()) dropSnooze(ctx, "task", t.id)
        set(ctx, t.reminder, pi(ctx, "task", t.id, t.title), !t.done)
    }
    fun cancel(ctx: Context, t: Task) { dropSnooze(ctx, "task", t.id); ctx.getSystemService(AlarmManager::class.java)?.cancel(pi(ctx, "task", t.id, t.title)) }

    fun schedule(ctx: Context, n: Note) {
        noteZone(ctx)
        if ((n.reminder ?: 0L) > System.currentTimeMillis()) dropSnooze(ctx, "note", n.id)
        set(ctx, n.reminder, pi(ctx, "note", n.id, n.displayTitle), true)
    }

    /** Remembers the time zone reminders were first set in (updated on every full reschedule), see [onClockChanged]. */
    private fun noteZone(ctx: Context) {
        val sp = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        if (sp.getString("zone", null) == null) sp.edit().putString("zone", java.time.ZoneId.systemDefault().id).apply()
    }
    fun cancel(ctx: Context, n: Note) { dropSnooze(ctx, "note", n.id); ctx.getSystemService(AlarmManager::class.java)?.cancel(pi(ctx, "note", n.id, n.displayTitle)) }

    fun scheduleEvent(ctx: Context, e: LocalEvent, at: Long?) = set(ctx, at, pi(ctx, "event", e.id, e.title), true)
    fun cancelEvent(ctx: Context, e: LocalEvent) { ctx.getSystemService(AlarmManager::class.java)?.cancel(pi(ctx, "event", e.id, e.title)) }

    /** Cancels the alarms of all current tasks, notes and offline events (before a restore replaces them). */
    fun cancelAll(ctx: Context) {
        Store.tasks.forEach { cancel(ctx, it) }
        Store.notes.forEach { cancel(ctx, it) }
        Store.localEvents.forEach { cancelEvent(ctx, it) }
        Store.habits.forEach { Habits.cancel(ctx, it) }
    }

    /**
     * After a time-zone change: task and note reminders keep their clock time ("09:00" stays 09:00 local),
     * then all alarms are set again. Timed calendar events keep their moment (a meeting is at the same instant).
     */
    fun onClockChanged(ctx: Context, zoneChanged: Boolean) {
        val sp = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val now = java.time.ZoneId.systemDefault()
        val old = sp.getString("zone", null)?.let { runCatching { java.time.ZoneId.of(it) }.getOrNull() }
        if (zoneChanged && old != null && old.rules != now.rules) {
            fun shift(t: Long) = java.time.Instant.ofEpochMilli(t).atZone(old).toLocalDateTime().atZone(now).toInstant().toEpochMilli()
            val cut = System.currentTimeMillis() - 86_400_000L
            var changed = false
            for (i in Store.tasks.indices) {
                val t = Store.tasks[i]
                if (t.reminder != null && !t.done && t.reminder > cut) { Store.tasks[i] = t.copy(reminder = shift(t.reminder)); changed = true }
            }
            for (i in Store.notes.indices) {
                val n = Store.notes[i]
                if (n.reminder != null && n.reminder > cut) { Store.notes[i] = n.copy(reminder = shift(n.reminder)); changed = true }
            }
            if (changed) Store.save()
        }
        rescheduleAll(ctx)
    }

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
        WakeAt.set(am, AlarmManager.RTC_WAKEUP, ms, p)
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
            .look(com.multiapp.data.NotifLook.Kind.REMINDER)
            .setContentTitle("Plane deinen Tag")
            .setContentText(parts.joinToString(" · ").ifBlank { "Was möchtest du heute erledigen?" })
            .setContentIntent(open).setAutoCancel(true)
            .addAction(0, "Mein Tag öffnen", open)
            .apply { if (y.isNotEmpty() || o.isNotEmpty()) addAction(0, "Alle übernehmen", take) }
            .apply {
                // 🔊 reads the day aloud (Einstellungen › Sprache und Vorlesen), as small as Android allows
                Voice.load(ctx)
                if (Voice.dayNotif) addAction(0, "🔊", PendingIntent.getForegroundService(ctx, PLAN_ID + 2,
                    Intent(ctx, ReadService::class.java).setAction("day"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(PLAN_ID, n) }
    }

    // ---------- missed reminders (phone off, app ended by Android or by „Beenden“) ----------
    private const val MISSED_ID = 0x5160

    /** A reminder that rang full screen counts as shown (no „Verpasst“ later). */
    fun markRung(ctx: Context, kind: String, id: Long) = markShown(ctx, kind, id)

    /** Remembers that the reminder of [kind]/[id] was shown now (the newest 300 are kept). */
    private fun markShown(ctx: Context, kind: String, id: Long) {
        val sp = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val keep = (sp.getStringSet("shown", emptySet()) ?: emptySet())
            .sortedByDescending { it.substringAfterLast('@').toLongOrNull() ?: 0L }.take(299)
        sp.edit().putStringSet("shown", (keep + "$kind:$id@${System.currentTimeMillis()}").toSet()).apply()
    }

    /** Task and note reminders whose time passed since the last check (at most 24 hours back) without being shown. */
    fun missed(ctx: Context, since: Long, now: Long = System.currentTimeMillis()): List<Triple<String, Long, Long>> {
        val sp = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val shown = (sp.getStringSet("shown", emptySet()) ?: emptySet()).mapNotNull { s ->
            val k = s.substringBefore('@'); val t = s.substringAfterLast('@').toLongOrNull() ?: return@mapNotNull null
            k to t
        }
        fun wasShown(kind: String, id: Long, at: Long) = shown.any { it.first == "$kind:$id" && it.second >= at - 60_000L }
        val from = maxOf(since, now - 86_400_000L)
        val tasks = Store.tasks.filter { t -> !t.done && t.reminder != null && t.reminder in from until now - 30_000L && !wasShown("task", t.id, t.reminder) }
            .map { Triple("task", it.id, it.reminder!!) }
        val notes = Store.notes.filter { n -> n.reminder != null && n.reminder in from until now - 30_000L && !wasShown("note", n.id, n.reminder) }
            .map { Triple("note", it.id, it.reminder!!) }
        return (tasks + notes).sortedBy { it.third }
    }

    /**
     * Shows one „Verpasst: …“ notification for reminders that should have come since the last check (phone off,
     * app ended). Called after a restart and at every app start; the first call after an update only starts counting.
     */
    fun checkMissed(ctx: Context) {
        val sp = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val since = sp.getLong("missedSince", 0L)
        sp.edit().putLong("missedSince", now).apply()
        if (since == 0L) return
        val list = missed(ctx, since, now)
        if (list.isEmpty()) return
        list.forEach { markShown(ctx, it.first, it.second) }
        val hideTasks = AppLock.hidesAll(ctx); val hideNotes = AppLock.hidesNotes(ctx)
        val zone = java.time.ZoneId.systemDefault()
        val lines = list.map { (kind, id, at) ->
            val t = java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalTime().toString().take(5)
            val name = if (kind == "note") { if (hideNotes) "Notiz" else Store.notes.firstOrNull { it.id == id }?.displayTitle?.ifBlank { "Notiz" } ?: "Notiz" }
                else { if (hideTasks) "Aufgabe" else Store.tasks.firstOrNull { it.id == id }?.title?.ifBlank { "Aufgabe" } ?: "Aufgabe" }
            "$t $name"
        }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Erinnerungen", NotificationManager.IMPORTANCE_HIGH))
        val onlyNotes = list.all { it.first == "note" }
        val open = PendingIntent.getActivity(ctx, MISSED_ID,
            OwnIntents.sign(ctx, Intent(ctx, MainActivity::class.java).putExtra("open", if (onlyNotes) "NOTIZEN" else "AUFGABEN")
                .setData(android.net.Uri.parse("multiapp://missed")).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val taskIds = list.filter { it.first == "task" }.map { it.second }.toLongArray()
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .look(if (onlyNotes) com.multiapp.data.NotifLook.Kind.NOTE_REMINDER else com.multiapp.data.NotifLook.Kind.REMINDER)
            .setContentTitle(if (list.size == 1) "Verpasst: 1 Erinnerung" else "Verpasst: ${list.size} Erinnerungen")
            .setContentText(lines.joinToString(" · "))
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(open).setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .addAction(0, "Anzeigen", open)
            .apply {
                if (taskIds.isNotEmpty()) addAction(0, if (taskIds.size == 1) "Erledigt" else "Alle erledigt", PendingIntent.getBroadcast(ctx, MISSED_ID,
                    Intent(ctx, ReminderReceiver::class.java).setAction("missedDone").putExtra("do", "missedDone").putExtra("ids", taskIds),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(MISSED_ID, n) }
    }

    fun rescheduleAll(ctx: Context) {
        // remembered so a later time-zone change knows the clock times the reminders were set in
        ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit().putString("zone", java.time.ZoneId.systemDefault().id).apply()
        LocalCal.rescheduleAll(ctx)
        schedulePlan(ctx)
        runCatching { ClockAlarms.rescheduleAll(ctx) }
        Store.tasks.filter { it.reminder != null && !it.done }.forEach { schedule(ctx, it) }
        Store.notes.filter { it.reminder != null }.forEach { schedule(ctx, it) }
        Habits.scheduleAll(ctx)
        runCatching { snoozesAgain(ctx) }
        runCatching { Birthdays.scheduleRemind(ctx) }
        runCatching { Triggers.arm(ctx) }
    }

    fun show(ctx: Context, kind: String, id: Long, title: String) {
        markShown(ctx, kind, id)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Erinnerungen", NotificationManager.IMPORTANCE_HIGH))
        val note = kind == "note"
        val event = kind == "event"
        // one tap intent per item: a unique request code and data, so two reminders never share (and overwrite) one
        val open = PendingIntent.getActivity(ctx, code(kind, id),
            OwnIntents.sign(ctx, Intent(ctx, MainActivity::class.java).putExtra("open", if (event) "KALENDER" else if (note) "NOTIZEN" else "AUFGABEN").putExtra("action", "open:$id")
                .setData(android.net.Uri.parse("multiapp://open/$kind/$id"))
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // Sperre: no title or details while the lock covers them (Ganze App: all, Nur Notizen: notes)
        val hide = if (note) AppLock.hidesNotes(ctx) else AppLock.hidesAll(ctx)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .look(if (note) com.multiapp.data.NotifLook.Kind.NOTE_REMINDER else com.multiapp.data.NotifLook.Kind.REMINDER)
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
            .apply {
                if (!note && !event) addAction(0, "Erledigt", action(ctx, "done", kind, id, title))
                // the snooze buttons you chose (features 13A); Android shows at most three buttons
                TaskMore.ensure(ctx)
                TaskMore.snooze.take(if (!note && !event) 2 else 3).forEach { k ->
                    addAction(0, TaskMore.label(k), action(ctx, "snooze", kind, id, title, k))
                }
            }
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
                // on disk before Android may end the process (the app is usually closed here)
                Store.flushSync()
                return
            }
            "missedDone" -> {
                NotificationManagerCompat.from(ctx).cancel(0x5160)
                Store.load(ctx)
                val ids = intent.getLongArrayExtra("ids")?.toSet() ?: emptySet()
                Store.tasks.filter { it.id in ids && !it.done }.forEach { t ->
                    Store.upsertTask(t.copy(done = true, doneAt = System.currentTimeMillis()))
                    Reminders.cancel(ctx, t)
                }
                Store.flushSync()
                return
            }
            "snooze" -> {
                NotificationManagerCompat.from(ctx).cancel(Reminders.notifId(id))
                val key = intent.getStringExtra("key").orEmpty()
                if (key.isNotEmpty()) Reminders.snoozeAt(ctx, kind, id, title, TaskMore.at(key)) else Reminders.snooze(ctx, kind, id, title)
                return
            }
        }
        if (intent.getBooleanExtra("again", false)) Reminders.dropSnooze(ctx, kind, id)
        // Only ring for items that still exist and are open (ticked elsewhere, deleted or replaced by a restore: silent).
        Store.load(ctx)
        val current: String = when (kind) {
            "event" -> LocalCal.find(id)?.title
            "note" -> Store.notes.firstOrNull { it.id == id }?.displayTitle
            else -> Store.tasks.firstOrNull { it.id == id }?.takeIf { !it.done }?.title
        } ?: return
        val shown = current.ifBlank { title.ifBlank { if (kind == "note") "Notiz" else "Aufgabe" } }
        // „Wie ein Wecker erinnern“ (features 13A): full screen, rings like an alarm
        TaskMore.ensure(ctx)
        if (kind != "note" && TaskMore.rings(kind, id)) {
            Reminders.markRung(ctx, kind, id)
            RingWake.hold(ctx)
            RingService.start(ctx, kind, id)
            if (kind == "event") LocalCal.find(id)?.let { e -> LocalCal.scheduleNext(ctx, e) }
            return
        }
        Reminders.show(ctx, kind, id, shown)
        // „Erinnerungen ansagen“: the title said aloud (only „Erinnerung“ while the Sperre hides it)
        Voice.load(ctx)
        if (Voice.announce) {
            val hide = if (kind == "note") AppLock.hidesNotes(ctx) else AppLock.hidesAll(ctx)
            val said = when { hide -> "Erinnerung"; kind == "event" -> "Termin: $shown"; kind == "note" -> "Notiz: $shown"; else -> "Erinnerung: $shown" }
            val pending = goAsync()
            Speaker.announce(ctx.applicationContext, said) { runCatching { pending.finish() } }
        }
        if (kind == "event") {
            LocalCal.find(id)?.let { e -> LocalCal.scheduleNext(ctx, e) }
        }
        if (kind == "note") {
            // A note reminder fires once: clear it so the bell disappears.
            Store.notes.firstOrNull { it.id == id }?.let { n -> Store.setNoteReminder(n, null) }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        // Before the first unlock after a restart only the Uhr's file can be read: the alarms are set then,
        // everything else follows with BOOT_COMPLETED after unlocking
        if (intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED || DirectBoot.locked(ctx)) {
            runCatching { ClockAlarms.rescheduleAll(ctx) }
            return
        }
        when (intent.action) {
            // after a restart and after each app update (Android may drop the alarms of an updated app)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                Store.load(ctx); Reminders.rescheduleAll(ctx)
                runCatching { Triggers.arm(ctx, fresh = true) }
                // reminders whose time passed while the phone was off: one „Verpasst“ notification
                runCatching { Reminders.checkMissed(ctx) }
                // notes pinned in the status bar come back after a restart (features 3A)
                runCatching { NotePin.refresh(ctx) }
            }
            // travel or a changed clock: alarms are set again (task and note reminders keep their clock time)
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED -> {
                Store.load(ctx); Reminders.onClockChanged(ctx, intent.action == Intent.ACTION_TIMEZONE_CHANGED)
            }
        }
    }
}

class PlanReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.load(ctx)
        if (intent.action == "take") {
            Reminders.takeOver()
            NotificationManagerCompat.from(ctx).cancel(0x5150)
            Store.flushSync()
            return
        }
        Reminders.showPlan(ctx)
        Reminders.schedulePlan(ctx)
    }
}
