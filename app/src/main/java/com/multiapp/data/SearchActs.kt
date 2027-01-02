package com.multiapp.data

import java.time.LocalDate
import java.time.LocalTime

/**
 * What the search on the start page can do at once with the typed words (picked 9A): start a timer, set an alarm,
 * calculate, convert units, switch dark mode, or make a Termin, Aufgabe or Notiz out of them. Pure, unit-tested.
 */
object SearchActs {
    sealed class Act {
        data class Timer(val ms: Long, val label: String) : Act()
        /** [date] null = the next time it is that late */
        data class Wake(val time: LocalTime, val date: LocalDate?, val label: String, val days: Set<Int> = emptySet()) : Act()
        data class Result(val question: String, val answer: String, val convert: Boolean) : Act()
        data class Event(val title: String, val date: LocalDate?, val time: LocalTime?, val repeat: String? = null) : Act()
        data class ToDo(val title: String, val date: LocalDate?, val time: LocalTime?, val repeat: String? = null) : Act()
        data class Memo(val text: String) : Act()
        /** 0 like the phone, 1 light, 2 dark */
        data class Theme(val mode: Int) : Act()
        data class Black(val on: Boolean) : Act()
    }

    /** Shown while nothing is typed yet; tapping one fills it in. */
    val examples = listOf("timer 10 min", "wecker 6:30", "49,90 · 19 %", "5 mi in km", "Zahnarzt morgen 9 Uhr", "dunkel an")

    private const val MAX_TIMER = 24 * 3_600_000L
    private val IC = RegexOption.IGNORE_CASE

    /** [rates]: money per euro as loaded in the Rechner, empty = none loaded. The likeliest action comes first. */
    fun of(typed: String, now: LocalTime = LocalTime.now(), today: LocalDate = LocalDate.now(), rates: Map<String, Double> = emptyMap(),
           lists: List<String> = emptyList()): List<Act> {
        val q = typed.trim().replace(Regex("[\\s\u00A0\u202F]+"), " ")
        if (q.length < 2 || q.length > 200) return emptyList()
        theme(q)?.let { return listOf(it) }
        timer(q)?.let { return listOf(it) }
        wake(q, now, today)?.let { return listOf(it) }
        convert(q, rates)?.let { return listOf(it) }
        calc(q)?.let { return listOf(it) }
        return plan(q, today, lists)
    }

    // ------------------------------------------------------------ settings

    private val themeRx = Regex("(dunkel|dunkelmodus|dunkler modus|dark ?mode|hell|hellmodus|heller modus|light ?mode|tiefschwarz)(?: (an|aus|ein|on|off|einschalten|ausschalten|anschalten))?", IC)

    private fun theme(q: String): Act? {
        val m = themeRx.matchEntire(q) ?: return null
        val word = m.groupValues[1].lowercase()
        val said = m.groupValues[2].lowercase()
        // „hell“ or „dunkel“ alone is an ordinary search word
        if (said.isEmpty() && (word == "hell" || word == "dunkel" || word == "tiefschwarz")) return null
        val on = said !in setOf("aus", "off", "ausschalten")
        if (word == "tiefschwarz") return Act.Black(on)
        val dark = word.startsWith("d")
        return Act.Theme(if (dark == on) 2 else 1)
    }

    // ------------------------------------------------------------ timer and alarm

    private val timerRx = Regex("(?:(?:timer|countdown|kurzzeitwecker|kurzzeitmesser)(?: (?:auf|für|for|stellen auf|starten))? (.+)|(.+?)[ -](?:timer|countdown))", IC)
    private const val NUM = "\\d+(?:[.,]\\d+)?|[\\p{L}]+"
    private val partRx = Regex("($NUM)? ?(stunden?|std\\.?|hours?|hrs?|h|minuten?|minutes?|mins?\\.?|m|sekunden?|seconds?|secs?\\.?|sek\\.?|s)(?![\\p{L}\\d])", IC)

    private fun number(w: String): Double? = w.replace(',', '.').toDoubleOrNull() ?: when (w.lowercase()) {
        "eine", "einer", "ein", "one", "a", "an" -> 1.0
        "halbe", "halben", "half" -> 0.5
        "anderthalb", "eineinhalb" -> 1.5
        else -> SpokenCalc.wordValue(w)?.toDouble()
    }

