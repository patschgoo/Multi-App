package com.multiapp.data

import com.multiapp.data.NotifLook.look
import com.multiapp.ui.anz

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
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * A habit in Aufgaben ("Gewohnheiten"): ticked once per day, on every day or only on chosen weekdays.
 * [done] holds the days (epochDay) it was ticked.
 */
data class Habit(
    val id: Long = System.nanoTime(),
    val name: String,
    val emoji: String = "",
    val color: Int = 0xFF2E7D5B.toInt(),
    /** weekdays 1 (Mo) … 7 (So) it is due on; empty = every day */
    val days: Set<Int> = emptySet(),
    val done: Set<Long> = emptySet(),
    /** daily reminder, minutes after midnight; null = none */
    val remind: Int? = null,
    val created: Long = LocalDate.now().toEpochDay(),
    val paused: Boolean = false,
    /** epochDay the current pause began (null for pauses from before this was kept) */
    val pausedFrom: Long? = null,
    /** finished pauses, epochDay from..to (both included) */
    val pauses: List<Pair<Long, Long>> = emptyList(),
) {
    fun due(d: LocalDate) = days.isEmpty() || d.dayOfWeek.value in days
    fun doneOn(d: LocalDate) = d.toEpochDay() in done

    /** A paused day (holiday) neither counts nor breaks the streak. */
    fun pausedOn(d: LocalDate): Boolean {
        val e = d.toEpochDay()
        if (pauses.any { e in it.first..it.second }) return true
        // own Urlaub days (Einstellungen › Kalender: „Gewohnheiten im Urlaub pausieren“)
        if (Away.pausesHabit(e)) return true
        if (!paused) return false
        // an old pause without its start: the days after the last tick
        val from = pausedFrom ?: ((done.maxOrNull() ?: (created - 1)) + 1)
        return e >= from
    }

    /** Switches the pause on or off [today]; the day it is switched off counts normally again. */
    fun withPause(on: Boolean, today: LocalDate = LocalDate.now()): Habit {
        if (on == paused) return this
        val t = today.toEpochDay()
        if (on) return copy(paused = true, pausedFrom = t)
        val from = pausedFrom ?: ((done.maxOrNull() ?: (created - 1)) + 1)
        return copy(paused = false, pausedFrom = null, pauses = if (from <= t - 1) pauses + (from to t - 1) else pauses)
    }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("n", name).put("e", emoji).put("c", color)
        .put("d", JSONArray(days.sorted())).put("x", JSONArray(done.sorted())).put("r", remind ?: JSONObject.NULL)
        .put("cr", created).put("p", paused).put("pf", pausedFrom ?: JSONObject.NULL)
        .put("pz", JSONArray(pauses.map { JSONArray(listOf(it.first, it.second)) }))

    companion object {
        fun from(o: JSONObject) = Habit(
            id = o.getLong("id"), name = o.optString("n"), emoji = o.optString("e"), color = o.optInt("c", 0xFF2E7D5B.toInt()),
            days = o.optJSONArray("d")?.let { a -> (0 until a.length()).map { a.getInt(it) }.filter { it in 1..7 }.toSet() } ?: emptySet(),
            done = o.optJSONArray("x")?.let { a -> (0 until a.length()).map { a.getLong(it) }.toSet() } ?: emptySet(),
            remind = if (o.isNull("r") || !o.has("r")) null else o.optInt("r"),
            created = o.optLong("cr", LocalDate.now().toEpochDay()), paused = o.optBoolean("p"),
            pausedFrom = if (o.isNull("pf") || !o.has("pf")) null else o.optLong("pf"),
            pauses = o.optJSONArray("pz")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { r -> r.optLong(0) to r.optLong(1) } } } ?: emptyList(),
        )
    }
}

/** Streaks and rates of habits (pure functions, unit-tested). */
object HabitMath {
    /**
     * Days in a row the habit was done, counting only the days it is due. Today not ticked yet does not break
     * the streak (the day isn't over).
     */
    fun streak(h: Habit, today: LocalDate = LocalDate.now()): Int {
        var d = today
        if (h.due(d) && !h.doneOn(d)) d = d.minusDays(1)
        var n = 0
        val first = LocalDate.ofEpochDay(minOf(h.created, h.done.minOrNull() ?: h.created))
        var guard = 0
        while (!d.isBefore(first) && guard++ < 5000) {
            if (h.pausedOn(d)) { if (h.doneOn(d)) n++ } // paused (holiday): never breaks
            else if (h.due(d)) { if (h.doneOn(d)) n++ else break }
            else if (h.doneOn(d)) n++ // ticked on a free day: counts as a bonus, never breaks
            d = d.minusDays(1)
        }
        return n
    }

