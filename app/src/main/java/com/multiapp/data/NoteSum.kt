package com.multiapp.data

import java.math.BigDecimal

/**
 * Adds up the numbers at the end of the lines of a note (long-run 15B): „REWE 7,67“, „Tanken 54 €“, „- Kino: 22,00“.
 * Pure, unit-tested.
 */
object NoteSum {
    class Sum(val total: BigDecimal, val count: Int, val euro: String)

    // a minus counts only right before the number; „10-12 Uhr“, dates, times, phone numbers and „2 x Milch“ are no amounts
    private val end = Regex("""(?:^|[\s:=(])([-−+]?)\s?(€|EUR|CHF|\$|£)?\s?(\d{1,3}(?:[. ]\d{3})+(?:,\d{1,2})?|\d+(?:[.,]\d{1,2})?)\s?(€|EUR|CHF|\$|£|-)?\s*\)?[.;,]?\s*$""")
    private val endEn = Regex(end.pattern.replace("""\d{1,3}(?:[. ]\d{3})+(?:,\d{1,2})?""", """\d{1,3}(?:[, ]\d{3})+(?:\.\d{1,2})?"""))
    private val sumLine = Regex("""^\W*(summe|gesamt|total|insgesamt)\b""", RegexOption.IGNORE_CASE)

    private class Hit(val v: BigDecimal, val cents: Boolean, val cur: String)

    private fun hit(line: String): Hit? {
        val t = line.trimEnd()
        if (t.isBlank() || sumLine.containsMatchIn(t)) return null
        val m = (if (Tr.en) endEn else end).find(t) ?: return null
        val raw = m.groupValues[3]
        val cur = m.groupValues[2].ifEmpty { m.groupValues[4].takeIf { it != "-" }.orEmpty() }
        // „12.5“ could be a date, „0151 23456“ a phone number
        if (cur.isEmpty() && Regex("""^0\d""").containsMatchIn(raw)) return null
        if (cur.isEmpty() && !raw.contains(',') && Regex("""\d[ /:.-]*$""").containsMatchIn(t.substring(0, m.range.first).trimEnd())) return null
        val v = if (Tr.en && !Regex("""^\d+,\d{1,2}$""").matches(raw)) raw.replace(",", "").replace(" ", "")
            else if (raw.contains(',')) raw.replace(".", "").replace(" ", "").replace(',', '.')
            else if (Regex("""^\d+\.\d{1,2}$""").matches(raw)) raw else raw.replace(".", "").replace(" ", "")
        val n = v.toBigDecimalOrNull() ?: return null
        return Hit(if (m.groupValues[1] in setOf("-", "−")) n.negate() else n, Regex("""[.,]\d{2}$""").containsMatchIn(raw), cur)
    }

    /**
     * The sum of [lines]; null when it is no list of amounts. Without being asked ([always] false) at least two lines
     * need a price, i.e. cents or a currency sign, so „Wohnung 12“ and „Bus 100“ don't get a sum.
     */
    fun of(lines: List<String>, always: Boolean = false): Sum? {
        val hits = lines.mapNotNull(::hit)
        val prices = hits.count { it.cents || it.cur.isNotEmpty() }
        if (if (always) hits.isEmpty() else prices < 2) return null
        val use = if (always || prices == hits.size) hits else hits.filter { it.cents || it.cur.isNotEmpty() || prices * 2 >= hits.size }
        val curs = use.map { it.cur.replace("EUR", "€") }.filter { it.isNotEmpty() }.distinct()
        // different currencies can't be added
        if (curs.size > 1) return null
        return Sum(use.fold(BigDecimal.ZERO) { a, h -> a + h.v }, use.size, curs.firstOrNull().orEmpty())
    }

    /** What the note shows: [mode] 0 when prices are found, 1 always, 2 never. */
    fun shown(mode: Int, lines: List<String>): Sum? = if (mode == 2) null else of(lines, always = mode == 1)

    fun text(s: Sum): String {
        val whole = s.total.stripTrailingZeros().scale() <= 0 && s.euro.isEmpty()
        return Tr.num(if (whole) Money.format(s.total).substringBefore(',') else Money.format(s.total)) + if (s.euro.isEmpty()) "" else " " + s.euro
    }
}
