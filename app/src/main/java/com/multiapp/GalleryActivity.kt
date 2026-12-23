package com.multiapp

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.multiapp.data.Gallery
import com.multiapp.data.Media
import com.multiapp.data.Store
import com.multiapp.screens.GalleryPicker
import com.multiapp.screens.GalleryViewer
import com.multiapp.screens.PhotoEditor
import com.multiapp.screens.VideoTrimmer
import com.multiapp.screens.rememberGalleryRunner
import com.multiapp.ui.MultiTheme
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Galerie for other apps: the camera's „review“ after taking a photo, opening a photo or video from any app,
 * editing for another app, and choosing photos (PICK / GET_CONTENT). Everything else opens the Galerie area in the app.
 */
class GalleryActivity : ComponentActivity() {
    override fun attachBaseContext(base: android.content.Context) { super.attachBaseContext(base); com.multiapp.data.Tr.dress(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Store.load(this)
        val i = intent
        val action = i.action.orEmpty()
        val type = (i.type ?: i.data?.let { runCatching { contentResolver.getType(it) }.getOrNull() }).orEmpty()
        val picking = action == Intent.ACTION_PICK || action == Intent.ACTION_GET_CONTENT
        val folderView = action == Intent.ACTION_VIEW && type.startsWith("vnd.android.cursor.dir")
        if (action == Intent.ACTION_MAIN || folderView || (!picking && i.data == null && i.clipData == null)) {
            startActivity(com.multiapp.data.AreaWin.intent(this, "GALERIE"))
            finish(); return
        }
        // whole app locked: only the photo that was handed over, no folder, no editing or deleting (second check 16B)
        com.multiapp.data.AppLock.load(this)
        val locked = com.multiapp.data.AppLock.blocks(notes = false)
        val secure = action == MediaStore.ACTION_REVIEW_SECURE
        // Opened from the lock screen by the camera: shown over it, only the photos just taken
        if (secure) setShowWhenLocked(true)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
        setContent {
            MultiTheme {
                // albums look as in Galerie › Alben (its own Kachel-Stil, picked 8A)
                Surface(Modifier.fillMaxSize(), color = if (picking) androidx.compose.material3.MaterialTheme.colorScheme.background else Color.Black) {
                    com.multiapp.ui.InPart(com.multiapp.data.TilePart.ALBUMS) {
                        when {
                            picking -> GalleryPicker(
                                videos = when { type.startsWith("video") || type.endsWith("/video") -> true; type.startsWith("image") || type.endsWith("/image") -> false; else -> null },
                                multiple = i.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false),
                                onCancel = { setResult(RESULT_CANCELED); finish() },
                            ) { picked -> answerPick(picked) }
                            action == Intent.ACTION_EDIT -> EditFlow(i)
                            else -> ViewFlow(i, secure || locked)
                        }
                    }
                    // „Als GIF“ and the other video tools open here as well
                    if (!secure && !locked) {
                        com.multiapp.screens.VideoStudioHost(); com.multiapp.screens.CutStudioHost()
                        // the choosers they open
                        com.multiapp.screens.PickerHost()
                    }
                }
            }
        }
    }

    override fun onStop() { super.onStop(); Store.flush() }

    private fun answerPick(picked: List<Media>) {
        if (picked.isEmpty()) { setResult(RESULT_CANCELED); finish(); return }
        val out = Intent().setData(picked[0].uri)
        out.clipData = ClipData.newRawUri(null, picked[0].uri).apply { picked.drop(1).forEach { addItem(ClipData.Item(it.uri)) } }
        out.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        setResult(RESULT_OK, out)
        finish()
    }

    /** All uris the intent carries (data first, then the clip). */
    private fun uris(i: Intent): List<Uri> {
        val l = ArrayList<Uri>()
        i.data?.let { l += it }
        i.clipData?.let { c -> for (k in 0 until c.itemCount) c.getItemAt(k).uri?.let { if (it !in l) l += it } }
        // old file:// paths are not taken from other apps (they could point into Multi-App's own files)
        return l.filter { it.scheme == "content" }
    }

