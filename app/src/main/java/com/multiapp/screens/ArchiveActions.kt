package com.multiapp.screens

import com.multiapp.ui.anz

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.ArchiveEntry
import com.multiapp.data.ArchiveJob
import com.multiapp.data.ArchiveOps
import com.multiapp.data.ErrorText
import com.multiapp.data.NeedsPassword
import com.multiapp.data.PackFormat
import com.multiapp.data.Store
import com.multiapp.data.WrongPassword
import com.multiapp.ui.Mod
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/**
 * Unpacking and testing archives, the same from the Archive tile, Dateien › Archive, the row menu and the selection bar.
 * Asks for a password when one is needed (one dialog, drawn by [ArchiveDialogs]).
 */
class ArchiveActions(private val ctx: Context, private val scope: CoroutineScope) {
    /** archive, and what to do with the password typed for it */
    var askPw by mutableStateOf<Pair<File, (String) -> Unit>?>(null)
    /** „Falsches Passwort“ under the field of the next password question (picked 6C). */
    var pwError by mutableStateOf<String?>(null)

    /** Unpacks [f] into a new folder next to it, or inside [into]; [done] gets the folder. */
    fun extract(f: File, into: File? = null, pw: String? = null, done: (File) -> Unit = {}) {
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { ArchiveOps.extract(f, pw, into?.let { ArchiveOps.uniqueDir(it, ArchiveOps.baseName(f)) }) }
            }
            r.onSuccess { d -> toast(ctx, "Entpackt nach ${d.name}"); done(d) }.onFailure { e ->
                when (e) {
                    is NeedsPassword -> askPw = f to { p -> extract(f, into, p, done) }
                    is WrongPassword -> { pwError = "Falsches Passwort. Bitte noch einmal."; askPw = f to { p -> extract(f, into, p, done) } }
                    else -> toast(ctx, "Entpacken fehlgeschlagen: " + ErrorText.of(e))
                }
            }
        }
    }

    /** Checks [f] for damage; the result stays on its row (geprüft, beschädigt, braucht Passwort). */
    fun test(f: File, pw: String? = null, done: (Boolean) -> Unit = {}) {
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ArchiveOps.test(f, pw) } }
            r.onSuccess { toast(ctx, "In Ordnung · " + it.removePrefix("Getestet · ")); done(true) }.onFailure { e ->
                when (e) {
                    is NeedsPassword -> askPw = f to { p -> test(f, p, done) }
                    is WrongPassword -> { pwError = "Falsches Passwort. Bitte noch einmal."; askPw = f to { p -> test(f, p, done) } }
                    else -> { toast(ctx, "Beschädigt: " + ErrorText.of(e)); done(false) }
                }
            }
        }
    }

    /** archive waiting for the „Umwandeln“ dialog (picked 8A) */
    var askConvert by mutableStateOf<Pair<File, String?>?>(null)

    /** Turns [f] into a new ZIP or 7z next to it (also RAR); the original stays. */
    fun convert(f: File, pw: String?, fmt: PackFormat, newPw: String?, done: (File) -> Unit = {}) {
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ArchiveOps.convert(ctx, f, pw, fmt, newPw) } }
            r.onSuccess { d -> toast(ctx, "Umgewandelt: ${d.name}"); done(d) }.onFailure { e ->
                when (e) {
                    is NeedsPassword -> askPw = f to { p -> convert(f, p, fmt, newPw, done) }
                    is WrongPassword -> { pwError = "Falsches Passwort. Bitte noch einmal."; askPw = f to { p -> convert(f, p, fmt, newPw, done) } }
                    is com.multiapp.data.ArchiveCancelled -> toast(ctx, "Abgebrochen")
                    else -> toast(ctx, "Umwandeln fehlgeschlagen: " + ErrorText.of(e))
                }
            }
        }
    }

    /** Rescues the readable files of a damaged ZIP into „Name (repariert).zip“ (picked 9B). */
    fun repair(f: File, pw: String? = null, done: (File) -> Unit = {}) {
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ArchiveOps.repairZip(f, pw) } }
            r.onSuccess { (d, n) -> toast(ctx, "${anz(n, "Datei")} gerettet: ${d.name}"); done(d) }.onFailure { e ->
                when (e) {
                    is NeedsPassword -> askPw = f to { p -> repair(f, p, done) }
                    is WrongPassword -> { pwError = "Falsches Passwort. Bitte noch einmal."; askPw = f to { p -> repair(f, p, done) } }
                    is com.multiapp.data.ArchiveCancelled -> toast(ctx, "Abgebrochen")
                    else -> toast(ctx, "Reparieren ging nicht: " + ErrorText.of(e))
                }
            }
        }
    }

    /** Adds files to / removes entries from a ZIP or 7z (picked 8A); the old archive is kept in the Papierkorb. */
    fun edit(f: File, pw: String?, add: List<File>, inside: String, remove: List<ArchiveOps.Entry>, all: List<ArchiveOps.Entry>, done: () -> Unit = {}) {
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ArchiveOps.edit(ctx, f, pw, add, inside, remove, all) } }
            r.onSuccess {
                toast(ctx, if (add.isNotEmpty()) "Hinzugefügt · alte Fassung im Papierkorb" else "Entfernt · alte Fassung im Papierkorb"); done()
            }.onFailure { e ->
                when (e) {
                    is NeedsPassword -> askPw = f to { p -> edit(f, p, add, inside, remove, all, done) }
                    is WrongPassword -> { pwError = "Falsches Passwort. Bitte noch einmal."; askPw = f to { p -> edit(f, p, add, inside, remove, all, done) } }
                    is com.multiapp.data.ArchiveCancelled -> { toast(ctx, "Abgebrochen"); done() }
                    else -> toast(ctx, "Ändern fehlgeschlagen: " + ErrorText.of(e))
                }
            }
        }
    }
}

