package com.multiapp.data

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext

/**
 * Rechner extras (features 24): results as fractions (½, 7⁄12) and the „Programmierer“ tab
 * (whole numbers in HEX, DEC, OCT and BIN with AND, OR, XOR, NOT, shifts). No Android parts, so it is tested on the JVM.
 */
object Frac {
    private val vulgar = mapOf(
        (1 to 2) to "½", (1 to 3) to "⅓", (2 to 3) to "⅔", (1 to 4) to "¼", (3 to 4) to "¾",
        (1 to 5) to "⅕", (2 to 5) to "⅖", (3 to 5) to "⅗", (4 to 5) to "⅘", (1 to 6) to "⅙", (5 to 6) to "⅚",
        (1 to 7) to "⅐", (1 to 8) to "⅛", (3 to 8) to "⅜", (5 to 8) to "⅝", (7 to 8) to "⅞", (1 to 9) to "⅑", (1 to 10) to "⅒",
    )
    private const val SUP = "⁰¹²³⁴⁵⁶⁷⁸⁹"
    private const val SUB = "₀₁₂₃₄₅₆₇₈₉"

    /** p/q with q ≥ 2 that equals [v] (to 12 places), denominators up to [maxDen]; null for whole numbers or no small fraction. */
    fun of(v: BigDecimal, maxDen: Long = 1000): Pair<BigInteger, BigInteger>? {
        if (v.signum() == 0) return null
        if (v.stripTrailingZeros().scale() <= 0) return null
        if (v.abs() > BigDecimal("1E12")) return null
        val neg = v.signum() < 0
        val x = v.abs()
        val mc = MathContext(40)
        val tol = BigDecimal("1E-12").max(x.multiply(BigDecimal("1E-14")))
        // continued fraction: h/k are the convergents
        var h0 = BigInteger.ONE; var h1 = BigInteger.ZERO
        var k0 = BigInteger.ZERO; var k1 = BigInteger.ONE
        var r = x
        repeat(40) {
            val a = r.toBigInteger()
            val h = a.multiply(h0).add(h1); val k = a.multiply(k0).add(k1)
            if (k > BigInteger.valueOf(maxDen)) return null
            h1 = h0; h0 = h; k1 = k0; k0 = k
            val approx = BigDecimal(h).divide(BigDecimal(k), mc)
            if (approx.subtract(x).abs() <= tol) {
                if (k == BigInteger.ONE) return null
                return (if (neg) h.negate() else h) to k
            }
            val rest = r.subtract(BigDecimal(a))
            if (rest.signum() == 0) return null
            r = BigDecimal.ONE.divide(rest, mc)
        }
        return null
    }

    /** „½“, „1 ¾“, „−⁷⁄₁₂“; null when [v] is no small fraction. */
    fun show(v: BigDecimal): String? {
        val (p, q) = of(v) ?: return null
        val neg = p.signum() < 0
        val n = p.abs()
        val whole = n.divide(q)
        val rest = n.mod(q)
        val qi = q.toLong()
        val ri = rest.toLong()
        val part = vulgar[ri.toInt() to qi.toInt()]?.takeIf { qi <= 10 } ?: (sup(ri) + "⁄" + sub(qi))
        val body = if (whole.signum() == 0) part else "$whole $part"
        return (if (neg) "−" else "") + body
    }

    private fun sup(n: Long) = n.toString().map { SUP[it - '0'] }.joinToString("")
    private fun sub(n: Long) = n.toString().map { SUB[it - '0'] }.joinToString("")
}

/**
 * The programmer calculator: 64-bit whole numbers, typed in the chosen base. Operators (low to high):
 * OR, XOR, AND, << >>, + −, × ÷ MOD, then NOT and a leading minus. Negative numbers are shown in
 * two's complement for HEX, OCT and BIN, like other programmer calculators.
 */
object ProgCalc {
    val ops = listOf("AND", "OR", "XOR", "NOT", "MOD", "<<", ">>", "+", "−", "×", "÷", "(", ")")

    sealed class Out {
        data class Ok(val v: Long) : Out()
        data class Bad(val why: String) : Out()
        object Open : Out()
    }

    /** Pieces of an expression, separated by spaces: "FF AND 0F" → [FF, AND, 0F]. */
    fun tokens(expr: String): List<String> = expr.trim().split(' ').filter { it.isNotEmpty() }

    fun digitOk(d: Char, base: Int): Boolean = Character.digit(d, base) >= 0

