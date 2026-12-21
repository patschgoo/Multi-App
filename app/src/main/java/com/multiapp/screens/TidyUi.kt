package com.multiapp.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.multiapp.data.FileOps
import com.multiapp.data.Tidy
import com.multiapp.ui.anz
import com.multiapp.ui.fmtSize
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Dateien › Speicheranalyse › Aufräum-Regeln (Zusammenspiel 17A): rules that tidy up while the phone charges.
 * Everything goes into the Papierkorb; all rules start off.
 */
@Composable
fun TidyRules(onAccess: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Tidy.load(ctx) } }
    val askNotif = com.multiapp.ui.rememberNotificationAsk()
    val r = Tidy.rules
    val s = Tidy.stats
    val access = FileOps.hasAccess()
    fun set(n: Tidy.Rules) = Tidy.set(ctx, n)
    // what the rules would do right now
    val preview by produceState<Triple<Int, Long, Int>?>(null, r, access) {
        value = if (!access || !r.any) null else withContext(Dispatchers.IO) { runCatching { Tidy.preview(ctx, r) }.getOrNull() }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Alles landet im Papierkorb, nichts wird gleich gelöscht. Läuft nur, während das Handy lädt.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
        if (!access) Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("Die Regeln brauchen Zugriff auf alle Dateien.", color = MaterialTheme.colorScheme.onErrorContainer)
                TextButton(onClick = onAccess) { Text("Zugriff erlauben") }
            }
        }
        Rule("Screenshots älter als ${ageLabel(r.shotDays)}", "→ Papierkorb", r.shots) { set(r.copy(shots = it)) }
        if (r.shots) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 4.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 30, 90, 365).forEach { d -> FilterChip(r.shotDays == d, { set(r.copy(shotDays = d)) }, label = { Text(chipLabel(d)) }) }
        }
        Rule("Installer, die schon installiert sind", "nur im Download-Ordner · → Papierkorb", r.installers) { set(r.copy(installers = it)) }
        Rule("Downloads nach Art sortieren", "Bilder, PDFs, Archive, Apps … in eigene Ordner im Download-Ordner", r.sortDownloads) { set(r.copy(sortDownloads = it)) }
        Rule("Wöchentliche Zusammenfassung", "„1,2 GB aufgeräumt“ als Benachrichtigung, nur wenn etwas aufgeräumt wurde", r.weekly) {
            set(r.copy(weekly = it)); if (it) askNotif()
        }
        Spacer(Modifier.height(8.dp))
        if (!r.any) Text("Alle Regeln sind aus.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else {
            preview?.let { (n, bytes, sorted) ->
                val parts = listOfNotNull(
                    if (n > 0) "${anz(n, "Datei")} (${fmtSize(bytes)}) in den Papierkorb" else null,
                    if (sorted > 0) "${anz(sorted, "Datei")} in Ordner sortieren" else null,
                )
                Text(if (parts.isEmpty()) "Gerade gibt es nichts aufzuräumen." else "Beim nächsten Laden: " + parts.joinToString(", ") + ".",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 4.dp))
            }
            OutlinedButton(onClick = { Tidy.runSoon(ctx); toast(ctx, "Läuft, sobald das Handy lädt") }, enabled = access, modifier = Modifier.padding(top = 4.dp)) {
                Icon(Icons.Rounded.CleaningServices, null); Text("Jetzt aufräumen", Modifier.padding(start = 8.dp))
            }
        }
        if (s.lastRun > 0) Text(
            "Zuletzt: " + java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, java.util.Locale.GERMANY).format(java.util.Date(s.lastRun)) +
                (if (s.totalBytes > 0) " · insgesamt ${fmtSize(s.totalBytes)} freigemacht" else ""),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(96.dp))
    }
}

private fun chipLabel(d: Int) = when (d) { 7 -> "1 Woche"; 30 -> "30 Tage"; 90 -> "3 Monate"; 365 -> "1 Jahr"; else -> "$d Tage" }

private fun ageLabel(d: Int) = when (d) { 7 -> "1 Woche"; 30 -> "30 Tagen"; 90 -> "3 Monaten"; 365 -> "1 Jahr"; else -> "$d Tagen" }

@Composable
private fun Rule(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, onChange)
    }
}
