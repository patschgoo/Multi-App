package com.multiapp.data

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.multiapp.ui.anz
import com.multiapp.ui.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Taking files into the Tresor (second check 3A+B). Runs on its own, not tied to the page: locking the app or leaving
 * the page doesn't cut it off, and the Tresor stays open until it is done. Every file is entered in the list right
 * away; only a file that is safely in there may lose its source.
 */
object SafeImport {
    class Src(val uri: Uri?, val file: File?)
    /** what is going on, null = nothing */
    var busy by mutableStateOf<String?>(null)
        private set
    /** went in, their originals are still outside: the page asks whether they go */
    var inside by mutableStateOf<List<Pair<Src, Safe.Item>>>(emptyList())
    /** didn't make it; nothing of them was deleted */
    var failed by mutableStateOf<List<Src>>(emptyList())
        private set
    var why by mutableStateOf("")
        private set
    /** the failed ones are Multi-App's own files (photo, scan, shared in) */
    var failedCopies = false
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private class Job(val list: List<Src>, val copies: Boolean)
    private val queue = ArrayDeque<Job>()

    /** [copies]: files Multi-App made itself for the Tresor (scan, own camera, shared in); they go once they are inside. Main thread. */
    fun start(ctx: Context, list: List<Src>, copies: Boolean = false) {
        if (list.isEmpty()) return
        queue.addLast(Job(list, copies))
        if (busy == null) run(ctx.applicationContext)
    }

    fun retry(ctx: Context) { val l = failed; failed = emptyList(); start(ctx, l, failedCopies) }

    /** The person gives up on the failed ones. Own copies stay a while under Download, so a photo or scan is never lost. */
    fun dismissFailed(ctx: Context) {
        val l = failed; failed = emptyList()
        if (!failedCopies) return
        val app = ctx.applicationContext
        scope.launch {
            val n = withContext(Dispatchers.IO) {
                l.count { s -> s.file?.takeIf { it.isFile }?.let { f -> runCatching {
                    ArchiveOps.downloads.mkdirs()
                    val to = ArchiveOps.uniqueFile(ArchiveOps.downloads, f.name)
                    f.copyTo(to); f.delete()
                    android.media.MediaScannerConnection.scanFile(app, arrayOf(to.path), null, null)
                }.isSuccess } == true }
            }
            if (n > 0) toast(app, "${anz(n, "Datei")} liegen unverschlüsselt in Download")
        }
    }

    private fun run(app: Context) {
        busy = "Wird verschlüsselt …"
        Safe.hold()
        scope.launch {
            try {
                while (true) {
                    val job = queue.removeFirstOrNull() ?: break
                    val ok = mutableListOf<Pair<Src, Safe.Item>>()
                    val bad = mutableListOf<Src>()
                    job.list.forEachIndexed { i, s ->
                        if (job.list.size > 1) busy = "Wird verschlüsselt … ${i + 1} von ${job.list.size}"
                        val r = withContext(Dispatchers.IO) { runCatching { read(app, s) } }
                        val item = r.getOrNull()
                        // into the list and written down at once; only then it counts as inside
                        val saved = item != null && run {
                            Safe.items.add(item)
                            val w = withContext(Dispatchers.IO) { runCatching { Safe.commit(app) } }
                            w.onFailure { why = ErrorText.of(it); Safe.items.remove(item) }.isSuccess
                        }
                        if (saved) ok += s to item!! else { bad += s; r.exceptionOrNull()?.let { why = ErrorText.of(it) } }
                    }
                    if (job.copies) withContext(Dispatchers.IO) {
                        ok.forEach { (s, _) -> s.file?.let { f -> runCatching { f.delete(); f.parentFile?.takeIf { d -> d.list().isNullOrEmpty() }?.delete() } } }
                    } else inside = inside + ok
                    if (bad.isNotEmpty()) { failed = bad; failedCopies = job.copies }
                    else if (job.copies && ok.isNotEmpty()) toast(app, "${anz(ok.size, "Datei")} im Tresor")
                }
            } finally {
                busy = null
                Safe.release(app)
            }
        }
    }

    private fun read(ctx: Context, s: Src): Safe.Item {
        if (s.uri != null) {
            val name = ToolFiles.displayName(ctx, s.uri)
            return (ctx.contentResolver.openInputStream(s.uri) ?: error("nicht lesbar")).use { Safe.add(ctx, name, ToolFiles.mime(ctx, s.uri, name), it) }
        }
        val f = s.file ?: error("nicht lesbar")
        val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "application/octet-stream"
        val item = f.inputStream().use { Safe.add(ctx, f.name, mime, it) }
        if (item.size != f.length()) { Safe.drop(ctx, item.id); error("Die Datei hat sich währenddessen geändert") }
        return item
    }
}
