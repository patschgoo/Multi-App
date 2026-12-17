package com.multiapp.data

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

data class Ev(
    val id: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val location: String,
    val color: Int,
) {
    private val zone: ZoneId get() = if (allDay) ZoneOffset.UTC else ZoneId.systemDefault()
    val startDate: LocalDate get() = Instant.ofEpochMilli(begin).atZone(zone).toLocalDate()
    /** last day the event touches (inclusive) */
    val endDate: LocalDate get() = Instant.ofEpochMilli(maxOf(begin, end - 1)).atZone(zone).toLocalDate()
    fun on(d: LocalDate) = !d.isBefore(startDate) && !d.isAfter(endDate)
}

/**
 * Reads and writes events in Android's calendar storage ("Kalenderspeicher"),
 * so everything stays in sync with Google Calendar and other calendar apps.
 */
object CalendarRepo {
    fun canRead(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun canWrite(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun events(ctx: Context, from: LocalDate, toExclusive: LocalDate): List<Ev> {
        val birthdays = Birthdays.events(ctx, from, toExclusive)
        if (!canRead(ctx)) return birthdays.sortedBy { it.title }
        // widen by a day each side so all-day events (stored in UTC) are not missed
        val s = from.minusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val e = toExclusive.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, s)
            ContentUris.appendId(it, e)
        }.build()
        val proj = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.DISPLAY_COLOR,
        )
        val out = mutableListOf<Ev>()
        runCatching {
            ctx.contentResolver.query(uri, proj, "${CalendarContract.Instances.VISIBLE} = 1", null,
                "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    out.add(Ev(c.getLong(0), c.getString(1) ?: "(Kein Titel)", c.getLong(2), c.getLong(3),
                        c.getInt(4) == 1, c.getString(5) ?: "", c.getInt(6)))
                }
            }
        }
        val last = toExclusive.minusDays(1)
        return (out.filter { !it.endDate.isBefore(from) && !it.startDate.isAfter(last) } + birthdays)
            .sortedWith(compareBy({ !it.allDay }, { it.begin }))
    }

    private fun writableCalendar(ctx: Context): Long? {
        val proj = arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.IS_PRIMARY)
        val sel = "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ${CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR} AND ${CalendarContract.Calendars.VISIBLE} = 1"
        var best: Long? = null
        ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, sel, null, null)?.use { c ->
            while (c.moveToNext()) {
                if (best == null) best = c.getLong(0)
                if (c.getInt(1) == 1) return c.getLong(0)
            }
        }
        return best
    }

    /** Returns null on success, or an error text. */
    fun insert(ctx: Context, title: String, location: String, date: LocalDate, start: LocalDateTime?, end: LocalDateTime?, allDay: Boolean, description: String = "", endDate: LocalDate = date): String? {
        if (!canWrite(ctx)) return "Kein Zugriff auf den Kalender"
        val cal = writableCalendar(ctx) ?: return "Kein beschreibbarer Kalender gefunden (bitte ein Google-Konto im Kalender einrichten)"
        val v = ContentValues()
        if (allDay) {
            v.put(CalendarContract.Events.DTSTART, date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            v.put(CalendarContract.Events.DTEND, maxOf(endDate, date).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            v.put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
            v.put(CalendarContract.Events.ALL_DAY, 1)
        } else {
            val z = ZoneId.systemDefault()
            val s = start ?: date.atTime(9, 0)
            val e = end?.takeIf { it.isAfter(s) } ?: s.plusHours(1)
            v.put(CalendarContract.Events.DTSTART, s.atZone(z).toInstant().toEpochMilli())
            v.put(CalendarContract.Events.DTEND, e.atZone(z).toInstant().toEpochMilli())
            v.put(CalendarContract.Events.EVENT_TIMEZONE, z.id)
        }
        v.put(CalendarContract.Events.TITLE, title)
        v.put(CalendarContract.Events.EVENT_LOCATION, location)
        if (description.isNotBlank()) v.put(CalendarContract.Events.DESCRIPTION, description)
        v.put(CalendarContract.Events.CALENDAR_ID, cal)
        return runCatching {
            ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v) ?: return "Speichern fehlgeschlagen"
            Store.calVersion++
            null
        }.getOrElse { it.message ?: "Speichern fehlgeschlagen" }
    }

    fun delete(ctx: Context, id: Long): Boolean = runCatching {
        ctx.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id), null, null) > 0
    }.getOrDefault(false).also { if (it) Store.calVersion++ }
}
