package com.multiapp.screens

import androidx.compose.ui.unit.Dp
import com.multiapp.ui.anz

import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.ApkInfo
import com.multiapp.data.ArchiveOps
import com.multiapp.data.FileOps
import com.multiapp.data.Installers
import com.multiapp.data.Kind
import com.multiapp.data.TrashItem
import com.multiapp.ui.IconTile
import com.multiapp.ui.fmtSize
import com.multiapp.ui.rs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/*
 * The own views of the Dateien categories (Installierbar, Archive, Screenshots, Neu, Groß, Downloads) and of the
 * Papierkorb. Each can be swapped for the plain file list (⋮ › „Als Dateiliste“, the „Übersicht“ chip leads back).
 */

// the app's error colour (picked look 9B): readable in Hell and Dunkel
private val RED: Color @Composable get() = com.multiapp.ui.Status.FEHLER.fg()

private fun dayOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

/** "Heute", "Gestern", "Mittwoch, 17. Dez." */
fun dayName(ms: Long): String {
    val d = dayOf(ms)
    val t = LocalDate.now()
    return when (d) {
        t -> "Heute"
        t.minusDays(1) -> "Gestern"
        else -> d.format(DateTimeFormatter.ofPattern(if (d.year == t.year) "EEEE, d. MMM" else "d. MMM yyyy", Locale.GERMAN))
    }
}

/** Heute, Gestern, then [rest] (e.g. "Diese Woche" or "Älter"). */
fun dayBucket(ms: Long, rest: String): String {
    val days = ChronoUnit.DAYS.between(dayOf(ms), LocalDate.now())
    return when { days <= 0 -> "Heute"; days == 1L -> "Gestern"; else -> rest }
}

