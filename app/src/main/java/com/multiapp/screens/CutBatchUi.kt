package com.multiapp.screens

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.multiapp.data.ImageOps
import com.multiapp.data.ToolFiles
import com.multiapp.data.cut.CutBitmaps
import com.multiapp.data.cut.CutDoc
import com.multiapp.data.cut.CutPrefs
import com.multiapp.data.cut.Cutter
import com.multiapp.data.cut.FineModel
import com.multiapp.data.cut.Mask
import com.multiapp.data.cut.MaskOps
import com.multiapp.ui.Act
import com.multiapp.ui.DialogButtons
import com.multiapp.ui.anz
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** One photo of a batch (pick 16A). */
class BatchItem(val file: File) {
    val name = file.name.substringBeforeLast('.').ifBlank { "Bild" }
    /** the cut-out as the grid shows it, before that the photo */
    var look by mutableStateOf<Bitmap?>(null)
    /** null = not done yet, true = looks right, false = better have a look */
    var sure by mutableStateOf<Boolean?>(null)
    internal var mask: ByteArray? = null; internal var w = 0; internal var h = 0
    internal var soft = 12; internal var grow = 0; internal var fringe = true
    /** touched up by hand: its own working folder */
    internal var doc: File? = null

    internal fun done(d: CutDoc) {
        mask = d.mask.pack(); w = d.w; h = d.h; soft = d.soft; grow = d.grow; fringe = d.fringe; doc = d.dir; sure = true
        look = CutBitmaps.scaled(CutBitmaps.cut(d.src, MaskOps.edges(d.mask, d.soft, d.grow)), 500)
    }

    /** Finds the subject and tells whether the result can be trusted. Background thread. */
    internal fun run(ctx: Context) {
        val b = ImageOps.decode(file, 1400)
        val old = CutBitmaps.alpha(b)
        val m = old ?: Cutter.subject(ctx, b, CutPrefs.fine && FineModel.ready(ctx))
        val s = m.share()
        val cut = CutBitmaps.scaled(CutBitmaps.cut(b, if (s < .004f) Mask.full(b.width, b.height) else MaskOps.edges(m, soft, grow)), 500)
        w = m.w; h = m.h; mask = (if (s < .004f) Mask.full(m.w, m.h) else m).pack()
        look = cut; sure = old != null || trusted(m, s)
    }

    /** Many half-kept places, almost nothing or almost everything: better look at it. */
    private fun trusted(m: Mask, share: Float): Boolean {
        if (share < .015f || share > .93f) return false
        var half = 0; var full = 0
        for (v in m.a) { val x = v.toInt() and 255; if (x > 220) full++ else if (x > 50) half++ }
        return half < full * .16f
    }

    /** The finished picture in full size. Background thread. */
    internal fun result(ctx: Context): Bitmap {
        doc?.let { d -> CutDoc.open(d)?.let { return CutBitmaps.trimIf(it.result()) } }
        val d = CutDoc.create(ctx, file, name)
        Mask.unpack(w, h, mask!!).let { MaskOps.resize(it, d.w, d.h) }.a.copyInto(d.mask.a)
        return CutBitmaps.trimIf(d.result()).also { d.dir.deleteRecursively() }
    }
}

private fun CutBitmaps.trimIf(b: Bitmap) = if (CutPrefs.trim) trim(b) else b

@Composable
internal fun BatchPage(j: CutStudio.Job) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var ask by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf<List<ToolFiles.Saved>>(emptyList()) }
    val list = j.batch; val ready = list.count { it.sure != null }
    val leave = { if (saved.isEmpty()) ask = true else CutStudio.close() }
    BackHandler { leave() }
    LaunchedEffect(list) {
        for (it in list) if (it.sure == null) withContext(Dispatchers.Default) {
            if (it.look == null) runCatching { it.look = ImageOps.decode(it.file, 500) }
            runCatching { it.run(ctx) }.onFailure { _ -> it.sure = false }
        }
    }
    Column(Modifier.fillMaxSize()) {
        CutBar("${anz(list.size, "Bild")} freistellen", { leave() })
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(list) { b ->
                Box(Modifier.fillMaxWidth().height(170.dp).clip(rs(18)).background(Color(0xFF33333B)).clickable(enabled = b.sure != null && b.mask != null) {
                    j.busy = "Bild wird geöffnet …"
                    scope.launch {
                        val d = withContext(Dispatchers.IO) { runCatching {
                            b.doc?.let { CutDoc.open(it) } ?: CutDoc.create(ctx, b.file, b.name).also { d -> MaskOps.resize(Mask.unpack(b.w, b.h, b.mask!!), d.w, d.h).a.copyInto(d.mask.a); d.show() }
                        }.getOrNull() }
                        j.busy = null
                        if (d == null) toast(ctx, "Das Bild konnte nicht gelesen werden") else { j.fixing = b; j.doc = d; j.step = CutStudio.Step.CUT }
                    }
                }, contentAlignment = Alignment.Center) {
                    b.look?.let { Image(it.asImageBitmap(), b.name, Modifier.fillMaxSize().padding(6.dp), contentScale = ContentScale.Fit) }
                    when (b.sure) {
                        null -> CircularProgressIndicator(Modifier.height(28.dp), color = Color.White)
                        true -> Icon(Icons.Rounded.CheckCircle, "Fertig", Modifier.align(Alignment.TopEnd).padding(8.dp).clip(rs(12)).background(com.multiapp.ui.Status.GUT.bg()), tint = com.multiapp.ui.Status.GUT.fg())
                        false -> Text("Prüfen", Modifier.align(Alignment.TopEnd).padding(8.dp).clip(rs(12)).background(Color(0xFFF5C542)).padding(horizontal = 9.dp, vertical = 3.dp),
                            color = Color(0xFF1A1B21), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        if (saved.isNotEmpty()) Box(Modifier.padding(12.dp)) { SavedCard(saved) { CutStudio.close() } }
        else {
            Hint(if (ready < list.size) "$ready von ${list.size} fertig …" else "Tippe auf ein Bild, um es nachzubessern.")
            Button(enabled = ready == list.size && list.any { it.mask != null }, onClick = {
                scope.launch {
                    val out = ArrayList<ToolFiles.Saved>(); var failed = 0; val all = list.filter { it.mask != null }
                    all.forEachIndexed { i, b ->
                        j.busy = "Speichern: ${i + 1} von ${all.size}"
                        runCatching { withContext(Dispatchers.IO) { CutOut.save(ctx, b.result(ctx), b.name + "_frei", 0, CutPrefs.album) } }.onSuccess { out += it }.onFailure { failed++ }
                    }
                    j.busy = null; saved = out
                    if (failed > 0) toast(ctx, "${anz(failed, "Bild")} konnten nicht gespeichert werden")
                }
            }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) { Text("${list.count { it.mask != null }} PNG speichern") }
        }
    }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text("Änderungen verwerfen?") }, text = { Text("Die Bilder werden nicht gespeichert.") },
        confirmButton = { DialogButtons(Act("Verwerfen") { ask = false; CutStudio.close() }, Act("Weiter bearbeiten") { ask = false }) })
}
