package com.multiapp.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/**
 * Finds dates, times and shortcuts in a task title while typing, like Microsoft To Do:
 * "Zahnarzt anrufen morgen 9 Uhr !" -> title "Zahnarzt anrufen", tomorrow 09:00, important.
 * Understands German and the most common English words.
 */
object DateParse {
    data class Result(
        val title: String,
        val date: LocalDate? = null,
        val time: LocalTime? = null,
        val important: Boolean = false,
        val list: String? = null,
        /** character ranges of the recognised words in the original text */
        val spans: List<IntRange> = emptyList(),
    ) {
        val found get() = date != null || time != null || important || list != null
    }

    private val days = mapOf(
        "montag" to DayOfWeek.MONDAY, "dienstag" to DayOfWeek.TUESDAY, "mittwoch" to DayOfWeek.WEDNESDAY,
        "donnerstag" to DayOfWeek.THURSDAY, "freitag" to DayOfWeek.FRIDAY, "samstag" to DayOfWeek.SATURDAY,
        "sonnabend" to DayOfWeek.SATURDAY, "sonntag" to DayOfWeek.SUNDAY,
        "monday" to DayOfWeek.MONDAY, "tuesday" to DayOfWeek.TUESDAY, "wednesday" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY, "friday" to DayOfWeek.FRIDAY, "saturday" to DayOfWeek.SATURDAY, "sunday" to DayOfWeek.SUNDAY,
    )
    private val months = mapOf(
        "januar" to 1, "jan" to 1, "jänner" to 1, "februar" to 2, "feb" to 2, "märz" to 3, "mär" to 3, "maerz" to 3, "april" to 4, "apr" to 4,
        "mai" to 5, "juni" to 6, "jun" to 6, "juli" to 7, "jul" to 7, "august" to 8, "aug" to 8, "september" to 9, "sep" to 9, "sept" to 9,
        "oktober" to 10, "okt" to 10, "november" to 11, "nov" to 11, "dezember" to 12, "dez" to 12,
        "january" to 1, "february" to 2, "march" to 3, "may" to 5, "june" to 6, "july" to 7, "october" to 10, "oct" to 10, "december" to 12, "dec" to 12,
    )
    private const val B = "(?<![\\p{L}\\d])"   // word start
    private const val E = "(?![\\p{L}\\d])"    // word end
    private val dayNames = days.keys.joinToString("|")
    private val monthNames = months.keys.sortedByDescending { it.length }.joinToString("|")

    private class Rule(val re: Regex, val apply: (MatchResult, State) -> Boolean)
    private class State(val today: LocalDate) {
        var date: LocalDate? = null; var time: LocalTime? = null
        /** "tonight" without a time */
        var vague: LocalTime? = null
    }

    private fun opt(s: String) = "(?:$s\\s+)?"

