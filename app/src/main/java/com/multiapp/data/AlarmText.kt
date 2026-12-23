package com.multiapp.data

import java.time.LocalDate

/**
 * Reads alarms out of the text on a screen or picture (alarms from pictures, 2026-12-22): a clock app's list, or any
 * plan with days and times. Pure rules without Android, so they are tested; the pictures come from [AlarmImport],
 * another clock's screen from AlarmReadService.
 */
object AlarmText {
    /** One line of text and where it stands. */
    data class Piece(val text: String, val l: Int, val t: Int, val r: Int, val b: Int) {
        val h get() = b - t
        val cy get() = (t + b) / 2
    }

    /** A switch on the screen: [on] null = could not be told. */
    data class Toggle(val cy: Int, val on: Boolean?)

    data class Found(
        val hour: Int, val minute: Int, val days: Set<Int> = emptySet(), val date: Long? = null, val label: String = "",
        /** as in the picture; null = could not be told */
        val on: Boolean? = null,
        /** why it should be looked at, or null when everything was readable */
        val doubt: String? = null,
        /** the minute was cut off („05:0“) */
        val partial: Boolean = false,
        /** ticked at first in the list to check */
        val pick: Boolean = true,
    )

    // ------------------------------------------------------------------------------------------------ times and days

    private data class T(val h: Int, val m: Int, val partial: Boolean, val from: Int, val to: Int)

    // 05:20 · 5.20 Uhr · 5:20 AM · 8 Uhr; O, l and S are how the reader often sees 0, 1 and 5
    // (the ":" is never first in [ ]: Android reads "[:" as the start of a "[:name:]" class and throws)
    private val colon = Regex("""(?<![\d.:,])([0-2OoQ]?[\dOoQlI|S])\s?[∶:]\s?([0-5OoQlI|S][\dOoQlI|SB])(?![\d:])""")
    private val dotted = Regex("""(?<![\d.:,])([01]?\d|2[0-4])\.([0-5]\d)(?![\d.])""")
    private val hourOnly = Regex("""(?<![\d.:,])([01]?\d|2[0-4])(?=\s*(?:Uhr|h\b))""")
    private val cut = Regex("""^\s*([0-2]?\d)\s?[∶:]\s?(\d?)\W*$""")
    private val half = Regex("""^\s*[\u00A0\u2009\u200A\u202F]?(a\.?\s?m\b\.?|p\.?\s?m\b\.?|vorm\.?|nachm\.?)""", RegexOption.IGNORE_CASE)

    private fun digits(s: String) = s.map { when (it) { 'O', 'o', 'Q' -> '0'; 'l', 'I', '|' -> '1'; 'S' -> '5'; 'B' -> '8'; else -> it } }.joinToString("")

    private fun pm(h: Int, mark: String?): Int = when {
        mark == null -> h
        mark[0] in "pPnN" -> if (h < 12) h + 12 else h
        else -> if (h == 12) 0 else h
    }

    private fun times(s: String): List<T> {
        val dates = dateRx.findAll(s).map { it.range }.toList()
        val all = (colon.findAll(s) + dotted.findAll(s).filter { m -> dates.none { m.range.first in it } }).map { m ->
            Triple(digits(m.groupValues[1]).toInt(), digits(m.groupValues[2]).toInt(), m.range)
        } + hourOnly.findAll(s).map { Triple(it.groupValues[1].toInt(), 0, it.range) }
        val out = ArrayList<T>()
        all.sortedBy { it.third.first }.forEach { (h, m, r) ->
            if (out.any { r.first < it.to }) return@forEach
            val mark = half.find(s.substring(r.last + 1))
            val hh = pm(if (h == 24) 0 else h, mark?.groupValues?.get(1))
            if (hh in 0..23 && m in 0..59) out += T(hh, m, false, r.first, r.last + 1 + (mark?.range?.let { it.last + 1 } ?: 0))
        }
        return out
    }

