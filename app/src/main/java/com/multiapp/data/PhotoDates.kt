package com.multiapp.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The date in a photo's file name (picked feature 14C, „Datum aus Dateiname übernehmen“). Pure, so it is unit tested.
 * Knows IMG-20240512-WA0001 (WhatsApp, day only), IMG_20240512_153012, PXL_20240512_153012123 (Pixel: UTC),
 * Screenshot_2024-05-12-15-30-12, Screenshot_20240512-153012, VID-…, signal-2024-05-12-15-30-12-123 and any name
 * with a date of 1990–2099 written as 20240512 or 2024-05-12, with or without the time after it.
 */
object PhotoDates {
    /** [timeKnown] false: the name has the day only; [utc]: the time is world time (Pixel names). */
    data class Found(val at: LocalDateTime, val timeKnown: Boolean, val utc: Boolean)

    private val RE = Regex(
        """(?<![0-9])((?:19|20)\d{2})[-_.]?(\d{2})[-_.]?(\d{2})(?:[-_ .T]?(\d{2})[-_.:]?(\d{2})[-_.:]?(\d{2})|(?![0-9]))"""
    )

    fun fromName(name: String): Found? {
        for (m in RE.findAll(name)) {
            val g = m.groupValues
            val day = runCatching { LocalDate.of(g[1].toInt(), g[2].toInt(), g[3].toInt()) }.getOrNull() ?: continue
            if (day.year < 1990) continue
            val time = if (g[4].isNotEmpty()) runCatching { LocalTime.of(g[4].toInt(), g[5].toInt(), g[6].toInt()) }.getOrNull() else null
            return Found(LocalDateTime.of(day, time ?: LocalTime.NOON), time != null, time != null && name.startsWith("PXL_", true))
        }
        return null
    }

    /**
     * The moment for a found date, in ms. A name without time keeps the time of day of [oldMs] (when given),
     * so photos of one day stay in their order.
     */
    fun toMillis(f: Found, zone: ZoneId = ZoneId.systemDefault(), oldMs: Long? = null): Long {
        if (f.utc) return f.at.toInstant(ZoneOffset.UTC).toEpochMilli()
        val at = if (!f.timeKnown && oldMs != null && oldMs > 0)
            LocalDateTime.of(f.at.toLocalDate(), java.time.Instant.ofEpochMilli(oldMs).atZone(zone).toLocalTime())
        else f.at
        return at.atZone(zone).toInstant().toEpochMilli()
    }

    /** EXIF's way of writing a moment: "2024:05:12 15:30:12" (local time). */
    fun exifText(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        java.time.Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss"))

    /** EXIF's time-zone text for that moment: "+02:00". */
    fun exifOffset(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val o = zone.rules.getOffset(java.time.Instant.ofEpochMilli(ms)).totalSeconds
        val sign = if (o < 0) '-' else '+'
        val a = kotlin.math.abs(o)
        return "%c%02d:%02d".format(sign, a / 3600, (a % 3600) / 60)
    }

    /** "12.05.2024, 15:30" for the preview. */
    fun show(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        java.time.Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm"))

    /** Typed day „12.05.2024“ (also 12.5.24, and 2024-05-12 as in English) and optional time „18:31“; null when it isn't a real date. */
    fun parseTyped(date: String, time: String): Pair<LocalDate, LocalTime?>? {
        val iso = Regex("""^\s*(\d{4})-(\d{1,2})-(\d{1,2})\s*$""").find(date)?.groupValues
        val d = Regex("""^\s*(\d{1,2})\.(\d{1,2})\.(\d{2}|\d{4})\s*$""").find(date)?.groupValues
        val (y, m, dd) = when {
            iso != null -> Triple(iso[1].toInt(), iso[2].toInt(), iso[3].toInt())
            d != null -> Triple(d[3].toInt().let { if (it < 100) 2000 + it else it }, d[2].toInt(), d[1].toInt())
            else -> return null
        }
        val day = runCatching { LocalDate.of(y, m, dd) }.getOrNull() ?: return null
        if (time.isBlank()) return day to null
        val t = Regex("""^\s*(\d{1,2})[:.](\d{2})\s*$""").find(time) ?: return null
        val lt = runCatching { LocalTime.of(t.groupValues[1].toInt(), t.groupValues[2].toInt()) }.getOrNull() ?: return null
        return day to lt
    }
}
