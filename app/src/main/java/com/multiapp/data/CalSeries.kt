package com.multiapp.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Deleting or moving one occurrence of a repeating event (picked p6 1A): only this one, this and the following
 * ones, or the whole series, like Google Kalender. Works for the offline calendar (exceptions and an end kept in
 * the app) and for the phone's calendars (Android exception events and an UNTIL in the rule).
 * Every change returns an undo that puts back exactly what was there before.
 */
object CalSeries {
    enum class Scope { ONE, FOLLOWING, ALL }

    /** Result: null error = done; [undo] restores the state before. */
    class Done(val error: String?, val undo: (() -> Unit)? = null)

    private fun bad(msg: String) = Done(msg)

    // ------------------------------------------------------------------------------------------------ delete

    /** Deletes the occurrence starting at [occ] ([ONE]), it and all later ones ([FOLLOWING]); ALL is handled by the caller. */
    fun delete(ctx: Context, f: CalendarRepo.Full, occ: Long, scope: Scope): Done {
        val local = LocalCal.find(f.id)
        if (local != null) {
            val old = local
            val changed = when (scope) {
                Scope.ONE -> old.copy(ex = (old.ex + occ).distinct())
                Scope.FOLLOWING -> if (occ <= old.begin) null else old.copy(until = occ)
                Scope.ALL -> null
            } ?: return bad("ALL")
            LocalCal.save(ctx, changed)
            return Done(null) { LocalCal.save(ctx, old) }
        }
        return when (scope) {
            Scope.ONE -> {
                val v = ContentValues().apply {
                    put(CalendarContract.Events.ORIGINAL_INSTANCE_TIME, occ)
                    put(CalendarContract.Events.STATUS, CalendarContract.Events.STATUS_CANCELED)
                }
                val exId = insertException(ctx, f.id, v) ?: return bad("Löschen nicht möglich")
                Store.calVersion++
                Done(null) { deleteSystem(ctx, exId) }
            }
            Scope.FOLLOWING -> {
                if (occ <= f.begin || f.rrule == null) return bad("ALL")
                val oldRule = f.rrule
                if (!setRule(ctx, f, untilRule(oldRule, occ, f.allDay))) return bad("Löschen nicht möglich")
                Done(null) { setRule(ctx, f, oldRule) }
            }
            Scope.ALL -> bad("ALL")
        }
    }

    // ------------------------------------------------------------------------------------------------ move