    private val dayWords: Map<String, Int> = buildMap {
        listOf(
            listOf("mo", "mon", "montag", "montags", "monday", "mondays"), listOf("di", "die", "tue", "tues", "dienstag", "dienstags", "tuesday", "tuesdays"),
            listOf("mi", "mit", "wed", "mittwoch", "mittwochs", "wednesday", "wednesdays"), listOf("do", "don", "thu", "thur", "thurs", "donnerstag", "donnerstags", "thursday", "thursdays"),
            listOf("fr", "fre", "fri", "freitag", "freitags", "friday", "fridays"), listOf("sa", "sam", "sat", "samstag", "samstags", "sonnabend", "saturday", "saturdays"),
            listOf("so", "son", "sun", "sonntag", "sonntags", "sunday", "sundays"),
        ).forEachIndexed { i, l -> l.forEach { put(it, i + 1) } }
    }
    private val groups: List<Pair<Regex, Set<Int>>> = listOf(
        Regex("""\b(täglich|taglich|jeden tag|jeder tag|every ?day|daily)\b""", RegexOption.IGNORE_CASE) to (1..7).toSet(),
        Regex("""\b(werktags|werktage|wochentags|weekdays|every weekday)\b""", RegexOption.IGNORE_CASE) to (1..5).toSet(),
        Regex("""\b(wochenende|weekends?|every weekend)\b""", RegexOption.IGNORE_CASE) to setOf(6, 7),
    )
    private val dayRx = Regex("""(?<![\p{L}])(""" + dayWords.keys.sortedByDescending { it.length }.joinToString("|") + """)(?![\p{L}])\.?""", RegexOption.IGNORE_CASE)
    private val range = Regex("""^\s*(-|–|—|bis|to|until)\s*$""", RegexOption.IGNORE_CASE)
    private val dateRx = Regex("""(?<!\d)([0-3]?\d)\.\s?([01]?\d)\.(?:\s?(20\d\d|\d\d)(?!\d|[:.]))?""")

    /** The days in [s] and the places they stand at. Ambiguous short words (do, so, die, mit …) only count written like a day. */
    private fun daysIn(s: String): Pair<Set<Int>, List<IntRange>> {
        val out = sortedSetOf<Int>(); val at = ArrayList<IntRange>()
        groups.forEach { (rx, d) -> rx.find(s)?.let { out += d; at += it.range } }
        val hits = dayRx.findAll(s).filter { m -> m.groupValues[1].let { w -> w[0].isUpperCase() && !(w.lowercase() in setOf("die", "mit", "son", "don", "sun") && s.trim() != m.value.trim() && !onlyDays(s)) } }.toList()
        hits.forEachIndexed { i, m ->
            val d = dayWords.getValue(m.groupValues[1].lowercase())
            at += m.range
            val prev = hits.getOrNull(i - 1)
            val between = prev?.let { s.substring(it.range.last + 1, m.range.first) }
            if (between != null && range.matches(between)) {
                var k = dayWords.getValue(prev.groupValues[1].lowercase())
                while (k != d) { out += k; k = k % 7 + 1 }
            }
            out += d
        }
        return out to at
    }

    private fun onlyDays(s: String): Boolean =
        dayRx.replace(s, " ").replace(Regex("""\b(und|and|bis|to|jeden|jede|every|immer)\b""", RegexOption.IGNORE_CASE), " ").none { it.isLetterOrDigit() }

    private fun dateIn(s: String, today: LocalDate): Pair<Long, IntRange>? = dateRx.find(s)?.let { m ->
        val d = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt(); val y = m.groupValues[3]
        val date = runCatching {
            if (y.isNotEmpty()) LocalDate.of(y.toInt().let { if (it < 100) 2000 + it else it }, mo, d)
            else LocalDate.of(today.year, mo, d).let { if (it < today.minusMonths(3)) it.plusYears(1) else it }
        }.getOrNull() ?: return null
        date.toEpochDay() to m.range
    }

    // ------------------------------------------------------------------------------------------------ a clock app's list

    private val noise = Regex("""^(wecker|alarm|alarme|alarms|weltuhr|uhr|clock|timer|stoppuhr|stopwatch|schlafenszeit|bedtime|weltzeituhr|heute|morgen|today|tomorrow|nicht geplant|not scheduled|einmalig|einmal|once|ring once|snoozed|schlummern|an|aus|on|off|bearbeiten|edit|alle|all|label hinzufügen|label|löschen|delete|minimieren|maximieren)$""", RegexOption.IGNORE_CASE)
    private val relative = Regex("""\b(heute|morgen|today|tomorrow|nicht geplant|not scheduled|einmalig|einmal|once)\b""", RegexOption.IGNORE_CASE)
    private val rings = Regex("""\b(klingelt|in \d+ ?(std|h|min|tag|stunde|minute|day|hour)|nächster|naechster|next alarm|verbleibend|remaining|pausiert|schließ|screenshot)""", RegexOption.IGNORE_CASE)

