package com.multiapp.screens

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AddReaction
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.ImageOps
import com.multiapp.data.ToolFiles
import com.multiapp.data.cut.Comp
import com.multiapp.data.cut.CutDoc
import com.multiapp.data.cut.CutPrefs
import com.multiapp.data.cut.Cutter
import com.multiapp.data.cut.EraseDoc
import com.multiapp.data.cut.Sessions
import com.multiapp.data.cut.Stickers
import com.multiapp.ui.overPage
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

val CutPink = Color(0xFFAD1457)

/**
 * Freistellen, Etwas entfernen and Sticker over the whole app (picked 2026-12-23), like [VideoStudio]: opened from
 * Werkzeuge, the Galerie, „Teilen“ and the widgets. The whole state lives in the [Job], so turning the phone keeps it.
 */
object CutStudio {
    enum class Kind { CUT, ERASE, STICKER, PACKS, BATCH }
    enum class Step { START, LOAD, CROP, CUT, EDGES, BACK, ERASE, STICKER, PACKS, BATCH }

    class Job(val kind: Kind, val uris: List<Uri> = emptyList()) {
        var step by mutableStateOf(when { uris.isNotEmpty() -> Step.LOAD; kind == Kind.PACKS || kind == Kind.STICKER -> Step.PACKS; else -> Step.START })
        /** the picture before cutting to size */
        var file: File? = null
        var name = "Bild"
        var look by mutableStateOf<Bitmap?>(null)
        var turn by mutableIntStateOf(0)
        var crop by mutableStateOf<FloatArray?>(null)

        var doc by mutableStateOf<CutDoc?>(null)
        var comp by mutableStateOf<Comp?>(null)
        var erase by mutableStateOf<EraseDoc?>(null)
        var batch by mutableStateOf<List<BatchItem>>(emptyList())
        /** the photo of a batch that is being touched up */
        var fixing: BatchItem? = null
        /** the page the sticker editor was opened from, and what it works on */
        var draft by mutableStateOf<StickerDraft?>(null)
        /** Meine Sticker is where this began: back leads there again */
        val fromPacks = uris.isEmpty() && (kind == Kind.PACKS || kind == Kind.STICKER)
        /** the pack whose + was tapped */
        var pack: String? = null
        var saved = false
        /** after closing: back to where a widget was tapped */
        var then: (() -> Unit)? = null
        /** what is being worked on right now, shown over the page */
        var busy by mutableStateOf<String?>(null)
    }

    var job by mutableStateOf<Job?>(null)

    fun open(kind: Kind, uris: List<Uri> = emptyList()) { job = Job(kind, uris) }

    /** Another of the three tools instead of the open one. */
    fun swap(kind: Kind) { val then = job?.then; job = Job(kind).also { it.then = then } }

    /** A cut-out that is already there (held in the Galerie): straight to the sticker editor. */
    fun sticker(cut: Bitmap, name: String) { job = Job(Kind.STICKER).apply { draft = StickerDraft(cut, null, name = name); step = Step.STICKER } }

    fun close() { val then = job?.then; job = null; Cutter.close(); then?.invoke() }

    /** For the starts from outside: words of a shortcut or widget. */
    fun open(word: String, then: () -> Unit) { open(when (word) { "erase" -> Kind.ERASE; "sticker" -> Kind.PACKS; else -> Kind.CUT }); job?.then = then }
}