    /** „10 min“, „1 h 30“, „1:30“ (minutes and seconds), „halbe Stunde“, „90 sek“; the rest of the words is left over. */
    fun duration(text: String, bareMinutes: Boolean): Pair<Long, String>? {
        val t = text.trim().replace(Regex("\\b(?:einer|eine) (viertel|dreiviertel|halbe|halben)", IC), "$1")
            .replace(Regex("(?:drei ?viertel ?stunde)", IC), "45 min").replace(Regex("viertel ?stunde", IC), "15 min")
        Regex("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?(?: ?(h|std|min|minuten|stunden))?(?![\\d:])", IC).find(t)?.let { m ->
            val (a, b, c) = m.destructured
            val hours = c.isNotEmpty() || m.groupValues[4].lowercase().let { it.startsWith("h") || it.startsWith("st") }
            val s = if (hours) a.toLong() * 3600 + b.toLong() * 60 + (c.toLongOrNull() ?: 0) else a.toLong() * 60 + b.toLong()
            return if (s > 0) s * 1000 to t.substring(m.range.last + 1).trim() else null
        }
        if (bareMinutes) Regex("^(\\d{1,4})(?: (?=[\\p{L}])|$)").find(t)?.let { m ->
            if (partRx.find(t)?.range?.first != 0) return m.groupValues[1].toLong().takeIf { it > 0 }?.let { it * 60_000 to t.substring(m.range.last + 1).trim() }
        }
        var ms = 0.0
        var rest = t
        var hour = false
        while (true) {
            val m = partRx.find(rest)?.takeIf { it.range.first == 0 } ?: break
            val n = if (m.groupValues[1].isEmpty()) return null else number(m.groupValues[1]) ?: return null
            val u = m.groupValues[2].lowercase()
            hour = u.startsWith("h") || u.startsWith("st")
            ms += n * when { hour -> 3_600_000.0; u.startsWith("m") -> 60_000.0; else -> 1000.0 }
            rest = rest.substring(m.range.last + 1).trim().replace(Regex("^(?:und|and) ", IC), "")
            // „1 h 30“
            if (hour) Regex("^(\\d{1,2})(?= |$)(?! ?(?:min|m|sek|s)(?![\\p{L}]))", IC).find(rest)?.let {
                ms += it.groupValues[1].toInt() * 60_000.0; rest = rest.substring(it.range.last + 1).trim()
            }
        }
        val r = Math.round(ms / 1000) * 1000
        return if (r > 0) r to rest else null
    }

    private fun timer(q: String): Act? {
        val m = timerRx.matchEntire(q) ?: return null
        val before = m.groupValues[1].isEmpty()
        val (ms, rest) = duration(m.groupValues[1].ifEmpty { m.groupValues[2] }, true) ?: return null
        if (before && rest.isNotEmpty()) return null
        return if (ms <= MAX_TIMER) Act.Timer(ms, rest.removePrefix("für ").replaceFirstChar { it.uppercaseChar() }.take(40)) else null
    }

    private val wakeRx = Regex("(?:wecker(?: stellen)?|alarm|weck(?:e)? mich|wake me(?: up)?|set alarm)(?: (.+))", IC)

