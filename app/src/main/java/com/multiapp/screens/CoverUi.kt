package com.multiapp.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multiapp.data.CoverFinder
import com.multiapp.data.Library
import com.multiapp.data.OnlineCovers
import com.multiapp.data.Store
import com.multiapp.data.formats.Comic
import com.multiapp.data.formats.Images
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

private val seriesCovers = android.util.LruCache<String, ImageBitmap>(160)

/**
 * The cover of a series: the person's own, else one found in the files (CoverFinder), else (books) a designed cover
 * with title and author. Comics without any picture get the same designed cover.
 */
@Composable
fun SeriesCover(s: Library.Series, modifier: Modifier) {
    val ctx = LocalContext.current
    val own = Library.user.cover[s.key]
    val first = s.items.firstOrNull()?.file
    val p = Store.prefs
    val key = "${s.key}|$own|${first?.absolutePath}|${s.items.size.coerceAtMost(3)}|${Library.coverVersion}|${CoverFinder.version}|${p.bookPics}|${p.coverWeb}"
    val state by produceState<Pair<Boolean, ImageBitmap?>>(seriesCovers.get(key)?.let { true to it } ?: (false to null), key) {
        if (value.first) return@produceState
        val b = withContext(Dispatchers.IO) {
            runCatching {
                (own?.let { BitmapFactory.decodeFile(it) }
                    ?: if (s.comic) CoverFinder.series(ctx, s) else first?.let { CoverFinder.book(ctx, it, s.title) })?.asImageBitmap()
            }.getOrNull()
        }
        b?.let { seriesCovers.put(key, it) }
        value = true to b
    }
    val (done, bmp) = state
    when {
        bmp != null -> Image(bmp, null, modifier, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
        done -> DesignedCover(s.title, s.author.ifBlank { if (s.comic) "${s.items.size} Kapitel" else first?.extension?.uppercase() ?: "" }, modifier)
        else -> Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest))
    }
}

private val COVER_COLOURS = listOf(
    0xFF0F3B57 to 0xFF4FB2C9, 0xFF1B2340 to 0xFFD8B25A, 0xFFB23A2E to 0xFFF4E04D, 0xFF2F4A2A to 0xFFC4A35A,
    0xFF37474F to 0xFF90A4AE, 0xFF5D4037 to 0xFFD7B899, 0xFF4A2C6E to 0xFFE0A0D0, 0xFF0D5C4B to 0xFF9BE0C0,
    0xFF6B1E3A to 0xFFF0A08A, 0xFF263238 to 0xFFFFB74D,
)