@Composable
fun CutStudioHost() {
    val j = CutStudio.job ?: return
    val ctx = LocalContext.current
    remember { CutPrefs.load(ctx); Stickers.load(ctx); true }
    val scope = rememberCoroutineScope()

    suspend fun load(uris: List<Uri>) {
        if (uris.size > 1) {
            j.batch = withContext(Dispatchers.IO) { uris.mapNotNull { u -> runCatching { BatchItem(ToolFiles.copyIn(ctx, u, "bild")) }.getOrNull() } }
            if (j.batch.isEmpty()) { toast(ctx, "Die Bilder konnten nicht gelesen werden"); CutStudio.close() } else j.step = CutStudio.Step.BATCH
            return
        }
        val f = withContext(Dispatchers.IO) { runCatching { ToolFiles.copyIn(ctx, uris[0], "bild") }.getOrNull() }
        val b = f?.let { withContext(Dispatchers.IO) { runCatching { ImageOps.decode(it, 1400) }.getOrNull() } }
        if (f == null || b == null) { toast(ctx, "Das Bild konnte nicht gelesen werden"); if (j.uris.isNotEmpty()) CutStudio.close() else j.step = if (j.fromPacks) CutStudio.Step.PACKS else CutStudio.Step.START; return }
        j.file = f; j.name = f.name.substringBeforeLast('.').ifBlank { "Bild" }; j.look = b; j.turn = 0; j.crop = null
        if (j.kind == CutStudio.Kind.ERASE) {
            j.erase = withContext(Dispatchers.IO) { runCatching { EraseDoc.create(f, j.name) }.getOrNull() }
            if (j.erase == null) { toast(ctx, "Das Bild konnte nicht gelesen werden"); CutStudio.close() } else j.step = CutStudio.Step.ERASE
        } else j.step = CutStudio.Step.CROP
    }
    LaunchedEffect(j) { if (j.step == CutStudio.Step.LOAD) load(j.uris) }

    Surface(Modifier.fillMaxSize().pointerInput(Unit) { }, color = overPage()) {
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            when (j.step) {
                CutStudio.Step.LOAD -> { BackHandler { CutStudio.close() }; CircularProgressIndicator(Modifier.align(Alignment.Center)) }
                CutStudio.Step.START -> CutStart(j) { l -> j.step = CutStudio.Step.LOAD; scope.launch { load(l) } }
                CutStudio.Step.CROP -> CropPage(j)
                CutStudio.Step.CUT -> j.doc?.let { CutPage(j, it) }
                CutStudio.Step.EDGES -> j.doc?.let { EdgePage(j, it) }
                CutStudio.Step.BACK -> j.comp?.let { BackPage(j, it) }
                CutStudio.Step.ERASE -> j.erase?.let { ErasePage(j, it) }
                CutStudio.Step.STICKER -> j.draft?.let { StickerPage(j, it) }
                CutStudio.Step.PACKS -> PacksPage(j) { l -> j.step = CutStudio.Step.LOAD; scope.launch { load(l) } }
                CutStudio.Step.BATCH -> BatchPage(j)
            }
            j.busy?.let { t -> BusyOver(t) }
        }
    }
}

/** „… wird gesucht“ over the page; nothing under it can be touched. */
@Composable
internal fun BusyOver(text: String, onStop: (() -> Unit)? = null) {
    BackHandler { onStop?.invoke() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .35f)).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }, contentAlignment = Alignment.Center) {
        Surface(shape = rs(20), color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f)) {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CircularProgressIndicator(Modifier.height(26.dp), strokeWidth = 3.dp); Text(text)
                if (onStop != null) IconButton(onClick = onStop) { Icon(Icons.Rounded.Close, "Abbrechen") }
            }
        }
    }
}

