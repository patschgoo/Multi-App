package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import java.util.concurrent.TimeUnit

/** One special day. [key] identifies it across years, so it can be hidden ("Diesen Tag ausblenden"). */
data class Holiday(val date: LocalDate, val name: String, val kind: String, val country: String = "") {
    val key get() = "$kind:$name"
    /** Public holiday of the chosen country (a day off) */
    val dayOff get() = kind == "legal" && country.isNotEmpty()
}

/**
 * Holidays and special days, computed on the phone (no internet needed) for many countries and religions.
 * Online data is only used when switched on by the user: school holidays (openholidaysapi.org) and
 * public holidays of countries that have no offline rules (date.nager.at). Downloads are cached per year.
 */
object Holidays {
    val KINDS = listOf(
        "legal" to "Gesetzliche Feiertage",
        "christian" to "Christliche Feste",
        "jewish" to "Jüdische Feste",
        "islamic" to "Islamische Feste",
        "hindu" to "Hinduistische Feste",
        "orthodox" to "Orthodoxe Feste",
        "observance" to "Aktionstage (Muttertag, Halloween …)",
    )
    val KIND_COLORS = mapOf(
        "legal" to 0xFFE5484D.toInt(), "christian" to 0xFF8E6CEF.toInt(), "jewish" to 0xFF3E8BFF.toInt(),
        "islamic" to 0xFF2BA471.toInt(), "hindu" to 0xFFF08C00.toInt(), "orthodox" to 0xFFB5651D.toInt(),
        "observance" to 0xFF8D8D8D.toInt(), "extra" to 0xFF00A2C7.toInt(), "school" to 0xFF2E9E5B.toInt(),
    )

    /** Countries with offline rules. */
    val OFFLINE = listOf("DE", "AT", "CH", "NL", "BE", "LU", "FR", "IT", "ES", "PT", "PL", "CZ", "DK", "SE", "NO", "FI",
        "GB", "IE", "US", "CA", "AU", "TR", "GR", "HU", "HR")

    val REGIONS: Map<String, List<Pair<String, String>>> = mapOf(
        "DE" to listOf("BW" to "Baden-Württemberg", "BY" to "Bayern", "BE" to "Berlin", "BB" to "Brandenburg", "HB" to "Bremen",
            "HH" to "Hamburg", "HE" to "Hessen", "MV" to "Mecklenburg-Vorpommern", "NI" to "Niedersachsen", "NW" to "Nordrhein-Westfalen",
            "RP" to "Rheinland-Pfalz", "SL" to "Saarland", "SN" to "Sachsen", "ST" to "Sachsen-Anhalt", "SH" to "Schleswig-Holstein", "TH" to "Thüringen")
            .map { "DE-${it.first}" to it.second },
        "AT" to listOf("1" to "Burgenland", "2" to "Kärnten", "3" to "Niederösterreich", "4" to "Oberösterreich", "5" to "Salzburg",
            "6" to "Steiermark", "7" to "Tirol", "8" to "Vorarlberg", "9" to "Wien").map { "AT-${it.first}" to it.second },
        "GB" to listOf("GB-ENG" to "England", "GB-WLS" to "Wales", "GB-SCT" to "Schottland", "GB-NIR" to "Nordirland"),
    )

    fun countryName(cc: String): String = Locale("", cc).getDisplayCountry(Locale.GERMAN).ifBlank { cc }
    fun allCountries(): List<String> = Locale.getISOCountries().sortedBy { countryName(it) }
    fun regionName(code: String) = REGIONS.values.flatten().firstOrNull { it.first == code }?.second ?: code

    /** Bumped when downloaded data arrives, so the calendar redraws. */
    var version by mutableIntStateOf(0)
        private set

    // ---------------------------------------------------------------- public API

    /** Everything to show for [year], filtered by the user's choices in [p]. */
    fun forYear(year: Int, p: Prefs = Store.prefs): List<Holiday> {
        val out = mutableListOf<Holiday>()
        if ("legal" in p.holKinds && p.holCountry.isNotEmpty()) out += legal(p.holCountry, p.holRegion, year)
        if ("christian" in p.holKinds) out += christian(year)
        if ("orthodox" in p.holKinds) out += orthodox(year)
        if ("jewish" in p.holKinds) out += jewish(year)
        if ("islamic" in p.holKinds) out += islamic(year)
        if ("hindu" in p.holKinds) out += hindu(year)
        if ("observance" in p.holKinds) out += observances(year, p.holCountry)
        p.holExtra.filter { it != p.holCountry }.forEach { cc -> out += legal(cc, "", year).map { it.copy(kind = "extra", name = "${it.name} ($cc)") } }
        // the same day under two kinds (e.g. Karfreitag legal + christian): keep the first
        return out.filter { it.key !in p.holHidden }
            .distinctBy { it.date to it.name.substringBefore(" (") }
            .sortedBy { it.date }
    }

