package com.multiapp.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import com.multiapp.ui.TileLayout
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
import com.multiapp.data.TilePart
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import com.multiapp.data.Store
import androidx.compose.material3.Switch
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.PhotoLibrary
import com.multiapp.ui.Mod
import com.multiapp.ui.StyledTile
import com.multiapp.ui.TileStylePreview
import com.multiapp.ui.gap

/**
 * Einstellungen › Aussehen und Designs › Kachel-Stil: the ten presets as cards, three per row, then „Meine Stile“
 * (own styles, up to six, picked 4B) and „Anpassen …“. Tapping a card whose page layouts differ from today asks
 * „Nur Aussehen“ or „Aussehen und Anordnung“ (picked 1C, 2026-12-21).
 */
@Composable
fun TileStyleSection() {
    val cur = TileStyle.current
    var custom by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<TileStyle?>(null) }
    var menu by remember { mutableStateOf<TileStyle?>(null) }
    fun tap(src: TileStyle) { if (cur.sameLayout(src)) TileStyle.choose(src, true) else ask = src }
    Text("Ein Tipp wählt den Haupt-Stil: Form und Farben der Kacheln für Startseite, Werkzeuge, Dateien, Einstellungen, „Wechseln zu“ und Alben. Unter „Bereiche“ bekommt jeder Bereich auf Wunsch seinen eigenen. Jetzt: ${cur.shownName}.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    TileStyle.PRESETS.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { p -> StyleCard(p, p.preset, TileStyle.SUBTITLES[p.preset].orEmpty(), !cur.own && cur.preset == p.preset, Modifier.weight(1f)) { tap(p) } }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Text("Meine Stile", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 14.dp))
    val mine: List<TileStyle?> = TileStyle.mine + if (TileStyle.mine.size < TileStyle.MAX_OWN) listOf(null) else emptyList()
    mine.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { o ->
                if (o == null) NewCard(Modifier.weight(1f)) { if (TileStyle.newOwn(cur) != null) custom = true }
                else {
                    val on = cur.own && cur.name == o.name
                    StyleCard(o, o.name, "aus ${o.preset}", on, Modifier.weight(1f), onLong = { menu = o }) { if (on) custom = true else tap(o) }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    Text("Tippen: wählen, nochmal tippen: bearbeiten. Halten: umbenennen oder löschen. Bis zu ${TileStyle.MAX_OWN} eigene Stile.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    OutlinedButton(onClick = { custom = true }, modifier = Modifier.padding(top = 10.dp)) {
        Icon(Icons.Rounded.Tune, null, Modifier.size(18.dp)); Text(" Anpassen …")
    }
    if (custom) TileStyleCustomize { custom = false }
    TilePartsSection()
    ask?.let { src ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text("„${src.shownName}“ übernehmen") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Auch die Anordnung von Startseite, Dateien, Einstellungen, „Wechseln zu“ und Alben ändern?")
                    OutlinedButton(onClick = { TileStyle.choose(src, false); ask = null }, modifier = Modifier.fillMaxWidth()) { Text("Nur Aussehen") }
                    OutlinedButton(onClick = { TileStyle.choose(src, true); ask = null }, modifier = Modifier.fillMaxWidth()) { Text("Aussehen und Anordnung") }
                }
            },
            confirmButton = { TextButton(onClick = { ask = null }) { Text("Abbrechen") } },
        )
    }
    menu?.let { o -> OwnStyleDialog(o, onEdit = { if (!(cur.own && cur.name == o.name)) TileStyle.choose(o, true); custom = true }) { menu = null } }
}

/** Symbol of an area in the lists. */
private fun partIcon(p: TilePart) = when (p) {
    TilePart.START -> Icons.Rounded.Home; TilePart.TOOLS -> Icons.Rounded.Handyman; TilePart.FILES -> Icons.Rounded.Folder
    TilePart.SETTINGS -> Icons.Rounded.Settings; TilePart.SWITCHER -> Icons.Rounded.Apps; TilePart.ALBUMS -> Icons.Rounded.PhotoLibrary
}

/**
 * „Bereiche“ under the Kachel-Stil cards (picked 1B, 2C, 3C): the switch „Alle Bereiche gleich“ and, when it is off,
 * one row per area with its style; a row opens [PartStyleSheet].
 */
