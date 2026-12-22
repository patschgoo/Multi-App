package com.multiapp.data

import java.time.LocalDate

/**
 * Speak to add: one spoken sentence becomes a Termin, an Aufgabe or a Notiz.
 * Dates and times go through the same recognition as task titles ([DateParse]); the setting
 * „Datum im Titel erkennen“ ([Prefs.dateParse]: 0 Aus, 1 Automatisch, 2 Nur vorschlagen) still applies.
 * A time makes a Termin, otherwise an Aufgabe; a leading „Notiz …“, „Termin …“ or „Aufgabe …“ decides by itself.
 */
object QuickAdd {
    enum class Kind(val label: String) { TERMIN("Termin"), AUFGABE("Aufgabe"), NOTIZ("Notiz") }

    data class Guess(
        val kind: Kind,
        /** what was said, without a leading „Notiz:“ / „Termin“ … and with spoken times written as digits */
        val text: String,
        /** date/time found in [text]; nothing found when the date recognition is off */
        val parsed: DateParse.Result,
        /** the kind was said out loud („Notiz …“) */
        val said: Boolean = false,
    )

    private const val B = "(?<![\\p{L}\\d])"
    private const val E = "(?![\\p{L}\\d])"

    private val lead: List<Pair<Regex, Kind>> = listOf(
        "(?:neue|eine)?\\s*notiz|notiere(?:\\s+mir)?|notier(?:\\s+mir)?|merke?\\s+dir|merk\\s+dir" to Kind.NOTIZ,
        "(?:neuer|einen)?\\s*termin" to Kind.TERMIN,
        "(?:neue|eine)?\\s*aufgabe|erinnere\\s+mich(?:\\s+daran)?|todo|to-do" to Kind.AUFGABE,
    ).map { (w, k) -> Regex("^\\s*(?:$w)$E[\\s,:.\\-–]*", RegexOption.IGNORE_CASE) to k }

    /** With the app in English; "Note" alone would be a school mark in German. */
    private val leadEn: List<Pair<Regex, Kind>> = listOf(
        "(?:(?:take|make|add)\\s+)?(?:a\\s+|new\\s+)*note(?:\\s+to\\s+self)?(?:\\s+that)?" to Kind.NOTIZ,
        "(?:(?:add|create|make)\\s+)?(?:an?\\s+|new\\s+)*(?:event|appointment)" to Kind.TERMIN,
        "(?:(?:add|create)\\s+)?(?:a\\s+|new\\s+)*(?:task|to-?do)|remind\\s+me(?:\\s+to|\\s+about)?" to Kind.AUFGABE,
    ).map { (w, k) -> Regex("^\\s*(?:$w)$E[\\s,:.\\-–]*", RegexOption.IGNORE_CASE) to k }

    private val numWord = "[\\p{L}]+"
    private val months = "januar|februar|märz|maerz|april|mai|juni|juli|august|september|oktober|november|dezember"

    private fun num(w: String, max: Int): Int? = SpokenCalc.wordValue(w)?.toInt()?.takeIf { it in 0..max }

    /** „ersten“ → 1, „vierundzwanzigsten“ → 24 (day of a month) */
    private fun ordinal(w: String): Int? {
        val l = w.lowercase()
        val fix = mapOf("ers" to 1, "er" to 1, "drit" to 3, "sieb" to 7, "ach" to 8)
        for (suf in listOf("ten", "ter", "te", "sten", "ster", "ste")) {
            if (!l.endsWith(suf)) continue
            val base = l.dropLast(suf.length)
            (fix[base] ?: num(base, 31))?.takeIf { it in 1..31 }?.let { return it }
        }
        return null
    }

