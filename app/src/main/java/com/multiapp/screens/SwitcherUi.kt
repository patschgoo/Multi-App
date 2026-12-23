package com.multiapp.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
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
import com.multiapp.ui.DragRows
import com.multiapp.ui.Mod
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
        PrefSwitch("Gleiche Reihenfolge wie die Startseite", "Verschiebst du hier etwas, verschiebt sich auch die Kachel auf der Startseite", p.switchSame, def = Prefs().switchSame) {
            setPrefs(Store.prefs.copy(switchSame = it))
        }
        PrefSwitch("Ausgewählte zuerst", "In „Bereiche wählen“ (Stift in „Wechseln zu“) stehen Bereiche ohne Häkchen am Ende", p.switchOffLast, def = Prefs().switchOffLast) {
            setPrefs(Store.prefs.copy(switchOffLast = it))
        }
        if (p.switchMode == Switcher.OWN) SwitcherOwnList()
    }
}

/** The own selection: every area with a tick and ⠿. Also in the first start. */
@Composable
fun SwitcherOwnList() {
    val s = Store.settings
    val p = Store.prefs
    val tiles = orderedTiles(s)
    Column(Modifier.fillMaxWidth()) {
        DragRows(Switcher.order(tiles, p), { a, b ->
            if (p.switchSame) moveStartTile(tiles, a, b) else setPrefs(Switcher.move(tiles, Store.prefs, a, b))
        }) { _, m, handle ->
            val locked = Switcher.locked(m, p)
            val on = locked || m.name !in p.switchOff
            fun flip() = setPrefs(Switcher.toggle(tiles, s.hiddenTiles, Store.prefs, m))
            Row(Modifier.fillMaxWidth().clip(rs(10)).clickable(enabled = !locked) { flip() }, verticalAlignment = Alignment.CenterVertically) {
                ModIcon(m, 28.dp)
                Text(m.title, Modifier.weight(1f).padding(start = 10.dp), color = if (on) Color.Unspecified else MaterialTheme.colorScheme.outline)
                Checkbox(on, { flip() }, enabled = !locked)
                handle()
            }
        }
    }
}

/** Moves a start page tile by hand; while the tiles are sorted by use, the app asks first. */
fun moveStartTile(tiles: List<Mod>, from: Int, to: Int) =
    byUseMove(com.multiapp.data.ByUse.TILES, tiles.map { it.name }, from, to) { Store.settings = Store.settings.copy(tileOrder = it); Store.save() }

/** Lets go of [m] in „Bereiche wählen“ where [seen] shows it. */
fun dropInSwitcher(tiles: List<Mod>, m: Mod, seen: List<Mod>) {
    if (Store.prefs.switchSame) moveStartTile(tiles, tiles.indexOf(m), Switcher.settle(tiles, m, seen).indexOf(m))
    else setPrefs(Switcher.drop(tiles, Store.settings.hiddenTiles, Store.prefs, m, seen))
}
