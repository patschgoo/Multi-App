package com.multiapp.data

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import java.io.FileOutputStream
import java.io.OutputStream
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Features 15A: „Drucken / als PDF“ for the calendar (Woche, Monat) and task lists. One renderer draws the pages with
 * [PdfDocument] on the paper the print dialog chose; Android's print dialog also offers „Als PDF speichern“.
 */
object PrintPages {
    /** One line in a day: an event (with [time] unless all-day, [color] of its calendar) or a task (with a box). */
    data class Item(val text: String, val time: String? = null, val color: Int? = null, val task: Boolean = false, val done: Boolean = false)
    data class Day(val date: LocalDate, val items: List<Item>, val holiday: String? = null)
    /** A row of a task list; [step] rows are indented under their task. */
    data class TaskRow(val text: String, val sub: String? = null, val done: Boolean = false, val step: Boolean = false)

    sealed class Job(val title: String, val landscape: Boolean) {
        class Week(title: String, val days: List<Day>) : Job(title, true)
        class Month(title: String, val month: YearMonth, val weekStart: Int, val days: Map<LocalDate, Day>) : Job(title, true)
        class Tasks(title: String, val rows: List<TaskRow>, val sub: String? = null) : Job(title, false)
    }

    private val DE = Locale.GERMANY
    private val fDayHead = DateTimeFormatter.ofPattern("EE d.M.", DE)
    private val fStamp = DateTimeFormatter.ofPattern("d.M.yyyy", DE)

    private val fTime = DateTimeFormatter.ofPattern("HH:mm", DE)

    /**
     * The days [from] … [toExcl] (exclusive) with events, holidays and due tasks, as a week page or ([month] set) a month
     * page. Reads the calendar: background thread.
     */
    fun calendar(ctx: Context, from: LocalDate, toExcl: LocalDate, month: YearMonth? = null): Job {
        val evs = runCatching { CalendarRepo.events(ctx, from, toExcl) }.getOrDefault(emptyList())
        val hol = runCatching { Holidays.between(from, toExcl.minusDays(1)) }.getOrDefault(emptyMap())
        val tasks = Store.tasks.toList()
        val z = java.time.ZoneId.systemDefault()
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { it.isBefore(toExcl) }.map { d ->
            val evItems = evs.filter { it.on(d) }.sortedWith(compareBy<Ev>({ !it.allDay }, { it.begin })).map { e ->
                val time = if (e.allDay || e.startDate != d) null else java.time.Instant.ofEpochMilli(e.begin).atZone(z).format(fTime)
                Item(e.title.ifBlank { "(Ohne Titel)" }, time, e.color)
            }
            val taskItems = tasks.filter { it.dueDate == d }.sortedBy { it.done }.map { Item(it.plainTitle.ifBlank { it.title }, task = true, done = it.done) }
            Day(d, evItems + taskItems, hol[d]?.joinToString(", ") { it.name })
        }.toList()
        return if (month != null) {
            Job.Month(month.atDay(1).format(DateTimeFormatter.ofPattern("LLLL yyyy", DE)).replaceFirstChar { it.uppercase() },
                month, Store.prefs.weekStart, days.associateBy { it.date })
        } else {
            val kw = from.get(java.time.temporal.WeekFields.ISO.weekOfWeekBasedYear())
            val last = toExcl.minusDays(1)
            Job.Week("Woche $kw · " + from.format(DateTimeFormatter.ofPattern("d.M.", DE)) + "–" + last.format(DateTimeFormatter.ofPattern("d.M.yyyy", DE)), days)
        }
    }

