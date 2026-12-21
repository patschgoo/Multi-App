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

    private val all = listOf(TodayWidget::class.java, TasksWidget::class.java, NoteWidget::class.java, BookmarksWidget::class.java,
        ClockWidget::class.java, com.multiapp.data.scan.ScanWidget::class.java)

    fun updateAll(ctx: Context) {
        val m = AppWidgetManager.getInstance(ctx)
        all.forEach { c ->
            val ids = m.getAppWidgetIds(ComponentName(ctx, c))
            if (ids.isNotEmpty()) update(ctx, m, c, ids)
        }
        scheduleRefresh(ctx)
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
        val views = when (c) {
            TodayWidget::class.java -> today(ctx)
            TasksWidget::class.java -> tasks(ctx)
            BookmarksWidget::class.java -> bookmarks(ctx)
            ClockWidget::class.java -> ClockWidget.views(ctx)
            com.multiapp.data.scan.ScanWidget::class.java -> com.multiapp.data.scan.ScanShortcuts.views(ctx)
            else -> note(ctx)
        }
        ids.forEach { runCatching { m.updateAppWidget(it, views) } }
    }

    private fun fill(v: RemoteViews, ids: List<Int>, lines: List<String>) {
        ids.forEachIndexed { i, id ->
            if (i < lines.size) { v.setTextViewText(id, lines[i]); v.setViewVisibility(id, View.VISIBLE) }
            else v.setViewVisibility(id, View.GONE)
        }
    }

    private fun today(ctx: Context): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_today)
        val today = LocalDate.now()
        v.setTextViewText(R.id.date, today.format(dayFmt).replaceFirstChar { it.uppercase() })
        // Sperre "Ganze App": the widget can't know whether the app is unlocked, so it shows no content
        val hidden = AppLock.hidesAll(ctx)
        val evs = if (hidden) emptyList() else runCatching { CalendarRepo.events(ctx, today, today.plusDays(1)) }.getOrDefault(emptyList())
        val now = System.currentTimeMillis()
        nextEdge = evs.filter { !it.allDay }.flatMap { listOf(it.begin, it.end) }.filter { it > now }.minOrNull() ?: Long.MAX_VALUE
        val evLines = if (hidden) listOf(LOCKED) else evs.map { e ->
            val t = if (e.allDay) "Ganztägig" else Instant.ofEpochMilli(e.begin).atZone(ZoneId.systemDefault()).format(timeFmt)
            "$t  ${e.title}"
        }.ifEmpty { listOf("Keine Termine") }
        fill(v, listOf(R.id.e1, R.id.e2, R.id.e3), evLines.take(3))
        val tk = if (hidden) emptyList() else todayTasks()
        fill(v, listOf(R.id.t1, R.id.t2, R.id.t3), if (hidden) listOf(LOCKED) else tk.map { "○  ${it.title}" }.ifEmpty { listOf("Keine Aufgaben") }.take(3))
        v.setOnClickPendingIntent(R.id.root, open(ctx, 1))
        return styled(ctx, v, listOf(R.id.date to 15f) to 2, listOf(R.id.ev_head to 12f, R.id.tk_head to 12f) to 1,
            listOf(R.id.e1, R.id.e2, R.id.e3, R.id.t1, R.id.t2, R.id.t3).map { it to 14f } to 0)
    }

    private fun tasks(ctx: Context): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_tasks)
        val hidden = AppLock.hidesAll(ctx)
        val tk = if (hidden) emptyList() else todayTasks()
        v.setTextViewText(R.id.title, if (tk.isEmpty()) "Mein Tag" else "Mein Tag · ${tk.size}")
        fill(v, listOf(R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5, R.id.t6),
            if (hidden) listOf(LOCKED) else tk.map { (if (it.important) "★  " else "○  ") + it.title })
        v.setViewVisibility(R.id.empty, if (tk.isEmpty() && !hidden) View.VISIBLE else View.GONE)
        v.setOnClickPendingIntent(R.id.root, open(ctx, 2, "AUFGABEN"))
        v.setOnClickPendingIntent(R.id.add, open(ctx, 3, "AUFGABEN", "new"))
        return styled(ctx, v, listOf(R.id.title to 15f) to 2, listOf(R.id.empty to 14f) to 1,
            listOf(R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5, R.id.t6, R.id.add).map { it to (if (it == R.id.add) 20f else 15f) } to 0,
            chips = listOf(R.id.add))
    }

    private fun bookmarks(ctx: Context): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_bookmarks)
        val ids = listOf(R.id.b1, R.id.b2, R.id.b3, R.id.b4, R.id.b5, R.id.b6)
        val hidden = AppLock.hidesAll(ctx)
        val bm = if (hidden) emptyList() else Store.prefs.bookmarks.filterNot { it.startsWith("net:") }.take(ids.size)
        fill(v, ids, if (hidden) listOf(LOCKED) else bm.map { "📁  " + bookmarkName(it) })
        bm.forEachIndexed { i, path -> v.setOnClickPendingIntent(ids[i], open(ctx, 20 + i, "DATEIEN", "dir:$path")) }
        if (hidden) v.setOnClickPendingIntent(ids[0], open(ctx, 19, "DATEIEN"))
        v.setViewVisibility(R.id.empty, if (bm.isEmpty() && !hidden) View.VISIBLE else View.GONE)
        v.setOnClickPendingIntent(R.id.root, open(ctx, 19, "DATEIEN"))
        return styled(ctx, v, listOf(R.id.title to 15f) to 2, listOf(R.id.empty to 14f) to 1, ids.map { it to 15f } to 0)
    }

    fun bookmarkName(path: String): String = java.io.File(path).let { f ->
        if (f.absolutePath == FileOps.root.absolutePath) "Interner Speicher" else f.name.ifBlank { path }
    }

    private fun note(ctx: Context): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_note)
        val n = Store.notes.filter { it.pinned && !it.locked }.maxByOrNull { it.modified }
        if (n != null && AppLock.hidesNotes(ctx)) {
            // Sperre on: the widget can't know whether the notes are unlocked, so it shows no text
            v.setTextViewText(R.id.pinned, LOCKED)
            v.setOnClickPendingIntent(R.id.pinned, open(ctx, 4, "NOTIZEN"))
        } else if (n != null) {
            val body = if (n.checklist) n.items.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.title } else n.body
            v.setTextViewText(R.id.pinned, n.displayTitle + "\n" + body)
            v.setOnClickPendingIntent(R.id.pinned, open(ctx, 4, "NOTIZEN", "open:${n.id}"))
        } else {
            v.setTextViewText(R.id.pinned, "Hefte eine Notiz an, um sie hier zu sehen.")
            v.setOnClickPendingIntent(R.id.pinned, open(ctx, 4, "NOTIZEN"))
        }
        v.setOnClickPendingIntent(R.id.new_note, open(ctx, 5, "NOTIZEN", "new"))
        v.setOnClickPendingIntent(R.id.new_check, open(ctx, 6, "NOTIZEN", "newcheck"))
        return styled(ctx, v, listOf(R.id.pinned to 14f, R.id.new_note to 14f, R.id.new_check to 14f) to 0,
            chips = listOf(R.id.new_note, R.id.new_check))
    }

    /**
     * Applies Einstellungen › Widgets: background opacity, light/dark colours and text size.
     * Each group is (view id to base text size in sp) with a role: 0 text, 1 secondary, 2 accent; [chips] are the round buttons.
     * With "App-Farben" the widgets follow the app's Hell/Dunkel choice and accent colour, else they look as before
     * (phone's light/dark, blue).
     */
    internal fun styled(ctx: Context, v: RemoteViews, vararg groups: Pair<List<Pair<Int, Float>>, Int>, chips: List<Int> = emptyList()): RemoteViews {
        val l = Store.look
        val app = l.wColors == 0
        val sysNight = (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val dark = when (l.wTheme) {
            1 -> false; 2 -> true
            else -> if (app) when (Store.settings.themeMode) { 1 -> false; 2 -> true; else -> sysNight } else sysNight
        }
        val own = if (app) com.multiapp.ui.appWidgetColors(ctx, dark) else null
        val bg = (own?.get(0) ?: if (dark) 0x1B1C22 else 0xF4F3FB) and 0xFFFFFF
        val chip = (own?.get(2) ?: if (dark) 0x2E3A66 else 0xDDE1FF) and 0xFFFFFF
        val colors = if (dark) intArrayOf(0xFFE4E5EF.toInt(), 0xFFC5C6D0.toInt(), own?.get(1) ?: 0xFFB6C4FF.toInt())
            else intArrayOf(0xFF1A1B21.toInt(), 0xFF45464F.toInt(), own?.get(1) ?: 0xFF3755C3.toInt())
        if (Build.VERSION.SDK_INT >= 31) {
            val a = (l.wAlpha.coerceIn(0f, 1f) * 255).toInt()
            v.setInt(R.id.root, "setBackgroundResource", R.drawable.widget_bg_white)
            v.setColorStateList(R.id.root, "setBackgroundTintList", android.content.res.ColorStateList.valueOf((a shl 24) or bg))
            chips.forEach { id ->
                v.setInt(id, "setBackgroundResource", R.drawable.widget_chip_white)
                v.setColorStateList(id, "setBackgroundTintList", android.content.res.ColorStateList.valueOf((0xFF shl 24) or chip))
            }
        } else {
            // Android 10/11: no tinting; at least light or dark to match the text colours
            v.setInt(R.id.root, "setBackgroundResource", if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light)
            chips.forEach { id -> v.setInt(id, "setBackgroundResource", if (dark) R.drawable.widget_chip_dark else R.drawable.widget_chip_light) }
        }
        groups.forEach { (ids, role) ->
            ids.forEach { (id, size) ->
                v.setTextColor(id, colors[role])
                v.setTextViewTextSize(id, android.util.TypedValue.COMPLEX_UNIT_SP, size * l.wText)
            }
        }
        return v
    }
}

class TodayWidget : AppWidgetProvider() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Widgets.REFRESH) Widgets.onRefresh(this, ctx) else super.onReceive(ctx, intent)
    }
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, TodayWidget::class.java, ids)
}

class TasksWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, TasksWidget::class.java, ids)
}

class NoteWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, NoteWidget::class.java, ids)
}

class BookmarksWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, BookmarksWidget::class.java, ids)
}
