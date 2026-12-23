package com.multiapp.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.multiapp.data.cut.CutBitmaps
import com.multiapp.data.cut.Cutter
import com.multiapp.data.cut.MaskOps
import com.multiapp.ui.Act
import com.multiapp.ui.SymbolRow
import com.multiapp.ui.rs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A thing held in the Galerie: [cut] = it alone, [glow] = as large as the photo, with a light edge, to lie over it. */
internal class Lifted(val cut: Bitmap, val glow: Bitmap) {
    companion object {
        /** [x], [y] = the finger as shares of the photo. Background thread. */
        fun of(ctx: Context, photo: Bitmap, x: Float, y: Float): Lifted? {
            val b = CutBitmaps.scaled(photo, 1600).let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }
            val m = Cutter.tap(ctx, b, (x * (b.width - 1)).toInt(), (y * (b.height - 1)).toInt()) ?: return null
            if (m.share() < .0005f) return null
            val px = CutBitmaps.pixels(b); val e = MaskOps.edges(m, 12, 0); MaskOps.defringe(px, e)
            val c = CutBitmaps.cut(Bitmap.createBitmap(px, b.width, b.height, Bitmap.Config.ARGB_8888), e)
            val g = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888); val off = IntArray(2)
            val edge = c.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(maxOf(b.width, b.height) / 140f, BlurMaskFilter.Blur.SOLID) }, off)
            Canvas(g).apply { drawBitmap(edge, off[0].toFloat(), off[1].toFloat(), Paint().apply { color = -1 }); drawBitmap(c, 0f, 0f, null) }
            return Lifted(CutBitmaps.trim(c), g)
        }
    }
}

@Composable
internal fun LiftedBar(l: Lifted, name: String, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    Surface(modifier.width(300.dp), shape = rs(24), color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 1f), shadowElevation = 6.dp) {
        Row(Modifier.padding(6.dp)) {
            SymbolRow(listOf(
                Act("Kopieren", Icons.Rounded.ContentCopy) { scope.launch { val u = withContext(Dispatchers.IO) { CutOut.temp(ctx, l.cut, name + "_frei", 0) }; CutOut.copy(ctx, u); onDone() } },
                Act("Teilen", Icons.Rounded.Share) { scope.launch { val u = withContext(Dispatchers.IO) { CutOut.temp(ctx, l.cut, name + "_frei", 0) }; CutOut.share(ctx, u, "image/png"); onDone() } },
                Act("Als Sticker", StickerIcon) { CutStudio.sticker(l.cut, name); onDone() },
            ))
        }
    }
}
