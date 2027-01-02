package com.multiapp.data.cut

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.mutableStateListOf
import androidx.core.content.FileProvider
import com.multiapp.data.Gallery
import com.multiapp.data.SideFiles
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A word or an emoji on a sticker: middle ([x], [y]) and [size] (letter height) as shares of the sticker. */
data class StickerText(val text: String, val emoji: Boolean, val x: Float = .5f, val y: Float = .85f, val size: Float = .17f, val turn: Float = 0f,
                       val color: Int = Color.WHITE, val font: Int = 0) {
    fun json(): JSONObject = JSONObject().put("t", text).put("e", emoji).put("x", x.toDouble()).put("y", y.toDouble()).put("s", size.toDouble()).put("r", turn.toDouble()).put("c", color).put("f", font)
    companion object {
        fun from(o: JSONObject) = StickerText(o.optString("t"), o.optBoolean("e"), o.optDouble("x", .5).toFloat(), o.optDouble("y", .85).toFloat(),
            o.optDouble("s", .17).toFloat().coerceIn(.04f, 1.2f), o.optDouble("r", 0.0).toFloat(), o.optInt("c", Color.WHITE), o.optInt("f"))
    }
}

/** How a sticker looks (pick 11A+B+C). [edge] 0..20 = thickness of the outline; [form]: the picture fills a shape instead of being cut out. */
data class StickerLook(val edge: Int = 8, val edgeColor: Int = Color.WHITE, val shadow: Boolean = true, val form: MaskOps.Form? = null,
                       val texts: List<StickerText> = emptyList()) {
    fun json(): JSONObject = JSONObject().put("w", edge).put("c", edgeColor).put("s", shadow).put("f", form?.name ?: "").put("t", JSONArray(texts.map { it.json() }))
    companion object {
        fun from(o: JSONObject?) = if (o == null) StickerLook() else StickerLook(o.optInt("w", 8).coerceIn(0, 20), o.optInt("c", Color.WHITE), o.optBoolean("s", true),
            MaskOps.Form.entries.firstOrNull { it.name == o.optString("f") }, o.optJSONArray("t")?.let { a -> (0 until a.length()).map { StickerText.from(a.getJSONObject(it)) } }.orEmpty())
    }
}

/** One sticker: its cut-out picture stays, so it can be opened and changed later. [moving]: made from a clip, only its file is kept. */
data class Sticker(val id: String, val look: StickerLook = StickerLook(), val emoji: String = "", val moving: Boolean = false) {
    fun json(): JSONObject = JSONObject().put("id", id).put("look", look.json()).put("e", emoji).put("m", moving)
    companion object { fun from(o: JSONObject) = Sticker(o.getString("id"), StickerLook.from(o.optJSONObject("look")), o.optString("e"), o.optBoolean("m")) }
}

/** A pack; still and moving stickers never share one, because WhatsApp does not take that. [ver] goes up with every change, so WhatsApp loads it again. */
data class StickerPack(val id: String, val name: String, val moving: Boolean = false, val ver: Int = 1, val stickers: List<Sticker> = emptyList()) {
    fun json(): JSONObject = JSONObject().put("id", id).put("n", name).put("m", moving).put("v", ver).put("l", JSONArray(stickers.map { it.json() }))
    companion object {
        fun from(o: JSONObject) = StickerPack(o.getString("id"), o.optString("n"), o.optBoolean("m"), o.optInt("v", 1),
            o.optJSONArray("l")?.let { a -> (0 until a.length()).mapNotNull { runCatching { Sticker.from(a.getJSONObject(it)) }.getOrNull() } }.orEmpty())
    }
}

/** „Meine Sticker“ (pick 12A): packs in stickers.json, the pictures in files/stickers. Both go into the backup. */
object Stickers {
    const val FILE = "stickers.json"
    const val DIR = "stickers"
    const val SIDE = 512
    /** WhatsApp: 3 to 30 in a pack, a still one at most 100 KB, a moving one at most 500 KB and 10 seconds. */
    const val LEAST = 3
    const val MOST = 30
    const val STILL_MAX = 100 * 1024
    const val MOVING_MAX = 500 * 1024
    const val MOVING_MS = 10_000