@Composable
fun rememberArchiveActions(): ArchiveActions {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember { ArchiveActions(ctx.applicationContext, scope) }
}

@Composable
fun ArchiveDialogs(a: ArchiveActions, onDone: (File) -> Unit = {}) {
    a.askPw?.let { (f, then) ->
        PasswordDialog("Passwort für ${f.name}", confirm = false, onDismiss = { a.askPw = null; a.pwError = null }, error = a.pwError) { pw -> a.askPw = null; a.pwError = null; then(pw) }
    }
    a.askConvert?.let { (f, pw) ->
        ConvertDialog(f, onDismiss = { a.askConvert = null }) { fmt, newPw -> a.askConvert = null; a.convert(f, pw, fmt, newPw, onDone) }
    }
}

/** „Umwandeln“: into ZIP or 7z, optionally with a new password. Creating RAR is not possible (no free library can write it). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ConvertDialog(f: File, onDismiss: () -> Unit, onOk: (PackFormat, String?) -> Unit) {
    var fmt by remember { mutableStateOf(if (f.extension.equals("zip", true)) PackFormat.SEVEN_Z else PackFormat.ZIP) }
    var usePw by remember { mutableStateOf(false) }
    var pw by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${f.name} umwandeln") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(PackFormat.ZIP, PackFormat.SEVEN_Z).forEach { p ->
                        androidx.compose.material3.FilterChip(fmt == p, { fmt = p }, label = { Text(p.label) })
                    }
                }
                Text("Das neue Archiv kommt neben das alte: ${ArchiveOps.baseName(f)}.${fmt.ext}. Das alte bleibt.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Mit Passwort schützen", Modifier.weight(1f))
                    androidx.compose.material3.Switch(usePw, { usePw = it })
                }
                if (usePw) androidx.compose.material3.OutlinedTextField(pw, { pw = it }, label = { Text("Passwort") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
            }
        },
        confirmButton = { TextButton(enabled = !usePw || pw.isNotEmpty(), onClick = { onOk(fmt, if (usePw) pw else null) }) { Text("Umwandeln") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/**
 * „Alle testen“: tests many archives one after the other in the background (keeps running when the screen is left).
 * Archives with a password are only marked („braucht Passwort“), not asked for.
 */
object ArchiveTestAll {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    var running by mutableStateOf(false)
        private set
    var total by mutableStateOf(0)
        private set
    var done by mutableStateOf(0)
        private set
    var ok by mutableStateOf(0)
        private set
    var bad by mutableStateOf(0)
        private set
    var pw by mutableStateOf(0)
        private set
    /** set when the last run ended, until the card is closed */
    var finished by mutableStateOf(false)

