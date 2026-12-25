package com.multiapp.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multiapp.data.Alarm
import com.multiapp.data.AlarmImport
import com.multiapp.data.AlarmText
import com.multiapp.data.Clock
import com.multiapp.ui.Choice
import com.multiapp.ui.ChoiceSheet
import com.multiapp.ui.TimePick
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime

/** Reads the pictures in the background, then shows the list to check (or says why not). */
fun readAlarmPictures(ctx: android.content.Context, scope: CoroutineScope, uris: List<Uri>, after: () -> Unit = {}) {
    if (uris.isEmpty() || AlarmImport.busy) return
    AlarmImport.busy = true
    scope.launch {
        val l = withContext(Dispatchers.IO) { runCatching { AlarmImport.read(ctx, uris) }.getOrNull() }
        AlarmImport.busy = false
        when {
            l == null -> toast(ctx, "Die Bilder konnten nicht gelesen werden")
            l.isEmpty() -> toast(ctx, "Keine Uhrzeiten in den Bildern gefunden")
            else -> { Clock.load(ctx); AlarmImport.show(l) }
        }
        after()
    }
}

/** Uhr › ⋮ › „Wecker aus Bildern …“: Android's photo picker, several at once. */
@Composable
fun rememberAlarmPictures(): () -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { readAlarmPictures(ctx, scope, it) }
    return { runCatching { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }.onFailure { toast(ctx, "Keine Bilder-Auswahl auf diesem Handy") } }
}

/** Uhr › ⋮ › „Aus anderer Uhr-App …“: which app, what happens, then Android's switch for the reader. */
@Composable
fun AlarmReadIntro(pkg: String? = null, onPictures: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val apps = remember { AlarmImport.apps(ctx) }
    var app by remember { mutableStateOf(apps.firstOrNull { it.pkg == pkg } ?: apps.singleOrNull()) }
    if (apps.isEmpty()) {
        AlertDialog(onDismissRequest = onDismiss, title = { Text("Keine andere Uhr-App gefunden") },
            text = { Text("Mit einem Screenshot geht es trotzdem: „Wecker aus Bildern …“.") },
            confirmButton = { TextButton(onClick = { onDismiss(); onPictures() }) { Text("Bilder wählen") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
        return
    }
    val a = app
    if (a == null) {
        ChoiceSheet("Aus welcher Uhr-App?", apps.map { Choice(it.pkg, it.name, Icons.Rounded.Alarm) }, selected = null, onDismiss = { if (app == null) onDismiss() }) { p ->
            app = apps.first { it.pkg == p }
        }
        return
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Wecker aus „${a.name}“ lesen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Multi-App öffnet „${a.name}“, liest die Liste vom Bildschirm und scrollt selbst durch. Danach prüfst du alles hier.")
                Text("Android verlangt dafür die Bedienungshilfe. Schalte auf der nächsten Seite „Multi-App: Wecker lesen“ ein. Nach dem Lesen schaltet sie sich selbst wieder aus.",
                    color = com.multiapp.ui.Status.ACHTUNG.fg())
                Text("Ist der Schalter grau: App-Info › ⋮ › „Eingeschränkte Einstellungen zulassen“, dann noch einmal.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))) }
                }) { Text("App-Info öffnen") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                AlarmImport.request(ctx, a.pkg)
                if (runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }.isFailure) {
                    AlarmImport.endRequest(ctx); toast(ctx, "Die Einstellungen konnten nicht geöffnet werden")
                }
                onDismiss()
            }) { Text("Weiter") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

private class Row1(f: AlarmText.Found) { var f by mutableStateOf(f) }

/** Everything of the import that Uhr shows: reading, the list to check, and what was added. [onAdded] = alarms were added. */
@Composable
fun AlarmImportHost(onAdded: () -> Unit) {
    val ctx = LocalContext.current
    if (AlarmImport.busy) AlertDialog(onDismissRequest = {}, confirmButton = {}, text = {
        Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp)); Text("Wecker werden gelesen …", Modifier.padding(start = 16.dp)) }
    })
    var added by remember { mutableStateOf<List<Alarm>?>(null) }
    added?.let { l -> AddedPage(l) { added = null } }
    val list = AlarmImport.found ?: return
    if (list.isEmpty()) {
        AlertDialog(onDismissRequest = { AlarmImport.found = null }, title = { Text("Keine Wecker gefunden") },
            text = { Text("Auf dem Bildschirm der anderen App standen keine Wecker, die ich lesen konnte. Versuch es mit einem Screenshot: ⋮ › „Wecker aus Bildern …“.") },
            confirmButton = { TextButton(onClick = { AlarmImport.found = null }) { Text("OK") } })
        return
    }
    val rows = remember(list) { mutableStateListOf<Row1>().apply { list.forEach { add(Row1(it)) } } }
    var edit by remember { mutableStateOf<Row1?>(null) }
    val n = rows.count { it.f.pick }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val warn = com.multiapp.ui.Status.ACHTUNG.fg()
    Dialog(onDismissRequest = { AlarmImport.found = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(com.multiapp.ui.overPage()).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { AlarmImport.found = null }) { Icon(Icons.Rounded.Close, "Abbrechen") }
                Text("${rows.size} Wecker gefunden", Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = { val on = n < rows.size; rows.forEach { it.f = it.f.copy(pick = on) } }) { Text(if (n < rows.size) "Alle" else "Keine") }
            }
            Text((if (AlarmImport.pictures > 1) "Aus ${AlarmImport.pictures} Bildern. Doppelte sind schon weg. " else "") + "Antippen zum Ändern.",
                Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = muted)
            LazyColumn(Modifier.weight(1f)) {
                itemsIndexed(rows) { _, r ->
                    val f = r.f
                    Row(Modifier.fillMaxWidth().clickable { edit = r }.padding(start = 8.dp, end = 18.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(f.pick, { r.f = f.copy(pick = it) })
                        Column(Modifier.weight(1f).padding(start = 6.dp)) {
                            Text(if (f.partial) "%02d:%d?".format(f.hour, f.minute / 10) else "%02d:%02d".format(f.hour, f.minute), fontSize = 28.sp, fontWeight = FontWeight.Light,
                                color = if (f.partial) warn else MaterialTheme.colorScheme.onSurface)
                            Text(listOf(f.label, Clock.daysLabel(AlarmText.toAlarm(f, 0))).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = muted)
                            f.doubt?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = warn) }
                        }
                        Switch(f.on == true, { r.f = f.copy(on = it, doubt = f.doubt?.takeIf { d -> !d.startsWith("An oder") }) })
                    }
                }
            }
            Button(onClick = {
                val l = rows.filter { it.f.pick }.map { AlarmText.toAlarm(it.f, Clock.newId()) }
                l.forEach { Clock.upsert(ctx, it) }
                // the guide „Umzug von alten Apps“ remembers what came from the old clock
                if (AlarmImport.fromClock) (AlarmImport.lastPkg ?: AlarmImport.apps(ctx).singleOrNull()?.pkg)?.let { com.multiapp.data.Switching.tookAlarms(ctx, it, l, rows.size) }
                AlarmImport.found = null; added = l
                onAdded()
            }, enabled = n > 0, modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 52.dp)) { Text("$n Wecker übernehmen") }
        }
        edit?.let { r -> EditFound(r.f, onDismiss = { edit = null }) { r.f = it; edit = null } }
    }
}

