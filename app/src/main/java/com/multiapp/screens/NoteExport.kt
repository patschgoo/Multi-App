package com.multiapp.screens

import com.multiapp.ui.anz

import android.content.Context
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.DocumentsContract
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.StyleSpan
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.dp
import com.multiapp.data.Note
import com.multiapp.data.NoteVault
import com.multiapp.data.SafeName
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream

/** Font and text size of a note (picked 6C): 0 Standard, 1 Serif, 2 Mono, 3 Hand; size -1 small … 2 very large. */
val NOTE_FONTS = listOf("Standard", "Serif", "Mono", "Handschrift")
val NOTE_SIZES = listOf(-1 to "Klein", 0 to "Normal", 1 to "Groß", 2 to "Sehr groß")

fun noteTextStyle(base: TextStyle, font: Int, size: Int): TextStyle {
    val f = when (size) { -1 -> 0.85f; 1 -> 1.2f; 2 -> 1.45f; else -> 1f }
    return base.copy(
        fontFamily = when (font) { 1 -> FontFamily.Serif; 2 -> FontFamily.Monospace; 3 -> FontFamily.Cursive; else -> base.fontFamily },
        fontSize = if (base.fontSize.isSpecified) base.fontSize * f else base.fontSize,
        lineHeight = if (base.lineHeight.isSpecified) base.lineHeight * f else base.lineHeight,
    )
}

/** „Als Datei speichern“: notes as .txt, .md or PDF into a folder the person picks. */
object NoteExport {
    val FORMATS = listOf("txt" to "Text (.txt)", "md" to "Markdown (.md)", "pdf" to "PDF")

    private fun lines(n: Note, md: Boolean): String =
        if (n.checklist) n.items.filter { it.title.isNotBlank() }.joinToString("\n") { (if (md) (if (it.done) "- [x] " else "- [ ] ") else (if (it.done) "☑ " else "☐ ")) + it.title }
        // .txt and PDF: without the Markdown signs; .md keeps Markdown (the tags of the full formatting go either way)
        else if (md) com.multiapp.data.NoteMarkup.plain(n.body) else com.multiapp.data.NoteMarkup.preview(n.body)

    fun text(n: Note): String = (if (n.title.isNotBlank()) n.title + "\n\n" else "") + lines(n, false)
    fun markdown(n: Note): String = (if (n.title.isNotBlank()) "# " + n.title + "\n\n" else "") + lines(n, true)

    /** A4 pages, title in bold, the note's font; long notes go over several pages. */
    fun pdf(n: Note, out: OutputStream) {
        val w = 595; val h = 842; val margin = 48
        val tf = when (n.font) { 1 -> Typeface.SERIF; 2 -> Typeface.MONOSPACE; 3 -> Typeface.create("cursive", Typeface.NORMAL); else -> Typeface.SANS_SERIF }
        val size = when (n.textSize) { -1 -> 10f; 1 -> 13f; 2 -> 15f; else -> 11.5f }
        val paint = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; color = android.graphics.Color.BLACK }
        val sb = SpannableStringBuilder()
        if (n.title.isNotBlank()) {
            sb.append(n.title)
            sb.setSpan(StyleSpan(Typeface.BOLD), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.setSpan(AbsoluteSizeSpan((size * 1.6f).toInt()), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append("\n\n")
        }
        sb.append(lines(n, false).ifEmpty { " " })
        val width = w - 2 * margin
        val layout = StaticLayout.Builder.obtain(sb, 0, sb.length, paint, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.2f).build()
        val doc = PdfDocument()
        try {
            val contentH = h - 2 * margin
            var line = 0
            var pageNo = 1
            while (line < layout.lineCount) {
                val top = layout.getLineTop(line)
                var last = line
                while (last < layout.lineCount && layout.getLineBottom(last) - top <= contentH) last++
                if (last == line) last = line + 1
                val page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, pageNo).create())
                val c = page.canvas
                c.save()
                c.translate(margin.toFloat(), (margin - top).toFloat())
                c.clipRect(0f, top.toFloat(), width.toFloat(), layout.getLineBottom(last - 1).toFloat())
                layout.draw(c)
                c.restore()
                doc.finishPage(page)
                line = last
                pageNo++
            }
            doc.writeTo(out)
        } finally { doc.close() }
    }

    /** Writes [notes] into the folder [tree] (from the folder picker). Returns how many were saved. Not on the main thread. */
    fun writeAll(ctx: Context, tree: Uri, notes: List<Note>, format: String): Int {
        val dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val mime = when (format) { "pdf" -> "application/pdf"; "md" -> "text/markdown"; else -> "text/plain" }
        var ok = 0
        notes.forEach { n ->
            runCatching {
                val name = SafeName.of(n.displayTitle.take(60), "Notiz") + "." + format
                // some folders refuse text/markdown: fall back to plain text with the same name
                val doc = runCatching { DocumentsContract.createDocument(ctx.contentResolver, dir, mime, name) }.getOrNull()
                    ?: DocumentsContract.createDocument(ctx.contentResolver, dir, if (format == "pdf") mime else "text/plain", name)
                    ?: return@runCatching
                ctx.contentResolver.openOutputStream(doc)?.use { out ->
                    when (format) {
                        "pdf" -> pdf(n, out)
                        "md" -> out.write(markdown(n).toByteArray())
                        else -> out.write(text(n).toByteArray())
                    }
                    ok++
                }
            }
        }
        return ok
    }
}

