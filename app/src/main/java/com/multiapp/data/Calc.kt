package com.multiapp.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/** Small expression evaluator for the calculator keypad (German comma decimals). */
object Calc {
    private val fmt = DecimalFormat("#,##0.##########", DecimalFormatSymbols(Locale.GERMANY))

    private val mant = DecimalFormat("0.#########", DecimalFormatSymbols(Locale.GERMANY))

    /** German format; very large or tiny numbers as "1,5E20" which [eval] reads back. */
    fun format(v: Double): String {
        if (v.isNaN() || v.isInfinite()) return "Fehler"
        if (abs(v) >= 1e15 || (abs(v) < 1e-9 && v != 0.0)) {
            var e = kotlin.math.floor(kotlin.math.log10(abs(v))).toInt()
            var m = v / 10.0.pow(e)
            if (abs(m) >= 9.9999999995) { m /= 10; e++ }
            return mant.format(m) + "E" + e
        }
        // round away binary noise like 0.1+0.2 = 0.30000000000000004
        return fmt.format(java.math.BigDecimal(v).round(java.math.MathContext(15)).toDouble())
    }

    /** Result for the calculator display: rounded to the decimals set in Einstellungen › Rechner. */
    fun result(v: Double): String {
        val d = Store.look.decimals
        if (d <= 0 || v.isNaN() || v.isInfinite() || abs(v) >= 1e15) return format(v)
        return format(java.math.BigDecimal.valueOf(v).setScale(d, java.math.RoundingMode.HALF_UP).toDouble())
    }

    /** Swaps "," and "." for showing when the decimal point is set to "." (input and storage stay German). */
    fun show(s: String): String =
        if (!Store.look.decimalPoint) s else s.map { when (it) { ',' -> '.'; '.' -> ','; else -> it } }.joinToString("")

    /** Returns null if the expression is incomplete or invalid. [deg]: trig functions take degrees. */
    fun eval(expr: String, deg: Boolean = true): Double? {
        if (expr.isBlank()) return null
        return runCatching { Parser(expr.replace(".", "").replace(',', '.'), deg).parse() }.getOrNull()
            ?.takeIf { !it.isNaN() && !it.isInfinite() }
    }

    private class Parser(val s: String, val deg: Boolean = true) {
        var p = 0
        fun parse(): Double {
            val v = expr()
            if (p < s.length) error("rest")
            return v
        }

        private fun peek() = if (p < s.length) s[p] else '\u0000'

        private fun expr(): Double {
            var v = term()
            while (true) {
                when (peek()) {
                    '+' -> { p++; v += percentOf(v, term()) }
                    '−', '-' -> { p++; v -= percentOf(v, term()) }
                    else -> return v
                }
            }
        }

        private var lastPercent = false
        /** "200 + 10%" = 220 like on a pocket calculator: a lone percent term is a share of the left side. */
        private var termIsPercent = false
        private fun percentOf(base: Double, t: Double): Double = if (termIsPercent) base * t else t

        private fun term(): Double {
            var v = power()
            var single = true
            val pct = lastPercent
            while (true) {
                when (peek()) {
                    '×', '*' -> { p++; single = false; v *= power() }
                    '÷', '/' -> { p++; single = false; v /= power() }
                    else -> { termIsPercent = single && pct; return v }
                }
            }
        }

        private fun power(): Double {
            val b = unary()
            if (peek() == '^') { p++; return b.pow(power()) }
            return b
        }

        private fun unary(): Double {
            if (peek() == '−' || peek() == '-') { p++; return -unary() }
            if (peek() == '√') { p++; return sqrt(unary()) }
            func()?.let { return it }
            return postfix()
        }

        private val funcs = listOf("asin", "acos", "atan", "sin", "cos", "tan", "ln", "log")

