package com.multiapp.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.multiapp.data.HomeExtras
import com.multiapp.data.Store
import com.multiapp.data.Tips
import com.multiapp.data.YearReview
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.rs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a tip's „Zeigen“ leads (see [Tips.Tip.go]). */
internal fun followTip(nav: Nav, go: String) {
    when {
        go.startsWith("mod:") -> {
            val p = go.removePrefix("mod:").split(':', limit = 2)
            Mod.entries.firstOrNull { it.name == p[0] }?.let { nav.open(it, p.getOrNull(1)) }
        }
        go.startsWith("set:") -> { SettingsNav.page = go.removePrefix("set:"); nav.open(Mod.EINSTELLUNGEN) }
        go.startsWith("help:") -> com.multiapp.data.Help.open(go.removePrefix("help:"))
    }
}

/** A short tip above the Heute card (picked 19A): every few days a new one, each only once; ✕ or „Zeigen“ puts it away. */
@Composable
fun TipBanner(nav: Nav) {
    val ctx = LocalContext.current
    com.multiapp.ui.DayTick.day // a new day may bring a new tip
    // read so the banner goes away at once when it is closed or tips are switched off
    HomeExtras.tipsSeen; HomeExtras.tipsOn
    val tip = HomeExtras.tip(ctx) ?: return
    Surface(shape = rs(16), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lightbulb, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
            Text(tip.text, Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 3)
            TextButton(onClick = { HomeExtras.tipDone(ctx, tip.key); followTip(nav, tip.go) }) { Text("Zeigen") }
            IconButton(onClick = { HomeExtras.tipDone(ctx, tip.key) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Close, "Tipp schließen", tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

/** Einstellungen › Startseite: the tips switch. */
@Composable
fun TipsPref() {
    val ctx = LocalContext.current
    HomeExtras.init(ctx)
    SwitchRow("Tipps auf der Startseite", HomeExtras.tipsOn) { HomeExtras.setTips(ctx, it) }
    Text("Alle ${HomeExtras.EVERY} Tage ein kurzer Tipp über der Heute-Karte, jeder nur einmal. " +
        "${HomeExtras.tipsSeen.size} von ${Tips.all.size} gesehen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Einstellungen › Sicherung › Erinnern: the reminder on the Heute card and the notification when a job fails (picked 4A). */
@Composable
fun BackupRemindPrefs() {
    val ctx = LocalContext.current
    HomeExtras.init(ctx)
    val opts = listOf(7, 14, 30, 0)
    Text("Auf der Heute-Karte erinnern, wenn die letzte Sicherung älter ist als", style = MaterialTheme.typography.bodyMedium)
    ChoiceRow(listOf("7 Tage", "14 Tage", "30 Tage", "Nie"), opts.indexOf(HomeExtras.nudgeDays).coerceAtLeast(0)) { HomeExtras.setNudgeDays(ctx, opts[it]) }
    val last = maxOf(HomeExtras.lastBackup, Store.backupJobs.filter { it.lastOk }.maxOfOrNull { it.lastRun } ?: 0L)
    Text(if (last > 0) "Letzte Sicherung: " + java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, java.util.Locale.GERMANY).format(java.util.Date(last))
        else "Noch keine Sicherung gemacht.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    SwitchRow("Melden, wenn eine automatische Sicherung fehlschlägt", HomeExtras.failNotify) { HomeExtras.setFailNotify(ctx, it) }
}

/** „Dein Jahr“ (picked 18A): the numbers of the year, shareable as a picture. */
@Composable
fun YearReviewDialog(year: Int, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val r by produceState<YearReview.Review?>(null, year) { value = withContext(Dispatchers.IO) { runCatching { YearReview.build(ctx, year) }.getOrNull() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dein Jahr $year") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val rv = r
                if (rv == null) Text("Wird gezählt …") else {
                    rv.stats.forEach { s ->
                        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Bottom) {
                            Text(s.value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(s.label, Modifier.padding(start = 10.dp, bottom = 4.dp))
                        }
                    }
                    if (rv.line.isNotBlank()) Text(rv.line, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
                    Text("Gezählt auf diesem Handy. Das Bild entsteht erst beim Teilen.", Modifier.padding(top = 12.dp),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = r != null, onClick = {
                val rv = r ?: return@TextButton
                scope.launch {
                    val f = withContext(Dispatchers.IO) { runCatching { YearReview.picture(ctx, rv, accent) }.getOrNull() } ?: return@launch
                    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                    runCatching {
                        ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("image/png")
                            .putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), "Dein Jahr teilen"))
                    }
                }
            }) { Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Als Bild teilen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Schließen") } },
    )
}

/** Einstellungen › Hilfe und Über: open „Dein Jahr“ any time (this year and the last one). */
@Composable
fun YearReviewEntry() {
    var open by remember { mutableStateOf<Int?>(null) }
    val y = java.time.LocalDate.now().year
    Text("Deine Zahlen des Jahres: erledigte Aufgaben, Notizen, Termine, Gewohnheiten und Fotos. Als Bild teilbar.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        androidx.compose.material3.FilledTonalButton(onClick = { open = y }, modifier = Modifier.weight(1f)) { Text("Dein Jahr $y") }
        androidx.compose.material3.OutlinedButton(onClick = { open = y - 1 }, modifier = Modifier.weight(1f)) { Text("${y - 1}") }
    }
    open?.let { YearReviewDialog(it) { open = null } }
}

/** Statistik (picked 18B) for Aufgaben ([habits] false) or Gewohnheiten: bars per day, week or month. */
@Composable
fun StatsDialog(habits: Boolean, onDismiss: () -> Unit) {
    var span by remember { mutableStateOf(0) }
    val bars = remember(span, habits, Store.tasks.size, Store.habits.toList()) { if (habits) YearReview.habitBars(span) else YearReview.taskBars(span) }
    val color = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (habits) "Statistik: Gewohnheiten" else "Statistik: Aufgaben") },
        text = {
            Column {
                ChoiceRow(listOf("Woche", "Monat", "Jahr"), span) { span = it }
                val total = bars.sumOf { it.count }
                Text(if (habits) { val due = bars.sumOf { it.of }; "$total von $due abgehakt" + if (due > 0) " · ${total * 100 / due} %" else "" }
                    else { val (done, made) = YearReview.taskSummary(span); "$done erledigt · $made neu angelegt" },
                    Modifier.padding(top = 10.dp, bottom = 8.dp), fontWeight = FontWeight.Medium)
                val max = bars.maxOf { if (habits) maxOf(it.of, 1) else maxOf(it.count, 1) }
                Canvas(Modifier.fillMaxWidth().height(140.dp)) {
                    val n = bars.size; val gap = 6.dp.toPx(); val bw = (size.width - gap * (n - 1)) / n
                    bars.forEachIndexed { i, b ->
                        val x = i * (bw + gap)
                        if (habits && b.of > 0) drawRoundRect(track, Offset(x, size.height * (1 - b.of.toFloat() / max)), Size(bw, size.height * b.of / max), CornerRadius(6f))
                        val h = size.height * b.count / max
                        if (b.count > 0) drawRoundRect(color, Offset(x, size.height - h), Size(bw, h), CornerRadius(6f))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    bars.forEach { b -> Text(b.label, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                }
                Text(when (span) { 0 -> "Diese Woche, Tag für Tag."; 1 -> "Dieser Monat, Woche für Woche."; else -> "Dieses Jahr, Monat für Monat." } +
                    if (habits) " Hell: fällig, kräftig: abgehakt." else " Gezählt wird, wann eine Aufgabe erledigt wurde.",
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Schließen") } },
    )
}