    private val dateRules = listOf(
        Rule(Regex("$B${opt("(?:am|on|by|until)")}(übermorgen|uebermorgen|morgen|heute|(?:the )?day after tomorrow|today|tomorrow)$E", RegexOption.IGNORE_CASE)) { m, st ->
            st.date = when (m.groupValues[1].lowercase()) {
                "heute", "today" -> st.today
                "morgen", "tomorrow" -> st.today.plusDays(1)
                else -> st.today.plusDays(2)
            }; true
        },
        Rule(Regex("${B}in\\s+(\\d{1,3}|einem|einer|zwei|drei|vier|fünf|sechs|sieben|an?|one|two|three|four|five|six|seven|eight|nine|ten)\\s+(tagen?|wochen?|monaten?|days?|weeks?|months?)$E", RegexOption.IGNORE_CASE)) { m, st ->
            val n = when (val w = m.groupValues[1].lowercase()) {
                "einem", "einer", "a", "an", "one" -> 1; "zwei", "two" -> 2; "drei", "three" -> 3; "vier" -> 4; "fünf" -> 5; "sechs" -> 6; "sieben" -> 7
                else -> SpokenCalc.wordValue(w)?.toInt() ?: return@Rule false
            }.toLong()
            val u = m.groupValues[2].lowercase()
            st.date = when {
                u.startsWith("tag") || u.startsWith("day") -> st.today.plusDays(n)
                u.startsWith("woch") || u.startsWith("week") -> st.today.plusWeeks(n)
                else -> st.today.plusMonths(n)
            }; true
        },
        Rule(Regex("$B(?:nächste|naechste|kommende|next)\\s+(woche|week)$E", RegexOption.IGNORE_CASE)) { _, st ->
            st.date = st.today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)); true
        },
        Rule(Regex("$B(?:am\\s+|this\\s+)?(wochenende|weekend)$E", RegexOption.IGNORE_CASE)) { _, st ->
            st.date = if (st.today.dayOfWeek == DayOfWeek.SATURDAY) st.today else st.today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY)); true
        },
        Rule(Regex("$B${opt("(?:am|on|by|until)")}(?:(nächsten|naechsten|kommenden|next|this|coming)\\s+)?($dayNames)$E", RegexOption.IGNORE_CASE)) { m, st ->
            val d = days[m.groupValues[2].lowercase()] ?: return@Rule false
            // "Freitag" and "nächsten Freitag" both mean the coming Friday (on a Friday: a week later)
            val r = st.today.with(TemporalAdjusters.next(d))
            st.date = r; true
        },
        // "on Mon", "next Fri", "by Thu": short English names need a word before them ("sun", "sat" and "wed" are words too)
        Rule(Regex("$B(?:on|by|until|next|this)\\s+(mon|tues?|wed|thu(?:rs?)?|fri|sat|sun)$E", RegexOption.IGNORE_CASE)) { m, st ->
            val k = m.groupValues[1].lowercase()
            val d = DayOfWeek.entries.firstOrNull { it.name.lowercase().startsWith(k) } ?: return@Rule false
            st.date = st.today.with(TemporalAdjusters.next(d)); true
        },
        // tonight, this morning/afternoon/evening
        Rule(Regex("$B(tonight|this\\s+(?:morning|afternoon|evening))$E", RegexOption.IGNORE_CASE)) { m, st ->
            st.date = st.today
            // a clock time in the text wins over these
            st.vague = m.groupValues[1].lowercase().let { if (it.endsWith("morning")) LocalTime.of(8, 0) else if (it.endsWith("afternoon")) LocalTime.of(15, 0) else LocalTime.of(19, 0) }
            true
        },
        // 24.12. / 24.12.2027 / 24.12.27
        Rule(Regex("$B${opt("(?:am|bis|on)")}(\\d{1,2})\\.(\\d{1,2})\\.(\\d{2,4})?$E", RegexOption.IGNORE_CASE)) { m, st ->
            val d = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt()
            var y = m.groupValues[3].toIntOrNull() ?: st.today.year
            if (y < 100) y += 2000
            val r = runCatching { LocalDate.of(y, mo, d) }.getOrNull() ?: return@Rule false
            st.date = if (m.groupValues[3].isEmpty() && r.isBefore(st.today)) r.plusYears(1) else r; true
        },
        // 24. Dezember / 3 März 2027 / December 24
        Rule(Regex("$B${opt("(?:am|bis|on)")}(?:the\\s+)?(\\d{1,2})(?:\\.|st|nd|rd|th)?\\s+(?:of\\s+)?($monthNames)\\.?(?:,?\\s+(\\d{4}))?$E", RegexOption.IGNORE_CASE)) { m, st ->
            day(st, m.groupValues[1], m.groupValues[2], m.groupValues[3])
        },
        // December 24 / Dec 24th, 2027
        Rule(Regex("$B${opt("(?:on|by|until)")}($monthNames)\\.?\\s+(?:the\\s+)?(\\d{1,2})(?:st|nd|rd|th)?(?:,?\\s+(\\d{4}))?(?![\\p{L}\\d:]|\\.\\d|\\s*(?:am|pm|uhr|h)$E)", RegexOption.IGNORE_CASE)) { m, st ->
            day(st, m.groupValues[2], m.groupValues[1], m.groupValues[3])
        },
        // 12/24/2027 or 24/12/2027, "on 12/24": only with a year or a word before it, "1/2 onion" is no date
        Rule(Regex("$B(?:(on|by|until)\\s+)?(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}|\\d{2}))?$E", RegexOption.IGNORE_CASE)) { m, st ->
            val (word, a, b, year) = m.destructured
            if (word.isEmpty() && year.isEmpty()) return@Rule false
            val monthFirst = if (a.toInt() > 12) false else if (b.toInt() > 12) true else Tr.monthFirst
            val y = year.toIntOrNull()?.let { if (it < 100) it + 2000 else it } ?: st.today.year
            val r = runCatching { LocalDate.of(y, (if (monthFirst) a else b).toInt(), (if (monthFirst) b else a).toInt()) }.getOrNull() ?: return@Rule false
            st.date = if (year.isEmpty() && r.isBefore(st.today)) r.plusYears(1) else r; true
        },
    )

    private fun day(st: State, d: String, month: String, year: String): Boolean {
        val mo = months[month.lowercase()] ?: return false
        val r = runCatching { LocalDate.of(year.toIntOrNull() ?: st.today.year, mo, d.toInt()) }.getOrNull() ?: return false
        st.date = if (year.isEmpty() && r.isBefore(st.today)) r.plusYears(1) else r
        return true
    }

    private val hourMinute: (MatchResult, State) -> Boolean = { m, st ->
        val h = m.groupValues[1].toInt(); val mi = m.groupValues[2].toInt()
        if (h > 23 || mi > 59) false else { st.time = LocalTime.of(h, mi); true }
    }

    /** "at 5" without am or pm: before seven the afternoon is meant, as people say it; "at 17" is what it says. */
    private fun bareHour(st: State, h: Int): Boolean {
        if (h > 23) return false
        st.time = LocalTime.of(if (h in 1..6) h + 12 else h, 0); return true
    }

    private val timeRules = listOf(
        // 9:30, um 9.30, 9.30 Uhr, um 9 Uhr, 15h, um 15. A dot alone ("Brot 2.50") is no time:
        // it needs "um"/"gegen"/"at" before it or "Uhr"/"h" after it.
        Rule(Regex("$B(?:um\\s+|at\\s+|gegen\\s+)?(\\d{1,2}):(\\d{2})(?:\\s*(?:uhr|h))?$E", RegexOption.IGNORE_CASE), hourMinute),
        Rule(Regex("$B(?:um|at|gegen)\\s+(\\d{1,2})\\.(\\d{2})(?:\\s*(?:uhr|h))?$E", RegexOption.IGNORE_CASE), hourMinute),
        Rule(Regex("$B(\\d{1,2})\\.(\\d{2})\\s*(?:uhr|h)$E", RegexOption.IGNORE_CASE), hourMinute),
        Rule(Regex("$B(?:um\\s+|gegen\\s+)?(\\d{1,2})\\s*(?:uhr|h)$E", RegexOption.IGNORE_CASE)) { m, st ->
            val h = m.groupValues[1].toInt(); if (h > 23) return@Rule false
            st.time = LocalTime.of(h, 0); true
        },
        // English am/pm; "am" followed by a word is German while the app is ("Paket 2 am Bahnhof", "9:30 am Montag")
        Rule(Regex("$B(?:at\\s+)?(\\d{1,2})(?:[:.](\\d{2}))?(\\s*)(am|pm|a\\.m\\.?|p\\.m\\.?)$E(?=(\\s+[\\p{L}\\d])?)", RegexOption.IGNORE_CASE)) { m, st ->
            var h = m.groupValues[1].toInt(); val mi = m.groupValues[2].toIntOrNull() ?: 0
            if (h > 12 || mi > 59) return@Rule false
            val pm = m.groupValues[4].startsWith("p", true)
            if (!Tr.en && m.groupValues[4].equals("am", true) && m.groupValues[3].isNotEmpty() && m.groupValues[5].isNotEmpty()) return@Rule false
            if (pm && h < 12) h += 12
            if (!pm && h == 12) h = 0
            st.time = LocalTime.of(h, mi); true
        },
        Rule(Regex("$B(?:at\\s+)?(\\d{1,2})\\s*o['’]?clock$E", RegexOption.IGNORE_CASE)) { m, st -> bareHour(st, m.groupValues[1].toInt()) },
        Rule(Regex("${B}at\\s+(\\d{1,2})(?=\\s*$|\\s*[,.!;#@]|\\s+(?:on|in|today|tomorrow|tonight|with|for|every|next|this|and|$dayNames)$E)", RegexOption.IGNORE_CASE)) { m, st -> bareHour(st, m.groupValues[1].toInt()) },
        Rule(Regex("${B}at\\s+(noon|midnight)$E", RegexOption.IGNORE_CASE)) { m, st -> st.time = if (m.groupValues[1].equals("noon", true)) LocalTime.NOON else LocalTime.MIDNIGHT; true },
        Rule(Regex("${B}um\\s+(\\d{1,2})$E", RegexOption.IGNORE_CASE)) { m, st ->
            val h = m.groupValues[1].toInt(); if (h > 23) return@Rule false
            st.time = LocalTime.of(h, 0); true
        },
        Rule(Regex("$B(morgens|früh|frueh|vormittags|mittags|nachmittags|abends|in the morning|in the afternoon|in the evening|at night)$E", RegexOption.IGNORE_CASE)) { m, st ->
            st.time = when (m.groupValues[1].lowercase()) {
                "morgens", "früh", "frueh", "in the morning" -> LocalTime.of(8, 0)
                "vormittags" -> LocalTime.of(10, 0)
                "mittags" -> LocalTime.of(12, 0)
                "nachmittags", "in the afternoon" -> LocalTime.of(15, 0)
                else -> LocalTime.of(19, 0)
            }; true
        },
    )

    /** [lists] are the existing task lists, so "#arzt" finds "Arzt". */
    fun parse(text: String, lists: List<String> = emptyList(), today: LocalDate = LocalDate.now(), shortcuts: Boolean = true): Result {
        val st = State(today)
        val spans = mutableListOf<IntRange>()
        fun free(r: IntRange) = spans.none { it.first <= r.last && r.first <= it.last }
        fun run(rules: List<Rule>, found: () -> Boolean) {
            // what is used up can't be the start of something else
            val text = if (!Tr.en) text else StringBuilder(text).also { b -> spans.forEach { r -> for (i in r) b.setCharAt(i, '\u0001') } }.toString()
            for (rule in rules) {
                if (found()) break
                for (m in rule.re.findAll(text)) if (free(m.range) && rule.apply(m, st)) { spans.add(m.range); break }
            }
        }
        // in English times come first, or "9 am tomorrow" would be read as the German "am"
        if (Tr.en) run(timeRules) { st.time != null }
        run(dateRules) { st.date != null }
        if (!Tr.en) run(timeRules) { st.time != null }
        if (st.time == null) st.time = st.vague
        var important = false
        var list: String? = null
        if (shortcuts) {
            Regex("(?<=^|\\s)!(?=\\s|$)").find(text)?.let { if (free(it.range)) { important = true; spans.add(it.range) } }
            Regex("(?<=^|\\s)#([\\p{L}\\d_-]+)").find(text)?.let { m ->
                if (free(m.range)) {
                    val n = m.groupValues[1]
                    list = lists.firstOrNull { it.equals(n, true) } ?: n.replaceFirstChar { it.uppercase() }
                    spans.add(m.range)
                }
            }
        }
        if (st.date == null && st.time != null) st.date = if (st.time!!.isAfter(LocalTime.now()) || today != LocalDate.now()) today else today.plusDays(1)
        val sorted = spans.sortedBy { it.first }
        val sb = StringBuilder()
        var p = 0
        for (r in sorted) { sb.append(text, p, r.first); p = r.last + 1 }
        sb.append(text.substring(p.coerceAtMost(text.length)))
        val title = sb.toString().replace(Regex("\\s{2,}"), " ").trim().trimEnd(',', '-', ':').trim()
        return Result(title.ifBlank { text.trim() }, st.date, st.time, important, list, sorted)
    }
}
