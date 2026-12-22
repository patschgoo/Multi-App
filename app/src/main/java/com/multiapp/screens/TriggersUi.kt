package com.multiapp.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.multiapp.data.Geo
import com.multiapp.data.Spot
import com.multiapp.data.Trigger
import com.multiapp.data.Triggers
import com.multiapp.ui.Choice
import com.multiapp.ui.ChoiceSheet
import com.multiapp.ui.Undo
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun iconOf(k: Trigger.Kind): ImageVector = when (k) {
    Trigger.Kind.ARRIVE -> Icons.Rounded.LocationOn
    Trigger.Kind.LEAVE -> Icons.Rounded.LocationOff
    Trigger.Kind.BT_ON -> Icons.Rounded.BluetoothConnected
    Trigger.Kind.BT_OFF -> Icons.Rounded.BluetoothDisabled
    Trigger.Kind.WIFI -> Icons.Rounded.Wifi
}

/** The rows „Wenn ich ankomme: Postfiliale“ in an opened task (long-run 17A+B), and the one that adds such a reminder. */
@Composable
fun TriggerRows(task: Long, askNotif: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { Triggers.load(ctx) }
    var kinds by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf<Trigger.Kind?>(null) }
    var edit by remember { mutableStateOf<Trigger?>(null) }
    val cs = MaterialTheme.colorScheme
    Triggers.of(task).forEach { t ->
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(rs(12)).clickable { edit = t }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(iconOf(t.kind), null, Modifier.size(24.dp), tint = cs.primary)
            Column(Modifier.weight(1f).padding(start = 16.dp, top = 6.dp, bottom = 6.dp)) {
                Text(Triggers.text(t))
                Text(listOfNotNull(Triggers.place(t)?.let { "Umkreis ${it.radius} m" }, if (t.always) "jedes Mal" else "einmal").joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                // what is missing so that it can work
                val lacks = lacking(ctx, t.kind)
                if (lacks != null) Text(lacks, style = MaterialTheme.typography.bodySmall, color = com.multiapp.ui.Status.ACHTUNG.fg())
            }
            IconButton(onClick = { Triggers.remove(ctx, t.id); Undo.show("Erinnerung entfernt") { Triggers.put(ctx, t) } }) { Icon(Icons.Rounded.Close, "Entfernen", Modifier.size(20.dp)) }
        }
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(rs(12)).clickable { askNotif(); kinds = true }.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.AddLocationAlt, null, Modifier.size(24.dp), tint = cs.onSurfaceVariant)
        Text("An einem Ort, mit Bluetooth oder WLAN erinnern", Modifier.weight(1f).padding(start = 16.dp, top = 6.dp, bottom = 6.dp))
    }
    if (kinds) ChoiceSheet(title = "Erinnern", options = listOf(
        Choice(Trigger.Kind.ARRIVE, "Wenn ich ankomme", Icons.Rounded.LocationOn, "an der Post, zuhause, bei der Arbeit"),
        Choice(Trigger.Kind.LEAVE, "Wenn ich gehe", Icons.Rounded.LocationOff, "beim Verlassen eines Ortes"),
        Choice(Trigger.Kind.BT_ON, "Wenn sich ein Gerät verbindet", Icons.Rounded.BluetoothConnected, "Bluetooth: ins Auto steigen, Kopfhörer an"),
        Choice(Trigger.Kind.BT_OFF, "Wenn sich ein Gerät trennt", Icons.Rounded.BluetoothDisabled, "Bluetooth: aus dem Auto steigen"),
        Choice(Trigger.Kind.WIFI, "Wenn ich im WLAN bin", Icons.Rounded.Wifi, "zuhause oder im Büro")),
        selected = null, onDismiss = { kinds = false }) { kind = it }
    (edit ?: kind?.let { Trigger(0, task, it, "", "") })?.let { t ->
        fun close() { edit = null; kind = null }
        fun save(v: Trigger) { if (v.kind == Trigger.Kind.WIFI && v.id == 0L) Triggers.noteWifi(ctx); Triggers.put(ctx, v); close() }
        Allowed(t.kind, { close() }) {
            when {
                t.kind.place -> PlacePicker(t, { close() }, ::save)
                t.kind.bt -> BluetoothPicker(t, { close() }, ::save)
                else -> WifiPicker(t, { close() }, ::save)
            }
        }
    }
}

private fun lacking(ctx: android.content.Context, k: Trigger.Kind): String? = when {
    k.bt -> if (!Triggers.hasBt(ctx)) "Erlaubnis für Bluetooth fehlt, antippen" else null
    !Triggers.hasLocation(ctx) -> "Erlaubnis für den Standort fehlt, antippen"
    !Triggers.hasBackground(ctx) -> "Standort bitte „Immer zulassen“, antippen"
    !Triggers.locationOn(ctx) -> "Der Standort ist am Handy ausgeschaltet"
    else -> null
}

