package com.multiapp.screens

import com.multiapp.ui.anz

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.multiapp.data.AppLock
import com.multiapp.data.DailyCopies
import com.multiapp.data.Reminders
import com.multiapp.data.Store
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.Icons

/** One earlier state of the app data for the list "Frühere Stände". */
private class Stand(val file: File, val time: Long, val tasks: Int, val notes: Int, val beforeRestore: Boolean)

private fun standLabel(time: Long) = SimpleDateFormat("EEE, dd.MM.yyyy, HH:mm", Locale.GERMANY).format(Date(time))

/** Reads the safety copies (newest first). Blocking: call off the main thread. */
private fun stands(filesDir: File): List<Stand> {
    val dir = DailyCopies.dir(filesDir)
    fun info(f: File, before: Boolean): Stand {
        val o = runCatching { JSONObject(f.readText()) }.getOrNull()
        return Stand(f, f.lastModified(), o?.optJSONArray("tasks")?.length() ?: 0, o?.optJSONArray("notes")?.length() ?: 0, before)
    }
    return listOfNotNull(DailyCopies.beforeRestore(dir)?.let { info(it, true) }) + DailyCopies.list(dir).map { info(it.file, false) }
}

/** Replaces the app data with a safety copy. */
private suspend fun restoreStand(ctx: android.content.Context, f: File, label: String) {
    val r = withContext(Dispatchers.IO) { runCatching { f.readText() } }.mapCatching { Store.restore(it) }
    r.onSuccess { bad ->
        Reminders.rescheduleAll(ctx)
        toast(ctx, "Stand vom $label wiederhergestellt" + if (bad > 0) " ($bad beschädigte Einträge übersprungen)" else "")
    }.onFailure { toast(ctx, "Wiederherstellen fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}") }
}

/** Einstellungen › Sicherung › Frühere Stände: the daily copies on the phone, to go back to one. */
@Composable
fun SafetyCopiesSection() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val list by produceState<List<Stand>?>(null, tick) { value = withContext(Dispatchers.IO) { stands(ctx.filesDir) } }
    var ask by remember { mutableStateOf<Stand?>(null) }
    // long run 8A: single things out of an earlier state
    var look by remember { mutableStateOf<Pair<Stand, String>?>(null) }
    look?.let { (s, json) -> BackupLookPage("Stand vom ${standLabel(s.time)}", json, null) { look = null; tick++ } }
    Text("Multi-App legt jeden Tag eine Kopie deiner Daten auf dem Handy ab (die letzten 7 Tage, ohne Internet). „Ansehen“ holt einzelne Dinge zurück, „Zurückholen“ den ganzen Stand.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val l = list
    if (l != null && l.isEmpty()) com.multiapp.ui.EmptyState(Icons.Rounded.History, MaterialTheme.colorScheme.primary, "Noch keine früheren Stände",
        "Die erste Kopie entsteht, wenn du an einem neuen Tag etwas änderst.", Modifier.padding(top = 8.dp), size = com.multiapp.ui.EmptySize.SECTION)
    l?.forEach { s ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (s.beforeRestore) "Vor der letzten Wiederherstellung" else standLabel(s.time))
                Text((if (s.beforeRestore) standLabel(s.time) + " · " else "") + "${anz(s.tasks, "Aufgabe")} · ${anz(s.notes, "Notiz")}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { scope.launch { withContext(Dispatchers.IO) { runCatching { s.file.readText() } }.onSuccess { look = s to it } } }) { Text("Ansehen") }
            TextButton(onClick = { ask = s }) { Text("Zurückholen") }
        }
    }
    ask?.let { s ->
        val label = standLabel(s.time)
        ConfirmDialog("Früheren Stand wiederherstellen?",
            "Aufgaben, Notizen und Einstellungen werden durch den Stand vom $label ersetzt. Der jetzige Stand bleibt als „Vor der letzten Wiederherstellung“ in dieser Liste.",
            "Wiederherstellen", { ask = null }) {
            ask = null
            scope.launch { restoreStand(ctx, s.file, label); tick++ }
        }
    }
}

/** Shown once when data.json could not be read completely (damaged file or entries). */
@Composable
fun DataProblemDialog() {
    val p = Store.loadProblem ?: return
    if (AppLock.blocks(notes = false)) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val latest = remember { DailyCopies.list(DailyCopies.dir(ctx.filesDir)).firstOrNull() }
    var busy by remember { mutableStateOf(false) }
    val what = if (p.whole) "Die Datei mit deinen Daten ist beschädigt, die App startet leer."
        else "${p.skipped} ${if (p.skipped == 1) "Eintrag ist" else "Einträge sind"} beschädigt und fehlen, alles andere ist da."
    val kept = if (p.keptAs != null) " Die beschädigte Datei wird aufgehoben." else ""
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Daten konnten nicht vollständig gelesen werden") },
        text = {
            Column {
                Text(what + kept + if (latest != null) " Du kannst den Stand vom ${standLabel(latest.time)} wiederherstellen." else "")
                if (latest == null) {
                    Text("Eine frühere Kopie auf dem Handy gibt es noch nicht. Hast du eine Sicherungsdatei, kannst du sie hier wiederherstellen.",
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    RestoreButton("Sicherungsdatei wählen", Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = {
            val go = com.multiapp.ui.Act("So weitermachen", enabled = !busy) { Store.continueAfterProblem() }
            if (latest == null) com.multiapp.ui.DialogButtons(go)
            else com.multiapp.ui.DialogButtons(com.multiapp.ui.Act("Letzte Sicherung wiederherstellen", enabled = !busy) {
                busy = true
                scope.launch { restoreStand(ctx, latest.file, standLabel(latest.time)); busy = false }
            }, go)
        },
    )
}
