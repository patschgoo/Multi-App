package com.multiapp.data

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.multiapp.R

/**
 * Home screen clock (pick 7B): Digital (time, date, next alarm, up to three places of the world clock), Analog or Groß
 * (time only), chosen per widget. A running timer or the stopwatch shows under the clock while it runs.
 * Tap the alarm: Wecker; a place: Weltuhr.
 */
class ClockWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, ClockWidget::class.java, ids)
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) =
        Widgets.updateAsync(this, ctx, m, ClockWidget::class.java, intArrayOf(id))
    override fun onDeleted(ctx: Context, ids: IntArray) = WCfg.forget(ctx, ids)

    companion object {
        /** 0 Digital, 1 Analog, 2 Groß */
        fun kind(ctx: Context, id: Int) = WCfg.int(ctx, id, "clock", 0)

        fun views(ctx: Context, id: Int): RemoteViews {
            Clock.load(ctx)
            val kind = kind(ctx, id)
            val v = Widgets.rv(ctx, when (kind) { 1 -> R.layout.widget_clock_analog; 2 -> R.layout.widget_clock_big; else -> R.layout.widget_clock })
            val next = Clock.upcoming()
            val small = Widgets.sizeDp(ctx, id).second < 110
            if (next != null && kind != 2) {
                v.setTextViewText(R.id.next, "⏰ " + next.second.format(java.time.format.DateTimeFormatter.ofPattern("EE HH:mm", java.util.Locale.GERMANY)))
                v.setViewVisibility(R.id.next, View.VISIBLE)
                v.setOnClickPendingIntent(R.id.next, Widgets.open(ctx, 42, "UHR", "tab:0"))
            } else v.setViewVisibility(R.id.next, View.GONE)
            timer(ctx, v, small && kind == 0)
            if (kind == 0) {
                val rows = listOf(Triple(R.id.p1, R.id.n1, R.id.c1), Triple(R.id.p2, R.id.n2, R.id.c2), Triple(R.id.p3, R.id.n3, R.id.c3))
                val places = if (small) emptyList() else Clock.places.take(3)
                rows.forEachIndexed { i, (row, name, clock) ->
                    val p = places.getOrNull(i)
                    if (p == null) v.setViewVisibility(row, View.GONE) else {
                        v.setViewVisibility(row, View.VISIBLE)
                        v.setTextViewText(name, p.name)
                        v.setString(clock, "setTimeZone", p.zone)
                        v.setOnClickPendingIntent(row, Widgets.open(ctx, 43 + i, "UHR", "tab:1"))
                    }
                }
            }
            v.setOnClickPendingIntent(R.id.root, Widgets.open(ctx, 40, "UHR", "tab:1"))
            if (kind == 1) v.setOnClickPendingIntent(R.id.analog, Widgets.open(ctx, 41, "UHR", "tab:0"))
            else v.setOnClickPendingIntent(R.id.time, Widgets.open(ctx, 41, "UHR", "tab:0"))
            val timerText = listOf(R.id.tname to 14f, R.id.chrono to 14f)
            return when (kind) {
                1 -> Widgets.styled(ctx, v, listOf(R.id.next to 13f) to 1, timerText to 2)
                2 -> Widgets.styled(ctx, v, listOf(R.id.time to 64f) to 0, listOf(R.id.date to 15f) to 1, timerText to 2)
                else -> Widgets.styled(ctx, v, listOf(R.id.time to 48f) to 0, listOf(R.id.date to 14f, R.id.next to 14f) to 1,
                    listOf(R.id.n1 to 14f, R.id.n2 to 14f, R.id.n3 to 14f, R.id.c1 to 14f, R.id.c2 to 14f, R.id.c3 to 14f) to 0, timerText to 2)
            }
        }

        /** The first running timer counts down, else the running stopwatch counts up (Android's own Chronometer). */
        private fun timer(ctx: Context, v: RemoteViews, hide: Boolean) {
            val t = Clock.timers.filter { it.running }.minByOrNull { it.remaining() }
            val sw = Clock.swStart != null
            if (hide || (t == null && !sw)) { v.setViewVisibility(R.id.timer, View.GONE); return }
            v.setViewVisibility(R.id.timer, View.VISIBLE)
            if (t != null) {
                v.setTextViewText(R.id.tname, "⏱ " + t.label.ifBlank { "Timer" })
                v.setChronometer(R.id.chrono, SystemClock.elapsedRealtime() + t.remaining(), null, true)
                v.setChronometerCountDown(R.id.chrono, true)
            } else {
                v.setTextViewText(R.id.tname, "⏱ Stoppuhr")
                v.setChronometer(R.id.chrono, SystemClock.elapsedRealtime() - Clock.swElapsed(), null, true)
                v.setChronometerCountDown(R.id.chrono, false)
            }
            v.setOnClickPendingIntent(R.id.timer, Widgets.open(ctx, 46, "UHR", if (t != null) "tab:2" else "tab:3"))
        }
    }
}
