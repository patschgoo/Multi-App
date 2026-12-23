package com.multiapp.data

/**
 * One product code, several spellings: 12 digits (UPC-A), 8 digits (UPC-E, the short form) or 13 digits with a 0 in front,
 * depending on which reader read it. The code saved for an alarm must fit in every spelling (quality 5A).
 */
object ProductCodes {
    /** The 13-digit spelling of a 12- or 8-digit (UPC-E) code; anything else stays. */
    fun long(code: String): String = when {
        !code.all { it in '0'..'9' } -> code
        code.length == 12 -> "0$code"
        code.length == 8 -> expand(code) ?: code
        else -> code
    }

    /** The same code, whichever way it is written? An 8-digit code can also be an EAN-8, so equal texts always fit. */
    fun same(a: String, b: String): Boolean = a == b || (a.isNotEmpty() && b.isNotEmpty() && long(a) == long(b))

    /** UPC-E "01234565" → "0012345000065"; null when the check digit doesn't fit (then it is no UPC-E). */
    private fun expand(c: String): String? {
        if (c[0] != '0' && c[0] != '1') return null
        val d = c.substring(1, 7)
        val body = c[0] + when (d[5]) {
            '0', '1', '2' -> d.substring(0, 2) + d[5] + "0000" + d.substring(2, 5)
            '3' -> d.substring(0, 3) + "00000" + d.substring(3, 5)
            '4' -> d.substring(0, 4) + "00000" + d[4]
            else -> d.substring(0, 5) + "0000" + d[5]
        }
        val sum = body.mapIndexed { i, x -> (x - '0') * if (i % 2 == 0) 3 else 1 }.sum()
        return if ((10 - sum % 10) % 10 == c[7] - '0') "0$body${c[7]}" else null
    }
}
