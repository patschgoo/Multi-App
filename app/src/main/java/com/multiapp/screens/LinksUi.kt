package com.multiapp.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.CalendarRepo
import com.multiapp.data.Ev
import com.multiapp.data.FileOps
import com.multiapp.data.Links
import com.multiapp.data.Store
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.SearchBox
import com.multiapp.ui.Undo
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/** Symbol and colour of a link's side (Zusammenspiel 14A). */
internal fun linkIcon(k: Links.Kind): ImageVector = when (k) {
    Links.Kind.NOTE -> Icons.Rounded.StickyNote2
    Links.Kind.TASK -> Icons.Rounded.TaskAlt
    Links.Kind.LIST -> Icons.AutoMirrored.Rounded.List
    Links.Kind.EVENT -> Icons.Rounded.Event
    Links.Kind.FILE -> Icons.Rounded.AttachFile
    Links.Kind.FOLDER -> Icons.Rounded.Folder
}

internal fun linkColor(k: Links.Kind): Color = when (k) {
    Links.Kind.NOTE -> Mod.NOTIZEN.color
    Links.Kind.TASK, Links.Kind.LIST -> Mod.AUFGABEN.color
    Links.Kind.EVENT -> Mod.KALENDER.color
    Links.Kind.FILE, Links.Kind.FOLDER -> Mod.DATEIEN.color
}

