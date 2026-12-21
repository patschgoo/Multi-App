package com.multiapp.data

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.multiapp.MainActivity
import com.multiapp.R
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import java.util.Locale

/**
 * The widgets of „Neue Funktionen“ 1–5: Aufgaben (scrolling list A, six lines with ticks C, 1×1 „Aufgabe“ C),
 * Kalender (Termine A, Monat A, Woche C), Notiz per widget (3A, checklists tickable), Gewohnheiten (4A) and Musik (5A).
 * Each widget keeps its own choice (list, note …) in the small „widget_cfg“ preferences: widget ids belong to this phone,
 * so they are not part of a backup.
 */
object MoreWidgets {
    val classes: List<Class<*>> = listOf(TasksWidget::class.java, TaskListWidget::class.java, QuickTaskWidget::class.java,
        AgendaWidget::class.java, MonthWidget::class.java, WeekWidget::class.java, NoteWidget::class.java,
        HabitWidget::class.java, MusicWidget::class.java)

    const val TICK = "com.multiapp.W_TICK"
    const val NOTE_TICK = "com.multiapp.W_NOTE_TICK"
    const val HABIT = "com.multiapp.W_HABIT"
    const val MONTH = "com.multiapp.W_MONTH"
    const val PINNED = "com.multiapp.W_PINNED"
    private const val LOCKED = "Gesperrt – zum Öffnen tippen"
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMANY)
    private val dayFmt = DateTimeFormatter.ofPattern("EEE, d. MMM", Locale.GERMANY)
    private val monthFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMANY)
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()

    // ---------- small helpers ----------
    private fun uri(vararg parts: Any) = Uri.parse("multiapp://w/" + parts.joinToString("/") { Uri.encode(it.toString()) })

    /** A tap that goes to the widget itself (tick, month step), never opens anything. */
    private fun bc(ctx: Context, c: Class<*>, action: String, widget: Int, key: Any, extras: (Intent) -> Unit): PendingIntent {
        val i = Intent(ctx, c).setAction(action).setData(uri(action, widget, key)).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        extras(i)
        return PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Template for the rows of a scrolling list: each row adds its own extras (so it must be mutable). */
    private fun rowTemplate(ctx: Context, c: Class<*>, action: String, widget: Int): PendingIntent {
        val i = Intent(ctx, c).setAction(action).setData(uri(action, widget, "rows")).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        return PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    }

    /** Template that opens the app; each row adds its „action“ (a day in the calendar). */
    private fun openTemplate(ctx: Context, module: String, widget: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra("open", module).setData(uri("open", module, widget))
        OwnIntents.sign(ctx, i)
        return PendingIntent.getActivity(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
    }

    private fun code(widget: Int, k: Int) = 0x40000 + (widget and 0x3FFF) * 64 + k

    private fun bold(t: String): CharSequence = SpannableString(t).apply { setSpan(StyleSpan(Typeface.BOLD), 0, t.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }

    private fun listAdapter(ctx: Context, v: RemoteViews, kind: String, widget: Int) {
        val svc = Intent(ctx, WidgetListService::class.java).setData(uri("list", kind, widget))
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget)
        @Suppress("DEPRECATION")
        v.setRemoteAdapter(R.id.list, svc)
        v.setEmptyView(R.id.list, R.id.empty)
    }

    fun views(ctx: Context, c: Class<*>, id: Int): RemoteViews = Widgets.forWidget(id) { build(ctx, c, id) }

    private fun build(ctx: Context, c: Class<*>, id: Int): RemoteViews = when (c) {
        TasksWidget::class.java -> taskLines(ctx, id)
        TaskListWidget::class.java -> taskList(ctx, id)
        QuickTaskWidget::class.java -> quickTask(ctx, id)
        AgendaWidget::class.java -> agenda(ctx, id)
        MonthWidget::class.java -> month(ctx, id)
        WeekWidget::class.java -> week(ctx, id)
        NoteWidget::class.java -> note(ctx, id)
        HabitWidget::class.java -> habits(ctx, id)
        else -> music(ctx, id)
    }

    /** The scrolling lists read their rows again. */
    fun dataChanged(m: AppWidgetManager, c: Class<*>, ids: IntArray) {
        if (c == TaskListWidget::class.java || c == AgendaWidget::class.java || c == NoteWidget::class.java) {
            @Suppress("DEPRECATION")
            runCatching { m.notifyAppWidgetViewDataChanged(ids, R.id.list) }
        }
    }

    /** Redraws only the widgets of one kind (after a tick: at once, not after the usual short wait). */
    fun refresh(ctx: Context, c: Class<*>) {
        val app = ctx.applicationContext
        io.execute {
            runCatching {
                val m = AppWidgetManager.getInstance(app)
                val ids = m.getAppWidgetIds(ComponentName(app, c))
                if (ids.isNotEmpty()) Widgets.update(app, m, c, ids)
            }
        }
    }

    /** Music changed (title, play/pause): the player widget follows. */
    fun musicChanged(ctx: Context) = refresh(ctx, MusicWidget::class.java)

    // ---------- Aufgaben ----------
    /** Six lines with a circle to tick (picked C); list chosen per widget, „Mein Tag“ as before. */
    private fun taskLines(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_tasks)
        val sel = WCfg.str(ctx, id, "list") ?: WTasks.MYDAY
        val hidden = AppLock.hidesAll(ctx)
        val all = if (hidden) emptyList() else WTasks.tasks(sel, true)
        // notes pick 4B: due time on the right, finished ones folded into one line at the bottom
        val tk = all.filter { !it.done }
        val doneToday = all.count { it.done }
        val open = tk.size
        v.setTextViewText(R.id.title, WTasks.label(sel) + if (open > 0) " · $open" else "")
        val lines = listOf(R.id.t1, R.id.t2, R.id.t3, R.id.t4, R.id.t5, R.id.t6)
        val fit = Widgets.rowsThatFit(ctx, id, head = 60, row = 26, max = lines.size)
        lines.forEachIndexed { i, lid ->
            val t = tk.getOrNull(i)?.takeIf { i < fit }
            when {
                hidden && i == 0 -> { v.setTextViewText(lid, LOCKED); v.setViewVisibility(lid, View.VISIBLE); v.setOnClickPendingIntent(lid, Widgets.open(ctx, code(id, 1), "AUFGABEN")) }
                t == null -> v.setViewVisibility(lid, View.GONE)
                else -> {
                    v.setTextViewText(lid, (if (t.done) "✓  " else if (t.important) "★  " else "○  ") + t.title + dueText(t))
                    v.setInt(lid, "setPaintFlags", if (t.done) Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG else Paint.ANTI_ALIAS_FLAG)
                    v.setViewVisibility(lid, View.VISIBLE)
                    v.setOnClickPendingIntent(lid, bc(ctx, TasksWidget::class.java, TICK, id, t.id) { it.putExtra("task", t.id) })
                }
            }
        }
        v.setViewVisibility(R.id.empty, if (tk.isEmpty() && !hidden) View.VISIBLE else View.GONE)
        v.setViewVisibility(R.id.done_line, if (doneToday > 0) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.done_line, "✓  $doneToday erledigt")
        v.setOnClickPendingIntent(R.id.done_line, Widgets.open(ctx, code(id, 9), "AUFGABEN", WTasks.openAction(sel)))
        v.setOnClickPendingIntent(R.id.title, Widgets.open(ctx, code(id, 2), "AUFGABEN", WTasks.openAction(sel)))
        v.setOnClickPendingIntent(R.id.root, Widgets.open(ctx, code(id, 2), "AUFGABEN", WTasks.openAction(sel)))
        v.setOnClickPendingIntent(R.id.add, Widgets.open(ctx, code(id, 3), "AUFGABEN", WTasks.addAction(sel)))
        return Widgets.styled(ctx, v, listOf(R.id.title to 15f) to 2, listOf(R.id.empty to 14f, R.id.done_line to 13f) to 1,
            (lines.map { it to 15f } + (R.id.add to 20f)) to 0, chips = listOf(R.id.add))
    }

    /** „ · 18:00“ for a reminder today, „ · morgen“, „ · Fr.“ … */
    private fun dueText(t: Task): String {
        val today = LocalDate.now().toEpochDay()
        val rem = t.reminder?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()) }
        return when {
            rem != null && rem.toLocalDate().toEpochDay() == today -> " · " + rem.format(timeFmt)
            t.due == null -> ""
            t.due < today -> " · überfällig"
            t.due == today -> ""
            t.due == today + 1 -> " · morgen"
            else -> " · " + LocalDate.ofEpochDay(t.due).format(DateTimeFormatter.ofPattern("EEE", Locale.GERMANY))
        }
    }

    /** Scrolling list with ticks and + (picked A). */
    private fun taskList(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_list)
        val sel = WCfg.str(ctx, id, "list") ?: WTasks.MYDAY
        val hidden = AppLock.hidesAll(ctx)
        val open = if (hidden) 0 else WTasks.tasks(sel, false).size
        v.setTextViewText(R.id.title, (if (hidden) "Aufgaben" else WTasks.label(sel)) + if (open > 0) " · $open" else "")
        v.setTextViewText(R.id.empty, if (hidden) LOCKED else "Alles erledigt")
        listAdapter(ctx, v, "tasks", id)
        v.setPendingIntentTemplate(R.id.list, rowTemplate(ctx, TaskListWidget::class.java, TICK, id))
        v.setOnClickPendingIntent(R.id.title, Widgets.open(ctx, code(id, 2), "AUFGABEN", WTasks.openAction(sel)))
        v.setOnClickPendingIntent(R.id.empty, Widgets.open(ctx, code(id, 2), "AUFGABEN", WTasks.openAction(sel)))
        v.setOnClickPendingIntent(R.id.add, Widgets.open(ctx, code(id, 3), "AUFGABEN", WTasks.addAction(sel)))
        return Widgets.styled(ctx, v, listOf(R.id.title to 15f) to 2, listOf(R.id.empty to 14f) to 1, listOf(R.id.add to 20f) to 0,
            chips = listOf(R.id.add))
    }

    /** 1×1 „Aufgabe“: a new task in one tap (picked C). */
    private fun quickTask(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_quick_task)
        v.setOnClickPendingIntent(R.id.root, Widgets.open(ctx, code(id, 3), "AUFGABEN", "new"))
        v.setOnClickPendingIntent(R.id.icon, Widgets.open(ctx, code(id, 3), "AUFGABEN", "new"))
        return Widgets.styled(ctx, v, listOf(R.id.icon to 24f) to 2, listOf(R.id.label to 12f) to 0, chips = listOf(R.id.icon))
    }

    fun tickTask(ctx: Context, taskId: Long) {
        Store.load(ctx)
        val t = Store.tasks.firstOrNull { it.id == taskId } ?: return
        val done = !t.done
        Store.upsertTask(t.copy(done = done, doneAt = if (done) System.currentTimeMillis() else null))
    }

    // ---------- Kalender ----------
    private fun agenda(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_list)
        v.setTextViewText(R.id.title, "Termine")
        v.setTextViewText(R.id.empty, if (AppLock.hidesAll(ctx)) LOCKED else "Keine Termine in den nächsten 30 Tagen")
        listAdapter(ctx, v, "agenda", id)
        v.setPendingIntentTemplate(R.id.list, openTemplate(ctx, "KALENDER", id))
        v.setOnClickPendingIntent(R.id.title, Widgets.open(ctx, code(id, 2), "KALENDER"))
        v.setOnClickPendingIntent(R.id.empty, Widgets.open(ctx, code(id, 2), "KALENDER"))
        v.setOnClickPendingIntent(R.id.add, Widgets.open(ctx, code(id, 3), "KALENDER", "new"))
        return Widgets.styled(ctx, v, listOf(R.id.title to 15f) to 2, listOf(R.id.empty to 14f) to 1, listOf(R.id.add to 20f) to 0,
            chips = listOf(R.id.add))
    }

    /** Events per day (an event over several days counts on each of them). */
    internal fun countByDay(ctx: Context, from: LocalDate, toExcl: LocalDate): Map<LocalDate, Int> {
        if (AppLock.hidesAll(ctx)) return emptyMap()
        val evs = runCatching { CalendarRepo.events(ctx, from, toExcl) }.getOrDefault(emptyList())
        val out = HashMap<LocalDate, Int>()
        evs.forEach { e ->
            var d = maxOf(e.startDate, from)
            val zone = if (e.allDay) java.time.ZoneOffset.UTC else ZoneId.systemDefault()
            // all-day events end at midnight of the next day; timed ones on the day of their end
            val last = Instant.ofEpochMilli(if (e.allDay) e.end - 1 else maxOf(e.begin, e.end - 1)).atZone(zone).toLocalDate()
            var guard = 0
            while (!d.isAfter(last) && d.isBefore(toExcl) && guard++ < 62) { out[d] = (out[d] ?: 0) + 1; d = d.plusDays(1) }
        }
        return out
    }

    private fun month(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_month)
        val p = Widgets.pal(ctx)
        val today = LocalDate.now()
        val ym = YearMonth.from(today).plusMonths(WCfg.int(ctx, id, "off", 0).toLong())
        v.setTextViewText(R.id.title, ym.format(monthFmt).replaceFirstChar { it.uppercase() })
        val first = ym.atDay(1)
        val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
        val counts = countByDay(ctx, start, start.plusDays(42))
        v.removeAllViews(R.id.grid)
        val size = 13f * Widgets.textScale(ctx)
        // weekday names
        val head = Widgets.rv(ctx, R.layout.widget_month_row)
        listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEach { n ->
            val c = Widgets.rv(ctx, R.layout.widget_cell)
            c.setTextViewText(R.id.cell, n); c.setTextColor(R.id.cell, p.text[1])
            c.setTextViewTextSize(R.id.cell, android.util.TypedValue.COMPLEX_UNIT_SP, size * 0.85f)
            head.addView(R.id.rowbox, c)
        }
        v.addView(R.id.grid, head)
        val weeks = if (start.plusDays(35).month == ym.month) 6 else 5
        for (w in 0 until weeks) {
            val row = Widgets.rv(ctx, R.layout.widget_month_row)
            for (k in 0 until 7) {
                val d = start.plusDays((w * 7 + k).toLong())
                val c = Widgets.rv(ctx, R.layout.widget_cell)
                val n = counts[d] ?: 0
                val txt = d.dayOfMonth.toString() + if (n > 0) "\n" + (if (n > 3) "•••" else "•".repeat(n)) else ""
                c.setTextViewText(R.id.cell, if (d == today) bold(txt) else txt)
                c.setTextColor(R.id.cell, when { d == today -> p.text[2]; d.month != ym.month -> (p.text[1] and 0x00FFFFFF) or 0x80000000.toInt(); else -> p.text[0] })
                c.setTextViewTextSize(R.id.cell, android.util.TypedValue.COMPLEX_UNIT_SP, size)
                if (d == today) Widgets.chip(c, R.id.cell, p)
                c.setOnClickPendingIntent(R.id.cell, Widgets.open(ctx, code(id, 8 + w * 7 + k), "KALENDER", "day:${d.toEpochDay()}"))
                row.addView(R.id.rowbox, c)
            }
            v.addView(R.id.grid, row)
        }
        v.setOnClickPendingIntent(R.id.prev, bc(ctx, MonthWidget::class.java, MONTH, id, "prev") { it.putExtra("step", -1) })
        v.setOnClickPendingIntent(R.id.next, bc(ctx, MonthWidget::class.java, MONTH, id, "next") { it.putExtra("step", 1) })
        // the month name: back to this month (or open the calendar when it is shown already)
        v.setOnClickPendingIntent(R.id.title, if (ym == YearMonth.from(today)) Widgets.open(ctx, code(id, 2), "KALENDER")
            else bc(ctx, MonthWidget::class.java, MONTH, id, "now") { it.putExtra("step", 0) })
        return Widgets.styled(ctx, v, listOf(R.id.title to 15f) to 2, listOf(R.id.prev to 20f, R.id.next to 20f) to 0)
    }

    private fun week(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_week)
        val p = Widgets.pal(ctx)
        val today = LocalDate.now()
        val mon = today.minusDays((today.dayOfWeek.value - 1).toLong())
        v.setTextViewText(R.id.title, "Diese Woche · KW ${today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)}")
        val counts = countByDay(ctx, mon, mon.plusDays(7))
        v.removeAllViews(R.id.cells)
        val names = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")
        for (k in 0 until 7) {
            val d = mon.plusDays(k.toLong())
            val c = Widgets.rv(ctx, R.layout.widget_cell)
            val n = counts[d] ?: 0
            val txt = "${names[k]}\n${d.dayOfMonth}\n" + (if (n > 0) n.toString() else "–")
            c.setTextViewText(R.id.cell, if (d == today) bold(txt) else txt)
            c.setTextColor(R.id.cell, if (d == today) p.text[2] else if (d.isBefore(today)) p.text[1] else p.text[0])
            c.setTextViewTextSize(R.id.cell, android.util.TypedValue.COMPLEX_UNIT_SP, 13f * Widgets.textScale(ctx))
            if (d == today) Widgets.chip(c, R.id.cell, p)
            c.setOnClickPendingIntent(R.id.cell, Widgets.open(ctx, code(id, 8 + k), "KALENDER", "day:${d.toEpochDay()}"))
            v.addView(R.id.cells, c)
        }
        v.setOnClickPendingIntent(R.id.title, Widgets.open(ctx, code(id, 2), "KALENDER"))
        return Widgets.styled(ctx, v, listOf(R.id.title to 15f) to 2)
    }

    // ---------- Notiz ----------
    /** The note this widget shows: its own choice, else the newest pinned one (as before). */
    fun noteFor(ctx: Context, id: Int): Note? {
        val chosen = WCfg.long(ctx, id, "note", 0L)
        val own = if (chosen != 0L) Store.notes.firstOrNull { it.id == chosen && !it.locked } else null
        return own ?: Store.notes.filter { it.pinned && !it.locked && !it.archived }.maxByOrNull { it.modified }
    }

    private fun note(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_note_pick)
        val n = noteFor(ctx, id)
        val hidden = n != null && AppLock.hidesNotes(ctx)
        v.setViewVisibility(R.id.list, View.GONE)
        v.setViewVisibility(R.id.pinned, View.VISIBLE)
        when {
            hidden -> {
                v.setTextViewText(R.id.title, "Notiz")
                v.setTextViewText(R.id.pinned, LOCKED)
                v.setOnClickPendingIntent(R.id.pinned, Widgets.open(ctx, code(id, 4), "NOTIZEN"))
            }
            n == null -> {
                v.setTextViewText(R.id.title, "Notiz")
                v.setTextViewText(R.id.pinned, "Hefte eine Notiz an oder wähle eine (Widget gedrückt halten › Einstellungen).")
                v.setOnClickPendingIntent(R.id.pinned, Widgets.open(ctx, code(id, 4), "NOTIZEN"))
            }
            n.checklist -> {
                v.setTextViewText(R.id.title, n.displayTitle + " · ${n.items.count { it.done }}/${n.items.size}")
                v.setViewVisibility(R.id.pinned, View.GONE)
                v.setViewVisibility(R.id.list, View.VISIBLE)
                listAdapter(ctx, v, "note", id)
                v.setEmptyView(R.id.list, R.id.pinned)
                v.setTextViewText(R.id.pinned, "Leere Checkliste")
                v.setPendingIntentTemplate(R.id.list, rowTemplate(ctx, NoteWidget::class.java, NOTE_TICK, id))
            }
            else -> {
                v.setTextViewText(R.id.title, n.displayTitle)
                val body = n.body.let { b -> if (n.title.isBlank()) b.lineSequence().drop(1).joinToString("\n") else b }
                v.setTextViewText(R.id.pinned, body.ifBlank { " " })
                v.setOnClickPendingIntent(R.id.pinned, Widgets.open(ctx, code(id, 4), "NOTIZEN", "open:${n.id}"))
            }
        }
        if (n != null && !hidden) v.setOnClickPendingIntent(R.id.title, Widgets.open(ctx, code(id, 5), "NOTIZEN", "open:${n.id}"))
        else v.setOnClickPendingIntent(R.id.title, Widgets.open(ctx, code(id, 5), "NOTIZEN"))
        v.setOnClickPendingIntent(R.id.new_note, Widgets.open(ctx, code(id, 6), "NOTIZEN", "new"))
        v.setOnClickPendingIntent(R.id.new_check, Widgets.open(ctx, code(id, 7), "NOTIZEN", "newcheck"))
        return Widgets.styled(ctx, v, listOf(R.id.title to 15f) to 2, listOf(R.id.pinned to 14f, R.id.new_note to 14f, R.id.new_check to 14f) to 0,
            chips = listOf(R.id.new_note, R.id.new_check))
    }

    fun tickNoteItem(ctx: Context, widget: Int, item: Int) {
        Store.load(ctx)
        if (AppLock.hidesNotes(ctx)) return
        val n = noteFor(ctx, widget) ?: return
        if (!n.checklist || item !in n.items.indices) return
        Store.upsertNote(n.copy(items = n.items.mapIndexed { i, s -> if (i == item) s.copy(done = !s.done) else s }))
    }

    /** Note ⋮ › „Auf Startbildschirm“: asks the launcher to place a Notiz widget showing this note. */
    fun pinNote(ctx: Context, noteId: Long): Boolean {
        val m = AppWidgetManager.getInstance(ctx)
        if (!m.isRequestPinAppWidgetSupported) return false
        val cb = Intent(ctx, NoteWidget::class.java).setAction(PINNED).setData(uri(PINNED, noteId)).putExtra("note", noteId)
        val pi = PendingIntent.getBroadcast(ctx, 0, cb, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        return runCatching { m.requestPinAppWidget(ComponentName(ctx, NoteWidget::class.java), null, pi) }.getOrDefault(false)
    }

    // ---------- Gewohnheiten ----------
    private fun habits(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_habits)
        val p = Widgets.pal(ctx)
        val d = LocalDate.now()
        val hidden = AppLock.hidesAll(ctx)
        val list = if (hidden) emptyList() else Store.habits.filter { it.due(d) && !it.pausedOn(d) }.take(6)
        val done = list.count { it.doneOn(d) }
        v.setTextViewText(R.id.title, if (list.isEmpty()) "Gewohnheiten" else "Gewohnheiten · $done von ${list.size}")
        v.removeAllViews(R.id.cells)
        list.forEach { h ->
            val c = Widgets.rv(ctx, R.layout.widget_habit_cell)
            val on = h.doneOn(d)
            c.setTextViewText(R.id.circle, if (on) "✓" else h.emoji.ifBlank { h.name.take(1).uppercase() })
            c.setTextViewText(R.id.hname, h.name)
            c.setTextColor(R.id.hname, p.text[0])
            c.setTextViewTextSize(R.id.hname, android.util.TypedValue.COMPLEX_UNIT_SP, 12f * Widgets.textScale(ctx))
            if (on && android.os.Build.VERSION.SDK_INT >= 31) {
                c.setInt(R.id.circle, "setBackgroundResource", R.drawable.widget_chip_white)
                c.setColorStateList(R.id.circle, "setBackgroundTintList", android.content.res.ColorStateList.valueOf(h.color or (0xFF shl 24)))
                c.setTextColor(R.id.circle, 0xFFFFFFFF.toInt())
            } else {
                Widgets.chip(c, R.id.circle, p)
                c.setTextColor(R.id.circle, if (on) p.text[2] else p.text[0])
            }
            c.setOnClickPendingIntent(R.id.hcell, bc(ctx, HabitWidget::class.java, HABIT, id, h.id) { it.putExtra("habit", h.id) })
            v.addView(R.id.cells, c)
        }
        v.setViewVisibility(R.id.empty, if (list.isEmpty()) View.VISIBLE else View.GONE)
        v.setTextViewText(R.id.empty, if (hidden) LOCKED else "Heute keine Gewohnheiten")
        v.setOnClickPendingIntent(R.id.title, Widgets.open(ctx, code(id, 2), "AUFGABEN", "habits"))
        v.setOnClickPendingIntent(R.id.empty, Widgets.open(ctx, code(id, 2), "AUFGABEN", "habits"))
        return Widgets.styled(ctx, v, listOf(R.id.title to 15f) to 2, listOf(R.id.empty to 14f) to 1)
    }

    // ---------- Musik ----------
    private fun music(ctx: Context, id: Int): RemoteViews {
        val v = Widgets.rv(ctx, R.layout.widget_music)
        val p = Widgets.pal(ctx)
        val cur = Music.current
        if (cur == null) {
            // after a restart: the remembered title (⏯ plays it on from where it stopped)
            val last = lastTitle(ctx)
            v.setTextViewText(R.id.title, last ?: "Musik")
            v.setTextViewText(R.id.artist, if (last != null) "Zuletzt gehört · ⏯ spielt weiter" else "Nichts wird gespielt")
            v.setProgressBar(R.id.prog, 1000, 0, false)
        } else {
            v.setTextViewText(R.id.title, Music.titleOf(cur))
            v.setTextViewText(R.id.artist, Music.artistOf(cur).ifBlank { "${Music.index + 1} von ${Music.queue.size}" })
            val (pos, dur) = runCatching { Music.position() }.getOrDefault(0 to 0)
            v.setProgressBar(R.id.prog, 1000, if (dur > 0) (pos * 1000L / dur).toInt().coerceIn(0, 1000) else 0, false)
            val cover = runCatching {
                val t = AudioLib.trackOrGuess(cur)
                AudioLib.coverFor(ctx, t.albumKey, cur, cur.parentFile)
            }.getOrNull()
            if (cover != null) v.setImageViewBitmap(R.id.cover, small(cover)) else v.setImageViewResource(R.id.cover, android.R.drawable.ic_media_play)
        }
        v.setImageViewResource(R.id.toggle, if (Music.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
        listOf(R.id.prev, R.id.toggle, R.id.next).forEach { v.setInt(it, "setColorFilter", p.text[0]) }
        if (cur == null) v.setInt(R.id.cover, "setColorFilter", p.text[1])
        fun svc(action: String, k: Int) = PendingIntent.getForegroundService(ctx, code(id, k),
            Intent(ctx, MusicService::class.java).setAction(action).setData(uri("music", action)), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        v.setOnClickPendingIntent(R.id.prev, svc("prev", 10))
        v.setOnClickPendingIntent(R.id.toggle, svc("toggle", 11))
        v.setOnClickPendingIntent(R.id.next, svc("next", 12))
        v.setOnClickPendingIntent(R.id.root, Widgets.open(ctx, code(id, 2), "MUSIK"))
        v.setOnClickPendingIntent(R.id.cover, Widgets.open(ctx, code(id, 2), "MUSIK"))
        return Widgets.styled(ctx, v, listOf(R.id.title to 15f) to 0, listOf(R.id.artist to 13f) to 1)
    }

    private fun lastTitle(ctx: Context): String? = runCatching {
        val o = org.json.JSONObject(File(ctx.filesDir, "music_last.json").readText())
        val q = o.optJSONArray("queue") ?: return@runCatching null
        val path = q.optString(o.optInt("index", 0).coerceIn(0, maxOf(0, q.length() - 1)))
        File(path).takeIf { it.isFile }?.let { Music.titleOf(it) }
    }.getOrNull()

    /** Widgets may only carry small pictures. */
    private fun small(b: Bitmap): Bitmap {
        val max = 192
        if (b.width <= max && b.height <= max) return b
        val s = max.toFloat() / maxOf(b.width, b.height)
        return Bitmap.createScaledBitmap(b, (b.width * s).toInt().coerceAtLeast(1), (b.height * s).toInt().coerceAtLeast(1), true)
    }

    // ---------- rows of the scrolling lists ----------
    class Row(val text: CharSequence, val head: Boolean = false, val fill: Intent? = null, val done: Boolean = false, val sub: Boolean = false)

    fun rows(ctx: Context, kind: String, id: Int): List<Row> {
        Store.load(ctx)
        return when (kind) {
            "tasks" -> {
                if (AppLock.hidesAll(ctx)) return emptyList()
                val sel = WCfg.str(ctx, id, "list") ?: WTasks.MYDAY
                val due = WCfg.bool(ctx, id, "due", true)
                val today = LocalDate.now().toEpochDay()
                WTasks.tasks(sel, WCfg.bool(ctx, id, "done", false)).map { t ->
                    val when_ = if (!due || t.due == null || t.done) "" else when {
                        t.due < today -> " · überfällig"
                        t.due == today -> " · heute"
                        t.due == today + 1 -> " · morgen"
                        else -> " · " + LocalDate.ofEpochDay(t.due).format(dayFmt)
                    }
                    Row((if (t.done) "✓  " else if (t.important) "★  " else "○  ") + t.title + when_, fill = Intent().putExtra("task", t.id), done = t.done)
                }
            }
            "agenda" -> {
                if (AppLock.hidesAll(ctx)) return emptyList()
                val today = LocalDate.now()
                val evs = runCatching { CalendarRepo.events(ctx, today, today.plusDays(30)) }.getOrDefault(emptyList())
                val zone = ZoneId.systemDefault()
                val out = mutableListOf<Row>()
                evs.groupBy { maxOf(it.startDate, today) }.toSortedMap().forEach { (d, list) ->
                    val name = when (d) { today -> "HEUTE"; today.plusDays(1) -> "MORGEN"; else -> d.format(dayFmt).uppercase(Locale.GERMANY) }
                    out += Row(name, head = true, fill = Intent().putExtra("action", "day:${d.toEpochDay()}"))
                    list.sortedWith(compareBy({ !it.allDay }, { it.begin })).forEach { e ->
                        val t = if (e.allDay) "Ganztägig" else Instant.ofEpochMilli(e.begin).atZone(zone).format(timeFmt)
                        out += Row("$t  ${e.title}" + if (e.location.isNotBlank()) " · ${e.location}" else "",
                            fill = Intent().putExtra("action", "day:${d.toEpochDay()}"))
                    }
                }
                out
            }
            "note" -> {
                if (AppLock.hidesNotes(ctx)) return emptyList()
                val n = noteFor(ctx, id) ?: return emptyList()
                if (!n.checklist) return emptyList()
                n.items.mapIndexed { i, s -> Row((if (s.done) "☑  " else "☐  ") + s.title, fill = Intent().putExtra("item", i), done = s.done) }
            }
            else -> Widgets.extraRows(ctx, kind, id)
        }
    }
}

/** Which tasks a widget shows: „Mein Tag“, „Wichtig“, „Geplant“, all, or one list. */
object WTasks {
    const val MYDAY = "@myday"
    const val IMPORTANT = "@important"
    const val PLANNED = "@planned"
    const val ALL = "@all"

    fun choices(): List<String> = listOf(MYDAY, IMPORTANT, PLANNED, ALL) + com.multiapp.screens.TaskListMeta.all()

    fun label(sel: String): String = when (sel) {
        MYDAY -> "Mein Tag"; IMPORTANT -> "Wichtig"; PLANNED -> "Geplant"; ALL -> "Alle Aufgaben"
        else -> com.multiapp.screens.TaskListMeta.label(sel)
    }

    fun openAction(sel: String): String? = if (sel.startsWith("@")) null else "list:$sel"
    fun addAction(sel: String): String = if (sel.startsWith("@")) "new" else "newin:$sel"

    /** Open tasks first (by own order, due date, age); with [showDone] the ones done today stay, ticked, at the end. */
    fun tasks(sel: String, showDone: Boolean): List<Task> {
        val today = LocalDate.now().toEpochDay()
        val startOfDay = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        fun match(t: Task) = when (sel) {
            MYDAY -> t.inMyDay || (t.due != null && t.due <= today)
            IMPORTANT -> t.important
            PLANNED -> t.due != null
            ALL -> true
            else -> t.list == sel
        }
        val all = Store.tasks.filter { match(it) }
        val open = all.filter { !it.done }.sortedWith(compareBy<Task>({ it.order ?: Long.MAX_VALUE }, { it.due ?: Long.MAX_VALUE }, { it.created }))
        val done = if (showDone) all.filter { it.done && (it.doneAt ?: 0L) >= startOfDay }.sortedByDescending { it.doneAt ?: 0L } else emptyList()
        return open + done
    }
}

/** Per-widget settings (list, note, month shown …). */
object WCfg {
    private fun p(ctx: Context) = ctx.getSharedPreferences("widget_cfg", Context.MODE_PRIVATE)
    fun str(ctx: Context, id: Int, k: String): String? = p(ctx).getString("$id.$k", null)
    fun bool(ctx: Context, id: Int, k: String, def: Boolean) = p(ctx).getBoolean("$id.$k", def)
    fun int(ctx: Context, id: Int, k: String, def: Int) = p(ctx).getInt("$id.$k", def)
    fun long(ctx: Context, id: Int, k: String, def: Long) = p(ctx).getLong("$id.$k", def)
    fun put(ctx: Context, id: Int, k: String, v: Any?) {
        val e = p(ctx).edit()
        when (v) {
            null -> e.remove("$id.$k")
            is String -> e.putString("$id.$k", v)
            is Boolean -> e.putBoolean("$id.$k", v)
            is Int -> e.putInt("$id.$k", v)
            is Long -> e.putLong("$id.$k", v)
        }
        e.apply()
    }
    fun forget(ctx: Context, ids: IntArray) {
        val e = p(ctx).edit()
        val keys = p(ctx).all.keys
        ids.forEach { id -> keys.filter { it.startsWith("$id.") }.forEach { e.remove(it) } }
        e.apply()
    }
}

class WidgetListService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        WidgetRows(applicationContext, intent.data?.pathSegments?.getOrNull(1) ?: "", intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0))
}

