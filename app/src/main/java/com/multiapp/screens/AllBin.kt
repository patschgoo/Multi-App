package com.multiapp.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.multiapp.data.AppLock
import com.multiapp.data.Attachments
import com.multiapp.data.CalendarRepo
import com.multiapp.data.Cards
import com.multiapp.data.Expenses
import com.multiapp.data.HabitMath
import com.multiapp.data.ItemTrash
import com.multiapp.data.Reminders
import com.multiapp.data.Store
import com.multiapp.ui.Mod
import com.multiapp.ui.anz
import com.multiapp.ui.deDate
import com.multiapp.ui.fmtSize
import com.multiapp.ui.relDay
import com.multiapp.ui.toast
import java.time.Instant
import java.time.format.DateTimeFormatter

/** What the Papierkorb for typed things holds (long run 5A). */
enum class BinKind(val label: String) { TASKS("Aufgaben"), NOTES("Notizen"), EVENTS("Termine"), HABITS("Gewohnheiten"),
    EXPENSES("Ausgaben"), CARDS("Karten"), STICKERS("Sticker"), PODCASTS("Podcasts");

    /** the kind in [ItemTrash]; tasks and notes have their own lists */
    val item get() = when (this) {
        TASKS, NOTES -> null
        EVENTS -> ItemTrash.Kind.EVENT
        HABITS -> ItemTrash.Kind.HABIT
        EXPENSES -> ItemTrash.Kind.EXPENSE
        CARDS -> ItemTrash.Kind.CARD
        STICKERS -> ItemTrash.Kind.STICKER
        PODCASTS -> ItemTrash.Kind.PODCAST
    }
}

private fun daysLeft(at: Long) = (Store.TASK_TRASH_DAYS - ((System.currentTimeMillis() - at) / 86_400_000L)).coerceAtLeast(0).toInt()

/** Notes stay out of sight here too while they are locked. */
private fun notesHidden() = AppLock.blocks(notes = true)

/** How many things of [kind] are in the bin (null = all), for the menu entries. */
internal fun binCount(kind: BinKind?): Int = when (kind) {
    BinKind.TASKS -> Store.taskTrash.size
    BinKind.NOTES -> if (notesHidden()) 0 else Store.noteTrash.size
    null -> BinKind.entries.sumOf { binCount(it) }
    else -> Store.itemTrash.count { it.kind == kind.item }
}

/** „Papierkorb“ or „Papierkorb (3)“ for a menu. */
internal fun binLabel(kind: BinKind?): String = binCount(kind).let { if (it == 0) "Papierkorb" else "Papierkorb ($it)" }

private fun eventSub(f: CalendarRepo.Full): String {
    val z = zoneOf(f)
    val b = Instant.ofEpochMilli(f.begin).atZone(z)
    return "Termin · " + b.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) + (if (f.allDay) "" else ", " + b.format(DateTimeFormatter.ofPattern("HH:mm"))) +
        if (f.rrule != null) " · Serie" else ""
}

private fun recordsOf(kind: BinKind): List<BinRecord> = when (kind) {
    BinKind.TASKS -> Store.taskTrash.toList().map { (t, at) -> BinRecord(t.id, t.title, t.list, at, daysLeft(at), Icons.Rounded.TaskAlt, Mod.AUFGABEN.color) }
    BinKind.NOTES -> if (notesHidden()) emptyList() else Store.noteTrash.toList().map { (n, at) ->
        BinRecord(n.id, n.displayTitle, if (n.locked) "Gesperrt" else (if (n.checklist) n.items.joinToString(", ") { it.title } else n.body).replace("\n", " ").take(60),
            at, daysLeft(at), Icons.Rounded.StickyNote2, Mod.NOTIZEN.color)
    }
    BinKind.EVENTS -> Store.itemTrash.filter { it.kind == ItemTrash.Kind.EVENT }.mapNotNull { i ->
        runCatching { ItemTrash.event(i).let { BinRecord(i.id, it.title.ifBlank { "Ohne Titel" }, eventSub(it), i.at, daysLeft(i.at), Icons.Rounded.Event, Mod.KALENDER.color) } }.getOrNull()
    }
    BinKind.HABITS -> Store.itemTrash.filter { it.kind == ItemTrash.Kind.HABIT }.mapNotNull { i ->
        runCatching { ItemTrash.habit(i).let { BinRecord(i.id, listOf(it.emoji, it.name).filter { s -> s.isNotBlank() }.joinToString(" "), "Gewohnheit, ${anz(it.done.size, "Tag")} abgehakt",
            i.at, daysLeft(i.at), Icons.Rounded.LocalFireDepartment, Color(it.color)) } }.getOrNull()
    }
    BinKind.EXPENSES -> typed(kind, Icons.Rounded.Payments, ToolPart.AUSGABEN.color) { ItemTrash.expense(it).let { e -> "${e.shop.ifBlank { e.cat }}, ${Expenses.money(e.cents, e.cur)}" to "Ausgabe · ${e.date.deDate()}" } }
    BinKind.CARDS -> typed(kind, Icons.Rounded.CreditCard, ToolPart.KARTEN.color) { ItemTrash.card(it).let { c -> c.name.ifBlank { c.code.ifBlank { "Karte" } } to "Karte" } }
    BinKind.STICKERS -> typed(kind, StickerIcon, CutPink) { i ->
        val z = if (i.data.optLong("z") > 0) " · ${fmtSize(i.data.optLong("z"))}" else ""
        ItemTrash.pack(i)?.let { p -> p.name to "Paket mit ${anz(p.stickers.size, "Sticker")}$z" } ?: (stickerName(i) to "Sticker$z")
    }
    BinKind.PODCASTS -> typed(kind, Icons.Rounded.Podcasts, Color(0xFF9C5FC9)) { ItemTrash.show(it).title.ifBlank { "Podcast" } to "Podcast, Folgen bleiben gehört" }
}