/** The name shown on a chip; for an event with its day. */
internal fun linkText(e: Links.End): String {
    val base = Links.labelOf(e) ?: e.label
    return when {
        e.kind == Links.Kind.LIST -> "Liste: " + TaskListMeta.label(base)
        e.kind == Links.Kind.EVENT && e.at != 0L ->
            base + " · " + java.time.Instant.ofEpochMilli(e.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                .format(java.time.format.DateTimeFormatter.ofPattern("d. MMM", java.util.Locale.GERMAN))
        e.kind == Links.Kind.FOLDER && e.ref.startsWith("/") -> folderShort(e.ref)
        else -> base
    }
}

/** "Pictures/Kroatien" instead of the whole path. */
private fun folderShort(path: String): String {
    val root = Environment.getExternalStorageDirectory().absolutePath
    return path.removePrefix("$root/").ifBlank { File(path).name }
}

/** Opens the other side of a link: in the app where it lives (back returns here). */
internal fun openLinked(ctx: Context, nav: Nav, e: Links.End, go: (Mod, String) -> Unit = { m, a -> nav.jump(m, a) }) {
    when (e.kind) {
        Links.Kind.NOTE -> go(Mod.NOTIZEN, "open:${e.ref}")
        Links.Kind.TASK -> go(Mod.AUFGABEN, "open:${e.ref}")
        Links.Kind.LIST -> go(Mod.AUFGABEN, "list:${e.ref}")
        Links.Kind.EVENT -> go(Mod.KALENDER, "event:${e.ref}:${e.at}")
        Links.Kind.FOLDER -> if (Links.missing(e)) toast(ctx, "Der Ordner ist nicht mehr da") else go(Mod.DATEIEN, "dir:${e.ref}")
        Links.Kind.FILE -> when {
            e.ref.startsWith("content://") -> runCatching {
                val u = Uri.parse(e.ref)
                ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, ctx.contentResolver.getType(u))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { toast(ctx, "Die Datei ist nicht mehr da") }
            Links.missing(e) -> toast(ctx, "Die Datei ist nicht mehr da")
            com.multiapp.screens.viewers.Viewers.kind(File(e.ref)) != null -> go(Mod.DATEIEN, "open:${e.ref}")
            !FileOps.open(ctx, File(e.ref)) -> go(Mod.DATEIEN, "dir:${File(e.ref).parent}")
        }
    }
}

/**
 * „Verknüpft mit“: the chips of everything linked with [self], each opens its side; ✕ removes the link (with „Rückgängig“).
 * [add]: a dashed „Verknüpfen …“ chip at the end. Shows nothing when there are no links and [add] is false.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkedWith(self: Links.End, nav: Nav, modifier: Modifier = Modifier, add: Boolean = true, title: Boolean = true, onOpen: () -> Unit = {}) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Links.load(ctx) } }
    var picking by remember { mutableStateOf(false) }
    // notes and tasks in the Papierkorb (or gone for good) are left out; they come back with them
    val linked = Links.of(self.key).filter { Links.labelOf(it) != null }
    if (linked.isEmpty() && !add) return
    Column(modifier) {
        if (title) Text("Verknüpft mit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            linked.forEach { e ->
                val gone = Links.missing(e)
                InputChip(selected = false, onClick = { onOpen(); openLinked(ctx, nav, e) },
                    label = { Text(linkText(e) + if (gone) " (nicht mehr da)" else "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(linkIcon(e.kind), null, Modifier.size(InputChipDefaults.IconSize), tint = linkColor(e.kind)) },
                    trailingIcon = {
                        Icon(Icons.Rounded.Close, "Verknüpfung lösen", Modifier.size(18.dp).clickable {
                            Links.remove(ctx, self.key, e.key)?.let { l -> Undo.show("Verknüpfung gelöst") { Links.restore(ctx, l) } }
                        })
                    },
                    modifier = Modifier.heightIn(min = 32.dp))
            }
            if (add) AssistChip(onClick = { picking = true }, label = { Text("Verknüpfen …") },
                leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(AssistChipDefaults.IconSize)) })
        }
    }
    if (picking) LinkPicker(self, onDismiss = { picking = false })
}

/** A sheet with only the links of [self] (task lists, files and folders, which have no detail page of their own). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinksSheet(self: Links.End, nav: Nav, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, shape = rs(28)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
            Row { Icon(linkIcon(self.kind), null, tint = linkColor(self.kind)); Text(linkText(self), Modifier.padding(start = 12.dp),
                style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            Text("Verknüpft wird nur ein Hinweis auf das andere, nichts wird kopiert. Beide Seiten zeigen die Verknüpfung.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
            LinkedWith(self, nav, onOpen = onDismiss)
        }
    }
}

private class Pick(val end: Links.End, val sub: String)

/** „Verknüpfen …“: pick a note, task, list, event or file to link with [self]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkPicker(self: Links.End, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val kinds = listOf(Links.Kind.NOTE, Links.Kind.TASK, Links.Kind.LIST, Links.Kind.EVENT, Links.Kind.FILE)
        .filter { !(self.kind == Links.Kind.FILE || self.kind == Links.Kind.FOLDER) || it != Links.Kind.FILE }
    var kind by remember { mutableStateOf(kinds.first { it != self.kind }) }
    var q by remember { mutableStateOf("") }
    fun link(e: Links.End) {
        if (Links.add(ctx, self, e)) toast(ctx, "Verknüpft mit „${linkText(e)}“") else toast(ctx, "Ist schon verknüpft")
        onDismiss()
    }
    // Android's own chooser: it opens above every sheet (the event and list sheets would cover Multi-App's chooser)
    val pickFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { u ->
        u ?: return@rememberLauncherForActivityResult
        val path = localPath(ctx, u)
        if (path != null && File(path).exists()) link(Links.End.file(File(path)))
        else {
            // kept as its address, with lasting read access
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            link(Links.End(Links.Kind.FILE, u.toString(), com.multiapp.data.Attachments.displayName(ctx, u)))
        }
    }
    val events by produceState<List<Ev>>(emptyList(), kind) {
        if (kind != Links.Kind.EVENT) return@produceState
        value = withContext(Dispatchers.IO) {
            val today = LocalDate.now()
            val all = runCatching { CalendarRepo.events(ctx, today.minusDays(180), today.plusDays(400)) }.getOrDefault(emptyList()).filter { it.id >= 0 }
            // each event once: its next date, else its last one
            all.groupBy { it.id }.map { (_, l) -> l.firstOrNull { !it.endDate.isBefore(today) } ?: l.last() }
                .sortedWith(compareBy<Ev>({ it.endDate.isBefore(today) }, { if (it.endDate.isBefore(today)) -it.begin else it.begin }))
        }
    }
    val l = q.trim().lowercase()
    val picks: List<Pick> = when (kind) {
        // „Nur Notizen“ or the whole app locked: no titles here either
        Links.Kind.NOTE -> if (com.multiapp.data.AppLock.blocks(notes = true)) emptyList() else Store.notes.filter { !it.locked || l.isEmpty() }.filter { l.isEmpty() || it.displayTitle.lowercase().contains(l) || (!it.locked && it.body.lowercase().contains(l)) }
            .sortedByDescending { it.modified }.take(60).map { Pick(Links.End.note(it), it.folder ?: "") }
        Links.Kind.TASK -> Store.tasks.filter { l.isEmpty() || it.title.lowercase().contains(l) }.sortedBy { it.done }.take(60)
            .map { Pick(Links.End.task(it), (if (it.done) "Erledigt · " else "") + TaskListMeta.label(it.list)) }
        Links.Kind.LIST -> TaskListMeta.all().filter { l.isEmpty() || it.lowercase().contains(l) }
            .map { n -> Pick(Links.End.list(n), com.multiapp.ui.anz(Store.tasks.count { it.list == n && !it.done }, "Aufgabe") + " offen") }
        Links.Kind.EVENT -> events.filter { l.isEmpty() || it.title.lowercase().contains(l) || it.location.lowercase().contains(l) }.take(80)
            .map { Pick(Links.End.event(it), eventTimeText(it)) }
        else -> emptyList()
    }.filter { it.end.key != self.key }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = rs(28)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Text("Verknüpfen mit …", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.filter { it != self.kind || it == Links.Kind.NOTE || it == Links.Kind.TASK }.forEach { k ->
                    FilterChip(kind == k, { if (k == Links.Kind.FILE) { runCatching { pickFile.launch(arrayOf("*/*")) } } else { kind = k } }, label = { Text(if (k == Links.Kind.FILE) "Datei …" else k.label) },
                        leadingIcon = { Icon(linkIcon(k), null, Modifier.size(18.dp)) })
                }
            }
            SearchBox(q, { q = it }, "Suchen", Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
            if (picks.isEmpty()) Text(if (kind == Links.Kind.NOTE && com.multiapp.data.AppLock.blocks(notes = true)) "Notizen sind gesperrt. Öffne sie einmal, dann stehen sie hier." else if (kind == Links.Kind.EVENT && !CalendarRepo.canRead(ctx) && Store.localEvents.isEmpty()) "Keine Termine gefunden" else "Nichts gefunden",
                Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.heightIn(max = 520.dp)) {
                items(picks, key = { it.end.key }) { p ->
                    ListItem(
                        headlineContent = { Text(linkText(p.end), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = if (p.sub.isNotBlank()) ({ Text(p.sub, maxLines = 1, overflow = TextOverflow.Ellipsis) }) else null,
                        leadingContent = { Icon(linkIcon(p.end.kind), null, tint = linkColor(p.end.kind)) },
                        trailingContent = if (Links.all.any { it.other(self.key)?.key == p.end.key }) ({ Icon(Icons.Rounded.Link, "Schon verknüpft") }) else null,
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable { link(p.end) },
                    )
                }
            }
        }
    }
}

