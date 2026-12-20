package com.multiapp.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multiapp.data.AlbumsArrangement
import com.multiapp.data.FilesArrangement
import com.multiapp.data.InfoPos
import com.multiapp.data.LiveContent
import com.multiapp.data.SettingsArrangement
import com.multiapp.data.StartArrangement
import com.multiapp.data.SwitcherArrangement
import com.multiapp.data.SymbolStyle
import com.multiapp.data.TileColor
import com.multiapp.data.TileShape
import com.multiapp.data.TileSpacing
import com.multiapp.data.TileStyle
import com.multiapp.ui.Mod
import com.multiapp.ui.StyledTile
import com.multiapp.ui.TileStylePreview
import com.multiapp.ui.gap

/**
 * Einstellungen › Aussehen und Designs › Kachel-Stil (restyle, picked 14A): the ten presets as cards, three per row,
 * and „Anpassen …“ for the single switches.
 */
@Composable
fun TileStyleSection() {
    val cur = TileStyle.current
    var custom by remember { mutableStateOf(false) }
    Text("Ein Tipp stellt Form, Farben und Anordnung von Startseite, Werkzeugen, Dateien, Einstellungen, „Wechseln zu“ und Alben zusammen. Jetzt: ${cur.shownName}.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TileStyle.PRESETS.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { p -> PresetCard(p, cur.preset == p.preset, cur.own, Modifier.weight(1f)) { TileStyle.set(p) } }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    OutlinedButton(onClick = { custom = true }, modifier = Modifier.padding(top = 10.dp)) {
        Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp)); Text(" Anpassen …")
    }
    if (custom) TileStyleCustomize { custom = false }
}

@Composable
private fun PresetCard(p: TileStyle, selected: Boolean, own: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(13.dp)
    Column(modifier.clip(shape).border(if (selected) 2.dp else 1.dp, if (selected) cs.primary else cs.outlineVariant, shape).clickable(onClick = onClick).padding(5.dp)) {
        TileStylePreview(p, Modifier.fillMaxWidth().height(58.dp))
        Row(Modifier.padding(top = 5.dp, start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(p.preset, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.SemiBold else null)
            if (selected) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp), tint = cs.primary)
        }
        Text(if (selected && own) "Eigene" else TileStyle.SUBTITLES[p.preset].orEmpty(), Modifier.padding(start = 2.dp),
            style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** „Kachel-Stil anpassen“: every switch with only the picked options, and „Zurücksetzen“ to the preset. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TileStyleCustomize(onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            val cur = TileStyle.current
            fun set(edit: TileStyle.() -> TileStyle) = TileStyle.set(cur.change(edit))
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("Kachel-Stil anpassen") },
                    navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                    actions = { TextButton(enabled = cur.own, onClick = { TileStyle.set(cur.reset()) }) { Text("Zurücksetzen") } },
                )
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding()) {
                    Text(if (cur.own) "Grundlage „${cur.preset}“, von dir geändert. „Zurücksetzen“ stellt „${cur.preset}“ wieder her."
                        else "Grundlage „${cur.preset}“. Eine Änderung macht daraus „Eigene“.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    // live sample in the current style
                    Row(Modifier.fillMaxWidth().height(116.dp).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(cur.gap)) {
                        listOf(Mod.AUFGABEN to "3 offen", Mod.KALENDER to "14:00 Zahnarzt").forEach { (m, info) ->
                            StyledTile(m.icon, m.color, m.title, Modifier.weight(1f).fillMaxHeight(), info = info, style = cur,
                                nameSize = 16.5.sp,
                                infoSize = 13.sp,
                                symbolSize = 30.dp, pad = 10.dp, markSize = 80.dp, onClick = {})
                        }
                    }

                    Label("Form", 14)
                    ChoiceRow(TileShape.entries.map { it.label }, cur.shape.ordinal) { i -> set { copy(shape = TileShape.entries[i]) } }
                    Label("Farbe")
                    ChoiceRow(TileColor.entries.map { it.label }, cur.color.ordinal) { i -> set { copy(color = TileColor.entries[i]) } }
                    Label("Symbol")
                    ChoiceRow(SymbolStyle.entries.map { it.label }, cur.symbol.ordinal) { i -> set { copy(symbol = SymbolStyle.entries[i]) } }
                    Label("Abstände")
                    ChoiceRow(TileSpacing.entries.map { it.label }, cur.spacing.ordinal) { i -> set { copy(spacing = TileSpacing.entries[i]) } }
                    Label("Info-Zeile")
                    ChoiceRow(InfoPos.entries.map { it.label }, cur.infoPos.ordinal) { i -> set { copy(infoPos = InfoPos.entries[i]) } }
                    Label("Inhalt der Start-Kacheln")
                    ChoiceRow(LiveContent.entries.map { it.label }, cur.live.ordinal) { i -> set { copy(live = LiveContent.entries[i]) } }

                    Label("Seiten", 18)
                    Text("„Bisher“ zeigt die Seite wie vor der Überarbeitung.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PageChoice("Startseite", listOf("Bisher", "Suche", "+ oben", "Leicht", "3er"), cur.start.ordinal, cur.start.label) { i ->
                        set { copy(start = StartArrangement.entries[i]) } }
                    PageChoice("Dateien", listOf("Bisher", "Kacheln", "Speicher", "Leicht"), cur.files.ordinal, cur.files.label) { i ->
                        set { copy(files = FilesArrangement.entries[i]) } }
                    PageChoice("Einstellungen", listOf("Bisher", "2er", "Liste", "3er"), cur.settings.ordinal, cur.settings.label) { i ->
                        set { copy(settings = SettingsArrangement.entries[i]) } }
                    PageChoice("Wechseln zu", listOf("4er", "2er", "Hell", "Dunkel"), cur.switcher.ordinal, cur.switcher.label) { i ->
                        set { copy(switcher = SwitcherArrangement.entries[i]) } }
                    PageChoice("Galerie › Alben", listOf("Bisher", "3er", "Breit"), cur.albums.ordinal, cur.albums.label) { i ->
                        set { copy(albums = AlbumsArrangement.entries[i]) } }

                    OutlinedButton(enabled = cur.own, onClick = { TileStyle.set(cur.reset()) }, modifier = Modifier.padding(top = 16.dp, bottom = 24.dp)) {
                        Text("Zurücksetzen auf „${cur.preset}“")
                    }
                }
            }
        }
    }
}

@Composable
private fun PageChoice(title: String, options: List<String>, selected: Int, what: String, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(what, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Box { ChoiceRow(options, selected, onPick = onPick) }
}