    private fun wake(q: String, now: LocalTime, today: LocalDate): Act? {
        val rest = wakeRx.matchEntire(q)?.groupValues?.get(1)?.trim() ?: return null
        val t = rest.replace(Regex("^(?:auf|für|at) ", IC), "")
        Regex("^in (.+)$", IC).find(t)?.let { m ->
            duration(m.groupValues[1], false)?.takeIf { it.first < MAX_TIMER }?.let { (ms, l) ->
                return Act.Wake(now.plusSeconds((ms + 59_999) / 60_000 * 60).withSecond(0).withNano(0), null, l.replaceFirstChar { it.uppercaseChar() })
            }
        }
        // „wecker 6“ and „wecker 6.30“
        val bare = Regex("(^|.* )(\\d{1,2})(?:\\.(\\d{2}))?( [\\p{L}].*)?$").matchEntire(t)?.takeIf { !Regex("uhr|(?<![\\p{L}])(?:am|pm|h)(?![\\p{L}])", IC).containsMatchIn(t) }?.let { m ->
            val h = m.groupValues[2].toInt(); val mi = m.groupValues[3].toIntOrNull() ?: 0
            if (h > 23 || mi > 59) null else "%s%d:%02d%s".format(m.groupValues[1], h, mi, m.groupValues[4])
        }
        val p = DateParse.parse(QuickAdd.normalize(bare ?: t), emptyList(), today, shortcuts = false, now = now, alarm = true)
        val time = p.time ?: return null
        val label = if (p.title == QuickAdd.normalize(bare ?: t).trim()) "" else p.title.replaceFirstChar { it.uppercaseChar() }
        val said = p.dated // a day was typed too
        // „wecker jeden Montag 6 Uhr“: the days of the week it knows; „alle 2 Wochen“ is set in the Uhr itself
        p.repeat?.let { k ->
            val r = RepeatRule.of(k) ?: return null
            if (r.every > 1 || r.until != null || r.unit !in "dw") return null
            val days = if (r.unit == 'd') (1..7).toSet() else r.days.ifEmpty { setOf((p.date ?: today).dayOfWeek.value) }
            return Act.Wake(time, null, label.take(80), days)
        }
        if (p.date != null && said && p.date.isBefore(today)) return null
        return Act.Wake(time, p.date?.takeIf { said }, label.take(80))
    }

    // ------------------------------------------------------------ numbers

    private val convRx = Regex("([+−-]?\\d[\\d.,]*) ?(.+?) (?:in|nach|to|zu|=|sind(?: wie viele)?) (.+?)\\??", IC)
    private val unitWords = mapOf("meilen" to "mi", "miles" to "mi", "mile" to "mi", "inch" to "in", "inches" to "in", "zoll" to "in", "fuss" to "ft", "feet" to "ft", "foot" to "ft",
        "seemeilen" to "sm", "pfund" to "lb", "pounds" to "lb", "lbs" to "lb", "unzen" to "oz", "tonnen" to "t", "grad" to "°C", "grad celsius" to "°C", "c" to "°C", "f" to "°F",
        "grad fahrenheit" to "°F", "qm" to "m²", "m2" to "m²", "m3" to "m³", "km2" to "km²", "cm2" to "cm²", "ft2" to "ft²", "std" to "h", "tage" to "d", "tagen" to "d",
        "wochen" to "Wo.", "monate" to "Mon.", "monaten" to "Mon.", "jahre" to "J.", "jahren" to "J.", "kmh" to "km/h", "kalorien" to "cal", "liter" to "l", "days" to "d", "hours" to "h", "minutes" to "min",
        "weeks" to "Wo.", "gallons" to "gal", "gallonen" to "gal", "tassen" to "cup", "cups" to "cup", "ounces" to "oz", "grams" to "g", "yards" to "yd")
    private val moneyWords = mapOf("€" to "EUR", "euro" to "EUR", "euros" to "EUR", "$" to "USD", "dollar" to "USD", "dollars" to "USD", "franken" to "CHF", "£" to "GBP", "pfund" to "GBP", "yen" to "JPY", "złoty" to "PLN", "zloty" to "PLN", "kronen" to "CZK", "lira" to "TRY")

    private fun unit(cat: ConvCategory, w: String): ConvUnit? {
        val s = unitWords[w.lowercase()] ?: w
        return cat.units.firstOrNull { it.symbol == s } ?: cat.units.firstOrNull { it.symbol.equals(s, true) || it.symbol.equals("°$s", true) }
            ?: cat.units.firstOrNull { u -> w.length >= 3 && (u.name.equals(w, true) || listOf("n", "en", "e", "s").any { (u.name + it).equals(w, true) }) }
    }

    private fun convert(q: String, rates: Map<String, Double>): Act? {
        val m = convRx.matchEntire(q) ?: return null
        val raw = Calc.fromPaste(m.groupValues[1], Tr.en) ?: return null
        val v = Calc.eval(raw) ?: return null
        val from = m.groupValues[2].trim(); val to = m.groupValues[3].trim()
        for (c in Units.categories) {
            val a = unit(c, from) ?: continue
            val b = unit(c, to) ?: continue
            if (a === b) return null
            val r = b.fromBase(a.toBase(v))
            return Act.Result("${Calc.show(Calc.format(v))} ${a.symbol}", Calc.show(number(r)) + " ${b.symbol}", true)
        }
        fun money(w: String) = (moneyWords[w.lowercase()] ?: w.uppercase()).takeIf { it in rates }
        val a = money(from) ?: return null
        val b = money(to) ?: return null
        if (a == b) return null
        return Act.Result("${Calc.show(Calc.format(v))} $a", Calc.show(Money.format(v / rates.getValue(a) * rates.getValue(b))).replace(Regex("[\\s\u00A0]*€"), "") + " $b", true)
    }

