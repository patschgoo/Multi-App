package com.multiapp.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multiapp.data.Convert
import com.multiapp.data.Note
import com.multiapp.data.ToolFiles
import com.multiapp.data.scan.ScanExport
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The label: QR code with the note's title below, white, ready to print or share. */
internal fun noteLabelBitmap(n: Note): Bitmap {
    val qr = QrPayload.bitmap(Convert.labelText(n), 640)
    val title = if (n.locked) "Notiz" else n.displayTitle
    val out = Bitmap.createBitmap(720, 860, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    c.drawColor(android.graphics.Color.WHITE)
    c.drawBitmap(qr, null, Rect(40, 30, 680, 670), Paint(Paint.FILTER_BITMAP_FLAG))
    qr.recycle()
    val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 46f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    var t = title.replace('\n', ' ').trim()
    while (t.length > 1 && big.measureText(t) > 660) t = t.dropLast(2).trimEnd() + "…"
    c.drawText(t, 360f, 740f, big)
    val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF666666.toInt(); textSize = 28f; textAlign = Paint.Align.CENTER }
    c.drawText("Mit dem QR-Scanner von Multi-App öffnen", 360f, 800f, small)
    return out
}

/** One A4 page with the label about 6 cm wide in the top left corner (cut out, stick on a box or folder). */
private fun labelPdf(ctx: android.content.Context, label: Bitmap, name: String): File {
    val doc = android.graphics.pdf.PdfDocument()
    val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, 1).create())
    val w = 170; val h = w * label.height / label.width
    page.canvas.drawBitmap(label, null, Rect(40, 40, 40 + w, 40 + h), Paint(Paint.FILTER_BITMAP_FLAG))
    // a thin frame to cut along
    page.canvas.drawRect(36f, 36f, 44f + w, 44f + h, Paint().apply { style = Paint.Style.STROKE; strokeWidth = .5f; color = 0xFFBBBBBB.toInt() })
    doc.finishPage(page)
    val f = File(File(ctx.cacheDir, "share").apply { mkdirs() }, com.multiapp.data.SafeName.of(name, "Etikett") + ".pdf")
    f.outputStream().use { doc.writeTo(it) }
    doc.close()
    return f
}

/** Note ⋮ › „Als QR-Etikett“ (picked together 21A): print, share or save; scanning it with Multi-App opens the note. */
@Composable
fun NoteQrLabel(n: Note, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val label = remember(n.id, n.title) { runCatching { noteLabelBitmap(n) }.getOrNull() }
    val name = "Etikett " + (if (n.locked) "Notiz" else n.displayTitle).take(40)
    fun saved(): ToolFiles.Saved? = label?.let { b ->
        runCatching { ToolFiles.save(ctx, true, "QR", "$name.png", "image/png") { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }.getOrNull()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("QR-Etikett") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (label == null) Text("Das Etikett konnte nicht erstellt werden.")
                else Image(label.asImageBitmap(), "QR-Etikett", Modifier.size(220.dp, 263.dp).background(Color.White))
                Text("Auf eine Kiste, einen Ordner oder ans Regal kleben. Der QR-Scanner von Multi-App öffnet dann diese Notiz. Andere Scanner zeigen nur den Titel.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                if (label != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(onClick = {
                        scope.launch {
                            val f = withContext(Dispatchers.IO) { runCatching { labelPdf(ctx, label, name) }.getOrNull() }
                            if (f == null) toast(ctx, "Drucken geht gerade nicht") else ScanExport.print(ctx, f, name)
                        }
                    }, Modifier.weight(1f)) { Icon(Icons.Rounded.Print, null, Modifier.size(18.dp)); Text(" Drucken") }
                    FilledTonalButton(onClick = {
                        scope.launch { val s = withContext(Dispatchers.IO) { saved() }; if (s != null) ToolFiles.share(ctx, listOf(s)) else toast(ctx, "Teilen geht gerade nicht") }
                    }, Modifier.weight(1f)) { Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Text(" Teilen") }
                }
                if (label != null) TextButton(onClick = {
                    scope.launch { val s = withContext(Dispatchers.IO) { saved() }; toast(ctx, if (s != null) "Gespeichert in ${s.where}" else "Speichern fehlgeschlagen") }
                }) { Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Text(" In Bilder speichern") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
    )
}
