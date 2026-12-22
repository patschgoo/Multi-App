package com.multiapp

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.multiapp.data.ArchiveOps
import com.multiapp.data.Reading
import com.multiapp.data.SafeName
import com.multiapp.data.Store
import com.multiapp.screens.viewers.Loading
import com.multiapp.screens.viewers.VK
import com.multiapp.screens.viewers.ViewerHost
import com.multiapp.screens.viewers.Viewers
import com.multiapp.ui.MultiTheme
import java.io.File

/**
 * "Öffnen mit Multi-App" from other apps (mail, browser downloads, chat apps): the file is copied into the cache
 * and shown in the matching built-in viewer, in its own window. Nothing of the app's own data is shown here.
 */
class ViewerActivity : androidx.fragment.app.FragmentActivity() {
    private var file by mutableStateOf<File?>(null)
    private var kind by mutableStateOf<VK?>(null)
    private var progress by mutableStateOf(0f)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Store.load(this)
        Reading.load(this)
        handle(intent)
        setContent {
            MultiTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val f = file
                    val k = kind
                    if (f == null || k == null) Loading(progress = progress.takeIf { it > 0f }, text = "Datei wird geladen …")
                    else ViewerHost(f, k, onClose = { finish() })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // „Video zeigen“ from the notification of a video's sound in the background: just come back (features 7C)
        if (intent.getBooleanExtra(com.multiapp.data.VideoBg.SHOW, false)) return
        handle(intent)
    }

    private fun handle(i: Intent?) {
        @Suppress("DEPRECATION")
        val u: Uri = i?.data ?: (if (i?.action == Intent.ACTION_SEND) i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) else null)
            ?: run { finish(); return }
        file = null; kind = null; progress = 0f
        Thread {
            // A file that really lies on the phone also counts for "Zuletzt geöffnet" (the shown copy is in the cache)
            val real = runCatching { realFile(u) }.getOrNull()
            real?.let { rf -> runOnUiThread { runCatching { com.multiapp.data.Opened.add(this, rf) } } }
            val r = runCatching { copy(u, i?.type).also { com.multiapp.data.EditBack.remember(it, com.multiapp.data.EditBack.Source(u, real)) } }
            runOnUiThread {
                val f = r.getOrNull()
                if (f == null) {
                    android.widget.Toast.makeText(this, "Datei konnte nicht geöffnet werden", android.widget.Toast.LENGTH_SHORT).show()
                    finish(); return@runOnUiThread
                }
                // own viewer, else bytes and checksums (the file came here because the person chose Multi-App)
                val k = Viewers.kind(f, always = true) ?: VK.HEX
                file = f; kind = k
            }
        }.start()
    }

    /** The file on shared storage that [u] stands for, if the sending app tells (file:// or the media DATA column), else null. */
    private fun realFile(u: Uri): File? {
        val path = when (u.scheme) {
            "file" -> u.path
            "content" -> runCatching {
                @Suppress("DEPRECATION")
                contentResolver.query(u, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()
            else -> null
        } ?: return null
        val f = File(path)
        val p = runCatching { f.canonicalPath }.getOrNull() ?: return null
        val own = listOfNotNull(applicationInfo.dataDir, filesDir.parent).map { File(it).canonicalPath }
        return f.takeIf { own.none { o -> p.startsWith(o) } && p.startsWith("/storage/") && it.isFile && it.canRead() }
    }

    /** Copies what [u] points to into cache/opened (never reads the app's own private files). */
    private fun copy(u: Uri, type: String?): File {
        if (u.scheme == "file") {
            val p = File(u.path ?: error("no path")).canonicalPath
            val own = listOfNotNull(applicationInfo.dataDir, filesDir.parent).map { File(it).canonicalPath }
            if (own.any { p.startsWith(it) }) error("private")
        }
        // „Öffnen mit“ inside Multi-App ends here too when Multi-App is chosen: ordinary files and files from an archive are fine
        if (u.scheme == "content" && u.authority == "$packageName.files" && u.pathSegments.firstOrNull() !in setOf("external", "view")) error("own provider")
        var name = SafeName.of(ArchiveOps.displayName(this, u) ?: u.lastPathSegment, "Datei")
        // a name without extension: one from the type (e.g. application/epub+zip → .epub)
        if (!name.contains('.')) android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(type ?: contentResolver.getType(u))?.let { name += ".$it" }
        val dir = File(cacheDir, "opened").apply { mkdirs() }
        // keep the last few, so the cache does not grow
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach { it.deleteRecursively() }
        val sub = File(dir, System.currentTimeMillis().toString()).apply { mkdirs() }
        val out = File(sub, name)
        val total = runCatching { contentResolver.openAssetFileDescriptor(u, "r")?.use { it.length } }.getOrNull() ?: -1L
        contentResolver.openInputStream(u)!!.use { ins ->
            out.outputStream().use { o ->
                val b = ByteArray(1 shl 16)
                var done = 0L
                while (true) {
                    val n = ins.read(b); if (n < 0) break
                    o.write(b, 0, n); done += n
                    if (total > 0) progress = done.toFloat() / total
                }
            }
        }
        return out
    }
}