    /** Spoken times and days in words become digits that [DateParse] understands: „halb zehn“ → „9:30“, „neun Uhr dreißig“ → „9:30 Uhr“. */
    fun normalize(text: String): String {
        var s = text.trim()
        fun hour(m: String) = num(m, 24)
        // halb zehn → 9:30, viertel nach acht → 8:15, viertel vor neun → 8:45
        s = Regex("${B}halb\\s+($numWord|\\d{1,2})$E", RegexOption.IGNORE_CASE).replace(s) { m ->
            val h = hour(m.groupValues[1]) ?: return@replace m.value
            if (h in 1..24) "%d:30".format(h - 1) else m.value
        }
        s = Regex("${B}viertel\\s+nach\\s+($numWord|\\d{1,2})$E", RegexOption.IGNORE_CASE).replace(s) { m ->
            val h = hour(m.groupValues[1]) ?: return@replace m.value
            "%d:15".format(h % 24)
        }
        s = Regex("${B}viertel\\s+vor\\s+($numWord|\\d{1,2})$E", RegexOption.IGNORE_CASE).replace(s) { m ->
            val h = hour(m.groupValues[1]) ?: return@replace m.value
            if (h in 1..24) "%d:45".format(h - 1) else m.value
        }
        // neun Uhr dreißig / 9 Uhr 30 → 9:30 Uhr
        s = Regex("$B($numWord|\\d{1,2})\\s+uhr\\s+($numWord|\\d{1,2})$E", RegexOption.IGNORE_CASE).replace(s) { m ->
            val h = hour(m.groupValues[1]); val mi = num(m.groupValues[2], 59)
            if (h == null || mi == null) m.value else "%d:%02d Uhr".format(h, mi)
        }
        // neun Uhr → 9 Uhr
        s = Regex("$B($numWord)\\s+uhr$E", RegexOption.IGNORE_CASE).replace(s) { m ->
            hour(m.groupValues[1])?.let { "$it Uhr" } ?: m.value
        }
        // um acht → um 8
        s = Regex("${B}(um|gegen)\\s+($numWord)$E", RegexOption.IGNORE_CASE).replace(s) { m ->
            hour(m.groupValues[2])?.takeIf { it in 1..24 }?.let { "${m.groupValues[1]} $it" } ?: m.value
        }
        // am vierundzwanzigsten Dezember → am 24. Dezember
        s = Regex("$B($numWord)\\s+($months)$E", RegexOption.IGNORE_CASE).replace(s) { m ->
            ordinal(m.groupValues[1])?.let { "$it. ${m.groupValues[2]}" } ?: m.value
        }
        // half past nine → 9:30, quarter past eight → 8:15, quarter to nine → 8:45; "a" needs no word of its own
        s = Regex("$B(?:a\\s+)?(half\\s+past|quarter\\s+past|quarter\\s+after|quarter\\s+to|quarter\\s+of)\\s+($numWord|\\d{1,2})$E(\\s*(?:am|pm)$E)?", RegexOption.IGNORE_CASE).replace(s) { m ->
            val h = hour(m.groupValues[2])?.takeIf { it in 1..12 } ?: return@replace m.value
            val w = m.groupValues[1].lowercase()
            val t = if (w.startsWith("half")) h to 30 else if (w.endsWith("past") || w.endsWith("after")) h to 15 else (if (h == 1) 12 else h - 1) to 45
            "%d:%02d".format(t.first, t.second) + m.groupValues[3]
        }
        // at nine, nine o'clock, nine thirty (pm), nine am
        s = Regex("${B}at\\s+($numWord)$E", RegexOption.IGNORE_CASE).replace(s) { m -> hour(m.groupValues[1])?.takeIf { it in 1..24 }?.let { "at $it" } ?: m.value }
        s = Regex("$B($numWord|\\d{1,2})\\s+($numWord(?:-$numWord)?)\\s*(am|pm)$E", RegexOption.IGNORE_CASE).replace(s) { m ->
            val h = hour(m.groupValues[1])?.takeIf { it in 1..12 }; val mi = num(m.groupValues[2], 59)
            if (h == null || mi == null) m.value else "%d:%02d%s".format(h, mi, m.groupValues[3])
        }
        s = Regex("$B($numWord)\\s*(am|pm|o['’]?clock)$E", RegexOption.IGNORE_CASE).replace(s) { m ->
            hour(m.groupValues[1])?.takeIf { it in 1..12 }?.let { "$it ${m.groupValues[2]}" } ?: m.value
        }
        // in zwei Tagen stays (DateParse knows the small number words)
        return s
    }

    /**
     * What a spoken sentence should become. [mode] is [Prefs.dateParse] (0 = no date recognition).
     */
    fun guess(spoken: String, mode: Int, lists: List<String> = emptyList(), today: LocalDate = LocalDate.now()): Guess {
        var t = spoken.trim()
        var kind: Kind? = null
        for ((re, k) in if (Tr.en) leadEn + lead else lead) {
            val m = re.find(t) ?: continue
            if (m.range.last + 1 < t.length) { kind = k; t = t.substring(m.range.last + 1).trim() }
            break
        }
        t = normalize(t).replaceFirstChar { it.uppercaseChar() }
        val parsed = if (mode == 0 || kind == Kind.NOTIZ) DateParse.Result(t) else DateParse.parse(t, lists, today, shortcuts = false)
        val k = kind ?: if (parsed.time != null) Kind.TERMIN else Kind.AUFGABE
        return Guess(k, t, if (parsed.found) parsed.copy(title = parsed.title.replaceFirstChar { it.uppercaseChar() }) else DateParse.Result(t), kind != null)
    }
}
