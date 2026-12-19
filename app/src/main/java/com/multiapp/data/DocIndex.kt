package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.multiapp.data.formats.Office
import com.multiapp.data.formats.Sheets
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Full-text search for Dokumente: the text of every PDF, Word, sheet, slide and text file is kept in a small index in the
 * app's own storage (filesDir/docindex), built in the background and refreshed while charging. Nothing leaves the phone.
 * Parts (PDF pages, sheets, slides) are separated by a form feed, followed by the part's name on its own line.
 */
object DocIndex {
    data class Hit(val file: File, val snippet: String, val start: Int, val len: Int, val where: String)

    var building by mutableStateOf(false)
        private set
    var done by mutableIntStateOf(0)
        private set
    var total by mutableIntStateOf(0)
        private set
    private const val MAX_TEXT = 400_000
    private const val WORK = "docindex"

    private fun dir(ctx: Context) = File(ctx.filesDir, "docindex").apply { mkdirs() }
    private fun key(f: File) = MessageDigest.getInstance("SHA-1").digest(f.absolutePath.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    private fun entry(ctx: Context, f: File) = File(dir(ctx), key(f) + ".txt")

    /** Indexes new and changed documents and drops ones that are gone. Blocking. */
    fun update(ctx: Context, files: List<File>) {
        if (building) return
        building = true
        try {
            val d = dir(ctx)
            val wanted = files.associateBy { key(it) + ".txt" }
            d.listFiles()?.forEach { if (it.name !in wanted) it.delete() }
            val todo = files.filter { f ->
                val e = File(d, key(f) + ".txt")
                !e.isFile || e.bufferedReader().use { it.readLine() } != head(f)
            }
            total = todo.size; done = 0
            todo.forEach { f ->
                val text = runCatching { extract(ctx, f) }.getOrNull() ?: ""
                runCatching { File(d, key(f) + ".txt").writeText(head(f) + "\n" + text.take(MAX_TEXT)) }
                done++
            }
        } finally { building = false }
    }

    private fun head(f: File) = "${f.absolutePath}\t${f.length()}\t${f.lastModified()}"

    /** The document's text; parts separated by "\u000C<name>\n". */
    fun extract(ctx: Context, f: File): String {
        val e = f.extension.lowercase()
        if (f.length() == 0L) return ""
        return when (e) {
            "txt", "md", "csv" -> if (f.length() < 5_000_000) TextCodec.decode(f.readBytes()).text else ""
            "pdf" -> pdf(ctx, f)
            "xlsx", "ods" -> Sheets.open(f).joinToString("") { s -> "\u000C${s.name}\n" + s.rows.joinToString("\n") { it.joinToString("\t") } }
            "docx", "odt", "rtf" -> Office.open(f).use { b -> b.chapters.indices.joinToString("\n") { i -> html(b.resource("ch$i.html")) } }
            "pptx", "odp" -> Office.open(f).use { b -> b.chapters.mapIndexed { i, c -> "\u000CFolie ${i + 1}\n" + html(b.resource(c.path)) }.joinToString("") }
            else -> ""
        }
    }

    private fun html(b: ByteArray?): String = b?.toString(Charsets.UTF_8).orEmpty()
        .replace(Regex("(?is)<(script|style|head)[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?i)<(br|/p|/h\\d|/li|/tr)[^>]*>"), "\n")
        .replace(Regex("<[^>]+>"), " ")
        .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&emsp;", " ")
        .replace(Regex("[ \\t]+"), " ").replace(Regex("\\n\\s*\\n+"), "\n")

    private fun pdf(ctx: Context, f: File): String {
        if (f.length() > 60L * 1024 * 1024) return ""
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(ctx.applicationContext)
        return com.tom_roush.pdfbox.pdmodel.PDDocument.load(f).use { doc ->
            val strip = com.tom_roush.pdfbox.text.PDFTextStripper()
            val sb = StringBuilder()
            val n = minOf(doc.numberOfPages, 400)
            for (p in 1..n) {
                strip.startPage = p; strip.endPage = p
                sb.append("\u000CSeite ").append(p).append('\n').append(runCatching { strip.getText(doc) }.getOrDefault(""))
                if (sb.length > MAX_TEXT) break
            }
            sb.toString()
        }
    }

    /** Searches every indexed document; up to 3 hits per file, best (most hits) first. */
    fun search(ctx: Context, q: String, limit: Int = 200): List<Hit> {
        val query = q.trim()
        if (query.length < 2) return emptyList()
        val rx = Regex(Regex.escape(query), RegexOption.IGNORE_CASE)
        val out = mutableListOf<Pair<Int, List<Hit>>>()
        dir(ctx).listFiles()?.forEach { e ->
            val all = runCatching { e.readText() }.getOrNull() ?: return@forEach
            val nl = all.indexOf('\n')
            if (nl < 0) return@forEach
            val path = all.substring(0, nl).substringBefore('\t')
            val f = File(path)
            if (!f.isFile) return@forEach
            val text = all.substring(nl + 1)
            val ms = rx.findAll(text).take(50).toList()
            if (ms.isEmpty()) return@forEach
            val hits = ms.take(3).map { m -> hit(f, text, m.range.first, m.value.length) }
            out += ms.size to hits
        }
        return out.sortedByDescending { it.first }.flatMap { it.second }.take(limit)
    }

    private fun hit(f: File, text: String, at: Int, len: Int): Hit {
        val partStart = text.lastIndexOf('\u000C', at)
        val part = if (partStart >= 0) text.substring(partStart + 1, text.indexOf('\n', partStart).let { if (it < 0) text.length else it }) else null
        val bodyStart = if (partStart >= 0) text.indexOf('\n', partStart) + 1 else 0
        val line = text.substring(bodyStart, at).count { it == '\n' } + 1
        val where = when (Docs.type(f)) {
            Docs.Type.PDF -> part ?: "Seite 1"
            Docs.Type.SHEET -> if (part != null) "Blatt „$part“ · Zeile $line" else "Zeile $line"
            Docs.Type.SLIDES -> part ?: "Folie 1"
            else -> "Zeile $line"
        }
        val from = maxOf(bodyStart, at - 50).let { s -> text.lastIndexOf('\n', at).let { if (it >= s) it + 1 else s } }
        val to = minOf(text.length, at + len + 70).let { end -> text.indexOf('\n', at + len).let { if (it in 0 until end) it else end } }
        val raw = text.substring(from, to)
        val lead = if (from > bodyStart && text[from - 1] != '\n') "… " else ""
        val snippet = lead + raw.replace('\t', ' ') + if (to < text.length && text[to] != '\n') " …" else ""
        return Hit(f, snippet, lead.length + (at - from), len, where)
    }

    /** Short start of the text (for little page pictures of Word and text files). */
    fun preview(ctx: Context, f: File, chars: Int = 400): String? {
        val e = entry(ctx, f)
        if (e.isFile) return runCatching { e.bufferedReader().use { r -> r.readLine(); val buf = CharArray(chars + 40); val n = r.read(buf); if (n > 0) String(buf, 0, n) else "" } }
            .getOrNull()?.replace(Regex("\u000C[^\n]*\n"), "")?.take(chars)
        if (f.extension.lowercase() in setOf("txt", "md", "csv") && f.length() < 2_000_000)
            return runCatching { TextCodec.decode(f.readBytes()).text.take(chars) }.getOrNull()
        return null
    }

    fun clear(ctx: Context) { dir(ctx).listFiles()?.forEach { it.delete() } }

    /** Keeps the index fresh while the phone charges (every 12 hours at most). */
    fun schedule(ctx: Context) {
        runCatching {
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DocIndexWorker>(12, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiresCharging(true).build()).build())
        }
    }
}

class DocIndexWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!FileOps.hasAccess()) return Result.success()
        runCatching { DocIndex.update(applicationContext, CatQuery.files(applicationContext, Cat.DOCS, limit = 5000)) }
        return Result.success()
    }
}
