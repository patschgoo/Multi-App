package com.multiapp.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Ev
import com.multiapp.data.Media
import com.multiapp.data.Store
import com.multiapp.data.PhotoIndex
import com.multiapp.data.PhotoMore
import com.multiapp.ui.anz
import com.multiapp.ui.fmtSize
import com.multiapp.ui.rs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

// ------------------------------------------------------------------------------------------------ memories (16A)

/** „Vor 1 Jahr / 3 Jahren …“ cards over the photos; a tap starts the slideshow of that day. */
@Composable
fun MemoryRow(mems: List<PhotoMore.Memory>, events: List<Ev>, onOpen: (PhotoMore.Memory) -> Unit) {
    val ctx = LocalContext.current
    PhotoIndex.version
    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(mems, key = { it.years }) { m ->
            val sub = remember(m, events, PhotoIndex.version) { PhotoMore.memorySub(ctx, m, events) }
            Box(Modifier.width(if (mems.size == 1) 220.dp else 128.dp).height(150.dp).clip(rs(16)).clickable { onOpen(m) }) {
                Thumb(m.items[m.items.size / 2], 320, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .6f)))))
                Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
                    Text(m.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    Text(sub, color = Color.White, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ similar and blurry (18 A+B)

/**
 * „Ähnliche Fotos“ (shots seconds apart, the sharpest kept, the rest into the Papierkorb with „Rückgängig“) and, when
 * switched on, „Unscharfe Fotos“ as a second tab.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimilarPhotos(all: List<Media>, onBack: () -> Unit, onTrash: (List<Media>, () -> Unit) -> Unit) {
    val ctx = LocalContext.current
    val s = PhotoMore.settings
    var tab by remember { mutableIntStateOf(if (s.similar || !s.blurry) 0 else 1) }
    var tick by remember { mutableIntStateOf(0) }
    BackHandler { onBack() }
    val groups by produceState<List<PhotoMore.Similar>?>(null, all, tick) {
        value = withContext(Dispatchers.IO) { runCatching { PhotoMore.similar(ctx, all) }.getOrDefault(emptyList()) }
    }
    val blurry by produceState<List<Media>?>(null, all, tick, PhotoIndex.version) {
        value = withContext(Dispatchers.IO) { runCatching { PhotoMore.blurry(ctx, all) }.getOrDefault(emptyList()) }
    }
    // what goes into the Papierkorb: everything but the photo to keep (tap to change)
    var out by remember { mutableStateOf<Set<Long>?>(null) }
    LaunchedEffect(groups, blurry, tab) {
        out = if (tab == 0) groups?.flatMap { g -> g.items.filter { it.id != g.keep.id } }?.map { it.id }?.toSet()
        else blurry?.map { it.id }?.toSet()
    }
    Scaffold(
        topBar = {
            // the shared top bar of every area (re-check 14A)
            val nav = com.multiapp.ui.NavHolder.nav
            val t = if (tab == 0) "Ähnliche Fotos" else "Unscharfe Fotos"
            if (nav != null) com.multiapp.ui.ModuleTopBar(t, nav, onBack = onBack)
            else TopAppBar(colors = com.multiapp.ui.barColors(), title = { com.multiapp.ui.TitleText(t) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } })
        },
        bottomBar = {
            val list = (if (tab == 0) groups?.flatMap { it.items } else blurry).orEmpty().filter { it.id in (out ?: emptySet()) }
            if (list.isNotEmpty()) Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                Button(onClick = { onTrash(list) { tick++ } }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp))
                    Text("${anz(list.size, "Foto")} in den Papierkorb (${fmtSize(list.sumOf { it.size })})", Modifier.padding(start = 8.dp))
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (s.similar && s.blurry) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(tab == 0, { tab = 0 }, { Text("Ähnlich") })
                FilterChip(tab == 1, { tab = 1 }, { Text("Unscharf") })
            }
            val sel = out ?: emptySet()
            fun flip(id: Long) { out = if (id in sel) sel - id else sel + id }
            if (tab == 0) {
                val l = groups
                when {
                    l == null -> Busy("Suche ähnliche Fotos …")
                    l.isEmpty() -> com.multiapp.ui.EmptyState(Icons.Rounded.Delete, MaterialTheme.colorScheme.primary, "Keine ähnlichen Fotos",
                        "Fotos, die innerhalb von Sekunden hintereinander aufgenommen wurden und gleich aussehen, erscheinen hier.")
                    else -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                        item {
                            Text("Das schärfste Foto jeder Gruppe bleibt. Tippen ändert, was in den Papierkorb kommt.", Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        items(l, key = { it.items.first().id }) { g ->
                            val d = Instant.ofEpochMilli(g.items.first().time).atZone(ZoneId.systemDefault()).toLocalDate()
                            Text("${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.GERMAN)} ${d.dayOfMonth}. " +
                                "${PhotoMore.MONTHS[d.monthValue - 1].take(3)}. ${d.year} · ${anz(g.items.size, "Foto")} in ${g.spanSec} s",
                                Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp), fontWeight = FontWeight.Medium)
                            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                g.items.take(8).forEach { m ->
                                    SimilarCell(m, keep = m.id !in sel, Modifier.weight(1f)) { flip(m.id) }
                                }
                                repeat((4 - g.items.size).coerceAtLeast(0)) { Box(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            } else {
                val l = blurry
                val photos = remember(all) { all.filter { !it.video } }
                val read = remember(photos, PhotoIndex.version) { PhotoIndex.doneCount(ctx, photos) }
                if (read < photos.size) Text("Geprüft: $read von ${photos.size} Fotos. Der Rest wird beim Laden des Handys gelesen.",
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                when {
                    l == null -> Busy("Suche unscharfe Fotos …")
                    l.isEmpty() -> com.multiapp.ui.EmptyState(Icons.Rounded.Delete, MaterialTheme.colorScheme.primary, "Keine unscharfen Fotos", "Verwackelte oder unscharfe Fotos erscheinen hier.")
                    else -> LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(l, key = { it.id }) { m -> SimilarCell(m, keep = m.id !in sel, Modifier) { flip(m.id) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Busy(text: String) {
    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(text, Modifier.padding(start = 12.dp))
    }
}

/** A photo in a group: green frame and „Behalten“, or the selection circle for the Papierkorb. */
@Composable
private fun SimilarCell(m: Media, keep: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val green = Color(0xFF4CAF50)
    Box(modifier.aspectRatio(1f).clip(rs(8)).clickable(onClick = onTap)
        .then(if (keep) Modifier.border(3.dp, green, rs(8)) else Modifier)) {
        Thumb(m, 320, Modifier.fillMaxSize(), selected = if (keep) null else true)
        if (keep) Text("Behalten", color = Color.White, fontSize = 10.5.sp, modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
            .clip(rs(6)).background(green).padding(horizontal = 5.dp, vertical = 1.dp))
    }
}

// ------------------------------------------------------------------------------------------------ search (17C)

/** The chips and the list of what was found, above the grid. [pick] = the hit shown in the grid, null = all. */
@Composable
fun PhotoSearchHead(hits: List<PhotoMore.Hit>, kind: PhotoMore.Kind?, onKind: (PhotoMore.Kind?) -> Unit, pick: Int?, onPick: (Int?) -> Unit) {
    val chips = PhotoMore.searchChips(hits)
    Column {
        if (chips.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            chips.forEach { k -> FilterChip(kind == k, { onKind(if (kind == k) null else k); onPick(null) }, { Text(k.chip, maxLines = 1) }) }
        }
        hits.forEachIndexed { i, h ->
            if (kind != null && h.kind != kind) return@forEachIndexed
            Row(Modifier.fillMaxWidth().clip(rs(10)).clickable { onPick(if (pick == i) null else i) }.padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(h.title, color = if (pick == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (pick == i) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text(" · ${anz(h.items.size, "Foto")}", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ settings

/** Galerie-Einstellungen: Rückblick, Ähnliche/Unscharfe Fotos, what is read while charging. */
@Composable
fun PhotoMorePrefs() {
    val ctx = LocalContext.current
    val s = remember(PhotoMore.settings) { PhotoMore.load(ctx) }
    fun set(n: PhotoMore.Settings) = PhotoMore.set(ctx, n)
    Column {
        Text("Rückblick", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
        PrefSwitch("„Vor 1 Jahr“ in Galerie › Fotos", "Fotos von diesem Tag vor einem Jahr oder mehr, antippen startet die Diashow.", s.memGallery, true) { set(s.copy(memGallery = it)) }
        PrefSwitch("„Vor 1 Jahr“ auf der Heute-Karte", null, s.memHeute, true) { set(s.copy(memHeute = it)) }
        Text("Aufräumen", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        PrefSwitch("Ähnliche Fotos", "Fotos, die Sekunden nacheinander aufgenommen wurden: das schärfste bleibt.", s.similar, true) { set(s.copy(similar = it)) }
        PrefSwitch("Unscharfe Fotos", "Verwackelte Fotos als zweite Gruppe. Wird beim Laden geprüft.", s.blurry, false) { set(s.copy(blurry = it)) }
        Text("Suche in Fotos (beim Laden, alles auf dem Handy)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        PrefSwitch("Orte", "Aus den Standortdaten der Fotos, mit einer eingebauten Ortsliste (GeoNames).", s.places, true) { set(s.copy(places = it)) }
        PrefSwitch("Text in Fotos", null, s.text, true) { set(s.copy(text = it)) }
        PrefSwitch("Personen, Tiere und Dinge", "Person, Hund, Auto, Essen … erkennt das Handy selbst, für die Suche und „Entdecken“. Wer jemand ist, weiß es dabei nicht.", s.things, true) { set(s.copy(things = it)) }
        PrefSwitch("Gleiche Person", "Gesichter derselben Person werden zu einer Gruppe, du gibst ihr einmal einen Namen und findest sie danach in der Suche. Alles auf dem Handy. Gruppen können falsch sein: zusammenführen oder Fotos herausnehmen geht in „Entdecken“. Ausschalten löscht Gesichter und Namen.", s.faces, false) { set(s.copy(faces = it)) }
        PhotoIndex.reading?.let { Text("Wird gelesen: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        androidx.compose.material3.TextButton(onClick = { PhotoIndex.forget(ctx); com.multiapp.ui.toast(ctx, "Wird beim nächsten Laden neu gelesen") }) {
            Text("Gelesenes vergessen")
        }
    }
}

// ------------------------------------------------------------------------------------------------ Entdecken (17 follow-up A+B+C)

private class Discover(
    val people: List<com.multiapp.data.Faces.Person>,
    val peopleAll: List<Media>,
    val animals: List<Pair<String, List<Media>>>,
    val things: List<Pair<String, List<Media>>>,
)

/** What is open in „Entdecken“: a title and its photos; [person] = a face group that can be named, merged and cleaned. */
private data class DiscoverOpen(val title: String, val items: List<Media>, val person: Int? = null)

/**
 * The „Entdecken“ tab of Galerie: rows of circles for Personen, Tiere and Dinge, all read on the phone while it charges.
 * With „Gleiche Person“ on, Personen shows one circle per person (named once with „+ Name“).
 */
@Composable
fun DiscoverTab(all: List<Media>, onShow: (List<Media>, Int) -> Unit) {
    val ctx = LocalContext.current
    val photos = remember(all) { all.filter { !it.video } }
    val faces = PhotoMore.settings.faces
    val data by produceState<Discover?>(null, photos, PhotoIndex.version, com.multiapp.data.Faces.version, faces) {
        value = withContext(Dispatchers.Default) {
            Discover(
                if (faces) com.multiapp.data.Faces.people(ctx, photos) else emptyList(),
                PhotoMore.groupPhotos(ctx, photos, PhotoMore.Group.PEOPLE),
                PhotoMore.labelsOf(ctx, photos, PhotoMore.Group.ANIMALS),
                PhotoMore.labelsOf(ctx, photos, PhotoMore.Group.THINGS).take(24),
            )
        }
    }
    var open by remember { mutableStateOf<DiscoverOpen?>(null) }
    BackHandler(enabled = open != null) { open = null }
    val d = data
    open?.let { o ->
        // a person's photos follow the changes (named, merged, photos taken out)
        val person = o.person?.let { id -> d?.people?.firstOrNull { it.id == id } }
        val items = person?.photos ?: o.items
        DiscoverGrid(o.copy(title = person?.name?.ifBlank { "Ohne Namen" } ?: o.title, items = items), d?.people.orEmpty(), onClose = { open = null }, onShow = onShow)
        return
    }
    if (d == null) { Busy("Wird zusammengestellt …"); return }
    if (d.peopleAll.isEmpty() && d.animals.isEmpty() && d.things.isEmpty() && d.people.isEmpty()) {
        // the shared empty page (re-check 14A)
        com.multiapp.ui.EmptyState(Icons.Rounded.PhotoLibrary, MaterialTheme.colorScheme.primary, "Noch nichts zu entdecken",
            "Das Handy liest die Fotos, während es lädt. Danach stehen hier Personen, Tiere und Dinge. Alles bleibt auf dem Handy." +
                (PhotoIndex.reading?.let { "\n\nWird gelesen: $it" } ?: ""))
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "p") {
            DiscoverHead("Personen")
            LazyRow(contentPadding = PaddingValues(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (faces) items(d.people.take(30), key = { "g" + it.id }) { p ->
                    DiscoverCircle(p.photos.first(), p.name.ifBlank { "+ Name" }, p.photos.size) { open = DiscoverOpen(p.name, p.photos, p.id) }
                }
                if (d.peopleAll.isNotEmpty()) item(key = "all") {
                    DiscoverCircle(d.peopleAll.first(), if (faces) "Alle" else "Personen", d.peopleAll.size) { open = DiscoverOpen("Personen", d.peopleAll) }
                }
            }
            if (!faces) Text("Gleiche Personen zusammenfassen und benennen: Galerie-Einstellungen › „Gleiche Person“.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp))
        }
        if (d.animals.isNotEmpty()) item(key = "a") {
            DiscoverHead("Tiere")
            LazyRow(contentPadding = PaddingValues(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(d.animals, key = { it.first }) { (n, l) -> DiscoverCircle(l.first(), n, l.size) { open = DiscoverOpen(n, l) } }
            }
        }
        if (d.things.isNotEmpty()) item(key = "t") {
            DiscoverHead("Dinge")
            LazyRow(contentPadding = PaddingValues(horizontal = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(d.things, key = { it.first }) { (n, l) -> DiscoverCircle(l.first(), n, l.size) { open = DiscoverOpen(n, l) } }
            }
        }
        PhotoIndex.reading?.let { r -> item(key = "r") {
            Text("Wird noch gelesen: $r", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
        } }
    }
}

@Composable
private fun DiscoverHead(t: String) {
    Text(t, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, fontSize = 14.sp, modifier = Modifier.padding(start = 18.dp, top = 14.dp, bottom = 4.dp))
}

@Composable
private fun DiscoverCircle(m: Media, label: String, count: Int, onClick: () -> Unit) {
    Column(Modifier.width(78.dp).clip(rs(12)).clickable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Thumb(m, 200, Modifier.size(64.dp).clip(androidx.compose.foundation.shape.CircleShape))
        Text(label, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        Text("$count", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The photos of one circle; for a person also „Name“, „Zusammenführen“ and „Fotos herausnehmen“. */
@Composable
private fun DiscoverGrid(o: DiscoverOpen, people: List<com.multiapp.data.Faces.Person>, onClose: () -> Unit, onShow: (List<Media>, Int) -> Unit) {
    val ctx = LocalContext.current
    var naming by remember { mutableStateOf(false) }
    var merging by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        // the shared top bar (re-check 14A)
        val nav = com.multiapp.ui.NavHolder.nav
        if (nav != null) com.multiapp.ui.ModuleTopBar(o.title, nav, onBack = onClose) {
            Text(anz(o.items.size, "Foto"), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 4.dp))
        } else Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
            Text(o.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(anz(o.items.size, "Foto"), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
        }
        if (o.person != null) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(false, { naming = true }, { Text(if (o.title == "Ohne Namen") "+ Name" else "Name ändern", maxLines = 1) })
                FilterChip(false, { merging = true }, { Text("Zusammenführen …", maxLines = 1) }, enabled = people.size > 1)
                FilterChip(removing, { removing = !removing }, { Text("Fotos herausnehmen", maxLines = 1) })
            }
            if (removing) Text("Antippen nimmt ein Foto aus dieser Gruppe, die Person wird darin nicht mehr gesucht.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
        }
        if (o.items.isEmpty()) {
            com.multiapp.ui.EmptyState(Icons.Rounded.PhotoLibrary, MaterialTheme.colorScheme.primary, "Keine Fotos mehr", "In dieser Gruppe ist kein Foto mehr.")
            return@Column
        }
        MediaGrid(o.items, Store.prefs.galCols, headers = true, emptySet(), badge = { null }, onToggle = { _, _ -> }) { i ->
            val m = o.items.getOrNull(i) ?: return@MediaGrid
            if (removing && o.person != null) {
                val pid = o.person
                com.multiapp.data.Faces.remove(ctx, pid, m.id)
                // the app-wide message bar with „Rückgängig“ (re-check 14A)
                com.multiapp.ui.Undo.show("Foto aus „${o.title}“ genommen") { com.multiapp.data.Faces.restore(ctx, pid, m.id) }
            }
            else onShow(o.items, i)
        }
    }
    if (naming && o.person != null) {
        var name by remember { mutableStateOf(if (o.title == "Ohne Namen") "" else o.title) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { naming = false },
            title = { Text("Wer ist das?") },
            text = {
                androidx.compose.material3.OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") })
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { com.multiapp.data.Faces.rename(ctx, o.person, name); naming = false }) { Text("Speichern") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { naming = false }) { Text("Abbrechen") } },
        )
    }
    if (merging && o.person != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { merging = false },
            title = { Text("Mit wem zusammenführen?") },
            text = {
                LazyColumn(Modifier.height(360.dp)) {
                    items(people.filter { it.id != o.person }, key = { it.id }) { p ->
                        Row(Modifier.fillMaxWidth().clip(rs(10)).clickable {
                            // the one with a name keeps it
                            val undo = if (o.title == "Ohne Namen" && p.name.isNotBlank()) com.multiapp.data.Faces.merge(ctx, p.id, o.person)
                                else com.multiapp.data.Faces.merge(ctx, o.person, p.id)
                            merging = false
                            undo?.let { u -> com.multiapp.ui.Undo.show("Zusammengeführt mit „${p.name.ifBlank { "Ohne Namen" }}“") { u() } }
                            if (o.title == "Ohne Namen" && p.name.isNotBlank()) onClose()
                        }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Thumb(p.photos.first(), 160, Modifier.size(44.dp).clip(androidx.compose.foundation.shape.CircleShape))
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(p.name.ifBlank { "Ohne Namen" })
                                Text(anz(p.photos.size, "Foto"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { androidx.compose.material3.TextButton(onClick = { merging = false }) { Text("Abbrechen") } },
        )
    }
}
