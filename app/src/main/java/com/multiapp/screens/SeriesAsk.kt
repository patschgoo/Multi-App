package com.multiapp.screens

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.multiapp.data.Attachments
import com.multiapp.data.CalSeries
import com.multiapp.data.CalendarRepo
import com.multiapp.data.Ev
import com.multiapp.data.Store
import com.multiapp.ui.Choice
import com.multiapp.ui.ChoiceSheet
import com.multiapp.ui.toast
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * „Nur dieser Termin / Dieser und folgende / Alle Termine“ for a repeating event (picked p6 1A).
 * Shown by [SeriesAskHost] in the calendar; anything in the calendar can ask through [ask].
 */
object SeriesAsk {
    class Ask(val title: String, val run: (CalSeries.Scope) -> Unit)
    var pending by mutableStateOf<Ask?>(null)
    fun ask(title: String, run: (CalSeries.Scope) -> Unit) { pending = Ask(title, run) }
}

@Composable
fun SeriesAskHost() {
    val a = SeriesAsk.pending ?: return
    // from the bottom, one tap applies (picked 2A)
    ChoiceSheet(a.title, listOf(
        Choice(CalSeries.Scope.ONE, "Nur dieser Termin", Icons.Rounded.Event),
        Choice(CalSeries.Scope.FOLLOWING, "Dieser und folgende Termine", Icons.Rounded.EventRepeat),
        Choice(CalSeries.Scope.ALL, "Alle Termine", Icons.Rounded.DateRange),
    ), selected = null, onDismiss = { if (SeriesAsk.pending === a) SeriesAsk.pending = null }) { scope ->
        SeriesAsk.pending = null
        a.run(scope)
    }
}

/** Deletes an event; a repeating one asks which occurrences first. Every way offers „Rückgängig“. */
internal fun deleteEventAsk(ctx: Context, e: Ev) {
    val f = CalendarRepo.load(ctx, e.id)
    if (f?.rrule == null) { deleteWholeEvent(ctx, e.id, f); return }
    SeriesAsk.ask("Wiederkehrenden Termin löschen") { scope ->
        if (scope == CalSeries.Scope.ALL) { deleteWholeEvent(ctx, e.id, f); return@ask }
        val kept = CalSeries.keepBefore(ctx, f, e.begin, scope)
        val d = CalSeries.delete(ctx, f, e.begin, scope)
        if (d.error != null) kept?.let { com.multiapp.data.ItemTrash.drop(it) }
        when {
            d.error == "ALL" -> deleteWholeEvent(ctx, e.id, f)
            d.error != null -> toast(ctx, d.error)
            else -> {
                Store.calVersion++
                com.multiapp.ui.Undo.show(if (scope == CalSeries.Scope.ONE) "Termin gelöscht" else "Termine ab hier gelöscht") {
                    d.undo?.invoke(); kept?.let { com.multiapp.data.ItemTrash.drop(it) }; Store.calVersion++
                }
            }
        }
    }
}

/** The whole event (a series: all repeats). „Rückgängig“ saves it again; its attachments go with it. */
private fun deleteWholeEvent(ctx: Context, id: Long, f: CalendarRepo.Full?) {
    val kept = f?.let { CalSeries.keepBefore(ctx, it, it.begin, CalSeries.Scope.ALL) }
    if (!CalendarRepo.delete(ctx, id)) { kept?.let { com.multiapp.data.ItemTrash.drop(it) }; toast(ctx, "Löschen nicht möglich"); return }
    Store.calVersion++
    if (f == null) { toast(ctx, "Termin gelöscht"); return }
    com.multiapp.ui.Undo.show(if (f.rrule != null) "Serie gelöscht" else "Termin gelöscht") {
        // an event of the offline calendar comes back exactly as it was (left-out days, end of the series)
        val item = kept?.let { com.multiapp.data.ItemTrash.find(it) }
        if (item != null && com.multiapp.data.ItemTrash.isLocal(item)) { com.multiapp.data.ItemTrash.restore(ctx, item); Store.calVersion++; return@show }
        // saved again as a new event: its attachments move to the new id
        val err = saveFull(ctx, f, null) { nid -> Attachments.rekey(ctx, Attachments.eventKey(id), Attachments.eventKey(nid)) }
        if (err != null) toast(ctx, err) else kept?.let { com.multiapp.data.ItemTrash.drop(it) }
        Store.calVersion++
    }
}