    private class Big(val p: Piece, val time: T)

    private fun timeOnly(p: Piece): T? {
        val s = p.text.trim()
        times(s).singleOrNull()?.let { t -> if (s.removeRange(t.from, t.to).none { it.isLetterOrDigit() }) return t }
        // cut off by a menu or the edge of the picture
        cut.find(s)?.let { m ->
            val h = m.groupValues[1].toInt(); if (h > 23) return null
            return T(h, (m.groupValues[2].ifEmpty { "0" }).toInt().let { if (it > 5) return null else it * 10 }, true, 0, s.length)
        }
        return null
    }

    /** Is this a clock app's list (big times on lines of their own) and not a plan? */
    fun isClock(all: List<Piece>): Boolean = bigTimes(all).isNotEmpty()

    private fun bigTimes(all: List<Piece>): List<Big> {
        val c = all.mapNotNull { p -> timeOnly(p)?.let { Big(p, it) } }
        if (c.isEmpty()) return emptyList()
        val top = c.maxOf { it.p.h }
        val other = all.filter { p -> c.none { it.p == p } && p.text.any { it.isLetter() } }.map { it.h }.sorted()
        val usual = other.getOrNull(other.size / 2) ?: 0
        if (top < usual * 1.4) return emptyList()
        // the small time in the status bar is no alarm
        return c.filter { it.p.h >= top * .62 }.sortedBy { it.p.cy }
    }

    /** Middle and height of every alarm's time, to look for its switch next to it, and the smallest distance between two. */
    fun timeRows(all: List<Piece>): Pair<List<Piece>, Int> = bigTimes(all).map { it.p }.let { l ->
        l to (l.zipWithNext { a, b -> b.cy - a.cy }.filter { it > 0 }.minOrNull() ?: Int.MAX_VALUE)
    }

    fun clock(all: List<Piece>, toggles: List<Toggle> = emptyList()): List<Found> {
        val big = bigTimes(all)
        if (big.isEmpty()) return emptyList()
        val rest = all.filter { p -> big.none { it.p == p } && timeOnly(p) == null }
        fun gap(a: Piece, b: Piece) = maxOf(0, maxOf(a.t, b.t) - minOf(a.b, b.b))
        val step = big.zipWithNext { a, b -> b.p.cy - a.p.cy }.filter { it > 0 }.minOrNull() ?: Int.MAX_VALUE
        // every line belongs to the time it stands closest to
        val own = rest.groupBy { p -> big.minByOrNull { gap(it.p, p) * 1000L + kotlin.math.abs(it.p.cy - p.cy) } }
        val seen = HashSet<Toggle>()
        return big.map { x ->
            val near = own[x].orEmpty().filter { gap(it, x.p) <= x.p.h * 1.3 }.sortedBy { gap(it, x.p) }
            val row = near.filter { it.t < x.p.b && it.b > x.p.t }
            val mark = row.mapNotNull { half.find(it.text.trim())?.takeIf { m -> it.text.trim().length <= m.value.length + 1 }?.groupValues?.get(1) }.firstOrNull()
            val days = sortedSetOf<Int>(); var named = false; var date: Long? = null; var label = ""
            near.forEach { p ->
                val s = p.text.trim()
                val (d, at) = daysIn(s)
                val letters = s.count { it.isLetter() }
                val inDays = at.sumOf { r -> s.substring(r).count { it.isLetter() } }
                when {
                    d.isNotEmpty() && (inDays >= letters * .6 || onlyDays(s) || s.contains(',') || s.contains('·') || s.contains('|')) -> {
                        days += d; named = true
                        // „Arbeit · Mo–Fr“: the part without days is the name
                        s.split('·', '|').map { it.trim() }.firstOrNull { q -> q.length > 1 && daysIn(q).first.isEmpty() && !noise.matches(q) && q.any { it.isLetter() } }?.let { if (label.isEmpty()) label = it }
                    }
                    relative.containsMatchIn(s) && s.length < 24 -> named = true
                    dateIn(s, LocalDate.now()) != null -> { date = dateIn(s, LocalDate.now())?.first; named = true }
                    half2(s) || noise.matches(s) || rings.containsMatchIn(s) || letters < 2 -> {}
                    label.isEmpty() && s.length <= 60 -> label = s
                }
            }
            val sw = toggles.filter { it !in seen && kotlin.math.abs(it.cy - x.p.cy) < minOf(step / 2.0, x.p.h * 2.2) }.minByOrNull { kotlin.math.abs(it.cy - x.p.cy) }?.also { seen += it }
            Found(pm(x.time.h, mark), x.time.m, days, date, label.take(60), sw?.on, partial = x.time.partial,
                doubt = when {
                    x.time.partial -> "Hier war etwas davor. Antippen und ergänzen"
                    !named -> "Tage nicht erkannt"
                    sw?.on == null -> "An oder aus nicht erkannt"
                    else -> null
                }, pick = !x.time.partial)
        }
    }

