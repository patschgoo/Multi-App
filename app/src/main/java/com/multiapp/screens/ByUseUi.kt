package com.multiapp.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.multiapp.data.ByUse

/**
 * A move by hand while "Nach Nutzung sortieren" is on asks first (picked 1B): Ausschalten = your own
 * order counts, An lassen = what you moved stays pinned there and the rest keeps sorting (1C).
 * Once kept on, further moves in that place pin without asking until the app restarts.
 */
object ByUseAsk {
    private class Ask(val area: String, val then: (Boolean) -> Unit)
    private var pending by mutableStateOf<Ask?>(null)
    private val keep = mutableSetOf<String>()
    /** The open question, if any. */
    val open: Any? get() = pending

    fun ask(area: String, then: (keepOn: Boolean) -> Unit) {
        if (area in keep) then(true) else pending = Ask(area, then)
    }

    @Composable
    fun Host() {
        val a = pending ?: return
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("„Nach Nutzung“ ausschalten?") },
            text = {
                Text("Solange „Nach Nutzung sortieren“ an ist, sortiert die App selbst. Ausschalten: deine Reihenfolge gilt. " +
                    "An lassen: was du verschiebst, bleibt an dieser Stelle angeheftet, der Rest sortiert sich weiter.")
            },
            confirmButton = { TextButton(onClick = { pending = null; a.then(false) }) { Text("Ausschalten") } },
            dismissButton = { TextButton(onClick = { pending = null; keep += a.area; a.then(true) }) { Text("An lassen") } },
        )
    }
}

/** Moves [from] to [to] in [keys] (the list as shown): own order when sorting by use is off, otherwise asks first. */
fun byUseMove(area: String, keys: List<String>, from: Int, to: Int, saveOrder: (List<String>) -> Unit) {
    if (from !in keys.indices || to !in keys.indices || from == to) return
    val moved = keys.toMutableList().apply { add(to, removeAt(from)) }
    if (!ByUse.on(area)) { saveOrder(moved); return }
    ByUseAsk.ask(area) { keepOn ->
        if (keepOn) ByUse.pin(area, keys, from, to)
        else { ByUse.set(area, false); saveOrder(moved) }
    }
}

/** Pin shown on a pinned entry in an editor list; tap = let it sort by use again. */
@Composable
fun ByUsePin(area: String, key: String, label: String) {
    if (!ByUse.on(area) || !ByUse.pinned(area, key)) return
    IconButton(onClick = { ByUse.unpin(area, key) }, modifier = Modifier.size(36.dp)) {
        Icon(Icons.Rounded.PushPin, "$label lösen", tint = MaterialTheme.colorScheme.primary)
    }
}

/** One place's switch with a short explanation. */
@Composable
fun ByUseSwitch(area: String, title: String = "Nach Nutzung sortieren", onText: String, offText: String = "Aus: Die Reihenfolge bleibt, wie sie ist.") {
    val on = ByUse.on(area)
    Column {
        SwitchRow(title, on) { ByUse.set(area, it) }
        Text(if (on) onText + (if (ByUse.pins(area).isNotEmpty()) " Angeheftetes (Stecknadel) bleibt an seiner Stelle." else "") else offText,
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
    }
}

/** Einstellungen › Bedienung › Nach Nutzung sortieren: all places in one spot, each off by default. */
@Composable
fun ByUseSection() {
    ByUseSwitch(ByUse.TILES, "Startseite: Kacheln", "Die meistgenutzten Bereiche der letzten 4 Wochen stehen oben.", "Aus")
    ByUseSwitch(ByUse.PLUS, "Startseite: Plus-Menü", "Was du am meisten anlegst, steht unten beim Daumen.", "Aus")
    ByUseSwitch(ByUse.FILES, "Dateien: Kacheln der Übersicht", "Bilder, Videos, Audio … meistgenutzt vorn.", "Aus")
    ByUseSwitch(ByUse.CONV, "Rechner: Umrechner", "Länge, Gewicht, Währung … meistgenutzt vorn.", "Aus")
    ByUseSwitch(ByUse.TOOLS, "Werkzeuge", "PDF, Bilder, Scanner, QR-Code: meistgenutzt oben.", "Aus")
    ByUseSwitch(ByUse.TPL, "Notizen: Vorlagen", "Packliste, Einkauf …: meistgenutzt oben.", "Aus")
    Text("Etwas von Hand verschieben fragt, ob „Nach Nutzung“ aus soll oder das Verschobene dort angeheftet bleibt.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
