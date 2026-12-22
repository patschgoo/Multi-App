package com.multiapp.screens.viewers

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.multiapp.data.FileOps
import com.multiapp.data.Kind
import com.multiapp.data.Store
import com.multiapp.data.formats.Comic
import com.multiapp.data.formats.Images
import com.multiapp.screens.ImageViewer
import com.multiapp.screens.TEXT_EXT
import com.multiapp.screens.TextEditor
import java.io.File

/** Every built-in viewer. */
enum class VK { IMAGE, TEXT, AUDIO, PLAYLIST, COMIC, BOOK, PDF, DJVU, VIDEO, SHEET, MAIL, CONTACTS, FONT, TRACK, WEB, SQLITE, PASS, TORRENT, CERT, MODEL, APP, HEX }

object Viewers {
    val BOOK = setOf("epub", "fb2", "fbz", "md", "markdown", "txt", "docx", "odt", "rtf", "pptx", "odp") + com.multiapp.data.formats.Mobi.EXT
    val VIDEO = setOf("mp4", "mkv", "webm", "3gp", "mov", "m4v", "avi", "ogv", "flv")
    val SHEET = setOf("xlsx", "xlsm", "ods", "csv", "tsv")
    val WEB = setOf("html", "htm", "xhtml", "mht", "mhtml")

    /** The built-in viewer for [f] by its name, or null (another app, or an archive). */
    fun kind(f: File, always: Boolean = false): VK? {
        val n = f.name.lowercase()
        val e = f.extension.lowercase()
        // „Eigene Betrachter“ off: pictures, text and music go to other apps, as the switch says; everything else stays
        if (!always && !Store.prefs.ownViewers && (e in Images.OWN || FileOps.kind(f) == Kind.AUDIO || e in setOf("m3u", "m3u8", "pls") ||
                e in TEXT_EXT || e in setOf("txt", "log", "json", "xml"))) return null
        return when {
            n.endsWith(".fb2.zip") -> VK.BOOK
            e in Images.OWN -> VK.IMAGE
            e in Comic.EXT -> VK.COMIC
            e in BOOK -> VK.BOOK
            e == "pdf" -> VK.PDF
            e == "djvu" || e == "djv" -> VK.DJVU
            e in VIDEO -> VK.VIDEO
            e in setOf("m3u", "m3u8", "pls") -> VK.PLAYLIST
            FileOps.kind(f) == Kind.AUDIO -> VK.AUDIO
            e in SHEET -> VK.SHEET
            e == "eml" || e == "msg" -> VK.MAIL
            e == "vcf" || e == "vcard" -> VK.CONTACTS
            e in setOf("ttf", "otf", "ttc") -> VK.FONT
            e in setOf("gpx", "kml", "kmz") -> VK.TRACK
            e in WEB -> VK.WEB
            e in setOf("db", "sqlite", "sqlite3", "db3") -> VK.SQLITE
            e == "pkpass" -> VK.PASS
            e == "torrent" -> VK.TORRENT
            e in setOf("crt", "cer", "pem", "der") -> VK.CERT
            e in setOf("stl", "obj", "glb") -> VK.MODEL
            e in setOf("apk", "xapk", "apkm", "apks") -> VK.APP
            (e in TEXT_EXT || e in setOf("log", "json", "xml", "txt")) && f.length() < 5_000_000 -> VK.TEXT
            else -> null
        }
    }

    /** "kind" used for reading progress. */
    fun progressKind(k: VK) = when (k) { VK.COMIC -> "comic"; VK.PDF -> "pdf"; VK.DJVU -> "djvu"; VK.VIDEO -> "video"; else -> "book" }
}

/**
 * Shows [start] in its viewer. Viewers can open further files on top (mail attachments, "Als Text bearbeiten");
 * Back closes the top one first.
 */
@Composable
fun ViewerHost(start: File, kind: VK, onClose: (changed: Boolean) -> Unit, onBrowse: ((File) -> Unit)? = null) {
    val ctx = LocalContext.current
    var stack by remember(start) { mutableStateOf(listOf(kind to start)) }
    var changed by remember { mutableStateOf(false) }
    val (k, f) = stack.last()
    fun pop(ch: Boolean = false) { if (ch) changed = true; if (stack.size > 1) stack = stack.dropLast(1) else onClose(changed || ch) }
    fun push(nk: VK, nf: File) { stack = stack + (nk to nf) }
    fun open(nf: File) {
        val nk = Viewers.kind(nf)
        when {
            nk == VK.AUDIO -> com.multiapp.data.Music.play(ctx, nf)
            nk == VK.PLAYLIST -> Playlists.play(ctx, nf)
            nk != null -> push(nk, nf)
            !FileOps.open(ctx, nf) -> push(VK.HEX, nf)
        }
    }
    val o = Open(::open, { nk -> stack = stack.dropLast(1) + (nk to f) }, { push(VK.HEX, f) }, onBrowse)
    key(k, f) {
        when (k) {
            VK.IMAGE -> ImageViewer(f) { pop(it) }
            VK.TEXT -> TextEditor(f, onRead = { o.switchTo(VK.BOOK) }) { pop(it) }
            VK.COMIC -> ComicReader(f, o) { pop() }
            VK.BOOK -> BookReader(f, o) { pop() }
            VK.PDF -> PdfReader(f, o) { pop(it) }
            VK.DJVU -> DjvuReader(f, o) { pop() }
            VK.VIDEO -> VideoPlayer(f) { pop() }
            VK.SHEET -> SheetViewer(f, o) { pop() }
            VK.MAIL -> MailViewer(f, o) { pop() }
            VK.CONTACTS -> ContactsViewer(f) { pop() }
            VK.FONT -> FontViewer(f) { pop() }
            VK.TRACK -> TrackViewer(f) { pop() }
            VK.WEB -> WebFileViewer(f, o) { pop() }
            VK.SQLITE -> SqliteViewer(f, o) { pop() }
            VK.PASS -> PassViewer(f) { pop() }
            VK.TORRENT -> TorrentViewer(f) { pop() }
            VK.CERT -> CertViewer(f) { pop() }
            VK.MODEL -> ModelViewer(f) { pop() }
            VK.APP -> AppFileViewer(f, o) { pop(it) }
            VK.HEX -> HexViewer(f) { pop() }
            VK.AUDIO, VK.PLAYLIST -> { androidx.compose.runtime.LaunchedEffect(f) { open(f); pop() } }
        }
    }
}

