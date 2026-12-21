package com.multiapp.data

import android.content.Context
import java.time.LocalDate

/**
 * Own Urlaub days (picked together 8A): own periods (Einstellungen › Kalender › Eigene Zeiträume) and events whose
 * name says Urlaub. Alarms with „Nicht im Urlaub“ stay quiet on these days and habits can pause (the streak stays).
 * Everything is read on the phone. The days are kept in memory and read again at most every 10 minutes.
 */
object Away {
    /**
     * Words for Urlaub in several languages (bugs 15C), changeable in Einstellungen › Kalender › Urlaubs-Wörter (15B).
     * „semester“ (Swedish) is left out: in German it is a university term. Add it in the list if you need it.
     */
    val DEFAULT_WORDS = listOf(
        "Urlaub", "Betriebsferien", "Ferien", "Brückentag", "freie Tage",
        "Holiday", "Vacation", "Day off", "vacances", "congé", "vacaciones", "vacanze", "ferie", "férias",
        "vakantie", "verlof", "wakacje", "urlop", "dovolená", "dovolena", "loma", "tatil", "izin", "отпуск", "отпустка", "відпустка",
    )

    /** The person's own list; null = [DEFAULT_WORDS]. Set from the settings by [refresh] (kept here so the check needs no Store). */
    @Volatile var ownWords: List<String>? = null

    @Volatile private var cache: Pair<List<String>, (String) -> Boolean>? = null

    /** Short words (like „loma“) only count at the start of a word, longer ones anywhere („Sommerferien“). */
    private fun matcher(words: List<String>): (String) -> Boolean {
        cache?.let { if (it.first === words) return it.second }
        val long = words.map { it.trim().lowercase() }.filter { it.length >= 5 }
        val short = words.map { it.trim() }.filter { it.isNotEmpty() && it.length < 5 }
        val rx = if (short.isEmpty()) null else Regex("(?<!\\p{L})(" + short.joinToString("|") { Regex.escape(it) } + ")", RegexOption.IGNORE_CASE)
        val f: (String) -> Boolean = { n -> val l = n.lowercase(); long.any { it in l } || rx?.containsMatchIn(n) == true }
        cache = words to f
        return f
    }

    /** Does this name mean „I'm away / off work“? */
    fun isAwayName(name: String, words: List<String> = ownWords ?: DEFAULT_WORDS) = matcher(words)(name)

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
    fun daysOf(periods: List<Triple<String, Long, Long>>, events: List<Triple<String, LocalDate, LocalDate>>,
               periodAway: (Int) -> Boolean? = { null }): Set<Long> {
        val out = HashSet<Long>()
        // an own period's „Zählt als Urlaub“ switch wins over its name (bugs 15A/B)
        periods.filterIndexed { i, it -> (periodAway(i) ?: isAwayName(it.first)) && it.third >= it.second && it.third - it.second < 400 }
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
            ownWords = p.awayWords
            val own = if (p.ownPeriodsOn) p.periods else emptyList()
            val periods = own.map { Triple(it.name, it.from, it.to) }
            val today = LocalDate.now()
            val evs = runCatching { CalendarRepo.events(ctx, today.minusDays(30), today.plusDays(183)) }.getOrDefault(emptyList())
                // only whole days: a one-hour „Urlaub buchen“ is no Urlaub
                .filter { it.allDay || it.end - it.begin >= 20 * 3_600_000L }
                .map { Triple(it.title, it.startDate, it.endDate) }
            days = daysOf(periods, evs) { own.getOrNull(it)?.away }
            pauseHabits = p.habitsPauseAway
        }
    }
}
