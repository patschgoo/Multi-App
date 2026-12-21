package com.multiapp.screens

import android.app.NotificationManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Clock
import com.multiapp.data.Focus
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import java.time.LocalDate

/** „Fokus“ tab in the Uhr (features 12B): 25/5 rounds, optional Nicht stören, not tied to tasks. */
@Composable
fun FocusTab(color: Color, onAsk: () -> Unit) {
    val ctx = LocalContext.current
    val running = Focus.running()
    val tick = com.multiapp.ui.rememberTicker(if (running) 250 else 2000)
    val now = remember(tick) { Clock.mono() }
    // a phase that ended while the screen was open goes on (the alarm does it too, this is only quicker)
    LaunchedEffect(now) { if (running && Focus.remaining(now) <= 0) Focus.onAction(ctx, "end") }
    val phase = Clock.focusPhase
    val total = (if (phase == 2) Clock.focusBreak else Clock.focusWork) * 60_000L
    val left = if (phase == 0) Clock.focusWork * 60_000L else Focus.remaining(now).coerceAtLeast(0)
    val today = if (Clock.focusDay == LocalDate.now().toEpochDay()) Clock.focusToday else 0
    val breakColor = Color(0xFF2E7D5B)
    val c = if (phase == 2) breakColor else color
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Text(when (phase) { 1 -> "Fokus"; 2 -> "Pause"; else -> "Bereit" }, style = MaterialTheme.typography.titleMedium, color = c)
        Text(if (phase == 0) "${com.multiapp.ui.anz(Clock.focusRounds, "Runde")} · ${Clock.focusWork} / ${Clock.focusBreak} Min." else "Runde ${Clock.focusRound} von ${Clock.focusRounds}" +
            if (today > 0) " · heute $today Min." else "",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.padding(vertical = 20.dp).size(240.dp), contentAlignment = Alignment.Center) {
            val track = MaterialTheme.colorScheme.surfaceContainerHighest
            val frac = if (phase == 0 || total <= 0) 1f else (left.toFloat() / total).coerceIn(0f, 1f)
            Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                drawArc(track, 0f, 360f, false, style = Stroke(16f, cap = StrokeCap.Round))
                drawArc(c, -90f, 360f * frac, false, style = Stroke(16f, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Clock.fmtDuration(left + 999), fontSize = 52.sp, fontWeight = FontWeight.Light)
                Text(if (phase == 2) "Pause · ${Clock.focusBreak} Min." else "Fokus · ${Clock.focusWork} Min.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { Focus.reset(ctx) }, enabled = phase != 0, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.Refresh, "Zurücksetzen") }
            Button(onClick = { onAsk(); if (running) Focus.pause(ctx) else Focus.start(ctx) }, modifier = Modifier.weight(2f).height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c, contentColor = Color.White)) {
                Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp))
                Text(if (running) "Pause" else if (phase == 0) "Start" else "Weiter", fontSize = 17.sp)
            }
            OutlinedButton(onClick = { Focus.next(ctx) }, enabled = phase != 0, modifier = Modifier.weight(1f)) { Icon(Icons.Rounded.SkipNext, "Nächste Phase") }
        }
        Spacer(Modifier.height(20.dp))
        // lengths can be changed while nothing runs
        val idle = phase == 0
        FocusChoice("Fokus", listOf(15, 25, 45, 50, 90), Clock.focusWork, idle) { Clock.focusWork = it; Clock.save(ctx) }
        FocusChoice("Pause", listOf(3, 5, 10, 15), Clock.focusBreak, idle) { Clock.focusBreak = it; Clock.save(ctx) }
        FocusChoice("Runden", listOf(1, 2, 3, 4, 6, 8), Clock.focusRounds, idle, unit = "") { Clock.focusRounds = it; Clock.save(ctx) }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Nicht stören während Fokus")
                Text("Nur in Fokus-Runden, danach wieder wie vorher", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(Clock.focusDnd && nm?.isNotificationPolicyAccessGranted == true, { on ->
                if (on && nm?.isNotificationPolicyAccessGranted != true) {
                    toast(ctx, "Bitte Multi-App den Zugriff auf „Nicht stören“ erlauben")
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
                }
                Clock.focusDnd = on; Clock.save(ctx)
            })
        }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun FocusChoice(title: String, values: List<Int>, value: Int, enabled: Boolean, unit: String = " Min.", onPick: (Int) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEach { v -> FilterChip(value == v, { onPick(v) }, { com.multiapp.ui.FitText("$v$unit") }, enabled = enabled, modifier = Modifier.weight(1f)) }
    }
}

/** Timer-Vorlagen (features 15B) above the keypad: tap starts, long-press removes, „+ Vorlage“ keeps the time typed. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun TimerPresets(digitsMs: Long, onStart: (Clock.Preset) -> Unit) {
    val ctx = LocalContext.current
    var add by remember { mutableStateOf(false) }
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Clock.presets.toList().forEach { p ->
            Surface(shape = rs(18), color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.combinedClickable(onClick = { onStart(p) }, onLongClick = {
                    val i = Clock.presets.indexOf(p)
                    Clock.presets.remove(p); Clock.save(ctx)
                    com.multiapp.ui.Undo.show("Vorlage „${p.name}“ entfernt") { Clock.presets.add(i.coerceIn(0, Clock.presets.size), p); Clock.save(ctx) }
                })) {
                Text("${p.name} ${presetTime(p.ms)}", Modifier.padding(horizontal = 14.dp, vertical = 9.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Surface(onClick = { add = true }, shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text(" Vorlage", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    if (add) {
        var name by remember { mutableStateOf("") }
        var min by remember { mutableStateOf(if (digitsMs > 0) ((digitsMs + 59_999) / 60_000).toString() else "") }
        AlertDialog(
            onDismissRequest = { add = false },
            title = { Text("Neue Vorlage") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it.take(24) }, label = { Text("Name, z. B. 🍕 Pizza") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(min, { v -> min = v.filter { it.isDigit() }.take(4) }, label = { Text("Minuten") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                }
            },
            confirmButton = {
                val m = min.toIntOrNull() ?: 0
                TextButton(onClick = { Clock.presets.add(Clock.Preset(name.trim(), m * 60_000L)); Clock.save(ctx); add = false },
                    enabled = name.isNotBlank() && m in 1..1440) { Text("Hinzufügen") }
            },
            dismissButton = { TextButton(onClick = { add = false }) { Text("Abbrechen") } },
        )
    }
}

/** „7 min“, „1:30 h“ */
private fun presetTime(ms: Long): String {
    val m = ms / 60_000
    return if (m >= 60) "%d:%02d h".format(m / 60, m % 60).replace(":00 h", " h") else "$m min"
}
