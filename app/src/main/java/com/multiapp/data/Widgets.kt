package com.multiapp.data

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.multiapp.MainActivity
import com.multiapp.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Home screen widgets: today (events + tasks), today's tasks, quick note. */
object Widgets {
    private val dayFmt = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMANY)
    private const val LOCKED = "Gesperrt – zum Öffnen tippen"

    internal fun open(ctx: Context, code: Int, module: String? = null, action: String? = null): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (module != null) i.putExtra("open", module)
        if (action != null) i.putExtra("action", action)
        i.data = android.net.Uri.parse("multiapp://widget/$code") // keeps the PendingIntents apart
        OwnIntents.sign(ctx, i)
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun todayTasks() = Store.tasks.filter { it.forToday }.sortedWith(compareBy({ !it.important }, { it.due ?: Long.MAX_VALUE }))

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var pending: Runnable? = null

    /** Refreshes the widgets shortly after data changed (debounced, off the main thread). */
    fun requestUpdate(ctx: Context) {
        val app = ctx.applicationContext
        pending?.let { handler.removeCallbacks(it) }
        pending = Runnable { io.execute { runCatching { updateAll(app) } } }.also { handler.postDelayed(it, 1500) }
    }

    private val all: List<Class<*>> = listOf(TodayWidget::class.java, BookmarksWidget::class.java,
        ClockWidget::class.java, com.multiapp.data.scan.ScanWidget::class.java) + MoreWidgets.classes

    fun updateAll(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx)
        all.forEach { c ->
            val ids = m.getAppWidgetIds(ComponentName(ctx, c))
            if (ids.isNotEmpty()) update(ctx, m, c, ids)
        }
        // notes pinned in the status bar follow their note (features 3A)
        runCatching { NotePin.refresh(ctx) }
        scheduleRefresh(ctx)
        publishPreviews(ctx)
    }

    /**
     * Android's own widget update (onUpdate): done on the widget thread, not the main thread; the receiver stays
     * alive until it is done (goAsync).
     */
    fun updateAsync(r: AppWidgetProvider, ctx: Context, m: AppWidgetManager, c: Class<*>, ids: IntArray) {
        val app = ctx.applicationContext
        val done = r.goAsync()
        io.execute {
            try { runCatching { update(app, m, c, ids); scheduleRefresh(app) } } finally { done.finish() }
        }
    }

    /** The one refresh alarm (picked 5A) went off: all widgets again, then the next alarm. */
    fun onRefresh(r: AppWidgetProvider, ctx: Context) {
        val app = ctx.applicationContext
        val done = r.goAsync()
        io.execute { try { runCatching { updateAll(app) } } finally { done.finish() } }
    }

    const val REFRESH = "com.multiapp.WIDGET_REFRESH"
    /** Next start or end of one of today's events (set while the Heute widget is built). */
    @Volatile private var nextEdge = Long.MAX_VALUE

    /**
     * Instead of a fixed update every 30 minutes (picked 5A): one inexact alarm at midnight (new day, „Mein Tag“) or at
     * the next start or end of an event shown, whichever comes first. None while no widget is on the home screen.
     */
    private fun scheduleRefresh(ctx: Context) {
        val am = ctx.getSystemService(android.app.AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(ctx, 0x5A, Intent(ctx, TodayWidget::class.java).setAction(REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val m = AppWidgetManager.getInstance(ctx)
        val any = all.any { runCatching { m.getAppWidgetIds(ComponentName(ctx, it)).isNotEmpty() }.getOrDefault(false) }
        if (!any) { am.cancel(pi); return }
        val zone = ZoneId.systemDefault()
        val midnight = LocalDate.now().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() + 5_000L
        val now = System.currentTimeMillis()
        val at = minOf(midnight, nextEdge.takeIf { it > now } ?: Long.MAX_VALUE)
        runCatching { am.set(android.app.AlarmManager.RTC, at, pi) }
    }

    fun update(ctx: Context, m: AppWidgetManager, c: Class<*>, ids: IntArray) {
        Store.load(ctx)
        // widgets with their own settings per widget (features 1-5): one look per widget
        if (c in MoreWidgets.classes) {
            ids.forEach { id -> runCatching { m.updateAppWidget(id, MoreWidgets.views(ctx, c, id)) } }
            MoreWidgets.dataChanged(m, c, ids)
            return
        }
        // each widget in its own look and size (picks 2C, 5B)
        ids.forEach { id ->
            runCatching {
                m.updateAppWidget(id, forWidget(id) {
                    when (c) {
                        TodayWidget::class.java -> today(ctx, id)
                        ClockWidget::class.java -> ClockWidget.views(ctx, id)
                        com.multiapp.data.scan.ScanWidget::class.java -> com.multiapp.data.scan.ScanShortcuts.views(ctx)
                        else -> bookmarks(ctx, id)
                    }
                })
            }
        }
        if (c == TodayWidget::class.java || c == BookmarksWidget::class.java) {
            @Suppress("DEPRECATION")
            runCatching { m.notifyAppWidgetViewDataChanged(ids, R.id.list); m.notifyAppWidgetViewDataChanged(ids, R.id.list2) }
        }
    }

    private fun fill(v: RemoteViews, ids: List<Int>, lines: List<String>) {
        ids.forEachIndexed { i, id ->
            if (i < lines.size) { v.setTextViewText(id, lines[i]); v.setViewVisibility(id, View.VISIBLE) }
            else v.setViewVisibility(id, View.GONE)
        }
    }

    /**
     * Heute in three sizes (5B): small = the next appointment, medium = one scrolling list (appointments, then tasks),
     * large and wide = appointments and tasks side by side, each list scrolling.
     */
    private fun today(ctx: Context, id: Int): RemoteViews {
        val today = LocalDate.now()
        val hidden = AppLock.hidesAll(ctx)
        val evs = if (hidden) emptyList() else runCatching { CalendarRepo.events(ctx, today, today.plusDays(1)) }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        nextEdge = evs.filter { !it.allDay }.flatMap { listOf(it.begin, it.end) }.filter { it > now }.minOrNull() ?: Long.MAX_VALUE
        val date = today.format(dayFmt).replaceFirstChar { it.uppercase() }
        val (w, h) = sizeDp(ctx, id)
        if (h < 100 || w < 150) {
            val v = rv(ctx, R.layout.widget_today_small)
            v.setTextViewText(R.id.date, date)
            val next = evs.filter { it.allDay || it.end > now }.sortedWith(compareBy({ !it.allDay }, { it.begin })).firstOrNull()
            val task = if (hidden) null else todayTasks().firstOrNull()
            when {
                hidden -> { v.setTextViewText(R.id.`when`, ""); v.setTextViewText(R.id.what, LOCKED) }
                next != null -> {
                    v.setTextViewText(R.id.`when`, if (next.allDay) "Ganztägig" else Instant.ofEpochMilli(next.begin).atZone(ZoneId.systemDefault()).format(timeFmt))
                    v.setTextViewText(R.id.what, next.title)
                }
                task != null -> { v.setTextViewText(R.id.`when`, "Aufgabe"); v.setTextViewText(R.id.what, "○  " + task.title) }
                else -> { v.setTextViewText(R.id.`when`, "Frei"); v.setTextViewText(R.id.what, "Keine Termine und Aufgaben") }
            }
            v.setOnClickPendingIntent(R.id.root, open(ctx, 1))
            return styled(ctx, v, listOf(R.id.`when` to 17f) to 2, listOf(R.id.date to 12f) to 1, listOf(R.id.what to 14f) to 0)
        }
        if (w >= 290 && h >= 170) {
            val v = rv(ctx, R.layout.widget_today_wide)
            v.setTextViewText(R.id.title, date)
            listAdapter(ctx, v, R.id.list, R.id.empty, "today_ev", id)
            listAdapter(ctx, v, R.id.list2, R.id.empty2, "today_tk", id)
            v.setTextViewText(R.id.empty, if (hidden) LOCKED else "Keine Termine")
            v.setTextViewText(R.id.empty2, if (hidden) LOCKED else "Keine Aufgaben")
            v.setPendingIntentTemplate(R.id.list, openTemplate(ctx, id, 1))
            v.setPendingIntentTemplate(R.id.list2, openTemplate(ctx, id, 2))
            v.setOnClickPendingIntent(R.id.title, open(ctx, 1))
            v.setOnClickPendingIntent(R.id.root, open(ctx, 1))
            v.setOnClickPendingIntent(R.id.empty, open(ctx, 1))
            v.setOnClickPendingIntent(R.id.empty2, open(ctx, 1))
            return styled(ctx, v, listOf(R.id.title to 15f) to 2, listOf(R.id.ev_head to 12f, R.id.tk_head to 12f, R.id.empty to 14f, R.id.empty2 to 14f) to 1)
        }
        val v = rv(ctx, R.layout.widget_list)
        v.setTextViewText(R.id.title, date)
        v.setViewVisibility(R.id.add, View.GONE)
        listAdapter(ctx, v, R.id.list, R.id.empty, "today", id)
        v.setTextViewText(R.id.empty, if (hidden) LOCKED else "Keine Termine und Aufgaben")
        v.setPendingIntentTemplate(R.id.list, openTemplate(ctx, id, 1))
        v.setOnClickPendingIntent(R.id.title, open(ctx, 1))
        v.setOnClickPendingIntent(R.id.empty, open(ctx, 1))
        v.setOnClickPendingIntent(R.id.root, open(ctx, 1))
        return styled(ctx, v, listOf(R.id.title to 15f) to 2, listOf(R.id.empty to 14f) to 1)
    }

    /** Lesezeichen as a scrolling list (5B). */
    private fun bookmarks(ctx: Context, id: Int): RemoteViews {
        val v = rv(ctx, R.layout.widget_list)
        v.setTextViewText(R.id.title, "Lesezeichen")
        v.setViewVisibility(R.id.add, View.GONE)
        listAdapter(ctx, v, R.id.list, R.id.empty, "bookmarks", id)
        v.setTextViewText(R.id.empty, if (AppLock.hidesAll(ctx)) LOCKED else "Ordner in Dateien mit ☆ als Lesezeichen merken")
        v.setPendingIntentTemplate(R.id.list, openTemplate(ctx, id, 1))
        v.setOnClickPendingIntent(R.id.title, open(ctx, 19, "DATEIEN"))
        v.setOnClickPendingIntent(R.id.empty, open(ctx, 19, "DATEIEN"))
        v.setOnClickPendingIntent(R.id.root, open(ctx, 19, "DATEIEN"))
        return styled(ctx, v, listOf(R.id.title to 15f) to 2, listOf(R.id.empty to 14f) to 1)
    }

    private fun listAdapter(ctx: Context, v: RemoteViews, list: Int, empty: Int, kind: String, widget: Int) {
        val svc = Intent(ctx, WidgetListService::class.java).setData(android.net.Uri.parse("multiapp://w/list/$kind/$widget"))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        @Suppress("DEPRECATION")
        v.setRemoteAdapter(list, svc)
        v.setEmptyView(list, empty)
    }

    /** Rows of Heute and Lesezeichen open the app; each row adds where to („open“ and „action“). */
    private fun openTemplate(ctx: Context, widget: Int, k: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .setData(android.net.Uri.parse("multiapp://w/open/$widget/$k"))
        OwnIntents.sign(ctx, i)
        return PendingIntent.getActivity(ctx, 0x30000 + (widget and 0x3FFF) * 4 + k, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    }

    /** Rows of the scrolling lists that belong to these widgets (Heute, Lesezeichen). */
    fun extraRows(ctx: Context, kind: String, id: Int): List<MoreWidgets.Row> {
        if (AppLock.hidesAll(ctx)) return emptyList()
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        fun evRows(): List<MoreWidgets.Row> {
            val evs = runCatching { CalendarRepo.events(ctx, today, today.plusDays(1)) }.getOrDefault(emptyList())
                .sortedWith(compareBy({ !it.allDay }, { it.begin }))
            return evs.map { e ->
                val t = if (e.allDay) "Ganztägig" else Instant.ofEpochMilli(e.begin).atZone(zone).format(timeFmt)
                MoreWidgets.Row("$t  ${e.title}", fill = Intent().putExtra("open", "KALENDER").putExtra("action", "day:${today.toEpochDay()}"))
            }
        }
        fun tkRows() = todayTasks().map { t ->
            MoreWidgets.Row((if (t.important) "★  " else "○  ") + t.title, fill = Intent().putExtra("open", "AUFGABEN"))
        }
        return when (kind) {
            "today_ev" -> evRows()
            "today_tk" -> tkRows()
            "today" -> {
                val e = evRows(); val t = tkRows()
                (if (e.isEmpty()) emptyList() else listOf(MoreWidgets.Row("TERMINE", head = true, fill = Intent().putExtra("open", "KALENDER"))) + e) +
                    (if (t.isEmpty()) emptyList() else listOf(MoreWidgets.Row("AUFGABEN FÜR HEUTE", head = true, fill = Intent().putExtra("open", "AUFGABEN"))) + t)
            }
            "bookmarks" -> Store.prefs.bookmarks.filterNot { it.startsWith("net:") }.map { path ->
                MoreWidgets.Row("📁  " + bookmarkName(path), fill = Intent().putExtra("open", "DATEIEN").putExtra("action", "dir:$path"))
            }
            else -> emptyList()
        }
    }

    fun bookmarkName(path: String): String = java.io.File(path).let { f ->
        if (f.absolutePath == FileOps.root.absolutePath) "Interner Speicher" else f.name.ifBlank { path }
    }

    // ---------------------------------------------------------------- look of each widget (picks 2C, 3, 4A)

    /** The widget being drawn on this thread (its own look and size), set by [forWidget]. */
    private val cur = ThreadLocal<Int?>()
    /** A look tried out in the setup screen, not saved yet. */
    private val trial = ThreadLocal<WLook?>()

    fun <T> forWidget(id: Int, f: () -> T): T {
        val old = cur.get()
        cur.set(id)
        try { return f() } finally { cur.set(old) }
    }

    fun <T> withLook(l: WLook, f: () -> T): T {
        val old = trial.get()
        trial.set(l)
        try { return f() } finally { trial.set(old) }
    }

    /**
     * How one widget looks. [style]: 0 Fläche, 1 Glas, 2 Ohne Hintergrund, 3 Kontur, 4 Farben vom Hintergrundbild.
     * [colors]: 0 the app's colours, 1 classic blue. [theme]: 0 like the app (or phone), 1 light, 2 dark.
     */
    data class WLook(val style: Int, val alpha: Float, val colors: Int, val theme: Int, val text: Float)

    /** Einstellungen › Widgets: the look of every widget that has no look of its own. */
    fun defaultLook(): WLook = Store.look.let { WLook(it.wStyle, it.wAlpha, it.wColors, it.wTheme, it.wText) }

    fun hasOwnLook(ctx: Context, id: Int) = WCfg.int(ctx, id, "w.st", -1) >= 0

    fun lookOf(ctx: Context, id: Int): WLook {
        val d = defaultLook()
        if (id <= 0 || !hasOwnLook(ctx, id)) return d
        return WLook(WCfg.int(ctx, id, "w.st", d.style), WCfg.int(ctx, id, "w.al", (d.alpha * 100).toInt()) / 100f,
            WCfg.int(ctx, id, "w.co", d.colors), WCfg.int(ctx, id, "w.th", d.theme), WCfg.int(ctx, id, "w.tx", Math.round(d.text * 100)) / 100f)
    }

    /** null = the widget follows Einstellungen › Widgets again. */
    fun saveLook(ctx: Context, id: Int, l: WLook?) {
        WCfg.put(ctx, id, "w.st", l?.style); WCfg.put(ctx, id, "w.al", l?.let { (it.alpha * 100).toInt() })
        WCfg.put(ctx, id, "w.co", l?.colors); WCfg.put(ctx, id, "w.th", l?.theme); WCfg.put(ctx, id, "w.tx", l?.let { Math.round(it.text * 100) })
    }

    internal fun look(ctx: Context): WLook = trial.get() ?: cur.get()?.let { lookOf(ctx, it) } ?: defaultLook()

    fun textScale(ctx: Context): Float = look(ctx).text

    /** Ohne Hintergrund and Kontur use the same layouts with a soft shadow under all text. */
    fun rv(ctx: Context, layout: Int): RemoteViews {
        val st = look(ctx).style
        val id = if (st == 2 || st == 3) WidgetVariants.shadow[layout] ?: layout else layout
        return RemoteViews(ctx.packageName, id)
    }

    /** The widget's size in dp (width, height) as the home screen reports it; large when unknown. */
    fun sizeDp(ctx: Context, id: Int): Pair<Int, Int> {
        if (id <= 0) return 400 to 400
        val o = runCatching { AppWidgetManager.getInstance(ctx).getAppWidgetOptions(id) }.getOrNull() ?: return 400 to 400
        val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        return (if (w > 0) w else 400) to (if (h > 0) h else 400)
    }

    /** How many rows of [row] dp fit under a head of [head] dp (at least one). */
    fun rowsThatFit(ctx: Context, id: Int, head: Int, row: Int, max: Int): Int {
        val h = sizeDp(ctx, id).second
        val r = (row * textScale(ctx)).toInt().coerceAtLeast(16)
        return ((h - head) / r).coerceIn(1, max)
    }

    /** The widget colours: [text] 0 text, 1 secondary, 2 accent; [bg] and [chip] without alpha. */
    internal class Pal(val dark: Boolean, val text: IntArray, val bg: Int, val chip: Int, val alpha: Int, val style: Int, val chipAlpha: Int = 0xFF)

    internal fun pal(ctx: Context): Pal {
        val w = look(ctx)
        val app = w.colors == 0
        val sysNight = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val dark = when (w.theme) {
            1 -> false; 2 -> true
            else -> if (app) when (Store.settings.themeMode) { 1 -> false; 2 -> true; else -> sysNight } else sysNight
        }
        val style = if (w.style == 4 && Build.VERSION.SDK_INT < 31) 0 else w.style
        if (style == 2 || style == 3) {
            // on the wallpaper itself: light text with a shadow, the accent made light
            val acc = if (app) com.multiapp.ui.appWidgetColors(ctx, true)[1] else 0xFFB6C4FF.toInt()
            return Pal(true, intArrayOf(0xFFFFFFFF.toInt(), 0xFFEEEEF4.toInt(), acc), 0, if (style == 2) 0x000000 else 0xFFFFFF, 0, style,
                chipAlpha = if (style == 2) 0x55 else 0x38)
        }
        if (style == 4 && Build.VERSION.SDK_INT >= 31) {
            fun c(r: Int) = ctx.getColor(r)
            return if (dark) Pal(true, intArrayOf(c(android.R.color.system_neutral1_50), c(android.R.color.system_neutral2_200), c(android.R.color.system_accent1_200)),
                c(android.R.color.system_neutral2_800) and 0xFFFFFF, c(android.R.color.system_accent2_700) and 0xFFFFFF, (w.alpha.coerceIn(0f, 1f) * 255).toInt(), style)
            else Pal(false, intArrayOf(c(android.R.color.system_neutral1_900), c(android.R.color.system_neutral2_700), c(android.R.color.system_accent1_600)),
                c(android.R.color.system_accent2_100) and 0xFFFFFF, c(android.R.color.system_accent2_200) and 0xFFFFFF, (w.alpha.coerceIn(0f, 1f) * 255).toInt(), style)
        }
        val own = if (app) com.multiapp.ui.appWidgetColors(ctx, dark) else null
        val bg = (own?.get(0) ?: if (dark) 0x1B1C22 else 0xF4F3FB) and 0xFFFFFF
        val chip = (own?.get(2) ?: if (dark) 0x2E3A66 else 0xDDE1FF) and 0xFFFFFF
        val colors = if (dark) intArrayOf(0xFFE4E5EF.toInt(), 0xFFC5C6D0.toInt(), own?.get(1) ?: 0xFFB6C4FF.toInt())
            else intArrayOf(0xFF1A1B21.toInt(), 0xFF45464F.toInt(), own?.get(1) ?: 0xFF3755C3.toInt())
        // Glas: the same colours, see-through (Deckkraft 100 % = half covered)
        val a = w.alpha.coerceIn(0f, 1f) * (if (style == 1) 0.5f else 1f)
        return Pal(dark, colors, bg, chip, (a * 255).toInt(), style)
    }

    /** The corners follow Einstellungen › Aussehen › Ecken (pick 4A). */
    private fun cornerIndex(): Int = when (Store.look.corners) { in 0..3 -> 0; in 4..11 -> 1; in 12..19 -> 2; in 20..27 -> 3; else -> 4 }
    private val bgFill = intArrayOf(R.drawable.widget_bg_r0, R.drawable.widget_bg_r8, R.drawable.widget_bg_r16, R.drawable.widget_bg_r24, R.drawable.widget_bg_r32)
    private val bgLine = intArrayOf(R.drawable.widget_line_r0, R.drawable.widget_line_r8, R.drawable.widget_line_r16, R.drawable.widget_line_r24, R.drawable.widget_line_r32)

    /** A round button (chip) of a widget, also inside rows added with addView. */
    internal fun chip(v: RemoteViews, id: Int, p: Pal) {
        if (Build.VERSION.SDK_INT >= 31) {
            v.setInt(id, "setBackgroundResource", R.drawable.widget_chip_white)
            v.setColorStateList(id, "setBackgroundTintList", android.content.res.ColorStateList.valueOf((p.chipAlpha shl 24) or p.chip))
        } else v.setInt(id, "setBackgroundResource", when {
            p.style == 2 || p.style == 3 -> R.drawable.widget_chip_dark
            p.dark -> R.drawable.widget_chip_dark
            else -> R.drawable.widget_chip_light
        })
    }

    /**
     * Applies the widget's look: style, Deckkraft, colours, corners and text size.
     * Each group is (view id to base text size in sp) with a role: 0 text, 1 secondary, 2 accent; [chips] are the round buttons.
     */
    internal fun styled(ctx: Context, v: RemoteViews, vararg groups: Pair<List<Pair<Int, Float>>, Int>, chips: List<Int> = emptyList()): RemoteViews {
        val p = pal(ctx)
        val scale = textScale(ctx)
        val r = cornerIndex()
        if (Build.VERSION.SDK_INT >= 31) {
            when (p.style) {
                2 -> { v.setInt(R.id.root, "setBackgroundResource", 0) }
                3 -> {
                    v.setInt(R.id.root, "setBackgroundResource", bgLine[r])
                    v.setColorStateList(R.id.root, "setBackgroundTintList", null)
                }
                else -> {
                    v.setInt(R.id.root, "setBackgroundResource", bgFill[r])
                    v.setColorStateList(R.id.root, "setBackgroundTintList", android.content.res.ColorStateList.valueOf((p.alpha shl 24) or p.bg))
                }
            }
        } else {
            // Android 10/11: no tinting; light or dark to match the text colours
            v.setInt(R.id.root, "setBackgroundResource", when (p.style) {
                2 -> 0
                3 -> bgLine[r]
                else -> if (p.dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light
            })
        }
        chips.forEach { id -> chip(v, id, p) }
        groups.forEach { (ids, role) ->
            ids.forEach { (id, size) ->
                v.setTextColor(id, p.text[role])
                v.setTextViewTextSize(id, android.util.TypedValue.COMPLEX_UNIT_SP, size * scale)
            }
        }
        return v
    }

    // ---------------------------------------------------------------- the widget list (pick 1C)

    /** Example layout of each widget in Android's widget list. */
    val previewLayouts: Map<Class<*>, Int> by lazy {
        mapOf(TodayWidget::class.java to R.layout.widget_prev_today, TasksWidget::class.java to R.layout.widget_prev_tasks,
            TaskListWidget::class.java to R.layout.widget_prev_tasklist, QuickTaskWidget::class.java to R.layout.widget_prev_quicktask,
            NoteWidget::class.java to R.layout.widget_prev_note, AgendaWidget::class.java to R.layout.widget_prev_agenda,
            MonthWidget::class.java to R.layout.widget_prev_month, WeekWidget::class.java to R.layout.widget_prev_week,
            HabitWidget::class.java to R.layout.widget_prev_habits, MusicWidget::class.java to R.layout.widget_prev_music,
            ClockWidget::class.java to R.layout.widget_prev_clock, com.multiapp.data.scan.ScanWidget::class.java to R.layout.widget_prev_scan,
            BookmarksWidget::class.java to R.layout.widget_prev_bookmarks)
    }

    /** An example widget in a look (for the widget list and the setup screen's preview). */
    fun example(ctx: Context, c: Class<*>, l: WLook = look(ctx)): RemoteViews? {
        val layout = previewLayouts[c] ?: return null
        return withLook(l) {
            val v = rv(ctx, layout)
            val res = ctx.resources
            fun ids(prefix: String, n: Int) = (1..n).map { res.getIdentifier("$prefix$it", "id", ctx.packageName) }.filter { it != 0 }
            styled(ctx, v, listOf(R.id.title to 15f) to 2, ids("p", 42).map { it to 14f } to 0, ids("s", 8).map { it to 12f } to 1,
                listOf(R.id.b1 to 44f) to 0, chips = ids("c", 4))
            ids("c", 4).forEach { v.setTextColor(it, pal(ctx).text[0]) }
            v
        }
    }

    /**
     * Android 15 and newer: the widget list shows each widget with example content in the look of
     * Einstellungen › Widgets (pick 1C). Android limits how often this may be done, so only when that look changed.
     */
    fun publishPreviews(ctx: Context) {
        if (Build.VERSION.SDK_INT < 35) return
        val app = ctx.applicationContext
        io.execute {
            runCatching {
                Store.load(app)
                val key = defaultLook().toString() + Store.look.corners + Store.settings.themeMode + Store.settings.accent
                val sp = app.getSharedPreferences("widget_cfg", Context.MODE_PRIVATE)
                if (sp.getString("previews", null) == key) return@runCatching
                val m = AppWidgetManager.getInstance(app)
                var ok = true
                previewLayouts.keys.forEach { c ->
                    val v = forWidget(0) { example(app, c, defaultLook()) } ?: return@forEach
                    ok = runCatching { m.setWidgetPreview(ComponentName(app, c), android.appwidget.AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, v) }
                        .getOrDefault(false) && ok
                }
                if (ok) sp.edit().putString("previews", key).apply()
            }
        }
    }
}

class TodayWidget : AppWidgetProvider() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Widgets.REFRESH) Widgets.onRefresh(this, ctx) else super.onReceive(ctx, intent)
    }
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, TodayWidget::class.java, ids)
}

class BookmarksWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, BookmarksWidget::class.java, ids)
}
