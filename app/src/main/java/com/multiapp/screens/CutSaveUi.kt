package com.multiapp.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.multiapp.data.Gallery
import com.multiapp.data.SafeName
import com.multiapp.data.ToolFiles
import com.multiapp.data.cut.CutBitmaps
import com.multiapp.data.cut.CutPrefs
import com.multiapp.data.cut.Stickers
import com.multiapp.ui.Act
import com.multiapp.ui.AppSheet
import com.multiapp.ui.Choice
import com.multiapp.ui.ChoiceAction
import com.multiapp.ui.ChoiceSheet
import com.multiapp.ui.DialogButtons
import com.multiapp.ui.FitSegments
import com.multiapp.ui.SymbolRow
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.OutputStream

/** Writing, copying and sharing the finished pictures of the cut-out tools. */
object CutOut {
    class Fmt(val label: String, val ext: String, val mime: String)
    val FORMATS = listOf(Fmt("PNG", "png", "image/png"), Fmt("WebP", "webp", "image/webp"), Fmt("JPG", "jpg", "image/jpeg"))
    val SIDES = listOf(0, 1080, 512)

    @Suppress("DEPRECATION")
    fun write(b: Bitmap, format: Int, o: OutputStream) {
        when (format) {
            0 -> b.compress(Bitmap.CompressFormat.PNG, 100, o)
            1 -> b.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 95, o)
            else -> {
                // JPG has no empty parts: white behind it
                val f = if (!b.hasAlpha()) b else Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawColor(-1); drawBitmap(b, 0f, 0f, null) } }
                f.compress(Bitmap.CompressFormat.JPEG, 93, o)
            }
        }
    }

    fun save(ctx: Context, b: Bitmap, name: String, format: Int, album: String): ToolFiles.Saved =
        FORMATS[format].let { f -> ToolFiles.save(ctx, true, "", "$name.${f.ext}", f.mime, album) { write(b, format, it) } }

    /** A copy for other apps; only this folder may be handed out. */
    fun temp(ctx: Context, b: Bitmap, name: String, format: Int): Uri {
        val d = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(d, SafeName.of("$name.${FORMATS[format].ext}", "Bild.png")); f.outputStream().use { write(b, format, it) }
        return FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    }

    fun copy(ctx: Context, uri: Uri) {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newUri(ctx.contentResolver, "Bild", uri))
        // newer Android versions show themselves what was copied
        if (Build.VERSION.SDK_INT < 33) toast(ctx, "Kopiert")
    }

    fun share(ctx: Context, uri: Uri, mime: String) {
        val i = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = ClipData.newRawUri("", uri)
        runCatching { ctx.startActivity(Intent.createChooser(i, "Teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

/**
 * The save window (pick 15B, with the album line of the notes page). [clear]: the picture has empty parts.
 * [make] gives it with at most that many pixels on the long side (0 = its own size); it runs in the background.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SaveSheet(name: String, clear: Boolean, make: (Int) -> Bitmap, onSticker: ((Bitmap) -> Unit)?, onSaved: () -> Unit, onDone: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<List<ToolFiles.Saved>>(emptyList()) }
    var albums by remember { mutableStateOf(false) }
    // a full photo is best as JPG; that choice is not taken over for cut-outs
    var plain by remember { mutableIntStateOf(2) }
    val format = if (clear) CutPrefs.format else plain
    fun run(then: suspend (Bitmap) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching {
                val b = withContext(Dispatchers.Default) {
                    val full = make(0); val t = if (clear && CutPrefs.trim) CutBitmaps.trim(full) else full
                    CutBitmaps.scaled(t, CutOut.SIDES[CutPrefs.side])
                }
                then(b)
            }.onFailure { toast(ctx, "Speichern nicht möglich: " + com.multiapp.data.ErrorText.of(it)) }
            busy = false
        }
    }
    AppSheet(onDismissRequest = { if (!busy) { if (saved.isEmpty()) onDismiss() else onDone() } }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            if (saved.isNotEmpty()) {
                Column(Modifier.padding(horizontal = 16.dp)) { SavedCard(saved) { onDone() }; Spacer(Modifier.height(10.dp)); Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Fertig") } }
                return@AppSheet
            }
            Text("Speichern", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp))
            FitSegments(CutOut.FORMATS.map { it.label }, format, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) { if (clear) CutPrefs.format = it else plain = it }
            Text(when (format) {
                0 -> if (clear) "Durchsichtig, volle Qualität" else "Volle Qualität, große Datei"
                1 -> if (clear) "Durchsichtig und klein" else "Klein bei guter Qualität"
                else -> if (clear) "Bekommt einen weißen Hintergrund" else "Klein, öffnet überall"
            }, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (clear) SwitchLine("Leeren Rand abschneiden", CutPrefs.trim, "Das Bild endet dort, wo das Motiv endet") { CutPrefs.trim = it }
            Text("Größe", Modifier.padding(horizontal = 20.dp).padding(top = 6.dp, bottom = 4.dp), style = MaterialTheme.typography.titleSmall)
            FitSegments(listOf("Original", "1080", "512"), CutPrefs.side, Modifier.padding(horizontal = 16.dp)) { CutPrefs.side = it }
            Row(Modifier.fillMaxWidth().clickable { albums = true }.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Album", Modifier.weight(1f))
                Text(CutPrefs.album, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SymbolRow(listOfNotNull(
                Act("Kopieren", Icons.Rounded.ContentCopy, enabled = !busy) { run { b -> CutOut.copy(ctx, withContext(Dispatchers.IO) { CutOut.temp(ctx, b, name, format) }) } },
                Act("Teilen", Icons.Rounded.Share, enabled = !busy) { run { b -> CutOut.share(ctx, withContext(Dispatchers.IO) { CutOut.temp(ctx, b, name, format) }, CutOut.FORMATS[format].mime) } },
                if (onSticker != null) Act("Als Sticker", StickerIcon, enabled = !busy) { run { b -> onSticker(b) } } else null,
            ), Modifier.padding(horizontal = 12.dp))
            Button(enabled = !busy, onClick = { run { b -> saved = listOf(withContext(Dispatchers.IO) { CutOut.save(ctx, b, name, format, CutPrefs.album) }); onSaved() } },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { Text(if (busy) "Einen Moment …" else "Speichern") }
        }
    }
    if (albums) AlbumPick(CutPrefs.album, { albums = false }) { CutPrefs.album = it }
}

/** Which album of the folder „Bilder“ it goes to; also a new one. */
@Composable
internal fun AlbumPick(now: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    var fresh by remember { mutableStateOf(false) }; var text by remember { mutableStateOf("") }
    val there by produceState(listOf(ToolFiles.EDITED)) {
        value = withContext(Dispatchers.IO) {
            val own = if (Gallery.hasPermission(ctx)) runCatching { Gallery.load(ctx).map { it.relPath.trim('/').split('/') }.filter { it.size == 2 && it[0] == "Pictures" }.map { it[1] }.distinct().sorted() }.getOrDefault(emptyList()) else emptyList()
            (listOf(ToolFiles.EDITED) + own.filter { it != ToolFiles.EDITED && it != Stickers.ALBUM } + now).distinct()
        }
    }
    if (!fresh) ChoiceSheet("Album", there.map { Choice(it, it, Icons.Rounded.PhotoAlbum) }, now, onDismiss, listOf(ChoiceAction("Neues Album …", Icons.Rounded.Add) { fresh = true })) { onPick(it) }
    else AlertDialog(onDismissRequest = onDismiss, title = { Text("Neues Album") },
        text = { OutlinedTextField(text, { text = it.take(40) }, label = { Text("Name") }, singleLine = true) },
        confirmButton = { DialogButtons(Act("Anlegen", enabled = text.isNotBlank()) { onPick(SafeName.of(text.trim(), ToolFiles.EDITED)); onDismiss() }, Act("Abbrechen") { onDismiss() }) })
}