@Composable
private fun GroupHead(title: String, count: Int? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (count != null) Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Pill(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, bg: Color = MaterialTheme.colorScheme.surfaceContainerHigh) {
    Text(text, Modifier.background(bg, rs(8)).padding(horizontal = 6.dp, vertical = 1.dp), color = color, fontSize = 11.sp, maxLines = 1) // fits: one or two words as wide as they are
}

/** One file row: preview, name, a line below, something at the end; long press selects. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    f: File, selected: Set<File>, onClick: (File) -> Unit, onLong: (File) -> Unit,
    sub: @Composable () -> Unit, lead: (@Composable (Dp) -> Unit)? = null, end: (@Composable () -> Unit)? = null, short: String? = null,
) {
    val sel = f in selected
    val row = rowLook(com.multiapp.data.RowArea.FILES)
    // Kompakt: one line with [short] at the end; rows whose second line says more than that keep it
    val oneLine = row.compact && short != null
    val pic = row.icon(42)
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = { onClick(f) }, onLongClick = { onLong(f) })
            .then(if (sel) Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = .6f)) else Modifier)
            .padding(start = 16.dp, end = 12.dp, top = row.pad(7), bottom = row.pad(7)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (lead != null) lead(pic) else Box(Modifier.size(pic).background(MaterialTheme.colorScheme.surfaceContainerLowest, rs(10)), contentAlignment = Alignment.Center) {
            val media = FileOps.kind(f).let { it == Kind.IMAGE || it == Kind.VIDEO }
            if (media) Thumb(f, pic, fill = true) else Thumb(f, pic)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Text(f.name, maxLines = if (row.big) 2 else 1, overflow = TextOverflow.Ellipsis, style = row.title)
            if (!oneLine) sub()
        }
        if (oneLine) RowEnd(short.orEmpty())
        end?.invoke()
        if (selected.isNotEmpty()) com.multiapp.ui.SelCircle(sel, Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun SubText(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** Second line of a file: [t], followed by the chat app it comes from in green („12 MB · WhatsApp · Gesendet“). */
@Composable
fun OriginText(t: String, origin: String?) {
    val green = com.multiapp.ui.Status.GUT.fg()
    Text(androidx.compose.ui.text.buildAnnotatedString {
        append(t)
        if (origin != null) { if (t.isNotEmpty()) append(" · "); pushStyle(androidx.compose.ui.text.SpanStyle(color = green)); append(origin); pop() }
    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** A card to tick a group of files at once (they can then go to the Papierkorb from the selection bar). */
@Composable
fun CleanCard(title: String, sub: String, button: String, onClick: () -> Unit) {
    Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(Modifier.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CleaningServices, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, fontWeight = FontWeight.Medium)
                SubText(sub)
            }
            OutlinedButton(onClick = onClick) { Text(button) }
        }
    }
}

/** On top of the Download folder: a file whose name without the number is free again (picked 2A). */
@Composable
fun FreeNameCard(name: String, free: String, onNo: () -> Unit, onRename: () -> Unit) {
    Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text("Name wieder frei", fontWeight = FontWeight.Medium)
            Text("„$name“ kann wieder „$free“ heißen.", Modifier.padding(top = 2.dp, end = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            com.multiapp.ui.DialogButtons(com.multiapp.ui.Act("Umbenennen") { onRename() }, com.multiapp.ui.Act("Nein") { onNo() })
        }
    }
}

// ------------------------------------------------------------------------------------------------ Installierbar

/** Real app icon and name, a status pill and the fitting button: Aktualisieren, Öffnen, Installieren. */
@Composable
fun InstallerCards(files: List<File>, infos: Map<String, ApkInfo?>, selected: Set<File>, onClick: (File) -> Unit, onLong: (File) -> Unit,
                   head: @Composable () -> Unit = {}, onInstall: (File) -> Unit, onLaunch: (String) -> Unit) {
    val ctx = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "head") { head() }
        items(files, key = { it.absolutePath }) { f ->
            val info = infos[f.absolutePath]
            FileRow(f, selected, onClick, onLong,
                lead = { size ->
                    val icon by produceState(null as android.graphics.Bitmap?, f) { value = withContext(Dispatchers.IO) { Installers.icon(ctx, f) } }
                    val b = icon
                    if (b != null) Image(b.asImageBitmap(), null, Modifier.size(size))
                    else IconTile(Icons.Rounded.Android, Color(0xFF3F8F3A), size)
                },
                sub = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (info != null) when (info.status) {
                            ApkInfo.Status.NEWER -> Pill("Update", com.multiapp.ui.Status.GUT.fg(), com.multiapp.ui.Status.GUT.bg())
                            ApkInfo.Status.SAME -> Pill("Installiert")
                            ApkInfo.Status.OLDER -> Pill("Älter")
                            ApkInfo.Status.NOT_INSTALLED -> Pill("Nicht installiert", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary.copy(alpha = .14f))
                        }
                        SubText(listOfNotNull(info?.version, fmtSize(f.length())).joinToString(" · "))
                    }
                },
                end = {
                    when (info?.status) {
                        ApkInfo.Status.NEWER -> FilledTonalButton(onClick = { onInstall(f) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Aktualisieren", maxLines = 1) }
                        ApkInfo.Status.SAME, ApkInfo.Status.OLDER -> OutlinedButton(onClick = { onLaunch(info.pkg) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Öffnen") }
                        else -> FilledTonalButton(onClick = { onInstall(f) }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Installieren", maxLines = 1) }
                    }
                })
        }
    }
}

// ------------------------------------------------------------------------------------------------ Archive

fun archiveType(f: File): String {
    val n = f.name.lowercase()
    return when {
        Regex("\\.tar\\.(gz|bz2|xz)$").containsMatchIn(n) -> "TAR." + n.substringAfterLast('.').uppercase()
        f.extension.equals("7z", true) -> "7z"
        else -> f.extension.uppercase()
    }
}

fun archiveColor(t: String): Color = when {
    t == "ZIP" -> Color(0xFF3D8BD9)
    t == "RAR" -> Color(0xFF8D4FBF)
    t == "7z" -> Color(0xFF2E7D5B)
    t.startsWith("TAR") || t in setOf("GZ", "TGZ", "BZ2", "XZ") -> Color(0xFFEF6C00)
    t == "ISO" -> Color(0xFF607D8B)
    else -> Color(0xFFA1887F)
}

/** What the ⋮ of an archive row offers. */
enum class ArchiveAct(val label: String) { VIEW("Inhalt ansehen"), EXTRACT_TO("Entpacken nach …"), TEST("Testen"), SHARE("Teilen"), SAFE("In den Tresor") }

/** Small coloured type badge (ZIP, RAR, 7z …). */
@Composable
fun ArchiveBadge(f: File, size: androidx.compose.ui.unit.Dp = 42.dp) {
    val t = archiveType(f)
    Box(Modifier.size(size).background(archiveColor(t), rs(10)), contentAlignment = Alignment.Center) {
        Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (if (t.length > 4) 8 else 11).sp * (size.value / 42f), maxLines = 1)
    }
}

/** The mark a test left on an archive: geprüft, beschädigt or braucht Passwort. */
@Composable
fun TestMark(result: String?) {
    val (icon, text, color) = when (result) {
        "ok" -> Triple(Icons.Rounded.Verified, "geprüft", Color(0xFF3FAE6A))
        "bad" -> Triple(Icons.Rounded.Error, "beschädigt", MaterialTheme.colorScheme.error)
        "pw" -> Triple(Icons.Rounded.Lock, "Passwort", Color(0xFFD9A21B))
        else -> return
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 6.dp)) {
        Icon(icon, null, Modifier.size(13.dp), tint = color)
        Text(text, Modifier.padding(start = 2.dp), style = MaterialTheme.typography.bodySmall, color = color, maxLines = 1)
    }
}

