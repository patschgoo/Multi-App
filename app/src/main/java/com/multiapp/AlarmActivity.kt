package com.multiapp

import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AlarmOff
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Clock
import com.multiapp.data.RingService
import kotlinx.coroutines.delay

/** Full-screen page while an alarm or a finished timer rings, also over the lock screen. */
class AlarmActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) { super.attachBaseContext(base); com.multiapp.data.Tr.dress(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        @Suppress("DEPRECATION")
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            (if (Build.VERSION.SDK_INT < 27) WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON else 0))
        com.multiapp.data.Store.load(this)
        Clock.load(this)
        // before the first unlock tasks_more.json can't be read (re-check 2A): don't load defaults into memory then
        if (!com.multiapp.data.DirectBoot.locked(this)) com.multiapp.data.TaskMore.ensure(this)
        morning.value = intent?.getBooleanExtra("morning", false) == true
        if (morning.value) androidx.core.app.NotificationManagerCompat.from(this).cancel("morning", 1)
        setContent {
            val r = RingService.current
            val showMorning = morning.value
            LaunchedEffect(r, showMorning) { if (r == null && !showMorning) finish() }
            if (showMorning) com.multiapp.ui.MultiTheme { com.multiapp.screens.MorningPage(onClose = { finish() }) }
            else if (r != null) {
                // a wake-up task first (features 15A): „Aus“ shows it, solved = off
                val wakeAlarm = if (r.kind == "alarm") Clock.alarm(r.id)?.takeIf { it.wake != 0 } else null
                if (wakeAlarm != null && challenge.value) androidx.compose.material3.MaterialTheme(colorScheme = androidx.compose.material3.darkColorScheme()) {
                    com.multiapp.screens.WakeChallenge(wakeAlarm, onSolved = { challenge.value = false; send("dismiss") }, onBack = { challenge.value = false })
                }
                else RingPage(r, onSnooze = { send("snooze") }, onDismiss = { if (wakeAlarm != null) challenge.value = true else send("dismiss") }, onAdd = { send("add1") })
            }
        }
    }

    /** „Guten Morgen“ instead of the ringing page (alarm with „Nach dem Ausschalten: Meinen Tag zeigen“). */
    private val morning = androidx.compose.runtime.mutableStateOf(false)
    /** the wake-up task is on screen */
    private val challenge = androidx.compose.runtime.mutableStateOf(false)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("morning", false)) morning.value = true
    }

    private fun send(what: String) {
        val r = RingService.current
        // re-check 1: before the first unlock the day waits for the unlock (a notification), unless the reduced page is switched on
        val showDay = what == "dismiss" && r?.kind == "alarm" && Clock.alarm(r.id)?.after == 1 &&
            (!com.multiapp.data.DirectBoot.locked(this) || Clock.morningLocked)
        RingService.command(this, what, fromPage = true)
        if (showDay) morning.value = true else finish()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val r = RingService.current ?: return super.onKeyDown(keyCode, event)
            val needsTask = r.kind == "alarm" && (Clock.alarm(r.id)?.wake ?: 0) != 0
            when (Clock.volumeKeys) {
                1 -> send(if (r.kind == "alarm" || r.reminder) "snooze" else "dismiss")
                // with a wake-up task the keys never switch it off
                2 -> if (needsTask) send("snooze") else send("dismiss")
                else -> return super.onKeyDown(keyCode, event)
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
private fun RingPage(r: RingService.Ringing, onSnooze: () -> Unit, onDismiss: () -> Unit, onAdd: () -> Unit) {
    val now = com.multiapp.ui.rememberTicker(500)
    val alarm = r.kind == "alarm"
    // features 13A: a task or event reminder ringing like an alarm
    val reminder = r.reminder
    val accent = if (alarm) Color(0xFF0277BD) else if (reminder) Color(0xFF3755C3) else Color(0xFF00838F)
    Box(Modifier.fillMaxSize().background(Color(0xFF0E1015)).systemBarsPadding()) {
        Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 48.dp)) {
                Box(Modifier.size(88.dp).clip(CircleShape).background(accent.copy(alpha = .25f)), contentAlignment = Alignment.Center) {
                    Icon(if (alarm || reminder) Icons.Rounded.Alarm else Icons.Rounded.Timer, null, tint = Color.White, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.height(24.dp))
                Text(java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalTime().toString().take(5),
                    color = Color.White, fontSize = 84.sp, fontWeight = FontWeight.Light)
                Text(r.title, color = Color.White, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                Text(if (alarm) java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d. MMMM", java.util.Locale.GERMANY))
                    else if (reminder) r.sub
                    else r.sub + " · vor " + Clock.fmtDuration(now - r.since),
                    color = Color(0xFFC5C6D0), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (alarm) FilledTonalButton(onClick = onSnooze, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Icon(Icons.Rounded.Snooze, null); Spacer(Modifier.size(10.dp)); Text("Schlummern (${Clock.snoozeMin} Min.)", fontSize = 18.sp)
                } else if (reminder) FilledTonalButton(onClick = onSnooze, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Icon(Icons.Rounded.Snooze, null); Spacer(Modifier.size(10.dp))
                    Text("Schlummern (${com.multiapp.data.TaskMore.label(com.multiapp.data.TaskMore.snooze.first())})", fontSize = 18.sp)
                } else FilledTonalButton(onClick = onAdd, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.size(10.dp)); Text("+1 Minute", fontSize = 18.sp)
                }
                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(72.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White)) {
                    Icon(Icons.Rounded.AlarmOff, null); Spacer(Modifier.size(10.dp))
                    Text(if (alarm) "Aus" else if (r.kind == "task") "Erledigt" else if (reminder) "Aus" else "Stopp", fontSize = 22.sp, fontWeight = FontWeight.Medium)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    if (Clock.volumeKeys != 0) Text(if (Clock.volumeKeys == 1 && (alarm || reminder)) "Lautstärketaste: schlummern" else "Lautstärketaste: aus",
                        color = Color(0xFF8F909A), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