        /** sin, cos, tan (and inverses), ln and log; the argument may be written with or without brackets. */
        private fun func(): Double? {
            val name = funcs.firstOrNull { s.startsWith(it, p) } ?: return null
            p += name.length
            val a = unary()
            val r = Math.toRadians(1.0).let { if (deg) it else 1.0 }
            fun clean(x: Double) = if (abs(x) < 1e-12) 0.0 else x
            val v = when (name) {
                "sin" -> clean(kotlin.math.sin(a * r))
                "cos" -> clean(kotlin.math.cos(a * r))
                "tan" -> { val c = clean(kotlin.math.cos(a * r)); if (c == 0.0) error("tan") else clean(kotlin.math.tan(a * r)) }
                "asin" -> kotlin.math.asin(a) / r
                "acos" -> kotlin.math.acos(a) / r
                "atan" -> kotlin.math.atan(a) / r
                "ln" -> kotlin.math.ln(a)
                else -> kotlin.math.log10(a)
            }
            lastPercent = false
            return v
        }

        private fun postfix(): Double {
            var v = atom()
            lastPercent = false
            while (peek() == '%' || peek() == '!') {
                if (peek() == '%') { v /= 100; lastPercent = true } else v = fact(v)
                p++
            }
            return v
        }

        private fun fact(n: Double): Double {
            if (n < 0 || n != Math.floor(n) || n > 170) error("fact")
            var r = 1.0
            for (i in 2..n.toInt()) r *= i
            return r
        }

        private fun atom(): Double {
            val c = peek()
            if (c == '(') {
                p++
                val v = expr()
                if (peek() == ')') p++ // tolerate missing close paren
                return implicitMul(v)
            }
            if (c == 'π') { p++; return implicitMul(PI) }
            if (c == 'e') { p++; return implicitMul(Math.E) }
            val st = p
            while (p < s.length && (s[p].isDigit() || s[p] == '.')) p++
            if (st == p) error("num")
            // exponent written by format(): 1.5E20, 2E-12
            if (peek() == 'E') {
                p++
                if (peek() == '-' || peek() == '−' || peek() == '+') p++
                while (p < s.length && s[p].isDigit()) p++
            }
            return implicitMul(s.substring(st, p).replace('−', '-').toDouble())
        }

        private fun implicitMul(v: Double): Double =
            if (peek() == '(' || peek() == 'π' || peek() == '√' || funcs.any { s.startsWith(it, p) }) v * atomOrUnary() else v

        private fun atomOrUnary(): Double = if (peek() == '√') { p++; sqrt(unary()) } else func() ?: atom()
    }
}

// ---------------- unit converter ----------------

class ConvUnit(val name: String, val symbol: String, val toBase: (Double) -> Double, val fromBase: (Double) -> Double) {
    constructor(name: String, symbol: String, factor: Double) : this(name, symbol, { it * factor }, { it / factor })
}

class ConvCategory(val name: String, val units: List<ConvUnit>)

