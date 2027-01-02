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
    /** calendar the event belongs to (0 = unknown, e.g. birthdays) */
    val calId: Long = 0,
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

    /**
     * The calendar choice (Einrichtung or Einstellungen › Kalender und Feiertage): 0 phone calendar,
     * 1 only Multi-App (offline), 2 both. Before it was stored it is derived once from the old state.
     */
    fun mode(stored: Int, lastCalLocal: Boolean, canRead: Boolean): Int = when {
        stored in 0..2 -> stored
        lastCalLocal && canRead -> 2
        lastCalLocal -> 1
        else -> 0
    }

    fun mode(ctx: Context): Int = mode(Store.prefs.calMode, Store.settings.lastCal == LocalCal.ID, canRead(ctx))

    /** "Nur in Multi-App (offline)": the phone calendar is neither read nor offered, and nobody asks to connect it. */
    fun offlineOnly(ctx: Context) = mode(ctx) == 1

    fun events(ctx: Context, from: LocalDate, toExclusive: LocalDate): List<Ev> {
        val lastDay = toExclusive.minusDays(1)
        val local = LocalCal.events(from.minusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            toExclusive.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
            .filter { !it.endDate.isBefore(from) && !it.startDate.isAfter(lastDay) }
        // subscribed .ics links (features 14B), read-only, each with its own colour
        val subs = runCatching { CalSubs.events(ctx, from.minusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            toExclusive.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()) }.getOrDefault(emptyList())
            .filter { !it.endDate.isBefore(from) && !it.startDate.isAfter(lastDay) }
        val birthdays = Birthdays.events(ctx, from, toExclusive) + local.filter { LocalCal.ID !in Store.prefs.calHidden } + subs
        if (!canRead(ctx) || offlineOnly(ctx)) return birthdays.sortedWith(compareBy({ !it.allDay }, { it.begin }))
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
            CalendarContract.Instances.CALENDAR_ID,
        )
        val out = mutableListOf<Ev>()
        runCatching {
            ctx.contentResolver.query(uri, proj, "${CalendarContract.Instances.VISIBLE} = 1", null,
                "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    out.add(Ev(c.getLong(0), c.getString(1) ?: "(Kein Titel)", c.getLong(2), c.getLong(3),
                        c.getInt(4) == 1, c.getString(5) ?: "", c.getInt(6), c.getLong(7)))
                }
            }
        }
        val last = toExclusive.minusDays(1)
        val hidden = Store.prefs.calHidden
        return (out.filter { !it.endDate.isBefore(from) && !it.startDate.isAfter(last) && it.calId !in hidden } + birthdays)
            .sortedWith(compareBy({ !it.allDay }, { it.begin }))
    }

    /** The calendar a new event goes to: the chosen default, else the last used, else the first, but never a hidden one. */
    fun newEventCal(cals: List<Cal>, preferred: Long?): Long? {
        val shown = cals.filter { it.id !in Store.prefs.calHidden }.ifEmpty { cals }
        return shown.firstOrNull { it.id == preferred }?.id ?: shown.firstOrNull { it.id == Store.settings.lastCal }?.id ?: shown.firstOrNull()?.id
    }

    data class Cal(val id: Long, val name: String, val account: String, val accountType: String, val color: Int, val primary: Boolean)

    /** Calendars the person can add events to (Google accounts, local, Samsung, …). */
    /** System calendars the person can write to, then the offline calendar. */
    fun writableCalendars(ctx: Context): List<Cal> = systemCalendars(ctx) + Cal(LocalCal.ID, LocalCal.NAME, "", "local", LocalCal.COLOR, false)

    /** Every calendar shown on the phone (also read-only ones like holidays), then the offline calendar: for „Kalender auswählen“. */
    fun allCalendars(ctx: Context): List<Cal> = systemCalendars(ctx, writableOnly = false) + Cal(LocalCal.ID, LocalCal.NAME, "", "local", LocalCal.COLOR, false) +
        runCatching { CalSubs.calendars(ctx) }.getOrDefault(emptyList())

    private fun systemCalendars(ctx: Context, writableOnly: Boolean = true): List<Cal> {
        if (!canRead(ctx) || offlineOnly(ctx)) return emptyList()
        return queryCalendars(ctx, writableOnly)
    }

    /** The phone calendars whose events are the person's own (no holidays or subscriptions), also hidden ones and while only the offline calendar shows. */
    fun ownCalendars(ctx: Context): List<Cal> = if (canRead(ctx)) queryCalendars(ctx, writableOnly = true, hidden = true) else emptyList()

    private fun queryCalendars(ctx: Context, writableOnly: Boolean, hidden: Boolean = false): List<Cal> {
        val proj = arrayOf(
            CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE, CalendarContract.Calendars.CALENDAR_COLOR, CalendarContract.Calendars.IS_PRIMARY,
        )
        val sel = listOfNotNull(
            "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ${CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR}".takeIf { writableOnly },
            "${CalendarContract.Calendars.VISIBLE} = 1".takeIf { !hidden },
        ).joinToString(" AND ").ifEmpty { null }
        val out = mutableListOf<Cal>()
        runCatching {
            ctx.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, sel, null, null)?.use { c ->
                while (c.moveToNext()) out.add(Cal(c.getLong(0), c.getString(1) ?: "Kalender", c.getString(2) ?: "", c.getString(3) ?: "",
                    c.getInt(4), c.getInt(5) == 1))
            }
        }
        return out.sortedWith(compareBy({ !it.primary }, { it.account }, { it.name }))
    }

    private fun writableCalendar(ctx: Context): Long? = systemCalendars(ctx).firstOrNull()?.id

    /** Event colours offered by the calendar's account (Google has 11); key null = set the colour directly. */
    data class EvColor(val key: String?, val color: Int)

    fun eventColors(ctx: Context, cal: Cal?): List<EvColor> {
        if (cal != null) runCatching {
            val out = mutableListOf<EvColor>()
            ctx.contentResolver.query(CalendarContract.Colors.CONTENT_URI,
                arrayOf(CalendarContract.Colors.COLOR_KEY, CalendarContract.Colors.COLOR),
                "${CalendarContract.Colors.ACCOUNT_NAME} = ? AND ${CalendarContract.Colors.ACCOUNT_TYPE} = ? AND ${CalendarContract.Colors.COLOR_TYPE} = ${CalendarContract.Colors.TYPE_EVENT}",
                arrayOf(cal.account, cal.accountType), null)?.use { c -> while (c.moveToNext()) out.add(EvColor(c.getString(0), c.getInt(1))) }
            if (out.isNotEmpty()) return out
        }
        return listOf(0xFF7986CB, 0xFF33B679, 0xFF8E24AA, 0xFFE67C73, 0xFFF6BF26, 0xFFF4511E, 0xFF039BE5, 0xFF616161, 0xFF3F51B5, 0xFF0B8043, 0xFFD50000)
            .map { EvColor(null, it.toInt()) }
    }

    /** Everything needed to edit an event in [EventDialog]. */
    data class Full(
        val id: Long, val calId: Long, val title: String, val location: String, val description: String,
        val begin: Long, val end: Long, val allDay: Boolean, val rrule: String?, val color: Int?, val colorKey: String?, val reminders: List<Int>,
        /** time zone the times are kept in (null = the phone's) */
        val tz: String? = null,
    )

    fun load(ctx: Context, id: Long): Full? = LocalCal.find(id)?.let { e ->
        Full(e.id, LocalCal.ID, e.title, e.location, e.description, e.begin, e.end, e.allDay, e.rrule, e.color, null, e.reminders, e.tz)
    } ?: loadSystem(ctx, id)

    private fun loadSystem(ctx: Context, id: Long): Full? = runCatching {
        val proj = arrayOf(
            CalendarContract.Events.CALENDAR_ID, CalendarContract.Events.TITLE, CalendarContract.Events.EVENT_LOCATION,
            CalendarContract.Events.DESCRIPTION, CalendarContract.Events.DTSTART, CalendarContract.Events.DTEND,
            CalendarContract.Events.DURATION, CalendarContract.Events.ALL_DAY, CalendarContract.Events.RRULE,
            CalendarContract.Events.EVENT_COLOR, CalendarContract.Events.EVENT_COLOR_KEY, CalendarContract.Events.EVENT_TIMEZONE,
        )
        ctx.contentResolver.query(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id), proj, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return@use null
            val begin = c.getLong(4)
            val end = if (!c.isNull(5) && c.getLong(5) > 0) c.getLong(5) else begin + durationMs(c.getString(6))
            val rem = ctx.contentResolver.query(CalendarContract.Reminders.CONTENT_URI, arrayOf(CalendarContract.Reminders.MINUTES),
                "${CalendarContract.Reminders.EVENT_ID} = ?", arrayOf(id.toString()), null)?.use { r -> buildList { while (r.moveToNext()) add(r.getInt(0)) }.distinct().sorted() } ?: emptyList()
            Full(id, c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getString(3) ?: "", begin, end, c.getInt(7) == 1,
                c.getString(8), if (c.isNull(9)) null else c.getInt(9), c.getString(10), rem,
                c.getString(11)?.takeIf { c.getInt(7) != 1 && it != ZoneId.systemDefault().id })
        }
    }.getOrNull()

    /** "P3600S", "PT1H", "P1D" → milliseconds */
    private fun durationMs(d: String?): Long {
        if (d.isNullOrBlank()) return 3_600_000L
        return runCatching { java.time.Duration.parse(d.replace(Regex("^P(\\d+)S$"), "PT$1S")).toMillis() }.getOrElse {
            Regex("P(\\d+)D").find(d)?.groupValues?.get(1)?.toLongOrNull()?.times(86_400_000L) ?: 3_600_000L
        }
    }

    /** RRULE for the repeat choices of the event dialog. */
    val repeats = listOf(
        null to "Nie", "FREQ=DAILY" to "Täglich", "FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR" to "Werktags",
        "FREQ=WEEKLY" to "Wöchentlich", "FREQ=MONTHLY" to "Monatlich", "FREQ=YEARLY" to "Jährlich",
    )

    /**
     * Creates (editId == null) or updates an event. Returns null on success, or an error text.
     * [reminders]: minutes before (all-day: before midnight of the day), empty = none. [colorKey]/[color]: from [eventColors], both null = calendar colour.
     */
    fun insert(
        ctx: Context, title: String, location: String, date: LocalDate, start: LocalDateTime?, end: LocalDateTime?, allDay: Boolean,
        description: String = "", endDate: LocalDate = date, calId: Long? = null, reminders: List<Int> = emptyList(), rrule: String? = null,
        color: Int? = null, colorKey: String? = null, editId: Long? = null,
        /** time zone of [start]/[end] (null = the phone's); ignored for all-day events */
        tz: String? = null,
        /** gets the id of the saved event (for „Rückgängig“) */
        onId: (Long) -> Unit = {},
    ): String? {
        val tzId = tz?.let { runCatching { ZoneId.of(it) }.getOrNull() }
        if (calId == LocalCal.ID) {
            val z = if (allDay) ZoneOffset.UTC else tzId ?: ZoneId.systemDefault()
            val s = if (allDay) date.atStartOfDay(z) else (start ?: date.atTime(9, 0)).atZone(z)
            val e = if (allDay) maxOf(endDate, date).plusDays(1).atStartOfDay(z)
            else (end?.takeIf { it.isAfter(start ?: date.atTime(9, 0)) } ?: (start ?: date.atTime(9, 0)).plusHours(1)).atZone(z)
            // repeat rules the offline calendar can't do are refused instead of silently simplified
            val rule = if (rrule == null) null else LocalCal.normalizeRule(rrule, s.toInstant().toEpochMilli(), allDay) ?: return LocalCal.UNSUPPORTED
            val newId = editId ?: System.nanoTime()
            val old = editId?.let { LocalCal.find(it) }
            val sMs = s.toInstant().toEpochMilli()
            // single deleted/moved days and the end of a series stay; a moved series takes them along
            val shift = if (old != null) sMs - old.begin else 0L
            val ev = LocalEvent(newId, title, location, description, sMs,
                e.toInstant().toEpochMilli(), allDay, rule, color, reminders, old?.uid,
                if (allDay) null else tzId?.id)
            LocalCal.save(ctx, if (rule != null && old != null)
                // a new rule with its own end replaces an end set by „Dieser und folgende“
                LocalCal.withEx(ev, LocalCal.exMs(old).map { it + shift }, LocalCal.untilMs(old)?.let { it + shift }
                    ?.takeIf { rule == old.rrule || !(rule.contains("UNTIL=") || rule.contains("COUNT=")) }) else ev)
            onId(newId)
            return null
        }
        if (!canWrite(ctx)) return "Kein Zugriff auf den Kalender"
        val cal = calId ?: writableCalendar(ctx) ?: return "Kein beschreibbarer Kalender gefunden (bitte ein Google-Konto im Kalender einrichten)"
        val v = ContentValues()
        val s0: Long
        val e0: Long
        if (allDay) {
            s0 = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            e0 = maxOf(endDate, date).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            v.put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
            v.put(CalendarContract.Events.ALL_DAY, 1)
        } else {
            val z = tzId ?: ZoneId.systemDefault()
            val s = start ?: date.atTime(9, 0)
            val e = end?.takeIf { it.isAfter(s) } ?: s.plusHours(1)
            s0 = s.atZone(z).toInstant().toEpochMilli()
            e0 = e.atZone(z).toInstant().toEpochMilli()
            v.put(CalendarContract.Events.EVENT_TIMEZONE, z.id)
            v.put(CalendarContract.Events.ALL_DAY, 0)
        }
        v.put(CalendarContract.Events.DTSTART, s0)
        if (rrule != null) {
            // repeating events are stored with a duration instead of an end
            v.put(CalendarContract.Events.RRULE, rrule)
            v.put(CalendarContract.Events.DURATION, if (allDay) "P${(e0 - s0) / 86_400_000L}D" else "P${(e0 - s0) / 1000}S")
            v.putNull(CalendarContract.Events.DTEND)
        } else {
            v.put(CalendarContract.Events.DTEND, e0)
            if (editId != null) { v.putNull(CalendarContract.Events.RRULE); v.putNull(CalendarContract.Events.DURATION) }
        }
        v.put(CalendarContract.Events.TITLE, title)
        v.put(CalendarContract.Events.EVENT_LOCATION, location)
        v.put(CalendarContract.Events.DESCRIPTION, description)
        v.put(CalendarContract.Events.CALENDAR_ID, cal)
        when {
            colorKey != null -> v.put(CalendarContract.Events.EVENT_COLOR_KEY, colorKey)
            color != null -> v.put(CalendarContract.Events.EVENT_COLOR, color)
            editId != null -> { v.putNull(CalendarContract.Events.EVENT_COLOR_KEY); v.putNull(CalendarContract.Events.EVENT_COLOR) }
        }
        v.put(CalendarContract.Events.HAS_ALARM, if (reminders.isNotEmpty()) 1 else 0)
        return runCatching {
            val id = if (editId == null) {
                val uri = ctx.contentResolver.insert(CalendarContract.Events.CONTENT_URI, v) ?: return "Speichern fehlgeschlagen"
                ContentUris.parseId(uri)
            } else {
                ctx.contentResolver.update(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, editId), v, null, null)
                ctx.contentResolver.delete(CalendarContract.Reminders.CONTENT_URI, "${CalendarContract.Reminders.EVENT_ID} = ?", arrayOf(editId.toString()))
                editId
            }
            reminders.distinct().forEach { m ->
                ctx.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, ContentValues().apply {
                    put(CalendarContract.Reminders.EVENT_ID, id)
                    put(CalendarContract.Reminders.MINUTES, m)
                    put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                })
            }
            Store.calVersion++
            onId(id)
            null
        }.getOrElse { "Speichern fehlgeschlagen: ${ErrorText.of(it)}" }
    }

    fun delete(ctx: Context, id: Long): Boolean = if (LocalCal.find(id) != null) LocalCal.delete(ctx, id) else runCatching {
        ctx.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id), null, null) > 0
    }.getOrDefault(false).also { if (it) Store.calVersion++ }

    // ---------------------------------------------------------------- .ics export (picked together 11A)

    /** One event as it is written to an .ics file (series with their rule and left-out days). */
    fun toIcs(ctx: Context, id: Long): IcsEvent? {
        LocalCal.find(id)?.let { return localIcs(it) }
        val f = load(ctx, id) ?: return null
        return IcsEvent(f.title, f.location, f.description, f.begin, f.end, f.allDay,
            if (f.allDay) "UTC" else f.tz ?: ZoneId.systemDefault().id, f.rrule, alarms = f.reminders)
    }

    private fun localIcs(e: LocalEvent): IcsEvent {
        val until = LocalCal.untilMs(e)
        val rule = e.rrule?.let { r ->
            if (until == null) r else CalSeries.untilRule(r, until, e.allDay)
        }
        return IcsEvent(e.title, e.location, e.description, e.begin, e.end, e.allDay,
            if (e.allDay) "UTC" else e.tz ?: ZoneId.systemDefault().id, rule, uid = e.uid ?: "local-${e.id}@multi-app",
            exdates = if (e.rrule != null) LocalCal.exMs(e) else emptyList(), alarms = e.reminders)
    }

    /**
     * Events of the calendars [calIds] for Kalender ⋮ › Exportieren (.ics), between [from] and [to] (both null = everything).
     * Series are written once with their rule, so they count if any part of them falls into the range.
     */
    fun exportEvents(ctx: Context, calIds: Set<Long>, from: LocalDate?, to: LocalDate?): List<IcsEvent> {
        val zone = ZoneId.systemDefault()
        val fromMs = from?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: Long.MIN_VALUE
        val toMs = to?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE
        val out = mutableListOf<IcsEvent>()
        if (LocalCal.ID in calIds) Store.localEvents.forEach { e ->
            val until = LocalCal.untilMs(e)
            val inRange = e.begin < toMs && (if (e.rrule != null) (until == null || until > fromMs) else e.end > fromMs)
            if (inRange) out += localIcs(e)
        }
        val sys = calIds - LocalCal.ID
        if (sys.isNotEmpty() && canRead(ctx) && !offlineOnly(ctx)) runCatching { out += phoneEvents(ctx, sys, fromMs, toMs) }
        return out.sortedBy { it.start }
    }

    /** Events of the phone calendars [sys] with their colour and the reminders of [alarms] (event number → minutes before). Throws when Android's calendar doesn't answer. */
    fun phoneEvents(ctx: Context, sys: Set<Long>, fromMs: Long = Long.MIN_VALUE, toMs: Long = Long.MAX_VALUE, alarms: Map<Long, List<Int>> = emptyMap()): List<IcsEvent> {
        if (sys.isEmpty()) return emptyList()
        val zone = ZoneId.systemDefault()
        val proj = arrayOf(
            CalendarContract.Events.TITLE, CalendarContract.Events.EVENT_LOCATION, CalendarContract.Events.DESCRIPTION,
            CalendarContract.Events.DTSTART, CalendarContract.Events.DTEND, CalendarContract.Events.DURATION,
            CalendarContract.Events.ALL_DAY, CalendarContract.Events.RRULE, CalendarContract.Events.EXDATE,
            CalendarContract.Events.EVENT_TIMEZONE, CalendarContract.Events.UID_2445, CalendarContract.Events._ID,
            CalendarContract.Events.LAST_DATE, CalendarContract.Events.ORIGINAL_ID, CalendarContract.Events.ORIGINAL_INSTANCE_TIME,
            CalendarContract.Events.STATUS, CalendarContract.Events.EVENT_COLOR,
        )
        // single dates of a series that were deleted or moved are rows of their own: series id → the dates it leaves out
        val left = HashMap<Long, MutableList<Long>>()
        val rows = mutableListOf<Pair<Long, IcsEvent>>()
        val sel = "${CalendarContract.Events.CALENDAR_ID} IN (${sys.joinToString(",")}) AND ${CalendarContract.Events.DELETED} = 0"
        (ctx.contentResolver.query(CalendarContract.Events.CONTENT_URI, proj, sel, null, "${CalendarContract.Events.DTSTART} ASC") ?: throw IllegalStateException("Kalender nicht lesbar")).use { c ->
            while (c.moveToNext()) {
                if (!c.isNull(13) && !c.isNull(14)) left.getOrPut(c.getLong(13)) { mutableListOf() } += c.getLong(14)
                if (!c.isNull(15) && c.getInt(15) == CalendarContract.Events.STATUS_CANCELED) continue
                val begin = c.getLong(3)
                val end = if (!c.isNull(4) && c.getLong(4) > 0) c.getLong(4) else begin + durationMs(c.getString(5))
                val allDay = c.getInt(6) == 1
                val rrule = c.getString(7)?.takeIf { it.isNotBlank() }
                val last = if (c.isNull(12)) null else c.getLong(12)
                val inRange = begin < toMs && (if (rrule != null) (last == null || last > fromMs) else end > fromMs)
                if (!inRange) continue
                rows += c.getLong(11) to IcsEvent(c.getString(0) ?: "", c.getString(1) ?: "", c.getString(2) ?: "", begin, end, allDay,
                    if (allDay) "UTC" else c.getString(9) ?: zone.id, rrule,
                    uid = c.getString(10)?.takeIf { it.isNotBlank() && c.isNull(13) } ?: "cal-${c.getLong(11)}@multi-app",
                    exdates = c.getString(8)?.let { exdates(it) } ?: emptyList(),
                    alarms = alarms[c.getLong(11)].orEmpty(), color = if (c.isNull(16)) null else c.getInt(16))
            }
        }
        return rows.map { (id, e) -> left[id]?.takeIf { e.rrule != null }?.let { e.copy(exdates = (e.exdates + it).distinct().sorted()) } ?: e }
    }

    /** Android's EXDATE text ("20270112T170000Z,20270119T170000Z" or dates) → epoch ms. */
    private fun exdates(v: String): List<Long> = v.split(',', '\n').mapNotNull { raw ->
        val t = raw.trim().substringAfter(':')
        runCatching {
            if (t.length == 8) LocalDate.parse(t, java.time.format.DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            else LocalDateTime.parse(t.take(15), java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
                .atZone(if (t.endsWith("Z")) ZoneOffset.UTC else ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull()
    }
}
