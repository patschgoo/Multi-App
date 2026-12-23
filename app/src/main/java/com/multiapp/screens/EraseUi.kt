package com.multiapp.screens

import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.multiapp.data.cut.CutPrefs
import com.multiapp.data.cut.Cutter
import com.multiapp.data.cut.EraseDoc
import com.multiapp.data.cut.Mask
import com.multiapp.data.cut.MaskOps
import com.multiapp.ui.Act
import com.multiapp.ui.DialogButtons
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** „Etwas entfernen“ (pick 10B): paint over it or let „Motiv“ mark it, then it is filled in. */
@Composable
internal fun ErasePage(j: CutStudio.Job, doc: EraseDoc) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val dens = LocalDensity.current
    val view = remember(doc) { BoardView() }
    var tool by remember { mutableIntStateOf(0) }
    var before by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    var save by remember { mutableStateOf(false) }
    var last by remember { mutableStateOf(Offset.Zero) }
    val leave = { if ((doc.changed || doc.marked) && !j.saved) ask = true else CutStudio.close() }
    BackHandler { leave() }
    val radius = with(dens) { CutPrefs.size.dp.toPx() } / 2 / view.scale(doc.w, doc.h)
    val red = remember { Paint(Paint.FILTER_BITMAP_FLAG).apply { color = 0x99E53935.toInt() } }

    fun mark(add: Mask?) {
        if (add == null || add.share() < .0002f) { toast(ctx, "Hier wurde nichts gefunden. Übermale es mit „Markieren“."); return }
        doc.remember(); MaskOps.add(doc.mark, add); doc.show()
    }
    /** Motiv: the main thing at once; a tap marks another one. */
    fun find(run: () -> Mask?) {
        j.busy = "Wird gesucht …"
        scope.launch { val m = withContext(Dispatchers.Default) { runCatching(run).getOrNull() }; j.busy = null; mark(m) }
    }
    fun remove() {
        j.busy = "Wird entfernt …"
        scope.launch {
            val r = withContext(Dispatchers.Default) { runCatching { Cutter.fill(ctx, doc.pic, doc.mark).let { it to EraseDoc.changed(doc.pic, it) } } }
            j.busy = null
            r.onSuccess { (b, m) -> doc.done(b, m); j.saved = false }.onFailure { toast(ctx, "Das hat nicht geklappt. Markiere etwas weniger auf einmal.") }
        }
    }
    fun paint(c: android.graphics.Canvas) {
        doc.version
        val r = view.rect(doc.w, doc.h)
        c.drawBitmap(if (before) doc.first else doc.pic, null, r, CutPaint.smooth)
        if (!before) c.drawBitmap(doc.view, null, r, red)
    }
    Column(Modifier.fillMaxSize()) {
        CutBar("Entfernen", { leave() }, if (doc.marked) "Entfernen" else "Speichern", enabled = doc.marked || doc.changed, onNext = { before = false; if (doc.marked) remove() else save = true }) {
            IconButton(onClick = { doc.undo() }, enabled = doc.canUndo) { Icon(Icons.Rounded.Undo, "Rückgängig") }
            IconButton(onClick = { doc.redo() }, enabled = doc.canRedo) { Icon(Icons.Rounded.Redo, "Wiederholen") }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val brush = tool < 2 && !before
            Board(view, doc.w, doc.h,
                onDown = { p -> last = p; if (brush) { doc.remember(); MaskOps.brush(doc.mark, p.x, p.y, p.x, p.y, radius, 1f, tool == 1); doc.show() } },
                onMove = { p -> if (brush) { MaskOps.brush(doc.mark, last.x, last.y, p.x, p.y, radius, 1f, tool == 1); doc.show() }; last = p },
                onUp = { tap -> if (tool == 2 && tap && !before) { val x = last.x.toInt(); val y = last.y.toInt(); if (x in 0 until doc.w && y in 0 until doc.h) find { Cutter.tap(ctx, doc.pic, x, y) } } },
                onCancel = { if (brush) doc.forget() },
            ) {
                drawIntoCanvas { paint(it.nativeCanvas) }
                if (brush) view.finger?.let { f ->
                    val s = view.scale(doc.w, doc.h)
                    ring(Offset(view.left(doc.w, doc.h) + f.x * s, view.top(doc.w, doc.h) + f.y * s), radius * s)
                    if (CutPrefs.loupe) loupe(view, doc.w, doc.h, radius) { paint(it) }
                }
            }
        }
        Hint(when {
            before -> "So war es vorher"
            doc.marked -> "Rot kommt weg. Tippe oben auf „Entfernen“."
            tool == 2 -> "Tippe auf das, was weg soll"
            doc.changed -> "Entfernt. Du kannst noch mehr übermalen."
            else -> "Übermalen, was weg soll. „Motiv“ markiert es selbst."
        })
        if (tool < 2) SlideRow("Pinsel", CutPrefs.size.toFloat(), 6f..110f, "${CutPrefs.size}") { CutPrefs.size = it.roundToInt() }
        ToolStrip(listOf(CutTool("Markieren", Icons.Rounded.Brush), CutTool("Weniger", Icons.Rounded.AutoFixNormal), CutTool("Motiv", Icons.Rounded.AutoAwesome), CutTool("Vorher", Icons.Rounded.Compare)), if (before) 3 else tool) { i ->
            if (i == 3) before = !before
            else { before = false; val fresh = tool != 2; tool = i; if (i == 2 && fresh && !doc.marked) find { Cutter.subject(ctx, doc.pic) } }
        }
    }
    if (save) SaveSheet(doc.name + "_entfernt", clear = false, make = { m -> doc.result(m) }, onSticker = null, onSaved = { j.saved = true }, onDone = { save = false; CutStudio.close() }) { save = false }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text("Änderungen verwerfen?") }, text = { Text("Die Änderungen werden nicht gespeichert.") },
        confirmButton = { DialogButtons(Act("Verwerfen") { ask = false; CutStudio.close() }, Act("Weiter bearbeiten") { ask = false }) })
}
