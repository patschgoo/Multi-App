package com.multiapp.data

import java.time.LocalDate
import java.time.LocalTime

/**
 * Turns a shared booking confirmation (flight, train, hotel or any text with a date)
 * into an [EventDraft]. Everything stays editable, so a best guess is fine.
 */
object BookingParser {
    private val MONTHS = mapOf(
        "jan" to 1, "januar" to 1, "january" to 1, "jän" to 1, "jänner" to 1,
        "feb" to 2, "februar" to 2, "february" to 2,
        "mar" to 3, "mär" to 3, "märz" to 3, "maerz" to 3, "march" to 3, "mrz" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5, "mai" to 5,
        "jun" to 6, "juni" to 6, "june" to 6,
        "jul" to 7, "juli" to 7, "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "okt" to 10, "oktober" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dec" to 12, "dez" to 12, "dezember" to 12, "december" to 12,
    )
    private const val MONTH_RX = "(jan(?:uar|uary)?|jän(?:ner)?|feb(?:ruar|ruary)?|mär(?:z)?|maerz|mrz|mar(?:ch)?|apr(?:il)?|mai|may|jun[ie]?|jul[iy]?|aug(?:ust)?|sept?(?:ember)?|okt(?:ober)?|oct(?:ober)?|nov(?:ember)?|dez(?:ember)?|dec(?:ember)?)(?![a-zäöü])\\.?"

    /** Three-letter words in capitals that are not airports. */
    private val NOT_AIRPORTS = setOf(
        "EUR", "USD", "GBP", "CHF", "PLN", "CZK", "SEK", "NOK", "DKK", "TRY", "PNR", "UTC", "GMT", "CET", "MEZ", "MESZ",
        "CEST", "PDF", "THE", "AND", "FOR", "YOU", "VON", "DER", "DIE", "DAS", "UND", "MIT", "BEI", "AUF", "AUS", "NUR",
        "ICE", "BUS", "TAX", "VAT", "MWST", "NEU", "ALT", "TEL", "FAX", "WEB", "APP", "PIN", "NOT", "ALL", "ARE", "HAS",
        "MRS", "MR", "DHL", "UPS", "ADT", "CHD", "INF", "OUT", "SIE", "IHR", "IHRE", "WIR", "ZUM", "ZUR", "PER", "VIA",
        "BIC", "ONE", "TWO", "NEW", "OUR", "SEAT", "ROW", "GATE", "KG", "QTY", "STR", "GMBH", "AG", "DAY", "MAX", "MIN",
    )

    private val trainRx = Regex("""\b(ICE|IC|EC|ECE|RJX?|TGV|NJ|EN|FLX|RE|RB|IRE|S)\s?(\d{1,5})\b""")
    private val bracketAirport = Regex("""\(([A-Z]{3})\)""")
    private val routeRx = Regex("""\b([A-Z]{3})\s*(?:-|–|—|→|->|>|/|to|nach)\s*([A-Z]{3})\b""")
    private val wordAirport = Regex("""\b([A-Z]{3})\b""")
    private val timeRx = Regex("""(?<![\d.:])([01]?\d|2[0-3])(?::([0-5]\d)|\.([0-5]\d)\s*(?:uhr|h)\b|\s*uhr\b)(?:\s*([ap])\.?m\.?)?""", RegexOption.IGNORE_CASE)

    private data class Found<T>(val pos: Int, val value: T)

    fun parse(raw: String): EventDraft {
        val text = raw.replace('\u00A0', ' ').trim()
        val dates = findDates(text)
        val times = findTimes(text)

        val flight = findFlight(text)
        val train = if (flight == null) trainRx.find(text)?.let { "${it.groupValues[1]} ${it.groupValues[2]}" } else null
        val airports = if (flight != null) findAirports(text) else emptyList()
        val lower = text.lowercase()
        val hotel = flight == null && train == null && listOf("check-in", "check in", "checkin", "hotel", "unterkunft", "übernachtung", "booking.com", "airbnb").any { lower.contains(it) }

        val firstLine = text.lineSequence().map { it.trim() }.firstOrNull { it.length > 2 }?.take(60).orEmpty()
        val d1 = dates.getOrNull(0)?.value ?: LocalDate.now()
        val d2 = dates.drop(1).map { it.value }.firstOrNull { !it.isBefore(d1) }

        if (hotel && dates.size >= 2) {
            val out = dates.map { it.value }.filter { it.isAfter(d1) }.minOrNull() ?: d1
            val name = text.lineSequence().map { it.trim() }.firstOrNull { it.lowercase().contains("hotel") }?.take(60) ?: firstLine
            return EventDraft(
                title = "🏨 $name", description = text.take(4000),
                date = d1, endDate = out, allDay = true,
            )
        }

        val t1 = times.getOrNull(0)?.value
        val t2 = times.getOrNull(1)?.value
        var endDate = d2 ?: d1
        // A second date far away is probably the return flight or the booking date, not the arrival.
        if (endDate.isAfter(d1.plusDays(1))) endDate = d1
        if (t1 != null && t2 != null && endDate == d1 && !t2.isAfter(t1)) endDate = d1.plusDays(1)

        val title = when {
            flight != null -> buildString {
                append("✈️ Flug ").append(flight)
                if (airports.size >= 2) append(" ").append(airports[0]).append(" → ").append(airports[1])
            }
            train != null -> "🚆 Zug $train"
            else -> firstLine
        }
        val location = when {
            flight != null -> airports.firstOrNull()?.let { "Flughafen $it" }.orEmpty()
            else -> ""
        }
        return EventDraft(
            title = title, location = location, description = text.take(4000),
            date = d1, endDate = endDate,
            start = t1, end = t2 ?: t1?.plusHours(if (flight != null) 2 else 1),
            allDay = t1 == null,
        )
    }