    val packs = mutableStateListOf<StickerPack>()
    private var loaded = false

    fun dir(ctx: Context) = File(ctx.filesDir, DIR).apply { mkdirs() }
    /** the cut-out it is made of */
    fun base(ctx: Context, s: Sticker) = File(dir(ctx), "${s.id}.png")
    /** the finished sticker, 512 × 512 */
    fun file(ctx: Context, s: Sticker) = File(dir(ctx), "${s.id}.webp")

    @Synchronized fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        SideFiles.readArray(File(ctx.filesDir, FILE), "Sticker", ctx)?.let { a -> for (i in 0 until a.length()) runCatching { packs += StickerPack.from(a.getJSONObject(i)) } }
    }
    @Synchronized fun reload(ctx: Context) { packs.clear(); loaded = false; load(ctx) }

    /** Read without touching what the screens show: for WhatsApp, which asks from its own thread. */
    fun read(ctx: Context): List<StickerPack> = runCatching {
        val a = JSONArray(File(ctx.filesDir, FILE).readText()); (0 until a.length()).map { StickerPack.from(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private fun write(ctx: Context) {
        SideFiles.write(File(ctx.filesDir, FILE), JSONArray(packs.map { it.json() }).toString())
        packs.forEach { runCatching { ctx.contentResolver.notifyChange(StickerProvider.metadata(ctx, it.id), null) } }
    }

    fun pack(id: String?) = packs.firstOrNull { it.id == id }
    private fun newId() = System.currentTimeMillis().toString(36) + (0..1295).random().toString(36)

    fun newPack(ctx: Context, name: String, moving: Boolean): StickerPack {
        load(ctx)
        return StickerPack(newId(), name.trim().ifEmpty { "Sticker" }, moving).also { packs.add(0, it); write(ctx) }
    }
    private fun put(ctx: Context, p: StickerPack) { val i = packs.indexOfFirst { it.id == p.id }; if (i >= 0) { packs[i] = p.copy(ver = p.ver + 1); write(ctx) } }
    fun rename(ctx: Context, id: String, name: String) { pack(id)?.let { put(ctx, it.copy(name = name.trim().ifEmpty { it.name })) } }
    fun removePack(ctx: Context, id: String): Long? { val p = pack(id) ?: return null; packs.remove(p); write(ctx); return com.multiapp.data.ItemTrash.put(p, p.stickers.sumOf { file(ctx, it).length() }) }
    fun move(ctx: Context, id: String, from: Int, to: Int) { pack(id)?.let { p -> put(ctx, p.copy(stickers = p.stickers.toMutableList().apply { add(to, removeAt(from)) })) } }
    /** Into the Papierkorb; the files go when it is emptied. Returns its number there. */
    fun remove(ctx: Context, packId: String, s: Sticker): Long? = pack(packId)?.let { p ->
        put(ctx, p.copy(stickers = p.stickers.filter { it.id != s.id })); com.multiapp.data.ItemTrash.put(s, p, file(ctx, s).length())
    }
    fun putBack(ctx: Context, p: StickerPack) {
        load(ctx)
        if (p.stickers.isEmpty() || pack(p.id) == null) { if (pack(p.id) == null) { packs.add(0, p.copy(ver = p.ver + 1)); write(ctx) } }
        else p.stickers.forEach { putBack(ctx, it, p.id, p.name) }
    }
    /** Into the pack it came from, or one with room, or a new one called [name]. */
    fun putBack(ctx: Context, s: Sticker, packId: String, name: String) {
        load(ctx)
        if (packs.any { p -> p.stickers.any { it.id == s.id } }) return
        fun fits(p: StickerPack) = p.moving == s.moving && p.stickers.size < MOST
        val p = pack(packId)?.takeIf(::fits) ?: packs.firstOrNull { it.name == name && fits(it) } ?: newPack(ctx, name, s.moving)
        put(ctx, p.copy(stickers = p.stickers + s))
    }
    /** Into another pack; its files stay the same. */
    fun shift(ctx: Context, from: String, to: String, s: Sticker) {
        val t = pack(to) ?: return
        if (t.stickers.size >= MOST) return
        pack(from)?.let { p -> put(ctx, p.copy(stickers = p.stickers.filter { it.id != s.id })) }
        put(ctx, t.copy(stickers = t.stickers + s))
    }
    fun setEmoji(ctx: Context, packId: String, s: Sticker, e: String) { pack(packId)?.let { p -> put(ctx, p.copy(stickers = p.stickers.map { if (it.id == s.id) it.copy(emoji = e) else it })) } }

    /** The pack a new sticker goes into by itself: the last one with room. */
    fun room(moving: Boolean) = packs.firstOrNull { it.moving == moving && it.stickers.size < MOST }

    /** Makes the finished file and puts the sticker into [packId] (a new one, or [old] changed). Background thread for [make]; the list on the main thread. */
    fun make(ctx: Context, cut: Bitmap, look: StickerLook, old: Sticker?): Sticker {
        val s = (old ?: Sticker(newId())).copy(look = look, emoji = old?.emoji?.ifEmpty { null } ?: look.texts.firstOrNull { it.emoji }?.text.orEmpty())
        CutBitmaps.png(CutBitmaps.scaled(cut, 1024), base(ctx, s))
        val t = File(dir(ctx), "${s.id}.tmp"); t.writeBytes(webp(StickerArt.render(cut, look), STILL_MAX)); file(ctx, s).delete(); t.renameTo(file(ctx, s))
        return s
    }
    fun makeMoving(ctx: Context, webp: ByteArray): Sticker { val s = Sticker(newId(), moving = true); file(ctx, s).writeBytes(webp); return s }

    fun place(ctx: Context, packId: String, s: Sticker) {
        val p = pack(packId) ?: return
        put(ctx, p.copy(stickers = if (p.stickers.any { it.id == s.id }) p.stickers.map { if (it.id == s.id) s else it } else p.stickers + s))
    }

    /** As WebP under [max] bytes: the best quality that fits. */
    fun webp(b: Bitmap, max: Int, from: Int = 92): ByteArray {
        var q = from; var out: ByteArray
        do { out = webpAt(b, q); q -= if (out.size > max * 2) 20 else 10 } while (out.size > max && q > 0)
        return out
    }
    fun webpAt(b: Bitmap, q: Int): ByteArray = ByteArrayOutputStream().also {
        @Suppress("DEPRECATION")
        b.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, q.coerceIn(1, 100), it)
    }.toByteArray()

    // ---- messengers (pick 13) ----

    /** The emojis of a sticker for the messenger's search: 1 to 3, never empty. */
    fun emojis(s: Sticker): List<String> = split(s.emoji).take(3).ifEmpty { listOf("🙂") }
    /** One entry per emoji, also for those made of several signs (families, flags, skin tones). */
    fun split(t: String): List<String> {
        val it = android.icu.text.BreakIterator.getCharacterInstance(); it.setText(t)
        val out = ArrayList<String>(); var a = it.first(); var b = it.next()
        while (b != android.icu.text.BreakIterator.DONE) { val c = t.substring(a, b); if (c.isNotBlank() && c.any { ch -> ch.code > 0xA0 }) out += c; a = b; b = it.next() }
        return out
    }

    val WHATSAPP = listOf("com.whatsapp", "com.whatsapp.w4b")
    fun installed(ctx: Context, pkg: String) = runCatching { ctx.packageManager.getPackageInfo(pkg, 0) }.isSuccess

    fun toWhatsApp(ctx: Context, p: StickerPack, pkg: String): Intent = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").setPackage(pkg)
        .putExtra("sticker_pack_id", p.id).putExtra("sticker_pack_authority", StickerProvider.authority(ctx)).putExtra("sticker_pack_name", p.name)

    /** Whether WhatsApp says it has the pack already. Background thread. */
    fun inWhatsApp(ctx: Context, p: StickerPack): Boolean = WHATSAPP.any { pkg ->
        runCatching {
            ctx.contentResolver.query(Uri.parse("content://$pkg.provider.sticker_whitelist_check/is_whitelisted").buildUpon()
                .appendQueryParameter("authority", StickerProvider.authority(ctx)).appendQueryParameter("identifier", p.id).build(), null, null, null, null)
                ?.use { c -> c.moveToFirst() && c.getInt(c.getColumnIndexOrThrow("result")) == 1 } ?: false
        }.getOrDefault(false)
    }

    /** Copies for other apps, with a plain name; only this folder may be handed out. */
    fun shareUri(ctx: Context, s: Sticker, png: Boolean = false): Uri {
        val d = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(d, "sticker-${s.id}." + if (png) "png" else "webp")
        if (png) BitmapFactory.decodeFile(file(ctx, s).path)?.let { b -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        else file(ctx, s).copyTo(f, overwrite = true)
        return FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    }

    const val TELEGRAM = "org.telegram.messenger"
    /** Telegram makes a new pack from the pictures; it asks for the name itself. */
    fun toTelegram(ctx: Context, p: StickerPack): Intent {
        val uris = ArrayList(p.stickers.map { shareUri(ctx, it, png = true) })
        val i = Intent("org.telegram.messenger.CREATE_STICKER_PACK").setType("image/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            .putExtra("IMPORTER", ctx.packageName).putStringArrayListExtra("STICKER_EMOJIS", ArrayList(p.stickers.map { emojis(it).first() }))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // the permission goes with the clip data
        i.clipData = android.content.ClipData.newRawUri("", uris.first()).apply { uris.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
        return i
    }

    // ---- albums (picks 12B and 3A+B of the notes page) ----

    const val ALBUM = "Sticker"

    /** A copy for the Galerie, album „Sticker“. */
    fun toAlbum(ctx: Context, s: Sticker): Uri? = runCatching {
        val uri = Gallery.insert(ctx, "Sticker-${s.id}.webp", "image/webp", "Pictures/$ALBUM/", false) ?: return null
        ctx.contentResolver.openOutputStream(uri)!!.use { o -> file(ctx, s).inputStream().use { it.copyTo(o) } }
        Gallery.publish(ctx, uri); uri
    }.getOrNull()
}

/** Draws a sticker; the screen and the finished file use the same. */
object StickerArt {
    val FONTS = listOf("Fett", "Rund", "Comic", "Schreibschrift")
    fun face(i: Int): Typeface = when (i) {
        1 -> Typeface.create("sans-serif-rounded", Typeface.BOLD).takeIf { it != Typeface.DEFAULT } ?: Typeface.create("sans-serif-medium", Typeface.BOLD)
        2 -> Typeface.create("casual", Typeface.BOLD)
        3 -> Typeface.create("cursive", Typeface.BOLD)
        else -> Typeface.create("sans-serif-black", Typeface.NORMAL)
    }

    /** The subject with outline and shadow but without words, [side] × [side]. */
    fun body(cut: Bitmap, look: StickerLook, side: Int = Stickers.SIDE): Bitmap {
        val u = side / 512f
        val edge = look.edge * u
        val air = edge + (if (look.shadow) 9 else 2) * u
        val pic = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888); val c = Canvas(pic)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val f = look.form
        if (f == null) {
            // small pictures of big ones: halve first, so fine hair does not flicker
            val src = CutBitmaps.trim(cut, 0f)
            val k = min((side - 2 * air) / src.width, (side - 2 * air) / src.height)
            c.drawBitmap(src, null, RectF((side - src.width * k) / 2, (side - src.height * k) / 2, (side + src.width * k) / 2, (side + src.height * k) / 2), p)
        } else {
            val r = side / 2f - air
            val o = MaskOps.outline(f, side / 2f, side / 2f, r)
            val path = android.graphics.Path().apply { moveTo(o[0], o[1]); for (i in 1 until o.size / 2) lineTo(o[2 * i], o[2 * i + 1]); close() }
            val k = max(2 * r / cut.width, 2 * r / cut.height)
            c.save(); c.clipPath(path)
            c.drawBitmap(cut, null, RectF((side - cut.width * k) / 2, (side - cut.height * k) / 2, (side + cut.width * k) / 2, (side + cut.height * k) / 2), p)
            c.restore()
        }
        return around(pic, edge, look.edgeColor, if (look.shadow) u else 0f)
    }

    /** Outline and shadow round whatever [pic] shows. */
    internal fun around(pic: Bitmap, edge: Float, color: Int, shadow: Float): Bitmap {
        val side = pic.width
        val m = CutBitmaps.alpha(pic) ?: return pic
        val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888); val c = Canvas(out)
        val shape = if (edge < .5f) m else {
            // hairs and gaps smaller than the outline are bridged, so it runs smoothly
            for (i in m.a.indices) m.a[i] = if ((m.a[i].toInt() and 255) > 110) -1 else 0
            MaskOps.clean(m)
            val wide = grown(m, edge * 1.8f); val back = grown(wide, -edge * .8f)
            for (i in back.a.indices) back.a[i] = max(back.a[i].toInt() and 255, m.a[i].toInt() and 255).toByte()
            back
        }
        if (shadow > 0f) {
            val b = CutBitmaps.of(MaskOps.blur(shape, 6 * shadow)); c.drawBitmap(b, 0f, 3.5f * shadow, Paint().apply { this.color = 0x73000000 })
        }
        if (edge >= .5f) c.drawBitmap(CutBitmaps.of(shape), 0f, 0f, Paint().apply { this.color = color })
        c.drawBitmap(pic, 0f, 0f, null)
        return out
    }

    private fun grown(m: Mask, by: Float): Mask { val d = MaskOps.distance(m); return Mask(m.w, m.h, ByteArray(d.size) { ((d[it] + by + .5f).coerceIn(0f, 1f) * 255).roundToInt().toByte() }) }

    /** Words and emojis on [c]; every word has an outline of its own, so it reads on any chat colour. */
    fun texts(c: Canvas, side: Float, look: StickerLook) {
        for (t in look.texts) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textAlign = Paint.Align.CENTER; textSize = t.size * side; if (!t.emoji) typeface = face(t.font) }
            c.save(); c.translate(t.x * side, t.y * side); c.rotate(t.turn)
            val lines = t.text.split('\n'); val lh = p.fontSpacing * .92f
            lines.forEachIndexed { i, l ->
                val y = (i - (lines.size - 1) / 2f) * lh - (p.ascent() + p.descent()) / 2
                if (!t.emoji) { p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = t.size * side * .2f; p.color = if (light(t.color)) 0xFF17181D.toInt() else Color.WHITE; c.drawText(l, 0f, y, p) }
                p.style = Paint.Style.FILL; p.color = if (t.emoji) Color.BLACK else t.color
                c.drawText(l, 0f, y, p)
            }
            c.restore()
        }
    }
    private fun light(c: Int) = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000 > 140

    /** Half the width and height of a text as shares of the sticker, for touching it. */
    fun half(t: StickerText): Pair<Float, Float> {
        val p = Paint().apply { textSize = 100f; if (!t.emoji) typeface = face(t.font) }
        val l = t.text.split('\n')
        return max(.06f, l.maxOf { p.measureText(it) } / 200f * t.size) to max(.06f, l.size * .62f * t.size)
    }

    fun render(cut: Bitmap, look: StickerLook): Bitmap = body(cut, look).also { texts(Canvas(it), Stickers.SIDE.toFloat(), look) }

    /** The little picture for the messenger's list of packs: 96 × 96 PNG, under 50 KB. */
    fun tray(b: Bitmap): ByteArray = ByteArrayOutputStream().also { Bitmap.createScaledBitmap(b, 96, 96, true).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
}
