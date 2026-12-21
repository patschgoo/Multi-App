package com.multiapp.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.provider.CalendarContract
import android.provider.MediaStore
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * „Dein Jahr“ (picked 18A) and the Statistik for Aufgaben and Gewohnheiten (18B). Counted on the phone
 * from what the app already keeps; nothing is sent anywhere. The picture is only made when it is shared.
 */
object YearReview {
    data class Stat(val value: String, val label: String)
    data class Review(val year: Int, val stats: List<Stat>, val line: String)

    private fun ms(d: LocalDate) = d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Everything for [year]. Blocking (calendar and photos are read): call off the main thread. */
    fun build(ctx: Context, year: Int): Review {
        val from = LocalDate.of(year, 1, 1); val to = from.plusYears(1)
        val a = ms(from); val b = ms(to)
        val tasks = Store.tasks.filter { t -> t.done && (t.doneAt ?: 0L) in a until b }
        val notes = Store.notes.count { it.created in a until b }
        val e0 = from.toEpochDay(); val e1 = to.toEpochDay()
        val ticks = Store.habits.sumOf { h -> h.done.count { it in e0 until e1 } }
        val bestRun = Store.habits.maxOfOrNull { h -> longestRun(h.done.filter { it in e0 until e1 }.sorted()) } ?: 0
        val bestHabit = Store.habits.maxByOrNull { h -> h.done.count { it in e0 until e1 } }?.takeIf { h -> h.done.any { it in e0 until e1 } }
        val local = Store.localEvents.sumOf { e -> runCatching { LocalCal.occurrences(e, a, b).size }.getOrDefault(0) }
        val phone = if (CalendarRepo.canRead(ctx) && !CalendarRepo.offlineOnly(ctx)) runCatching {
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, a); ContentUris.appendId(it, b) }.build()
            ctx.contentResolver.query(uri, arrayOf(CalendarContract.Instances._ID), "${CalendarContract.Instances.VISIBLE} = 1", null, null)?.use { it.count } ?: 0
        }.getOrDefault(0) else 0
        val photos = runCatching {
            ctx.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media._ID),
                "${MediaStore.Images.Media.DATE_TAKEN} >= ? AND ${MediaStore.Images.Media.DATE_TAKEN} < ?", arrayOf(a.toString(), b.toString()), null)?.use { it.count }
        }.getOrNull() ?: 0
        // the month with the most finished tasks
        val busiest = tasks.groupBy { java.time.Instant.ofEpochMilli(it.doneAt ?: 0L).atZone(ZoneId.systemDefault()).monthValue }
            .maxByOrNull { it.value.size }?.key
        val stats = buildList {
            add(Stat("${tasks.size}", if (tasks.size == 1) "Aufgabe erledigt" else "Aufgaben erledigt"))
            if (notes > 0) add(Stat("$notes", if (notes == 1) "Notiz geschrieben" else "Notizen geschrieben"))
            if (local + phone > 0) add(Stat("${local + phone}", "Termine"))
            if (ticks > 0) add(Stat("$ticks", "Mal Gewohnheiten abgehakt"))
            if (bestRun > 1) add(Stat("$bestRun", "Tage am Stück, beste Serie"))
            if (photos > 0) add(Stat("$photos", if (photos == 1) "Foto" else "Fotos"))
        }
        val line = listOfNotNull(
            busiest?.let { "Fleißigster Monat: " + java.time.Month.of(it).getDisplayName(TextStyle.FULL, Locale.GERMAN) },
            bestHabit?.let { "Treueste Gewohnheit: " + (it.emoji.takeIf { e -> e.isNotBlank() }?.let { e -> "$e " } ?: "") + it.name },
        ).joinToString("\n")
        return Review(year, stats, line)
    }

    private fun longestRun(days: List<Long>): Int {
        var best = 0; var run = 0; var prev = Long.MIN_VALUE
        days.forEach { d -> run = if (d == prev + 1) run + 1 else 1; prev = d; if (run > best) best = run }
        return best
    }

    /** The review as a picture (1080 × 1350) in the cache's share folder, for „Teilen“. */
    fun picture(ctx: Context, r: Review, accent: Int): File {
        val w = 1080; val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val dark = blend(accent, 0xFF000000.toInt(), .55f)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), accent, dark, Shader.TileMode.CLAMP) })
        val white = 0xFFFFFFFF.toInt()
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white; alpha = 200; textSize = 40f }
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white; textSize = 96f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white; textSize = 92f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = white; alpha = 230; textSize = 44f }
        var y = 170f
        c.drawText("MULTI-APP", 90f, y, small); y += 120f
        c.drawText("Dein Jahr ${r.year}", 90f, y, title); y += 110f
        r.stats.take(6).forEach { s ->
            y += 30f
            c.drawText(s.value, 90f, y + 80f, big)
            c.drawText(s.label, 110f + big.measureText(s.value), y + 76f, label)
            y += 120f
        }
        y += 40f
        r.line.lines().filter { it.isNotBlank() }.forEach { l -> c.drawText(ellipsize(l, label, w - 180f), 90f, y, label); y += 64f }
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "Dein-Jahr-${r.year}.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return f
    }

    private fun ellipsize(t: String, p: Paint, max: Float): String {
        if (p.measureText(t) <= max) return t
        var s = t
        while (s.isNotEmpty() && p.measureText("$s…") > max) s = s.dropLast(1)
        return "$s…"
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(x: Int, s: Int) = (x shr s) and 0xFF
        fun mix(s: Int) = (ch(a, s) * (1 - t) + ch(b, s) * t).toInt()
        return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    // ---- Statistik (18B) ----

    /** One bar: its label and how many. */
    data class Bar(val label: String, val count: Int, val of: Int = 0)

    /** [span] 0 = this week by day, 1 = this month by week, 2 = this year by month. */
    private fun buckets(span: Int, today: LocalDate): List<Triple<String, LocalDate, LocalDate>> = when (span) {
        0 -> { val mon = today.minusDays(today.dayOfWeek.value - 1L)
            (0 until 7).map { i -> val d = mon.plusDays(i.toLong()); Triple(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.GERMAN).take(2), d, d.plusDays(1)) } }
        1 -> { val first = today.withDayOfMonth(1); val end = first.plusMonths(1)
            var s = first; val out = mutableListOf<Triple<String, LocalDate, LocalDate>>()
            while (s < end) { val e = minOf(end, s.plusDays(7L - (s.dayOfWeek.value - 1))); out += Triple("${s.dayOfMonth}.", s, e); s = e }
            out }
        else -> (1..12).map { m -> val s = LocalDate.of(today.year, m, 1); Triple(java.time.Month.of(m).getDisplayName(TextStyle.SHORT, Locale.GERMAN).take(3), s, s.plusMonths(1)) }
    }

    /** Finished tasks per day, week or month. */
    fun taskBars(span: Int, today: LocalDate = LocalDate.now()): List<Bar> = buckets(span, today).map { (l, s, e) ->
        val a = ms(s); val b = ms(e)
        Bar(l, Store.tasks.count { it.done && (it.doneAt ?: 0L) in a until b })
    }

    /** Habit ticks per day, week or month, with how many were due ([Bar.of]). */
    fun habitBars(span: Int, today: LocalDate = LocalDate.now()): List<Bar> = buckets(span, today).map { (l, s, e) ->
        var done = 0; var due = 0
        var d = s
        while (d < e && !d.isAfter(today)) {
            Store.habits.forEach { h ->
                if (h.due(d) && !h.pausedOn(d) && d.toEpochDay() >= h.created) { due++; if (h.doneOn(d)) done++ }
            }
            d = d.plusDays(1)
        }
        Bar(l, done, due)
    }

    /** Short summary over the same span: tasks done and created, or habits done of due. */
    fun taskSummary(span: Int, today: LocalDate = LocalDate.now()): Pair<Int, Int> {
        val bs = buckets(span, today); val a = ms(bs.first().second); val b = ms(bs.last().third)
        return Store.tasks.count { it.done && (it.doneAt ?: 0L) in a until b } to Store.tasks.count { it.created in a until b }
    }
}
