package com.multiapp.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * Number input and cent rounding for the calculator tools (MwSt, Rabatt, Rechnung teilen, …).
 * Pure JVM, so it is unit-tested.
 */
object Money {
    private val oneDot = Regex("[+-]?\\d*\\.\\d{1,2}")

    /**
     * Reads a typed number. German style ("1.234,56") as before; a single dot followed by one or two
     * digits and no comma is a decimal point ("12.50" = 12,50, as many keyboards offer only "."),
     * while "1.234" stays 1234. With [pointDecimal] (Einstellungen › Rechner › Dezimaltrennzeichen ".")
     * the dot is the decimal point and the comma groups thousands.
     */
    fun parse(input: String, pointDecimal: Boolean = false): Double? {
        val s = input.trim().replace(" ", "").replace("\u00a0", "")
        if (s.isEmpty()) return null
        val norm = when {
            pointDecimal -> s.replace(",", "")
            s.contains(',') -> s.replace(".", "").replace(',', '.')
            oneDot.matches(s) -> s
            else -> s.replace(".", "")
        }
        return norm.toDoubleOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() }
    }

    /** Cash-register rounding: the decimal value as shown (not the binary double), half up, to cents. */
    fun cents(v: Double): BigDecimal = BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP)
    fun cents(v: BigDecimal): BigDecimal = v.setScale(2, RoundingMode.HALF_UP)

    private val fmt = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.GERMANY))
    fun format(v: BigDecimal): String = fmt.format(cents(v))
    fun format(v: Double): String = format(cents(v))

    data class Vat(val net: BigDecimal, val vat: BigDecimal, val gross: BigDecimal)

    /** Netto, MwSt and Brutto that add up on screen: the typed amount is rounded once, the other side derived. */
    fun vat(amount: Double, ratePercent: Double, amountIsGross: Boolean): Vat {
        val a = cents(amount)
        val factor = BigDecimal.ONE + BigDecimal.valueOf(ratePercent).divide(BigDecimal(100))
        return if (amountIsGross) {
            val net = a.divide(factor, 2, RoundingMode.HALF_UP)
            Vat(net, a - net, a)
        } else {
            val vat = cents(a * (factor - BigDecimal.ONE))
            Vat(a, vat, a + vat)
        }
    }

    data class Split(val each: BigDecimal, val extraCentPeople: Int)

    /** Splits [total] (already in cents) so the shares add up: [Split.extraCentPeople] people pay 1 ct more. */
    fun split(total: BigDecimal, people: Int): Split {
        val t = cents(total)
        val n = BigDecimal(people.coerceAtLeast(1))
        val each = t.divide(n, 2, RoundingMode.DOWN)
        val rest = (t - each * n).movePointRight(2).toInt()
        return Split(each, rest)
    }
}
