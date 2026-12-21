package com.multiapp.data

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId

/**
 * Photos and the calendar (picked together 15A): photos are matched to events by the time they were taken,
 * all on the phone. Used for „Fotos von diesem Termin“, the Galerie day headers and the card after a trip.
 */
object EventPhotos {
    /** The time span of [e] in ms; whole days for all-day events, 15 minutes of slack for timed ones. */
    fun span(e: Ev, zone: ZoneId = ZoneId.systemDefault()): LongRange =
        if (e.allDay) e.startDate.atStartOfDay(zone).toInstant().toEpochMilli() until e.endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        else (e.begin - 15 * 60_000L)..(e.end + 15 * 60_000L)

    /** Photos (no videos needed, but they count too) taken during [e], oldest first. */
    fun of(e: Ev, all: List<Media>): List<Media> {
        val r = span(e)
        return all.filter { it.time in r && !Gallery.isScreenshot(it) }.sortedBy { it.time }
    }

    /** Photos of [e]: from the Galerie's last load, else a fresh one. Not on the main thread. */
    fun load(ctx: Context, e: Ev): List<Media> {
        if (!Gallery.hasPermission(ctx)) return emptyList()
        val all = Gallery.cache.ifEmpty { runCatching { Gallery.load(ctx) }.getOrDefault(emptyList()) }
        return of(e, all)
    }

    /**
     * One name per day for the Galerie's day headers: a multi-day or all-day event first (a trip, a wedding),
     * else the first timed one. Birthdays (negative ids) are left out.
     */
    fun dayTitles(events: List<Ev>): Map<LocalDate, String> {
        val out = HashMap<LocalDate, String>()
        val sorted = events.filter { it.id >= 0 && it.title.isNotBlank() }
            .sortedWith(compareBy({ !it.allDay && it.startDate == it.endDate }, { it.begin }))
        for (e in sorted) {
            var d = e.startDate
            var n = 0
            while (!d.isAfter(e.endDate) && n++ < 62) { out.putIfAbsent(d, e.title.trim()); d = d.plusDays(1) }
        }
        return out
    }

    data class Trip(val ev: Ev, val photos: List<Media>) {
        val key: String get() = "${ev.id}:${ev.begin}"
    }

    /** Trips (see [Countdown.isAuto]) that ended in the last 14 days with at least 5 photos, newest first. */
    fun finishedTrips(events: List<Ev>, all: List<Media>, today: LocalDate = LocalDate.now(), dismissed: Set<String> = emptySet()): List<Trip> =
        events.filter { it.id >= 0 && it.endDate.isBefore(today) && !it.endDate.isBefore(today.minusDays(14)) && Countdown.isAuto(it) }
            .distinctBy { it.id to it.begin }
            .map { Trip(it, of(it, all)) }
            .filter { it.photos.size >= 5 && it.key !in dismissed }
            .sortedByDescending { it.ev.end }

    private const val PREFS = "evphotos"
    fun dismissed(ctx: Context): Set<String> =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet("done", emptySet()) ?: emptySet()
    fun dismiss(ctx: Context, key: String) {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp.edit().putStringSet("done", ((sp.getStringSet("done", emptySet()) ?: emptySet()) + key).toList().takeLast(200).toSet()).apply()
    }
}
