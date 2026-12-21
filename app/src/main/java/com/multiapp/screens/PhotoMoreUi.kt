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
            TopAppBar(colors = com.multiapp.ui.barColors(),
                title = { com.multiapp.ui.TitleText(if (tab == 0) "Ähnliche Fotos" else "Unscharfe Fotos") },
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
        PrefSwitch("Dinge in Fotos", "Hund, Auto, Essen … erkennt das Handy selbst. Keine Gesichter.", s.things, true) { set(s.copy(things = it)) }
        PhotoIndex.reading?.let { Text("Wird gelesen: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        androidx.compose.material3.TextButton(onClick = { PhotoIndex.forget(ctx); com.multiapp.ui.toast(ctx, "Wird beim nächsten Laden neu gelesen") }) {
            Text("Gelesenes vergessen")
        }
    }
}