    fun start(files: List<File>) {
        if (running || files.isEmpty()) return
        running = true; finished = false; total = files.size; done = 0; ok = 0; bad = 0; pw = 0
        scope.launch {
            for (f in files) {
                if (!running) break
                if (ArchiveOps.summary(f)?.locked == true) {
                    Store.addArchive(ArchiveEntry(f.name, "Braucht ein Passwort", "test", path = f.absolutePath, result = "pw"))
                    withContext(Dispatchers.Main) { pw++ }
                } else {
                    val r = runCatching { ArchiveOps.test(f, null) }
                    withContext(Dispatchers.Main) {
                        when (r.exceptionOrNull()) {
                            null -> ok++
                            is NeedsPassword, is WrongPassword -> pw++
                            else -> bad++
                        }
                    }
                }
                withContext(Dispatchers.Main) { done++ }
            }
            withContext(Dispatchers.Main) { running = false; finished = true }
        }
    }

    fun stop() { running = false }
}

/** The card on top of the archive list while (and after) „Alle testen“ runs. */
@Composable
fun TestAllCard() {
    val t = ArchiveTestAll
    if (!t.running && !t.finished) return
    Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (t.running) "Teste alle Archive · ${t.done} von ${t.total}" else "Alle ${anz(t.total, "Archiv")} getestet",
                    Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = { if (t.running) t.stop() else t.finished = false }) { Text(if (t.running) "Abbrechen" else "OK") }
            }
            if (t.running) LinearProgressIndicator(progress = { if (t.total == 0) 0f else t.done.toFloat() / t.total },
                modifier = Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 6.dp), color = Mod.ARCHIVE.color)
            Text(listOfNotNull("${t.ok} in Ordnung", t.bad.takeIf { it > 0 }?.let { "$it beschädigt" }, t.pw.takeIf { it > 0 }?.let { "$it brauchen ein Passwort" })
                .joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp))
        }
    }
}

/**
 * Packen, Entpacken … and Testen … for files from elsewhere (Drive, other apps), through the Android file picker.
 * Must be created where it stays on screen while the picker is open (top of [FilesScreen]).
 */
class ArchivePickers(val pack: () -> Unit, val extract: () -> Unit, val test: () -> Unit)

@Composable
fun rememberArchivePickers(a: ArchiveActions, onDone: (File) -> Unit): ArchivePickers {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var packUris by remember { mutableStateOf<List<Uri>?>(null) }
    val pickExtract = rememberFilePicker("Archiv zum Entpacken", multiple = false) { l ->
        val u = l.firstOrNull()
        if (u != null) scope.launch {
            val f = withContext(Dispatchers.IO) { Pickers.fileOf(ctx, u) ?: runCatching { ArchiveOps.cacheCopy(ctx, u) }.getOrNull() } ?: return@launch
            a.extract(f, into = ArchiveOps.downloads, done = onDone)
        }
    }
    val pickTest = rememberFilePicker("Archiv zum Testen", multiple = false) { l ->
        val u = l.firstOrNull()
        if (u != null) scope.launch {
            val f = withContext(Dispatchers.IO) { Pickers.fileOf(ctx, u) ?: runCatching { ArchiveOps.cacheCopy(ctx, u) }.getOrNull() } ?: return@launch
            a.test(f)
        }
    }
    val pickPack = rememberFilePicker("Dateien zum Packen") { l -> if (l.isNotEmpty()) packUris = l }
    packUris?.let { uris ->
        PackDialog("Archiv_${LocalDate.now()}", onDismiss = { packUris = null }) { name, pw, fmt: PackFormat ->
            packUris = null
            val dest = ArchiveOps.uniqueFile(ArchiveOps.downloads, "$name.${fmt.ext}")
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { ArchiveOps.packUris(ctx, uris, dest, pw, fmt) } }
                r.onSuccess { toast(ctx, "Gespeichert: Download/${dest.name}"); onDone(ArchiveOps.downloads) }
                    .onFailure { toast(ctx, "Packen fehlgeschlagen: ${ErrorText.of(it)}") }
            }
        }
    }
    return remember { ArchivePickers({ pickPack() }, { pickExtract() }, { pickTest() }) }
}