    private fun half2(s: String) = half.find(s)?.let { s.trim().length <= it.value.trim().length + 1 } == true

    // ------------------------------------------------------------------------------------------------ any plan

    /** Lines standing next to each other become one row, left to right. */
    fun rows(all: List<Piece>): List<String> {
        val out = ArrayList<MutableList<Piece>>()
        all.sortedBy { it.cy }.forEach { p ->
            val r = out.lastOrNull { row -> row.any { minOf(it.b, p.b) - maxOf(it.t, p.t) > minOf(it.h, p.h) * .5 } }
            if (r != null) r += p else out += mutableListOf(p)
        }
        return out.map { r -> r.sortedBy { it.l }.joinToString("  ") { it.text.trim() } }
    }

    private val till = Regex("""^\s*(?:Uhr\s*|h\s*)?(-|–|—|~|bis|to)\s*$""", RegexOption.IGNORE_CASE)

    /** Days and times out of a shift plan, a timetable or a note. The end of „06:00 – 14:00“ is offered too, but not ticked. */
    fun plan(rows: List<String>, today: LocalDate = LocalDate.now()): List<Found> {
        class Hit(val h: Int, val m: Int, val days: Set<Int>, val date: Long?, val label: String, val end: Boolean)
        val hits = ArrayList<Hit>()
        var days: Set<Int> = emptySet(); var date: Long? = null
        rows.forEach { raw ->
            // „8 – 16 Uhr“: the first number is an hour as well
            val s = raw.replace(Regex("""(?<![\d.:,])([01]?\d|2[0-4])(\s*(?:-|–|—|bis)\s*(?:[01]?\d|2[0-4])\s*(?:Uhr|h\b))""")) { it.groupValues[1] + " Uhr" + it.groupValues[2] }
            val (d, at) = daysIn(s)
            val dt = dateIn(s, today)
            val ts = times(s)
            if (d.isNotEmpty() || dt != null) { days = if (dt != null) emptySet() else d; date = dt?.first }
            else if (ts.isEmpty() && s.isBlank()) return@forEach
            var name = s
            (at + listOfNotNull(dt?.second) + ts.map { it.from until it.to }).sortedByDescending { it.first }.forEach { r ->
                if (r.first < name.length) name = name.removeRange(r.first, minOf(r.last + 1, name.length)).let { it.substring(0, r.first) + " " + it.substring(r.first) }
            }
            name = name.replace(Regex("""\b(Uhr|bis|to|von|ab|um)\b""", RegexOption.IGNORE_CASE), " ").replace(Regex("""[-–—~|:;,.()]+"""), " ").replace(Regex("""\s+"""), " ").trim()
            if (name.count { it.isLetter() } < 2) name = ""
            ts.forEachIndexed { i, t ->
                val end = i > 0 && till.matches(s.substring(ts[i - 1].to, t.from))
                hits += Hit(t.h, t.m, days, date, name.take(30), end)
            }
        }
        // the same time on several days is one alarm
        return hits.groupBy { listOf(it.h, it.m, it.date, it.end, it.label) }.values.map { l ->
            val a = l.first()
            Found(a.h, a.m, l.flatMap { it.days }.toSortedSet(), a.date, a.label, on = true,
                doubt = when { a.end -> "Ende der Zeitspanne"; a.date != null && a.date < today.toEpochDay() -> "Das Datum ist vorbei"; a.date == null && l.all { it.days.isEmpty() } -> "Kein Tag erkannt"; else -> null },
                pick = !a.end && (a.date == null || a.date >= today.toEpochDay()))
        }.sortedWith(compareBy({ it.pick.not() }, { it.date ?: 0 }, { it.hour * 60 + it.minute }))
    }

