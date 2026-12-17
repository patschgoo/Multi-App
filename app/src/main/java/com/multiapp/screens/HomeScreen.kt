package com.multiapp.screens

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import android.Manifest
import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.CalendarRepo
import com.multiapp.data.Ev
import com.multiapp.data.Settings
import com.multiapp.data.Release
import com.multiapp.data.Store
import com.multiapp.data.Updater
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import com.multiapp.ui.Mod
import com.multiapp.ui.ModIcon
import com.multiapp.ui.Nav
import com.multiapp.ui.RoundCheck
import com.multiapp.ui.deLong
import com.multiapp.ui.fmtSize
import com.multiapp.ui.millisToTime
import com.multiapp.ui.de
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import java.time.LocalDate

fun orderedTiles(s: Settings): List<Mod> {
    val known = s.tileOrder.mapNotNull { n -> Mod.entries.firstOrNull { it.name == n } }
    return known + Mod.entries.filter { it !in known }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(nav: Nav) {
    val ctx = LocalContext.current
    val today = LocalDate.now()
    var customize by remember { mutableStateOf(false) }
    var fabOpen by remember { mutableStateOf(false) }
    val settings = Store.settings
    val events by produceState(emptyList<Ev>(), Store.calVersion) {
        value = withContext(Dispatchers.IO) { CalendarRepo.events(ctx, today, today.plusDays(1)) }
    }
    val countdown by produceState(emptyList<com.multiapp.data.Countdown.Item>(), Store.calVersion, settings.countdownIds, settings.cardCountdown) {
        value = if (!settings.cardCountdown) emptyList() else withContext(Dispatchers.IO) {
            runCatching { com.multiapp.data.Countdown.items(ctx, settings.countdownIds) }.getOrDefault(emptyList())
        }
    }
    val calPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { Store.calVersion++ }
    var updateDialog by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var whatsNew by remember { mutableStateOf<Release?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // With auto-updates on: look for a new GitHub release when the start page opens (at most every 6 hours).
    LaunchedEffect(Unit) {
        if (Updater.auto && System.currentTimeMillis() - Updater.lastCheck > 6 * 3600_000L) Updater.check(ctx)
    }
    // After an update: short message with a link to the release notes.
    LaunchedEffect(Updater.justUpdated) {
        val rel = Updater.justUpdated ?: return@LaunchedEffect
        Updater.justUpdated = null
        val r = snackbar.showSnackbar("Aktualisiert auf ${rel.name}", actionLabel = "Was ist neu", duration = SnackbarDuration.Long)
        if (r == SnackbarResult.ActionPerformed) whatsNew = rel
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = 80.dp)) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Multi-App")
                            Text(today.deLong(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            (ctx as? android.app.Activity)?.let { a -> com.multiapp.data.QrScanner.start(a) { m -> com.multiapp.ui.toast(ctx, m) } }
                        }) { Icon(Icons.Rounded.QrCodeScanner, "QR-Code scannen") }
                        IconButton(onClick = { searching = true }) { Icon(Icons.Rounded.Search, "Suchen") }
                        IconButton(onClick = { customize = true }) { Icon(Icons.Rounded.Tune, "Startseite anpassen") }
                    },
                )
            },
        ) { pad ->
            // Everything fits on one screen: the tiles share whatever height the card leaves.
            Column(
                Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()).navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Updater.available?.let { rel -> UpdateBanner(rel) { updateDialog = true } }
                if (settings.showCard) {
                    TodayCard(settings, events, countdown, nav, onConnect = {
                        calPerm.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                    }, onHide = {
                        val before = Store.settings
                        Store.settings = before.copy(showCard = false); Store.save()
                        scope.launch {
                            val r = snackbar.showSnackbar("Ausgeblendet. Wieder einblenden: Einstellungen › Startseite", actionLabel = "Rückgängig", duration = SnackbarDuration.Long)
                            if (r == SnackbarResult.ActionPerformed) { Store.settings = Store.settings.copy(showCard = true); Store.save() }
                        }
                    })
                }
                val tiles = orderedTiles(settings).filter { it.name !in settings.hiddenTiles }
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    tiles.chunked(2).forEach { row ->
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { m -> Tile(m, tileInfo(m, events), Modifier.weight(1f).fillMaxHeight()) { nav.open(m) } }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Quick add: scrim + menu with equal-size buttons
        AnimatedVisibility(fabOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f))
                    .clickable(remember { MutableInteractionSource() }, null) { fabOpen = false },
            )
        }
        Column(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (fabOpen) {
                QuickBtn(Icons.Rounded.Event, "Termin", Mod.KALENDER.color) { fabOpen = false; nav.open(Mod.KALENDER, "new") }
                QuickBtn(Icons.Rounded.TaskAlt, "Aufgabe", Mod.AUFGABEN.color) { fabOpen = false; nav.open(Mod.AUFGABEN, "new") }
                QuickBtn(Icons.Rounded.StickyNote2, "Notiz", Mod.NOTIZEN.color) { fabOpen = false; nav.open(Mod.NOTIZEN, "new") }
                QuickBtn(Icons.Rounded.Checklist, "Checkliste", Mod.NOTIZEN.color) { fabOpen = false; nav.open(Mod.NOTIZEN, "newcheck") }
                QuickBtn(Icons.Rounded.PhotoCamera, "Foto-Notiz", Mod.NOTIZEN.color) { fabOpen = false; nav.open(Mod.NOTIZEN, "photo") }
            }
            FloatingActionButton(
                onClick = { fabOpen = !fabOpen },
                containerColor = if (fabOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                contentColor = if (fabOpen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
            ) { Icon(if (fabOpen) Icons.Rounded.Close else Icons.Rounded.Add, if (fabOpen) "Schließen" else "Hinzufügen") }
        }
    }

    if (customize) CustomizeDialog { customize = false }
    if (searching) SearchScreen(nav) { searching = false }
    Updater.available?.let { rel -> if (updateDialog) UpdateDialog(rel) { updateDialog = false } }
    whatsNew?.let { WhatsNewDialog(it) { whatsNew = null } }
}

