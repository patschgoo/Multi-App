package com.multiapp.data

import android.content.Intent
import android.provider.CalendarContract
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** A prefilled event that the event screen shows for editing before saving. */
data class EventDraft(
    val title: String = "",
    val location: String = "",
    val description: String = "",
    val date: LocalDate = LocalDate.now(),
    val endDate: LocalDate = date,
    val start: LocalTime? = null,
    val end: LocalTime? = null,
    val allDay: Boolean = false,
    /** True when another app asked to add the event: return to it afterwards. */
    val external: Boolean = false,
    /** Duplizieren: the event whose attachments the copy gets */
    val attFrom: Long? = null,
    /** the event's own time zone ([date], [start] and [end] are in it), e.g. from the world clock's „Als Termin“; null = the phone's */
    val tz: String? = null,
    /** how it repeats („jeden Montag“ typed or said), null = once */
    val rrule: String? = null,
) {
    companion object {
        /** Handed from MainActivity to the calendar screen. */
        @Volatile var pending: EventDraft? = null

        /** Reads an ACTION_INSERT intent ("Add to calendar" in other apps). */
        fun fromInsertIntent(i: Intent): EventDraft {
            val z = ZoneId.systemDefault()
            val allDay = i.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false)
            fun time(key: String): Long? {
                val v = i.extras?.get(key) ?: return null
                return when (v) {
                    is Long -> v
                    is Int -> v.toLong()
                    is String -> v.toLongOrNull()
                    else -> null
                }?.takeIf { it > 0 }
            }
            val b = time(CalendarContract.EXTRA_EVENT_BEGIN_TIME)
            val e = time(CalendarContract.EXTRA_EVENT_END_TIME)
            // All-day times are UTC midnight by convention.
            val zone = if (allDay) ZoneOffset.UTC else z
            val s = b?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) } ?: LocalDateTime.now().plusHours(1).withMinute(0)
            var en = e?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) } ?: s.plusHours(1)
            if (allDay && en.toLocalDate().isAfter(s.toLocalDate()) && en.toLocalTime() == LocalTime.MIDNIGHT) en = en.minusDays(1)
            return EventDraft(
                title = i.getStringExtra(CalendarContract.Events.TITLE).orEmpty(),
                location = i.getStringExtra(CalendarContract.Events.EVENT_LOCATION).orEmpty(),
                description = i.getStringExtra(CalendarContract.Events.DESCRIPTION).orEmpty(),
                date = s.toLocalDate(),
                endDate = maxOf(en.toLocalDate(), s.toLocalDate()),
                start = s.toLocalTime().withSecond(0).withNano(0),
                end = en.toLocalTime().withSecond(0).withNano(0),
                allDay = allDay,
                external = true,
            )
        }
    }
}
