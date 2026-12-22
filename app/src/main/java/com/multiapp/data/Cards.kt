package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * A loyalty card, library card or ticket (long-run 16A), or a private card in the Tresor (16B).
 * [code] is what the bar or QR code says, [format] its kind (zxing-cpp's name); without a code it is just a number to show.
 * [pics]: ids of its pictures in the Tresor (front, back), only for private cards.
 */
data class Card(
    val id: Long, val name: String, val code: String, val format: String, val color: Int = 0, val note: String = "",
    val pics: List<Long> = emptyList(), val used: Long = 0,
) {
    fun json(): JSONObject = JSONObject().put("id", id).put("n", name).put("c", code).put("f", format).put("k", color).put("t", note).put("u", used)
        .apply { if (pics.isNotEmpty()) put("p", JSONArray(pics)) }

    companion object {
        fun from(o: JSONObject) = Card(o.getLong("id"), o.optString("n"), o.optString("c"), o.optString("f"), o.optInt("k"), o.optString("t"),
            o.optJSONArray("p")?.let { a -> (0 until a.length()).map { a.getLong(it) } }.orEmpty(), o.optLong("u"))
    }
}

/** Werkzeuge › Karten. The private ones live in [SafeSecrets.cards]. */
object Cards {
    const val FILE = "cards.json"
    /** Card colours: dark enough for white writing. */
    val COLORS = listOf(0xFFC2185B, 0xFF0277BD, 0xFF2E7D5B, 0xFFC62828, 0xFFB8500F, 0xFF5E35B1, 0xFF455A64, 0xFF00796B)

    val list = mutableStateListOf<Card>()
    private var loaded = false
    /** the card a widget or the search asked for */
    var openId by mutableStateOf<Long?>(null)

    @Synchronized fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        SideFiles.readArray(File(ctx.filesDir, FILE), "Karten", ctx)?.let { a -> for (i in 0 until a.length()) runCatching { list += Card.from(a.getJSONObject(i)) } }
    }
    fun reload(ctx: Context) { list.clear(); loaded = false; load(ctx) }

    private fun save(ctx: Context) {
        SideFiles.write(File(ctx.filesDir, FILE), JSONArray(list.map { it.json() }).toString())
        runCatching { ExtraWidgets.refresh(ctx, CardWidget::class.java) }
    }

    fun put(ctx: Context, c: Card) {
        load(ctx)
        val v = if (c.id == 0L) c.copy(id = System.nanoTime()) else c
        val i = list.indexOfFirst { it.id == v.id }
        if (i >= 0) list[i] = v else list += v
        save(ctx)
    }
    fun remove(ctx: Context, id: Long) { list.removeAll { it.id == id }; save(ctx) }
    /** The cards shown last come first. */
    fun touch(ctx: Context, id: Long) { list.firstOrNull { it.id == id }?.let { put(ctx, it.copy(used = System.currentTimeMillis())) } }
    fun sorted(): List<Card> = list.sortedWith(compareByDescending<Card> { it.used }.thenBy { it.name.lowercase() })

    /** The kinds of code a card can show, with their word; the first is taken for a typed number. */
    val KINDS = listOf("CODE_128" to "Strichcode", "EAN_13" to "EAN (13 Ziffern)", "QR_CODE" to "QR-Code", "AZTEC" to "Aztec", "PDF_417" to "PDF417", "DATA_MATRIX" to "DataMatrix", "" to "Nur Nummer")

    fun kindName(f: String) = KINDS.firstOrNull { it.first == norm(f) }?.second ?: "Strichcode"

    /** zxing-cpp writes some names without a separator. */
    fun norm(f: String): String {
        val u = f.uppercase().replace("-", "").replace("_", "").replace(" ", "")
        return when {
            u.isEmpty() -> ""
            u.startsWith("QR") || u.startsWith("MICROQR") || u.startsWith("RMQR") -> "QR_CODE"
            u.startsWith("AZTEC") -> "AZTEC"
            u.startsWith("PDF417") || u.contains("PDF417") -> "PDF_417"
            u.startsWith("DATAMATRIX") -> "DATA_MATRIX"
            u.startsWith("EAN13") || u == "ISBN" -> "EAN_13"
            u.startsWith("EAN8") -> "EAN_8"
            u.startsWith("UPCA") -> "UPC_A"
            u.startsWith("UPCE") -> "UPC_E"
            u.startsWith("CODE39") -> "CODE_39"
            u.startsWith("CODE93") -> "CODE_93"
            u.startsWith("CODABAR") -> "CODABAR"
            u.startsWith("ITF") -> "ITF"
            else -> "CODE_128"
        }
    }

    fun square(f: String) = norm(f) in setOf("QR_CODE", "AZTEC", "DATA_MATRIX")

    /** The code as a black and white picture; null when this text can't be written that way (wrong check digit …). Bars become Code 128 then. */
    fun bitmap(code: String, format: String, w: Int = 900, h: Int = 300): Bitmap? {
        if (code.isEmpty() || format.isEmpty()) return null
        fun draw(f: BarcodeFormat): Bitmap? = runCatching {
            val sq = square(f.name)
            val latin = code.all { it.code < 256 }
            val hints = buildMap<EncodeHintType, Any> { put(EncodeHintType.MARGIN, 1); if (sq && !latin) put(EncodeHintType.CHARACTER_SET, "UTF-8") }
            val m = MultiFormatWriter().encode(code, f, if (sq) w else w, if (sq) w else h, hints)
            val px = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
            Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.RGB_565)
        }.getOrNull()
        val f = runCatching { BarcodeFormat.valueOf(norm(format)) }.getOrNull() ?: BarcodeFormat.CODE_128
        // a 12-digit UPC is read as EAN-13 with a leading 0 and the other way round
        return draw(f) ?: (if (f == BarcodeFormat.UPC_A && code.length == 13 && code.startsWith("0")) draw(BarcodeFormat.EAN_13) else null) ?: if (square(format)) null else draw(BarcodeFormat.CODE_128)
    }

    /** The number below the bars in groups that are easy to read out. */
    fun spaced(code: String): String = when {
        code.length > 40 -> ""
        code.all { it.isDigit() } && code.length == 13 -> code.take(1) + " " + code.substring(1, 7) + " " + code.substring(7)
        code.all { it.isDigit() } && code.length > 6 -> code.chunked(4).joinToString(" ")
        else -> code
    }
}