private fun typed(kind: BinKind, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, text: (ItemTrash.Item) -> Pair<String, String>): List<BinRecord> =
    Store.itemTrash.filter { it.kind == kind.item }.mapNotNull { i -> runCatching { text(i).let { (t, s) -> BinRecord(i.id, t, s, i.at, daysLeft(i.at), icon, color) } }.getOrNull() }

/** What is written on it, else the pack it was in. */
private fun stickerName(i: ItemTrash.Item): String =
    ItemTrash.stickers(i)[0].look.texts.firstOrNull { !it.emoji && it.text.isNotBlank() }?.text?.replace("\n", " ") ?: "Aus „${i.data.optString("pn")}“"

/** The same page over an area that has no room for a page of its own. */
@Composable
fun AllBinWindow(start: BinKind, onClose: () -> Unit) =
    androidx.compose.ui.window.Dialog(onClose, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { AllBin(start, onClose) }
    }

/**
 * One Papierkorb for everything typed: tasks, notes, events, habits, expenses, cards, stickers and podcasts, 30 days each. Opened from an area it starts with
 * that kind; the chips show the others.
 */
@Composable
fun AllBin(start: BinKind?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var only by rememberSaveable { mutableStateOf(start) }
    val all = BinKind.entries.associateWith { recordsOf(it) }
    val recs = only?.let { all.getValue(it) } ?: all.values.flatten()
    fun kindOf(id: Long) = all.entries.firstOrNull { (_, l) -> l.any { it.id == id } }?.key

    RecordBin("Papierkorb", recs, onBack = onClose,
        onRestore = { ids ->
            var err: String? = null
            ids.forEach { id ->
                when (kindOf(id)) {
                    BinKind.TASKS -> Store.restoreTask(id)
                    BinKind.NOTES -> Store.restoreNote(id)
                                        BinKind.EVENTS -> ItemTrash.find(id)?.let { i -> restoreEvent(ctx, i)?.let { err = it } }
                    null -> {}
                    else -> ItemTrash.find(id)?.let { ItemTrash.restore(ctx, it) }
                }
            }
            toast(ctx, err ?: if (ids.size == 1) "Wiederhergestellt" else "${anz(ids.size, "Element")} wiederhergestellt")
        },
        onForever = { ids ->
            val kinds = ids.groupBy { kindOf(it) }
            kinds[BinKind.NOTES]?.forEach { Store.purgeNote(it) }
            kinds[BinKind.TASKS]?.let { l ->
                Store.taskTrash.removeAll { it.first.id in l }; Store.save()
                // their attachments go with them (p6 5A)
                val app = ctx.applicationContext; Thread { l.forEach { Attachments.removeAll(app, Attachments.taskKey(it)) } }.start()
            }
            kinds.filterKeys { it?.item != null }.values.flatten().takeIf { it.isNotEmpty() }?.let { ItemTrash.purge(ctx, it) }
        },
        chips = {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(only == null, { only = null }, { Text("Alles") })
                BinKind.entries.forEach { k -> FilterChip(only == k, { only = k }, { Text(k.label) }) }
            }
        },
    ) { id -> BinPreview(id, kindOf(id)) }
}