    /** The longest streak ever. */
    fun best(h: Habit, today: LocalDate = LocalDate.now()): Int {
        val start = LocalDate.ofEpochDay(minOf(h.created, h.done.minOrNull() ?: h.created))
        var best = 0; var cur = 0
        var d = start
        var guard = 0
        while (!d.isAfter(today) && guard++ < 20000) {
            if (h.doneOn(d)) { cur++; if (cur > best) best = cur }
            else if (h.due(d) && d != today && !h.pausedOn(d)) cur = 0
            d = d.plusDays(1)
        }
        return best
    }

    /** Share of due days done in the last [days] days (since it was made), 0..1. */
    fun rate(h: Habit, today: LocalDate = LocalDate.now(), days: Int = 30): Float {
        var due = 0; var done = 0
        val created = LocalDate.ofEpochDay(h.created)
        for (i in 0 until days) {
            val d = today.minusDays(i.toLong())
            if (d.isBefore(created)) break
            if (!h.due(d) || h.pausedOn(d)) continue
            if (d == today && !h.doneOn(d)) continue
            due++
            if (h.doneOn(d)) done++
        }
        return if (due == 0) 0f else done.toFloat() / due
    }

    /**
     * "Stärke" like Loop Habit Tracker: a slowly moving score 0..1 over the due days (paused days skipped).
     * Returns the value for every day from [from] to [today].
     */
    fun strengthSeries(h: Habit, from: LocalDate, today: LocalDate = LocalDate.now()): List<Float> {
        val start = LocalDate.ofEpochDay(minOf(h.created, h.done.minOrNull() ?: h.created))
        var s = 0f
        val out = ArrayList<Float>()
        var d = start
        var guard = 0
        while (!d.isAfter(today) && guard++ < 20000) {
            val counts = !h.pausedOn(d) && (h.due(d) || h.doneOn(d)) && !(d == today && !h.doneOn(d))
            if (counts) s = s * .95f + (if (h.doneOn(d)) .05f else 0f)
            if (!d.isBefore(from)) out.add(s)
            d = d.plusDays(1)
        }
        // days before the habit existed show as 0
        val missing = (today.toEpochDay() - from.toEpochDay() + 1).toInt() - out.size
        return if (missing > 0) List(missing) { 0f } + out else out
    }

    fun strength(h: Habit, today: LocalDate = LocalDate.now()): Float = strengthSeries(h, today, today).lastOrNull() ?: 0f

    /** The longest runs, longest first: (length, first day, last day). */
    fun bestRuns(h: Habit, today: LocalDate = LocalDate.now(), top: Int = 3): List<Triple<Int, LocalDate, LocalDate>> {
        val start = LocalDate.ofEpochDay(minOf(h.created, h.done.minOrNull() ?: h.created))
        val runs = ArrayList<Triple<Int, LocalDate, LocalDate>>()
        var cur = 0; var first: LocalDate? = null; var last: LocalDate? = null
        var d = start
        var guard = 0
        while (!d.isAfter(today) && guard++ < 20000) {
            if (h.doneOn(d)) { if (cur == 0) first = d; cur++; last = d }
            else if (h.due(d) && d != today && !h.pausedOn(d)) { if (cur > 0) runs.add(Triple(cur, first!!, last!!)); cur = 0 }
            d = d.plusDays(1)
        }
        if (cur > 0) runs.add(Triple(cur, first!!, last!!))
        return runs.sortedByDescending { it.first }.take(top)
    }

    fun toggle(h: Habit, d: LocalDate): Habit {
        val e = d.toEpochDay()
        return h.copy(done = if (e in h.done) h.done - e else h.done + e)
    }
}

/** Saving and the daily habit reminders. */
object Habits {
    private const val CHANNEL = "habits"

