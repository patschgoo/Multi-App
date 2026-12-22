package com.multiapp.data

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.view.View
import android.widget.RemoteViews
import com.multiapp.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * The widgets added with the widget review (pick 9 + notes pick 4B): Countdown, Timer, Fotorahmen, Schnellstart and
 * Notizliste. Each keeps its own choices in „widget_cfg“ (WCfg) and its own look (Widgets.forWidget).
 */
object ExtraWidgets {
    val classes: List<Class<*>> = listOf(CountdownWidget::class.java, TimerWidget::class.java, PhotoWidget::class.java,
        LaunchWidget::class.java, NoteListWidget::class.java, CardWidget::class.java)

    const val START = "com.multiapp.W_TIMER_START"
    const val SW = "com.multiapp.W_STOPWATCH"
    private const val LOCKED = "Gesperrt – zum Öffnen tippen"
    private val dayFmt = DateTimeFormatter.ofPattern("EEE, d. MMM yyyy", Locale.GERMANY)

    private fun code(widget: Int, k: Int) = 0x60000 + (widget and 0x3FFF) * 32 + k

    fun views(ctx: Context, c: Class<*>, id: Int): RemoteViews = when (c) {
        CountdownWidget::class.java -> countdown(ctx, id)
        TimerWidget::class.java -> timer(ctx, id)
        PhotoWidget::class.java -> photo(ctx, id)
        LaunchWidget::class.java -> launch(ctx, id)
        CardWidget::class.java -> card(ctx, id)
        else -> noteList(ctx, id)
    }

    // ---------- Countdown (9A) ----------
    /** What one countdown counts to: its own date, a chosen appointment, or the start page's next countdown. */
    class Target(val title: String, val date: LocalDate, val action: String?)

    fun targetOf(ctx: Context, id: Int): Target? {
        val own = WCfg.long(ctx, id, "cd.day", Long.MIN_VALUE)
        if (own != Long.MIN_VALUE) return Target(WCfg.str(ctx, id, "cd.title") ?: "Countdown", LocalDate.ofEpochDay(own), null)
        val ev = WCfg.long(ctx, id, "cd.ev", 0L)
        val items = runCatching { Countdown.items(ctx, Store.settings.countdownIds + setOfNotNull(ev.takeIf { it != 0L }), 20) }
            .getOrDefault(emptyList())
        val it = (if (ev != 0L) items.firstOrNull { it.ev.id == ev } else null) ?: items.firstOrNull() ?: return null
        return Target(it.ev.title, it.ev.startDate, "event:${it.ev.id}:${it.ev.begin}")
    }