/** A tidy cover drawn from the title: a colour picked from the title, the title in a book typeface, the author below. */
@Composable
fun DesignedCover(title: String, sub: String, modifier: Modifier) {
    val (a, b) = COVER_COLOURS[Math.floorMod(title.lowercase().hashCode(), COVER_COLOURS.size)]
    val bg = Color(a); val accent = Color(b)
    BoxWithConstraints(modifier.background(bg)) {
        Box(Modifier.fillMaxWidth().height(maxHeight * 0.04f).background(accent))
        if (maxWidth < 64.dp) {
            Text(title.trim().take(1).uppercase(), Modifier.align(Alignment.Center), color = Color.White, fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold, fontSize = (maxWidth.value * 0.45f).sp)
        } else {
            val mw = maxWidth; val mh = maxHeight
            val big = mw.value / 7.5f
            Column(Modifier.fillMaxSize().padding(horizontal = mw * 0.09f, vertical = mh * 0.1f)) {
                Text(title, color = Color.White, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = big.sp, lineHeight = (big * 1.15f).sp,
                    maxLines = 5, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.weight(1f))
                if (sub.isNotBlank()) Text(sub, color = accent, fontSize = (big * 0.62f).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = 6.dp).width(mw * 0.22f).height(2.dp).background(accent))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------- changing the cover

/** What the crop frame works on: a picture and, if known, where the suggested part sits (0…1). */
private class CropJob(val bmp: Bitmap, val start: RectF?)

/** Cover: suggestions from all chapters, any page of any chapter, an own picture or an online search; every pick opens the crop frame. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CoverSheet(s: Library.Series, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val comics = s.items.filter { it.meta.comic }
    var chapter by remember { mutableStateOf(comics.firstOrNull()) }
    var pickChapter by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf<CropJob?>(null) }
    var busy by remember { mutableStateOf(false) }
    var online by remember { mutableStateOf(false) }
    var askOnline by remember { mutableStateOf(false) }
    fun openCrop(load: () -> Pair<Bitmap, RectF?>?) {
        busy = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { load() }.getOrNull() }
            busy = false
            if (r == null) toast(ctx, "Bild konnte nicht gelesen werden") else crop = CropJob(r.first, r.second)
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) openCrop {
            val tmp = File(ctx.cacheDir, "cover-pick")
            ctx.contentResolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { i.copyTo(it) } }
            Images.decode(tmp, 2000).also { tmp.delete() }?.let { it to null }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
        Column(Modifier.padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 20.dp)) {
                Text("Titelbild ändern", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            if (comics.isNotEmpty()) {
                Text("Vorschläge aus allen Kapiteln", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 6.dp))
                val sugg by produceState<List<CoverFinder.Suggestion>?>(null, s.key) { value = withContext(Dispatchers.IO) { runCatching { CoverFinder.suggestions(ctx, s) }.getOrDefault(emptyList()) } }
                val list = sugg
                when {
                    list == null -> Text("Die Kapitel werden durchgesehen …", Modifier.padding(horizontal = 20.dp, vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    list.isEmpty() -> Text("Keine Vorschläge gefunden.", Modifier.padding(horizontal = 20.dp, vertical = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(list) { sg ->
                            Thumb(sg.preview.asImageBitmap(), sg.label) { openCrop { CoverFinder.around(ctx, sg)?.let { (b, r) -> b to r } } }
                        }
                    }
                }
            }
            chapter?.let { ch ->
                Row(Modifier.fillMaxWidth().clickable { pickChapter = true }.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Alle Seiten aus ", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(ch.name, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("ändern", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                }
                val comic by produceState<Comic?>(null, ch.file) { value = withContext(Dispatchers.IO) { runCatching { Comic.open(ctx, ch.file) }.getOrNull() } }
                val c = comic
                if (c == null) Text("Seiten werden geladen …", Modifier.padding(horizontal = 20.dp, vertical = 30.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(c.pages.size.coerceAtMost(200)) { i ->
                        val thumb by produceState<ImageBitmap?>(null, c, i) { value = withContext(Dispatchers.IO) { runCatching { Images.decode(c.page(i), 240)?.asImageBitmap() }.getOrNull() } }
                        Thumb(thumb, "Seite ${i + 1}") { openCrop { Images.decode(c.page(i), 2400)?.let { it to null } } }
                    }
                }
            }
            SheetRow(Icons.Rounded.PhotoLibrary, "Eigenes Bild wählen", "aus Galerie oder Dateien") { pick.launch("image/*") }
            SheetRow(Icons.Rounded.TravelExplore, "Online suchen",
                if (s.comic) "AniList und MangaDex · nur der Titel wird gesendet" else "Open Library · nur der Titel wird gesendet") {
                if (Store.prefs.coverWebOk) online = true else askOnline = true
            }
            if (s.key in Library.user.cover) SheetRow(Icons.Rounded.RestartAlt, "Zurück auf automatisch", null) { Library.autoCover(ctx, s); onDismiss() }
        }
    }
    if (pickChapter) AlertDialog(onDismissRequest = { pickChapter = false }, title = { Text("Kapitel wählen") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(comics, key = { it.file.absolutePath }) { it ->
                    Text(it.name, Modifier.fillMaxWidth().clickable { chapter = it; pickChapter = false }.padding(vertical = 10.dp))
                }
            }
        }, confirmButton = { TextButton(onClick = { pickChapter = false }) { Text("Abbrechen") } })
    if (askOnline) AlertDialog(onDismissRequest = { askOnline = false }, title = { Text("Online suchen?") },
        text = {
            Text("Der Titel „${s.title}“ wird an " + (if (s.comic) "AniList und MangaDex" else "Open Library") +
                " gesendet, sonst nichts. Das gewählte Bild wird in der App gespeichert und geht danach auch ohne Internet. Diese Frage kommt nur einmal.")
        },
        confirmButton = { TextButton(onClick = { askOnline = false; setPrefs(Store.prefs.copy(coverWebOk = true)); online = true }) { Text("Suchen") } },
        dismissButton = { TextButton(onClick = { askOnline = false }) { Text("Abbrechen") } })
    if (online) OnlineSheet(s, onDismiss = { online = false }) { bmp -> online = false; crop = CropJob(bmp, null) }
    crop?.let { job ->
        CropDialog(job.bmp, job.start, onCancel = { crop = null }) { out ->
            crop = null
            Library.setCover(ctx, s, out); toast(ctx, "Titelbild geändert"); onDismiss()
        }
    }
}

@Composable
private fun Thumb(bmp: ImageBitmap?, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(78.dp).clip(rs(8)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(rs(8)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            bmp?.let { b -> Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter) }
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SheetRow(icon: androidx.compose.ui.graphics.vector.ImageVector, t: String, sub: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.padding(start = 16.dp)) {
            Text(t)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Online search by hand: the title (changeable), results with their source; tapping one loads it for the crop frame. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OnlineSheet(s: Library.Series, onDismiss: () -> Unit, onPicked: (Bitmap) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf(s.title) }
    var search by remember { mutableStateOf(s.title) }
    var loading by remember { mutableStateOf(false) }
    val hits by produceState<List<OnlineCovers.Hit>?>(null, search) {
        value = null
        value = withContext(Dispatchers.IO) { OnlineCovers.search(search, s.comic) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 1f)) {
        Column(Modifier.padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 20.dp)) {
                Text("Online suchen", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search = q.trim() }))
            val list = hits
            when {
                list == null -> Text("Suche läuft …", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                list.isEmpty() -> Text("Nichts gefunden. Ohne Internet oder mit einem anderen Titel noch einmal versuchen.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(list, key = { it.url }) { h ->
                        val img by produceState<ImageBitmap?>(null, h.url) { value = withContext(Dispatchers.IO) { OnlineCovers.download(h.url, 300)?.asImageBitmap() } }
                        Column(Modifier.width(104.dp).clip(rs(8)).clickable {
                            loading = true
                            scope.launch {
                                val b = withContext(Dispatchers.IO) { OnlineCovers.download(h.url, 1200) }
                                loading = false
                                if (b != null) onPicked(b) else toast(ctx, "Bild konnte nicht geladen werden")
                            }
                        }) {
                            Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(rs(8)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                                img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                            }
                            Text(h.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(h.title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Text("Nur der Suchbegriff wird gesendet, keine Dateien.", Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Cut a 2:3 part out of a picture: drag the frame, spread or pinch two fingers to make it bigger or smaller.
 * [start] (0…1 of the picture) is where the frame begins; without it, the biggest frame at the top.
 */
@Composable
private fun CropDialog(bmp: Bitmap, start: RectF?, onCancel: () -> Unit, onDone: (Bitmap) -> Unit) {
    val bw = bmp.width.toFloat(); val bh = bmp.height.toFloat()
    // frame in picture pixels: left, top, width (height = width × 1.5)
    val maxW = min(bw, bh / 1.5f)
    val init = remember(bmp) {
        if (start != null) {
            val cx = (start.left + start.right) / 2 * bw; val cy = (start.top + start.bottom) / 2 * bh
            val w = min(maxW, max(start.width() * bw, start.height() * bh / 1.5f)).coerceAtLeast(maxW * 0.15f)
            floatArrayOf((cx - w / 2).coerceIn(0f, bw - w), (cy - w * 0.75f).coerceIn(0f, bh - w * 1.5f), w)
        } else floatArrayOf((bw - maxW) / 2, 0f, maxW)
    }
    var fx by remember(bmp) { mutableStateOf(init[0]) }
    var fy by remember(bmp) { mutableStateOf(init[1]) }
    var fw by remember(bmp) { mutableStateOf(init[2]) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    val img = remember(bmp) { bmp.asImageBitmap() }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCancel) { Icon(Icons.Rounded.Close, "Abbrechen", tint = Color.White) }
                Text("Ausschnitt wählen", Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = {
                    val x = fx.toInt().coerceIn(0, bmp.width - 1); val y = fy.toInt().coerceIn(0, bmp.height - 1)
                    val w = fw.toInt().coerceIn(1, bmp.width - x); val h = (fw * 1.5f).toInt().coerceIn(1, bmp.height - y)
                    var out = Bitmap.createBitmap(bmp, x, y, w, h)
                    if (out.width > 900) out = Bitmap.createScaledBitmap(out, 900, out.height * 900 / out.width, true)
                    onDone(out)
                }) { Text("Übernehmen", fontWeight = FontWeight.Medium) }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp).onSizeChanged { box = it }) {
                if (box.width > 0) {
                    val scale = min(box.width / bw, box.height / bh)
                    val ox = (box.width - bw * scale) / 2; val oy = (box.height - bh * scale) / 2
                    Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    Canvas(Modifier.fillMaxSize().pointerInput(bmp) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nw = (fw * zoom).coerceIn(maxW * 0.12f, maxW)
                            val cx = fx + fw / 2 + pan.x / scale; val cy = fy + fw * 0.75f + pan.y / scale
                            fw = nw
                            fx = (cx - nw / 2).coerceIn(0f, bw - nw)
                            fy = (cy - nw * 0.75f).coerceIn(0f, bh - nw * 1.5f)
                        }
                    }) {
                        val l = ox + fx * scale; val t = oy + fy * scale; val w = fw * scale; val h = fw * 1.5f * scale
                        val dim = Color.Black.copy(alpha = .6f)
                        drawRect(dim, Offset(ox, oy), Size(bw * scale, t - oy))
                        drawRect(dim, Offset(ox, t + h), Size(bw * scale, oy + bh * scale - t - h))
                        drawRect(dim, Offset(ox, t), Size(l - ox, h))
                        drawRect(dim, Offset(l + w, t), Size(ox + bw * scale - l - w, h))
                        drawRect(Color.White, Offset(l, t), Size(w, h), style = Stroke(2.dp.toPx()))
                        for (p in listOf(Offset(l, t), Offset(l + w, t), Offset(l, t + h), Offset(l + w, t + h))) drawCircle(Color.White, 6.dp.toPx(), p)
                    }
                }
            }
            Text("Rahmen verschieben · mit zwei Fingern größer oder kleiner · Format 2:3", Modifier.fillMaxWidth().padding(16.dp),
                color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

// ---------------------------------------------------------------------------------------------- settings

/** Einstellungen › Bibliothek: how covers are found. */
@Composable
internal fun LibraryPrefs() {
    val ctx = LocalContext.current
    val p = Store.prefs
    @Composable fun sw(t: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            androidx.compose.material3.Switch(on, onChange)
        }
    }
    Text("Titelbilder kommen aus den Dateien selbst: ein echtes Titelbild, wenn eins dabei ist, sonst das beste Bild des ersten Kapitels. Hinweisseiten der Übersetzer (Werbung, Discord, QR-Codes) werden übersprungen, zerschnittene Webtoon-Seiten wieder zusammengesetzt.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text("Bilder der Kapitel", Modifier.padding(top = 12.dp, bottom = 4.dp), fontWeight = FontWeight.Medium)
    ChoiceRow(listOf("Bestes Bild", "Erste echte Seite"), p.chapterPic) { setPrefs(Store.prefs.copy(chapterPic = it)) }
    sw("Bild aus dem Buch verwenden", "Bücher ohne eigenes Titelbild zeigen das erste Bild darin (z. B. eine Karte). Aus: ein gestaltetes Titelbild mit Titel und Autor.", p.bookPics) {
        setPrefs(Store.prefs.copy(bookPics = it))
    }
    sw("Titelbilder automatisch online suchen", "Aus. Für Serien und Bücher ohne echtes Titelbild in den Dateien, nur im WLAN. AniList, MangaDex (Comics, Manga, Webtoons), Open Library (Bücher). Gesendet wird nur der Titel.", p.coverWeb) {
        setPrefs(Store.prefs.copy(coverWeb = it))
        if (!it) OnlineCovers.clear(ctx)
    }
    Text("Von Hand geht immer: lange auf eine Serie tippen › Titelbild ändern › Online suchen (fragt beim ersten Mal).",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    TextButton(onClick = {
        CoverFinder.clear(ctx); OnlineCovers.clear(ctx); seriesCovers.evictAll(); toast(ctx, "Titelbilder werden neu gesucht")
    }, modifier = Modifier.padding(top = 4.dp)) { Text("Titelbilder neu suchen") }
    // the "Dokumente" part of the library (PDF, Word, Tabellen, Texte)
    val u = Library.user
    Text("Dokumente", Modifier.padding(top = 12.dp, bottom = 4.dp), fontWeight = FontWeight.Medium)
    sw("Dokumente in der Bibliothek", "Ein eigener Bereich „Dokumente“ mit der ersten Seite als Titelbild. Auch im ⋮-Menü der Bibliothek.", u.docs) {
        Library.changeUser(ctx, Library.user.copy(docs = it))
    }
    if (u.docs) {
        ChoiceRow(listOf("Raster", "Liste"), if (u.docsList) 1 else 0) { Library.changeUser(ctx, Library.user.copy(docsList = it == 1)) }
        sw("Auch unter „Alle“ und „Weiterlesen“", "Eine Reihe Dokumente auf der Übersicht, angefangene Dokumente gleich nach Weiterlesen.", u.docsOnAll) {
            Library.changeUser(ctx, Library.user.copy(docsOnAll = it))
        }
    }
}
