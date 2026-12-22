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
    // ---- features 11C ----
    /** measurable: a [goal] in [unit] per day (2 l, 20 Seiten); done on a day = amount reached */
    val measurable: Boolean = false,
    val goal: Double = 1.0,
    val unit: String = "",
    /** amount per day (epochDay -> value), measurable habits only */
    val amounts: Map<Long, Double> = emptyMap(),
    /** 0 = on fixed weekdays ([days]); 1 = [times] per week; 2 = [times] per month */
    val per: Int = 0,
    val times: Int = 3,
    /** a note for a day („Knie tat weh, nur 20 Min.“) */
    val dayNotes: Map<Long, String> = emptyMap(),
    /** days marked „Übersprungen“: they don't count and never break the streak */
    val skipped: Set<Long> = emptySet(),
) {
    /** Days of the week or month [d] is in (per-week / per-month habits). */
    fun period(d: LocalDate): Pair<LocalDate, LocalDate> = when (per) {
        1 -> d.minusDays((d.dayOfWeek.value - 1).toLong()).let { it to it.plusDays(6) }
        2 -> d.withDayOfMonth(1) to d.withDayOfMonth(d.lengthOfMonth())
        else -> d to d
    }

    /** How often it was done in [d]'s week/month. */
    fun countIn(d: LocalDate): Int { val (a, b) = period(d); return done.count { it in a.toEpochDay()..b.toEpochDay() } }

    /** For per-week/per-month habits: the goal of [d]'s week/month is reached. */
    fun periodMet(d: LocalDate) = countIn(d) >= times.coerceAtLeast(1)

    /**
     * Fixed weekdays: [d] is one of them. Per week/month: still open on [d], i.e. done on [d] or the goal of the
     * period isn't reached by the other days.
     */
    fun due(d: LocalDate) = if (per == 0) days.isEmpty() || d.dayOfWeek.value in days
        else doneOn(d) || countIn(d) - (if (doneOn(d)) 1 else 0) < times.coerceAtLeast(1)
    fun doneOn(d: LocalDate) = d.toEpochDay() in done
    fun amountOn(d: LocalDate): Double = amounts[d.toEpochDay()] ?: (if (doneOn(d)) goal else 0.0)
    fun noteOn(d: LocalDate): String? = dayNotes[d.toEpochDay()]
    fun skippedOn(d: LocalDate) = d.toEpochDay() in skipped

    /** Counts on [d]: due, and neither paused nor „Übersprungen“ (done anyway counts). */
    fun counts(d: LocalDate) = due(d) && (doneOn(d) || !pausedOn(d))
    /** Still to do on [d]. */
    fun openOn(d: LocalDate) = due(d) && !doneOn(d) && !pausedOn(d)

    /** „Messbar · Ziel 2 l pro Tag“, „3× pro Woche“, … */
    val goalText: String get() = buildList {
        if (measurable) add("Ziel ${HabitMath.num(goal)}${if (unit.isNotBlank()) " $unit" else ""} pro Tag")
        when (per) { 1 -> add("${times}× pro Woche"); 2 -> add("${times}× pro Monat") }
    }.joinToString(" · ")

    /** A paused day (holiday) neither counts nor breaks the streak. */
    fun pausedOn(d: LocalDate): Boolean {
        val e = d.toEpochDay()
        // „Übersprungen“ (features 11C): like a paused day
        if (e in skipped) return true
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
        .apply {
            if (measurable) put("m", true).put("g", goal).put("u", unit)
                .put("am", JSONObject().also { o -> amounts.forEach { (k, v) -> o.put(k.toString(), v) } })
            if (per != 0) put("pe", per).put("ti", times)
            if (dayNotes.isNotEmpty()) put("dn", JSONObject().also { o -> dayNotes.forEach { (k, v) -> o.put(k.toString(), v) } })
            if (skipped.isNotEmpty()) put("sk", JSONArray(skipped.sorted()))
        }

    companion object {
        fun from(o: JSONObject) = Habit(
            id = o.getLong("id"), name = o.optString("n"), emoji = o.optString("e"), color = o.optInt("c", 0xFF2E7D5B.toInt()),
            days = o.optJSONArray("d")?.let { a -> (0 until a.length()).map { a.getInt(it) }.filter { it in 1..7 }.toSet() } ?: emptySet(),
            done = o.optJSONArray("x")?.let { a -> (0 until a.length()).map { a.getLong(it) }.toSet() } ?: emptySet(),
            remind = if (o.isNull("r") || !o.has("r")) null else o.optInt("r"),
            created = o.optLong("cr", LocalDate.now().toEpochDay()), paused = o.optBoolean("p"),
            pausedFrom = if (o.isNull("pf") || !o.has("pf")) null else o.optLong("pf"),
            pauses = o.optJSONArray("pz")?.let { a -> (0 until a.length()).mapNotNull { i -> a.optJSONArray(i)?.let { r -> r.optLong(0) to r.optLong(1) } } } ?: emptyList(),
            measurable = o.optBoolean("m", false), goal = o.optDouble("g", 1.0).takeIf { !it.isNaN() && it > 0 } ?: 1.0, unit = o.optString("u", ""),
            amounts = o.optJSONObject("am")?.let { a -> a.keys().asSequence().mapNotNull { k -> k.toLongOrNull()?.let { it to a.optDouble(k, 0.0) } }.toMap() } ?: emptyMap(),
            per = o.optInt("pe", 0).coerceIn(0, 2), times = o.optInt("ti", 3).coerceIn(1, 31),
            dayNotes = o.optJSONObject("dn")?.let { a -> a.keys().asSequence().mapNotNull { k -> k.toLongOrNull()?.let { it to a.optString(k) } }.toMap() } ?: emptyMap(),
            skipped = o.optJSONArray("sk")?.let { a -> (0 until a.length()).map { a.getLong(it) }.toSet() } ?: emptySet(),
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
        if (h.per != 0) return periodStreak(h, today)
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
        if (h.per != 0) return periodRuns(h, today).maxOfOrNull { it.first } ?: 0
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
        if (h.per != 0) {
            // weeks/months of the last [days] days that reached the goal (the running one only once it did)
            val ps = periods(h, today.minusDays(days - 1L), today)
            val counted = ps.filter { (a, b) -> !b.isAfter(today) || h.periodMet(a) }.filter { (a, b) -> !allPaused(h, a, b) }
            return if (counted.isEmpty()) 0f else counted.count { h.periodMet(it.first) }.toFloat() / counted.size
        }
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
            if (h.per != 0) {
                // per week/month: every day counts, a done day weighs (days in the period / times), so meeting the goal fills it
                val len = if (h.per == 1) 7f else 30.4f
                val counts = !h.pausedOn(d) && !(d == today && !h.doneOn(d))
                if (counts) s = (s * .95f + (if (h.doneOn(d)) .05f * len / h.times.coerceAtLeast(1) else 0f)).coerceAtMost(1f)
                if (!d.isBefore(from)) out.add(s)
                d = d.plusDays(1)
                continue
            }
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
        if (h.per != 0) return periodRuns(h, today).sortedByDescending { it.first }.take(top)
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
        val on = e !in h.done
        // a measurable habit ticked by hand: the goal counts as reached (taken off: 0)
        return h.copy(done = if (on) h.done + e else h.done - e, skipped = h.skipped - e,
            amounts = if (h.measurable) (if (on) h.amounts + (e to h.goal) else h.amounts - e) else h.amounts)
    }

    // ---------------------------------------------------------------- features 11C

    /** 2 → „2“, 1.5 → „1,5“ */
    fun num(v: Double): String = if (v == Math.floor(v) && kotlin.math.abs(v) < 1e9) v.toLong().toString()
        else Tr.num(java.math.BigDecimal(v).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ','))

    /** Sets the amount of [d]; done when it reaches the goal. */
    fun setAmount(h: Habit, d: LocalDate, v: Double): Habit {
        val e = d.toEpochDay()
        val amt = v.coerceAtLeast(0.0)
        return h.copy(amounts = if (amt > 0) h.amounts + (e to amt) else h.amounts - e,
            done = if (amt >= h.goal) h.done + e else h.done - e, skipped = if (amt > 0) h.skipped - e else h.skipped)
    }

    fun setNote(h: Habit, d: LocalDate, note: String): Habit {
        val e = d.toEpochDay()
        return h.copy(dayNotes = if (note.isBlank()) h.dayNotes - e else h.dayNotes + (e to note.trim().take(500)))
    }

    /** „Übersprungen“ on/off: a skipped day is not done and doesn't break the streak. */
    fun setSkipped(h: Habit, d: LocalDate, on: Boolean): Habit {
        val e = d.toEpochDay()
        return if (on) h.copy(skipped = h.skipped + e, done = h.done - e, amounts = h.amounts - e) else h.copy(skipped = h.skipped - e)
    }

    /** The weeks/months (first day, last day) from [from] to [to], oldest first. */
    fun periods(h: Habit, from: LocalDate, to: LocalDate): List<Pair<LocalDate, LocalDate>> {
        val out = ArrayList<Pair<LocalDate, LocalDate>>()
        var p = h.period(from)
        var guard = 0
        while (!p.first.isAfter(to) && guard++ < 2000) { out.add(p); p = h.period(p.second.plusDays(1)) }
        return out
    }

    private fun allPaused(h: Habit, a: LocalDate, b: LocalDate): Boolean {
        var d = a; var guard = 0
        while (!d.isAfter(b) && guard++ < 40) { if (!h.pausedOn(d)) return false; d = d.plusDays(1) }
        return true
    }

    /** Weeks/months in a row that reached the goal; the running one only counts once it did, it never breaks. */
    private fun periodStreak(h: Habit, today: LocalDate): Int {
        val first = LocalDate.ofEpochDay(minOf(h.created, h.done.minOrNull() ?: h.created))
        var p = h.period(today)
        var n = 0
        if (h.periodMet(today)) n++
        p = h.period(p.first.minusDays(1))
        var guard = 0
        while (!p.second.isBefore(first) && guard++ < 1000) {
            when {
                h.periodMet(p.first) -> n++
                allPaused(h, p.first, p.second) -> {}
                // the week/month it was made in may have started late: it never breaks
                !p.first.isAfter(first) -> break
                else -> return n
            }
            p = h.period(p.first.minusDays(1))
        }
        return n
    }

    /** Runs of weeks/months that reached the goal: (count, first day, last day). */
    private fun periodRuns(h: Habit, today: LocalDate): List<Triple<Int, LocalDate, LocalDate>> {
        val first = LocalDate.ofEpochDay(minOf(h.created, h.done.minOrNull() ?: h.created))
        val runs = ArrayList<Triple<Int, LocalDate, LocalDate>>()
        var cur = 0; var a: LocalDate? = null; var b: LocalDate? = null
        for ((pa, pb) in periods(h, first, today)) {
            if (h.periodMet(pa)) { if (cur == 0) a = pa; cur++; b = if (pb.isAfter(today)) today else pb }
            else if (!pb.isAfter(today) && !allPaused(h, pa, pb) && pa.isAfter(first)) { if (cur > 0) runs.add(Triple(cur, a!!, b!!)); cur = 0 }
        }
        if (cur > 0) runs.add(Triple(cur, a!!, b!!))
        return runs
    }

    /** „Tag“, „Woche“ or „Monat“ for streak texts. */
    fun streakUnit(h: Habit) = when (h.per) { 1 -> "Woche"; 2 -> "Monat"; else -> "Tag" }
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

    /** Deletes a habit into the Papierkorb, with all its ticked days. */
    fun delete(ctx: Context, id: Long) {
        Store.habits.firstOrNull { it.id == id }?.let { cancel(ctx, it); ItemTrash.put(it) }
        Store.habits.removeAll { it.id == id }
        Store.save()
    }

    /** Habits due today and not ticked yet. */
    fun openToday(): Int { val d = LocalDate.now(); return Store.habits.count { !it.paused && it.openOn(d) } }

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
            if (at.isAfter(now) && h.openOn(d)) return at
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
            .setContentText(if (streak > 0) "Heute noch offen · ${anz(streak, HabitMath.streakUnit(h))} in Folge" else "Heute noch offen")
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
                if (!h.paused && h.openOn(LocalDate.now())) Habits.show(ctx, h)
                Habits.schedule(ctx, h)
            }
        }
    }
}
