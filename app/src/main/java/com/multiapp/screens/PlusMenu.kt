package com.multiapp.screens

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.multiapp.data.Settings
import com.multiapp.data.Store
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.rs

/** One entry of the + menu on the start page. */
class PlusItem(val key: String, val label: String, val icon: ImageVector, val mod: Mod)

/** Everything the + menu can offer, in the default order (top to bottom). */
val PlusItems = listOf(
    PlusItem("event", "Termin", Icons.Rounded.Event, Mod.KALENDER),
    PlusItem("task", "Aufgabe", Icons.Rounded.TaskAlt, Mod.AUFGABEN),
    PlusItem("note", "Notiz", Icons.Rounded.StickyNote2, Mod.NOTIZEN),
    PlusItem("check", "Checkliste", Icons.Rounded.Checklist, Mod.NOTIZEN),
    PlusItem("photo", "Foto-Notiz", Icons.Rounded.PhotoCamera, Mod.NOTIZEN),
    PlusItem("scan", "Dokument scannen", Icons.Rounded.DocumentScanner, Mod.WERKZEUGE),
    PlusItem("qr", "QR-Code scannen", Icons.Rounded.QrCodeScanner, Mod.WERKZEUGE),
    PlusItem("timer", "Timer", Icons.Rounded.Timer, Mod.UHR),
    PlusItem("alarm", "Wecker", Icons.Rounded.AlarmAdd, Mod.UHR),
    PlusItem("template", "Notiz aus Vorlage", Icons.Rounded.Dashboard, Mod.NOTIZEN),
    // picked features 23A: starts Werkzeuge › Aufnahmen right away
    PlusItem("record", "Aufnahme", Icons.Rounded.Mic, Mod.WERKZEUGE),
)

/** Off until switched on in the editor. */
val PlusHiddenDefault = setOf("template")

private fun hiddenOf(s: Settings) = s.plusHidden ?: PlusHiddenDefault

/** All entries in the person's own order (new entries of later versions at the end). */
fun plusOrdered(s: Settings): List<PlusItem> {
    val by = PlusItems.associateBy { it.key }
    return s.plusOrder.mapNotNull { by[it] } + PlusItems.filter { it.key !in s.plusOrder }
}

/** All entries as the menu orders them; „Nach Nutzung“ puts the most used at the bottom, next to the thumb, pinned ones stay put. */
fun plusArranged(s: Settings): List<PlusItem> {
    val l = plusOrdered(s)
    if (!s.plusByUse) return l
    return com.multiapp.data.ByUse.arrange(l.sortedBy { s.plusUse[it.key] ?: 0 }, { it.key }, com.multiapp.data.ByUse.pins(com.multiapp.data.ByUse.PLUS))
}

/** What the menu shows, top to bottom. */
fun plusShown(s: Settings): List<PlusItem> = plusArranged(s).filter { it.key !in hiddenOf(s) }

fun plusRun(ctx: Context, nav: Nav, key: String) {
    if (Store.settings.plusByUse) {
        val u = Store.settings.plusUse
        Store.settings = Store.settings.copy(plusUse = u + (key to ((u[key] ?: 0) + 1))); Store.save()
    }
    when (key) {
        "event" -> nav.open(Mod.KALENDER, "new")
        "task" -> nav.open(Mod.AUFGABEN, "new")
        "note" -> nav.open(Mod.NOTIZEN, "new")
        "check" -> nav.open(Mod.NOTIZEN, "newcheck")
        "photo" -> nav.open(Mod.NOTIZEN, "photo")
        "template" -> nav.open(Mod.NOTIZEN, "templates")
        "scan" -> nav.open(Mod.DATEIEN, "scan")
        "qr" -> (ctx as? android.app.Activity)?.let { a -> com.multiapp.data.QrScanner.start(a) { m -> com.multiapp.ui.toast(ctx, m) } }
        "timer" -> nav.open(Mod.UHR, "newtimer")
        "alarm" -> nav.open(Mod.UHR, "newalarm")
        "record" -> nav.open(Mod.WERKZEUGE, "aufnahmen:rec")
    }
}