@Composable
private fun TilePartsSection() {
    val cs = MaterialTheme.colorScheme
    val same = Store.prefs.tileAllSame
    var sheet by remember { mutableStateOf<TilePart?>(null) }
    Text("Bereiche", style = MaterialTheme.typography.titleSmall, color = cs.primary, modifier = Modifier.padding(top = 18.dp))
    Row(Modifier.fillMaxWidth().clickable { TileStyle.setAllSame(!same) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Alle Bereiche gleich")
            Text(if (same) "Ein Stil für Startseite, Werkzeuge, Dateien, Einstellungen, „Wechseln zu“ und Alben."
                else "Jeder Bereich hat seinen Stil. „Wie Haupt-Stil“ folgt den Karten oben.",
                style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Switch(same, { TileStyle.setAllSame(it) })
    }
    if (!same) TilePart.entries.forEach { p ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { sheet = p }.padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(partIcon(p), null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
            Text(p.label, Modifier.weight(1f).padding(start = 12.dp))
            Text(TileStyle.partName(p), style = MaterialTheme.typography.bodyMedium, color = cs.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Text("Auch direkt auf der Seite: ⋮ › „Stil …“ (Startseite: Regler-Symbol › „Stil …“).",
        style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    sheet?.let { p -> PartStyleSheet(p) { sheet = null } }
}

/**
 * The style cards for one area, from below: „Wie Haupt-Stil“, „Meine Stile“ and the ten presets (picked 2C).
 * An area only takes a style's look, so every card is drawn with the page layout in use plus that card's look
 * (what the area will really show), and styles that look the same are one card named with all of them
 * („Ruhig · Klassisch · Leicht · Raster“; picked 5B, 2026-12-21). A tap on such a card uses the first name.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PartStyleSheet(part: TilePart, onDismiss: () -> Unit) {
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
        val key = TileStyle.partKey(part)
        val main = TileStyle.current
        // own styles and presets with the same look (on today's layouts) are put together, in the order of the cards
        val groups = LinkedHashMap<TileStyle, MutableList<Pair<String, String>>>()
        (TileStyle.mine.map { "own:${it.name}" to it } + TileStyle.PRESETS.map { it.preset to it }).forEach { (k, st) ->
            val shown = main.withLook(st)
            groups.getOrPut(shown) { mutableListOf() }.add(k to st.shownName)
        }
        val cards: List<PartCard> = listOf(PartCard(listOf(""), main, "Haupt-Stil", main.shownName)) + groups.map { (shown, ks) ->
            val first = ks.first().first
            val sub = when {
                ks.size > 1 -> "Gleiches Aussehen"
                first.startsWith("own:") -> "Eigener Stil"
                else -> TileStyle.SUBTITLES[first].orEmpty()
            }
            PartCard(ks.map { it.first }, shown, ks.joinToString(" · ") { it.second }, sub)
        }
        // a card with several names gets two places in its row
        val rows = mutableListOf<MutableList<PartCard>>()
        cards.forEach { c ->
            val last = rows.lastOrNull()
            if (last == null || last.sumOf { it.span } + c.span > 3) rows.add(mutableListOf(c)) else last.add(c)
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
            Text("Stil: ${part.label}", style = MaterialTheme.typography.titleLarge)
            val others = (Store.prefs.partStyles - part.key).keys.any { k -> TilePart.entries.any { it.key == k } }
            Text(if (Store.prefs.tileAllSame) "Gilt nur hier. „Alle Bereiche gleich“ geht dafür aus" +
                    (if (others) ", die anderen Bereiche bekommen ihre früher gewählten Stile zurück." else ", die anderen Bereiche bleiben, wie sie sind.")
                else "Gilt nur hier. Die Anordnung der Seite bleibt, die Vorschau zeigt sie so. Gleich aussehende Stile sind eine Karte.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
            rows.forEach { row ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { c ->
                        StyleCard(c.shown, c.title, c.sub, key in c.keys, Modifier.weight(c.span.toFloat())) { TileStyle.setPart(part, c.keys.first()) }
                    }
                    val free = 3 - row.sumOf { it.span }
                    if (free > 0) Spacer(Modifier.weight(free.toFloat()))
                }
            }
        }
    }
}

/** One card in [PartStyleSheet]: the style keys it stands for, how the area looks with it, its title and line below. */
private class PartCard(val keys: List<String>, val shown: TileStyle, val title: String, val sub: String) {
    val span: Int get() = if (keys.size > 1) 2 else 1
}

/** ⋮ with „Stil …“ for a top bar whose page has no other menu (Einstellungen). */
@Composable
fun PartStyleMenu(part: TilePart) {
    var menu by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
        androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
            com.multiapp.ui.MenuLine("Stil …", Icons.Rounded.Palette) { menu = false; sheet = true }
        }
    }
    if (sheet) PartStyleSheet(part) { sheet = false }
}

/** Long-press on an own style: rename, edit or delete it. */
@Composable
private fun OwnStyleDialog(o: TileStyle, onEdit: () -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf(o.name) }
    var taken by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(o.name) },
        text = {
            Column {
                OutlinedTextField(name, { name = it; taken = false }, label = { Text("Name") }, singleLine = true, isError = taken,
                    supportingText = { if (taken) Text("Den Namen gibt es schon.") })
                TextButton(onClick = { onClose(); onEdit() }) { Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)); Text(" Bearbeiten") }
            }
        },
        confirmButton = { TextButton(onClick = {
            if (name.trim() == o.name || TileStyle.rename(o.name, name)) onClose() else taken = true
        }) { Text("Fertig") } },
        dismissButton = { TextButton(onClick = { deleteOwnStyle(o); onClose() }) { Text("Löschen", color = MaterialTheme.colorScheme.error) } },
    )
}