    /** The photo or video behind [u]: from MediaStore when it is one of the phone's own, else what the other app tells. */
    private fun describe(u: Uri, all: List<Media>?, fallbackType: String?): Media {
        if (u.authority == MediaStore.AUTHORITY) u.lastPathSegment?.toLongOrNull()?.let { id -> all?.firstOrNull { it.id == id }?.let { return it } }
        if (u.scheme == "file") u.path?.let { p -> all?.firstOrNull { it.path == p }?.let { return it } }
        var name = u.lastPathSegment?.substringAfterLast('/') ?: "Datei"
        var size = 0L
        runCatching {
            contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) { c.getString(0)?.let { name = it }; size = c.getLong(1) }
            }
        }
        val mime = runCatching { contentResolver.getType(u) }.getOrNull() ?: fallbackType ?: "image/*"
        return Media(-1, u, if (u.scheme == "file") u.path.orEmpty() else "", name, mime.startsWith("video"), 0, size, 0, 0, 0, -1, "", "", mime)
    }

    @Composable
    private fun ViewFlow(i: Intent, secure: Boolean) {
        var state by remember { mutableStateOf<Pair<List<Media>, Int>?>(null) }
        var editing by remember { mutableStateOf<Media?>(null) }
        val runner = rememberGalleryRunner()
        LaunchedEffect(Unit) {
            state = withContext(Dispatchers.IO) {
                val list = uris(i)
                val all = if (Gallery.hasPermission(this@GalleryActivity)) runCatching { Gallery.load(this@GalleryActivity) }.getOrNull() else null
                val given = list.map { describe(it, all, i.type) }
                val first = given.firstOrNull()
                // One of the phone's photos (e.g. just taken): swipe through its folder, newest first
                if (!secure && given.size == 1 && first != null && first.id >= 0 && all != null) {
                    val folder = all.filter { it.bucketId == first.bucketId }
                    folder to folder.indexOfFirst { it.id == first.id }.coerceAtLeast(0)
                } else given to 0
            }
        }
        val s = state
        if (s == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White) }; return }
        if (s.first.isEmpty()) { LaunchedEffect(Unit) { toast(this@GalleryActivity, "Nicht unterstützte Medien"); finish() }; return }
        GalleryViewer(s.first, s.second, secure = secure,
            onEdit = if (secure) null else { m -> editing = m },
            onTrash = if (secure) null else { m ->
                runner.run("trash", { Gallery.trash(this@GalleryActivity, listOf(m)) }) { d ->
                    if (d.ok > 0) {
                        toast(this@GalleryActivity, "Element in den Papierkorb verschoben.")
                        val l = s.first - m
                        if (l.isEmpty()) finish() else state = l to s.first.indexOf(m).coerceAtMost(l.lastIndex)
                    }
                }
            },
        ) { finish() }
        editing?.let { m ->
            if (m.video) { if (m.id >= 0 && m.duration > 0) VideoTrimmer(m) { editing = null } else { LaunchedEffect(m) { toast(this@GalleryActivity, "Dieses Video kann hier nicht geschnitten werden"); editing = null } } }
            else PhotoEditor(m, m.uri) { editing = null }
        }
    }

    @Composable
    private fun EditFlow(i: Intent) {
        var m by remember { mutableStateOf<Media?>(null) }
        LaunchedEffect(Unit) {
            m = withContext(Dispatchers.IO) {
                val all = if (Gallery.hasPermission(this@GalleryActivity)) runCatching { Gallery.load(this@GalleryActivity) }.getOrNull() else null
                i.data?.takeIf { it.scheme == "content" }?.let { describe(it, all, i.type) }
            }
            if (m == null) { toast(this@GalleryActivity, "Fehler beim Bearbeiten dieses Elements"); finish() }
        }
        val media = m ?: return
        @Suppress("DEPRECATION")
        val asked: Uri? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(MediaStore.EXTRA_OUTPUT, Uri::class.java) else i.getParcelableExtra(MediaStore.EXTRA_OUTPUT)
        // Another app may only name a save target of its own: never Multi-App's own files, never a file:// path.
        val output = asked?.takeIf { it.scheme == "content" && !(it.authority.orEmpty().startsWith(packageName)) }
        if (asked != null && output == null) LaunchedEffect(asked) { toast(this@GalleryActivity, "Dieses Speicherziel ist nicht erlaubt. Es wird als Kopie im Album „Bearbeitet“ gespeichert.") }
        PhotoEditor(media.takeIf { it.id >= 0 }, media.uri, target = output) { saved ->
            if (saved != null) setResult(RESULT_OK, Intent().setData(saved).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) else setResult(RESULT_CANCELED)
            finish()
        }
    }
}
