package com.multiapp.data

import java.time.LocalDate

/** Reads total, shop and date from the text of a scanned receipt or bill (long-run 15A). Pure, unit-tested. */
object Receipt {
    class Info(
        /** in cents */ val total: Long, val currency: String?, val shop: String, val date: LocalDate?, val category: String,
        /** the total stood next to „Summe“ or the like, not just the biggest number */ val sure: Boolean,
    )

    /** One read piece of text with its place on the page. */
    class Piece(val text: String, val left: Int, val top: Int, val bottom: Int)

    /**
     * The text recognition returns columns; a receipt is read in rows. Pieces at the same height become one row, from
     * left to right, so „SUMME“ and „7,67“ are together again.
     */
    fun rows(all: List<Piece>): List<String> {
        val rows = mutableListOf<MutableList<Piece>>()
        all.sortedBy { (it.top + it.bottom) / 2 }.forEach { p ->
            val mid = (p.top + p.bottom) / 2
            val r = rows.lastOrNull()?.takeIf { r -> val l = r.last(); val h = minOf(l.bottom - l.top, p.bottom - p.top).coerceAtLeast(1); mid - (l.top + l.bottom) / 2 < h * 0.55 }
            if (r != null) r += p else rows += mutableListOf(p)
        }
        return rows.map { r -> r.sortedBy { it.left }.joinToString(" ") { it.text } }
    }

    private val amount = Regex("""(?<![\d.,])(\d{1,3}(?:[.,' ]\d{3})+|\d{1,6})\s?[.,]\s?(\d{2})(?![\d%]|[.,]\d| ?%)""")
    private val words = listOf(
        // strongest first
        Regex("""zu zahlen|zahlbetrag|gesamtbetrag|gesamtsumme|rechnungsbetrag|endbetrag|endsumme|grand total|amount due|total due|total ttc|net à payer|à payer|totale complessivo|importe total""", RegexOption.IGNORE_CASE),
        Regex("""\bsumme\b|\btotal\b|\btotale\b|\bgesamt\b|\bsuma\b|\btotaal\b|\bcelkem\b|\btoplam\b""", RegexOption.IGNORE_CASE),
        Regex("""\bbetrag\b|\bec-?(karte|cash|zahlung)|girocard|\bkartenzahlung\b|\bamount\b|\bvisa\b|mastercard""", RegexOption.IGNORE_CASE),
    )
    private val not = Regex("""zwischen|sub-?total|mwst|ust\b|u\.st|steuer|\bvat\b|\btax\b|\btva\b|\biva\b|netto\b(?!\s*marken)|rückgeld|zurück|gegeben|\bbar\b|change|\bcash\b|rabatt|gespart|ersparnis|punkte|coupon|pfand|discount|saldo""", RegexOption.IGNORE_CASE)

    private fun amounts(row: String): List<Long> = amount.findAll(row).mapNotNull { m ->
        (m.groupValues[1].filter { it.isDigit() } + m.groupValues[2]).toLongOrNull()
    }.filter { it in 1..99_999_999 }.toList()

    private val cur = listOf("€" to "EUR", "EUR" to "EUR", "CHF" to "CHF", "£" to "GBP", "GBP" to "GBP", "zł" to "PLN", "PLN" to "PLN", "Kč" to "CZK", "CZK" to "CZK", "₺" to "TRY", "US$" to "USD", "$" to "USD", "USD" to "USD",
        "SEK" to "SEK", "NOK" to "NOK", "DKK" to "DKK", "HUF" to "HUF", "RON" to "RON", "¥" to "JPY")

