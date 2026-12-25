package com.multiapp.screens

import com.multiapp.ui.rs
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoveDown
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multiapp.data.CalendarRepo
import com.multiapp.data.LocalCal
import com.multiapp.data.Store
import com.multiapp.data.Switcher
import com.multiapp.data.TileSet
import com.multiapp.ui.Mod
import com.multiapp.ui.ModIcon

private class Step(val icon: ImageVector, val title: String, val sub: String, val quick: Boolean = false, val full: Boolean = true,
    /** „Später“ instead of „Rest überspringen“, and what „Weiter“ does there */
    val later: Boolean = false, val onNext: () -> Unit = {}, val content: @Composable () -> Unit)

/**
 * Short first-start setup. Every step can be skipped; everything can be changed later in Einstellungen.
 * [onDone] is called when the person finishes or skips the rest.
 */
@Composable
fun SetupWizard(onDone: () -> Unit) {
    var i by remember { mutableIntStateOf(0) }
    var quick by remember { mutableStateOf(true) }
    var finished by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    // picked 1B: old apps with something to take along; the guide starts after the setup
    val old = remember { runCatching { com.multiapp.data.Switching.apps(ctx) }.getOrDefault(emptyList()).filter { it.app.way != com.multiapp.data.OldWay.NOTHING } }
    var take by remember { mutableStateOf(old.map { it.app.pkg }.toSet()) }
    val more = if (old.isEmpty()) 0 else 1
    val all = listOfNotNull(
        Step(Icons.Rounded.Restore, "Willkommen bei Multi-App", "Aufgaben, Notizen, Kalender, Uhr, Dateien, Galerie, Musik, Tresor und mehr in einer App. Alles lässt sich später in den Einstellungen ändern.", quick = true) {
            Text("Sprache der App · App language", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            LanguageSection(hints = false)
            Spacer(Modifier.height(16.dp))
            Text("Wie möchtest du starten?", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            ModeCard("Schnell (${6 + more} Schritte)", "Aussehen, Kalender, Sperre, Startseite, „Wechseln zu“. Der Rest bleibt auf den Standardwerten.", quick) { quick = true }
            ModeCard("Ausführlich (${8 + more} Schritte)", "Auch Feiertage, Berechtigungen, Online-Funktionen und Startseite.", !quick) { quick = false }
            Spacer(Modifier.height(14.dp))
            Text("Vom alten Handy umgezogen? Wähle die Umzug-Datei („Multi-App-Umzug-….zip“) oder eine Sicherung aus Google Drive oder von der SD-Karte.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            // Everything came with the file (also these settings): straight to the end page
            RestoreButton("Aus Sicherung wiederherstellen", Modifier.fillMaxWidth()) { finished = true }
            Text("Alle Funktionen erklärt die Hilfe unter Einstellungen › Hilfe und Über.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        },
        Step(Icons.Rounded.Palette, "Aussehen", "Hell, dunkel und deine Farbe.", quick = true) {
            LookSection()
        },
        Step(Icons.Rounded.CalendarMonth, "Kalender", "Wo sollen deine Termine liegen?", quick = true) { CalendarChoice() },
        Step(Icons.Rounded.Celebration, "Feiertage", "Land und Region für Feiertage, und welche besonderen Tage der Kalender zeigt. Wird offline berechnet, Länder mit „online“ nur, wenn du es erlaubst.") { HolidayPrefs() },
        Step(Icons.Rounded.VerifiedUser, "Berechtigungen", "Nur was du nutzen willst. Ohne Berechtigung bleibt der Teil einfach leer.") { PermissionsContent() },
        Step(Icons.Rounded.Public, "Online-Funktionen", "Alles ist aus, bis du es einschaltest. Die empfohlenen lohnen sich.") { OnlineContent() },
        Step(Icons.Rounded.Lock, "Sperre", "Die ganze App oder nur die Notizen mit Fingerabdruck oder Passwort schützen.", quick = true) { LockSection() },
        // The quick setup starts from a ready-made set (picked 2B); the detailed one has the whole Startseite anpassen
        Step(Icons.Rounded.Dashboard, "Startseite", if (quick) "Haken heißt: sichtbar. Nimm weg oder dazu, was du möchtest; mit dem Griff rechts ziehst du es in eine andere Reihenfolge."
            else "Was auf der Startseite zu sehen ist.", quick = true) {
            if (quick) { TileSetCards(); Spacer(Modifier.height(8.dp)); TilesPickList(); Spacer(Modifier.height(8.dp)); TilesByUseSwitch() } else CustomizeContent(scroll = false)
        },
        // Picked 1C; the detailed setup has it in the step before
        Step(Icons.Rounded.Apps, "Wechseln zu", "Das Raster-Symbol oben in jedem Bereich öffnet diese schnelle Auswahl. Welche Bereiche sollen darin stehen?", quick = true, full = false) {
            SwitcherChoice()
        },
        if (old.isEmpty()) null else Step(Icons.Rounded.MoveDown, "Umzug von alten Apps", "Diese Apps habe ich auf deinem Handy gefunden. Was soll mitkommen?", quick = true, later = true,
            onNext = { com.multiapp.data.Switching.plan(ctx, old.map { it.app.pkg }, take) }) {
            SwitchSetupStep(old, take) { take = it }
        },
    )
    val steps = all.filter { if (quick) it.quick else it.full }
    if (i > steps.lastIndex) i = steps.lastIndex
    val last = i == steps.lastIndex
    BackHandler(enabled = i > 0 || finished) { if (finished) finished = false else i-- }
    val step = steps[i]
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            // Progress: "Schritt 3 von 8" and the step name, then one evenly spaced bar per step (plus the end page)
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    Text(if (finished) "Fertig" else "Schritt ${i + 1} von ${steps.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.weight(1f))
                    Text(if (finished) "Alles bereit" else step.title.removeSuffix(" bei Multi-App"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0..steps.size).forEach { k ->
                        Box(Modifier.weight(1f).height(4.dp).background(
                            if (finished || k <= i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest, rs(2)))
                    }
                }
            }
            if (finished) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) { DonePage() }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { finished = false }) { Text("Zurück") }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = onDone) { Text("Los geht's") }
                }
                return@Column
            }
            com.multiapp.ui.DragScrollColumn(Modifier.weight(1f).padding(horizontal = 20.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(52.dp)) {
                    Icon(step.icon, null, Modifier.padding(13.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Text(step.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp))
                Text(step.sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
                Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) { step.content() }
                }
                Spacer(Modifier.height(16.dp))
            }
            // "Rest überspringen" left of "Zurück" and "Weiter"; on its own line above them when the row is too narrow
            androidx.compose.ui.layout.Layout(
                content = {
                    Box { if (i > 0) TextButton(onClick = { finished = true }) { Text(if (step.later) "Später" else "Rest überspringen", maxLines = 1) } }
                    Box { if (i > 0) TextButton(onClick = { i-- }) { Text("Zurück", maxLines = 1) } }
                    Box { Button(onClick = { step.onNext(); if (last) finished = true else i++ }) { Text("Weiter", maxLines = 1) } }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            ) { ms, c ->
                val loose = c.copy(minWidth = 0, minHeight = 0)
                val skip = ms[0].measure(loose); val back = ms[1].measure(loose); val next = ms[2].measure(loose)
                val w = c.maxWidth
                val gap = 8.dp.roundToPx()
                val row = maxOf(back.height, next.height)
                if (skip.width + back.width + next.width + 2 * gap <= w) {
                    val h = maxOf(row, skip.height)
                    layout(w, h) {
                        skip.place(0, (h - skip.height) / 2)
                        next.place(w - next.width, (h - next.height) / 2)
                        back.place(w - next.width - gap - back.width, (h - back.height) / 2)
                    }
                } else {
                    layout(w, skip.height + row) {
                        skip.place((w - skip.width) / 2, 0)
                        next.place(w - next.width, skip.height + (row - next.height) / 2)
                        back.place(w - next.width - gap - back.width, skip.height + (row - back.height) / 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeCard(title: String, sub: String, sel: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)
        .border(if (sel) 2.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, rs(14))
        .selectable(sel, onClick = onClick).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(sel, onClick)
        Column(Modifier.padding(start = 6.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Ready-made sets of start page tiles; the list below them follows and can still be changed by hand. */
@Composable
private fun TileSetCards() {
    val on = TileSet.of(Store.settings.hiddenTiles)
    TileSet.entries.forEach { t ->
        val sel = t == on
        fun pick() { Store.settings = Store.settings.copy(hiddenTiles = t.hidden); Store.save() }
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .border(if (sel) 2.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, rs(14))
            .selectable(sel) { pick() }.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(sel, { pick() })
                Text(t.title, Modifier.padding(start = 6.dp).weight(1f), fontWeight = FontWeight.Medium)
                Text(if (t.shown.size == 1) "1 Kachel" else "${t.shown.size} Kacheln", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AreaIconRows(t.shown, 8, 22.dp)
        }
    }
}

/** Small symbols of [areas], [perRow] next to each other over the whole width. */
@Composable
private fun AreaIconRows(areas: List<Mod>, perRow: Int, size: Dp) {
    areas.chunked(perRow).forEach { r ->
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            r.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { ModIcon(it, size) } }
            if (r.size < perRow) Spacer(Modifier.weight((perRow - r.size).toFloat()))
        }
    }
}

/** What „Wechseln zu“ lists: the standard selection, the same as the start page, or own ticks. */
@Composable
private fun SwitcherChoice() {
    val p = Store.prefs
    val hidden = Store.settings.hiddenTiles
    val tiles = orderedTiles(Store.settings)
    // the ticks made by hand come back after trying another answer
    var kept by remember { mutableStateOf(p.takeIf { Switcher.custom(it) }) }
    var own by remember { mutableStateOf(Switcher.custom(p)) }
    fun pick(k: Int) {
        val now = Store.prefs
        if (own && k != 2) kept = now
        if (k == 2 && !own) setPrefs(Switcher.ownAgain(tiles, hidden, now, kept))
        if (k == 0) setPrefs(Switcher.standard(now))
        if (k == 1) setPrefs(now.copy(switchMode = Switcher.START))
        own = k == 2
    }
    val sel = if (own) 2 else when (p.switchMode) { Switcher.OWN -> 0; Switcher.START -> 1; else -> -1 }
    ModeCard("Vorschlag", "Die 10 wichtigsten Bereiche", sel == 0) { pick(0) }
    ModeCard("Genau wie die Startseite", "Gleiche Bereiche, gleiche Reihenfolge", sel == 1) { pick(1) }
    ModeCard("Selbst wählen", "Eigene Häkchen und eigene Reihenfolge", sel == 2) { pick(2) }
    Spacer(Modifier.height(8.dp))
    if (own) SwitcherOwnList()
    else {
        Text("So sieht es aus", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        AreaIconRows(Switcher.shown(tiles, hidden, p), 7, 30.dp)
    }
}

/** End of the setup: what was set, where to change it, and three things worth knowing. */
@Composable
private fun DonePage() {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(56.dp), tint = Color(0xFF2E9D55))
        Text("Alles bereit", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
        Text("Das hast du eingestellt. Ändern kannst du alles unter Einstellungen.", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
    }
    val ctx = LocalContext.current
    val cal = listOf("Handy-Kalender", "Nur in Multi-App", "Beides")[CalendarRepo.mode(ctx)]
    Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 6.dp)) {
            listOf(
                Triple(Icons.Rounded.Palette, "Aussehen", settingsSummary("look")),
                Triple(Icons.Rounded.CalendarMonth, "Kalender", "$cal · ${settingsSummary("cal")}"),
                Triple(Icons.Rounded.Lock, "Sperre", settingsSummary("lock").removePrefix("Sperre: ")),
                Triple(Icons.Rounded.CloudOff, "Online", settingsSummary("online")),
            ).forEach { (ic, t, v) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(ic, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(t, Modifier.padding(start = 14.dp).weight(1f))
                    Text(v, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1.4f))
                }
            }
        }
    }
    Text("Gut zu wissen", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp, start = 4.dp))
    Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 6.dp)) {
            listOf(
                Icons.Rounded.Search to "Die Einstellungen haben oben eine Suche.",
                Icons.Rounded.Apps to "Raster-Symbol oben: zu jedem Bereich die passende Hilfe.",
                Icons.AutoMirrored.Rounded.Undo to "Etwas gelöscht? Unten auf „Rückgängig“ tippen.",
            ).forEach { (ic, t) ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(ic, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                    Text(t, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 14.dp))
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
}

/** System calendars (synced with Google etc.), the offline calendar inside Multi-App, or both. */
@Composable
private fun CalendarChoice() {
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf(CalendarRepo.mode(ctx)) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Store.calVersion++ }
    fun pick(m: Int) {
        mode = m
        // The choice is kept as a setting, so "Nur in Multi-App" stays offline even if calendar access exists
        Store.prefs = Store.prefs.copy(calMode = m)
        Store.settings = Store.settings.copy(lastCal = if (m == 0) null else LocalCal.ID); Store.save()
        if (m != 1 && !CalendarRepo.canRead(ctx)) perm.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
        Store.calVersion++
    }
    listOf(
        Triple(0, "Handy-Kalender", "Die Kalender auf deinem Handy, z. B. Google Kalender. Synchronisiert mit deinem Konto."),
        Triple(1, "Nur in Multi-App (offline)", "Termine bleiben in der App auf diesem Handy, ohne Konto und ohne Internet. In der Sicherung mit drin."),
        Triple(2, "Beides", "Alle Termine zusammen. Neue Termine landen im Multi-App-Kalender, beim Anlegen kannst du wechseln."),
    ).forEach { (m, title, sub) ->
        val sel = mode == m
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .border(if (sel) 2.dp else 1.dp, if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, rs(14))
            .selectable(sel) { pick(m) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(sel, { pick(m) })
            Column(Modifier.padding(start = 6.dp)) {
                Text(title, fontWeight = FontWeight.Medium)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