/** Einstellungen › Startseite › Plus-Menü (also from „Menü anpassen …“ and a long-press on +): eye and arrows like the tiles. */
@Composable
fun PlusMenuEditor() {
    val s = Store.settings
    fun set(n: Settings) { Store.settings = n; Store.save() }
    val hidden = hiddenOf(s)
    val order = plusArranged(s)
    fun move(i: Int, j: Int) = byUseMove(com.multiapp.data.ByUse.PLUS, order.map { it.key }, i, j) { set(Store.settings.copy(plusOrder = it)) }
    Column {
        ByUseSwitch(com.multiapp.data.ByUse.PLUS, onText = "Was du am meisten anlegst, steht unten beim Daumen. Deine eigene Reihenfolge gilt wieder, wenn du es ausschaltest.",
            offText = "Aus: Das Menü zeigt die Einträge in dieser Reihenfolge.")
        order.forEachIndexed { i, it ->
            val off = it.key in hidden
            Row(Modifier.fillMaxWidth().clip(rs(10)).clickable { set(s.copy(plusHidden = if (off) hidden - it.key else hidden + it.key)) },
                verticalAlignment = Alignment.CenterVertically) {
                Icon(it.icon, null, Modifier.padding(start = 4.dp).size(22.dp), tint = if (off) MaterialTheme.colorScheme.outline else it.mod.color)
                Text(it.label, Modifier.weight(1f).padding(start = 12.dp), color = if (off) MaterialTheme.colorScheme.outline else Color.Unspecified)
                IconButton(onClick = { set(s.copy(plusHidden = if (off) hidden - it.key else hidden + it.key)) }, modifier = Modifier.size(36.dp)) {
                    Icon(if (off) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (off) "Einblenden" else "Ausblenden")
                }
                ByUsePin(com.multiapp.data.ByUse.PLUS, it.key, it.label)
                IconButton(enabled = i > 0, onClick = { move(i, i - 1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowUpward, "${it.label} nach oben") }
                IconButton(enabled = i < order.lastIndex, onClick = { move(i, i + 1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowDownward, "${it.label} nach unten") }
            }
        }
        TextButton(onClick = { com.multiapp.data.ByUse.clearPins(com.multiapp.data.ByUse.PLUS); set(Store.settings.copy(plusOrder = emptyList(), plusHidden = null)) }) { Text("Standard wiederherstellen") }
    }
}

@Composable
fun PlusMenuDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Plus-Menü anpassen") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) { PlusMenuEditor() } },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
    )
}

/** Symbol in the app for an app-icon shortcut. */
private fun shortcutIcon(key: String): ImageVector = when (key) {
    "task" -> Icons.Rounded.TaskAlt
    "note" -> Icons.Rounded.StickyNote2
    "event" -> Icons.Rounded.Event
    "timer" -> Icons.Rounded.Timer
    "alarm" -> Icons.Rounded.AlarmAdd
    "qr" -> Icons.Rounded.QrCodeScanner
    else -> Icons.Rounded.DocumentScanner
}

/**
 * Einstellungen › Startseite › Kurzbefehle am App-Symbol (Zusammenspiel 10A): which entries show when the Multi-App
 * symbol is held, eye and arrows like the + menu. At most four, as most launchers show no more.
 */
@Composable
fun IconShortcutsEditor() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val sc = com.multiapp.data.scan.ScanShortcuts
    var shown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(sc.shown(ctx)) }
    fun set(l: List<String>) { shown = l; sc.setShown(ctx, l) }
    val order = shown.mapNotNull { k -> sc.entries.firstOrNull { it.key == k } } + sc.entries.filter { it.key !in shown }
    Column {
        Text("Lange auf das Multi-App-Symbol drücken zeigt diese ${sc.MAX}.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
        order.forEach { e ->
            val on = e.key in shown
            val i = shown.indexOf(e.key)
            fun toggle() {
                if (on) set(shown - e.key)
                else if (shown.size >= sc.MAX) com.multiapp.ui.toast(ctx, "Höchstens ${sc.MAX}: erst einen ausblenden")
                else set(shown + e.key)
            }
            Row(Modifier.fillMaxWidth().clip(rs(10)).clickable { toggle() }, verticalAlignment = Alignment.CenterVertically) {
                Icon(shortcutIcon(e.key), null, Modifier.padding(start = 4.dp).size(22.dp), tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                Text(e.short, Modifier.weight(1f).padding(start = 12.dp), color = if (on) Color.Unspecified else MaterialTheme.colorScheme.outline)
                IconButton(onClick = { toggle() }, modifier = Modifier.size(36.dp)) {
                    Icon(if (on) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff, if (on) "Ausblenden" else "Einblenden")
                }
                IconButton(enabled = on && i > 0, onClick = { set(shown.toMutableList().also { java.util.Collections.swap(it, i, i - 1) }) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.ArrowUpward, "${e.short} nach oben")
                }
                IconButton(enabled = on && i in 0 until shown.lastIndex, onClick = { set(shown.toMutableList().also { java.util.Collections.swap(it, i, i + 1) }) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.ArrowDownward, "${e.short} nach unten")
                }
            }
        }
        Text("In den Schnelleinstellungen gibt es dazu „PC-Zugriff“, „WLAN-Übertragung“ und „Timer“ (startet die Länge von zuletzt). Hinzufügen über den Stift in den Schnelleinstellungen.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    }
}

/** Einstellungen › Startseite › Im Textmenü anderer Apps (Zusammenspiel 12A): Ausrechnen, Als Aufgabe, In Notiz. */
@Composable
fun TextMenuSection() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var tick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }
    Column {
        Text("Text markieren, dann im Menü (oft unter ⋮): so kommt er in Multi-App, ohne die App zu öffnen.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
        com.multiapp.TextActions.entries.forEach { e ->
            val on = androidx.compose.runtime.remember(tick) { com.multiapp.TextActions.isOn(ctx, e) }
            PrefSwitch("„${e.label}“", e.sub, on) { v -> com.multiapp.TextActions.set(ctx, e, v); tick++ }
        }
    }
}