@Composable
private fun QuickBtn(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 3.dp,
        modifier = Modifier.width(176.dp).height(48.dp),
    ) {
        Row(Modifier.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = color)
            Spacer(Modifier.width(12.dp))
            Text(label, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun Tile(m: Mod, info: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 1.dp,
        modifier = modifier,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val h = maxHeight
            if (h < 104.dp) {
                // Small tiles: icon beside the text.
                Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ModIcon(m, if (h < 64.dp) 30.dp else 36.dp)
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(m.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (h >= 64.dp) Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (h >= 84.dp) 2 else 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    ModIcon(m, 40.dp)
                    Column {
                        Text(m.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private fun tileInfo(m: Mod, events: List<Ev>): String = when (m) {
    Mod.KALENDER -> {
        val now = System.currentTimeMillis()
        events.firstOrNull { !it.allDay && it.end > now }?.let { "Nächster: ${millisToTime(it.begin).de()} ${it.title}" }
            ?: if (events.isEmpty()) "Heute keine Termine" else "${events.size} Termine heute"
    }
    Mod.AUFGABEN -> {
        val open = Store.tasks.count { !it.done }
        val od = Store.tasks.count { it.overdue }
        if (open == 0) "Alles erledigt" else "$open offen" + if (od > 0) ", $od überfällig" else ""
    }
    Mod.NOTIZEN -> {
        val c = Store.notes.count { it.checklist }
        "${Store.notes.size - c} Notizen, $c Checklisten"
    }
    Mod.DATEIEN -> runCatching {
        val st = StatFs(Environment.getExternalStorageDirectory().path)
        "${fmtSize(st.totalBytes - st.availableBytes)} von ${fmtSize(st.totalBytes)} belegt"
    }.getOrDefault("Speicher durchsuchen")
    Mod.RECHNER -> Store.calcHistory.lastOrNull()?.substringAfterLast("= ")?.let { "Letzte: $it" } ?: "Rechnen & Umrechnen"
    Mod.ARCHIVE -> Store.archives.lastOrNull()?.name ?: "RAR, 7z, ZIP und mehr entpacken"
    Mod.APPS -> "Apps als APK sichern"
    Mod.EINSTELLUNGEN -> "Startseite, Rechte, Updates"
}

@Composable
private fun TodayCard(s: Settings, events: List<Ev>, countdown: List<com.multiapp.data.Countdown.Item>, nav: Nav, onConnect: () -> Unit, onHide: () -> Unit) {
    val ctx = LocalContext.current
    val onP = MaterialTheme.colorScheme.onPrimary
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box {
        IconButton(onClick = onHide, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(40.dp)) {
            Icon(Icons.Rounded.VisibilityOff, "Heute-Karte ausblenden", tint = onP.copy(alpha = .85f))
        }
        Column(Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 48.dp)) {
            if (s.cardCountdown && countdown.isNotEmpty()) {
                Column(Modifier.clickable { nav.open(Mod.KALENDER) }) {
                    countdown.forEach { c ->
                        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("⏳", modifier = Modifier.width(24.dp))
                            Text(c.ev.title, Modifier.weight(1f), color = onP, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(c.label, color = onP, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(10.dp)).background(onP.copy(alpha = .16f)).padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                    }
                }
                if (s.cardEvents || s.cardTasks) HorizontalDivider(Modifier.padding(vertical = 10.dp), color = onP.copy(alpha = .3f))
            }
            if (s.cardEvents) {
                if (!CalendarRepo.canRead(ctx)) {
                    Text("Termine aus deinem Kalender anzeigen?", color = onP)
                    TextButton(onClick = onConnect) { Text("Kalender verbinden", color = onP, fontWeight = FontWeight.Bold) }
                } else if (events.isEmpty()) {
                    Text("Heute keine Termine", color = onP, style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.clickable { nav.open(Mod.KALENDER) })
                } else {
                    Column(Modifier.clickable { nav.open(Mod.KALENDER) }) {
                        events.take(4).forEach { e ->
                            Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (e.allDay) "Ganzt." else millisToTime(e.begin).de(), color = onP.copy(alpha = .8f),
                                    modifier = Modifier.width(56.dp), style = MaterialTheme.typography.bodyMedium)
                                Text(e.title, color = onP, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (events.size > 4) Text("+ ${events.size - 4} weitere Termine", color = onP.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (s.cardTasks) {
                val tasks = Store.tasks.filter { it.forToday }.sortedByDescending { it.important }
                if (s.cardEvents) HorizontalDivider(Modifier.padding(vertical = 10.dp), color = onP.copy(alpha = .3f))
                if (tasks.isEmpty()) {
                    Text("Keine Aufgaben für heute", color = onP.copy(alpha = .9f), modifier = Modifier.clickable { nav.open(Mod.AUFGABEN) })
                } else {
                    tasks.take(3).forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { nav.open(Mod.AUFGABEN) }) {
                            RoundCheck(false, onP, 18.dp) { Store.upsertTask(t.copy(done = true, doneAt = System.currentTimeMillis())) }
                            Text(t.title, color = onP, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (tasks.size > 3) Text("+ ${tasks.size - 3} weitere Aufgaben heute", color = onP.copy(alpha = .8f),
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp))
                }
            }
            if (s.cardNote) {
                Store.notes.filter { it.pinned && !it.locked }.maxByOrNull { it.modified }?.let { n ->
                    HorizontalDivider(Modifier.padding(vertical = 10.dp), color = onP.copy(alpha = .3f))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { nav.open(Mod.NOTIZEN, "open:${n.id}") }) {
                        Text(n.displayTitle, color = onP, fontWeight = FontWeight.Medium)
                        val preview = if (n.checklist) n.items.joinToString("  ") { (if (it.done) "☑ " else "☐ ") + it.title } else n.body
                        Text(preview, color = onP.copy(alpha = .85f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        }
    }
}

/** Start page customization: card parts and tile order/visibility. */
@Composable
fun CustomizeDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
        title = { Text("Startseite anpassen") },
        text = { CustomizeContent() },
    )
}

@Composable
fun CustomizeContent(scroll: Boolean = true) {
    val s = Store.settings
    fun set(n: Settings) { Store.settings = n; Store.save() }
    // In Settings the page itself scrolls; a second scroll inside it crashes.
    Column(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier) {
        SwitchRow("Heute-Karte anzeigen", s.showCard) { set(s.copy(showCard = it)) }
        if (s.showCard) {
            SwitchRow("  Termine", s.cardEvents) { set(s.copy(cardEvents = it)) }
            SwitchRow("  Aufgaben", s.cardTasks) { set(s.copy(cardTasks = it)) }
            SwitchRow("  Angeheftete Notiz", s.cardNote) { set(s.copy(cardNote = it)) }
            SwitchRow("  Countdown (Reisen, Urlaub, markierte Termine)", s.cardCountdown) { set(s.copy(cardCountdown = it)) }
        }
        Text("Kacheln", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        val order = orderedTiles(s)
        order.forEachIndexed { i, m ->
            val hidden = m.name in s.hiddenTiles
            Row(verticalAlignment = Alignment.CenterVertically) {
                ModIcon(m, 28.dp)
                Text(m.title, Modifier.weight(1f).padding(start = 10.dp), color = if (hidden) MaterialTheme.colorScheme.outline else Color.Unspecified)
                IconButton(onClick = {
                    set(s.copy(hiddenTiles = if (hidden) s.hiddenTiles - m.name else s.hiddenTiles + m.name))
                }, modifier = Modifier.size(36.dp)) {
                    Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (hidden) "Einblenden" else "Ausblenden")
                }
                IconButton(enabled = i > 0, onClick = {
                    val l = order.map { it.name }.toMutableList(); l.add(i - 1, l.removeAt(i)); set(s.copy(tileOrder = l))
                }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowUpward, "Nach oben") }
                IconButton(enabled = i < order.lastIndex, onClick = {
                    val l = order.map { it.name }.toMutableList(); l.add(i + 1, l.removeAt(i)); set(s.copy(tileOrder = l))
                }, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.ArrowDownward, "Nach unten") }
            }
        }
    }
}

@Composable
fun SwitchRow(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, onChange)
    }
}