    /** A task list with boxes: open tasks first (with their steps), then the done ones. */
    fun taskList(title: String, open: List<Task>, done: List<Task>): Job {
        val f = DateTimeFormatter.ofPattern("EE, d.M.yyyy", DE)
        fun rows(t: Task) = listOf(TaskRow(t.plainTitle.ifBlank { t.title }, buildList {
            t.dueDate?.let { add("fällig " + it.format(f)) }
            if (t.note.isNotBlank()) add(t.note.lines().first().take(80))
        }.joinToString(" · ").ifBlank { null }, t.done)) + t.steps.filter { it.title.isNotBlank() }.map { TaskRow(it.title, done = it.done, step = true) }
        val sub = "${open.size} offen" + (if (done.isNotEmpty()) " · ${done.size} erledigt" else "") + " · Stand " + LocalDate.now().format(fStamp)
        return Job.Tasks(title, open.flatMap(::rows) + done.flatMap(::rows), sub)
    }

    /** Opens Android's print dialog for [job] (choose a printer or „Als PDF speichern“). */
    fun print(ctx: Context, job: Job): Boolean {
        val pm = ctx.getSystemService(PrintManager::class.java) ?: return false
        val media = if (job.landscape) PrintAttributes.MediaSize.ISO_A4.asLandscape() else PrintAttributes.MediaSize.ISO_A4
        val attrs = PrintAttributes.Builder().setMediaSize(media).setColorMode(PrintAttributes.COLOR_MODE_COLOR).build()
        val name = job.title.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().ifBlank { "Multi-App" }
        return runCatching {
            pm.print(name, object : PrintDocumentAdapter() {
                var w = 842; var h = 595
                override fun onLayout(old: PrintAttributes?, new: PrintAttributes, cancel: CancellationSignal?, cb: LayoutResultCallback, extras: Bundle?) {
                    if (cancel?.isCanceled == true) { cb.onLayoutCancelled(); return }
                    val m = new.mediaSize ?: media
                    // mils (1/1000 inch) to PDF points (1/72 inch)
                    val nw = (m.widthMils * 72 / 1000).coerceAtLeast(200); val nh = (m.heightMils * 72 / 1000).coerceAtLeast(200)
                    val changed = nw != w || nh != h
                    w = nw; h = nh
                    cb.onLayoutFinished(PrintDocumentInfo.Builder("$name.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN).build(), changed)
                }
                override fun onWrite(pages: Array<out PageRange>?, dest: ParcelFileDescriptor, cancel: CancellationSignal?, cb: WriteResultCallback) {
                    runCatching { FileOutputStream(dest.fileDescriptor).use { write(job, it, w, h) } }
                        .onSuccess { cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) }
                        .onFailure { cb.onWriteFailed(it.message) }
                }
            }, attrs)
        }.isSuccess
    }

    /** Draws [job] on pages of [w] × [h] points into [out]. */
    fun write(job: Job, out: OutputStream, w: Int, h: Int) {
        val doc = PdfDocument()
        try {
            val r = Pages(doc, w, h)
            when (job) {
                is Job.Week -> week(r, job)
                is Job.Month -> month(r, job)
                is Job.Tasks -> tasks(r, job)
            }
            r.finish()
            doc.writeTo(out)
        } finally { doc.close() }
    }

    // ---------------------------------------------------------------- drawing

    private const val M = 32f

    private class Pages(val doc: PdfDocument, val w: Int, val h: Int) {
        private var page: PdfDocument.Page? = null
        private var no = 0
        val c: Canvas get() = page!!.canvas
        fun next(): Canvas {
            finish()
            no++
            page = doc.startPage(PdfDocument.PageInfo.Builder(w, h, no).create())
            // page number and date at the bottom
            c.drawText("Multi-App · " + LocalDate.now().format(fStamp) + " · Seite $no", M, h - 14f, paint(7.5f, Color.GRAY))
            return c
        }
        fun finish() { page?.let { doc.finishPage(it) }; page = null }
    }

    private fun paint(size: Float, color: Int = Color.BLACK, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    private fun line(color: Int = Color.LTGRAY, width: Float = 0.6f) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; strokeWidth = width; style = Paint.Style.STROKE }

    /** Words of [text] in lines of at most [w] points; at most [max] lines, the last one ends with „…“ when cut. */
    internal fun wrap(text: String, p: Paint, w: Float, max: Int): List<String> {
        val words = ArrayDeque(text.replace('\n', ' ').split(' ').filter { it.isNotEmpty() })
        val out = mutableListOf<String>()
        var cur = ""
        while (words.isNotEmpty() && out.size < max) {
            val word = words.first()
            val t = if (cur.isEmpty()) word else "$cur $word"
            when {
                p.measureText(t) <= w -> { cur = t; words.removeFirst() }
                cur.isNotEmpty() -> { out += cur; cur = "" }
                else -> {
                    // one word longer than the line: cut it
                    val n = p.breakText(word, true, w, null).coerceIn(1, word.length)
                    out += word.take(n); words.removeFirst()
                    if (n < word.length) words.addFirst(word.drop(n))
                }
            }
        }
        if (cur.isNotEmpty()) { if (out.size < max) out += cur else words.addFirst(cur) }
        if (words.isNotEmpty() && out.isNotEmpty()) out[out.lastIndex] = ellipsize(out.last(), p, w)
        return out
    }

    /** [s] as it is when it fits in [w], else shortened with „…“. */
    private fun fit(s: String, p: Paint, w: Float): String = if (p.measureText(s) <= w) s else ellipsize(s, p, w)

    private fun ellipsize(s: String, p: Paint, w: Float): String {
        if (p.measureText("$s…") <= w) return "$s…"
        var t = s
        while (t.isNotEmpty() && p.measureText("$t…") > w) t = t.dropLast(1)
        return "$t…"
    }

    private fun box(c: Canvas, x: Float, y: Float, s: Float, done: Boolean) {
        c.drawRect(RectF(x, y, x + s, y + s), line(Color.DKGRAY, 0.8f))
        if (done) {
            val p = line(Color.DKGRAY, 1.1f)
            c.drawLine(x + s * 0.2f, y + s * 0.55f, x + s * 0.42f, y + s * 0.78f, p)
            c.drawLine(x + s * 0.42f, y + s * 0.78f, x + s * 0.82f, y + s * 0.22f, p)
        }
    }

    /** Draws one day's lines into the box from [top] to [bottom]; what does not fit becomes „+N weitere“. */
    private fun items(c: Canvas, items: List<Item>, x: Float, top: Float, bottom: Float, w: Float, size: Float, maxLines: Int) {
        val p = paint(size); val pt = paint(size * 0.9f, Color.DKGRAY); val pd = paint(size, Color.GRAY)
        val lh = size * 1.25f
        var y = top
        items.forEachIndexed { i, it ->
            val textX = x + if (it.task) size + 3f else 4f
            val first = if (!it.task && it.time != null) it.time + " " else ""
            val lines = wrap(first + it.text, p, w - (textX - x), maxLines)
            val need = lines.size * lh + 2f
            if (y + need > bottom - lh && i < items.lastIndex || y + need > bottom) {
                c.drawText("+${items.size - i} weitere", x + 2f, y + size, pt)
                return
            }
            if (it.task) box(c, x + 1f, y + 1.5f, size - 1f, it.done)
            else c.drawRect(x, y + 1f, x + 2f, y + lines.size * lh, Paint().apply { color = (it.color ?: Color.GRAY) or 0xFF000000.toInt() })
            lines.forEachIndexed { k, l -> c.drawText(l, textX, y + size + k * lh, if (it.task && it.done) pd else p) }
            y += need
        }
    }

    private fun header(c: Canvas, w: Int, title: String, sub: String? = null): Float {
        c.drawText(title, M, M + 16f, paint(16f, bold = true))
        if (sub != null) c.drawText(sub, M, M + 30f, paint(9f, Color.DKGRAY))
        return M + if (sub != null) 40f else 28f
    }

    private fun week(r: Pages, job: Job.Week) {
        val c = r.next()
        val top = header(c, r.w, job.title)
        val n = job.days.size.coerceAtLeast(1)
        val colW = (r.w - 2 * M) / n
        val bottom = r.h - 30f
        val hp = paint(9.5f, bold = true); val hol = paint(8f, Color.rgb(170, 60, 50))
        job.days.forEachIndexed { i, d ->
            val x = M + i * colW
            c.drawRect(RectF(x, top, x + colW, bottom), line())
            c.drawText(d.date.format(fDayHead), x + 4f, top + 13f, hp)
            var y = top + 18f
            d.holiday?.let { c.drawText(fit(it, hol, colW - 8f), x + 4f, y + 8f, hol); y += 11f }
            c.drawLine(x, y, x + colW, y, line())
            items(c, d.items, x + 3f, y + 4f, bottom - 3f, colW - 6f, 8.5f, 4)
        }
    }

    private fun month(r: Pages, job: Job.Month) {
        val c = r.next()
        val top = header(c, r.w, job.title)
        val ws = job.weekStart.coerceIn(1, 7)
        val first = job.month.atDay(1)
        val start = first.minusDays(((first.dayOfWeek.value - ws + 7) % 7).toLong())
        val weeks = (java.time.temporal.ChronoUnit.DAYS.between(start, first).toInt() + job.month.lengthOfMonth() + 6) / 7
        val colW = (r.w - 2 * M) / 7
        val headH = 14f
        val rowH = (r.h - 30f - top - headH) / weeks
        val hp = paint(8.5f, Color.DKGRAY, bold = true)
        (0 until 7).forEach { k ->
            val dow = java.time.DayOfWeek.of((ws - 1 + k) % 7 + 1)
            c.drawText(dow.getDisplayName(java.time.format.TextStyle.SHORT, DE), M + k * colW + 4f, top + 10f, hp)
        }
        val num = paint(9f, bold = true); val other = paint(9f, Color.LTGRAY); val hol = paint(7f, Color.rgb(170, 60, 50))
        for (wk in 0 until weeks) for (k in 0 until 7) {
            val d = start.plusDays((wk * 7 + k).toLong())
            val x = M + k * colW; val y = top + headH + wk * rowH
            c.drawRect(RectF(x, y, x + colW, y + rowH), line())
            val inMonth = YearMonth.from(d) == job.month
            c.drawText("${d.dayOfMonth}", x + 3f, y + 10f, if (inMonth) num else other)
            if (!inMonth) continue
            val day = job.days[d] ?: continue
            day.holiday?.let { c.drawText(fit(it, hol, colW - 22f), x + 18f, y + 9.5f, hol) }
            items(c, day.items, x + 2f, y + 13f, y + rowH - 1f, colW - 4f, 7f, 1)
        }
    }

    private fun tasks(r: Pages, job: Job.Tasks) {
        var c = r.next()
        var y = header(c, r.w, job.title, job.sub) + 6f
        val size = 11f
        val p = paint(size); val pd = paint(size, Color.GRAY); val ps = paint(8.5f, Color.DKGRAY)
        val lh = size * 1.3f
        val bottom = r.h - 34f
        job.rows.forEach { row ->
            val indent = if (row.step) 22f else 0f
            val textX = M + indent + size + 8f
            val lines = wrap(row.text, p, r.w - M - textX, 6)
            val need = lines.size * lh + (if (row.sub != null) 11f else 0f) + 7f
            if (y + need > bottom) { c = r.next(); y = M + 6f }
            box(c, M + indent, y + 1f, size, row.done)
            lines.forEachIndexed { k, l -> c.drawText(l, textX, y + size - 0.5f + k * lh, if (row.done) pd else p) }
            var yy = y + lines.size * lh
            row.sub?.let { c.drawText(it, textX, yy + 7f, ps); yy += 11f }
            y = yy + 7f
        }
        if (job.rows.isEmpty()) c.drawText("Keine Aufgaben", M, y + size, pd)
    }
}