private val DAYS = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

@Composable
private fun EditFound(f: AlarmText.Found, onDismiss: () -> Unit, onOk: (AlarmText.Found) -> Unit) {
    var x by remember { mutableStateOf(f) }
    var time by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Wecker ändern") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(onClick = { time = true }, shape = rs(14), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Text("%02d:%02d".format(x.hour, x.minute), Modifier.padding(10.dp), fontSize = 40.sp, fontWeight = FontWeight.Light, textAlign = TextAlign.Center)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    DAYS.forEachIndexed { i, l ->
                        val on = i + 1 in x.days
                        Box(Modifier.size(34.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent)
                            .border(1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable { x = x.copy(days = if (on) x.days - (i + 1) else x.days + (i + 1), date = null) }, contentAlignment = Alignment.Center) {
                            Text(l, style = MaterialTheme.typography.labelMedium, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                Text(Clock.daysLabel(AlarmText.toAlarm(x, 0)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(x.label, { x = x.copy(label = it.take(60)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Name") })
            }
        },
        confirmButton = { TextButton(onClick = { onOk(x.copy(partial = false, doubt = null, pick = true)) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
    if (time) TimePick(LocalTime.of(x.hour, x.minute), onDismiss = { time = false }) { x = x.copy(hour = it.hour, minute = it.minute) }
}

/** „3 Wecker übernommen“, with the reminder that the old clock still rings too. */
@Composable
private fun AddedPage(l: List<Alarm>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val on = l.count { it.on }
    val old = remember { if (AlarmImport.fromClock) AlarmImport.apps(ctx) else emptyList() }
    var which by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("${l.size} Wecker übernommen") },
        text = {
            Row {
                Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.primary)
                Text(when {
                    on == 0 -> "Alle sind ausgeschaltet, wie im Bild. Schalte ein, was du brauchst."
                    !AlarmImport.fromClock -> if (on == 1) "Einer ist an und klingelt." else "$on sind an und klingeln."
                    else -> (if (on == 1) "1 Wecker ist an. Schalte ihn" else "$on Wecker sind an. Schalte sie") + " in deiner alten Uhr aus, sonst klingeln beide."
                }, Modifier.padding(start = 12.dp))
            }
        },
        confirmButton = {
            if (on > 0 && old.isNotEmpty()) TextButton(onClick = { if (old.size == 1) { AlarmImport.open(ctx, old[0].pkg); onDismiss() } else which = true }) { Text("Alte Uhr öffnen") }
            else TextButton(onClick = onDismiss) { Text("Fertig") }
        },
        dismissButton = { if (on > 0 && old.isNotEmpty()) TextButton(onClick = onDismiss) { Text("Fertig") } })
    if (which) ChoiceSheet("Welche Uhr öffnen?", old.map { Choice(it.pkg, it.name, Icons.Rounded.Alarm) }, selected = null, onDismiss = { which = false }) { p ->
        AlarmImport.open(ctx, p); onDismiss()
    }
}
