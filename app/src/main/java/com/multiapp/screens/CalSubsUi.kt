package com.multiapp.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.CalSubs
import com.multiapp.data.Ev
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private val SUB_COLORS = listOf(0xFF8D6E63, 0xFFE67C73, 0xFFF6BF26, 0xFF33B679, 0xFF039BE5, 0xFF7986CB, 0xFF8E24AA, 0xFF616161).map { it.toInt() }
private val EVERY = listOf("Von Hand", "Täglich", "Wöchentlich")
/** the same inside a line („Abo · von Hand · nur WLAN“) */
private val EVERY_IN_LINE = listOf("von Hand", "täglich", "wöchentlich")

private fun lastText(ms: Long): String {
    if (ms <= 0) return "noch nie"
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val d = t.toLocalDate()
    val day = when (d) { LocalDate.now() -> "heute"; LocalDate.now().minusDays(1) -> "gestern"; else -> "%02d.%02d.".format(d.dayOfMonth, d.monthValue) }
    return "zuletzt $day %02d:%02d".format(t.hour, t.minute)
}

/**
 * Einstellungen › Kalender und Feiertage › Abonnierte Kalender (features 14B): the subscriptions, „Kalender abonnieren
 * (Link) …“ and a card about DAVx⁵ for calendars you want to edit.
 */
