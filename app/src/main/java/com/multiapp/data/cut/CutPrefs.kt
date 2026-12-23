package com.multiapp.data.cut

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The last choices of the cut-out tools: they are taken again next time (pick 15B). On this phone only. */
object CutPrefs {
    private var ctx: Context? = null
    private val p get() = ctx!!.getSharedPreferences("cut", Context.MODE_PRIVATE)
    fun load(c: Context) {
        if (ctx != null) return
        ctx = c.applicationContext
        under = p.getInt("under", 0); loupe = p.getBoolean("loupe", true); size = p.getInt("size", 34); hard = p.getInt("hard", 70); similar = p.getInt("similar", 25)
        fine = p.getBoolean("fine", false); exact = p.getBoolean("exact", false); format = p.getInt("format", 0); trim = p.getBoolean("trim", true); side = p.getInt("side", 0)
        album = p.getString("album", null)?.ifBlank { null } ?: com.multiapp.data.ToolFiles.EDITED
    }
    private fun put(k: String, v: Any) { p.edit().apply { when (v) { is Int -> putInt(k, v); is Boolean -> putBoolean(k, v); else -> putString(k, v.toString()) } }.apply() }

    private var underS by mutableStateOf(0); var under: Int get() = underS; set(v) { underS = v; put("under", v) }
    private var loupeS by mutableStateOf(true); var loupe: Boolean get() = loupeS; set(v) { loupeS = v; put("loupe", v) }
    private var sizeS by mutableStateOf(34); var size: Int get() = sizeS; set(v) { sizeS = v; put("size", v) }
    private var hardS by mutableStateOf(70); var hard: Int get() = hardS; set(v) { hardS = v; put("hard", v) }
    private var similarS by mutableStateOf(25); var similar: Int get() = similarS; set(v) { similarS = v; put("similar", v) }
    private var fineS by mutableStateOf(false); var fine: Boolean get() = fineS; set(v) { fineS = v; put("fine", v) }
    /** „Genauer antippen“ with [TapModel] */
    private var exactS by mutableStateOf(false); var exact: Boolean get() = exactS; set(v) { exactS = v; put("exact", v) }
    /** 0 PNG, 1 WebP, 2 JPG */
    private var formatS by mutableStateOf(0); var format: Int get() = formatS; set(v) { formatS = v; put("format", v) }
    private var trimS by mutableStateOf(true); var trim: Boolean get() = trimS; set(v) { trimS = v; put("trim", v) }
    /** 0 Original, 1 1080, 2 512 */
    private var sideS by mutableStateOf(0); var side: Int get() = sideS; set(v) { sideS = v; put("side", v) }
    private var albumS by mutableStateOf("Bearbeitet"); var album: String get() = albumS; set(v) { albumS = v; put("album", v) }
}