    private fun countdown(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_countdown)
        val t = if (AppLock.hidesAll(ctx)) null else targetOf(ctx, id)
        if (t == null) {
            v.setTextViewText(R.id.title, "Countdown")
            v.setTextViewText(R.id.days, "–")
            v.setTextViewText(R.id.sub, if (AppLock.hidesAll(ctx)) LOCKED else "Widget gedrückt halten › Ziel wählen")
        } else {
            val d = ChronoUnit.DAYS.between(LocalDate.now(), t.date)
            v.setTextViewText(R.id.title, t.title)
            v.setTextViewText(R.id.days, when { d == 0L -> "Heute"; d < 0 -> "✓"; else -> d.toString() })
            v.setTextViewText(R.id.sub, when {
                d == 1L -> "Tag · " + t.date.format(dayFmt)
                d > 1 -> "Tage · " + t.date.format(dayFmt)
                d == 0L -> t.date.format(dayFmt)
                else -> "vorbei · " + t.date.format(dayFmt)
            })
        }
        v.setOnClickPendingIntent(R.id.root, Widgets.open(ctx, code(id, 0), "KALENDER", t?.action))
        return Widgets.styled(ctx, v, listOf(R.id.title to 13f) to 1, listOf(R.id.days to 44f) to 2, listOf(R.id.sub to 13f) to 0)
    }

    // ---------- Timer und Stoppuhr (9B) ----------
    /** The four lengths of one widget in minutes (setup), the fifth button starts the last one used. */
    fun lengthsOf(ctx: Context, id: Int): List<Int> =
        (WCfg.str(ctx, id, "tm") ?: "1,5,10,15").split(',').mapNotNull { it.trim().toIntOrNull()?.takeIf { m -> m in 1..1440 } }
            .take(4).ifEmpty { listOf(1, 5, 10, 15) }

    fun minLabel(m: Int) = if (m % 60 == 0 && m >= 60) "${m / 60} h" else "$m min"

    private fun timer(ctx: Context, id: Int): RemoteViews {
        Clock.load(ctx)
        val v = Widgets.rv(ctx, R.layout.widget_timer)
        val cells = listOf(R.id.t1, R.id.t2, R.id.t3, R.id.t4)
        val lens = lengthsOf(ctx, id)
        cells.forEachIndexed { i, cell ->
            val m = lens.getOrNull(i)
            if (m == null) { v.setViewVisibility(cell, View.GONE); return@forEachIndexed }
            v.setTextViewText(cell, minLabel(m))
            v.setOnClickPendingIntent(cell, start(ctx, id, i, m * 60_000L))
        }
        val last = ClockAlarms.lastTimer(ctx)
        v.setTextViewText(R.id.t5, "↻ " + Clock.fmtDuration(last))
        v.setOnClickPendingIntent(R.id.t5, start(ctx, id, 4, last))
        val t = Clock.timers.filter { it.running }.minByOrNull { it.remaining() }
        if (t != null) {
            v.setViewVisibility(R.id.chrono, View.VISIBLE)
            v.setChronometer(R.id.chrono, SystemClock.elapsedRealtime() + t.remaining(), null, true)
            v.setChronometerCountDown(R.id.chrono, true)
            v.setOnClickPendingIntent(R.id.chrono, Widgets.open(ctx, code(id, 6), "UHR", "tab:2"))
        } else v.setViewVisibility(R.id.chrono, View.GONE)
        val swRunning = Clock.swStart != null
        v.setTextViewText(R.id.sw, if (swRunning) "Stoppuhr läuft" else "Stoppuhr ▶")
        v.setOnClickPendingIntent(R.id.sw, if (swRunning) Widgets.open(ctx, code(id, 7), "UHR", "tab:3") else {
            val i = Intent(ctx, TimerWidget::class.java).setAction(SW).setData(Uri.parse("multiapp://w/sw/$id"))
            PendingIntent.getBroadcast(ctx, code(id, 7), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        })
        v.setOnClickPendingIntent(R.id.title, Widgets.open(ctx, code(id, 8), "UHR", "tab:2"))
        return Widgets.styled(ctx, v, listOf(R.id.title to 15f, R.id.chrono to 15f) to 2, listOf(R.id.sw to 13f) to 1,
            (cells + R.id.t5).map { it to 13f } to 0, chips = cells + R.id.t5)
    }

    private fun start(ctx: Context, id: Int, k: Int, ms: Long): PendingIntent {
        val i = Intent(ctx, TimerWidget::class.java).setAction(START).setData(Uri.parse("multiapp://w/timer/$id/$k")).putExtra("ms", ms)
        return PendingIntent.getBroadcast(ctx, code(id, k + 1), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    // ---------- Fotorahmen (9C) ----------
    private fun photo(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_photo)
        val album = WCfg.long(ctx, id, "ph.album", 0L)
        val pic = if (AppLock.hidesAll(ctx) || !Gallery.hasPermission(ctx)) null else runCatching { photoOfDay(ctx, album, photoSizePx(ctx, id)) }.getOrNull()
        if (pic == null) {
            v.setViewVisibility(R.id.photo, View.GONE)
            v.setTextViewText(R.id.caption, when {
                AppLock.hidesAll(ctx) -> LOCKED
                !Gallery.hasPermission(ctx) -> "Galerie öffnen und Fotos erlauben"
                else -> "Keine Fotos im Album"
            })
        } else {
            val (_, bmp, name) = pic
            v.setImageViewBitmap(R.id.photo, bmp)
            v.setTextViewText(R.id.caption, if (WCfg.bool(ctx, id, "ph.name", true)) name else "")
            v.setViewVisibility(R.id.caption, if (WCfg.bool(ctx, id, "ph.name", true)) View.VISIBLE else View.GONE)
        }
        v.setOnClickPendingIntent(R.id.root, Widgets.open(ctx, code(id, 0), "GALERIE", if (album != 0L) "album:$album" else null))
        return Widgets.styled(ctx, v)
    }

    /**
     * The picture size for one Fotorahmen in px: the widget's own size (the largest the home screen may show it, from its
     * options), at most [PHOTO_MAX] px on the long side. Android refuses widget updates whose pictures are too big, so the
     * picture is kept small (picked 10A, 2026-12-21).
     */
    private fun photoSizePx(ctx: Context, id: Int): android.util.Size {
        val o = runCatching { AppWidgetManager.getInstance(ctx).getAppWidgetOptions(id) }.getOrNull()
        val (fw, fh) = Widgets.sizeDp(ctx, id)
        val wDp = (o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0) ?: 0).takeIf { it > 0 } ?: fw
        val hDp = (o?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0).takeIf { it > 0 } ?: fh
        val d = ctx.resources.displayMetrics.density
        val w = (wDp * d).coerceAtLeast(1f)
        val h = (hDp * d).coerceAtLeast(1f)
        val k = minOf(1f, PHOTO_MAX / maxOf(w, h))
        return android.util.Size(Math.round(w * k).coerceAtLeast(1), Math.round(h * k).coerceAtLeast(1))
    }

    private const val PHOTO_MAX = 400f

    /**
     * [src] cut to the shape of [size] (from the middle, as the widget's centerCrop would) and scaled to it, in RGB_565
     * (half the bytes; a photo has no see-through parts).
     */
    private fun fitPhoto(src: android.graphics.Bitmap, size: android.util.Size): android.graphics.Bitmap {
        val soft = if (src.config == android.graphics.Bitmap.Config.HARDWARE) src.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else src
        val tw = size.width; val th = size.height
        val sw = soft.width; val sh = soft.height
        // the largest part of the photo with the widget's shape
        val cut = if (sw.toLong() * th > sh.toLong() * tw) {
            val w = (sh.toLong() * tw / th).toInt().coerceIn(1, sw)
            android.graphics.Rect((sw - w) / 2, 0, (sw - w) / 2 + w, sh)
        } else {
            val h = (sw.toLong() * th / tw).toInt().coerceIn(1, sh)
            android.graphics.Rect(0, (sh - h) / 2, sw, (sh - h) / 2 + h)
        }
        // never larger than the cut part itself (a small photo is not blown up)
        val k = minOf(1f, cut.width().toFloat() / tw, cut.height().toFloat() / th)
        val ow = Math.round(tw * k).coerceAtLeast(1); val oh = Math.round(th * k).coerceAtLeast(1)
        val out = android.graphics.Bitmap.createBitmap(ow, oh, android.graphics.Bitmap.Config.RGB_565)
        android.graphics.Canvas(out).drawBitmap(soft, cut, android.graphics.Rect(0, 0, ow, oh), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        if (soft !== src) soft.recycle()
        src.recycle()
        return out
    }

    /** One photo a day from the album (or from all photos), the same all day; its picture in [size] (see [photoSizePx]). */
    private fun photoOfDay(ctx: Context, album: Long, size: android.util.Size): Triple<Uri, android.graphics.Bitmap, String>? {
        val ids = ArrayList<Pair<Long, String>>()
        val sel = if (album != 0L) "${MediaStore.Images.Media.BUCKET_ID}=?" else null
        val args = if (album != 0L) arrayOf(album.toString()) else null
        ctx.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.BUCKET_DISPLAY_NAME, @Suppress("DEPRECATION") MediaStore.Images.Media.DATA), sel, args,
            "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { c ->
            // albums hidden in the Galerie stay out, except the one chosen for this widget
            val hidden = if (album == 0L) Store.prefs.galHidden else emptySet()
            while (c.moveToNext() && ids.size < 2000) if (hidden.isEmpty() || c.getString(2)?.substringBeforeLast('/') !in hidden) ids += c.getLong(0) to (c.getString(1) ?: "")
        }
        if (ids.isEmpty()) return null
        val day = LocalDate.now().toEpochDay()
        val (mid, bucket) = ids[((day * 7919 + album) % ids.size).toInt().let { if (it < 0) it + ids.size else it }]
        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, mid)
        val long = maxOf(size.width, size.height)
        val bmp = fitPhoto(ctx.contentResolver.loadThumbnail(uri, android.util.Size(long, long), null), size)
        return Triple(uri, bmp, bucket)
    }

    // ---------- Schnellstart (9D) ----------
    class Action(val key: String, val label: String, val icon: Int, val open: String, val action: String?)

    val actions: List<Action> by lazy {
        com.multiapp.data.scan.ScanShortcuts.entries.map { Action(it.key, it.short, it.icon, it.open, it.action) } +
            Action("calc", "Rechner", R.drawable.ic_shortcut_calc, "RECHNER", null)
    }

    fun launchKeys(ctx: Context, id: Int): List<String> =
        (WCfg.str(ctx, id, "ln") ?: "note,task,scan,qr,calc").split(',').filter { k -> actions.any { it.key == k } }.take(8)

    private fun launch(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_launch)
        val p = Widgets.pal(ctx)
        val scale = Widgets.textScale(ctx)
        val keys = launchKeys(ctx, id)
        val (w, h) = Widgets.sizeDp(ctx, id)
        // two rows when there is room for them and more than fit in one
        val perRow = ((w - 16) / 64).coerceIn(1, 8)
        val two = h >= 130 && keys.size > perRow
        val first = if (two) (keys.size + 1) / 2 else keys.size
        v.removeAllViews(R.id.cells)
        v.removeAllViews(R.id.cells2)
        keys.forEachIndexed { i, k ->
            val a = actions.first { it.key == k }
            val c = Widgets.rv(ctx, R.layout.widget_launch_cell)
            c.setImageViewResource(R.id.licon, a.icon)
            c.setTextViewText(R.id.llabel, a.label)
            c.setTextColor(R.id.llabel, p.text[0])
            c.setTextViewTextSize(R.id.llabel, android.util.TypedValue.COMPLEX_UNIT_SP, 11f * scale)
            c.setViewVisibility(R.id.llabel, if (h < 70) View.GONE else View.VISIBLE)
            c.setOnClickPendingIntent(R.id.lcell, Widgets.open(ctx, code(id, i), a.open, a.action))
            v.addView(if (i < first) R.id.cells else R.id.cells2, c)
        }
        v.setViewVisibility(R.id.cells2, if (keys.size > first) View.VISIBLE else View.GONE)
        return Widgets.styled(ctx, v)
    }

    // ---------- Notizliste (notes pick 4B) ----------
    private fun noteList(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_list)
        v.setTextViewText(R.id.title, "Notizen")
        Widgets.listAdapter(ctx, v, R.id.list, R.id.empty, "notes", id)
        v.setTextViewText(R.id.empty, if (AppLock.hidesNotes(ctx)) LOCKED else "Noch keine Notizen")
        v.setPendingIntentTemplate(R.id.list, Widgets.openTemplate(ctx, "NOTIZEN", id, 2))
        v.setOnClickPendingIntent(R.id.title, Widgets.open(ctx, code(id, 1), "NOTIZEN"))
        v.setOnClickPendingIntent(R.id.empty, Widgets.open(ctx, code(id, 1), "NOTIZEN"))
        v.setOnClickPendingIntent(R.id.add, Widgets.open(ctx, code(id, 2), "NOTIZEN", "new"))
        return Widgets.styled(ctx, v, listOf(R.id.title to 15f) to 2, listOf(R.id.empty to 14f, R.id.add to 20f) to 0, chips = listOf(R.id.add))
    }

    /** Pinned first, then the newest; locked notes only with their title hidden. */
    fun noteRows(ctx: Context): List<MoreWidgets.Row> {
        Store.load(ctx)
        if (AppLock.hidesNotes(ctx)) return emptyList()
        return Store.notes.filter { !it.archived }.sortedWith(compareBy({ !it.pinned }, { -it.modified })).take(40).map { n ->
            val first = if (n.locked) "🔒 Gesperrte Notiz" else n.displayTitle
            val line = when {
                n.locked -> ""
                n.checklist -> "${n.items.count { it.done }}/${n.items.size} erledigt"
                else -> n.body.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && it != n.displayTitle }.firstOrNull().orEmpty()
            }
            val s = android.text.SpannableStringBuilder()
            s.append((if (n.pinned) "📌 " else "") + first, android.text.style.StyleSpan(android.graphics.Typeface.BOLD), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (line.isNotEmpty()) s.append("\n").append(line.take(80))
            MoreWidgets.Row(s, fill = Intent().putExtra("open", "NOTIZEN").putExtra("action", "open:${n.id}"))
        }
    }

    // ---------- Karte (long-run 16A) ----------
    private fun card(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_card)
        val hidden = AppLock.hidesAll(ctx)
        Cards.load(ctx)
        val want = WCfg.long(ctx, id, "card", 0L)
        // 0 = the card shown last
        val c = if (hidden) null else if (want == 0L) Cards.sorted().firstOrNull() else Cards.list.firstOrNull { it.id == want }
        v.setTextViewText(R.id.title, c?.name?.ifBlank { "Karte" } ?: "Karten")
        val pic = c?.let { Cards.bitmap(it.code, it.format, 480, if (Cards.square(it.format)) 480 else 170) }
        if (pic != null) v.setImageViewBitmap(R.id.photo, pic)
        v.setViewVisibility(R.id.photo, if (pic != null) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.sub, when { hidden -> LOCKED; c == null -> "In Werkzeuge › Karten eine Karte scannen"; else -> Cards.spaced(c.code) })
        v.setOnClickPendingIntent(R.id.root, Widgets.open(ctx, code(id, 0), "WERKZEUGE", if (c != null) "karten:${c.id}" else "karten"))
        return Widgets.styled(ctx, v, listOf(R.id.title to 14f) to 2, listOf(R.id.sub to 13f) to 0)
    }

    // ---------- shared ----------
    fun refresh(ctx: Context, c: Class<*>) {
        val m = AppWidgetManager.getInstance(ctx)
        val ids = m.getAppWidgetIds(ComponentName(ctx, c))
        if (ids.isNotEmpty()) Widgets.update(ctx, m, c, ids)
    }
}

