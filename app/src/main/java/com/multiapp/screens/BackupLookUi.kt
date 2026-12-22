package com.multiapp.screens

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.multiapp.data.AppLock
import com.multiapp.data.BackupLook
import com.multiapp.data.Reminders
import com.multiapp.data.SafeFile
import com.multiapp.data.Store
import com.multiapp.ui.Mod
import com.multiapp.ui.anz
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** What was read for the page: the backup and its things compared with the phone (null = not readable). */
private class LookData(val backup: JSONObject, val items: List<BackupLook.Item>)

private val PICTURE = Regex("""(?i).+\.(jpe?g|png|webp|heic|gif)""")

/** Reads and compares. Blocking: call off the main thread. */
private fun readLook(ctx: Context, json: String, images: File?): LookData? = runCatching {
    val backup = JSONObject(json)
    val here = File(ctx.filesDir, "images")
    val pics = images?.listFiles()?.filter { it.isFile && PICTURE.matches(it.name) }.orEmpty().sortedBy { it.name }.map {
        BackupLook.Item(BackupLook.Kind.PIC, "images", it.name, it.name.replaceFirst(Regex("^att_[a-z]+\\d+_\\d+_"), ""), fmtLook(it.length()),
            if (File(here, it.name).exists()) BackupLook.State.SAME else BackupLook.State.MISSING)
    }
    val l = BackupLook.items(JSONObject(Store.jsonForBackup()), backup) { ms -> com.multiapp.ui.fmtDate(ms) } + pics.sortedBy { it.state.ordinal }
    LookData(backup, if (AppLock.blocks(notes = true)) l.filter { it.kind != BackupLook.Kind.NOTE && it.kind != BackupLook.Kind.PIC } else l)
}.getOrNull()

private fun fmtLook(n: Long) = com.multiapp.ui.fmtSize(n)

/** Puts the picked things back; everything else stays. Returns how many. */
private suspend fun takeBack(ctx: Context, d: LookData, images: File?, picks: List<BackupLook.Item>): Int {
    val merged = withContext(Dispatchers.IO) {
        val dir = File(ctx.filesDir, "images").apply { mkdirs() }
        val names = BackupLook.files(d.backup, picks, images?.list()?.toList().orEmpty())
        // a picture that no note uses any more would stay out of sight: it goes to the phone's pictures instead
        val out = BackupLook.merge(JSONObject(Store.jsonForBackup()), d.backup, picks)
        val used = out.optJSONArray("notes")?.toString().orEmpty()
        val loose = picks.filter { it.kind == BackupLook.Kind.PIC && it.id !in used && !it.id.startsWith("att_") }.map { it.id }.toSet()
        names.filter { it !in loose }.forEach { n -> val to = File(dir, n); if (!to.exists()) SafeFile.copy(File(images, n), to) }
        loose.groupBy { if (it.endsWith("png", true)) "image/png" else if (it.endsWith("webp", true)) "image/webp" else if (it.endsWith("gif", true)) "image/gif" else "image/jpeg" }
            .forEach { (mime, l) -> com.multiapp.data.scan.ScanExport.toGallery(ctx, l.map { File(images, it) }, mime) }
        out.toString()
    }
    if (picks.any { it.kind != BackupLook.Kind.PIC }) {
        Store.restore(merged, single = true)
        Reminders.rescheduleAll(ctx)
    }
    return picks.size
}

/**
 * „In die Sicherung schauen“ (long run 8A): what a backup or an earlier state holds, compared with the phone, with a tick at
 * each thing; only the ticked ones come back.
 */
