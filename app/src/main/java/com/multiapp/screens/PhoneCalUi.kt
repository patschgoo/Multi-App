package com.multiapp.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import com.multiapp.data.CalendarRepo
import com.multiapp.data.Importers
import com.multiapp.data.LocalCal
import com.multiapp.data.PhoneCal
import com.multiapp.ui.Act
import com.multiapp.ui.DialogButtons
import com.multiapp.ui.anz
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** After restoring a Sicherung with a copy of the phone calendars: which of them, and into which calendar (picked 2026-12-23, 10A). */
@Composable
fun PhoneCalAsk() {
    val sources = PhoneCal.waiting ?: return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val canWrite = remember(tick) { CalendarRepo.canWrite(ctx) && CalendarRepo.canRead(ctx) }
    val cals by produceState<List<CalendarRepo.Cal>>(emptyList(), tick) {
        value = withContext(Dispatchers.IO) { (if (CalendarRepo.canWrite(ctx)) CalendarRepo.ownCalendars(ctx) else emptyList()) +
            CalendarRepo.writableCalendars(ctx).filter { it.id == LocalCal.ID } }
    }
    var skip by remember(sources) { mutableStateOf(emptySet<Int>()) }
    var chosen by remember { mutableStateOf<Long?>(null) }
    // the calendar they came from, when this phone has it too
    val target = chosen?.takeIf { id -> cals.any { it.id == id } }
        ?: cals.firstOrNull { c -> sources.any { it.name == c.name && it.account == c.account } }?.id ?: cals.firstOrNull()?.id
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Termine aus dem Handy-Kalender") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("In der Sicherung ist eine Kopie. Holt dein Konto (z. B. Google) die Termine auf diesem Handy von selbst zurück, brauchst du sie nicht. Was schon da ist, wird nicht doppelt eingetragen.",
                    style = MaterialTheme.typography.bodyMedium)
                sources.forEachIndexed { i, s ->
                    val on = i !in skip
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp).toggleable(on, enabled = !busy) { skip = if (it) skip - i else skip + i }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(on, null, Modifier.padding(end = 12.dp, top = 6.dp, bottom = 6.dp))
                        Column {
                            Text(s.name.ifBlank { "Kalender" })
                            Text(listOfNotNull(anz(s.events.size, "Termin"), s.account.takeIf { it.isNotBlank() && it != s.name }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text("In Kalender", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
                cals.forEach { c ->
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp).selectable(target == c.id, enabled = !busy) { chosen = c.id }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(target == c.id, null, Modifier.padding(end = 12.dp, top = 6.dp, bottom = 6.dp))
                        Column {
                            Text(c.name)
                            if (c.account.isNotBlank() && c.account != c.name) Text(c.account, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (!canWrite) TextButton(onClick = { perm.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) }) { Text("Handy-Kalender erlauben") }
            }
        },
        confirmButton = {
            DialogButtons(Act(if (busy) "Trägt ein …" else "Eintragen", enabled = !busy && target != null && skip.size < sources.size) {
                val cal = target ?: return@Act
                busy = true
                scope.launch {
                    val take = sources.filterIndexed { i, _ -> i !in skip }.flatMap { it.events }
                    val r = runCatching {
                        val new = withContext(Dispatchers.IO) { PhoneCal.missing(ctx, take) }
                        // the offline calendar's list belongs to the main thread
                        new.size to if (cal == LocalCal.ID) Importers.insertEvents(ctx, cal, new) else withContext(Dispatchers.IO) { Importers.insertEvents(ctx, cal, new) }
                    }
                    busy = false
                    r.onSuccess { (n, res) ->
                        val done = res.added + res.updated
                        toast(ctx, buildList {
                            add("${anz(done, "Termin")} eingetragen")
                            if (take.size > n) add("${take.size - n} waren schon da")
                            if (n > done) add("${n - done} nicht übernommen")
                        }.joinToString(", "), if (n > done) com.multiapp.ui.MsgKind.WARN else com.multiapp.ui.MsgKind.OK)
                        // left-out calendars stay for another choice
                        PhoneCal.waiting = sources.filterIndexed { i, _ -> i in skip }.ifEmpty { null }
                    }.onFailure { toast(ctx, "Eintragen fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}") }
                }
            }, Act("Weglassen", enabled = !busy) { PhoneCal.waiting = null })
        },
    )
}