/** The slim row on top of the archive list: Packen, Entpacken …, Testen … (files from elsewhere). */
@Composable
fun ArchiveToolRow(p: ArchivePickers) {
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ToolBtn(Icons.Rounded.Archive, "Packen", Modifier.weight(1f), p.pack)
        ToolBtn(Icons.Rounded.Unarchive, "Entpacken …", Modifier.weight(1f), p.extract)
        ToolBtn(Icons.Rounded.FactCheck, "Testen …", Modifier.weight(1f), p.test)
    }
}

@Composable
private fun ToolBtn(icon: ImageVector, label: String, mod: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = rs(12), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = mod.height(42.dp)) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp), tint = Mod.ARCHIVE.color)
            com.multiapp.ui.FitText(label, Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** When something was last done with [f] (looked inside, unpacked, tested, packed), and what. */
fun archiveLast(f: File): Pair<Long, String> {
    val opened = com.multiapp.data.Opened.time(f)
    val e = Store.lastArchive(f.absolutePath)
    return if (e != null && e.time >= opened) e.time to when (e.kind) {
        "extract" -> "Entpackt"
        "pack" -> "Gepackt"
        "test" -> when (e.result) { "bad" -> "Beschädigt"; "pw" -> "Braucht Passwort"; else -> "Getestet ✓" }
        else -> e.info
    } else opened to "Inhalt angesehen"
}

/** „Zuletzt geöffnet“ of the archive view: cards with the type, when, and what was done last (picked 2A). */
@Composable
fun RecentArchives(files: List<File>, onOpen: (File) -> Unit) {
    Column {
        Text("Zuletzt geöffnet", Modifier.padding(start = 20.dp, top = 4.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(files, key = { it.absolutePath }) { f ->
                val (time, what) = archiveLast(f)
                Column(Modifier.width(112.dp).clip(rs(14)).background(MaterialTheme.colorScheme.surfaceContainerLowest).clickable { onOpen(f) }.padding(10.dp)) {
                    ArchiveBadge(f, 36.dp)
                    Text(f.name, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(relTimeShort(time), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Text(what, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** „vor 1 Std.“, „gestern“ … */
fun relTimeShort(ms: Long): String = android.text.format.DateUtils.getRelativeTimeSpanString(ms, System.currentTimeMillis(),
    android.text.format.DateUtils.MINUTE_IN_MILLIS, android.text.format.DateUtils.FORMAT_ABBREV_RELATIVE).toString()

/** The newest archives of [files] something was done with, newest first. */
fun recentArchives(files: List<File>, limit: Int = 12): List<File> =
    files.map { it to archiveLast(it).first }.filter { it.second > 0 }.sortedByDescending { it.second }.take(limit).map { it.first }

/** Second line of the Archive start tile: the running job, else the last archive and when (picked 6C). */
fun archiveTileText(): String {
    if (ArchiveTestAll.running) return "Teste ${ArchiveTestAll.done} von ${ArchiveTestAll.total}"
    if (ArchiveJob.running) return ArchiveJob.title
    val opened = com.multiapp.data.Opened.all.entries.filter { it.key.substringAfterLast('.').lowercase() in ArchiveOps.EXTENSIONS }.maxByOrNull { it.value }
    val e = Store.archives.lastOrNull()
    return when {
        e != null && (opened == null || e.time >= opened.value) -> "${e.name} · ${relTimeShort(e.time)}"
        opened != null -> "${File(opened.key).name} · ${relTimeShort(opened.value)}"
        else -> "RAR, 7z, ZIP entpacken"
    }
}


/** The running unpack / pack / test with its progress and „Abbrechen“ (picked 6A); half-done files are removed. */
@androidx.compose.runtime.Composable
fun ArchiveProgress() {
    if (!ArchiveJob.running) return
    androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.weight(1f)) {
            androidx.compose.material3.Text(ArchiveJob.title, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            androidx.compose.material3.LinearProgressIndicator(progress = { ArchiveJob.progress }, modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(top = 4.dp))
            if (ArchiveJob.detail.isNotEmpty()) androidx.compose.material3.Text(ArchiveJob.detail, style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.TextButton(onClick = { ArchiveJob.cancel() }, enabled = !ArchiveJob.cancelled) {
            androidx.compose.material3.Text(if (ArchiveJob.cancelled) "Wird abgebrochen …" else "Abbrechen")
        }
    }
}
