package com.multiapp.data

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Places in numbers: distance and reading coordinates from text or a map link. Pure, unit-tested. */
object Geo {
    fun meters(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
        val dLat = Math.toRadians(bLat - aLat); val dLon = Math.toRadians(bLon - aLon)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(aLat)) * cos(Math.toRadians(bLat)) * sin(dLon / 2).pow(2)
        return 2 * 6_371_000.0 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** The point [east] and [north] metres away from a place. */
    fun shift(lat: Double, lon: Double, east: Double, north: Double): Pair<Double, Double> {
        val la = (lat + north / 111_195.0).coerceIn(-89.9, 89.9)
        val lo = lon + east / (111_195.0 * cos(Math.toRadians(lat)).coerceAtLeast(0.01))
        return la to ((lo + 540) % 360 - 180)
    }

    private const val N = """(-?\d{1,3}[.,]\d{2,})"""
    private val rx = listOf(
        // Google Maps: the pin (!3d…!4d…) counts before the map's middle (@…)
        Regex("""!3d(-?\d{1,3}\.\d+)!4d(-?\d{1,3}\.\d+)"""),
        Regex("""[?&](?:q|query|ll|destination|daddr|mlat)=(?:loc:)?(-?\d{1,3}\.\d+)(?:,|%2C|&mlon=)\s*(-?\d{1,3}\.\d+)""", RegexOption.IGNORE_CASE),
        Regex("""@(-?\d{1,3}\.\d+),(-?\d{1,3}\.\d+)"""),
        Regex("""#map=\d+/(-?\d{1,3}\.\d+)/(-?\d{1,3}\.\d+)"""),
        Regex("""geo:(-?\d{1,3}\.\d+),(-?\d{1,3}\.\d+)""", RegexOption.IGNORE_CASE),
        Regex("""^\s*$N\s*°?\s*[NnSs]?\s*[;,/ ]\s*$N\s*°?\s*[OoEeWw]?\s*$"""),
    )

    /** „52.5163, 13.3777“, geo:, Google Maps and OpenStreetMap links. */
    fun parse(text: String): Pair<Double, Double>? {
        val t = text.trim()
        for (r in rx) for (m in r.findAll(t)) {
            var a = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: continue
            var b = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: continue
            if (r === rx.last()) { if (Regex("""\d\s*°?\s*[Ss]\b""").containsMatchIn(t)) a = -a; if (Regex("""\d\s*°?\s*[Ww]\s*$""").containsMatchIn(t)) b = -b }
            // geo:0,0?q=lat,lon is what Android's share uses for a named pin
            if (a == 0.0 && b == 0.0) continue
            if (a in -90.0..90.0 && b in -180.0..180.0) return a to b
        }
        return null
    }

    fun distance(m: Double): String = if (m < 950) "${(m / 10).toInt().coerceAtLeast(1) * 10} m" else String.format(java.util.Locale.GERMANY, "%.1f km", m / 1000)
}