    /** Four places that count are enough here: 8,047 km, 0,0003 kg */
    private fun number(v: Double): String {
        if (v == 0.0 || v.isNaN() || v.isInfinite()) return Calc.format(v)
        val digits = if (kotlin.math.abs(v) >= 1000) kotlin.math.floor(kotlin.math.log10(kotlin.math.abs(v))).toInt() + 3 else 4
        return Calc.format(java.math.BigDecimal(v).round(java.math.MathContext(digits.coerceAtMost(15), java.math.RoundingMode.HALF_UP)).toDouble())
    }

    private val percentOf = Regex("([\\d.,]+) ?(?:%|prozent) (?:von|of|aus) ([\\d.,]+)", IC)

    private fun calc(q: String): Act? {
        var s = q.trimEnd('=', ' ', '?').replace(Regex("(?:€|euro)(?![\\p{L}])", IC), "")
        percentOf.matchEntire(s.trim())?.let { s = it.groupValues[2] + " × " + it.groupValues[1] + "%" }
        s = s.replace('·', '×').replace('∙', '×').replace('⋅', '×').replace(Regex("(?<=[\\d)%]) ?[x*] ?(?=[\\d(])", IC), "×")
        // dates, times and phone numbers are no sums
        if (Regex("\\d{4}-\\d{1,2}(?:-\\d{1,2})?|\\+?\\d{2,}[ /-]\\d[\\d /-]*|\\d{1,2}[:.]\\d{2}(?: ?- ?\\d{1,2}[:.]\\d{2})?|0\\d+.*|\\+\\d.*", IC).matches(s.trim()) &&
            !Regex("\\d{1,3}(?:[-/ ]\\d{1,3})?").matches(s.trim())) return null
        val e = Calc.fromPaste(s, Tr.en) ?: if (s.any { it.isDigit() } && Regex("(?<![\\p{L}])(plus|minus|mal|geteilt|durch|prozent|wurzel|hoch|times|divided)(?![\\p{L}])", IC).containsMatchIn(s))
            SpokenCalc.toExpression(s) else null
        if (e == null || e.none { it.isDigit() } || !Regex("[+−×÷^√∛!²]|\\d%").containsMatchIn(e.drop(1)) && !e.startsWith("√")) return null
        val v = (Calc.calc(e) as? Calc.Out.Ok)?.v ?: return null
        val percent = '%' in e
        val r = Calc.plain(v, if (percent) 2 else 0)
        return Act.Result(Calc.show(e), Calc.show(Calc.group(r)), false)
    }

    // ------------------------------------------------------------ Termin, Aufgabe, Notiz

    private fun plan(q: String, today: LocalDate, lists: List<String>): List<Act> {
        if (q.count { it.isLetter() } < 2) return emptyList()
        val g = QuickAdd.guess(q, 1, lists, today)
        val p = g.parsed
        if (p.date != null && p.date.isBefore(today)) return emptyList()
        val title = p.title.trim()
        val hasTitle = title.count { it.isLetter() } >= 2 && (p.spans.isEmpty() || title != g.text.trim())
        if (!hasTitle) return emptyList()
        val event = Act.Event(title, p.date, p.time, p.repeat)
        val todo = Act.ToDo(title, p.date, p.time, p.repeat)
        return when {
            g.said -> when (g.kind) {
                QuickAdd.Kind.NOTIZ -> listOf(Act.Memo(g.text))
                QuickAdd.Kind.TERMIN -> listOf(event)
                QuickAdd.Kind.AUFGABE -> listOf(todo)
            }
            p.time != null -> listOf(event, todo)
            p.date != null -> listOf(todo, event)
            else -> emptyList()
        }
    }
}