/**
 * The path of a picked file when it is on the phone's own storage (Android's chooser „primary:Download/x.pdf“, or
 * Multi-App's file provider); null for other addresses (cloud apps, other storages), which are kept as they are.
 */
private fun localPath(ctx: Context, u: Uri): String? = runCatching {
    when {
        u.scheme == "file" -> u.path
        u.scheme == "content" && u.authority == ctx.packageName + ".files" && u.pathSegments.firstOrNull() == "external" ->
            File(Environment.getExternalStorageDirectory(), u.pathSegments.drop(1).joinToString("/")).absolutePath
        u.scheme == "content" && u.authority == "com.android.externalstorage.documents" -> {
            val id = android.provider.DocumentsContract.getDocumentId(u)
            if (id.startsWith("primary:")) File(Environment.getExternalStorageDirectory(), id.removePrefix("primary:")).absolutePath else null
        }
        else -> null
    }
}.getOrNull()

/** The area a link's side lives in (for the search). */
internal fun linkMod(k: Links.Kind): Mod = when (k) {
    Links.Kind.NOTE -> Mod.NOTIZEN
    Links.Kind.TASK, Links.Kind.LIST -> Mod.AUFGABEN
    Links.Kind.EVENT -> Mod.KALENDER
    Links.Kind.FILE, Links.Kind.FOLDER -> Mod.DATEIEN
}