@Composable
fun CalSubsSection() {
    val ctx = LocalContext.current
    remember(Unit) { CalSubs.load(ctx) }
    CalSubs.version
    var add by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<CalSubs.Sub?>(null) }
    Column {
        Text("Ein Link (.ics oder webcal://) zu einem Abfuhrkalender, Spielplan oder Stundenplan bleibt so von selbst aktuell. Nur lesen, mit eigener Farbe. " +
            "Das ist eine Online-Funktion: Sie verbindet sich nur, wenn du hier einen Kalender abonnierst.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        CalSubs.subs.forEach { s ->
            Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { edit = s }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.RssFeed, null, tint = Color(s.color or 0xFF000000.toInt()), modifier = Modifier.size(24.dp))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(s.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull("Abo", EVERY_IN_LINE[s.every.coerceIn(0, 2)], if (s.wifiOnly) "nur WLAN" else null, lastText(s.lastOk)).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    s.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                }
                if (CalSubs.refreshing == s.num) androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
        Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { add = true }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AddLink, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Kalender abonnieren (Link) …")
                Text("Nur lesen, eigene Farbe", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // the help card (picked B): editable calendars come in through DAVx⁵ and then show up like any phone calendar
        Surface(shape = rs(14), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Row(Modifier.padding(12.dp)) {
                Icon(Icons.Rounded.Info, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Column(Modifier.padding(start = 10.dp)) {
                    Text("Zum Bearbeiten (CalDAV, Nextcloud …)", fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text("Die kostenlose App DAVx⁵ einrichten; ihre Kalender erscheinen dann automatisch hier wie jeder Kalender des Handys, und du kannst Termine darin anlegen und ändern.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    TextButton(onClick = {
                        val market = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=at.bitfire.davdroid"))
                        runCatching { ctx.startActivity(market) }.onFailure {
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.davx5.com"))) }
                        }
                    }) { Text("DAVx⁵ ansehen") }
                }
            }
        }
    }
    if (add) SubDialog(null) { add = false }
    edit?.let { s -> SubDialog(s) { edit = null } }
}

@Composable
private fun SubDialog(old: CalSubs.Sub?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(old?.name ?: "") }
    var url by remember { mutableStateOf(old?.url ?: "") }
    var color by remember { mutableIntStateOf(old?.color ?: SUB_COLORS.first()) }
    var every by remember { mutableIntStateOf(old?.every ?: 1) }
    var wifi by remember { mutableStateOf(old?.wifiOnly ?: true) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var askRemove by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Rounded.RssFeed, null) },
        title = { Text(if (old == null) "Kalender abonnieren" else "Abonnierter Kalender") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(url, { url = it; err = null }, Modifier.fillMaxWidth(), label = { Text("Link (.ics oder webcal://)") }, singleLine = true, enabled = old == null && !busy)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, enabled = !busy,
                    placeholder = { Text("z. B. Abfuhrkalender") })
                Text("Farbe", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SUB_COLORS.forEach { c ->
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Color(c))
                            .then(if (c == color) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                            .clickable { color = c })
                    }
                }
                Text("Aktualisieren", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EVERY.forEachIndexed { i, t -> FilterChip(every == i, { every = i }, { Text(t, maxLines = 1) }, modifier = Modifier.weight(1f)) }
                }
                Row(Modifier.fillMaxWidth().clip(rs(8)).clickable { wifi = !wifi }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Nur über WLAN", Modifier.weight(1f))
                    Switch(wifi, { wifi = it })
                }
                if (old != null) {
                    Text(lastText(old.lastOk).replaceFirstChar { it.uppercase() } + " · " + com.multiapp.ui.anz(old.occ.size, "Termin"),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row {
                        TextButton(enabled = !busy, onClick = {
                            busy = true
                            scope.launch {
                                val e = withContext(Dispatchers.IO) { CalSubs.fetchInto(ctx, old, force = true) }
                                busy = false; err = e
                                if (e == null) toast(ctx, "Aktualisiert")
                            }
                        }) { Text("Jetzt aktualisieren") }
                        TextButton(enabled = !busy, onClick = { askRemove = true }) { Text("Entfernen", color = MaterialTheme.colorScheme.error) }
                    }
                }
                if (busy) androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && url.isNotBlank(), onClick = {
                if (old != null) {
                    CalSubs.update(ctx, old.copy(name = name.trim(), color = color, every = every, wifiOnly = wifi)); onDismiss()
                } else {
                    busy = true
                    scope.launch {
                        val n = name.trim().ifBlank { android.net.Uri.parse(CalSubs.normalize(url)).host ?: "Abo" }
                        val e = withContext(Dispatchers.IO) { CalSubs.add(ctx, n, url, color, every, wifi) }
                        busy = false
                        if (e == null) { toast(ctx, "Kalender abonniert"); onDismiss() } else err = e
                    }
                }
            }) { Text(if (old == null) "Abonnieren" else "Speichern") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Abbrechen") } },
    )
    if (askRemove && old != null) com.multiapp.ui.ConfirmDialog("Abo entfernen?", "„${old.label}“ verschwindet aus dem Kalender. Du kannst den Link später wieder abonnieren.",
        "Entfernen", { askRemove = false }) { askRemove = false; CalSubs.remove(ctx, old.num); onDismiss() }
}

/** A subscribed appointment: read-only, so only looking and sharing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubEventSheet(e: Ev, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val found = remember(e.id) { CalSubs.find(e.id) }
    val color = Color(e.color or 0xFF000000.toInt())
    ModalBottomSheet(onDismissRequest = onDismiss, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
                Box(Modifier.width(6.dp).height(72.dp).clip(rs(3)).background(color))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(e.title.ifBlank { "(Ohne Titel)" }, style = MaterialTheme.typography.headlineSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(eventTimeText(e), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.RssFeed, null, Modifier.size(16.dp), tint = color)
                        Text((found?.first?.label ?: "Abo") + " · abonniert, nur lesen", Modifier.padding(start = 6.dp),
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (e.location.isNotBlank()) Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Place, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(e.location, Modifier.padding(start = 16.dp))
            }
            found?.second?.description?.takeIf { it.isNotBlank() }?.let { d ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Notes, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(d, Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 6, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    val text = e.title + "\n" + eventTimeText(e) + (if (e.location.isNotBlank()) "\n" + e.location else "")
                    runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Teilen")) }
                }) { Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Text("Teilen", Modifier.padding(start = 6.dp)) }
                TextButton(onClick = onDismiss) { Text("Schließen") }
            }
        }
    }
}