private class WidgetRows(val ctx: Context, val kind: String, val id: Int) : RemoteViewsService.RemoteViewsFactory {
    private var rows: List<MoreWidgets.Row> = emptyList()
    private var colors = intArrayOf(0xFF1A1B21.toInt(), 0xFF45464F.toInt(), 0xFF3755C3.toInt())
    private var scale = 1f

    override fun onCreate() {}
    override fun onDataSetChanged() {
        rows = runCatching { MoreWidgets.rows(ctx, kind, id) }.getOrDefault(emptyList())
        Widgets.forWidget(id) {
            colors = runCatching { Widgets.pal(ctx).text }.getOrDefault(colors)
            scale = Widgets.textScale(ctx)
        }
    }
    override fun onDestroy() { rows = emptyList() }
    override fun getCount() = rows.size
    override fun getViewAt(position: Int): RemoteViews {
        val r = rows.getOrNull(position) ?: return Widgets.rv(ctx, R.layout.widget_row)
        if (kind == "bmgrid") return Widgets.forWidget(id) { Widgets.gridCell(ctx, r, colors, scale) }
        val v = Widgets.forWidget(id) { Widgets.rv(ctx, if (r.head) R.layout.widget_row_head else R.layout.widget_row) }
        v.setTextViewText(R.id.row, r.text)
        v.setTextColor(R.id.row, if (r.head) colors[2] else if (r.done) colors[1] else colors[0])
        v.setTextViewTextSize(R.id.row, android.util.TypedValue.COMPLEX_UNIT_SP, (if (r.head) 12f else 15f) * scale)
        v.setInt(R.id.row, "setPaintFlags", if (r.done) Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG else Paint.ANTI_ALIAS_FLAG)
        r.fill?.let { v.setOnClickFillInIntent(R.id.row, it) }
        return v
    }
    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount() = 3
    override fun getItemId(position: Int) = position.toLong()
    override fun hasStableIds() = false
}

