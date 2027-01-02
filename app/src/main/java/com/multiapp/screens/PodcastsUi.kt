package com.multiapp.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.AudioLib
import com.multiapp.data.ErrorText
import com.multiapp.data.Music
import com.multiapp.data.PodFeed
import com.multiapp.data.Podcasts
import com.multiapp.ui.Act
import com.multiapp.ui.ButtonRow
import com.multiapp.ui.DialogButtons
import com.multiapp.ui.EmptyState
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun length(s: Int): String = if (s <= 0) "" else if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
private fun day(ms: Long): String {
    if (ms <= 0) return ""
    val d = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate(); val now = LocalDate.now()
    return when (d) { now -> "heute"; now.minusDays(1) -> "gestern"; else -> d.format(DateTimeFormatter.ofPattern(if (d.year == now.year) "d. MMM" else "d. MMM yyyy", Locale.GERMANY)) }
}

/** Musik › Podcasts (long-run 19B): what is new, one row per podcast. */
@Composable
fun PodcastsTab(onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var add by remember { mutableStateOf(false) }
    var rules by remember { mutableStateOf(false) }
    var bin by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { Podcasts.load(ctx); if (Podcasts.shows.isNotEmpty()) launch { Podcasts.refresh(ctx, hand = false) } }
    val shows = Podcasts.shows.sortedByDescending { it.eps.firstOrNull()?.date ?: 0L }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (shows.isEmpty()) item {
            EmptyState(Icons.Rounded.Podcasts, Color(0xFF9C5FC9), "Noch keine Podcasts",
                "Such einen Podcast nach Namen oder füge seine Feed-Adresse ein. Neue Folgen laden dann im WLAN von selbst, gehörte und alte verschwinden wieder. Bis dahin geht hier nichts ins Internet.",
                action = "Podcast hinzufügen", onAction = { add = true })
        } else item {
            ButtonRow(listOf(Act(if (Podcasts.refreshing) "Wird geladen …" else "Aktualisieren", Icons.Rounded.Refresh, enabled = !Podcasts.refreshing) {
                scope.launch { val n = Podcasts.refresh(ctx, hand = true); toast(ctx, if (n == 0) "Keine neuen Folgen" else com.multiapp.ui.anz(n, "neue Folge")) }
            }, Act("Regeln", Icons.Rounded.Tune) { rules = true }))
        }
        items(shows, key = { it.id }) { s ->
            val e = s.eps.firstOrNull()
            Row(Modifier.fillMaxWidth().clip(rs(16)).background(MaterialTheme.colorScheme.surfaceContainerLow).clickable { onOpen(s.id) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(s, 52)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(s.title, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (e != null) Text(e.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (s.error.isNotEmpty()) s.error else listOf(if (s.fresh > 0) "${s.fresh} neu" else day(e?.date ?: 0), length(e?.seconds ?: 0)).filter { it.isNotEmpty() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = if (s.error.isNotEmpty()) MaterialTheme.colorScheme.error else if (s.fresh > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (e != null) LoadButton(s, e)
            }
        }
        if (shows.isNotEmpty()) item {
            Row(Modifier.fillMaxWidth().clip(rs(16)).clickable { add = true }.padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.padding(start = 24.dp)) { Text("Podcast hinzufügen"); Text("Name oder Feed-Adresse", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        if (binCount(BinKind.PODCASTS) > 0) item {
            Row(Modifier.fillMaxWidth().clip(rs(16)).clickable { bin = true }.padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(binLabel(BinKind.PODCASTS), Modifier.padding(start = 24.dp))
            }
        }
    }
    if (bin) AllBinWindow(BinKind.PODCASTS) { bin = false }
    if (add) AddPodcast({ add = false }) { add = false; onOpen(it) }
    if (rules) PodcastRules { rules = false }
}

@Composable
private fun Cover(s: Podcasts.Show, dp: Int) = AudioArt("pod|${s.id}", s.title, null, Podcasts.folder(s), dp.dp, 12)

/** ⤓, the progress, or ✓ when the episode is on the phone. */
@Composable
private fun LoadButton(s: Podcasts.Show, e: PodFeed.Ep) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = Podcasts.loading[e.url]
    val here by produceState(false, e.guid, Podcasts.version) { value = withContext(Dispatchers.IO) { Podcasts.fileOf(s, e).isFile } }
    when {
        p != null -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { if (p < 0f) CircularProgressIndicator(Modifier.size(24.dp)) else CircularProgressIndicator(progress = { p }, modifier = Modifier.size(24.dp)) }
        here -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.DownloadDone, "Auf dem Handy", tint = com.multiapp.ui.Status.GUT.fg()) }
        else -> IconButton(onClick = { scope.launch { Podcasts.download(ctx, s, e).onFailure { toast(ctx, ErrorText.of(it)) } } }) { Icon(Icons.Rounded.Download, "Herunterladen", tint = MaterialTheme.colorScheme.primary) }
    }
}

/** One podcast with all its episodes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PodcastPage(id: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = Podcasts.shows.firstOrNull { it.id == id }
    // what was new when the page opened stays marked until it closes
    val since = remember(id) { s?.looked ?: 0L }
    LaunchedEffect(id) { s?.let { Podcasts.looked(ctx, it) } }
    LaunchedEffect(s == null) { if (s == null) onBack() }
    BackHandler { onBack() }
    if (s == null) return
    var menu by remember { mutableStateOf(false) }
    var end by remember { mutableStateOf(false) }
    var all by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf<PodFeed.Ep?>(null) }
    Scaffold(containerColor = Color.Transparent, topBar = {
        TopAppBar(colors = com.multiapp.ui.barColors(), title = { com.multiapp.ui.TitleText(s.title) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
            actions = { Box { IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(menu, { menu = false }) {
                    com.multiapp.ui.MenuLine("Aktualisieren", Icons.Rounded.Refresh) { menu = false; scope.launch { Podcasts.refresh(ctx, hand = true) } }
                    com.multiapp.ui.MenuLine("Feed-Adresse teilen", Icons.Rounded.Info) { menu = false
                        runCatching { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, s.url), null)) } }
                    com.multiapp.ui.MenuLine("Nicht mehr abonnieren", Icons.Rounded.Delete) { menu = false; end = true }
                } } })
    }, bottomBar = { if (Music.current != null) Box(Modifier.navigationBarsPadding()) { MiniPlayer() } }) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 40.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(8.dp)) {
                    Cover(s, 96)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(s.author, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        if (s.text.isNotEmpty()) Text(s.text, Modifier.clickable { all = !all }.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, maxLines = if (all) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis)
                        if (s.error.isNotEmpty()) Text(s.error, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            items(s.eps, key = { it.guid }) { e -> EpisodeRow(s, e, e.date > since) { info = e } }
        }
    }
    info?.let { e -> AlertDialog(onDismissRequest = { info = null }, title = { Text(e.title) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(listOf(day(e.date), length(e.seconds)).filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            Text(e.text.ifEmpty { "Keine Beschreibung" }, Modifier.padding(top = 8.dp))
        }
    }, confirmButton = { DialogButtons(Act("Abspielen") { info = null; Podcasts.play(ctx, s, e) }, Act("Schließen") { info = null }) }) }
    if (end) com.multiapp.ui.ConfirmDialog("„${s.title}“ nicht mehr abonnieren?", "Geladene Folgen werden vom Handy gelöscht. Der Podcast bleibt 30 Tage im Papierkorb.", "Beenden", { end = false }) {
        onBack(); val bin = Podcasts.remove(ctx, s)
        com.multiapp.ui.Undo.show("Nicht mehr abonniert") { com.multiapp.data.ItemTrash.find(bin)?.let { com.multiapp.data.ItemTrash.restore(ctx, it) } }
    }
}

@Composable
private fun EpisodeRow(s: Podcasts.Show, e: PodFeed.Ep, new: Boolean, onInfo: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val f = remember(s.id, e.guid) { Podcasts.fileOf(s, e) }
    val now = Music.current?.path == f.path
    val heard = e.guid in s.heard
    val pos = AudioLib.user.pos[f.path] ?: 0L
    val cs = MaterialTheme.colorScheme
    val here by produceState(false, e.guid, Podcasts.version, menu) { value = withContext(Dispatchers.IO) { f.isFile } }
    Row(Modifier.fillMaxWidth().clip(rs(12)).clickable { if (now) Music.toggle() else Podcasts.play(ctx, s, e) }.padding(start = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.title, color = if (now) cs.primary else if (heard) cs.onSurfaceVariant else cs.onSurface, fontWeight = if (new && !heard) FontWeight.Medium else FontWeight.Normal)
            Text(listOf(if (new && !heard) "neu" else "", day(e.date), length(e.seconds), if (heard) "gehört" else if (pos > 0 && e.seconds > 0) "noch ${length((e.seconds - pos / 1000).toInt().coerceAtLeast(0))}" else "", if (e.guid in s.kept) "bleibt" else "").filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = if (new && !heard) cs.primary else cs.onSurfaceVariant)
            if (!heard && pos > 0 && e.seconds > 0) LinearProgressIndicator(progress = { (pos / 1000f / e.seconds).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        }
        LoadButton(s, e)
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
            DropdownMenu(menu, { menu = false }) {
                com.multiapp.ui.MenuLine("Beschreibung", Icons.Rounded.Info) { menu = false; onInfo() }
                com.multiapp.ui.MenuLine("Als Nächstes spielen", Icons.Rounded.PlaylistAdd) { menu = false; Music.playNext(ctx, listOf(f)); toast(ctx, "Wird als Nächstes gespielt") }
                com.multiapp.ui.MenuLine(if (heard) "Als ungehört" else "Als gehört", Icons.Rounded.Check) { menu = false; Podcasts.setHeard(ctx, s, e, !heard) }
                com.multiapp.ui.MenuLine(if (e.guid in s.kept) "Nicht mehr behalten" else "Immer behalten", Icons.Rounded.PushPin) { menu = false; Podcasts.setKept(ctx, s, e, e.guid !in s.kept) }
                if (here) com.multiapp.ui.MenuLine("Vom Handy löschen", Icons.Rounded.Delete) { menu = false; Podcasts.drop(ctx, s, e) }
            }
        }
    }
}

/** By name (Apple's public list) or by feed address. */
@Composable
private fun AddPodcast(onDismiss: () -> Unit, onAdded: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var hits by remember { mutableStateOf<List<Podcasts.Hit>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    fun add(url: String) {
        if (busy) return
        busy = true; error = null
        scope.launch { Podcasts.add(ctx, url).onSuccess { s -> onAdded(s.id); Podcasts.refresh(ctx, hand = false) }.onFailure { error = ErrorText.of(it).let { e -> if (e == ErrorText.UNKNOWN) "Unter dieser Adresse liegt kein Podcast" else e } }; busy = false }
    }
    fun go() {
        if (q.trim().length < 2 || busy) return
        if (Podcasts.isAddress(q)) { add(q); return }
        busy = true; error = null
        scope.launch { withContext(Dispatchers.IO) { runCatching { Podcasts.search(q) } }.onSuccess { hits = it; if (it.isEmpty()) error = "Keinen Podcast gefunden" }.onFailure { error = ErrorText.of(it) }; busy = false }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Podcast hinzufügen") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Die Suche nach Namen fragt das öffentliche Podcast-Verzeichnis von Apple; gesendet wird nur das Suchwort. Mit einer Feed-Adresse wird nur der Podcast selbst gefragt.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Name oder Feed-Adresse") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { go() }), trailingIcon = { IconButton(onClick = { go() }) { Icon(Icons.Rounded.Search, "Suchen") } })
            if (busy) BusyRow("Wird gesucht …")
            error?.let { Text(it, Modifier.padding(top = 10.dp), color = MaterialTheme.colorScheme.error) }
            hits.orEmpty().forEach { h ->
                Column(Modifier.fillMaxWidth().clip(rs(12)).clickable { add(h.feed) }.padding(vertical = 10.dp, horizontal = 6.dp)) {
                    Text(h.title)
                    Text(listOf(h.author, if (h.count > 0) com.multiapp.ui.anz(h.count, "Folge") else "").filter { it.isNotEmpty() }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }, confirmButton = { DialogButtons(Act("Suchen", enabled = !busy && q.trim().length >= 2) { go() }, Act("Abbrechen") { onDismiss() }) })
}

/** Also reached from Einstellungen › Online-Funktionen. */
@Composable
fun PodcastRules(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val r = Podcasts.rules
    val auto = listOf(0, 1, 3, 10); val heard = listOf(0, 1, 7, -1); val old = listOf(7, 30, 90, 0)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Regeln für alle Podcasts") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            PrefChoice("Neue Folgen laden", "Von selbst, alle paar Stunden", listOf("Aus", "Die neueste", "Die neuesten 3", "Die neuesten 10"), auto.indexOf(r.auto).coerceAtLeast(0), 2) { Podcasts.setRules(ctx, r.copy(auto = auto[it])) }
            PrefSwitch("Nur im WLAN laden", null, r.wifi, true) { Podcasts.setRules(ctx, r.copy(wifi = it)) }
            PrefChoice("Gehörte löschen", null, listOf("Sofort", "Nach 1 Tag", "Nach 7 Tagen", "Nie"), heard.indexOf(r.heardDays).coerceAtLeast(0), 1) { Podcasts.setRules(ctx, r.copy(heardDays = heard[it])) }
            PrefChoice("Nicht gehörte löschen", null, listOf("Nach 7 Tagen", "Nach 30 Tagen", "Nach 90 Tagen", "Nie"), old.indexOf(r.oldDays).coerceAtLeast(0), 1) { Podcasts.setRules(ctx, r.copy(oldDays = old[it])) }
            Text("„Immer behalten“ bei einer Folge geht vor. Gelöscht wird nur die Datei, die Folge bleibt in der Liste.", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }, confirmButton = { DialogButtons(Act("Fertig") { onDismiss() }) })
}