    fun calc(expr: String, base: Int): Out {
        val t = tokens(expr)
        if (t.isEmpty()) return Out.Open
        return try {
            val p = Parser(t, base)
            val v = p.parse()
            Out.Ok(v)
        } catch (e: OpenException) {
            Out.Open
        } catch (e: ArithmeticException) {
            Out.Bad("Durch 0 teilen geht nicht")
        } catch (e: NumberFormatException) {
            Out.Bad("Zahl zu groß für 64 Bit")
        } catch (e: IllegalStateException) {
            Out.Bad(e.message ?: "Das lässt sich nicht ausrechnen")
        }
    }

    fun show(v: Long, base: Int): String = when (base) {
        16 -> java.lang.Long.toHexString(v).uppercase().let(::group4)
        8 -> java.lang.Long.toOctalString(v)
        2 -> java.lang.Long.toBinaryString(v).let(::group4)
        else -> v.toString().replace('-', '−')
    }

    /** the same number as plain digits to go on typing with (no spaces, minus only in DEC) */
    fun typed(v: Long, base: Int): String = when (base) {
        16 -> java.lang.Long.toHexString(v).uppercase()
        8 -> java.lang.Long.toOctalString(v)
        2 -> java.lang.Long.toBinaryString(v)
        else -> if (v < 0) "−" + (-v).toString() else v.toString()
    }

    /** an expression typed in [from] written in [to] (numbers converted, operators kept) */
    fun convert(expr: String, from: Int, to: Int): String = tokens(expr).joinToString(" ") { tk ->
        if (tk in ops) tk else parseNumber(tk, from)?.let { typed(it, to) } ?: tk
    }

    private fun group4(s: String): String = s.reversed().chunked(4).joinToString(" ").reversed()

    fun parseNumber(tk: String, base: Int): Long? {
        val neg = tk.startsWith("−")
        val d = tk.removePrefix("−")
        if (d.isEmpty() || !d.all { digitOk(it, base) }) return null
        // HEX/OCT/BIN: up to 64 bits as an unsigned pattern (FFFF FFFF FFFF FFFF = −1)
        val big = BigInteger(d, base)
        if (big.bitLength() > 64) throw NumberFormatException()
        if (base == 10 && big.bitLength() > 63) throw NumberFormatException()
        val v = big.toLong()
        return if (neg) -v else v
    }

    private class OpenException : Exception()

    private class Parser(val t: List<String>, val base: Int) {
        var i = 0
        fun peek() = t.getOrNull(i)
        fun parse(): Long {
            val v = orE()
            if (i < t.size) {
                if (t[i] == ")") throw IllegalStateException("Eine Klammer zu viel")
                throw IllegalStateException("Hier fehlt ein Rechenzeichen")
            }
            return v
        }
        fun orE(): Long { var v = xorE(); while (peek() == "OR") { i++; v = v or xorE() }; return v }
        fun xorE(): Long { var v = andE(); while (peek() == "XOR") { i++; v = v xor andE() }; return v }
        fun andE(): Long { var v = shift(); while (peek() == "AND") { i++; v = v and shift() }; return v }
        fun shift(): Long {
            var v = add()
            while (peek() == "<<" || peek() == ">>") {
                val op = t[i++]; val n = add().toInt().coerceIn(0, 63)
                v = if (op == "<<") v shl n else v shr n
            }
            return v
        }
        fun add(): Long {
            var v = mul()
            while (peek() == "+" || peek() == "−") { val op = t[i++]; val r = mul(); v = if (op == "+") v + r else v - r }
            return v
        }
        fun mul(): Long {
            var v = unary()
            while (peek() == "×" || peek() == "÷" || peek() == "MOD") {
                val op = t[i++]; val r = unary()
                v = when (op) { "×" -> v * r; "÷" -> v / r; else -> v % r }
            }
            return v
        }
        fun unary(): Long = when (peek()) {
            null -> throw OpenException()
            "NOT" -> { i++; unary().inv() }
            "−" -> { i++; -unary() }
            else -> atom()
        }
        fun atom(): Long {
            val tk = peek() ?: throw OpenException()
            if (tk == "(") {
                i++
                val v = orE()
                if (peek() == null) throw OpenException()
                if (peek() != ")") throw IllegalStateException("Hier fehlt eine Klammer")
                i++
                return v
            }
            if (tk in ops) throw IllegalStateException("Hier fehlt eine Zahl")
            i++
            return parseNumber(tk, base) ?: throw IllegalStateException("„$tk“ gibt es in dieser Zahlenbasis nicht")
        }
    }
}
