package com.multiapp.data.cut

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.multiapp.data.ImageOps
import java.io.File

/**
 * One photo from which things are removed (pick 10B): the picture at working size, the red marking, and what was filled
 * so far. The saved file keeps the photo's own pixels everywhere else.
 */
class EraseDoc private constructor(val file: File, val name: String, val first: Bitmap) {
    val w = first.width; val h = first.height
    var pic by mutableStateOf(first); private set
    val mark = Mask(w, h)
    val view: Bitmap = CutBitmaps.of(mark)
    /** everything that was filled, for the saved picture */
    private val filled = Mask(w, h)
    var version by mutableIntStateOf(0)
    var marked by mutableStateOf(false); private set
    val changed get() = pic !== first

    private class Step(val pic: Bitmap, val mark: ByteArray, val filled: ByteArray)
    private val undo = ArrayDeque<Step>(); private val redo = ArrayDeque<Step>()
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    private fun now() = Step(pic, mark.pack(), filled.pack())
    private fun flags() { canUndo = undo.isNotEmpty(); canRedo = redo.isNotEmpty() }
    private fun set(s: Step) { pic = s.pic; Mask.unpack(w, h, s.mark).a.copyInto(mark.a); Mask.unpack(w, h, s.filled).a.copyInto(filled.a); show() }

    fun remember() {
        undo.addLast(now()); redo.clear()
        // whole pictures are big: only the last few different ones stay
        while (undo.size > 30 || undo.map { it.pic }.distinct().size > 6) undo.removeFirst()
        flags()
    }
    fun forget() { set(undo.removeLastOrNull() ?: return); flags() }
    fun undo() { val s = undo.removeLastOrNull() ?: return; redo.addLast(now()); set(s); flags() }
    fun redo() { val s = redo.removeLastOrNull() ?: return; undo.addLast(now()); set(s); flags() }
    fun show() { CutBitmaps.put(mark, view); marked = mark.a.any { it.toInt() != 0 }; version++ }

    /** Takes over the filled picture; the marking is done with. Main thread. */
    fun done(b: Bitmap, used: Mask) { remember(); MaskOps.add(filled, used); mark.fill(0); pic = b; show() }

    /** The photo in its own size, at most [max] on the long side: only the filled places are new. */
    fun result(max: Int = 0): Bitmap {
        val big = CutBitmaps.scaled(ImageOps.decode(file, KEEP), max).let { if (it.config == Bitmap.Config.ARGB_8888 && it.isMutable) it else it.copy(Bitmap.Config.ARGB_8888, true) }
        val patch = CutBitmaps.cut(pic, filled)
        Canvas(big).drawBitmap(patch, null, RectF(0f, 0f, big.width.toFloat(), big.height.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        patch.recycle()
        return big
    }

    companion object {
        private const val WORK = 2048
        private const val KEEP = 4096

        /** Where [b] is not [a] any more. Background thread. */
        fun changed(a: Bitmap, b: Bitmap): Mask {
            val x = CutBitmaps.pixels(a); val y = CutBitmaps.pixels(b)
            return Mask(a.width, a.height, ByteArray(x.size) { if (x[it] != y[it]) -1 else 0 })
        }

        fun create(f: File, name: String): EraseDoc {
            val b = CutBitmaps.scaled(ImageOps.decode(f, WORK), WORK)
            return EraseDoc(f, name, if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false))
        }
    }
}