    /**
     * Moves the occurrence starting at [occ] to [newBegin]..[newEnd] ([ONE]) or splits the series there and lets
     * the new part start at [newBegin] ([FOLLOWING]). ALL is handled by the caller.
     */
    fun move(ctx: Context, f: CalendarRepo.Full, occ: Long, newBegin: Long, newEnd: Long, scope: Scope): Done {
        val local = LocalCal.find(f.id)
        if (local != null) {
            val old = local
            when (scope) {
                Scope.ONE -> {
                    val single = old.copy(id = System.nanoTime(), begin = newBegin, end = newEnd, rrule = null, uid = null, ex = emptyList(), until = null)
                    LocalCal.save(ctx, old.copy(ex = (old.ex + occ).distinct()))
                    LocalCal.save(ctx, single)
                    Attachments.copy(ctx, Attachments.eventKey(old.id), Attachments.eventKey(single.id))
                    return Done(null) {
                        LocalCal.delete(ctx, single.id); LocalCal.save(ctx, old)
                        Attachments.removeAll(ctx, Attachments.eventKey(single.id))
                    }
                }
                Scope.FOLLOWING -> {
                    if (occ <= old.begin) return bad("ALL")
                    val shift = newBegin - occ
                    val rest = old.copy(id = System.nanoTime(), begin = newBegin, end = newEnd, uid = null,
                        ex = old.ex.filter { it > occ }.map { it + shift }, until = old.until?.let { it + shift })
                    LocalCal.save(ctx, old.copy(until = occ))
                    LocalCal.save(ctx, rest)
                    Attachments.copy(ctx, Attachments.eventKey(old.id), Attachments.eventKey(rest.id))
                    return Done(null) {
                        LocalCal.delete(ctx, rest.id); LocalCal.save(ctx, old)
                        Attachments.removeAll(ctx, Attachments.eventKey(rest.id))
                    }
                }
                Scope.ALL -> return bad("ALL")
            }
        }
        when (scope) {
            Scope.ONE -> {
                val v = ContentValues().apply {
                    put(CalendarContract.Events.ORIGINAL_INSTANCE_TIME, occ)
                    put(CalendarContract.Events.DTSTART, newBegin)
                    put(CalendarContract.Events.DTEND, newEnd)
                    if (f.allDay) put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
                }
                val exId = insertException(ctx, f.id, v) ?: return bad("Verschieben nicht möglich")
                Attachments.copy(ctx, Attachments.eventKey(f.id), Attachments.eventKey(exId))
                Store.calVersion++
                return Done(null) { deleteSystem(ctx, exId); Attachments.removeAll(ctx, Attachments.eventKey(exId)) }
            }
            Scope.FOLLOWING -> {
                val oldRule = f.rrule ?: return bad("ALL")
                if (occ <= f.begin) return bad("ALL")
                if (!setRule(ctx, f, untilRule(oldRule, occ, f.allDay))) return bad("Verschieben nicht möglich")
                // the new part repeats on; a count of the old rule can't be split, so it runs without one
                val restRule = stripParts(oldRule, setOf("COUNT"))
                val z = com.multiapp.screens.zoneOf(f)
                val b = Instant.ofEpochMilli(newBegin).atZone(z)
                val e = Instant.ofEpochMilli(newEnd).atZone(z)
                val ed = Instant.ofEpochMilli(maxOf(newBegin, newEnd - if (f.allDay) 1 else 0)).atZone(z)
                var newId: Long? = null
                val err = CalendarRepo.insert(ctx, f.title, f.location, b.toLocalDate(), if (f.allDay) null else b.toLocalDateTime(),
                    if (f.allDay) null else e.toLocalDateTime(), f.allDay, f.description, ed.toLocalDate(), f.calId, f.reminders, restRule,
                    f.color, f.colorKey, tz = f.tz, onId = { newId = it })
                val nid = newId
                if (err != null || nid == null) { setRule(ctx, f, oldRule); return bad(err ?: "Verschieben nicht möglich") }
                Attachments.copy(ctx, Attachments.eventKey(f.id), Attachments.eventKey(nid))
                return Done(null) {
                    CalendarRepo.delete(ctx, nid); setRule(ctx, f, oldRule)
                    Attachments.removeAll(ctx, Attachments.eventKey(nid))
                }
            }
            Scope.ALL -> return bad("ALL")
        }
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private fun insertException(ctx: Context, eventId: Long, v: ContentValues): Long? = runCatching {
        val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_EXCEPTION_URI, eventId)
        ctx.contentResolver.insert(uri, v)?.let { ContentUris.parseId(it) }
    }.getOrNull()

    private fun deleteSystem(ctx: Context, id: Long) {
        runCatching { ctx.contentResolver.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id), null, null) }
        Store.calVersion++
    }

    private fun setRule(ctx: Context, f: CalendarRepo.Full, rule: String): Boolean = runCatching {
        val v = ContentValues().apply {
            put(CalendarContract.Events.RRULE, rule)
            put(CalendarContract.Events.DTSTART, f.begin)
        }
        ctx.contentResolver.update(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, f.id), v, null, null) > 0
    }.getOrDefault(false).also { if (it) Store.calVersion++ }

    /** [rule] that stops before the occurrence at [occ]. */
    fun untilRule(rule: String, occ: Long, allDay: Boolean): String {
        val until = if (allDay) Instant.ofEpochMilli(occ).atZone(ZoneOffset.UTC).toLocalDate().minusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE)
        else DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").format(Instant.ofEpochMilli(occ - 1000).atZone(ZoneOffset.UTC))
        return stripParts(rule, setOf("UNTIL", "COUNT")) + ";UNTIL=" + until
    }

    private fun stripParts(rule: String, drop: Set<String>): String =
        rule.removePrefix("RRULE:").split(';').filter { it.isNotBlank() && it.substringBefore('=').trim().uppercase() !in drop }.joinToString(";")
}
