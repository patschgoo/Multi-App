package com.multiapp.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode
import java.net.HttpURLConnection
import java.net.URL
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow

/**
 * Expression evaluator for the calculator keypad (German comma decimals).
 * + − × ÷ % work in exact decimals (34 digits, like a desk calculator, no 0,30000000000000004);
 * sin, ln and other functions go through Double and are rounded to 15 digits.
 */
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

    /** Outcome of a calculation: a value, a clear mistake with a short German reason, or an unfinished input. */
    sealed class Out {
        data class Ok(val v: BigDecimal) : Out()
        data class Bad(val why: String) : Out()
        data object Open : Out()
    }

    private class Mistake(why: String) : Exception(why)

    private val MC = MathContext(34, RoundingMode.HALF_EVEN)
    private val BIG = BigDecimal("1E10000")
    private val PI_D = BigDecimal("3.141592653589793238462643383279503")
    private val E_D = BigDecimal("2.718281828459045235360287471352662")

    /** Calculates [expr] (German, with or without thousands dots). [deg]: trig functions take degrees. */
    fun calc(expr: String, deg: Boolean = true): Out {
        if (expr.isBlank()) return Out.Open
        return try {
            val v = Parser(expr.replace(".", "").replace(',', '.'), deg).parse()
            if (v.abs() > BIG) Out.Bad(TOO_BIG) else Out.Ok(v)
        } catch (m: Mistake) {
            Out.Bad(m.message ?: "Fehler")
        } catch (e: Exception) {
            Out.Open
        }
    }

    /** Returns null if the expression is incomplete or invalid. */
    fun eval(expr: String, deg: Boolean = true): Double? =
        (calc(expr, deg) as? Out.Ok)?.v?.toDouble()?.takeIf { !it.isNaN() && !it.isInfinite() }

    /**
     * A result as German text without thousands dots (that is how the calculator keeps it),
     * rounded to [decimals] places (0 = auto, up to 10). Outside 1E-10 … 1E21 as "1,5E25".
     */
    fun plain(v: BigDecimal, decimals: Int = 0): String {
        if (v.signum() == 0) return "0"
        val a = v.abs()
        if (a >= BigDecimal("1E21") || a < BigDecimal("1E-10")) {
            val r = v.round(MathContext(10, RoundingMode.HALF_UP)).stripTrailingZeros()
            val e = r.precision() - r.scale() - 1
            var m = r.movePointLeft(e).stripTrailingZeros()
            if (m.scale() < 0) m = m.setScale(0)
            return m.toPlainString().replace('.', ',') + "E" + e
        }
        var r = v.setScale(if (decimals > 0) decimals else 10, RoundingMode.HALF_UP).stripTrailingZeros()
        if (r.scale() < 0) r = r.setScale(0)
        val s = r.toPlainString().replace('.', ',')
        return if (s == "-0") "0" else s.replace('-', '−')
    }

    /** The calculator's result text, rounded as set in Einstellungen › Rechner. */
    fun result(v: BigDecimal): String = plain(v, Store.look.decimals)

    /** Without thousands dots (history lines, pasted or spoken numbers). */
    fun raw(s: String): String = s.replace(".", "")

    /** With thousands dots, for showing. */
    fun group(raw: String): String = groupMap(raw).first

    /**
     * Adds thousands dots to every whole-number part. The array maps each position in [raw]
     * (0..length) to its position in the shown text, for placing the cursor.
     */
    fun groupMap(raw: String): Pair<String, IntArray> {
        val sb = StringBuilder()
        val map = IntArray(raw.length + 1)
        var i = 0
        while (i < raw.length) {
            if (raw[i].isDigit()) {
                var j = i
                while (j < raw.length && raw[j].isDigit()) j++
                val prev = raw.getOrNull(i - 1)
                val plain = prev == ',' || prev == 'E' || (prev != null && prev in "-−+" && raw.getOrNull(i - 2) == 'E')
                for (k in i until j) {
                    map[k] = sb.length
                    sb.append(raw[k])
                    val left = j - k - 1
                    if (!plain && left > 0 && left % 3 == 0) sb.append('.')
                }
                i = j
            } else {
                map[i] = sb.length
                sb.append(raw[i])
                i++
            }
        }
        map[raw.length] = sb.length
        return sb.toString() to map
    }

    /** Swaps "," and "." for showing when the decimal point is set to "." (input and storage stay German). */
    fun show(s: String): String =
        if (!Store.look.decimalPoint) s else s.map { when (it) { ',' -> '.'; '.' -> ','; else -> it } }.joinToString("")

    /** Multi-character keys that move, get deleted and get the cursor as one piece. */
    private val pieces = listOf("asin(", "acos(", "atan(", "abs(", "sin(", "cos(", "tan(", "log(", "ln(", "ʸ√", "⁻¹")

    /** Positions in [raw] where the cursor may stand (never inside "sin(" or "⁻¹"). */
    fun stops(raw: String): List<Int> {
        val out = mutableListOf(0)
        var i = 0
        while (i < raw.length) {
            i += pieces.firstOrNull { raw.startsWith(it, i) }?.length ?: 1
            out += i
        }
        return out
    }

    /**
     * Text copied from elsewhere as calculator input: "1.234,5", "1,234.5", "2 * (3 - 1)".
     * [pointDecimal]: a lone "." with three digits after it is a decimal point (Einstellungen › Rechner).
     */
    fun fromPaste(text: String, pointDecimal: Boolean = false): String? {
        var s = text.trim().replace(Regex("[\\s\u00A0\u202F']"), "")
            .replace('*', '×').replace('/', '÷').replace(':', '÷').replace('-', '−').replace('–', '−')
        // scientific notation from other apps: "1e5", "2.5E-3" (not Euler's e times a number)
        s = Regex("([0-9][0-9.,]*)[eE]([+−]?[0-9])").replace(s) { m -> m.groupValues[1] + "E" + m.groupValues[2].removePrefix("+") }
        s = Regex("[0-9][0-9.,]*").replace(s) { m -> pastedNumber(m.value, pointDecimal) }
        return s.takeIf { it.isNotEmpty() && it.any { c -> c.isDigit() } && it.all { c -> c.isDigit() || c in "+−×÷^(),%!πe²√∛E" } }
    }

    private fun pastedNumber(n: String, pointDecimal: Boolean): String {
        val dots = n.count { it == '.' }
        val commas = n.count { it == ',' }
        return when {
            dots > 0 && commas > 0 -> if (n.lastIndexOf(',') > n.lastIndexOf('.')) n.replace(".", "") else n.replace(",", "").replace('.', ',')
            commas > 1 -> n.replace(",", "")
            dots > 1 -> n.replace(".", "")
            commas == 1 && pointDecimal && Regex("\\d{1,3},\\d{3}").matches(n) -> n.replace(",", "")
            dots == 1 -> if (!pointDecimal && Regex("\\d{1,3}\\.\\d{3}").matches(n)) n.replace(".", "") else n.replace('.', ',')
            else -> n
        }.trimEnd('.', ',')
    }

    private const val TOO_BIG = "Die Zahl ist zu groß"

    private class Parser(val s: String, val deg: Boolean) {
        var p = 0
        fun parse(): BigDecimal {
            val v = expr()
            if (p < s.length) error("rest")
            return v
        }

        private fun peek() = if (p < s.length) s[p] else '\u0000'

        private fun expr(): BigDecimal {
            var v = term()
            while (true) {
                when (peek()) {
                    '+' -> { p++; val t = term(); v = v.add(percentOf(v, t), MC) }
                    '−', '-' -> { p++; val t = term(); v = v.subtract(percentOf(v, t), MC) }
                    else -> return v
                }
            }
        }

        private var lastPercent = false
        /** "200 + 10%" = 220 like on a pocket calculator: a lone percent term is a share of the left side. */
        private var termIsPercent = false
        private fun percentOf(base: BigDecimal, t: BigDecimal): BigDecimal = if (termIsPercent) base.multiply(t, MC) else t

        /** Something that can follow a value directly and means "times": 2π, 2(3), (2)3, 2e, 2√9, 2sin(30). */
        private fun startsOperand(): Boolean {
            val c = peek()
            return c.isDigit() || c == '(' || c == 'π' || c == 'e' || c == '√' || c == '∛' || funcs.any { s.startsWith(it, p) }
        }

        private fun term(): BigDecimal {
            var v = unary()
            var single = true
            val pct = lastPercent
            while (true) {
                when {
                    peek() == '×' || peek() == '*' -> { p++; single = false; v = v.multiply(unary(), MC) }
                    peek() == '÷' || peek() == '/' -> {
                        p++; single = false
                        val d = unary()
                        if (d.signum() == 0) throw Mistake("Durch 0 teilen geht nicht")
                        v = v.divide(d, MC)
                    }
                    startsOperand() -> { single = false; v = v.multiply(unary(), MC) }
                    else -> { termIsPercent = single && pct; return v }
                }
            }
        }

        /** A leading minus belongs to the whole power: −2^2 = −4. */
        private fun unary(): BigDecimal {
            if (peek() == '−' || peek() == '-') { p++; return unary().negate() }
            if (peek() == '+') { p++; return unary() }
            return power()
        }

        private fun power(): BigDecimal {
            val b = prefix()
            when {
                peek() == '^' -> { p++; val e = unary(); lastPercent = false; return pow(b, e) }
                s.startsWith("ʸ√", p) -> { p += 2; val x = unary(); lastPercent = false; return root(x, b) }
                peek() == 'C' || peek() == 'P' -> {
                    val c = peek() == 'C'
                    p++
                    val k = unary()
                    lastPercent = false
                    return choose(b, k, c)
                }
            }
            return b
        }

        /** √ and ∛ take only the next value: √4√9 = 2 × 3. */
        private fun prefix(): BigDecimal {
            when {
                peek() == '−' || peek() == '-' -> { p++; return prefix().negate() }
                peek() == '√' -> {
                    p++
                    val a = prefix()
                    if (a.signum() < 0) throw Mistake("Wurzel aus einer negativen Zahl geht nicht")
                    lastPercent = false
                    return sqrt(a)
                }
                peek() == '∛' -> { p++; val a = prefix(); lastPercent = false; return root(a, BigDecimal(3)) }
            }
            func()?.let { return it }
            return postfix()
        }

        private val funcs = listOf("asin", "acos", "atan", "abs", "sin", "cos", "tan", "ln", "log")

        /** sin, cos, tan (and inverses), ln, log and abs; the argument may be written with or without brackets. */
        private fun func(): BigDecimal? {
            val name = funcs.firstOrNull { s.startsWith(it, p) } ?: return null
            p += name.length
            val a = prefix()
            lastPercent = false
            if (name == "abs") return a.abs()
            val x = a.toDouble()
            val r = if (deg) Math.toRadians(1.0) else 1.0
            fun clean(v: Double) = if (abs(v) < 1e-12) 0.0 else v
            val v = when (name) {
                "sin" -> clean(kotlin.math.sin(x * r))
                "cos" -> clean(kotlin.math.cos(x * r))
                "tan" -> {
                    if (clean(kotlin.math.cos(x * r)) == 0.0) throw Mistake("tan gibt es hier nicht (wie bei 90°)")
                    clean(kotlin.math.tan(x * r))
                }
                "asin", "acos" -> {
                    if (x < -1 || x > 1) throw Mistake("$name geht nur für Zahlen von −1 bis 1")
                    (if (name == "asin") kotlin.math.asin(x) else kotlin.math.acos(x)) / r
                }
                "atan" -> kotlin.math.atan(x) / r
                else -> {
                    if (x <= 0) throw Mistake("$name geht nur für Zahlen über 0")
                    if (name == "ln") kotlin.math.ln(x) else kotlin.math.log10(x)
                }
            }
            return fromDouble(v)
        }

        private fun postfix(): BigDecimal {
            var v = atom()
            lastPercent = false
            while (true) {
                when {
                    peek() == '%' -> { p++; v = v.movePointLeft(2); lastPercent = true }
                    peek() == '!' -> { p++; v = fact(v); lastPercent = false }
                    peek() == '²' -> { p++; v = v.multiply(v, MC); lastPercent = false }
                    s.startsWith("⁻¹", p) -> {
                        p += 2
                        if (v.signum() == 0) throw Mistake("Durch 0 teilen geht nicht")
                        v = BigDecimal.ONE.divide(v, MC); lastPercent = false
                    }
                    else -> return v
                }
            }
        }

        private fun atom(): BigDecimal {
            val c = peek()
            if (c == '(') {
                p++
                val v = expr()
                if (peek() == ')') p++ // tolerate a missing close bracket at the end
                return v
            }
            if (c == 'π') { p++; return PI_D }
            if (c == 'e') { p++; return E_D }
            val st = p
            while (p < s.length && (s[p].isDigit() || s[p] == '.')) p++
            if (st == p) error("num")
            // exponent written by plain()/format(): 1.5E20, 2E-12
            if (peek() == 'E') {
                p++
                if (peek() == '-' || peek() == '−' || peek() == '+') p++
                while (p < s.length && s[p].isDigit()) p++
            }
            return BigDecimal(s.substring(st, p).replace('−', '-'))
        }
    }

    private fun isWhole(v: BigDecimal) = v.signum() == 0 || v.stripTrailingZeros().scale() <= 0

    private fun fromDouble(d: Double): BigDecimal {
        if (d.isNaN()) throw Mistake("Das Ergebnis ist keine Zahl")
        if (d.isInfinite()) throw Mistake(TOO_BIG)
        return BigDecimal(d).round(MathContext(15, RoundingMode.HALF_EVEN))
    }

    private fun pow(b: BigDecimal, e: BigDecimal): BigDecimal {
        if (isWhole(e) && e.abs() <= BigDecimal(9999)) {
            val n = e.toInt()
            if (b.signum() == 0 && n < 0) throw Mistake("Durch 0 teilen geht nicht")
            // rough size check before the exact power
            if (b.signum() != 0) {
                val digits = (b.precision() - b.scale()).toLong() * n
                if (abs(digits) > 10001) throw Mistake(TOO_BIG)
            }
            return b.pow(n, MC)
        }
        val r = b.toDouble().pow(e.toDouble())
        if (r.isNaN()) throw Mistake("Hoch Kommazahl geht nur bei positiven Zahlen")
        return fromDouble(r)
    }

    /** [n]-th root of [x]; exact when the answer is whole (∛27 = 3, ⁴√16 = 2). */
    private fun root(x: BigDecimal, n: BigDecimal): BigDecimal {
        if (n.signum() == 0) throw Mistake("Die 0. Wurzel gibt es nicht")
        val whole = isWhole(n)
        val odd = whole && n.toBigInteger().testBit(0)
        if (x.signum() < 0 && !odd) throw Mistake("Wurzel aus einer negativen Zahl geht nicht")
        if (n.compareTo(BigDecimal(2)) == 0) return sqrt(x)
        val d = abs(x.toDouble()).pow(1 / n.toDouble())
        if (d.isInfinite() || d.isNaN()) throw Mistake(TOO_BIG)
        val sign = if (x.signum() < 0) -1.0 else 1.0
        if (whole && n <= BigDecimal(100)) {
            val k = BigDecimal(Math.round(d))
            if (k.pow(n.toInt()).compareTo(x.abs()) == 0) return if (sign < 0) k.negate() else k
        }
        return fromDouble(sign * d)
    }

    private fun sqrt(a: BigDecimal): BigDecimal {
        if (a.signum() == 0) return BigDecimal.ZERO
        val d = Math.sqrt(a.toDouble())
        var x = if (d.isInfinite() || d == 0.0) a.divide(BigDecimal(2), MC).max(BigDecimal.ONE) else BigDecimal(d)
        val two = BigDecimal(2)
        repeat(if (d.isInfinite() || d == 0.0) 60 else 6) { x = x.add(a.divide(x, MC), MC).divide(two, MC) }
        val r = x.round(MathContext(32, RoundingMode.HALF_EVEN)).stripTrailingZeros()
        return if (r.multiply(r).compareTo(a) == 0) r else x
    }

    private fun fact(n: BigDecimal): BigDecimal {
        if (!isWhole(n) || n.signum() < 0 || n > BigDecimal(1000)) throw Mistake("! geht nur für ganze Zahlen von 0 bis 1000")
        var r = BigInteger.ONE
        for (i in 2..n.toInt()) r = r.multiply(BigInteger.valueOf(i.toLong()))
        return BigDecimal(r)
    }

    /** nCr (combinations, [c]) or nPr (arrangements). */
    private fun choose(n: BigDecimal, k: BigDecimal, c: Boolean): BigDecimal {
        if (!isWhole(n) || !isWhole(k) || k.signum() < 0 || n < k || n > BigDecimal(100000))
            throw Mistake("nCr und nPr brauchen ganze Zahlen mit n ≥ k ≥ 0")
        val nn = n.toLong()
        val kk = k.toLong()
        if (kk > 5000) throw Mistake(TOO_BIG)
        var r = BigInteger.ONE
        for (i in 0 until kk) r = r.multiply(BigInteger.valueOf(nn - i))
        if (c) { var f = BigInteger.ONE; for (i in 2..kk) f = f.multiply(BigInteger.valueOf(i)); r = r.divide(f) }
        return BigDecimal(r)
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
        // picked 10A: the two areas Google Rechner has and Multi-App didn't
        ConvCategory("Frequenz", listOf(
            ConvUnit("Hertz", "Hz", 1.0), ConvUnit("Kilohertz", "kHz", 1e3), ConvUnit("Megahertz", "MHz", 1e6),
            ConvUnit("Gigahertz", "GHz", 1e9), ConvUnit("Umdrehungen pro Minute", "U/min", 1.0 / 60),
        )),
        ConvCategory("Datenrate", listOf(
            ConvUnit("Bit pro Sekunde", "bit/s", 1.0), ConvUnit("Kilobit pro Sekunde", "kbit/s", 1e3),
            ConvUnit("Megabit pro Sekunde", "Mbit/s", 1e6), ConvUnit("Gigabit pro Sekunde", "Gbit/s", 1e9),
            ConvUnit("Byte pro Sekunde", "B/s", 8.0), ConvUnit("Kilobyte pro Sekunde", "kB/s", 8e3),
            ConvUnit("Megabyte pro Sekunde", "MB/s", 8e6), ConvUnit("Gigabyte pro Sekunde", "GB/s", 8e9),
            ConvUnit("Kibibyte pro Sekunde", "KiB/s", 8.0 * 1024), ConvUnit("Mebibyte pro Sekunde", "MiB/s", 8.0 * 1048576),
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