    /** Map date → days, for a range of dates (used by month/week views). */
    fun between(from: LocalDate, to: LocalDate, p: Prefs = Store.prefs): Map<LocalDate, List<Holiday>> =
        (from.year..to.year).flatMap { forYear(it, p) }.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.groupBy { it.date }

    /** Public holidays (days off) of a country, with region. Offline rules, or cached online data. */
    fun legal(cc: String, region: String, year: Int): List<Holiday> =
        if (cc in OFFLINE) rules(cc, region, year).map { Holiday(it.first, it.second, "legal", cc) }
        else cachedPublic(cc, region, year)

    private val friSat = setOf(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY)
    private val satSun = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

    /** Days of the weekend in a country (most: Saturday + Sunday; much of the Middle East: Friday + Saturday). */
    fun weekend(cc: String): Set<DayOfWeek> = when (cc.uppercase()) {
        "SA", "IL", "EG", "QA", "KW", "BH", "OM", "JO", "IQ", "DZ", "LY", "SD", "YE", "SY", "BD" -> friSat
        "IR" -> setOf(DayOfWeek.FRIDAY)
        "NP" -> setOf(DayOfWeek.SATURDAY)
        else -> satSun
    }

    /** Most days the workday tools may walk (about 100 years), so big numbers can't freeze the app. */
    const val MAX_WORKDAYS = 36_500

    fun isWorkday(d: LocalDate, cc: String, region: String): Boolean =
        d.dayOfWeek !in weekend(cc) && legal(cc, region, d.year).none { it.date == d }

    fun workdays(a: LocalDate, b: LocalDate, cc: String, region: String): Int {
        val (from, to) = if (a <= b) a to b else b to a
        val off = (from.year..to.year).flatMap { legal(cc, region, it) }.map { it.date }.toSet()
        val we = weekend(cc)
        var n = 0; var d = from
        while (d <= to) { if (d.dayOfWeek !in we && d !in off) n++; d = d.plusDays(1) }
        return n
    }

    /** Holidays are looked up once per year (not per day); [days] is capped at ±[MAX_WORKDAYS]. */
    fun addWorkdays(start: LocalDate, days: Int, cc: String, region: String): LocalDate {
        val we = weekend(cc)
        val offByYear = HashMap<Int, Set<LocalDate>>()
        var d = start; var left = kotlin.math.abs(days).coerceAtMost(MAX_WORKDAYS); val step = if (days < 0) -1L else 1L
        while (left > 0) {
            d = d.plusDays(step)
            val off = offByYear.getOrPut(d.year) { legal(cc, region, d.year).map { it.date }.toSet() }
            if (d.dayOfWeek !in we && d !in off) left--
        }
        return d
    }

    // ---------------------------------------------------------------- helpers

    fun easter(y: Int): LocalDate {
        val a = y % 19; val b = y / 100; val c = y % 100; val d = b / 4; val e = b % 4
        val f = (b + 8) / 25; val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31; val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(y, month, day)
    }

    fun orthodoxEaster(y: Int): LocalDate {
        val a = y % 4; val b = y % 7; val c = y % 19
        val d = (19 * c + 15) % 30; val e = (2 * a + 4 * b - d + 34) % 7
        val month = (d + e + 114) / 31; val day = (d + e + 114) % 31 + 1
        return LocalDate.of(y, month, day).plusDays(13) // Julian → Gregorian (1900–2099)
    }

    private fun nth(y: Int, m: Int, dow: DayOfWeek, n: Int): LocalDate =
        if (n > 0) LocalDate.of(y, m, 1).with(TemporalAdjusters.dayOfWeekInMonth(n, dow))
        else LocalDate.of(y, m, 1).with(TemporalAdjusters.lastInMonth(dow))