    fun parse(rows: List<String>, today: LocalDate): Info? {
        if (rows.isEmpty()) return null
        var total: Long? = null
        for (w in words) {
            val hits = rows.indices.filter { w.containsMatchIn(rows[it]) && !not.containsMatchIn(rows[it]) }
            // the number is in the same row, or alone in the next one
            total = hits.mapNotNull { i -> amounts(rows[i]).maxOrNull() ?: rows.getOrNull(i + 1)?.takeIf { r -> r.count { it.isLetter() } <= 4 && !not.containsMatchIn(r) }?.let { amounts(it).maxOrNull() } }.maxOrNull()
            if (total != null) break
        }
        val sure = total != null
        val seen = rows.sumOf { amounts(it).size }
        val billy = rows.any { Regex("""kassenbon|quittung|beleg|\bbon\b|rechnung|receipt|invoice|\bkasse\b|mwst|\bvat\b""", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        if (total == null) {
            // only something that looks like a receipt: a letter with one amount in it is none
            if (!billy || seen < 2) return null
            total = rows.filter { !not.containsMatchIn(it) }.flatMap(::amounts).maxOrNull() ?: return null
        } else if (!billy && seen < 2) return null
        val shop = shopOf(rows)
        val c = cur.firstOrNull { (k, _) -> rows.any { r -> if (k.length == 3 && k.all { it.isLetter() }) Regex("\\b$k\\b").containsMatchIn(r) else k in r } }?.second
        return Info(total, c, shop.first, dateOf(rows, today), shop.second ?: guess(rows), sure)
    }

    private val dates = listOf(
        Regex("""(?<!\d)(\d{1,2})[./-]\s?(\d{1,2})[./-]\s?(20\d{2}|\d{2})(?!\d)""") to { m: MatchResult -> Triple(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()) },
        Regex("""(?<!\d)(20\d{2})-(\d{2})-(\d{2})(?!\d)""") to { m: MatchResult -> Triple(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) },
    )
    private fun dateOf(rows: List<String>, today: LocalDate): LocalDate? = rows.asSequence().flatMap { r -> dates.asSequence().flatMap { (rx, f) -> rx.findAll(r).map { f(it) } } }
        .mapNotNull { (y, m, d) -> val yy = if (y < 100) 2000 + y else y; runCatching { LocalDate.of(yy, m, d) }.getOrElse { runCatching { LocalDate.of(yy, d, m) }.getOrNull() } }
        .firstOrNull { !it.isAfter(today) && it.isAfter(today.minusYears(10)) }

    const val FOOD = "Lebensmittel"; const val HOME = "Haushalt"; const val OUT = "Essen gehen"; const val CAR = "Auto und Bahn"
    const val HEALTH = "Gesundheit"; const val CLOTHES = "Kleidung"; const val FUN = "Freizeit"; const val FLAT = "Wohnen"; const val TECH = "Technik"; const val OTHER = "Sonstiges"
    val CATEGORIES = listOf(FOOD, HOME, OUT, CAR, HEALTH, CLOTHES, FUN, FLAT, TECH, OTHER)

    /** Shops as they print their name; the first that appears near the top wins. */
    private val shops: List<Pair<String, String>> = listOf(
        FOOD to "REWE,EDEKA,ALDI,LIDL,PENNY,Netto Marken-Discount,Kaufland,NORMA,tegut,Globus,Alnatura,denns,Marktkauf,famila,HIT,Coop,Migros,Denner,Volg,SPAR,BILLA,HOFER,MPREIS,Carrefour,Auchan,Intermarché,E.Leclerc,Monoprix,Tesco,Sainsbury's,ASDA,Waitrose,Walmart,Costco,Whole Foods,Trader Joe's,Mercadona,Albert Heijn,Jumbo,Biedronka,Żabka,Esselunga,Conad",
        HOME to "dm-drogerie,dm drogerie,ROSSMANN,Müller,BUDNI,TEDi,Woolworth,Action,KiK,Flying Tiger,NANU-NANA",
        CAR to "Shell,ARAL,ESSO,JET Tankstelle,JET,TotalEnergies,AVIA,STAR Tankstelle,HEM,OMV,Agip,ENI,Deutsche Bahn,DB Fernverkehr,FlixBus,Uber,BVG,HVV,MVG,ÖBB,SBB",
        OUT to "McDonald's,McDonald’s,Burger King,Subway,KFC,Starbucks,Vapiano,Nordsee,BackWerk,Domino's,Pizza Hut,L'Osteria,Dean & David",
        HEALTH to "Apotheke,Fielmann,Apollo-Optik,Sanitätshaus",
        CLOTHES to "H&M,C&A,ZARA,Primark,Deichmann,Peek & Cloppenburg,ESPRIT,s.Oliver,Jack & Jones,New Yorker,Snipes,Foot Locker,TK Maxx,Uniqlo",
        FLAT to "IKEA,OBI,BAUHAUS,HORNBACH,toom,hagebau,JYSK,Poco,XXXLutz,Höffner,ROLLER,Dehner",
        TECH to "MediaMarkt,Media Markt,SATURN,expert,EURONICS,Conrad,Apple Store,GameStop,notebooksbilliger",
        FUN to "Decathlon,INTERSPORT,Thalia,Hugendubel,CinemaxX,Cinestar,UCI,Smyths,Fressnapf",
    ).flatMap { (c, l) -> l.split(',').map { it to c } }

    private fun shopOf(rows: List<String>): Pair<String, String?> {
        // the name is at the top; further down the same words can be goods or payment texts
        val top = rows.take(8)
        for (r in top) for ((n, c) in shops) {
            // short names only as printed („dm“, „HIT“, „JET“): lower case they are ordinary words
            val rx = if (n.length <= 4) Regex("(?<![\\p{L}\\d])" + Regex.escape(n) + "(?![\\p{L}\\d])") else Regex("(?<![\\p{L}])" + Regex.escape(n) + "(?!\\p{Ll})", RegexOption.IGNORE_CASE)
            if (rx.containsMatchIn(r)) return (if (n == "Apotheke") r.trim().take(40) else n.substringBefore(" Tankstelle")) to c
        }
        val first = top.firstOrNull { r -> r.count { it.isLetter() } >= 4 && r.count { it.isLetter() } > r.count { it.isDigit() } * 2 && !Regex("""kassenbon|quittung|beleg|rechnung|willkommen|welcome|receipt|kundenbeleg|tel\b|www\.|str(\.|aße)""", RegexOption.IGNORE_CASE).containsMatchIn(r) }
        return first.orEmpty().trim().trim('*', '-', '=', '#', ' ').take(40) to null
    }

    private val hints = listOf(CAR to "diesel|super e|benzin|kraftstoff|zapfsäule|liter|parken|parkhaus|fahrkarte|ticket nr", OUT to "restaurant|pizzeria|bistro|café|cafe |imbiss|trinkgeld|bedienung|tisch |bäckerei|gasthaus|bar &|kebap",
        HEALTH to "apotheke|arznei|zuzahlung|praxis|optik", FOOD to "supermarkt|lebensmittel|milch|brot|bananen|joghurt|käse", FUN to "kino|museum|eintritt|theater|buchhandlung",
        FLAT to "baumarkt|möbel|garten", CLOTHES to "schuhe|mode|jeans|t-shirt", TECH to "elektronik|usb|akku", HOME to "drogerie|shampoo|waschmittel|zahnpasta")
        .map { (c, w) -> c to Regex(w, RegexOption.IGNORE_CASE) }

    /** The category whose words appear in most rows. */
    private fun guess(rows: List<String>): String = hints.map { (c, r) -> c to rows.count { r.containsMatchIn(it) } }.filter { it.second > 0 }.maxByOrNull { it.second }?.first ?: OTHER

    fun categoryFor(shop: String): String? = shops.firstOrNull { it.first.equals(shop.trim(), true) }?.second
}
