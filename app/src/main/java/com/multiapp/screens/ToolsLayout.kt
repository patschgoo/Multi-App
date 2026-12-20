package com.multiapp.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.multiapp.data.ByUse
import com.multiapp.data.Prefs
import com.multiapp.data.Store
import com.multiapp.ui.IconTile

/**
 * Which Werkzeuge cards show and in which order (picked with p6 note 15): eye + arrows in
 * Einstellungen › Werkzeuge, or long-press a card on the Werkzeuge page to arrange there.
 * With „Nach Nutzung sortieren“ on, moving asks first (ByUseAsk) like Dateien and the start tiles.
 */
object ToolsLayout {
    /** All cards in their own order; new cards appear at their standard place. */
    fun order(p: Prefs = Store.prefs): List<ToolPart> {
        val present = ToolPart.entries.map { it.key }
        val out = p.toolsOrder.filter { it in present }.toMutableList()
        present.forEachIndexed { i, k ->
            if (k !in out) {
                val before = present.take(i).lastOrNull { it in out }
                out.add(if (before == null) 0 else out.indexOf(before) + 1, k)
            }
        }
        return out.mapNotNull { k -> ToolPart.entries.firstOrNull { it.key == k } }
    }

    /** As the page shows them (hidden ones included): own order, or by use when that is on. */
    fun arranged(p: Prefs = Store.prefs): List<ToolPart> = ByUse.sort(ByUse.TOOLS, order(p)) { it.key }

    /** What the page shows outside arrange mode. */
    fun shown(p: Prefs = Store.prefs): List<ToolPart> = arranged(p).filter { it.key !in p.toolsHidden }

    fun hidden(t: ToolPart) = t.key in Store.prefs.toolsHidden

    fun toggle(t: ToolPart) {
        val p = Store.prefs
        Store.prefs = p.copy(toolsHidden = if (t.key in p.toolsHidden) p.toolsHidden - t.key else p.toolsHidden + t.key)
        Store.save()
    }

    /** [from] and [to] are places in [arranged]; while sorting by use, asks first. */
    fun move(from: Int, to: Int) {
        byUseMove(ByUse.TOOLS, arranged().map { it.key }, from, to) { Store.prefs = Store.prefs.copy(toolsOrder = it); Store.save() }
    }

    fun reset() {
        Store.prefs = Store.prefs.copy(toolsOrder = emptyList(), toolsHidden = emptySet())
        ByUse.clearPins(ByUse.TOOLS)
        Store.save()
    }
}

/** The editor list: one row per card with eye and arrows. */
@Composable
fun ToolsLayoutContent() {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val list = ToolsLayout.arranged()
    list.forEachIndexed { i, t ->
        val hid = ToolsLayout.hidden(t)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(t.icon, t.color, 30.dp)
            Text(t.title, Modifier.weight(1f).padding(start = 10.dp), color = if (hid) MaterialTheme.colorScheme.outline else Color.Unspecified)
            IconButton(onClick = { ToolsLayout.toggle(t) }, modifier = Modifier.size(36.dp)) {
                Icon(if (hid) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (hid) "Einblenden" else "Ausblenden")
            }
            ByUsePin(ByUse.TOOLS, t.key, t.title)
            IconButton(enabled = i > 0, onClick = { ToolsLayout.move(i, i - 1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowUpward, "Nach oben") }
            IconButton(enabled = i < list.lastIndex, onClick = { ToolsLayout.move(i, i + 1) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowDownward, "Nach unten") }
        }
    }
    Text("Tipp: Auf der Werkzeuge-Seite eine Karte lange drücken, um direkt dort anzuordnen.",
        style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.padding(top = 6.dp))
}

@Composable
fun ToolsLayoutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
        dismissButton = { TextButton(onClick = { ToolsLayout.reset() }) { Text("Standard") } },
        title = { Text("Werkzeuge anpassen") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { ToolsLayoutContent() } },
    )
}

/** Row in Einstellungen › Werkzeuge that opens the editor. */
@Composable
fun ToolsLayoutPref() {
    var open by remember { mutableStateOf(false) }
    val n = Store.prefs.toolsHidden.size
    PrefValue("Werkzeuge anpassen", if (n > 0) "$n ausgeblendet" else "Alles sichtbar",
        "Karten ein- und ausblenden und ihre Reihenfolge ändern") { open = true }
    if (open) ToolsLayoutDialog { open = false }
}