@Composable
private fun key(a: Any, b: Any, content: @Composable () -> Unit) = androidx.compose.runtime.key(a, b) { content() }

/** What a viewer can ask its host for. */
class Open(
    /** open another file on top (in its own viewer) */
    val file: (File) -> Unit,
    /** show the same file in another viewer instead */
    val switchTo: (VK) -> Unit,
    /** bytes and checksums of the file */
    val hex: () -> Unit,
    /** look inside (APK contents) — only in Dateien */
    val browse: ((File) -> Unit)?,
)

// ------------------------------------------------------------------------------------------------ shared pieces

fun Context.activity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/** Keeps the screen on while a reader is open (if switched on). */
@Composable
fun KeepScreenOn(on: Boolean = com.multiapp.data.Reading.prefs.keepScreenOn) {
    val view = LocalView.current
    DisposableEffect(on) { view.keepScreenOn = on; onDispose { view.keepScreenOn = false } }
}

/** Hides the status and navigation bars while [hidden]; swipe from the edge brings them back briefly. */
@Composable
fun Immersive(hidden: Boolean) {
    val ctx = LocalContext.current
    DisposableEffect(hidden) {
        val w = ctx.activity()?.window
        if (w != null) {
            val c = WindowCompat.getInsetsController(w, w.decorView)
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (hidden) c.hide(WindowInsetsCompat.Type.systemBars()) else c.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { w?.let { WindowCompat.getInsetsController(it, it.decorView).show(WindowInsetsCompat.Type.systemBars()) } }
    }
}

/** A plain viewer screen with a title bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScaffold(
    title: String, subtitle: String? = null, onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    BackHandler { onBack() }
    Scaffold(topBar = {
        TopAppBar(
            title = {
                Column {
                    Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    subtitle?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") } },
            actions = actions,
        )
    }) { pad -> content(Modifier.padding(pad).fillMaxSize()) }
}

/** Loading spinner (with progress when known). */
@Composable
fun Loading(modifier: Modifier = Modifier, progress: Float? = null, text: String = "Wird geöffnet …") {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (progress != null && progress > 0f) LinearProgressIndicator(progress = { progress }, modifier = Modifier.padding(horizontal = 48.dp).fillMaxWidth())
            else CircularProgressIndicator()
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The file could not be shown: the reason, and other ways to open it. */
@Composable
fun OpenError(f: File, message: String, o: Open?, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
            Text(message, textAlign = TextAlign.Center)
            OutlinedButton(onClick = { if (!FileOps.open(ctx, f)) com.multiapp.ui.toast(ctx, "Keine andere App gefunden") }) { Text("In anderer App öffnen") }
            if (o != null) OutlinedButton(onClick = { o.hex() }) { Text("Bytes und Prüfsummen ansehen") }
        }
    }
}

/** Readable text for an exception. */
fun errText(e: Throwable): String = when (e) {
    is OutOfMemoryError -> "Die Datei ist zu groß zum Anzeigen."
    is IllegalStateException -> com.multiapp.data.ErrorText.of(e).takeIf { it != com.multiapp.data.ErrorText.UNKNOWN } ?: "Die Datei kann nicht gelesen werden."
    is SecurityException -> "Die Datei ist geschützt (Passwort oder Rechte)."
    else -> "Die Datei kann nicht gelesen werden" + (com.multiapp.data.ErrorText.of(e).takeIf { it != com.multiapp.data.ErrorText.UNKNOWN }?.let { ": $it" } ?: ".")
}

/** Loads something off the main thread; [Result] keeps the error for [OpenError]. */
@Composable
fun <T> loadResult(vararg keys: Any?, block: suspend () -> T): Result<T>? {
    val r = androidx.compose.runtime.produceState<Result<T>?>(null, *keys) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { block() }.recoverCatching { if (it is OutOfMemoryError) throw IllegalStateException("Die Datei ist zu groß zum Anzeigen.") else throw it } }
    }
    return r.value
}