object Units {
    val categories: List<ConvCategory> = listOf(
        ConvCategory("Länge", listOf(
            ConvUnit("Millimeter", "mm", 0.001), ConvUnit("Zentimeter", "cm", 0.01), ConvUnit("Meter", "m", 1.0),
            ConvUnit("Kilometer", "km", 1000.0), ConvUnit("Zoll", "in", 0.0254), ConvUnit("Fuß", "ft", 0.3048),
            ConvUnit("Yard", "yd", 0.9144), ConvUnit("Meile", "mi", 1609.344), ConvUnit("Seemeile", "sm", 1852.0),
        )),
        ConvCategory("Fläche", listOf(
            ConvUnit("Quadratzentimeter", "cm²", 1e-4), ConvUnit("Quadratmeter", "m²", 1.0), ConvUnit("Ar", "a", 100.0),
            ConvUnit("Hektar", "ha", 1e4), ConvUnit("Quadratkilometer", "km²", 1e6), ConvUnit("Quadratfuß", "ft²", 0.09290304),
            ConvUnit("Acre", "ac", 4046.8564224), ConvUnit("Quadratmeile", "mi²", 2589988.110336),
        )),
        ConvCategory("Volumen", listOf(
            ConvUnit("Milliliter", "ml", 0.001), ConvUnit("Zentiliter", "cl", 0.01), ConvUnit("Liter", "l", 1.0),
            ConvUnit("Kubikmeter", "m³", 1000.0), ConvUnit("Teelöffel", "TL", 0.005), ConvUnit("Esslöffel", "EL", 0.015),
            ConvUnit("Tasse (US)", "cup", 0.2365882365), ConvUnit("Flüssigunze (US)", "fl oz", 0.0295735295625),
            ConvUnit("Gallone (US)", "gal", 3.785411784), ConvUnit("Gallone (UK)", "gal UK", 4.54609),
        )),
        ConvCategory("Gewicht", listOf(
            ConvUnit("Milligramm", "mg", 1e-6), ConvUnit("Gramm", "g", 0.001), ConvUnit("Kilogramm", "kg", 1.0),
            ConvUnit("Tonne", "t", 1000.0), ConvUnit("Unze", "oz", 0.028349523125), ConvUnit("Pfund (lb)", "lb", 0.45359237),
            ConvUnit("Stone", "st", 6.35029318),
        )),
        ConvCategory("Temperatur", listOf(
            ConvUnit("Celsius", "°C", { it }, { it }),
            ConvUnit("Fahrenheit", "°F", { (it - 32) * 5 / 9 }, { it * 9 / 5 + 32 }),
            ConvUnit("Kelvin", "K", { it - 273.15 }, { it + 273.15 }),
        )),
        ConvCategory("Geschwindigkeit", listOf(
            ConvUnit("Kilometer pro Stunde", "km/h", 1 / 3.6), ConvUnit("Meter pro Sekunde", "m/s", 1.0),
            ConvUnit("Meilen pro Stunde", "mph", 0.44704), ConvUnit("Knoten", "kn", 1852.0 / 3600), ConvUnit("Fuß pro Sekunde", "ft/s", 0.3048),
        )),
        ConvCategory("Zeit", listOf(
            ConvUnit("Millisekunde", "ms", 0.001), ConvUnit("Sekunde", "s", 1.0), ConvUnit("Minute", "min", 60.0),
            ConvUnit("Stunde", "h", 3600.0), ConvUnit("Tag", "d", 86400.0), ConvUnit("Woche", "Wo.", 604800.0),
            ConvUnit("Monat", "Mon.", 2629746.0), ConvUnit("Jahr", "J.", 31556952.0),
        )),
        ConvCategory("Daten", listOf(
            ConvUnit("Bit", "bit", 0.125), ConvUnit("Byte", "B", 1.0), ConvUnit("Kilobyte", "KB", 1e3), ConvUnit("Megabyte", "MB", 1e6),
            ConvUnit("Gigabyte", "GB", 1e9), ConvUnit("Terabyte", "TB", 1e12), ConvUnit("Kibibyte", "KiB", 1024.0),
            ConvUnit("Mebibyte", "MiB", 1048576.0), ConvUnit("Gibibyte", "GiB", 1073741824.0), ConvUnit("Tebibyte", "TiB", 1099511627776.0),
        )),
        ConvCategory("Energie", listOf(
            ConvUnit("Joule", "J", 1.0), ConvUnit("Kilojoule", "kJ", 1000.0), ConvUnit("Kalorie", "cal", 4.184),
            ConvUnit("Kilokalorie", "kcal", 4184.0), ConvUnit("Wattstunde", "Wh", 3600.0), ConvUnit("Kilowattstunde", "kWh", 3.6e6),
            ConvUnit("Elektronvolt", "eV", 1.602176634e-19), ConvUnit("BTU", "BTU", 1055.05585262),
        )),
        ConvCategory("Leistung", listOf(
            ConvUnit("Watt", "W", 1.0), ConvUnit("Kilowatt", "kW", 1000.0), ConvUnit("Pferdestärke", "PS", 735.49875),
            ConvUnit("Horsepower", "hp", 745.69987158227022),
        )),
        ConvCategory("Druck", listOf(
            ConvUnit("Pascal", "Pa", 1.0), ConvUnit("Hektopascal", "hPa", 100.0), ConvUnit("Kilopascal", "kPa", 1000.0),
            ConvUnit("Bar", "bar", 1e5), ConvUnit("Atmosphäre", "atm", 101325.0), ConvUnit("PSI", "psi", 6894.757293168),
            ConvUnit("Millimeter Quecksilber", "mmHg", 133.322387415),
        )),
        ConvCategory("Kraft", listOf(
            ConvUnit("Newton", "N", 1.0), ConvUnit("Kilonewton", "kN", 1000.0), ConvUnit("Kilopond", "kp", 9.80665),
            ConvUnit("Pound-force", "lbf", 4.4482216152605), ConvUnit("Dyn", "dyn", 1e-5),
        )),
        ConvCategory("Kraftstoff", listOf(
            ConvUnit("Liter pro 100 km", "l/100 km", { if (it == 0.0) 0.0 else 100 / it }, { if (it == 0.0) 0.0 else 100 / it }),
            ConvUnit("Kilometer pro Liter", "km/l", 1.0),
            ConvUnit("Meilen pro Gallone (US)", "mpg", 0.425143707),
            ConvUnit("Meilen pro Gallone (UK)", "mpg UK", 0.354006189),
        )),
        ConvCategory("Winkel", listOf(
            ConvUnit("Grad", "°", PI / 180), ConvUnit("Radiant", "rad", 1.0), ConvUnit("Gon", "gon", PI / 200),
            ConvUnit("Bogenminute", "′", PI / 10800), ConvUnit("Bogensekunde", "″", PI / 648000), ConvUnit("Milliradiant", "mrad", 0.001),
        )),
    )