/** Type badge, how many files and folders, a lock for a password, the test mark, a small unpack button and ⋮. */
@Composable
fun ArchiveRows(files: List<File>, sums: Map<String, ArchiveOps.Summary?>, selected: Set<File>, onClick: (File) -> Unit, onLong: (File) -> Unit,
                head: @Composable () -> Unit = {}, onAct: (File, ArchiveAct) -> Unit, onExtract: (File) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "head") { head() }
        items(files, key = { it.absolutePath }) { f ->
            val s = sums[f.absolutePath]
            val test = com.multiapp.data.Store.archiveTest(f)
            FileRow(f, selected, onClick, onLong,
                lead = { ArchiveBadge(f, it) },
                sub = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // with a test mark the counts make room for it
                        val parts = listOfNotNull(fmtSize(f.length()),
                            s?.takeIf { it.files >= 0 && test == null }?.let { "${it.files} ${if (it.files == 1) "Datei" else "Dateien"}" },
                            s?.takeIf { it.dirs > 0 && test == null }?.let { "${it.dirs} Ordner" })
                        SubText(parts.joinToString(" · "))
                        if (s?.locked == true && test != "pw") Icon(Icons.Rounded.Lock, "Mit Passwort", Modifier.padding(start = 4.dp).size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        TestMark(test)
                    }
                },
                // no buttons on the row: long-press selects, the bars below and on top do the rest
                end = null)
        }
    }
}

// ------------------------------------------------------------------------------------------------ Screenshots