    fun upsert(ctx: Context, h: Habit) {
        val i = Store.habits.indexOfFirst { it.id == h.id }
        if (i >= 0) Store.habits[i] = h else Store.habits.add(h)
        Store.save()
        schedule(ctx, h)
    }

    fun delete(ctx: Context, id: Long) {
        Store.habits.firstOrNull { it.id == id }?.let { cancel(ctx, it) }
        Store.habits.removeAll { it.id == id }
        Store.save()
    }

    /** Habits due today and not ticked yet. */
    fun openToday(): Int { val d = LocalDate.now(); return Store.habits.count { !it.paused && it.due(d) && !it.doneOn(d) && !Away.pausesHabit(d.toEpochDay()) } }

    fun toggleToday(ctx: Context, id: Long, day: LocalDate = LocalDate.now()) {
        val h = Store.habits.firstOrNull { it.id == id } ?: return
        upsert(ctx, HabitMath.toggle(h, day))
    }

    private fun pi(ctx: Context, id: Long, what: String = "ring"): PendingIntent =
        PendingIntent.getBroadcast(ctx, ((id % 100_000).toInt() + 0x0A000000) xor what.hashCode(),
            Intent(ctx, HabitReceiver::class.java).setAction(what).putExtra("id", id)
                .setData(android.net.Uri.parse("multiapp://habit/$what/$id")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** The next time the reminder should ring: a due day, not yet ticked, at the chosen time. */
    fun nextRing(h: Habit, now: java.time.LocalDateTime = java.time.LocalDateTime.now()): java.time.LocalDateTime? {
        val m = h.remind ?: return null
        if (h.paused) return null
        val t = LocalTime.of(m / 60 % 24, m % 60)
        for (i in 0..14) {
            val d = now.toLocalDate().plusDays(i.toLong())
            val at = d.atTime(t)
            if (at.isAfter(now) && h.due(d) && !h.doneOn(d) && !Away.pausesHabit(d.toEpochDay())) return at
        }
        return null
    }

    fun schedule(ctx: Context, h: Habit) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val p = pi(ctx, h.id)
        val at = nextRing(h)
        if (at == null) { am.cancel(p); return }
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        WakeAt.set(am, AlarmManager.RTC_WAKEUP, ms, p)
    }

    fun cancel(ctx: Context, h: Habit) { ctx.getSystemService(AlarmManager::class.java)?.cancel(pi(ctx, h.id)) }

    fun scheduleAll(ctx: Context) { Away.refresh(ctx); Store.habits.forEach { runCatching { schedule(ctx, it) } } }

    fun notifId(id: Long) = 0x0A000000 + (id % 100_000).toInt()

    fun show(ctx: Context, h: Habit) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Gewohnheiten", NotificationManager.IMPORTANCE_DEFAULT))
        val hide = AppLock.hidesAll(ctx)
        val open = PendingIntent.getActivity(ctx, notifId(h.id),
            OwnIntents.sign(ctx, Intent(ctx, MainActivity::class.java).putExtra("open", "AUFGABEN").putExtra("action", "habits")
                .setData(android.net.Uri.parse("multiapp://open/habit/${h.id}")).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val streak = HabitMath.streak(h)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .look(com.multiapp.data.NotifLook.Kind.HABIT)
            .setContentTitle(if (hide) "Gewohnheit" else listOf(h.emoji, h.name).filter { it.isNotBlank() }.joinToString(" "))
            .setContentText(if (streak > 0) "Heute noch offen · ${anz(streak, "Tag")} in Folge" else "Heute noch offen")
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, "Erledigt", pi(ctx, h.id, "done"))
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(notifId(h.id), n) }
    }
}

class HabitReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.load(ctx)
        val id = intent.getLongExtra("id", 0)
        val h = Store.habits.firstOrNull { it.id == id } ?: return
        when (intent.action) {
            "done" -> {
                NotificationManagerCompat.from(ctx).cancel(Habits.notifId(id))
                if (!h.doneOn(LocalDate.now())) Habits.toggleToday(ctx, id)
                Store.flushSync()
            }
            else -> {
                Away.refresh(ctx)
                if (h.due(LocalDate.now()) && !h.doneOn(LocalDate.now()) && !h.paused && !Away.pausesHabit(LocalDate.now().toEpochDay())) Habits.show(ctx, h)
                Habits.schedule(ctx, h)
            }
        }
    }
}