    val currencyNames = mapOf(
        "EUR" to "Euro", "USD" to "US-Dollar", "CHF" to "Schweizer Franken", "GBP" to "Britisches Pfund",
        "JPY" to "Japanischer Yen", "PLN" to "Polnischer Złoty", "CZK" to "Tschechische Krone", "SEK" to "Schwedische Krone",
        "NOK" to "Norwegische Krone", "DKK" to "Dänische Krone", "HUF" to "Ungarischer Forint", "TRY" to "Türkische Lira",
        "CNY" to "Chinesischer Renminbi", "AUD" to "Australischer Dollar", "CAD" to "Kanadischer Dollar", "RON" to "Rumänischer Leu",
        "BGN" to "Bulgarischer Lew", "ISK" to "Isländische Krone", "HKD" to "Hongkong-Dollar", "INR" to "Indische Rupie",
        "KRW" to "Südkoreanischer Won", "MXN" to "Mexikanischer Peso", "BRL" to "Brasilianischer Real", "ZAR" to "Südafrikanischer Rand",
        "THB" to "Thailändischer Baht", "SGD" to "Singapur-Dollar", "NZD" to "Neuseeland-Dollar", "ILS" to "Israelischer Schekel",
        "IDR" to "Indonesische Rupiah", "MYR" to "Malaysischer Ringgit", "PHP" to "Philippinischer Peso",
    )

    /** Euro reference rates of the European Central Bank. Runs on a background thread. */
    fun fetchEcb(): Pair<String, Map<String, Double>>? = runCatching {
        val c = URL("https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml").openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 10000
        c.inputStream.use { ins ->
            val x = Xml.newPullParser()
            x.setInput(ins, "UTF-8")
            var date = ""
            val m = mutableMapOf("EUR" to 1.0)
            while (x.next() != XmlPullParser.END_DOCUMENT) {
                if (x.eventType == XmlPullParser.START_TAG && x.name == "Cube") {
                    x.getAttributeValue(null, "time")?.let { date = it }
                    val cur = x.getAttributeValue(null, "currency")
                    val rate = x.getAttributeValue(null, "rate")
                    if (cur != null && rate != null) m[cur] = rate.toDouble()
                }
            }
            if (m.size < 2) null else date to m
        }
    }.getOrNull()
}