/** Asks for what Android needs, with a word on why; [content] once it is there (or was skipped). */
@Composable
private fun Allowed(k: Trigger.Kind, onCancel: () -> Unit, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    var step by remember { mutableStateOf(0) }
    var skip by remember { mutableStateOf(false) }
    val need = remember(step, skip) { if (skip) null else if (k.bt) "bt".takeIf { !Triggers.hasBt(ctx) } else if (!Triggers.hasLocation(ctx)) "loc" else "bg".takeIf { !Triggers.hasBackground(ctx) } }
    var asked by remember { mutableStateOf<String?>(null) }
    fun settings() { runCatching { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))) } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        // refused twice: Android doesn't ask any more, only its settings page helps
        if (r.isNotEmpty() && r.values.none { it }) toast(ctx, "Nicht erlaubt. In den App-Einstellungen lässt es sich ändern.")
        step++
    }
    // back from the settings page
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) step++ }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    if (need == null) { content(); return }
    AlertDialog(onDismissRequest = onCancel, title = { Text(if (need == "bt") "Bluetooth erlauben" else "Standort erlauben") }, text = {
        Text(when (need) {
            "bt" -> "Damit Multi-App merkt, wenn sich dein Auto oder Kopfhörer verbindet, fragt Android nach „Geräte in der Nähe“."
            "loc" -> if (k == Trigger.Kind.WIFI) "Den Namen des WLANs verrät Android nur Apps, die den Standort sehen dürfen. Bitte „Genau“ wählen. Multi-App schickt ihn nirgendwohin."
                else "Android passt auf den Ort auf und weckt Multi-App nur, wenn du ankommst oder gehst. Bitte „Genau“ wählen. Der Standort bleibt auf dem Handy."
            else -> "Damit es auch klappt, wenn Multi-App zu ist: auf der nächsten Seite „Immer zulassen“ wählen."
        })
    }, confirmButton = {
        TextButton(onClick = {
            if (asked == need) { settings(); return@TextButton }
            asked = need
            ask.launch(when (need) {
                "bt" -> arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
                "loc" -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                else -> arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            })
        }) { Text(if (asked == need) "Einstellungen" else "Weiter") }
    }, dismissButton = { TextButton(onClick = { if (need == "bg") skip = true else onCancel() }) { Text(if (need == "bg") "Später" else "Abbrechen") } })
}

