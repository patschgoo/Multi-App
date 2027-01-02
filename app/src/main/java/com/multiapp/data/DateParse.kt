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
        /** „jeden Montag“, „alle 2 Wochen“ (picked 5C): value for [Task.repeat] */
        val repeat: String? = null,
        /** a day was named; without one [date] is only the next time [time] comes */
        val dated: Boolean = false,
    ) {
        val found get() = date != null || time != null || important || list != null || repeat != null
    }

    /** Parts of the day: what they mean alone, and how they change a clock time next to them („8 Uhr abends“ is 20:00). */
    private enum class Part(val at: LocalTime) {
        MORNING(LocalTime.of(8, 0)), FORENOON(LocalTime.of(10, 0)), NOON(LocalTime.NOON),
        AFTERNOON(LocalTime.of(15, 0)), EVENING(LocalTime.of(19, 0)), NIGHT(LocalTime.of(22, 0));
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
    private val germanDays = days.keys.filter { it.endsWith("tag") || it.endsWith("abend") || it == "mittwoch" }.joinToString("|")
    private val monthNames = months.keys.sortedByDescending { it.length }.joinToString("|")

    private class Rule(val re: Regex, val apply: (MatchResult, State) -> Boolean)
    private class State(val today: LocalDate) {
        var date: LocalDate? = null; var time: LocalTime? = null
        var part: Part? = null
        /** „halb drei“, „viertel vor eins“: nobody says whether day or night is meant */
        var loose = false
        var repeat: RepeatRule? = null
        /** the words the date was read from („bis Freitag“ ends a repeat) */
        var dateWords = ""
        var now: LocalTime = LocalTime.MIN
    }

    private fun opt(s: String) = "(?:$s\\s+)?"

    // ---------- words for hours, parts of the day and repeats (picked 5A-C) ----------

    private val hourWords = listOf("null", "eins", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun", "zehn", "elf", "zwölf", "dreizehn",
        "vierzehn", "fünfzehn", "sechzehn", "siebzehn", "achtzehn", "neunzehn", "zwanzig", "einundzwanzig", "zweiundzwanzig", "dreiundzwanzig")
    private val HW = hourWords.drop(1).sortedByDescending { it.length }.joinToString("|")
    private val H12 = hourWords.subList(1, 13).sortedByDescending { it.length }.joinToString("|") + "|1[0-2]|[1-9]"
    private fun hourOf(w: String): Int? = w.toIntOrNull() ?: hourWords.indexOf(w.lowercase()).takeIf { it >= 0 }

    private const val PARTS = "früh|frueh|morgen|vormittag|mittag|nachmittag|abend|nacht"
    private fun partOf(w: String): Part? = when (w.lowercase().removeSuffix("s")) {
        "früh", "frueh", "morgen", "in the morning" -> Part.MORNING
        "vormittag" -> Part.FORENOON
        "mittag" -> Part.NOON
        "nachmittag", "in the afternoon" -> Part.AFTERNOON
        "abend", "in the evening", "at night" -> Part.EVENING
        "nacht" -> Part.NIGHT
        else -> null
    }

    private fun small(w: String): Int? = when (w.lowercase()) {
        "ein", "eine", "einem", "einer", "einen", "a", "an", "one" -> 1
        "two" -> 2; "three" -> 3; "four" -> 4; "five" -> 5; "six" -> 6; "seven" -> 7; "eight" -> 8; "nine" -> 9; "ten" -> 10; "fifteen" -> 15; "twenty" -> 20; "thirty" -> 30
        "anderthalb" -> null
        else -> w.toIntOrNull() ?: SpokenCalc.wordValue(w)?.toInt()
    }

    private fun after(st: State, minutes: Long): Boolean {
        if (minutes !in 1..60 * 24 * 31L) return false
        // a minute or two must not end up in the past: seconds count up, not down
        val t = st.today.atTime(st.now).plusMinutes(minutes).let { if (minutes < 3 && it.second > 0) it.plusMinutes(1) else it }.withSecond(0).withNano(0)
        st.date = t.toLocalDate(); st.time = t.toLocalTime(); return true
    }

    /** „in 20 Minuten“, „in 2 Stunden“ (picked 5B) */
    private val soonRules = listOf(
        Rule(Regex("${B}in\\s+(?:einer\\s+(halben|dreiviertel)\\s*stunde|(half)\\s+an\\s+hour|(?:einer\\s+)?(viertel)stunde)$E", RegexOption.IGNORE_CASE)) { m, st ->
            after(st, when { m.groupValues[1].equals("dreiviertel", true) -> 45L; m.groupValues[3].isNotEmpty() -> 15L; else -> 30L })
        },
        Rule(Regex("${B}in\\s+(?:(anderthalb|eineinhalb)|(\\d{1,2})[,.](5)|(\\d{1,3}|[\\p{L}]+))\\s*(minuten?|min\\.?|minutes?|mins?|stunden?|std\\.?|hours?|hrs?|h)(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)) { m, st ->
            val unit = if (m.groupValues[5].lowercase().startsWith("m")) 1L else 60L
            val n = when {
                m.groupValues[1].isNotEmpty() -> 3 * unit / 2
                m.groupValues[2].isNotEmpty() -> m.groupValues[2].toLong() * unit + unit / 2
                else -> (small(m.groupValues[4]) ?: return@Rule false) * unit
            }
            after(st, n)
        },
    )

    private val UNITS = "tage?n?|wochen?|monate?n?|jahre?n?|days?|weeks?|months?|years?"
    private fun unitOf(u: String): Char = u.lowercase().let { if (it.startsWith("t") || it.startsWith("d")) 'd' else if (it.startsWith("w")) 'w' else if (it.startsWith("m")) 'm' else 'y' }

    /** „jeden Montag“, „alle 2 Wochen“, „jeden 1.“ (picked 5C) */
    private val repeatRules = listOf(
        // jeden Montag (und Mittwoch), jeden Freitagabend, every Monday and Friday
        Rule(Regex("$B(?:jede[nrs]?|every)\\s+(($dayNames)((?:\\s*,\\s*|\\s+(?:und|and)\\s+)(?:$dayNames))*)(?:\\s*($PARTS))?$E", RegexOption.IGNORE_CASE)) { m, st ->
            weekly(st, m.groupValues[1]); m.groupValues[4].takeIf { it.isNotEmpty() }?.let { st.part = partOf(it) }; true
        },
        // montags, dienstags und donnerstags
        Rule(Regex("$B((?:$germanDays)s(?:(?:\\s*,\\s*|\\s+und\\s+)(?:$germanDays)s)*)$E", RegexOption.IGNORE_CASE)) { m, st -> weekly(st, m.groupValues[1]); true },
        // jeden Morgen, jeden Abend
        Rule(Regex("$B(?:jeden|jede)\\s+($PARTS)$E", RegexOption.IGNORE_CASE)) { m, st -> st.repeat = RepeatRule(1, 'd'); st.part = partOf(m.groupValues[1]); true },
        Rule(Regex("$B(?:every)\\s+(morning|afternoon|evening)$E", RegexOption.IGNORE_CASE)) { m, st -> st.repeat = RepeatRule(1, 'd'); st.part = partOf("in the " + m.groupValues[1]); true },
        // werktags, jeden Werktag
        Rule(Regex("$B(?:werktags|(?:jeden|an\\s+jedem)\\s+(?:werktag|arbeitstag|wochentag)|(?:every|on)\\s+weekdays?)$E", RegexOption.IGNORE_CASE)) { _, st -> st.repeat = RepeatRule(1, 'w', setOf(1, 2, 3, 4, 5)); true },
        // jeden 1., jeden 15. des Monats, jeden Ersten, every 1st
        Rule(Regex("$B(?:jeden|an\\s+jedem)\\s+(?:(\\d{1,2})\\.(?!\\d)|(ersten)(?!\\s+(?:tag|$dayNames)))(?:\\s+(?:des|im)\\s+monats?)?", RegexOption.IGNORE_CASE)) { m, st -> monthDay(st, m.groupValues[1].toIntOrNull() ?: 1) },
        Rule(Regex("${B}every\\s+(\\d{1,2})(?:st|nd|rd|th)(?:\\s+of\\s+the\\s+month)?$E", RegexOption.IGNORE_CASE)) { m, st -> monthDay(st, m.groupValues[1].toInt()) },
        // alle 2 Wochen, alle zwei Tage, every 3 months
        Rule(Regex("$B(?:alle|every)\\s+(\\d{1,2}|[\\p{L}]+)\\s+($UNITS)$E", RegexOption.IGNORE_CASE)) { m, st ->
            val w = m.groupValues[1]
            val n = if (w.equals("other", true)) 2 else small(w)?.takeIf { it in 1..99 } ?: return@Rule false
            st.repeat = RepeatRule(n, unitOf(m.groupValues[2])); true
        },
        // jeden zweiten Tag, jede dritte Woche
        Rule(Regex("${B}jede[nrs]?\\s+(zweite|dritte|vierte)[nrs]?\\s+(tag|woche|monat|jahr)$E", RegexOption.IGNORE_CASE)) { m, st ->
            st.repeat = RepeatRule(when (m.groupValues[1].lowercase()) { "zweite" -> 2; "dritte" -> 3; else -> 4 }, unitOf(m.groupValues[2])); true
        },
        // täglich, jede Woche, monatlich, jedes Jahr
        Rule(Regex("$B(?:(täglich|wöchentlich|monatlich|jährlich)|(?:jede[nrs]?|every)\\s+(tag|woche|monat|jahr|day|week|month|year))$E", RegexOption.IGNORE_CASE)) { m, st ->
            val w = m.groupValues[1].ifEmpty { m.groupValues[2] }.lowercase()
            st.repeat = RepeatRule(1, if (w.startsWith("j")) 'y' else unitOf(w)); true
        },
    )

    private fun weekly(st: State, words: String) {
        val l = Regex("[\\p{L}]+").findAll(words.lowercase()).mapNotNull { days[it.value] ?: days[it.value.removeSuffix("s")] }.map { it.value }.toSet()
        st.repeat = RepeatRule(1, 'w', l)
    }

    private fun monthDay(st: State, d: Int): Boolean {
        if (d !in 1..31) return false
        st.repeat = RepeatRule(1, 'm')
        // the next such day; a month without a 31st is passed over
        st.date = generateSequence(st.today.withDayOfMonth(1)) { it.plusMonths(1) }.filter { it.lengthOfMonth() >= d }.map { it.withDayOfMonth(d) }.first { !it.isBefore(st.today) }
        return true
    }

    /** „heute Abend“, „Freitag Nachmittag“, „Montagmorgen“, „morgen früh“ (picked 5A) */
    private val dayPartRules = listOf(
        Rule(Regex("$B(?:am\\s+)?(übermorgen|uebermorgen|morgen|heute)\\s+(früh|frueh|vormittag|mittag|nachmittag|abend|nacht)$E|$B(?:am\\s+)?(heute)\\s+(morgen)$E", RegexOption.IGNORE_CASE)) { m, st ->
            val d = m.groupValues[1].ifEmpty { m.groupValues[3] }.lowercase()
            st.date = if (d == "heute") st.today else st.today.plusDays(if (d == "morgen") 1 else 2)
            st.part = partOf(m.groupValues[2].ifEmpty { m.groupValues[4] }); true
        },
        Rule(Regex("$B(?:am\\s+|bis\\s+)?(?:(?:nächsten|naechsten|kommenden)\\s+)?($germanDays)\\s*($PARTS)$E", RegexOption.IGNORE_CASE)) { m, st ->
            st.date = st.today.with(TemporalAdjusters.next(days[m.groupValues[1].lowercase()] ?: return@Rule false))
            st.part = partOf(m.groupValues[2]); true
        },
    )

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
            st.part = m.groupValues[1].lowercase().let { if (it.endsWith("morning")) Part.MORNING else if (it.endsWith("afternoon")) Part.AFTERNOON else Part.EVENING }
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

    private fun loose(st: State, h: Int, minute: Int): Boolean {
        st.time = LocalTime.of(h, minute); st.loose = true; return true
    }

    private val timeRules = listOf(
        // um zehn vor acht, um fünf nach halb neun
        Rule(Regex("$B(?:um|gegen)\\s+(fünf|zehn|zwanzig|5|10|20)\\s+(vor|nach)\\s+(halb\\s+)?($H12)(?![\\p{L}\\d]|[.,:]\\d)", RegexOption.IGNORE_CASE)) { m, st ->
            val h = hourOf(m.groupValues[4]) ?: return@Rule false
            val t = h % 12 * 60 + (if (m.groupValues[3].isNotEmpty()) -30 else 0) + (small(m.groupValues[1]) ?: return@Rule false) * (if (m.groupValues[2].equals("nach", true)) 1 else -1)
            val x = Math.floorMod(t, 12 * 60)
            loose(st, if (x < 60) 12 else x / 60, x % 60)
        },
        // halb neun (8:30), halb eins (12:30), viertel nach acht, viertel vor 9, dreiviertel neun (picked 5A)
        Rule(Regex("$B(?:um\\s+|gegen\\s+)?halb\\s+($H12)(?![\\p{L}\\d]|[.,:]\\d)", RegexOption.IGNORE_CASE)) { m, st ->
            val h = hourOf(m.groupValues[1]) ?: return@Rule false
            loose(st, if (h == 1) 12 else h - 1, 30)
        },
        Rule(Regex("$B(?:um\\s+|gegen\\s+)?(?:(viertel)\\s+(vor|nach)|(dreiviertel))\\s+($H12)(?![\\p{L}\\d]|[.,:]\\d)", RegexOption.IGNORE_CASE)) { m, st ->
            val h = hourOf(m.groupValues[4]) ?: return@Rule false
            if (m.groupValues[2].equals("nach", true)) loose(st, h, 15) else loose(st, if (h == 1) 12 else h - 1, 45)
        },
        // neun Uhr dreißig, um acht
        Rule(Regex("$B(?:um\\s+|gegen\\s+)?($HW|ein|null)\\s+uhr(?:\\s+(\\d{1,2}|[\\p{L}]+))?$E", RegexOption.IGNORE_CASE)) { m, st ->
            val h = if (m.groupValues[1].equals("ein", true)) 1 else hourOf(m.groupValues[1]) ?: return@Rule false
            val mi = m.groupValues[2].takeIf { it.isNotEmpty() }?.let { w -> SpokenCalc.wordValue(w)?.toInt()?.takeIf { it in 0..59 } ?: return@Rule false } ?: 0
            st.time = LocalTime.of(h, mi); true
        },
        Rule(Regex("$B(?:um\\s+|gegen\\s+)?($HW|ein|null)\\s+uhr$E", RegexOption.IGNORE_CASE)) { m, st ->
            st.time = LocalTime.of(if (m.groupValues[1].equals("ein", true)) 1 else hourOf(m.groupValues[1]) ?: return@Rule false, 0); true
        },
        Rule(Regex("$B(?:um|gegen)\\s+($HW)$E", RegexOption.IGNORE_CASE)) { m, st -> st.time = LocalTime.of(hourOf(m.groupValues[1]) ?: return@Rule false, 0); true },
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
    )

    /** „abends“, „am Nachmittag“: a time of its own, or what makes „8 Uhr“ 20:00 */
    private val partRules = listOf(
        Rule(Regex("$B(?:morgens|nachts|am\\s+(?:vormittag|mittag|nachmittag|abend))$E", RegexOption.IGNORE_CASE)) { m, st -> st.part = partOf(m.value.lowercase().removePrefix("am").trim()); st.part != null },
        Rule(Regex("$B(morgens|früh|frueh|vormittags|mittags|nachmittags|abends|in the morning|in the afternoon|in the evening|at night)$E", RegexOption.IGNORE_CASE)) { m, st ->
            st.part = partOf(m.groupValues[1]); st.part != null
        },
    )

    /** The clock time [t] said together with a part of the day. */
    private fun withPart(st: State, t: LocalTime): LocalTime {
        val h = t.hour
        val late = when (st.part) {
            Part.EVENING -> h in 4..11
            Part.AFTERNOON -> h in 1..7
            Part.NOON -> h in 1..3
            Part.NIGHT -> h in 9..11
            null -> st.loose && h in 1..5   // „halb drei“ without more is the afternoon
            else -> false
        }
        if (st.part == Part.NIGHT && h == 12) { st.date = (st.date ?: st.today).plusDays(1); return LocalTime.of(0, t.minute) }
        return if (late) t.plusHours(12) else t
    }

    /** As tasks keep it: the plain words („weekly“) where they say it all. */
    private fun repeatKey(r: RepeatRule): String = when {
        r.every > 1 || r.until != null || (r.unit == 'w' && r.days.size > 1 && r.days != setOf(1, 2, 3, 4, 5)) ->
            (if (r.days.size == 1) r.copy(days = emptySet()) else r).key()
        r.unit == 'w' && r.days.size > 1 -> Repeat.WEEKDAYS.key
        else -> when (r.unit) { 'd' -> Repeat.DAILY; 'w' -> Repeat.WEEKLY; 'm' -> Repeat.MONTHLY; else -> Repeat.YEARLY }.key
    }

    /** [lists] are the existing task lists, so "#arzt" finds "Arzt". For an [alarm] „halb sechs“ is the morning. */
    fun parse(text: String, lists: List<String> = emptyList(), today: LocalDate = LocalDate.now(), shortcuts: Boolean = true,
              now: LocalTime = LocalTime.now(), alarm: Boolean = false): Result {
        val st = State(today).also { it.now = now }
        val spans = mutableListOf<IntRange>()
        fun free(r: IntRange) = spans.none { it.first <= r.last && r.first <= it.last }
        fun run(rules: List<Rule>, found: () -> Boolean) {
            // what is used up can't be the start of something else
            val text = if (!Tr.en) text else StringBuilder(text).also { b -> spans.forEach { r -> for (i in r) b.setCharAt(i, '\u0001') } }.toString()
            for (rule in rules) {
                if (found()) break
                for (m in rule.re.findAll(text)) if (free(m.range) && rule.apply(m, st)) { spans.add(m.range); if (rules === dateRules) st.dateWords = m.value.lowercase(); break }
            }
        }
        run(repeatRules) { st.repeat != null }
        run(soonRules) { st.time != null }
        run(dayPartRules) { st.date != null }
        // in English times come first, or "9 am tomorrow" would be read as the German "am"
        if (Tr.en) run(timeRules) { st.time != null }
        val monthly = st.date?.takeIf { st.repeat != null }
        run(dateRules) { st.date != null && st.dateWords.isEmpty() && monthly == null || st.dateWords.isNotEmpty() }
        // „jeden Tag bis Freitag“: the date is where the repeat ends
        if (st.repeat != null && Regex("^(bis|until|by)\\b.*").matches(st.dateWords)) {
            st.repeat = st.repeat?.copy(until = st.date?.toEpochDay()); st.date = monthly
        }
        if (!Tr.en) run(timeRules) { st.time != null }
        run(partRules) { st.part != null }
        val clock = st.time
        if (alarm) st.loose = false
        if (clock != null) st.time = withPart(st, clock)
        else st.part?.let { p ->
            st.time = p.at
            // „heute Abend“ said late in the evening: in an hour instead of in the past
            if (st.date == today && !now.isBefore(p.at) && now.hour < 23) st.time = LocalTime.of(now.hour + 1, 0)
        }
        val dated = st.date != null
        // the first day of a repeat: the next Monday, or today while its time is still ahead
        if (st.date == null) st.repeat?.let { r ->
            val open = st.time?.isAfter(now) ?: true
            st.date = (if (open) 0L..7L else 1L..7L).map { today.plusDays(it) }.first { r.days.isEmpty() || it.dayOfWeek.value in r.days }
        }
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
        if (st.date == null && st.time != null) st.date = if (st.time!!.isAfter(now) || today != LocalDate.now()) today else today.plusDays(1)
        val sorted = spans.sortedBy { it.first }
        val sb = StringBuilder()
        var p = 0
        for (r in sorted) { sb.append(text, p, r.first); p = r.last + 1 }
        sb.append(text.substring(p.coerceAtMost(text.length)))
        val title = sb.toString().replace(Regex("\\s{2,}"), " ").trim().trimEnd(',', '-', ':').trim()
        return Result(title.ifBlank { text.trim() }, st.date, st.time, important, list, sorted, st.repeat?.let { repeatKey(it) }, dated)
    }
}