@Composable
fun BackupLookPage(title: String, json: String, images: File?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val data by produceState<Result<LookData?>?>(null, json, tick) { value = Result.success(withContext(Dispatchers.IO) { readLook(ctx, json, images) }) }
    var on by remember { mutableStateOf(emptySet<String>()) }
    var kind by remember { mutableStateOf<BackupLook.Kind?>(null) }
    var q by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Dialog(onDismissRequest = { if (!busy) onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = com.multiapp.ui.overPage(MaterialTheme.colorScheme.surface)) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (!busy) onClose() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
                    Text(title, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.titleLarge, maxLines = 2)
                }
                val d = data?.getOrNull()
                when {
                    data == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    d == null -> Text("Dieser Stand lässt sich nicht lesen.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.error)
                    else -> {
                        val kinds = BackupLook.Kind.entries.filter { k -> d.items.any { it.kind == k } }
                        val now = kind?.takeIf { it in kinds } ?: kinds.firstOrNull()
                        if (kinds.size > 1) ChoiceRow(kinds.map { it.label }, kinds.indexOf(now), Modifier.padding(horizontal = 12.dp)) { kind = kinds[it] }
                        com.multiapp.ui.SearchBox(q, { q = it }, "In diesem Stand suchen")
                        val shown = d.items.filter { if (q.isBlank()) it.kind == now else it.title.contains(q.trim(), true) || it.sub.contains(q.trim(), true) }
                        val gone = shown.filter { it.state == BackupLook.State.MISSING }
                        if (gone.size > 1) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${anz(gone.size, "Element")} ${if (gone.size == 1) "fehlt" else "fehlen"} auf dem Handy", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = muted)
                            val all = gone.all { it.key in on }
                            TextButton(onClick = { on = if (all) on - gone.map { it.key }.toSet() else on + gone.map { it.key } }) { Text(if (all) "Keine" else "Alle") }
                        }
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 12.dp)) {
                            if (shown.isEmpty()) item { Text(if (q.isBlank()) "Hier ist nichts drin." else "Nichts gefunden.", Modifier.padding(20.dp), color = muted) }
                            items(shown, key = { it.key }) { i -> LookRow(i, i.key in on, images) { on = if (i.key in on) on - i.key else on + i.key } }
                        }
                        val picks = d.items.filter { it.key in on && it.state != BackupLook.State.SAME }
                        Button(enabled = picks.isNotEmpty() && !busy, onClick = {
                            busy = true
                            scope.launch {
                                runCatching { takeBack(ctx, d, images, picks) }
                                    .onSuccess { n -> on = emptySet(); tick++; toast(ctx, "$n zurückgeholt, der Rest ist geblieben") }
                                    .onFailure { toast(ctx, "Zurückholen fehlgeschlagen: ${com.multiapp.data.ErrorText.of(it)}") }
                                busy = false
                            }
                        }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp)) {
                            Text(if (busy) "Holt zurück …" else if (picks.isEmpty()) "Ankreuzen, was zurück soll" else "${picks.size} zurückholen, Rest bleibt")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LookRow(i: BackupLook.Item, on: Boolean, images: File?, onToggle: () -> Unit) {
    val same = i.state == BackupLook.State.SAME
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().clickable(enabled = !same, onClick = onToggle).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        val pic = if (i.kind == BackupLook.Kind.PIC && images != null) File(images, i.id) else null
        if (pic != null) Thumb(pic, 48.dp)
        else {
            val (icon, color) = when (i.kind) {
                BackupLook.Kind.NOTE -> Icons.Rounded.StickyNote2 to Mod.NOTIZEN.color
                BackupLook.Kind.TASK -> Icons.Rounded.TaskAlt to Mod.AUFGABEN.color
                BackupLook.Kind.EVENT -> Icons.Rounded.Event to Mod.KALENDER.color
                BackupLook.Kind.PIC -> Icons.Rounded.Image to Mod.GALERIE.color
                BackupLook.Kind.MORE -> Icons.Rounded.Settings to Color(0xFF5F6368)
            }
            com.multiapp.ui.IconTile(icon, color, 40.dp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(i.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (i.sub.isNotBlank()) Text(i.sub, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(when (i.state) { BackupLook.State.MISSING -> "fehlt jetzt auf dem Handy"; BackupLook.State.OTHER -> "ist heute anders"; else -> "gleich" },
                style = MaterialTheme.typography.bodySmall, color = if (same) muted else MaterialTheme.colorScheme.primary)
        }
        if (!same) Checkbox(on, { onToggle() })
    }
}