abstract class ExtraWidget(private val cls: Class<*>) : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, cls, ids)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) =
        Widgets.updateAsync(this, ctx, m, cls, intArrayOf(id))
    override fun onDeleted(ctx: Context, ids: IntArray) = WCfg.forget(ctx, ids)
}

class CountdownWidget : ExtraWidget(CountdownWidget::class.java)
class PhotoWidget : ExtraWidget(PhotoWidget::class.java)
class LaunchWidget : ExtraWidget(LaunchWidget::class.java)
class CardWidget : ExtraWidget(CardWidget::class.java)
class NoteListWidget : ExtraWidget(NoteListWidget::class.java)

class TimerWidget : ExtraWidget(TimerWidget::class.java) {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            ExtraWidgets.START, ExtraWidgets.SW -> {
                val app = ctx.applicationContext
                val done = goAsync()
                Thread {
                    try {
                        runCatching {
                            Clock.load(app)
                            if (intent.action == ExtraWidgets.SW) ClockAlarms.swStart(app)
                            else intent.getLongExtra("ms", 0L).takeIf { it > 0 }?.let { ms ->
                                ClockAlarms.startTimer(app, ClockTimer(Clock.newId(), "", ms))
                            }
                            ExtraWidgets.refresh(app, TimerWidget::class.java)
                            ExtraWidgets.refresh(app, ClockWidget::class.java)
                        }
                    } finally { done.finish() }
                }.start()
            }
            else -> super.onReceive(ctx, intent)
        }
    }
}