/**
 * Asks for the format, then the folder, then saves. Locked notes that are not open are left out (they stay private).
 * [notes] are the notes as they are now (for the open note: its current text).
 */
@Composable
fun SaveNotesAsFile(notes: List<Note>, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var format by remember { mutableStateOf("txt") }
    var step by remember { mutableIntStateOf(0) }
    val usable = remember(notes) { notes.filter { !it.locked || NoteVault.isOpen(it.id) }.map { if (it.locked) NoteVault.plain(it) else it } }
    val tree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) { onDone(); return@rememberLauncherForActivityResult }
        scope.launch {
            val n = withContext(Dispatchers.IO) { NoteExport.writeAll(ctx, uri, usable, format) }
            val skipped = notes.size - usable.size
            toast(ctx, when {
                n == 0 -> "Speichern nicht möglich"
                n == 1 -> "Notiz als Datei gespeichert"
                else -> "${anz(n, "Notiz")} als Dateien gespeichert"
            } + if (skipped > 0) " ($skipped gesperrte ausgelassen)" else "")
            onDone()
        }
    }
    if (step == 0) AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (notes.size == 1) "Als Datei speichern" else "${anz(notes.size, "Notiz")} als Dateien speichern") },
        text = {
            Column {
                NoteExport.FORMATS.forEach { (k, l) ->
                    Row(Modifier.fillMaxWidth().clickable { format = k }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(format == k, { format = k })
                        Text(l, Modifier.padding(start = 6.dp))
                    }
                }
                Text("Danach wählst du den Ordner. Jede Notiz wird eine eigene Datei." +
                    if (usable.size < notes.size) " Gesperrte Notizen werden nicht gespeichert." else "",
                    Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (usable.isEmpty()) { toast(ctx, "Gesperrte Notizen werden nicht gespeichert"); onDone() }
                else { step = 1; runCatching { tree.launch(null) }.onFailure { toast(ctx, "Keine Ordnerauswahl auf diesem Handy"); onDone() } }
            }) { Text("Ordner wählen") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Abbrechen") } },
    )
}

/** „Schrift …“ of a note: font and text size. */
@Composable
fun NoteFontDialog(font: Int, size: Int, onDismiss: () -> Unit, onPick: (Int, Int) -> Unit) {
    var f by remember { mutableIntStateOf(font) }
    var s by remember { mutableIntStateOf(size) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schrift") },
        text = {
            Column {
                Text("So sieht deine Notiz aus.", style = noteTextStyle(MaterialTheme.typography.bodyLarge, f, s))
                Text("Schriftart", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge)
                NOTE_FONTS.forEachIndexed { i, l ->
                    Row(Modifier.fillMaxWidth().clickable { f = i }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(f == i, { f = i })
                        Text(l, Modifier.padding(start = 6.dp), style = noteTextStyle(MaterialTheme.typography.bodyLarge, i, 0))
                    }
                }
                Text("Größe", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelLarge)
                NOTE_SIZES.forEach { (k, l) ->
                    Row(Modifier.fillMaxWidth().clickable { s = k }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(s == k, { s = k })
                        Text(l, Modifier.padding(start = 6.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(f, s) }) { Text("Übernehmen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