/** The first page without a picture: choose one, or go on with one of the last ten (pick 17B). */
@Composable
private fun CutStart(j: CutStudio.Job, onPick: (List<Uri>) -> Unit) {
    BackHandler { CutStudio.close() }
    val erase = j.kind == CutStudio.Kind.ERASE
    val photos = rememberMediaPicker(Pickers.Kind.IMAGES, if (erase) 1 else 30, onPick)
    val files = rememberFilePicker(if (erase) "Bild wählen" else "Bilder wählen", listOf("image/*"), multiple = !erase) { onPick(it) }
    Column(Modifier.fillMaxSize()) {
        CutBar(if (erase) "Etwas entfernen" else "Freistellen", { CutStudio.close() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ToolAction(Icons.Rounded.PhotoLibrary, if (erase) "Foto wählen" else "Fotos wählen",
                if (erase) "Übermalen, was weg soll: der Hintergrund wird ergänzt" else "Eins bearbeiten oder mehrere auf einmal freistellen", CutPink) { photos() }
            ToolAction(Icons.Rounded.FolderOpen, "Aus Dateien oder Cloud …", "Auch PNG, WebP und HEIC", CutPink) { files() }
            if (!erase) {
                ToolAction(EraseIcon, "Etwas entfernen", "Störendes aus dem Foto löschen", CutPink) { CutStudio.swap(CutStudio.Kind.ERASE) }
                ToolAction(StickerIcon, "Meine Sticker", "Mit Rand, Text und Emoji", CutPink) { CutStudio.swap(CutStudio.Kind.PACKS) }
                ResumeRow()
            }
            Text("Alles geschieht auf dem Handy, nichts wird hochgeladen. Das Original bleibt immer unverändert.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** „Weitermachen“: the pictures worked on last, three in a row. Used here and on Werkzeuge › Bilder. */
@Composable
internal fun ResumeRow(most: Int = Sessions.MAX) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val v = Sessions.version
    val list by produceState(emptyList<Pair<Sessions.Entry, Bitmap?>>(), v) {
        value = withContext(Dispatchers.IO) { Sessions.list(ctx).take(most).map { it to android.graphics.BitmapFactory.decodeFile(it.thumb.path) } }
    }
    if (list.isEmpty()) return
    var remove by remember { mutableStateOf<Sessions.Entry?>(null) }
    Text("Weitermachen", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
    list.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (e, b) ->
                Surface(shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.weight(1f)) {
                    Column(Modifier.clickable {
                        val job = CutStudio.Job(CutStudio.Kind.CUT).apply { step = CutStudio.Step.LOAD }
                        CutStudio.job = job
                        scope.launch {
                            val d = withContext(Dispatchers.IO) { CutDoc.open(e.dir) }
                            if (d == null) { toast(ctx, "Das Bild konnte nicht gelesen werden"); CutStudio.close() } else {
                                job.doc = d; job.name = d.name
                                // it was on the page with the backgrounds: go on there
                                val c = withContext(Dispatchers.IO) { Comp.load(d.dir) }?.apply { own = d.src }
                                if (c != null) { job.comp = c; job.step = CutStudio.Step.BACK } else job.step = CutStudio.Step.CUT
                            }
                        }
                    }) {
                        Box(Modifier.fillMaxWidth().height(92.dp).background(Color(0xFF33333B)), contentAlignment = Alignment.Center) {
                            if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize().padding(4.dp), contentScale = ContentScale.Fit)
                            Icon(Icons.Rounded.Close, "Entfernen", Modifier.align(Alignment.TopEnd).clip(rs(14)).clickable { remove = e }.padding(8.dp).height(18.dp), tint = Color.White)
                        }
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                            Text(android.text.format.DateUtils.getRelativeTimeSpanString(e.time).toString(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    remove?.let { e -> com.multiapp.ui.ConfirmDialog("Aus „Weitermachen“ entfernen?", "Der angefangene Stand von „${e.name}“ geht verloren. Gespeicherte Bilder und das Original bleiben.", "Entfernen", { remove = null }) { Sessions.delete(e) } }
}

/** First only the part that is needed (pick 2B). */
@Composable
private fun CropPage(j: CutStudio.Job) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val back = { if (j.uris.isNotEmpty()) CutStudio.close() else j.step = if (j.fromPacks) CutStudio.Step.PACKS else CutStudio.Step.START }
    BackHandler { back() }
    val pic = remember(j.look, j.turn) { j.look?.let { ImageOps.turn(it, j.turn) } }
    Column(Modifier.fillMaxSize()) {
        CutBar("Zuschneiden", { back() }, "Fertig", onNext = {
            val f = j.file ?: return@CutBar
            j.busy = "Bild wird geöffnet …"
            scope.launch {
                val d = withContext(Dispatchers.IO) { runCatching { CutDoc.create(ctx, f, j.name, j.crop, j.turn) }.getOrNull() }
                j.busy = null
                if (d == null) toast(ctx, "Das Bild konnte nicht gelesen werden") else { j.doc = d; j.look = null; j.step = CutStudio.Step.CUT }
            }
        }, actions = {
            IconButton(onClick = { j.turn = (j.turn + 270) % 360; j.crop = null }) { Icon(Icons.Rounded.RotateLeft, "Links drehen") }
            IconButton(onClick = { j.turn = (j.turn + 90) % 360; j.crop = null }) { Icon(Icons.Rounded.RotateRight, "Rechts drehen") }
        })
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            pic?.let { CropPreview(it, true, null, j.crop, maxHeight) { c -> j.crop = c } }
        }
        Hint("Nur den Bereich wählen, den du behalten willst.", Modifier.padding(bottom = 14.dp))
    }
}

/** The symbols of the three tools, the same everywhere. */
internal val CutIcon get() = Icons.Rounded.ContentCut
internal val EraseIcon get() = Icons.Rounded.AutoFixNormal
internal val StickerIcon get() = Icons.Rounded.AddReaction
internal val AddPicIcon get() = Icons.Rounded.AddPhotoAlternate

/** The three tools as a list (picks 1A and 1C). */
internal fun cutTools(ctx: Context, uris: () -> List<Uri> = { emptyList() }): List<ToolItem> = listOf(
    ToolItem(CutIcon, "Freistellen", "Hintergrund weg, als PNG speichern") { CutStudio.open(CutStudio.Kind.CUT, uris()) },
    ToolItem(EraseIcon, "Etwas entfernen", "Störendes aus dem Foto löschen") { CutStudio.open(CutStudio.Kind.ERASE, uris().take(1)) },
    ToolItem(StickerIcon, "Sticker machen", "Mit Rand, Text und Emoji") { CutStudio.open(CutStudio.Kind.STICKER, uris().take(1)) },
)