@Composable
private fun PlacePicker(t: Trigger, onDismiss: () -> Unit, onSave: (Trigger) -> Unit) {
    val ctx = LocalContext.current
    var place by remember { mutableStateOf<Spot?>(Triggers.place(t)) }
    var always by remember { mutableStateOf(t.always) }
    var edit by remember { mutableStateOf<Spot?>(if (Triggers.places.isEmpty()) Spot(0, "", 0.0, 0.0) else null) }
    edit?.let { p ->
        PlaceDialog(p, onDismiss = { edit = null; if (Triggers.places.isEmpty()) onDismiss() },
            onDelete = if (p.id == 0L) null else ({ val n = Triggers.list.count { it.kind.place && it.what == p.id.toString() }; Triggers.removePlace(ctx, p.id); edit = null
                if (place?.id == p.id) place = null
                toast(ctx, if (n > 0) "Ort und Erinnerungen dort gelöscht" else "Ort gelöscht") })) { place = Triggers.putPlace(ctx, it); edit = null }
        return
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(t.kind.label) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Triggers.places.sortedBy { it.name.lowercase() }.forEach { p ->
                Row(Modifier.fillMaxWidth().clip(rs(12)).background(if (place?.id == p.id) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { place = p }.padding(start = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocationOn, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(p.name)
                        Text("Umkreis ${p.radius} m", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { edit = p }) { Icon(Icons.Rounded.Edit, "Ort bearbeiten") }
                }
            }
            TextButton(onClick = { edit = Spot(0, "", 0.0, 0.0) }) { Text("+ Neuer Ort") }
            EveryTime(always) { always = it }
        }
    }, confirmButton = { TextButton(enabled = place != null, onClick = { place?.let { onSave(t.copy(what = it.id.toString(), name = it.name, always = always)) } }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

@Composable
private fun EveryTime(on: Boolean, set: (Boolean) -> Unit) = PrefSwitch("Jedes Mal", if (on) "Bis die Aufgabe erledigt ist" else "Nur beim nächsten Mal", on) { set(it) }

/** A place: here, by address, or from coordinates or a map link; its circle can be dragged and made bigger. */
@Composable
private fun PlaceDialog(p0: Spot, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (Spot) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(p0.name) }
    var at by remember { mutableStateOf(if (p0.id == 0L) null else p0.lat to p0.lon) }
    var radius by remember { mutableStateOf(p0.radius) }
    var here by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<List<Pair<String, Pair<Double, Double>>>>(emptyList()) }
    fun locate(set: Boolean) {
        busy = "Standort wird gesucht …"
        scope.launch {
            val l = Triggers.here(ctx)
            busy = null
            if (l == null) { if (set) toast(ctx, if (Triggers.locationOn(ctx)) "Kein Standort gefunden. Am Fenster oder draußen klappt es besser." else "Der Standort ist am Handy ausgeschaltet") }
            else { here = l.latitude to l.longitude; if (set) at = here }
        }
    }
    LaunchedEffect(Unit) { if (p0.id != 0L) locate(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (p0.id == 0L) "Neuer Ort" else "Ort bearbeiten") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name, z. B. Postfiliale") }, singleLine = true)
            com.multiapp.ui.ButtonRow(listOf(com.multiapp.ui.Act("Hier, wo ich gerade bin", Icons.Rounded.MyLocation, enabled = busy == null) { locate(true) }))
            OutlinedTextField(typed, { v -> typed = v; found = emptyList(); Geo.parse(v)?.let { at = it } }, Modifier.fillMaxWidth(), label = { Text("Adresse, Koordinaten oder Karten-Link") }, maxLines = 3)
            if (typed.isNotBlank() && Geo.parse(typed) == null) {
                com.multiapp.ui.ButtonRow(listOf(com.multiapp.ui.Act("Adresse online suchen", Icons.Rounded.Search, enabled = busy == null) {
                    busy = "Adresse wird gesucht …"
                    scope.launch {
                        val l = withContext(Dispatchers.IO) { runCatching { geocode(ctx, typed.trim()) }.getOrDefault(emptyList()) }
                        busy = null; found = l
                        if (l.size == 1) { at = l[0].second; if (name.isBlank()) name = l[0].first.substringBefore(',') }
                        if (l.isEmpty()) toast(ctx, "Nichts gefunden oder kein Internet")
                    }
                }))
                Text("Fragt den Adressdienst des Handys (meist Google) nach genau diesem Text.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (found.size > 1) found.forEach { (l, x) -> Text(l, Modifier.fillMaxWidth().clip(rs(10)).clickable { at = x; if (name.isBlank()) name = l.substringBefore(','); found = emptyList() }.padding(10.dp)) }
            busy?.let { BusyRow(it) }
            at?.let { c ->
                Sketch(c, radius, here, Triggers.places.filter { it.id != p0.id }) { at = it }
                Text("Umkreis $radius m" + (here?.let { h -> " · du bist ${Geo.distance(Geo.meters(h.first, h.second, c.first, c.second))} entfernt" } ?: ""))
                Slider(radius.toFloat(), { radius = (Math.round(it / 50) * 50).coerceIn(100, 1000) }, valueRange = 100f..1000f)
            }
        }
    }, confirmButton = { TextButton(enabled = at != null && name.isNotBlank(), onClick = { at?.let { onSave(p0.copy(name = name.trim(), lat = it.first, lon = it.second, radius = radius)) } }) { Text("Speichern") } },
        dismissButton = { Row { if (onDelete != null) TextButton(onClick = onDelete) { Text("Löschen") }; TextButton(onClick = onDismiss) { Text("Abbrechen") } } })
}

@Suppress("DEPRECATION")
private fun geocode(ctx: android.content.Context, q: String): List<Pair<String, Pair<Double, Double>>> {
    if (!android.location.Geocoder.isPresent()) return emptyList()
    return android.location.Geocoder(ctx, java.util.Locale.getDefault()).getFromLocationName(q, 5).orEmpty()
        .map { a -> (0..a.maxAddressLineIndex).joinToString(", ") { a.getAddressLine(it).orEmpty() } to (a.latitude to a.longitude) }
}

/** A simple sketch without a map from the internet: the circle in the middle, you and your other places around it. Dragging moves the place. */
@Composable
private fun Sketch(c: Pair<Double, Double>, radius: Int, here: Pair<Double, Double>?, others: List<Spot>, onMove: (Pair<Double, Double>) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val tm = rememberTextMeasurer()
    val cur by rememberUpdatedState(c)
    val style = MaterialTheme.typography.labelSmall
    // metres from edge to edge: the circle fills about half, further out when you are near
    val hereAway = here?.let { Geo.meters(c.first, c.second, it.first, it.second) } ?: 0.0
    val span = maxOf(radius * 4.0, if (hereAway < 3000) hereAway * 2.4 else 0.0)
    val span2 by rememberUpdatedState(span)
    Canvas(Modifier.fillMaxWidth().height(170.dp).clip(rs(16)).background(cs.surfaceContainerHighest).pointerInput(Unit) {
        detectDragGestures { ch, d ->
            ch.consume()
            val m = span2 / size.height
            onMove(Geo.shift(cur.first, cur.second, -d.x * m, d.y * m))
        }
    }) {
        val k = (size.height / span).toFloat()
        fun at(p: Pair<Double, Double>): Offset {
            val n = Geo.meters(c.first, c.second, p.first, c.second) * if (p.first < c.first) -1 else 1
            val e = Geo.meters(c.first, c.second, c.first, p.second) * if (p.second < c.second) -1 else 1
            return Offset(center.x + (e * k).toFloat(), center.y - (n * k).toFloat())
        }
        val step = (if (span > 1600) 500 else 100) * k
        var x = center.x % step; while (x < size.width) { drawLine(cs.outlineVariant.copy(alpha = .5f), Offset(x, 0f), Offset(x, size.height)); x += step }
        var y = center.y % step; while (y < size.height) { drawLine(cs.outlineVariant.copy(alpha = .5f), Offset(0f, y), Offset(size.width, y)); y += step }
        drawCircle(cs.primary.copy(alpha = .18f), radius * k, center); drawCircle(cs.primary, radius * k, center, style = Stroke(2.dp.toPx()))
        drawCircle(cs.primary, 6.dp.toPx(), center)
        others.map { it.name to at(it.lat to it.lon) }.plus(listOfNotNull(here?.let { "Du" to at(it) })).forEach { (l, o) ->
            if (o.x in 0f..size.width && o.y in 0f..size.height) {
                drawCircle(if (l == "Du") cs.tertiary else cs.outline, 5.dp.toPx(), o)
                val w = tm.measure(l, style)
                drawText(w, cs.onSurface, Offset((o.x + 8.dp.toPx()).coerceAtMost((size.width - w.size.width).coerceAtLeast(0f)), o.y - w.size.height / 2f))
            }
        }
        drawText(tm.measure(if (span > 1600) "Kästchen = 500 m" else "Kästchen = 100 m", style), cs.onSurfaceVariant, Offset(8.dp.toPx(), size.height - 18.dp.toPx()))
        drawText(tm.measure("N ↑", style), cs.onSurfaceVariant, Offset(size.width - 28.dp.toPx(), 6.dp.toPx()))
    }
    Text("Skizze ohne Karte: ziehen verschiebt den Ort.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
}

@android.annotation.SuppressLint("MissingPermission")
@Composable
private fun BluetoothPicker(t: Trigger, onDismiss: () -> Unit, onSave: (Trigger) -> Unit) {
    val ctx = LocalContext.current
    val known = remember {
        runCatching { ctx.getSystemService(android.bluetooth.BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty().map { it.address to (it.name ?: it.address) } }.getOrDefault(emptyList()).sortedBy { it.second.lowercase() }
    }
    var pick by remember { mutableStateOf(t.what to t.name) }
    var always by remember { mutableStateOf(t.always) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (t.kind == Trigger.Kind.BT_ON) "Wenn sich verbindet" else "Wenn sich trennt") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (known.isEmpty()) Text("Keine gekoppelten Geräte gefunden. Bluetooth einschalten und das Gerät einmal in den Android-Einstellungen koppeln.")
            known.forEach { d -> PickLine(Icons.Rounded.BluetoothConnected, d.second, pick.first == d.first) { pick = d } }
            EveryTime(always) { always = it }
        }
    }, confirmButton = { TextButton(enabled = pick.first.isNotEmpty(), onClick = { onSave(t.copy(what = pick.first, name = pick.second, always = always)) }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}

@Composable
private fun PickLine(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(rs(12)).background(if (on) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary); Text(label, Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun WifiPicker(t: Trigger, onDismiss: () -> Unit, onSave: (Trigger) -> Unit) {
    val ctx = LocalContext.current
    val now = remember { Triggers.ssid(ctx) }
    var name by remember { mutableStateOf(t.what.ifEmpty { now.orEmpty() }) }
    var always by remember { mutableStateOf(t.always) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Wenn ich im WLAN bin") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // the ones used in other reminders, and the one the phone is in
            (listOfNotNull(now) + Triggers.list.filter { it.kind == Trigger.Kind.WIFI }.map { it.what }).distinct().forEach { n ->
                PickLine(Icons.Rounded.Wifi, n + if (n == now) " (jetzt verbunden)" else "", name == n) { name = n }
            }
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name des WLANs") }, singleLine = true)
            Text("Erinnert, sobald sich das Handy neu damit verbindet. Bist du gerade darin, beim nächsten Mal.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            EveryTime(always) { always = it }
        }
    }, confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(t.copy(what = name.trim(), name = name.trim(), always = always)) }) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}
