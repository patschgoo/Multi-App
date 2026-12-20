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
)

/** Off until switched on in the editor. */
val PlusHiddenDefault = setOf("template")

private fun hiddenOf(s: Settings) = s.plusHidden ?: PlusHiddenDefault

/** All entries in the person's own order (new entries of later versions at the end). */
fun plusOrdered(s: Settings): List<PlusItem> {
    val by = PlusItems.associateBy { it.key }
    return s.plusOrder.mapNotNull { by[it] } + PlusItems.filter { it.key !in s.plusOrder }
}

/** What the menu shows, top to bottom; „Nach Nutzung“ puts the most used at the bottom, next to the thumb. */
fun plusShown(s: Settings): List<PlusItem> {
    val l = plusOrdered(s).filter { it.key !in hiddenOf(s) }
    return if (s.plusByUse) l.sortedBy { s.plusUse[it.key] ?: 0 } else l
}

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
    }
}

/** Einstellungen › Startseite › Plus-Menü (also from „Menü anpassen …“ and a long-press on +): eye and arrows like the tiles. */
@Composable
fun PlusMenuEditor() {
    val s = Store.settings
    fun set(n: Settings) { Store.settings = n; Store.save() }
    val hidden = hiddenOf(s)
    val order = plusOrdered(s)
    Column {
        SwitchRow("Nach Nutzung sortieren", s.plusByUse) {
            Store.settings = Store.settings.copy(plusByUse = it, plusUse = if (it) Store.settings.plusUse else emptyMap()); Store.save()
        }
        Text(if (s.plusByUse) "Was du am meisten anlegst, steht unten beim Daumen. Die Reihenfolge hier gilt wieder, wenn du es ausschaltest."
            else "Aus: Das Menü zeigt die Einträge in dieser Reihenfolge.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
        order.forEachIndexed { i, it ->
            val off = it.key in hidden
            Row(Modifier.fillMaxWidth().clip(rs(10)).clickable { set(s.copy(plusHidden = if (off) hidden - it.key else hidden + it.key)) },
                verticalAlignment = Alignment.CenterVertically) {
                Icon(it.icon, null, Modifier.padding(start = 4.dp).size(22.dp), tint = if (off) MaterialTheme.colorScheme.outline else it.mod.color)
                Text(it.label, Modifier.weight(1f).padding(start = 12.dp), color = if (off) MaterialTheme.colorScheme.outline else Color.Unspecified)
                IconButton(onClick = { set(s.copy(plusHidden = if (off) hidden - it.key else hidden + it.key)) }, modifier = Modifier.size(36.dp)) {
                    Icon(if (off) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (off) "Einblenden" else "Ausblenden")
                }
                IconButton(enabled = i > 0, onClick = {
                    val o = order.map { x -> x.key }.toMutableList(); o.add(i - 1, o.removeAt(i)); set(s.copy(plusOrder = o))
                }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowUpward, "${it.label} nach oben") }
                IconButton(enabled = i < order.lastIndex, onClick = {
                    val o = order.map { x -> x.key }.toMutableList(); o.add(i + 1, o.removeAt(i)); set(s.copy(plusOrder = o))
                }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowDownward, "${it.label} nach unten") }
            }
        }
        TextButton(onClick = { set(s.copy(plusOrder = emptyList(), plusHidden = null)) }) { Text("Standard wiederherstellen") }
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
