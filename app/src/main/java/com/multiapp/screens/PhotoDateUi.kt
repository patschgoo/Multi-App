package com.multiapp.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.Gallery
import com.multiapp.data.Media
import com.multiapp.data.PhotoDates
import com.multiapp.ui.toast
import java.time.ZoneId

/**
 * „Datum ändern“ for one or many photos, or [fromName] „Datum aus Dateiname übernehmen“ (picked feature 14C).
 * Both show what will change (old → new) before anything is written.
 */
@Composable
fun PhotoDateDialog(items: List<Media>, fromName: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val runner = rememberGalleryRunner()
    val zone = remember { ZoneId.systemDefault() }
    var busy by remember { mutableStateOf(false) }
    if (items.isEmpty()) { androidx.compose.runtime.LaunchedEffect(Unit) { onClose() }; return }
    val first = items.first()
    var date by remember { mutableStateOf(if (first.time > 0) java.time.Instant.ofEpochMilli(first.time).atZone(zone).toLocalDate()
        .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy")) else "") }
    // several photos: empty time = each keeps its own time of day, so their order stays
    var time by remember { mutableStateOf(if (items.size == 1 && first.time > 0) java.time.Instant.ofEpochMilli(first.time).atZone(zone).toLocalTime()
        .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) else "") }

    /** photo to its new time (null: nothing found / nothing to change) */
    val plan: List<Pair<Media, Long?>> = if (fromName) remember(items) {
        items.map { m -> m to PhotoDates.fromName(m.name)?.let { PhotoDates.toMillis(it, zone, m.time.takeIf { t -> t > 0 }) } }
    } else {
        val typed = PhotoDates.parseTyped(date, time)
        items.map { m ->
            m to typed?.let { (d, t) ->
                val tod = t ?: if (m.time > 0) java.time.Instant.ofEpochMilli(m.time).atZone(zone).toLocalTime() else java.time.LocalTime.NOON
                d.atTime(tod).atZone(zone).toInstant().toEpochMilli()
            }
        }
    }
    // only real changes (a minute or more)
    val todo = plan.mapNotNull { (m, t) -> t?.takeIf { kotlin.math.abs(it - m.time) >= 60_000 }?.let { m to it } }

    // HEIC photos, videos …: the date can't go into the file, only Multi-App remembers it (second check 15)
    val onlyHere = todo.count { !Gallery.takesDate(it.first) }

    fun apply() {
        busy = true
        runner.run("date", { Gallery.setDates(ctx, todo) }) { d ->
            busy = false
            toast(ctx, when {
                d.ok > 0 && d.failed == 0 && onlyHere == d.ok -> "Neues Datum gemerkt, nur in Multi-App"
                d.ok > 0 && d.failed == 0 -> if (d.ok == 1) "Datum geändert" else "Datum bei ${d.ok} Fotos geändert"
                d.ok > 0 -> "Datum bei ${if (d.ok == 1) "1 Foto" else "${d.ok} Fotos"} geändert, ${d.failed} ${if (d.failed == 1) "ging" else "gingen"} nicht"
                d.failed > 0 -> "Datum konnte nicht geändert werden."
                else -> "Nichts geändert"
            })
            onClose()
        }
    }

    AlertDialog(onDismissRequest = { if (!busy) onClose() },
        title = { Text(if (fromName) "Datum aus Dateiname" else "Datum ändern") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!fromName) {
                    OutlinedTextField(date, { date = it }, label = { Text("Datum") }, placeholder = { Text("TT.MM.JJJJ") }, singleLine = true,
                        isError = PhotoDates.parseTyped(date, "") == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(time, { time = it }, label = { Text("Uhrzeit") }, placeholder = { Text(if (items.size > 1) "leer: Uhrzeit bleibt" else "HH:MM") },
                        singleLine = true, isError = time.isNotBlank() && PhotoDates.parseTyped(date, time) == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                // the preview: what each photo gets
                Text(if (todo.isEmpty()) (if (fromName) "In den Namen wurde kein neues Datum gefunden." else "Keine Änderung.")
                    else "${todo.size} von ${items.size} ${if (items.size == 1) "Foto" else "Fotos"} bekommen ein neues Datum:",
                    style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.fillMaxWidth()) {
                    // the first ones are enough to see what happens
                    plan.take(40).forEach { (m, t) ->
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(m.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row {
                                Text(if (m.time > 0) PhotoDates.show(m.time, zone) else "ohne Datum", Modifier.width(132.dp),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if (t == null) "→ kein Datum im Namen" else "→ " + PhotoDates.show(t, zone),
                                    style = MaterialTheme.typography.bodySmall, color = if (t == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                if (plan.size > 40) Text("und ${plan.size - 40} weitere", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (onlyHere > 0) Text((if (onlyHere == todo.size) "" else "${com.multiapp.ui.anz(onlyHere, "Datei")} davon: ") +
                    "In HEIC-Fotos und Videos lässt sich das Datum nicht hineinschreiben. Multi-App merkt sich das neue Datum und zeigt es in der Galerie; andere Apps zeigen weiter das alte.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                if (onlyHere < todo.size || todo.isEmpty()) Text("Schreibt das Aufnahmedatum ins Foto (EXIF) und setzt die Zeit der Datei.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            if (busy) CircularProgressIndicator(Modifier.padding(8.dp))
            else TextButton(onClick = { apply() }, enabled = todo.isNotEmpty()) { Text("Übernehmen") }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = !busy) { Text("Abbrechen") } })
}