    // ------------------------------------------------------------------------------------------------ several pictures

    /** Overlapping pictures show an alarm twice: once is enough, and the readable one wins. */
    fun merge(all: List<Found>): List<Found> {
        val out = ArrayList<Found>()
        all.sortedBy { if (it.partial) 2 else if (it.doubt != null) 1 else 0 }.forEach { f ->
            val same = out.indexOfFirst { o ->
                if (f.partial) o.hour == f.hour && (o.minute / 10 == f.minute / 10 || o.partial)
                else o.hour == f.hour && o.minute == f.minute && o.date == f.date && (o.days == f.days || f.days.isEmpty() && f.doubt != null) &&
                    (o.label.equals(f.label, true) || o.label.isBlank() || f.label.isBlank())
            }
            if (same < 0) out += f
            else out[same] = out[same].let { o -> o.copy(label = o.label.ifBlank { f.label }, on = o.on ?: f.on, doubt = if (o.on == null && f.on != null && o.doubt?.startsWith("An oder") == true) null else o.doubt) }
        }
        return out.sortedWith(compareBy({ it.date ?: 0 }, { it.hour }, { it.minute }))
    }

    // ------------------------------------------------------------------------------------------------ switches in pictures

    /**
     * Looks for the switch in a small cut-out ([w] × [h], colours by [at]) next to an alarm. A switch that is on is a filled,
     * coloured pill; one that is off is an outline or grey. [unit] = width of the whole picture. Null = no switch, or not sure.
     */
    fun switchOn(w: Int, h: Int, unit: Int, at: (Int, Int) -> Int): Boolean? {
        if (w < 8 || h < 8) return null
        val px = IntArray(w * h) { at(it % w, it / w) and 0xFFFFFF }
        val bg = px.groupBy { it and 0xF8F8F8 }.maxByOrNull { it.value.size }!!.value.let { l -> l[l.size / 2] }
        fun dist(c: Int) = kotlin.math.abs((c shr 16 and 255) - (bg shr 16 and 255)) + kotlin.math.abs((c shr 8 and 255) - (bg shr 8 and 255)) + kotlin.math.abs((c and 255) - (bg and 255))
        fun chroma(c: Int): Int { val r = c shr 16 and 255; val g = c shr 8 and 255; val b = c and 255; return maxOf(r, g, b) - minOf(r, g, b) }
        val strong = BooleanArray(px.size) { dist(px[it]) > 90 }
        val seen = BooleanArray(px.size)
        var best: Boolean? = null; var bestW = 0
        val stack = IntArray(px.size)
        for (s in px.indices) {
            if (!strong[s] || seen[s]) continue
            var n = 0; stack[n++] = s; seen[s] = true
            var x0 = w; var x1 = 0; var y0 = h; var y1 = 0
            while (n > 0) {
                val i = stack[--n]; val x = i % w; val y = i / w
                x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y)
                if (x > 0 && strong[i - 1] && !seen[i - 1]) { seen[i - 1] = true; stack[n++] = i - 1 }
                if (x < w - 1 && strong[i + 1] && !seen[i + 1]) { seen[i + 1] = true; stack[n++] = i + 1 }
                if (y > 0 && strong[i - w] && !seen[i - w]) { seen[i - w] = true; stack[n++] = i - w }
                if (y < h - 1 && strong[i + w] && !seen[i + w]) { seen[i + w] = true; stack[n++] = i + w }
            }
            val cw = x1 - x0 + 1; val ch = y1 - y0 + 1
            // a pill: 1.3 to 2.6 times as wide as high, about a tenth of the screen's width
            if (cw < unit * .05 || cw > unit * .2 || cw < ch * 1.3 || cw > ch * 2.6 || cw <= bestW) continue
            var full = 0; var col = 0L
            for (y in y0..y1) for (x in x0..x1) { val i = y * w + x; if (strong[i]) { full++; col += chroma(px[i]) } }
            val part = full.toDouble() / (cw * ch)
            bestW = cw
            best = when { part < .47 -> false; col / full >= 25 -> true; else -> null }
        }
        return best
    }

    fun toAlarm(f: Found, id: Long): Alarm = Alarm(id, f.hour, f.minute, f.days, f.date, f.label, on = f.on ?: false)
}