    private fun findFlight(text: String): String? {
        // Prefer a code right after a flight keyword, else the first plausible code.
        val kw = Regex("""(?i:flug(?:nummer)?|flight(?:\s*(?:no\.?|number))?)\s*:?\s*([A-Z]{2}|[A-Z]\d|\d[A-Z])\s?(\d{1,4})\b""").find(text)
        if (kw != null) return "${kw.groupValues[1]} ${kw.groupValues[2]}"
        val trainCodes = setOf("IC", "EC", "RE", "RB", "NJ", "EN", "RJ")
        return Regex("""\b([A-Z]{2}|[A-Z]\d|\d[A-Z])\s?(\d{2,4})\b""").findAll(text)
            .map { it.groupValues[1] to it.groupValues[2] }
            .firstOrNull { (code, _) -> code !in trainCodes && code !in setOf("DE", "AT", "CH", "PO", "ID", "NR", "OK", "UK", "US", "EU") }
            ?.let { (a, b) -> "$a $b" }
            ?.takeIf { bracketAirport.containsMatchIn(text) || routeRx.containsMatchIn(text) || Regex("(?i)flug|flight|boarding|gate").containsMatchIn(text) }
    }

    private fun findAirports(text: String): List<String> {
        routeRx.findAll(text).firstOrNull { it.groupValues[1] !in NOT_AIRPORTS && it.groupValues[2] !in NOT_AIRPORTS }
            ?.let { return listOf(it.groupValues[1], it.groupValues[2]) }
        val br = bracketAirport.findAll(text).map { it.groupValues[1] }.filter { it !in NOT_AIRPORTS }.distinct().toList()
        if (br.size >= 2) return br
        return (br + wordAirport.findAll(text).map { it.groupValues[1] }.filter { it !in NOT_AIRPORTS }).distinct().toList()
    }

    private fun findTimes(text: String): List<Found<LocalTime>> =
        timeRx.findAll(text).mapNotNull { m ->
            var h = m.groupValues[1].toInt()
            val min = (m.groupValues[2].ifEmpty { m.groupValues[3] }).ifEmpty { "0" }.toInt()
            when (m.groupValues[4].lowercase()) {
                "p" -> if (h < 12) h += 12
                "a" -> if (h == 12) h = 0
            }
            runCatching { Found(m.range.first, LocalTime.of(h, min)) }.getOrNull()
        }.toList()

    private fun findDates(text: String): List<Found<LocalDate>> {
        val now = LocalDate.now()
        val out = mutableListOf<Found<LocalDate>>()
        fun year(y: String?, m: Int, d: Int): Int = when {
            y.isNullOrEmpty() -> { val c = runCatching { LocalDate.of(now.year, m, d) }.getOrNull(); if (c != null && c.isBefore(now.minusDays(1))) now.year + 1 else now.year }
            y.length == 2 -> 2000 + y.toInt()
            else -> y.toInt()
        }
        fun add(pos: Int, y: Int, m: Int, d: Int) { runCatching { LocalDate.of(y, m, d) }.getOrNull()?.let { out += Found(pos, it) } }
        // 17.12.2026, 17.12.26, 17/12/2026, 17.12.
        Regex("""(?<![\d.])(\d{1,2})[./](\d{1,2})[./](\d{4}|\d{2})?(?![\d])""").findAll(text).forEach { m ->
            val d = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt()
            if (m.groupValues[3].isEmpty() && !m.value.endsWith(".")) return@forEach
            if (mo in 1..12) add(m.range.first, year(m.groupValues[3], mo, d), mo, d)
        }
        // 2026-12-17
        Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""").findAll(text).forEach { m ->
            add(m.range.first, m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
        // 17. Dezember 2026, 17 Dec 2026, 17DEC, 17-Dec-26
        Regex("""(?i)\b(\d{1,2})\.?[\s-]?$MONTH_RX(?:[\s-]?(\d{4}|\d{2})\b)?""").findAll(text).forEach { m ->
            val mo = month(m.groupValues[2]) ?: return@forEach
            val d = m.groupValues[1].toInt()
            add(m.range.first, year(m.groupValues[3], mo, d), mo, d)
        }
        // December 17, 2026
        Regex("""(?i)\b$MONTH_RX\s+(\d{1,2})(?:st|nd|rd|th)?,?(?:\s+(\d{4}))?\b""").findAll(text).forEach { m ->
            val mo = month(m.groupValues[1]) ?: return@forEach
            val d = m.groupValues[2].toInt()
            add(m.range.first, year(m.groupValues[3], mo, d), mo, d)
        }
        return out.sortedBy { it.pos }.distinctBy { it.pos }
    }

    private fun month(s: String): Int? {
        val k = s.lowercase().trimEnd('.')
        return MONTHS[k] ?: MONTHS[k.take(3)]
    }
}