    /** Saturday between the two dates (Midsummer, All Saints in SE/FI) */
    private fun satBetween(y: Int, m: Int, d: Int): LocalDate = LocalDate.of(y, m, d).with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY))

    private class R(val y: Int) {
        val list = mutableListOf<Pair<LocalDate, String>>()
        val e = easter(y)
        val oe = orthodoxEaster(y)
        fun f(m: Int, d: Int, n: String) { list += LocalDate.of(y, m, d) to n }
        fun e(off: Long, n: String) { list += e.plusDays(off) to n }
        fun at(d: LocalDate, n: String) { list += d to n }
        /** weekend → next Monday (or Tuesday when Monday is taken), as in GB/IE/AU */
        fun sub(m: Int, d: Int, n: String) {
            var x = LocalDate.of(y, m, d)
            while (x.dayOfWeek == DayOfWeek.SATURDAY || x.dayOfWeek == DayOfWeek.SUNDAY || list.any { it.first == x }) x = x.plusDays(1)
            list += x to n
        }
        /** US-style: Saturday → Friday, Sunday → Monday */
        fun obs(m: Int, d: Int, n: String) {
            val x = LocalDate.of(y, m, d)
            list += when (x.dayOfWeek) { DayOfWeek.SATURDAY -> x.minusDays(1); DayOfWeek.SUNDAY -> x.plusDays(1); else -> x } to n
        }
    }

    private fun rules(cc: String, region: String, y: Int): List<Pair<LocalDate, String>> {
        val r = R(y)
        val reg = region.substringAfter('-', "")
        with(r) {
            when (cc) {
                "DE" -> {
                    f(1, 1, "Neujahr")
                    if (reg in setOf("BW", "BY", "ST")) f(1, 6, "Heilige Drei Könige")
                    if (reg in setOf("BE", "MV")) f(3, 8, "Internationaler Frauentag")
                    e(-2, "Karfreitag")
                    if (reg == "BB") e(0, "Ostersonntag")
                    e(1, "Ostermontag"); f(5, 1, "Tag der Arbeit"); e(39, "Christi Himmelfahrt")
                    if (reg == "BB") e(49, "Pfingstsonntag")
                    e(50, "Pfingstmontag")
                    if (reg in setOf("BW", "BY", "HE", "NW", "RP", "SL")) e(60, "Fronleichnam")
                    if (reg == "SL") f(8, 15, "Mariä Himmelfahrt")
                    if (reg == "TH") f(9, 20, "Weltkindertag")
                    f(10, 3, "Tag der Deutschen Einheit")
                    if (reg in setOf("BB", "HB", "HH", "MV", "NI", "SN", "ST", "SH", "TH")) f(10, 31, "Reformationstag")
                    if (reg in setOf("BW", "BY", "NW", "RP", "SL")) f(11, 1, "Allerheiligen")
                    if (reg == "SN") at(LocalDate.of(y, 11, 23).with(TemporalAdjusters.previous(DayOfWeek.WEDNESDAY)), "Buß- und Bettag")
                    f(12, 25, "1. Weihnachtstag"); f(12, 26, "2. Weihnachtstag")
                }
                "AT" -> {
                    f(1, 1, "Neujahr"); f(1, 6, "Heilige Drei Könige"); e(1, "Ostermontag"); f(5, 1, "Staatsfeiertag")
                    e(39, "Christi Himmelfahrt"); e(50, "Pfingstmontag"); e(60, "Fronleichnam"); f(8, 15, "Mariä Himmelfahrt")
                    f(10, 26, "Nationalfeiertag"); f(11, 1, "Allerheiligen"); f(12, 8, "Mariä Empfängnis")
                    f(12, 25, "Christtag"); f(12, 26, "Stefanitag")
                }
                "CH" -> {
                    f(1, 1, "Neujahr"); f(1, 2, "Berchtoldstag"); e(-2, "Karfreitag"); e(1, "Ostermontag"); e(39, "Auffahrt")
                    e(50, "Pfingstmontag"); f(8, 1, "Bundesfeiertag"); f(12, 25, "Weihnachten"); f(12, 26, "Stephanstag")
                }
                "NL" -> {
                    f(1, 1, "Neujahr"); e(1, "Ostermontag")
                    LocalDate.of(y, 4, 27).let { at(if (it.dayOfWeek == DayOfWeek.SUNDAY) it.minusDays(1) else it, "Königstag") }
                    f(5, 5, "Befreiungstag"); e(39, "Christi Himmelfahrt"); e(50, "Pfingstmontag")
                    f(12, 25, "1. Weihnachtstag"); f(12, 26, "2. Weihnachtstag")
                }
                "BE" -> {
                    f(1, 1, "Neujahr"); e(1, "Ostermontag"); f(5, 1, "Tag der Arbeit"); e(39, "Christi Himmelfahrt"); e(50, "Pfingstmontag")
                    f(7, 21, "Nationalfeiertag"); f(8, 15, "Mariä Himmelfahrt"); f(11, 1, "Allerheiligen"); f(11, 11, "Waffenstillstand")
                    f(12, 25, "Weihnachten")
                }
                "LU" -> {
                    f(1, 1, "Neujahr"); e(1, "Ostermontag"); f(5, 1, "Tag der Arbeit"); f(5, 9, "Europatag"); e(39, "Christi Himmelfahrt")
                    e(50, "Pfingstmontag"); f(6, 23, "Nationalfeiertag"); f(8, 15, "Mariä Himmelfahrt"); f(11, 1, "Allerheiligen")
                    f(12, 25, "1. Weihnachtstag"); f(12, 26, "2. Weihnachtstag")
                }
                "FR" -> {
                    f(1, 1, "Neujahr"); e(1, "Ostermontag"); f(5, 1, "Tag der Arbeit"); f(5, 8, "Tag des Sieges 1945"); e(39, "Christi Himmelfahrt")
                    e(50, "Pfingstmontag"); f(7, 14, "Nationalfeiertag"); f(8, 15, "Mariä Himmelfahrt"); f(11, 1, "Allerheiligen")
                    f(11, 11, "Waffenstillstand 1918"); f(12, 25, "Weihnachten")
                }
                "IT" -> {
                    f(1, 1, "Neujahr"); f(1, 6, "Heilige Drei Könige"); e(1, "Ostermontag"); f(4, 25, "Tag der Befreiung"); f(5, 1, "Tag der Arbeit")
                    f(6, 2, "Tag der Republik"); f(8, 15, "Ferragosto"); f(11, 1, "Allerheiligen"); f(12, 8, "Mariä Empfängnis")
                    f(12, 25, "Weihnachten"); f(12, 26, "Stephanstag")
                }
                "ES" -> {
                    f(1, 1, "Neujahr"); f(1, 6, "Heilige Drei Könige"); e(-2, "Karfreitag"); f(5, 1, "Tag der Arbeit"); f(8, 15, "Mariä Himmelfahrt")
                    f(10, 12, "Nationalfeiertag"); f(11, 1, "Allerheiligen"); f(12, 6, "Tag der Verfassung"); f(12, 8, "Mariä Empfängnis")
                    f(12, 25, "Weihnachten")
                }
                "PT" -> {
                    f(1, 1, "Neujahr"); e(-2, "Karfreitag"); e(0, "Ostersonntag"); f(4, 25, "Tag der Freiheit"); f(5, 1, "Tag der Arbeit")
                    e(60, "Fronleichnam"); f(6, 10, "Portugal-Tag"); f(8, 15, "Mariä Himmelfahrt"); f(10, 5, "Tag der Republik")
                    f(11, 1, "Allerheiligen"); f(12, 1, "Unabhängigkeitstag"); f(12, 8, "Mariä Empfängnis"); f(12, 25, "Weihnachten")
                }
                "PL" -> {
                    f(1, 1, "Neujahr"); f(1, 6, "Heilige Drei Könige"); e(0, "Ostersonntag"); e(1, "Ostermontag"); f(5, 1, "Tag der Arbeit")
                    f(5, 3, "Verfassungstag"); e(49, "Pfingstsonntag"); e(60, "Fronleichnam"); f(8, 15, "Mariä Himmelfahrt")
                    f(11, 1, "Allerheiligen"); f(11, 11, "Unabhängigkeitstag"); if (y >= 2025) f(12, 24, "Heiligabend")
                    f(12, 25, "1. Weihnachtstag"); f(12, 26, "2. Weihnachtstag")
                }
                "CZ" -> {
                    f(1, 1, "Neujahr"); e(-2, "Karfreitag"); e(1, "Ostermontag"); f(5, 1, "Tag der Arbeit"); f(5, 8, "Tag der Befreiung")
                    f(7, 5, "Kyrill und Method"); f(7, 6, "Jan Hus"); f(9, 28, "Tag der Staatlichkeit"); f(10, 28, "Staatsgründung")
                    f(11, 17, "Tag des Kampfes für Freiheit"); f(12, 24, "Heiligabend"); f(12, 25, "1. Weihnachtstag"); f(12, 26, "2. Weihnachtstag")
                }
                "DK" -> {
                    f(1, 1, "Neujahr"); e(-3, "Gründonnerstag"); e(-2, "Karfreitag"); e(0, "Ostersonntag"); e(1, "Ostermontag")
                    if (y < 2024) e(26, "Store Bededag")
                    e(39, "Christi Himmelfahrt"); e(49, "Pfingstsonntag"); e(50, "Pfingstmontag"); f(6, 5, "Verfassungstag")
                    f(12, 25, "1. Weihnachtstag"); f(12, 26, "2. Weihnachtstag")
                }
                "SE" -> {
                    f(1, 1, "Neujahr"); f(1, 6, "Heilige Drei Könige"); e(-2, "Karfreitag"); e(1, "Ostermontag"); f(5, 1, "Tag der Arbeit")
                    e(39, "Christi Himmelfahrt"); f(6, 6, "Nationalfeiertag"); at(satBetween(y, 6, 20), "Mittsommertag")
                    at(satBetween(y, 10, 31), "Allerheiligen"); f(12, 25, "1. Weihnachtstag"); f(12, 26, "2. Weihnachtstag")
                }
                "NO" -> {
                    f(1, 1, "Neujahr"); e(-3, "Gründonnerstag"); e(-2, "Karfreitag"); e(1, "Ostermontag"); f(5, 1, "Tag der Arbeit")
                    f(5, 17, "Nationalfeiertag"); e(39, "Christi Himmelfahrt"); e(50, "Pfingstmontag")
                    f(12, 25, "1. Weihnachtstag"); f(12, 26, "2. Weihnachtstag")
                }
                "FI" -> {
                    f(1, 1, "Neujahr"); f(1, 6, "Heilige Drei Könige"); e(-2, "Karfreitag"); e(1, "Ostermontag"); f(5, 1, "Maifeiertag")
                    e(39, "Christi Himmelfahrt"); at(satBetween(y, 6, 20), "Mittsommertag"); at(satBetween(y, 10, 31), "Allerheiligen")
                    f(12, 6, "Unabhängigkeitstag"); f(12, 25, "1. Weihnachtstag"); f(12, 26, "2. Weihnachtstag")
                }
                "GB" -> {
                    sub(1, 1, "Neujahr")
                    if (reg == "SCT") sub(1, 2, "2. Januar")
                    if (reg == "NIR") sub(3, 17, "St. Patrick's Day")
                    e(-2, "Karfreitag"); if (reg != "SCT") e(1, "Ostermontag")
                    at(nth(y, 5, DayOfWeek.MONDAY, 1), "Early May Bank Holiday"); at(nth(y, 5, DayOfWeek.MONDAY, -1), "Spring Bank Holiday")
                    if (reg == "NIR") sub(7, 12, "Schlacht am Boyne")
                    at(if (reg == "SCT") nth(y, 8, DayOfWeek.MONDAY, 1) else nth(y, 8, DayOfWeek.MONDAY, -1), "Summer Bank Holiday")
                    if (reg == "SCT") sub(11, 30, "St. Andrew's Day")
                    sub(12, 25, "Weihnachten"); sub(12, 26, "Boxing Day")
                }
                "IE" -> {
                    sub(1, 1, "Neujahr"); if (y >= 2023) at(LocalDate.of(y, 2, 1).let { if (it.dayOfWeek == DayOfWeek.FRIDAY) it else nth(y, 2, DayOfWeek.MONDAY, 1) }, "St. Brigid's Day")
                    sub(3, 17, "St. Patrick's Day"); e(1, "Ostermontag"); at(nth(y, 5, DayOfWeek.MONDAY, 1), "May Bank Holiday")
                    at(nth(y, 6, DayOfWeek.MONDAY, 1), "June Bank Holiday"); at(nth(y, 8, DayOfWeek.MONDAY, 1), "August Bank Holiday")
                    at(nth(y, 10, DayOfWeek.MONDAY, -1), "October Bank Holiday"); sub(12, 25, "Weihnachten"); sub(12, 26, "St. Stephen's Day")
                }
                "US" -> {
                    obs(1, 1, "Neujahr"); at(nth(y, 1, DayOfWeek.MONDAY, 3), "Martin Luther King Day"); at(nth(y, 2, DayOfWeek.MONDAY, 3), "Presidents' Day")
                    at(nth(y, 5, DayOfWeek.MONDAY, -1), "Memorial Day"); if (y >= 2021) obs(6, 19, "Juneteenth"); obs(7, 4, "Unabhängigkeitstag")
                    at(nth(y, 9, DayOfWeek.MONDAY, 1), "Labor Day"); at(nth(y, 10, DayOfWeek.MONDAY, 2), "Columbus Day")
                    obs(11, 11, "Veterans Day"); at(nth(y, 11, DayOfWeek.THURSDAY, 4), "Thanksgiving"); obs(12, 25, "Weihnachten")
                }
                "CA" -> {
                    f(1, 1, "Neujahr"); e(-2, "Karfreitag"); at(LocalDate.of(y, 5, 25).with(TemporalAdjusters.previous(DayOfWeek.MONDAY)), "Victoria Day")
                    f(7, 1, "Canada Day"); at(nth(y, 9, DayOfWeek.MONDAY, 1), "Labour Day"); if (y >= 2021) f(9, 30, "Tag der Wahrheit und Versöhnung")
                    at(nth(y, 10, DayOfWeek.MONDAY, 2), "Thanksgiving"); f(11, 11, "Remembrance Day"); f(12, 25, "Weihnachten"); f(12, 26, "Boxing Day")
                }
                "AU" -> {
                    sub(1, 1, "Neujahr"); sub(1, 26, "Australia Day"); e(-2, "Karfreitag"); e(-1, "Karsamstag"); e(1, "Ostermontag")
                    f(4, 25, "Anzac Day"); at(nth(y, 6, DayOfWeek.MONDAY, 2), "King's Birthday"); sub(12, 25, "Weihnachten"); sub(12, 26, "Boxing Day")
                }
                "TR" -> {
                    f(1, 1, "Neujahr"); f(4, 23, "Tag der nationalen Souveränität"); f(5, 1, "Tag der Arbeit"); f(5, 19, "Jugend- und Sporttag")
                    f(7, 15, "Tag der Demokratie"); f(8, 30, "Tag des Sieges"); f(10, 29, "Tag der Republik")
                    islamicDates(y, 9, 1).forEach { d -> (0L..2L).forEach { at(d.plusDays(it), "Ramazan Bayramı") } }
                    islamicDates(y, 11, 10).forEach { d -> (0L..3L).forEach { at(d.plusDays(it), "Kurban Bayramı") } }
                }
                "GR" -> {
                    f(1, 1, "Neujahr"); f(1, 6, "Theophanie"); at(oe.minusDays(48), "Rosenmontag (Kathara Deftera)"); f(3, 25, "Nationalfeiertag")
                    at(oe.minusDays(2), "Karfreitag (orth.)"); at(oe.plusDays(1), "Ostermontag (orth.)"); f(5, 1, "Tag der Arbeit")
                    at(oe.plusDays(50), "Pfingstmontag (orth.)"); f(8, 15, "Mariä Entschlafung"); f(10, 28, "Ochi-Tag")
                    f(12, 25, "Weihnachten"); f(12, 26, "2. Weihnachtstag")
                }
                "HU" -> {
                    f(1, 1, "Neujahr"); f(3, 15, "Nationalfeiertag"); e(-2, "Karfreitag"); e(1, "Ostermontag"); f(5, 1, "Tag der Arbeit")
                    e(50, "Pfingstmontag"); f(8, 20, "Staatsgründung"); f(10, 23, "Nationalfeiertag 1956"); f(11, 1, "Allerheiligen")
                    f(12, 25, "1. Weihnachtstag"); f(12, 26, "2. Weihnachtstag")
                }
                "HR" -> {
                    f(1, 1, "Neujahr"); f(1, 6, "Heilige Drei Könige"); e(1, "Ostermontag"); f(5, 1, "Tag der Arbeit"); f(5, 30, "Staatsfeiertag")
                    e(60, "Fronleichnam"); f(6, 22, "Tag des antifaschistischen Kampfes"); f(8, 5, "Tag des Sieges"); f(8, 15, "Mariä Himmelfahrt")
                    f(11, 1, "Allerheiligen"); f(11, 18, "Gedenktag Vukovar"); f(12, 25, "Weihnachten"); f(12, 26, "Stephanstag")
                }
            }
        }
        return r.list.sortedBy { it.first }
    }

    private fun christian(y: Int): List<Holiday> = R(y).run {
        f(1, 6, "Heilige Drei Könige"); e(-46, "Aschermittwoch"); e(-7, "Palmsonntag"); e(-3, "Gründonnerstag"); e(-2, "Karfreitag")
        e(-1, "Karsamstag"); e(0, "Ostersonntag"); e(1, "Ostermontag"); e(39, "Christi Himmelfahrt"); e(49, "Pfingstsonntag")
        e(50, "Pfingstmontag"); e(60, "Fronleichnam"); f(8, 15, "Mariä Himmelfahrt"); at(nth(y, 10, DayOfWeek.SUNDAY, 1), "Erntedankfest")
        f(10, 31, "Reformationstag"); f(11, 1, "Allerheiligen"); f(11, 2, "Allerseelen"); f(11, 11, "St. Martin")
        val adv4 = LocalDate.of(y, 12, 24).with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY))
        at(adv4.minusWeeks(4), "Totensonntag")
        (1..4).forEach { at(adv4.minusWeeks((4 - it).toLong()), "$it. Advent") }
        f(12, 6, "Nikolaus"); f(12, 8, "Mariä Empfängnis"); f(12, 24, "Heiligabend"); f(12, 25, "1. Weihnachtstag"); f(12, 26, "2. Weihnachtstag")
        list.map { Holiday(it.first, it.second, "christian") }
    }

    private fun orthodox(y: Int): List<Holiday> = R(y).run {
        f(1, 7, "Orthodoxe Weihnachten"); f(1, 19, "Theophanie (orth.)"); at(oe.minusDays(48), "Reiner Montag (orth.)")
        at(oe.minusDays(2), "Karfreitag (orth.)"); at(oe, "Ostern (orth.)"); at(oe.plusDays(1), "Ostermontag (orth.)")
        at(oe.plusDays(39), "Himmelfahrt (orth.)"); at(oe.plusDays(49), "Pfingsten (orth.)"); f(8, 28, "Mariä Entschlafung (orth.)")
        list.map { Holiday(it.first, it.second, "orthodox") }
    }

    private fun observances(y: Int, cc: String): List<Holiday> = R(y).run {
        f(2, 14, "Valentinstag"); e(-52, "Weiberfastnacht"); e(-48, "Rosenmontag"); e(-47, "Faschingsdienstag")
        f(3, 8, "Weltfrauentag"); at(nth(y, 3, DayOfWeek.SUNDAY, -1), "Beginn der Sommerzeit"); f(4, 1, "1. April")
        when (cc) {
            "GB", "IE" -> at(e.minusWeeks(3), "Muttertag")
            "FR" -> at(e.plusDays(49).let { if (nth(y, 5, DayOfWeek.SUNDAY, -1) == it) it.plusWeeks(1) else nth(y, 5, DayOfWeek.SUNDAY, -1) }, "Muttertag")
            else -> at(nth(y, 5, DayOfWeek.SUNDAY, 2), "Muttertag")
        }
        when (cc) {
            "DE" -> e(39, "Vatertag")
            "AT" -> at(nth(y, 6, DayOfWeek.SUNDAY, 2), "Vatertag")
            "IT", "ES", "PT" -> f(3, 19, "Vatertag")
            else -> at(nth(y, 6, DayOfWeek.SUNDAY, 3), "Vatertag")
        }
        f(6, 1, "Kindertag"); f(9, 20, "Weltkindertag"); f(10, 31, "Halloween"); at(nth(y, 10, DayOfWeek.SUNDAY, -1), "Ende der Sommerzeit")
        f(11, 11, "Beginn der Karnevalssession"); f(12, 31, "Silvester")
        list.map { Holiday(it.first, it.second, "observance") }
    }

    // ---------------------------------------------------------------- lunar calendars (ICU, offline)

    private fun icuDate(cal: android.icu.util.Calendar): LocalDate =
        java.time.Instant.ofEpochMilli(cal.timeInMillis).atZone(ZoneId.systemDefault()).toLocalDate()

    /** Gregorian dates in year [y] of the islamic day month/day (0-based month, Umm al-Qura). */
    fun islamicDates(y: Int, month: Int, day: Int): List<LocalDate> = runCatching {
        val base = ((y - 622) * 33) / 32
        (base - 1..base + 2).mapNotNull { iy ->
            val c = android.icu.util.IslamicCalendar()
            c.calculationType = android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
            c.clear(); c.set(iy, month, day); c.set(android.icu.util.Calendar.HOUR_OF_DAY, 12)
            icuDate(c).takeIf { it.year == y }
        }
    }.getOrDefault(emptyList())

    private fun hebrew(y: Int, month: Int, day: Int): List<LocalDate> = runCatching {
        (y + 3759..y + 3761).mapNotNull { hy ->
            val c = android.icu.util.HebrewCalendar()
            c.clear(); c.set(hy, month, day); c.set(android.icu.util.Calendar.HOUR_OF_DAY, 12)
            icuDate(c).takeIf { it.year == y }
        }
    }.getOrDefault(emptyList())

    private fun jewish(y: Int): List<Holiday> {
        val H = android.icu.util.HebrewCalendar.TISHRI
        val days = listOf(
            Triple(H, 1, "Rosch ha-Schana"), Triple(H, 10, "Jom Kippur"), Triple(H, 15, "Sukkot"), Triple(H, 22, "Schemini Azeret"),
            Triple(H, 23, "Simchat Tora"), Triple(android.icu.util.HebrewCalendar.KISLEV, 25, "Chanukka (1. Tag)"),
            Triple(android.icu.util.HebrewCalendar.SHEVAT, 15, "Tu biSchevat"), Triple(android.icu.util.HebrewCalendar.ADAR, 14, "Purim"),
            Triple(android.icu.util.HebrewCalendar.NISAN, 15, "Pessach"), Triple(android.icu.util.HebrewCalendar.NISAN, 22, "Pessach (letzter Tag)"),
            Triple(android.icu.util.HebrewCalendar.IYAR, 18, "Lag baOmer"), Triple(android.icu.util.HebrewCalendar.SIVAN, 6, "Schawuot"),
            Triple(android.icu.util.HebrewCalendar.AV, 9, "Tischa beAv"),
        )
        val out = days.flatMap { (m, d, n) -> hebrew(y, m, d).map { Holiday(it, n, "jewish") } }.toMutableList()
        // last day of Chanukka (8 days); it may fall into the next Gregorian year, so look at last year's start too
        (hebrew(y, android.icu.util.HebrewCalendar.KISLEV, 25) + hebrew(y - 1, android.icu.util.HebrewCalendar.KISLEV, 25))
            .map { it.plusDays(7) }.filter { it.year == y }.forEach { out += Holiday(it, "Chanukka (8. Tag)", "jewish") }
        return out
    }

    private fun islamic(y: Int): List<Holiday> = listOf(
        Triple(0, 1, "Islamisches Neujahr"), Triple(0, 10, "Aschura"), Triple(2, 12, "Maulid an-Nabi"), Triple(6, 27, "Isra und Miradsch"),
        Triple(8, 1, "Beginn des Ramadan"), Triple(8, 27, "Laylat al-Qadr"), Triple(9, 1, "Eid al-Fitr (Zuckerfest)"),
        Triple(11, 9, "Tag von Arafat"), Triple(11, 10, "Eid al-Adha (Opferfest)"),
    ).flatMap { (m, d, n) -> islamicDates(y, m, d).map { Holiday(it, n, "islamic") } }

    /** Hindu festivals follow a lunisolar calendar; dates from published tables (India). */
    private val HINDU = mapOf(
        "Holi" to listOf("2024-03-25", "2025-03-14", "2026-03-04", "2027-03-22", "2028-03-11", "2029-03-01", "2030-03-20"),
        "Diwali" to listOf("2024-11-01", "2025-10-20", "2026-11-08", "2027-10-29", "2028-10-17", "2029-11-05", "2030-10-26",
            "2031-11-14", "2032-11-02", "2033-10-22", "2034-11-10", "2035-10-30"),
    )

    private fun hindu(y: Int): List<Holiday> = HINDU.flatMap { (n, l) -> l.map(LocalDate::parse).filter { it.year == y }.map { Holiday(it, n, "hindu") } }

    // ---------------------------------------------------------------- optional online data (off by default)

    private val http by lazy { OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build() }
    private val loading = mutableSetOf<String>()
    private fun cacheDir() = File(Store.app.filesDir, "holcache").apply { mkdirs() }

    private fun cachedPublic(cc: String, region: String, y: Int): List<Holiday> {
        val f = File(cacheDir(), "pub-$cc-$y.json")
        if (!f.exists()) return emptyList()
        return runCatching {
            val a = JSONArray(f.readText())
            (0 until a.length()).map { a.getJSONObject(it) }.filter { o ->
                o.optBoolean("global", true) || region.isEmpty() || o.optJSONArray("counties")?.let { c -> (0 until c.length()).any { c.getString(it) == region } } == true
            }.map { Holiday(LocalDate.parse(it.getString("date")), it.optString("localName").ifBlank { it.optString("name") }, "legal", cc) }
        }.getOrDefault(emptyList())
    }

    /** School holidays as (from, to, name). Only from the cache; [ensure] downloads them when the user switched them on. */
    fun school(y: Int, p: Prefs = Store.prefs): List<Triple<LocalDate, LocalDate, String>> {
        if (!p.schoolHol) return emptyList()
        val f = File(cacheDir(), "school-${p.holCountry}-${p.holRegion}-$y.json")
        if (!f.exists()) return emptyList()
        return runCatching {
            val a = JSONArray(f.readText())
            (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
                val names = o.optJSONArray("name")
                val name = names?.let { n -> (0 until n.length()).map { n.getJSONObject(it) }.let { l -> (l.firstOrNull { it.optString("language") == "DE" } ?: l.firstOrNull())?.optString("text") } } ?: "Ferien"
                Triple(LocalDate.parse(o.getString("startDate")), LocalDate.parse(o.getString("endDate")), name)
            }
        }.getOrDefault(emptyList())
    }

    /** Downloads what the user switched on and is missing for [years]. Never runs when nothing online is switched on. */
    fun ensure(ctx: Context, scope: CoroutineScope, years: IntRange, p: Prefs = Store.prefs) {
        val jobs = mutableListOf<Pair<String, String>>()
        // countries without offline rules only when "Feiertage für weitere Länder laden" is on (Online-Funktionen)
        val countries = if (!p.holOnline) emptyList()
            else (listOf(p.holCountry).filter { "legal" in p.holKinds } + p.holExtra).filter { it.isNotEmpty() && it !in OFFLINE }.distinct()
        for (y in years) {
            countries.forEach { cc -> jobs += "pub-$cc-$y.json" to "https://date.nager.at/api/v3/PublicHolidays/$y/$cc" }
            if (p.schoolHol && p.holCountry.isNotEmpty()) {
                val sub = if (p.holRegion.isNotEmpty()) "&subdivisionCode=${p.holRegion}" else ""
                jobs += "school-${p.holCountry}-${p.holRegion}-$y.json" to
                    "https://openholidaysapi.org/SchoolHolidays?countryIsoCode=${p.holCountry}&languageIsoCode=DE&validFrom=$y-01-01&validTo=$y-12-31$sub"
            }
        }
        val todo = jobs.filter { (name, _) -> !File(cacheDir(), name).exists() && synchronized(loading) { loading.add(name) } }
        if (todo.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            var got = false
            todo.forEach { (name, url) ->
                runCatching {
                    http.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { r ->
                        val body = r.body?.string().orEmpty()
                        if (r.isSuccessful && body.trimStart().startsWith("[")) { File(cacheDir(), name).writeText(body); got = true }
                    }
                }
                synchronized(loading) { loading.remove(name) }
            }
            if (got) launch(Dispatchers.Main) { version++ }
        }
    }

    fun clearCache() { cacheDir().listFiles()?.forEach { it.delete() }; version++ }
}
