package com.multiapp.screens

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.multiapp.data.Clock
import com.multiapp.ui.notificationsAllowed
import com.multiapp.ui.openNotificationSettings

/** What could keep an alarm from ringing on this phone, and how to fix it (Uhr › ⋮ › Wecker zuverlässig?). */
object AlarmCheck {
    /** ok = null: can't be checked, only a hint (the phone maker's own sleep lists). */
    data class Item(val title: String, val ok: Boolean?, val sub: String, val button: String?, val fix: (Context) -> Unit)

    private fun open(ctx: Context, i: Intent) = runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

    private fun appDetails(ctx: Context) { open(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) }

    fun fullScreenOk(ctx: Context) = Build.VERSION.SDK_INT < 34 || ctx.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    fun exactOk(ctx: Context) = Build.VERSION.SDK_INT < 31 || runCatching { ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms() }.getOrDefault(true)
    fun batteryOk(ctx: Context) = runCatching { ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) }.getOrDefault(true)

    /** The phone maker's own "deep sleep" list, which Android itself doesn't show (only a hint, can't be checked). */
    private fun maker(): Pair<String, String>? {
        val m = Build.MANUFACTURER.lowercase()
        return when {
            "samsung" in m -> "Samsung: Apps im Tiefschlaf" to "Einstellungen › Akku › Hintergrund-Nutzungslimits: Multi-App darf nicht unter „Apps im Tiefschlaf“ stehen"
            "xiaomi" in m || "redmi" in m || "poco" in m -> "Xiaomi: Autostart" to "In der App „Sicherheit“ › Autostart Multi-App erlauben, Akku-Sparen auf „Keine Einschränkungen“"
            "huawei" in m || "honor" in m -> "Huawei: App-Start" to "Einstellungen › Akku › App-Start: Multi-App „Manuell verwalten“, alles an"
            "oppo" in m || "realme" in m || "oneplus" in m -> "${Build.MANUFACTURER}: Hintergrund" to "In den App-Infos › Akku: „Hintergrundaktivität erlauben“ und Autostart an"
            "vivo" in m -> "vivo: Hintergrund" to "Einstellungen › Akku › Hoher Hintergrund-Stromverbrauch: Multi-App erlauben"
            else -> null
        }
    }

    @SuppressLint("BatteryLife")
    fun items(ctx: Context): List<Item> = buildList {
        val n = notificationsAllowed(ctx)
        add(Item("Benachrichtigungen", n, if (n) "erlaubt" else "aus: der Wecker kann nicht angezeigt werden", if (n) null else "Erlauben") { openNotificationSettings(it) })
        val f = fullScreenOk(ctx)
        add(Item("Vollbild-Wecker", f, if (f) "erlaubt" else "nicht erlaubt: nur eine Benachrichtigung statt über dem Sperrbildschirm", if (f) null else "Erlauben") {
            if (Build.VERSION.SDK_INT >= 34) open(it, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${it.packageName}")))
        })
        val e = exactOk(ctx)
        add(Item("Genaue Wecker", e, if (e) "erlaubt" else "nicht erlaubt: Erinnerungen kommen nur ungefähr pünktlich", if (e) null else "Erlauben") {
            if (Build.VERSION.SDK_INT >= 31 && !open(it, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${it.packageName}")))) appDetails(it)
        })
        val b = batteryOk(ctx)
        add(Item("Akku-Optimierung", b, if (b) "Multi-App ist ausgenommen" else "Android darf die App schlafen legen", if (b) null else "Ausnehmen") {
            if (!open(it, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${it.packageName}"))))
                if (!open(it, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) appDetails(it)
        })
        maker()?.let { (t, s) -> add(Item(t, null, s, "Öffnen") { appDetails(it) }) }
    }

    /** Something Android-side is missing (the maker hint doesn't count, it can't be checked). */
    fun missing(ctx: Context) = items(ctx).any { it.ok == false }

    /** The one-time question when the first alarm is set (picked 9C). */
    fun shouldAsk(ctx: Context): Boolean = Clock.flags(ctx)?.getBoolean("relAsked", false) == false && missing(ctx)
    fun asked(ctx: Context) { Clock.flags(ctx)?.edit()?.putBoolean("relAsked", true)?.apply() }
}

/** Re-reads the checks when coming back from the phone's settings. */
@Composable
private fun rememberResumeTick(): Int {
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

@Composable
private fun CheckRow(it: AlarmCheck.Item, first: Boolean) {
    val ctx = LocalContext.current
    if (!first) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        when (it.ok) {
            true -> Icon(Icons.Rounded.CheckCircle, "In Ordnung", tint = Color(0xFF2E9D55), modifier = Modifier.size(22.dp))
            false -> Icon(Icons.Rounded.Error, "Fehlt", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
            null -> Icon(Icons.Rounded.Info, "Hinweis", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(it.title, style = MaterialTheme.typography.bodyLarge)
            Text(it.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        it.button?.let { b -> TextButton(onClick = { it.fix(ctx) }) { Text(b, fontWeight = FontWeight.Medium) } }
    }
}

/** Uhr › ⋮ › „Wecker zuverlässig?“: everything green, or what is missing with a button to fix it. */
@Composable
fun AlarmReliabilityDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val tick = rememberResumeTick()
    val items = remember(tick) { AlarmCheck.items(ctx) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wecker zuverlässig?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Text(if (items.none { it.ok == false }) "Alles erlaubt, was ein Wecker braucht." else "Rot: das fehlt noch, damit Wecker und Erinnerungen sicher kommen.",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 6.dp))
                items.forEachIndexed { i, it -> CheckRow(it, i == 0) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
    )
}

/** Asked once, when the first alarm is set and something is missing (only the missing points). */
@Composable
fun FirstAlarmAsk(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val tick = rememberResumeTick()
    val missing = remember(tick) { AlarmCheck.items(ctx).filter { it.ok == false } }
    fun close() { AlarmCheck.asked(ctx); onDismiss() }
    AlertDialog(
        onDismissRequest = { close() },
        title = { Text("Damit dein Wecker sicher klingelt") },
        text = {
            Column {
                Text(if (missing.isEmpty()) "Jetzt ist alles erlaubt." else if (missing.size == 1) "Ein Punkt fehlt noch:" else "${missing.size} Punkte fehlen noch:",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                missing.forEachIndexed { i, it -> CheckRow(it, i == 0) }
                Text("Später jederzeit unter Uhr › ⋮ › Wecker zuverlässig?", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = { close() }) { Text("Fertig") } },
        dismissButton = { TextButton(onClick = { close() }) { Text("Später") } },
    )
}