/** Phone-shaped previews (or only their upper part, „Ansicht …“), by day; with [icon] the app's icon in the corner, with [note] a line under each (where a search word was found). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShotGrid(files: List<File>, icon: ((File) -> com.multiapp.data.ShotIndex.App?)?, app: (File) -> com.multiapp.data.ShotIndex.App?, note: ((File) -> String?)?, selected: Set<File>,
             onClick: (File) -> Unit, onLong: (File) -> Unit, top: (@Composable () -> Unit)? = null) {
    // split like the photos in the Galerie (picked flow 4B)
    val split = photoSplit()
    val flow = split == com.multiapp.data.PhotoSplit.NONE
    val groups = remember(files, split) {
        when (split) {
            com.multiapp.data.PhotoSplit.NONE -> mapOf("" to files)
            com.multiapp.data.PhotoSplit.DAYS -> files.groupBy { dayName(it.lastModified()) }
            else -> LocalDate.now().let { t -> files.groupBy { split.title(split.start(dayOf(it.lastModified())), t) } }
        }
    }
    val days = remember(files, flow) { if (flow) files.map { it.lastModified() }.takeIf { com.multiapp.data.PhotoSplit.inOrder(it) }?.map { dayOf(it) }.orEmpty() else emptyList() }
    val starts = remember(days) { com.multiapp.data.PhotoSplit.monthStarts(days) }
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val keys = remember(groups, flow, top != null) { buildList { if (top != null) add(""); groups.values.forEach { l -> if (!flow) add("h"); l.forEach { add(it.absolutePath) } } } }
    KeepPlace(grid, split) { k -> keys.indexOf(k) }
    val area = com.multiapp.data.GridArea.SHOTS
    val cols = gridCols(area)
    val v = com.multiapp.data.Store.prefs.views
    // big ones are read from the file sharper
    val px = when { cols <= 2 -> 768; cols == 3 || v.shotTop -> 512; else -> 256 }
    PinchGrid(area) {
    LazyVerticalGrid(GridCells.Fixed(cols), Modifier.fillMaxSize(), state = grid, contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (top != null) item(span = { GridItemSpan(maxLineSpan) }) { top() }
        groups.forEach { (day, l) ->
            if (!flow) item(key = "h$day", span = { GridItemSpan(maxLineSpan) }) { GroupHead(day, l.size) }
            items(l.size, key = { l[it].absolutePath }) { i ->
                val f = l[i]
                val sel = f in selected
                Column {
                    Box(Modifier.fillMaxWidth().aspectRatio(if (v.shotTop) 1f else 9f / 19f).background(MaterialTheme.colorScheme.surfaceContainerLowest, rs(12))
                        .combinedClickable(onClick = { onClick(f) }, onLongClick = { onLong(f) })) {
                        com.multiapp.ui.SelShrink(sel, Modifier.fillMaxSize()) { Thumb(f, 48.dp, fill = true, px = px, top = v.shotTop) }
                        if (selected.isNotEmpty()) com.multiapp.ui.SelCircle(sel, Modifier.align(Alignment.TopEnd).padding(5.dp), 22.dp, onDark = true)
                        if (v.datePhoto && selected.isEmpty() && i in starts) Text(com.multiapp.data.PhotoSplit.shortMonth(days[i]),
                            Modifier.align(Alignment.TopStart).padding(5.dp).background(Color.Black.copy(alpha = .6f), rs(6)).padding(horizontal = 5.dp, vertical = 1.dp),
                            color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1) // fits: a short month and year
                        icon?.invoke(f)?.let { a -> Box(Modifier.align(Alignment.BottomEnd).padding(5.dp)) { ShotAppIcon(a, 22.dp) } }
                    }
                    if (v.shotNames) {
                        Text(app(f)?.label ?: "Screenshot", Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.labelMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(shotTime.format(java.time.Instant.ofEpochMilli(f.lastModified()).atZone(java.time.ZoneId.systemDefault())),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    note?.invoke(f)?.let { t ->
                        Text(t, Modifier.fillMaxWidth().padding(top = 3.dp), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
    if (days.isNotEmpty()) FlowDates(grid) { at -> days.getOrNull(at - if (top != null) 1 else 0) }
    }
}

private val shotTime = DateTimeFormatter.ofPattern("HH:mm")

/** ⋮ › „Ansicht …“ in Screenshots. */
@Composable
fun ShotViewSheet(onDismiss: () -> Unit) = ViewSheet(onDismiss, "„Aufteilen nach“ gilt auch für die Galerie, der Rest nur für Screenshots. Zwei Finger zusammen oder auseinander ändern die Zahl auch direkt.") {
    val v = com.multiapp.data.Store.prefs.views
    GridNumberRow(com.multiapp.data.GridArea.SHOTS)
    Label("Aufteilen nach")
    SplitRow()
    if (photoSplit() == com.multiapp.data.PhotoSplit.NONE) { Label("Datum zeigen"); FlowDateRow() }
    PrefSwitch("Nur der obere Teil", "Zum Quadrat abgeschnitten: etwa doppelt so viele passen auf den Bildschirm", v.shotTop) { on -> setViews { copy(shotTop = on) } }
    PrefSwitch("App und Zeit darunter", "Aus welcher App das Bild ist und wann es gemacht wurde", v.shotNames) { on -> setViews { copy(shotNames = on) } }
}

// ------------------------------------------------------------------------------------------------ Neu and Downloads

/** Files grouped by [group] (in the order they come), with previews, as a list or as a [grid]. [footer] goes at the end (e.g. a clean-up card). */
@Composable
fun DayList(files: List<File>, group: (File) -> String, selected: Set<File>, onClick: (File) -> Unit, onLong: (File) -> Unit,
            sub: (File) -> String, origin: (File) -> String? = { null }, head: @Composable () -> Unit = {}, grid: Boolean = false, footer: (@Composable () -> Unit)? = null) {
    val groups = remember(files) { files.groupBy(group) }
    if (grid) {
        val area = com.multiapp.data.GridArea.FILES
        PinchGrid(area) {
            LazyVerticalGrid(GridCells.Fixed(gridCols(area)), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item(key = "head", span = { GridItemSpan(maxLineSpan) }) { Box { head() } }
                groups.forEach { (g, l) ->
                    item(key = "h$g", span = { GridItemSpan(maxLineSpan) }) { GroupHead(g, l.size) }
                    items(l.size, key = { l[it].absolutePath }) { i -> val f = l[i]; FileTile(f, f in selected, selected.isNotEmpty(), Modifier, { onClick(f) }, { onLong(f) }) }
                }
                if (footer != null) item(key = "clean", span = { GridItemSpan(maxLineSpan) }) { footer() }
            }
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "head") { head() }
        groups.forEach { (g, l) ->
            item(key = "h$g") { GroupHead(g, l.size) }
            items(l, key = { it.absolutePath }) { f -> FileRow(f, selected, onClick, onLong, sub = { OriginText(sub(f), origin(f)) }, short = fmtSize(f.length())) }
        }
        if (footer != null) item(key = "clean") { footer() }
    }
}

