package com.multiapp.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.multiapp.data.Prefs
import com.multiapp.data.Store
import com.multiapp.data.Switcher
import com.multiapp.ui.ModIcon
import com.multiapp.ui.rs
import androidx.compose.foundation.clickable

/** Which areas „Wechseln zu“ lists: the same setting in Startseite anpassen and in Bedienung (picked 3A+B). */
@Composable
fun SwitcherSetting() {
    val s = Store.settings
    val p = Store.prefs
    val tiles = orderedTiles(s)
    Column(Modifier.fillMaxWidth()) {
        Label("Bereiche in „Wechseln zu“", 14)
        ChoiceRow(listOf("Wie Startseite", "Alle", "Eigene"), p.switchMode) { setPrefs(Switcher.mode(tiles, s.hiddenTiles, Store.prefs, it)) }
        Text(when (p.switchMode) {
            Switcher.ALL -> "Alle Bereiche, auch die auf der Startseite ausgeblendeten."
            Switcher.OWN -> "Nur die angehakten Bereiche, in dieser Reihenfolge."
            else -> "Nur Bereiche, die auf der Startseite sichtbar sind, in derselben Reihenfolge."
        }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (p.switchMode != Switcher.ALL) PrefSwitch("Einstellungen immer zeigen", "In „Wechseln zu“, auch wenn die Kachel ausgeblendet oder nicht angehakt ist",
            p.switchSettings, def = Prefs().switchSettings) { setPrefs(Store.prefs.copy(switchSettings = it)) }
        if (p.switchMode == Switcher.OWN) {
            val order = Switcher.order(tiles, p.switchOrder)
            order.forEachIndexed { i, m ->
                val locked = Switcher.locked(m, p)
                val on = locked || m.name !in p.switchOff
                fun flip() = setPrefs(Switcher.toggle(tiles, s.hiddenTiles, Store.prefs, m))
                Row(Modifier.fillMaxWidth().clip(rs(10)).clickable(enabled = !locked) { flip() }, verticalAlignment = Alignment.CenterVertically) {
                    ModIcon(m, 28.dp)
                    Text(m.title, Modifier.weight(1f).padding(start = 10.dp), color = if (on) Color.Unspecified else MaterialTheme.colorScheme.outline)
                    Checkbox(on, { flip() }, enabled = !locked)
                    IconButton(enabled = i > 0, onClick = { setPrefs(Switcher.move(tiles, Store.prefs, i, i - 1)) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.ArrowUpward, "${m.title} nach oben")
                    }
                    IconButton(enabled = i < order.lastIndex, onClick = { setPrefs(Switcher.move(tiles, Store.prefs, i, i + 1)) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.ArrowDownward, "${m.title} nach unten")
                    }
                }
            }
        }
    }
}