/** Brings an event back from the Papierkorb. Null = done, else why not. */
internal fun restoreEvent(ctx: Context, i: com.multiapp.data.ItemTrash.Item): String? {
    if (com.multiapp.data.ItemTrash.isLocal(i)) { com.multiapp.data.ItemTrash.restore(ctx, i); Store.calVersion++; return null }
    val f = com.multiapp.data.ItemTrash.event(i)
    // a whole deleted event takes its attachments back; those of a series that still exists stay there
    val stillThere = CalendarRepo.load(ctx, i.src) != null
    val err = saveFull(ctx, f, null) { nid -> if (!stillThere) Attachments.rekey(ctx, Attachments.eventKey(i.src), Attachments.eventKey(nid)) }
    if (err == null) { com.multiapp.data.ItemTrash.drop(i.id); Store.calVersion++ }
    return err
}

/**
 * Moves the occurrence [e] by [days] and [minutes] (or with [resize] only its end by [minutes]). A repeating event
 * asks which occurrences first. [done] gets null on success, else an error text.
 */
internal fun moveEventAsk(ctx: Context, e: Ev, days: Long, minutes: Long, resize: Boolean, done: (String?) -> Unit = { it?.let { m -> toast(ctx, m) } }) {
    val f = CalendarRepo.load(ctx, e.id) ?: run { done("Termin nicht gefunden"); return }
    fun all() {
        val err = if (f.allDay && !resize) {
            val z = zoneOf(f)
            moveSeriesTo(ctx, f, Instant.ofEpochMilli(f.begin).atZone(z).toLocalDate().plusDays(days))
        } else shiftEvent(ctx, f, days, minutes, resize)
        if (err != null) { done(err); return }
        Store.calVersion++
        done(null)
        com.multiapp.ui.Undo.show(if (resize) "Dauer geändert" else if (f.rrule != null) "Serie verschoben" else "Termin verschoben") {
            saveFull(ctx, f, f.id)?.let { toast(ctx, it) }
            Store.calVersion++
        }
    }
    if (f.rrule == null) { all(); return }
    SeriesAsk.ask(if (resize) "Dauer ändern" else "Wiederkehrenden Termin verschieben") { scope ->
        if (scope == CalSeries.Scope.ALL) { all(); return@ask }
        val z = zoneOf(f)
        val len = e.end - e.begin
        val b = Instant.ofEpochMilli(e.begin).atZone(z)
        val nb = if (resize) b else b.plusDays(days).plusMinutes(minutes)
        val ne = if (resize) b.plusNanos((maxOf(len + minutes * 60_000L, 15 * 60_000L)) * 1_000_000L) else nb.plusNanos(len * 1_000_000L)
        val d = CalSeries.move(ctx, f, e.begin, nb.toInstant().toEpochMilli(), ne.toInstant().toEpochMilli(), scope)
        when {
            d.error == "ALL" -> all()
            d.error != null -> done(d.error)
            else -> {
                Store.calVersion++
                done(null)
                com.multiapp.ui.Undo.show(if (resize) "Dauer geändert" else if (scope == CalSeries.Scope.ONE) "Termin verschoben" else "Termine ab hier verschoben") {
                    d.undo?.invoke(); Store.calVersion++
                }
            }
        }
    }
}

/** „Verschieben auf …“ a day: the occurrence [e] lands on [to], same times. */
internal fun moveEventToDay(ctx: Context, e: Ev, to: LocalDate, done: (String?) -> Unit) =
    moveEventAsk(ctx, e, ChronoUnit.DAYS.between(e.startDate, to), 0, false, done)

/** Moves a whole event (or series) so that it starts on [to], same times and length. */
private fun moveSeriesTo(ctx: Context, f: CalendarRepo.Full, to: LocalDate): String? {
    val z = zoneOf(f)
    val b = Instant.ofEpochMilli(f.begin).atZone(z)
    val en = Instant.ofEpochMilli(maxOf(f.begin, f.end - if (f.allDay) 1 else 0)).atZone(z)
    val days = ChronoUnit.DAYS.between(b.toLocalDate(), to)
    return CalendarRepo.insert(ctx, f.title, f.location, to,
        if (f.allDay) null else b.toLocalDateTime().plusDays(days), if (f.allDay) null else Instant.ofEpochMilli(f.end).atZone(z).toLocalDateTime().plusDays(days),
        f.allDay, f.description, en.toLocalDate().plusDays(days), f.calId, f.reminders, com.multiapp.data.EvRules.moved(f.rrule, b.toLocalDate(), to),
        f.color, f.colorKey, editId = f.id, tz = f.tz)
}