// ------------------------------------------------------------------------------------------------ Groß

/** Size bars; total on top. Long-press selects (as in every list), the selection bar puts files into the Papierkorb. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SizeBars(files: List<File>, selected: Set<File>, onClick: (File) -> Unit, onToggle: (File) -> Unit, head: (@Composable () -> Unit)? = null) {
    val max = remember(files) { files.maxOfOrNull { it.length() }?.coerceAtLeast(1) ?: 1L }
    val row = rowLook(com.multiapp.data.RowArea.FILES)
    LazyColumn(contentPadding = PaddingValues(bottom = 96.dp)) {
        item {
          Column {
            head?.invoke()
            Text("${anz(files.size, "Datei")} über 100 MB · zusammen ${fmtSize(files.sumOf { it.length() })}", Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
        items(files, key = { it.absolutePath }) { f ->
            val sel = f in selected
            Row(Modifier.fillMaxWidth().combinedClickable(onClick = { onClick(f) }, onLongClick = { onToggle(f) })
                .then(if (sel) Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = .6f)) else Modifier)
                .padding(start = 16.dp, end = 16.dp, top = row.pad(6), bottom = row.pad(6)), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(row.icon(40)).background(MaterialTheme.colorScheme.surfaceContainerLowest, rs(10)), contentAlignment = Alignment.Center) {
                    val media = FileOps.kind(f).let { it == Kind.IMAGE || it == Kind.VIDEO }
                    if (media) Thumb(f, row.icon(40), fill = true) else Thumb(f, row.icon(40))
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(f.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = row.title)
                        Text(fmtSize(f.length()), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                    com.multiapp.data.ChatFiles.origin(f.absolutePath)?.let { OriginText("", it) }
                    Box(Modifier.padding(top = row.pad(6)).fillMaxWidth().height(5.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, rs(3))) {
                        Box(Modifier.fillMaxWidth((f.length().toFloat() / max).coerceIn(.02f, 1f)).fillMaxHeight().background(Color(0xFFFFB68A), rs(3)))
                    }
                }
                if (selected.isNotEmpty()) com.multiapp.ui.SelCircle(sel, Modifier.padding(start = 10.dp))
            }
        }
    }
}

private val BLOCK_KINDS = listOf(
    Triple("Archive", Kind.ARCHIVE, Color(0xFF2E7D5B)), Triple("Videos", Kind.VIDEO, Color(0xFFE04F5F)),
    Triple("Musik", Kind.AUDIO, Color(0xFF9C5FC9)), Triple("Installer", Kind.APK, Color(0xFF3F8F3A)),
    Triple("Bilder", Kind.IMAGE, Color(0xFFE8823A)), Triple("Dokumente", Kind.DOC, Color(0xFF4B9E4F)), Triple("Sonstiges", Kind.OTHER, Color(0xFF6E7080)),
)

/** Einstellungen › Dateien › „Groß als Blöcke“: the bigger the block, the more space that kind takes. Tap a block for its files. */
@Composable
fun SizeBlocks(files: List<File>, picked: Kind?, onPick: (Kind?) -> Unit) {
    val blocks = remember(files) {
        BLOCK_KINDS.map { (n, k, c) -> val l = files.filter { FileOps.kind(it) == k }; Triple(n to k, c, l) }
            .filter { it.third.isNotEmpty() }.sortedByDescending { b -> b.third.sumOf { it.length() } }
    }
    @Composable
    fun Block(b: Triple<Pair<String, Kind>, Color, List<File>>, m: Modifier) {
        val on = picked == null || picked == b.first.second
        Box(m.padding(2.dp).background(b.second.copy(alpha = if (on) 1f else .35f), rs(10)).clickable { onPick(if (picked == b.first.second) null else b.first.second) }.padding(8.dp)) {
            Column {
                Text(b.first.first, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                Text("${fmtSize(b.third.sumOf { it.length() })} · ${b.third.size}", color = Color.White.copy(alpha = .85f), fontSize = 11.sp, maxLines = 1)
            }
        }
    }
    if (blocks.isEmpty()) return
    val total = blocks.sumOf { b -> b.third.sumOf { it.length() } }.coerceAtLeast(1).toFloat()
    fun w(b: Triple<Pair<String, Kind>, Color, List<File>>) = (b.third.sumOf { it.length() } / total).coerceAtLeast(.08f)
    Row(Modifier.fillMaxWidth().height(260.dp).padding(horizontal = 10.dp, vertical = 4.dp)) {
        val first = blocks.first()
        Block(first, Modifier.weight(w(first)).fillMaxHeight())
        val rest = blocks.drop(1)
        if (rest.isNotEmpty()) Column(Modifier.weight(rest.sumOf { w(it).toDouble() }.toFloat()).fillMaxHeight()) {
            rest.forEach { b -> Block(b, Modifier.weight(w(b)).fillMaxWidth()) }
        }
    }
    Text(if (picked == null) "Antippen zeigt die Dateien dieser Art" else "Noch einmal antippen zeigt wieder alle", Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// ------------------------------------------------------------------------------------------------ Papierkorb

private fun daysLeft(i: TrashItem): Int =
    (FileOps.TRASH_DAYS - ChronoUnit.DAYS.between(dayOf(i.time), LocalDate.now()).toInt()).coerceAtLeast(0)

private fun trashName(i: TrashItem) = i.title
private fun trashFrom(i: TrashItem) = if (i.orig.isNotEmpty()) "aus " + (File(i.orig).parentFile?.name ?: "") else "Herkunft unbekannt"

private fun trashGroup(i: TrashItem): String {
    val age = ChronoUnit.DAYS.between(dayOf(i.time), LocalDate.now())
    return when {
        daysLeft(i) <= 5 -> "Bald weg"
        age <= 0 -> "Heute gelöscht"
        age == 1L -> "Gestern gelöscht"
        else -> "Vor $age Tagen"
    }
}

@Composable
private fun LeftPill(i: TrashItem) {
    val d = daysLeft(i)
    if (d <= 5) Pill(if (d == 1) "noch 1 Tag" else "noch ${anz(d, "Tag")}", RED, RED.copy(alpha = .16f)) else Pill("noch ${anz(d, "Tag")}")
}

@Composable
private fun TrashPreview(i: TrashItem, size: androidx.compose.ui.unit.Dp, fill: Boolean) {
    val f = File(i.dir, i.name)
    val k = FileOps.kind(File(trashName(i)))
    if (fill && (k == Kind.IMAGE || k == Kind.VIDEO)) Thumb(f, size, fill = true)
    else if (k == Kind.IMAGE || k == Kind.VIDEO) Thumb(f, size)
    else { val (ic, c) = kindIcon(k); IconTile(ic, c, size) }
}

/** Einstellungen › Dateien › „Papierkorb als Raster“: previews with the days left on each; tap for Wiederherstellen or Löschen. */
@Composable
private fun TrashGridBody(items: List<TrashItem>, busy: Boolean, onRestore: (TrashItem) -> Unit, onDelete: (TrashItem) -> Unit) {
    val sorted = remember(items) { items.sortedByDescending { it.time } }
    LazyVerticalGrid(GridCells.Adaptive(gridCell(108)), Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(sorted.size, key = { sorted[it].key }) { n ->
            val i = sorted[n]
            var menu by remember { mutableStateOf(false) }
            Column(Modifier.clickable(enabled = !busy) { menu = true }) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceContainerLowest, rs(12)), contentAlignment = Alignment.Center) {
                    TrashPreview(i, 48.dp, true)
                    val d = daysLeft(i)
                    Text("$d T.", Modifier.align(Alignment.BottomEnd).padding(4.dp).background(if (d <= 5) RED else Color.Black.copy(alpha = .55f), rs(6)).padding(horizontal = 4.dp),
                        color = if (d <= 5) MaterialTheme.colorScheme.onError else Color.White, fontSize = 11.sp)
                }
                Text(trashName(i), Modifier.padding(top = 3.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Restore, null) }, text = { Text("Wiederherstellen") }, onClick = { menu = false; onRestore(i) })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.DeleteForever, null) }, text = { Text("Endgültig löschen") }, onClick = { menu = false; onDelete(i) })
                }
            }
        }
    }
}