/** The deleted thing itself, only to read. */
@Composable
private fun BinPreview(id: Long, kind: BinKind?) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    @Composable fun Head(t: String) = Text(t, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(vertical = 8.dp))
    when (kind) {
        BinKind.TASKS -> Store.taskTrash.firstOrNull { it.first.id == id }?.first?.let { t ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (t.important) Icon(Icons.Rounded.Star, "Wichtig", Modifier.padding(end = 6.dp).size(20.dp), tint = Color(0xFFF6C344))
                    Head(t.title)
                }
                Text(listOfNotNull(t.list, t.dueDate?.let { relDay(it) }).joinToString(" · "), color = muted)
                t.steps.forEach { Text((if (it.done) "☑ " else "☐ ") + it.title, Modifier.padding(top = 4.dp)) }
                if (t.note.isNotBlank()) Text(t.note, Modifier.padding(top = 10.dp))
            }
        }
        BinKind.NOTES -> Store.noteTrash.firstOrNull { it.first.id == id }?.first?.let { n ->
            Column {
                Head(n.displayTitle)
                when {
                    n.locked -> Text("Gesperrte Notiz: nach dem Wiederherstellen mit dem Passwort öffnen.", color = muted)
                    n.checklist -> n.items.forEach { Text((if (it.done) "☑ " else "☐ ") + it.title, Modifier.padding(vertical = 2.dp)) }
                    else -> Text(n.body)
                }
            }
        }
        BinKind.EVENTS -> ItemTrash.find(id)?.let { ItemTrash.event(it) }?.let { f ->
            Column {
                Head(f.title.ifBlank { "Ohne Titel" })
                Text(eventSub(f), color = muted)
                if (f.location.isNotBlank()) Text(f.location, Modifier.padding(top = 6.dp))
                if (f.description.isNotBlank()) Text(f.description, Modifier.padding(top = 10.dp))
            }
        }
        BinKind.EXPENSES -> ItemTrash.find(id)?.let { ItemTrash.expense(it) }?.let { e ->
            Column {
                Head(Expenses.money(e.cents, e.cur))
                Text(listOf(e.shop, e.cat, e.date.deDate()).filter { it.isNotBlank() }.joinToString(" · "), color = muted)
                if (e.note.isNotBlank()) Text(e.note, Modifier.padding(top = 10.dp))
            }
        }
        BinKind.CARDS -> ItemTrash.find(id)?.let { ItemTrash.card(it) }?.let { c ->
            Column {
                Head(c.name.ifBlank { "Karte" })
                Text(listOf(Cards.kindName(c.format), c.code).filter { it.isNotBlank() }.joinToString(" · "), color = muted)
                if (c.note.isNotBlank()) Text(c.note, Modifier.padding(top = 10.dp))
            }
        }
        BinKind.STICKERS -> ItemTrash.find(id)?.let { i ->
            Column {
                Head(ItemTrash.pack(i)?.name ?: stickerName(i))
                ItemTrash.stickers(i).chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) { row.forEach { StickerView(it, Modifier.size(if (ItemTrash.pack(i) == null) 170.dp else 68.dp)) } }
                }
                Text("Beim Wiederherstellen kommt alles in das alte Paket zurück.", Modifier.padding(top = 10.dp), color = muted)
            }
        }
        BinKind.PODCASTS -> ItemTrash.find(id)?.let { ItemTrash.show(it) }?.let { s ->
            Column {
                Head(s.title)
                if (s.author.isNotBlank()) Text(s.author, color = muted)
                Text("Beim Wiederherstellen ist er wieder abonniert, gehörte Folgen bleiben gehört. Geladene Folgen werden neu geladen.", Modifier.padding(top = 10.dp))
            }
        }
        BinKind.HABITS -> ItemTrash.find(id)?.let { ItemTrash.habit(it) }?.let { h ->
            Column {
                Head(listOf(h.emoji, h.name).filter { it.isNotBlank() }.joinToString(" "))
                Text("${anz(h.done.size, "Tag")} abgehakt · beste Serie ${HabitMath.best(h)}", color = muted)
                if (h.goalText.isNotBlank()) Text(h.goalText, Modifier.padding(top = 6.dp))
                Text("Beim Wiederherstellen kommt alles zurück. Die Tage im Papierkorb zählen wie eine Pause.", Modifier.padding(top = 10.dp))
            }
        }
        null -> {}
    }
}
