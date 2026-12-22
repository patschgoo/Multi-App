package com.multiapp.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.multiapp.data.TaskMore

/** Einstellungen › Aufgaben: @tag chips and the snooze buttons of reminders (features 10C, 13A). */
@Composable
fun TaskExtrasPrefs() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { TaskMore.ensure(ctx) }
    PrefSwitch("Schlagwörter als Chips", "„@büro“ im Titel: eine Reihe mit den Schlagwörtern und eigenen Ansichten über der Liste",
        TaskMore.tagChips, def = true) { TaskMore.changeTagChips(it) }
    SnoozePrefs()
}

/** The snooze buttons of reminders; also on the „Einfach“ page of Erinnerungen. */
@Composable
internal fun SnoozePrefs() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { TaskMore.ensure(ctx) }
    val keys = TaskMore.SNOOZE_CHOICES
    val names = keys.map { TaskMore.label(it) }
    val cur = TaskMore.snooze
    listOf("Schlummern: 1. Knopf", "Schlummern: 2. Knopf", "Schlummern: 3. Knopf").forEachIndexed { i, title ->
        val sel = cur.getOrNull(i)?.let { keys.indexOf(it) } ?: -1
        PrefChoice(title, if (i == 0) "In Erinnerungen an Aufgaben, Termine und Notizen; der erste gilt auch beim Klingeln wie ein Wecker"
            else if (i == 2) "Bei Aufgaben zeigt Android neben „Erledigt“ nur zwei Knöpfe" else null,
            names, sel.coerceAtLeast(0), def = keys.indexOf(TaskMore.DEFAULT_SNOOZE[i])) { k ->
            val l = cur.toMutableList()
            while (l.size <= i) l.add(TaskMore.DEFAULT_SNOOZE[l.size])
            l[i] = keys[k]
            TaskMore.changeSnooze(l)
        }
    }
}
