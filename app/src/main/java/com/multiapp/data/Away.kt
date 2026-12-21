package com.multiapp.data

import android.content.Context
import java.time.LocalDate

/**
 * Own Urlaub days (picked together 8A): own periods (Einstellungen › Kalender › Eigene Zeiträume) and events whose
 * name says Urlaub. Alarms with „Nicht im Urlaub“ stay quiet on these days and habits can pause (the streak stays).
 * Everything is read on the phone. The days are kept in memory and read again at most every 10 minutes.
 */
object Away {
    private val WORDS = Regex("urlaub|vacation|betriebsferien|day off|freie tage", RegexOption.IGNORE_CASE)

    /** Does this name mean „I'm away / off work“? */
    fun isAwayName(name: String) = WORDS.containsMatchIn(name)

    @Volatile var days: Set<Long> = emptySet()
        private set
    @Volatile var pauseHabits: Boolean = false
        private set
    @Volatile private var at = 0L

    fun on(epochDay: Long) = epochDay in days
    fun on(d: LocalDate) = on(d.toEpochDay())

    /** A habit's day that neither counts nor breaks the streak because of Urlaub. */
    fun pausesHabit(epochDay: Long) = pauseHabits && epochDay in days

    /** Pure (unit-tested): days of the named periods (from..to, epochDays) and the named events' days. */
    fun daysOf(periods: List<Triple<String, Long, Long>>, events: List<Triple<String, LocalDate, LocalDate>>): Set<Long> {
        val out = HashSet<Long>()
        periods.filter { isAwayName(it.first) && it.third >= it.second && it.third - it.second < 400 }
            .forEach { (_, f, t) -> for (e in f..t) out += e }
        events.filter { isAwayName(it.first) && !it.third.isBefore(it.second) }.forEach { (_, f, t) ->
            var d = f
            var n = 0
            while (!d.isAfter(t) && n++ < 400) { out += d.toEpochDay(); d = d.plusDays(1) }
        }
        return out
    }

    /** Reads the days again (own periods + the calendar from 30 days back to 6 months ahead). Not needed on the main thread, but cheap. */
    fun refresh(ctx: Context, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - at < 10 * 60_000L) return
        at = now
        runCatching {
            val p = Store.prefs
            val periods = if (p.ownPeriodsOn) p.periods.map { Triple(it.name, it.from, it.to) } else emptyList()
            val today = LocalDate.now()
            val evs = runCatching { CalendarRepo.events(ctx, today.minusDays(30), today.plusDays(183)) }.getOrDefault(emptyList())
                // only whole days: a one-hour „Urlaub buchen“ is no Urlaub
                .filter { it.allDay || it.end - it.begin >= 20 * 3_600_000L }
                .map { Triple(it.title, it.startDate, it.endDate) }
            days = daysOf(periods, evs)
            pauseHabits = p.habitsPauseAway
        }
    }
}
