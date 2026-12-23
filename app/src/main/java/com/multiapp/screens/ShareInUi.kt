package com.multiapp.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlarmAdd
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.multiapp.data.Attachments
import com.multiapp.data.FileOps
import com.multiapp.data.NotePhotos
import com.multiapp.data.ShareIn
import com.multiapp.data.Store
import com.multiapp.ui.Choice
import com.multiapp.ui.ChoiceSheet
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.anz
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Photos for „Wie Scan verbessern“: the scanner opens over every screen with them as pages. */
object ScanPhotos {
    var files by mutableStateOf<List<File>?>(null)
}

/**
 * The sheet after sharing photos or files into Multi-App (picked together 1A). Shown over every screen while
 * [ShareIn.items] has something; each target makes its own copy, then the cache copies go.
 */
@Composable
fun ShareInHost(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // the sheet goes at once, reading goes on
    val appScope = remember { kotlinx.coroutines.MainScope() }
    val items = ShareIn.items
    var step by remember { mutableStateOf<String?>(null) }
    if (items.isEmpty()) return
    val photos = items.filter { it.image }
    val others = items.size - photos.size
    val what = when {
        items.size == 1 -> "„${items[0].name}“"
        others == 0 -> anz(items.size, "Foto")
        else -> anz(items.size, "Datei")
    }

    /** Moves the cache copies to a folder of their own, so closing the sheet does not take them away from a target that reads later. */
    fun handOver(sub: String): List<File> {
        val d = File(ctx.cacheDir, "$sub/" + System.nanoTime()).apply { mkdirs() }
        return items.mapIndexedNotNull { k, it ->
            val to = File(File(d, k.toString()).apply { mkdirs() }, it.file.name)
            if (it.file.renameTo(to) || runCatching { it.file.copyTo(to, overwrite = true); true }.getOrDefault(false)) to else null
        }
    }
    fun done() { ShareIn.clear(ctx); step = null }

    when (step) {
        null -> ChoiceSheet<String>(
            title = "$what empfangen",
            options = buildList<Choice<String>> {
                if (photos.isNotEmpty() && others == 0) {
                    add(Choice("cut", "Freistellen", CutIcon, sub = "Hintergrund entfernen"))
                    if (photos.size == 1) add(Choice("sticker", "Als Sticker", StickerIcon, sub = "In „Meine Sticker“ ablegen"))
                }
                if (items.any { ShareIn.isIcs(it.name, it.mime) }) add(Choice("ics", "Termine übernehmen", Icons.Rounded.Event, sub = "In deinen Kalender, mit Vorschau"))
                if (photos.isNotEmpty() || ShareIn.text.isNotBlank()) add(Choice("note", "In Notiz", Icons.Rounded.StickyNote2,
                    sub = if (others > 0) "Nur die Fotos kommen in die Notiz" else null))
                // screenshots of a clock app, a shift plan …: the times become alarms, after a list to check
                if (photos.isNotEmpty() && others == 0) add(Choice("alarm", "Als Wecker", Icons.Rounded.AlarmAdd, sub = "Uhrzeiten und Tage aus dem Bild lesen"))
                add(Choice("safe", "In den Tresor", Icons.Rounded.Lock, sub = "Verschlüsselt, nur mit deinem Passwort zu sehen"))
                add(Choice("files", "In Dateien speichern", Icons.Rounded.Folder))
                add(Choice("task", "An Aufgabe anhängen", Icons.Rounded.AttachFile))
                if (photos.isNotEmpty() && others == 0) {
                    add(Choice("pdf", "Als PDF", Icons.Rounded.PictureAsPdf, sub = "Eine Seite pro Foto, in Dokumente/Multi-App"))
                    add(Choice("scan", "Wie Scan verbessern", Icons.Rounded.AutoFixHigh, sub = "Ränder, gerade ziehen, Papier weiß"))
                }
            },
            selected = null,
            onDismiss = { if (step == null) done() },
        ) { pick ->
            step = pick
            when (pick) {
                "ics" -> scope.launch {
                    val one = withContext(Dispatchers.IO) { runCatching { ShareIn.oneIcs(ctx, items.filter { ShareIn.isIcs(it.name, it.mime) }) }.getOrNull() }
                    done()
                    if (one == null) toast(ctx, "Die Kalenderdatei konnte nicht gelesen werden") else nav.open(Mod.KALENDER, "ics:" + android.net.Uri.fromFile(one))
                }
                "note" -> scope.launch {
                    val text = ShareIn.text.trim()
                    val paths = withContext(Dispatchers.IO) { photos.mapNotNull { NotePhotos.importFile(ctx, it.file) } }
                    done()
                    if (paths.isEmpty() && text.isEmpty()) { toast(ctx, "Die Fotos konnten nicht gelesen werden"); return@launch }
                    val n = com.multiapp.data.Note(body = text, photos = paths)
                    Store.upsertNote(n)
                    nav.open(Mod.NOTIZEN, "open:${n.id}")
                }
                "safe" -> { val l = handOver("to-safe"); done(); nav.open(Mod.TRESOR, "addcopy:" + l.joinToString("\n") { it.absolutePath }) }
                "alarm" -> {
                    val l = handOver("to-files").map { android.net.Uri.fromFile(it) }
                    done(); nav.open(Mod.UHR)
                    readAlarmPictures(ctx, appScope, l)
                }
                "cut", "sticker" -> {
                    val l = handOver("to-cut").map { android.net.Uri.fromFile(it) }; done()
                    if (l.isEmpty()) toast(ctx, "Das Bild konnte nicht gelesen werden") else CutStudio.open(if (pick == "cut") CutStudio.Kind.CUT else CutStudio.Kind.STICKER, l)
                }
                "scan" -> { val l = handOver("to-scan"); done(); ScanPhotos.files = l }
                "pdf" -> scope.launch {
                    toast(ctx, "PDF wird erstellt …")
                    val s = withContext(Dispatchers.IO) { ShareIn.pdf(ctx, photos) }
                    done()
                    if (s == null) toast(ctx, "Das PDF konnte nicht erstellt werden") else toast(ctx, "Als PDF gespeichert: ${s.where}")
                }
                "files" -> if (!FileOps.hasAccess()) scope.launch {
                    val n = withContext(Dispatchers.IO) { ShareIn.saveSimple(ctx, items) }
                    done()
                    toast(ctx, if (n == items.size) "Gespeichert in ${if (others == 0) "Bilder" else "Dokumente"}/Multi-App/Geteilt" else "$n von ${anz(items.size, "Datei")} gespeichert")
                }
            }
        }
        "files" -> if (FileOps.hasAccess()) {
            val l = remember { handOver("to-files") }
            // moving (not copying): the cache copies end up in the chosen folder
            MoveToSheet(l, move = true, onDismiss = { done() })
        }
        "task" -> {
            val open = remember { Store.tasks.filter { !it.done }.sortedByDescending { it.created }.take(60) }
            if (open.isEmpty()) androidx.compose.runtime.LaunchedEffect(Unit) { toast(ctx, "Keine offene Aufgabe zum Anhängen"); done() }
            else ChoiceSheet(
                title = "An welche Aufgabe?",
                options = open.map { Choice(it.id, it.title, Icons.Rounded.TaskAlt, sub = it.list.takeIf { l -> l != com.multiapp.data.Task.DEFAULT_LIST }) },
                selected = null,
                onDismiss = { if (step == "task") done() },
            ) { id ->
                step = "taskBusy"
                scope.launch {
                    val n = withContext(Dispatchers.IO) { items.count { Attachments.add(ctx, Attachments.taskKey(id), ShareIn.uriOf(it.file)) != null } }
                    done()
                    toast(ctx, if (n == items.size) "Angehängt" else "$n von ${anz(items.size, "Datei")} angehängt")
                    nav.open(Mod.AUFGABEN, "open:$id")
                }
            }
        }
    }
}
