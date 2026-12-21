package com.multiapp.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.MainActivity
import com.multiapp.data.AppLock
import com.multiapp.data.CalendarRepo
import com.multiapp.data.Ev
import com.multiapp.data.Habits
import com.multiapp.data.OwnIntents
import com.multiapp.data.ReadService
import com.multiapp.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * „Guten Morgen“ after an alarm with „Nach dem Ausschalten: Meinen Tag zeigen“ (picked together 7):
 * today's Termine, Aufgaben and Gewohnheiten (tap to tick), with Vorlesen and „Plane deinen Tag“. Also over the lock screen;
 * with Sperre „Ganze App“ nothing personal is shown here.
 */
@Composable
fun MorningPage(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val today = remember { LocalDate.now() }
    // before the first unlock after a restart the Sperre and the data can't be read (re-check 1): reduced page, nothing private
    val boot = remember { com.multiapp.data.DirectBoot.locked(ctx) }
    val locked = remember { boot || AppLock.hidesAll(ctx) }
    var events by remember { mutableStateOf<List<Ev>?>(null) }
    LaunchedEffect(Unit) {
        events = if (locked) emptyList() else withContext(Dispatchers.IO) {
            runCatching { CalendarRepo.events(ctx, today, today.plusDays(1)) }.getOrDefault(emptyList())
        }
    }
    val tasks = if (locked) emptyList() else Store.tasks.filter { it.forToday }.sortedByDescending { it.important }.take(6)
    val habits = if (locked) emptyList() else Store.habits.filter { !it.paused && it.due(today) && !it.pausedOn(today) }
    val tx = Color(0xFFE6E7EE)
    val mu = Color(0xFFA6A8B4)
    fun openApp(i: Intent) {
        val act = ctx as? Activity
        val km = ctx.getSystemService(KeyguardManager::class.java)
        val go = { runCatching { ctx.startActivity(OwnIntents.sign(ctx, i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))) }; onClose() }
        if (act != null && km != null && km.isKeyguardLocked) km.requestDismissKeyguard(act, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() { go() }
        }) else go()
    }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2A3A7A), Color(0xFF121318), Color(0xFF121318)))).systemBarsPadding()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Spacer(Modifier.height(28.dp))
                Text("Guten Morgen ☀", color = tx, fontSize = 32.sp, fontWeight = FontWeight.Light)
                Text(today.format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)), color = mu, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(10.dp))
                if (locked) {
                    if (boot) {
                        Text("Entsperre dein Handy, dann zeigt Multi-App deine Termine, Aufgaben und Gewohnheiten.", color = tx)
                        // only the Uhr can be read before the first unlock: the next alarm, without its name
                        val next = remember { runCatching { com.multiapp.data.Clock.alarms.mapNotNull { com.multiapp.data.Clock.next(it, java.time.LocalDateTime.now(), { false }, { false }) }.minOrNull() }.getOrNull() }
                        if (next != null) Text("Nächster Wecker: " + next.format(DateTimeFormatter.ofPattern("EEE HH:mm", Locale.GERMANY)), color = mu)
                    } else Text("Multi-App ist gesperrt. Öffne die App, um deinen Tag zu sehen.", color = tx)
                } else {
                    Head("Termine", mu)
                    val ev = events
                    when {
                        ev == null -> Text("…", color = mu)
                        ev.isEmpty() -> Text("Heute keine Termine", color = mu)
                        else -> ev.forEach { e ->
                            val t = if (e.allDay) "Ganztägig" else Instant.ofEpochMilli(e.begin).atZone(ZoneId.systemDefault()).toLocalTime().toString().take(5)
                            Line(Icons.Rounded.Event, "$t  ${e.title}", e.location.takeIf { it.isNotBlank() }, tx, mu)
                        }
                    }
                    Head("Aufgaben", mu)
                    if (tasks.isEmpty()) Text("Keine Aufgaben für heute", color = mu)
                    tasks.forEach { t -> Line(Icons.Rounded.RadioButtonUnchecked, t.title, null, tx, mu) }
                    if (habits.isNotEmpty()) {
                        Head("Gewohnheiten", mu)
                        habits.forEach { h ->
                            val done = h.doneOn(today)
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { Habits.toggleToday(ctx, h.id) }.padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (done) Color(h.color) else mu)
                                Spacer(Modifier.width(12.dp))
                                Text(listOf(h.emoji, h.name).filter { it.isNotBlank() }.joinToString(" "), color = tx)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!locked) OutlinedButton(onClick = {
                    runCatching { ctx.startForegroundService(Intent(ctx, ReadService::class.java).setAction("day")) }
                }) { Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Vorlesen") }
                Button(onClick = {
                    openApp(Intent(ctx, MainActivity::class.java).putExtra("open", "AUFGABEN").putExtra("action", "plan"))
                }, modifier = Modifier.weight(1f)) { Text("Plane deinen Tag", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            TextButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp)) { Text("Schließen", color = mu) }
        }
    }
}

@Composable
private fun Head(t: String, color: Color) {
    Text(t, color = color, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
}

@Composable
private fun Line(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String?, tx: Color, mu: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = mu)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, color = mu, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
