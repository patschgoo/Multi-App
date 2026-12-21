package com.multiapp.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.Lyrics
import com.multiapp.data.Music
import com.multiapp.data.Store
import com.multiapp.data.TagEdit
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lyrics in place of the cover (picked features 22A): timed lines light up and scroll along, a tap on a line jumps there.
 * Without lyrics it says where they can come from, with the lrclib.net switch (22C, off until switched on).
 */
@Composable
fun LyricsView(f: File, posMs: Long, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val web = Store.prefs.lyricsWeb
    var loading by remember(f) { mutableStateOf(true) }
    val lyr by produceState<Lyrics.Lyr?>(null, f, web) {
        loading = true
        value = withContext(Dispatchers.IO) { runCatching { Lyrics.find(ctx, f) }.getOrNull() }
        loading = false
    }
    val cs = MaterialTheme.colorScheme
    Box(modifier, contentAlignment = Alignment.Center) {
        val l = lyr
        when {
            l == null && loading -> CircularProgressIndicator()
            l == null -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.MusicNote, null, Modifier.size(40.dp), tint = cs.onSurfaceVariant)
                Text("Keine Liedtexte gefunden", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                Text("Leg eine .lrc-Datei mit dem gleichen Namen neben das Lied („${f.nameWithoutExtension}.lrc“), oder trag den Text in die Musikdatei ein.",
                    textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                Surface(shape = rs(18), color = cs.surfaceContainer.copy(alpha = .8f), modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                    LyricsWebRow(Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                }
            }
            else -> {
                val now = Lyrics.lineAt(l, posMs)
                val state = rememberLazyListState()
                LaunchedEffect(now) { if (now >= 0) runCatching { state.animateScrollToItem((now - 2).coerceAtLeast(0)) } }
                Column(Modifier.fillMaxSize()) {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, contentPadding = PaddingValues(vertical = 24.dp)) {
                        itemsIndexed(l.lines) { i, line ->
                            val on = i == now
                            Text(line.text.ifBlank { "♪" }, Modifier.fillMaxWidth()
                                .then(if (l.synced) Modifier.clickable { Music.seek(line.ms.toInt()) } else Modifier)
                                .padding(horizontal = 8.dp, vertical = if (l.synced) 6.dp else 2.dp),
                                fontSize = if (on) 23.sp else if (l.synced) 20.sp else 17.sp, lineHeight = if (l.synced) 28.sp else 24.sp,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (!l.synced || on) cs.onSurface else cs.onSurfaceVariant.copy(alpha = if (i < now) .55f else .8f))
                        }
                    }
                    Text(l.source + if (l.synced) " · läuft mit" else "", Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}

/** „Liedtexte online suchen (LRCLIB)“: the only online part of Musik, off until switched on. */
@Composable
fun LyricsWebRow(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val p = Store.prefs
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Liedtexte online suchen (LRCLIB)", fontWeight = FontWeight.Medium)
                Text("Nur wenn keine .lrc-Datei da ist. Gesendet werden nur Titel, Interpret, Album und Länge an lrclib.net.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Switch(p.lyricsWeb, { on -> setPrefs(Store.prefs.copy(lyricsWeb = on)); if (!on) Lyrics.clearOnline(ctx) })
        }
        if (p.lyricsWeb) Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Nur im WLAN", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(p.lyricsWifi, { setPrefs(Store.prefs.copy(lyricsWifi = it)) })
        }
    }
}

/**
 * „Infos bearbeiten“ (picked features 22B): title, artist, album, number, year and cover, written into the file.
 * With several songs only the fields you change are written; fields that differ show „(verschieden)“.
 */
@Composable
fun TagEditDialog(files: List<File>, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val many = files.size > 1
    val start by produceState<List<TagEdit.Info>?>(null, files) {
        value = withContext(Dispatchers.IO) { files.map { TagEdit.read(it) ?: TagEdit.Info() } }
    }
    var title by remember { mutableStateOf<String?>(null) }
    var artist by remember { mutableStateOf<String?>(null) }
    var album by remember { mutableStateOf<String?>(null) }
    var track by remember { mutableStateOf<String?>(null) }
    var year by remember { mutableStateOf<String?>(null) }
    var cover by remember { mutableStateOf<ByteArray?>(null) }
    var saving by remember { mutableStateOf(false) }
    val pick = rememberMediaPicker(Pickers.Kind.IMAGES, 1) { uris ->
        uris.firstOrNull()?.let { u -> scope.launch { cover = withContext(Dispatchers.IO) { TagEdit.coverFrom(ctx, u) } ?: run { toast(ctx, "Das Bild lässt sich nicht lesen"); null } } }
    }
    val st = start
    fun same(sel: (TagEdit.Info) -> String): String? = st?.map(sel)?.distinct()?.singleOrNull()
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(if (many) "Infos bearbeiten · ${files.size} Lieder" else "Infos bearbeiten") },
        text = {
            if (st == null) Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            else Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val shown = cover?.takeIf { it.isNotEmpty() } ?: st.firstOrNull()?.cover?.takeIf { cover == null && (!many || st.all { i -> i.cover?.size == it.size }) }
                    val bmp = remember(shown) { shown?.let { b -> runCatching { android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }.getOrNull() } }
                    Box(Modifier.size(84.dp).clip(rs(12)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                        if (bmp != null) Image(bmp, "Titelbild", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        else Icon(Icons.Rounded.MusicNote, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column {
                        OutlinedButton(onClick = { pick() }) { Text("Titelbild ändern") }
                        if (cover?.isNotEmpty() == true || st.any { it.cover != null }) TextButton(onClick = { cover = ByteArray(0) }) { Text("Titelbild entfernen") }
                    }
                }
                if (!many) TagField("Titel", title, same { it.title }) { title = it }
                TagField("Interpret", artist, same { it.artist }) { artist = it }
                TagField("Album", album, same { it.album }) { album = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!many) TagField("Nr.", track, same { it.track }, true, Modifier.weight(1f)) { track = it.filter { c -> c.isDigit() || c == '/' } }
                    TagField("Jahr", year, same { it.year }, true, Modifier.weight(1f)) { year = it.filter { c -> c.isDigit() }.take(4) }
                }
                Text(if (many) "Wird in die Dateien geschrieben. Nur geänderte Felder, der Rest bleibt wie er ist." else "Wird in die Datei geschrieben, andere Player sehen es auch.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = st != null && !saving, onClick = {
                val c = TagEdit.Change(title, artist, album, track, year, cover)
                if (c.empty) onDismiss() else {
                saving = true
                // the song that is playing is let go of while its file is written
                val playing = Music.current?.takeIf { it in files }
                scope.launch {
                    val n = withContext(Dispatchers.IO) { TagEdit.write(ctx, files, c) }
                    saving = false
                    toast(ctx, when {
                        n == files.size -> if (many) "Infos von ${files.size} Liedern gespeichert" else "Infos gespeichert"
                        n == 0 -> "Konnte nicht in die Datei schreiben (Format oder fehlende Berechtigung)"
                        else -> "$n von ${files.size} Liedern gespeichert"
                    })
                    if (playing != null && n > 0) com.multiapp.data.AudioLib.tagsChanged()
                    onDismiss()
                }
                }
            }) { Text(if (saving) "Speichert …" else "Speichern") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
private fun TagField(label: String, v: String?, common: String?, number: Boolean = false, mod: Modifier = Modifier.fillMaxWidth(), set: (String) -> Unit) {
    OutlinedTextField(v ?: common.orEmpty(), set, mod, label = { Text(label) }, singleLine = true,
        placeholder = { if (common == null) Text("(verschieden)") },
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default)
}