/** Deletes an own tile style with „Stil gelöscht · Rückgängig“ (bugs 18A): Rückgängig puts it back where it was used. */
private fun deleteOwnStyle(o: TileStyle) {
    val before = Store.prefs
    val at = before.ownTileStyles.indexOfFirst { it.name == o.name }
    TileStyle.delete(o.name)
    val after = Store.prefs.tileStyle
    com.multiapp.ui.Undo.show("Stil „${o.name}“ gelöscht") {
        val now = Store.prefs
        if (at < 0 || now.ownTileStyles.any { it.name == o.name }) return@show
        val back = before.ownTileStyles[at]
        Store.prefs = now.copy(
            ownTileStyles = now.ownTileStyles.toMutableList().apply { add(at.coerceAtMost(size), back) },
            // the style in use comes back only if nothing else was picked meanwhile
            tileStyle = if (now.tileStyle == after) before.tileStyle else now.tileStyle,
            partStyles = before.partStyles.filterValues { it == "own:${o.name}" } + now.partStyles,
        ); Store.save()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StyleCard(p: TileStyle, title: String, sub: String, selected: Boolean, modifier: Modifier, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(13.dp)
    Column(modifier.clip(shape).border(if (selected) 2.dp else 1.dp, if (selected) cs.primary else cs.outlineVariant, shape)
        .combinedClickable(onLongClick = onLong, onClick = onClick).padding(5.dp)) {
        TileStylePreview(p, Modifier.fillMaxWidth().height(58.dp))
        Row(Modifier.padding(top = 5.dp, start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (selected) FontWeight.SemiBold else null)
            if (selected) Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp), tint = cs.primary)
        }
        Text(sub, Modifier.padding(start = 2.dp), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** „+ Neu“: a new own style from the style in use. */
@Composable
private fun NewCard(modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(13.dp)
    Column(modifier.height(98.dp).clip(shape).border(1.dp, cs.outline, shape).clickable(onClick = onClick).padding(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Rounded.Add, null, Modifier.size(26.dp), tint = cs.primary)
        Text("Neu", style = MaterialTheme.typography.labelLarge, color = cs.primary)
    }
}

/** A small copy of the start page in [s] (Kachel-Stil anpassen, picked 3C). */
@Composable
private fun MiniStart(s: TileStyle, modifier: Modifier) {
    val mods = listOf(Mod.AUFGABEN to "3 offen", Mod.NOTIZEN to "12 Notizen", Mod.KALENDER to "14:00 Zahnarzt", Mod.UHR to "Wecker 07:00",
        Mod.RECHNER to "Letzte: 42", Mod.DATEIEN to "73 GB belegt", Mod.TRESOR to "Verschlüsselt", Mod.GALERIE to "Fotos und Videos", Mod.MUSIK to "Musik")
    val cols = if (s.start == StartArrangement.D) 3 else 2
    val list = mods.take(if (cols == 3) 9 else 8)
    val layout = when (s.start) { StartArrangement.C -> TileLayout.SIDE; StartArrangement.D -> TileLayout.COLUMN; else -> TileLayout.STACK }
    val g = (s.gap / 2).coerceAtLeast(2.dp)
    Column(modifier.padding(g * 2), verticalArrangement = Arrangement.spacedBy(g)) {
        list.chunked(cols).forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(g)) {
                row.forEach { (m, info) ->
                    StyledTile(m.icon, m.color, m.title, Modifier.weight(1f).fillMaxHeight(), info = info, style = s, layout = layout,
                        nameSize = 11.sp, infoSize = 9.sp, symbolSize = 18.dp, pad = 6.dp, corner = 14, markSize = 40.dp, nameLines = 1, infoLines = 1, onClick = {})
                }
            }
        }
    }
}

/**
 * „Kachel-Stil anpassen“ (picked 3C): a solid page with a small copy of the start page on top and every switch in a sheet below.
 * Every change goes into an own style (a preset in use first becomes „Eigene N“ under „Meine Stile“, picked 4B).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TileStyleCustomize(onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val cs = MaterialTheme.colorScheme
        // solid: in see-through mode the colours carry the wallpaper alpha, which let the page behind show through
        Surface(Modifier.fillMaxSize(), color = cs.surface.copy(alpha = 1f)) {
            val cur = TileStyle.current
            var full by remember { mutableStateOf(false) }
            fun set(edit: TileStyle.() -> TileStyle) { full = !TileStyle.edit(edit) }
            Column(Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { com.multiapp.ui.TitleText(if (cur.own) "„${cur.name}“ anpassen" else "Kachel-Stil anpassen") },
                    navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
                    actions = { TextButton(enabled = cur.own && !cur.sameLook(TileStyle.preset(cur.preset)), onClick = { TileStyle.resetOwn() }) { Text("Zurücksetzen") } },
                    colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = cs.surface.copy(alpha = 1f)),
                )
                // the small start page: every change shows here at once
                MiniStart(cur, Modifier.fillMaxWidth().weight(.42f).padding(horizontal = 36.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(22.dp)).background(cs.surfaceContainerLowest.copy(alpha = 1f))
                    .border(1.dp, cs.outlineVariant, RoundedCornerShape(22.dp)))
                Surface(Modifier.fillMaxWidth().weight(.58f).padding(top = 8.dp), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                    color = cs.surfaceContainer.copy(alpha = 1f)) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding()) {
                        Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
                            Box(Modifier.width(32.dp).height(4.dp).clip(CircleShape).background(cs.onSurfaceVariant.copy(alpha = .4f)))
                        }
                        Text(when {
                            full -> "Es gibt schon ${TileStyle.MAX_OWN} eigene Stile. Lösche einen unter „Meine Stile“, um einen neuen anzulegen."
                            cur.own -> "„${cur.name}“ (aus „${cur.preset}“). Änderungen werden darin gespeichert."
                            else -> "Grundlage „${cur.preset}“. Die erste Änderung legt unter „Meine Stile“ einen neuen Stil an, die Vorlage bleibt."
                        }, style = MaterialTheme.typography.bodySmall, color = if (full) cs.error else cs.onSurfaceVariant)

                        Label("Form", 12)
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
                        Text("„Bisher“ zeigt die Seite wie vor der Überarbeitung. Die Anordnung gehört zum Stil.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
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

                        OutlinedButton(enabled = cur.own && !cur.sameLook(TileStyle.preset(cur.preset)), onClick = { TileStyle.resetOwn() },
                            modifier = Modifier.padding(top = 16.dp, bottom = 24.dp)) {
                            Text("Aussehen wie „${cur.preset}“")
                        }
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