// ---------- the widget receivers ----------
private fun AppWidgetProvider.async(ctx: Context, work: (Context) -> Unit) {
    val app = ctx.applicationContext
    val done = goAsync()
    // saved at once, before Android may close the app (notes pick 5A)
    Thread { try { runCatching { work(app) }; runCatching { Store.flushSync() } } finally { done.finish() } }.start()
}

class TasksWidget : AppWidgetProvider() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == MoreWidgets.TICK) {
            val task = intent.getLongExtra("task", 0L)
            async(ctx) { c -> MoreWidgets.tickTask(c, task); MoreWidgets.refresh(c, TasksWidget::class.java); MoreWidgets.refresh(c, TaskListWidget::class.java) }
        } else super.onReceive(ctx, intent)
    }
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, TasksWidget::class.java, ids)
    override fun onDeleted(ctx: Context, ids: IntArray) = WCfg.forget(ctx, ids)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) =
        Widgets.updateAsync(this, ctx, m, TasksWidget::class.java, intArrayOf(id))
}

class TaskListWidget : AppWidgetProvider() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == MoreWidgets.TICK) {
            val task = intent.getLongExtra("task", 0L)
            async(ctx) { c -> MoreWidgets.tickTask(c, task); MoreWidgets.refresh(c, TaskListWidget::class.java); MoreWidgets.refresh(c, TasksWidget::class.java) }
        } else super.onReceive(ctx, intent)
    }
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, TaskListWidget::class.java, ids)
    override fun onDeleted(ctx: Context, ids: IntArray) = WCfg.forget(ctx, ids)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) =
        Widgets.updateAsync(this, ctx, m, TaskListWidget::class.java, intArrayOf(id))
}

class QuickTaskWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, QuickTaskWidget::class.java, ids)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) =
        Widgets.updateAsync(this, ctx, m, QuickTaskWidget::class.java, intArrayOf(id))
    override fun onDeleted(ctx: Context, ids: IntArray) = WCfg.forget(ctx, ids)
}

class AgendaWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, AgendaWidget::class.java, ids)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) =
        Widgets.updateAsync(this, ctx, m, AgendaWidget::class.java, intArrayOf(id))
    override fun onDeleted(ctx: Context, ids: IntArray) = WCfg.forget(ctx, ids)
}

class MonthWidget : AppWidgetProvider() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == MoreWidgets.MONTH) {
            val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
            val step = intent.getIntExtra("step", 0)
            if (id != -1) {
                WCfg.put(ctx, id, "off", if (step == 0) 0 else (WCfg.int(ctx, id, "off", 0) + step).coerceIn(-240, 240))
                async(ctx) { c -> Store.load(c); AppWidgetManager.getInstance(c).updateAppWidget(id, MoreWidgets.views(c, MonthWidget::class.java, id)) }
            }
        } else super.onReceive(ctx, intent)
    }
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, MonthWidget::class.java, ids)
    override fun onDeleted(ctx: Context, ids: IntArray) = WCfg.forget(ctx, ids)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) =
        Widgets.updateAsync(this, ctx, m, MonthWidget::class.java, intArrayOf(id))
}

class WeekWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, WeekWidget::class.java, ids)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) =
        Widgets.updateAsync(this, ctx, m, WeekWidget::class.java, intArrayOf(id))
    override fun onDeleted(ctx: Context, ids: IntArray) = WCfg.forget(ctx, ids)
}

class NoteWidget : AppWidgetProvider() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            MoreWidgets.NOTE_TICK -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                val item = intent.getIntExtra("item", -1)
                if (id != -1 && item >= 0) async(ctx) { c -> MoreWidgets.tickNoteItem(c, id, item); MoreWidgets.refresh(c, NoteWidget::class.java) }
            }
            // placed from the note's ⋮ › „Auf Startbildschirm“: this widget shows that note
            MoreWidgets.PINNED -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
                val note = intent.getLongExtra("note", 0L)
                if (id != -1 && note != 0L) {
                    WCfg.put(ctx, id, "note", note)
                    async(ctx) { c -> MoreWidgets.refresh(c, NoteWidget::class.java) }
                }
            }
            else -> super.onReceive(ctx, intent)
        }
    }
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, NoteWidget::class.java, ids)
    override fun onDeleted(ctx: Context, ids: IntArray) = WCfg.forget(ctx, ids)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) =
        Widgets.updateAsync(this, ctx, m, NoteWidget::class.java, intArrayOf(id))
}

class HabitWidget : AppWidgetProvider() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == MoreWidgets.HABIT) {
            val habit = intent.getLongExtra("habit", 0L)
            async(ctx) { c ->
                Store.load(c)
                if (!AppLock.hidesAll(c)) Habits.toggleToday(c, habit)
                MoreWidgets.refresh(c, HabitWidget::class.java)
            }
        } else super.onReceive(ctx, intent)
    }
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, HabitWidget::class.java, ids)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) =
        Widgets.updateAsync(this, ctx, m, HabitWidget::class.java, intArrayOf(id))
    override fun onDeleted(ctx: Context, ids: IntArray) = WCfg.forget(ctx, ids)
}

class MusicWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, MusicWidget::class.java, ids)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) =
        Widgets.updateAsync(this, ctx, m, MusicWidget::class.java, intArrayOf(id))
    override fun onDeleted(ctx: Context, ids: IntArray) = WCfg.forget(ctx, ids)
}
