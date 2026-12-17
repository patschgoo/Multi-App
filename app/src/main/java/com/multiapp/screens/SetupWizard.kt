package com.multiapp.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.multiapp.data.CalendarRepo
import com.multiapp.data.LocalCal
import com.multiapp.data.Store

private class Step(val icon: ImageVector, val title: String, val sub: String, val content: @Composable () -> Unit)

/**
 * Short first-start setup. Every step can be skipped; everything can be changed later in Einstellungen.
 * [onDone] is called when the person finishes or skips the rest.
 */
@Composable
fun SetupWizard(onDone: () -> Unit) {
    var i by remember { mutableIntStateOf(0) }
    val steps = listOf(
        Step(Icons.Rounded.Restore, "Willkommen bei Multi-App", "Kalender, Aufgaben, Notizen, Dateien, Archive und Rechner in einer App. Ein paar kurze Fragen, alles lässt sich später in den Einstellungen ändern.") {
            Text("Schon eine Sicherung vom alten Handy, aus Google Drive oder von der SD-Karte?", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            RestoreButton("Aus Sicherung wiederherstellen")
            Text("Sonst einfach weiter. Alle Funktionen erklärt die Hilfe unter Einstellungen › Hilfe.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        },
        Step(Icons.Rounded.Palette, "Aussehen", "Hell, dunkel und deine Farbe.") { LookSection() },
        Step(Icons.Rounded.CalendarMonth, "Kalender", "Wo sollen deine Termine liegen?") { CalendarChoice() },
        Step(Icons.Rounded.Celebration, "Feiertage", "Land und Region für Feiertage, und welche besonderen Tage der Kalender zeigt. Wird offline berechnet, nur Länder mit „online“ werden geladen.") { HolidayPrefs() },
        Step(Icons.Rounded.VerifiedUser, "Berechtigungen", "Nur was du nutzen willst. Ohne Berechtigung bleibt der Teil einfach leer.") { PermissionsContent() },
        Step(Icons.Rounded.Public, "Online-Funktionen", "Alles ist aus, bis du es einschaltest. Die empfohlenen lohnen sich.") { OnlineContent() },
        Step(Icons.Rounded.Lock, "Sperre", "Die ganze App oder nur die Notizen mit Fingerabdruck oder Passwort schützen.") { LockSection() },
        Step(Icons.Rounded.Dashboard, "Startseite", "Was auf der Startseite zu sehen ist.") { CustomizeContent(scroll = false) },
    )
    val last = i == steps.lastIndex
    BackHandler(enabled = i > 0) { i-- }
    val step = steps[i]
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            // Progress: one evenly spaced dot per step
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                steps.indices.forEach { k ->
                    Box(Modifier.weight(1f).height(4.dp).background(
                        if (k <= i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(2.dp)))
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(52.dp)) {
                    Icon(step.icon, null, Modifier.padding(13.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Text(step.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp))
                Text(step.sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) { step.content() }
                }
                Spacer(Modifier.height(16.dp))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!last) TextButton(onClick = onDone) { Text("Rest überspringen") }
                Spacer(Modifier.weight(1f))
                if (i > 0) TextButton(onClick = { i-- }) { Text("Zurück") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { if (last) onDone() else i++ }) { Text(if (last) "Fertig" else "Weiter") }
            }
        }
    }
}

/** System calendars (synced with Google etc.), the offline calendar inside Multi-App, or both. */
@Composable
private fun CalendarChoice() {
    val ctx = LocalContext.current
    var mode by remember {
        mutableStateOf(when {
            Store.settings.lastCal == LocalCal.ID && CalendarRepo.canRead(ctx) -> 2
            Store.settings.lastCal == LocalCal.ID -> 1
            else -> 0
        })
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Store.calVersion++ }
    fun pick(m: Int) {
        mode = m
        Store.settings = Store.settings.copy(lastCal = if (m == 0) null else LocalCal.ID); Store.save()
        if (m != 1 && !CalendarRepo.canRead(ctx)) perm.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
        Store.calVersion++
    }
    listOf(
        Triple(0, "Handy-Kalender", "Die Kalender auf deinem Handy, z. B. Google Kalender. Synchronisiert mit deinem Konto."),
        Triple(1, "Nur in Multi-App (offline)", "Termine bleiben in der App auf diesem Handy, ohne Konto und ohne Internet. In der Sicherung mit drin."),
        Triple(2, "Beides", "Alle Termine zusammen. Neue Termine landen im Multi-App-Kalender, beim Anlegen kannst du wechseln."),
    ).forEach { (m, title, sub) ->
        val sel = mode == m
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .border(if (sel) 2.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .selectable(sel) { pick(m) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(sel, { pick(m) })
            Column(Modifier.padding(start = 6.dp)) {
                Text(title, fontWeight = FontWeight.Medium)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
