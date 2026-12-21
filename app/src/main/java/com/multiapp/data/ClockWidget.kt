package com.multiapp.data

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.view.View
import android.widget.RemoteViews
import com.multiapp.R

/** Home screen clock: time, date, next alarm and up to three places of the world clock. */
class ClockWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) = Widgets.updateAsync(this, ctx, m, ClockWidget::class.java, ids)

    companion object {
        fun views(ctx: Context): RemoteViews {
            Clock.load(ctx)
            val v = RemoteViews(ctx.packageName, R.layout.widget_clock)
            val next = Clock.upcoming()
            if (next != null) {
                v.setTextViewText(R.id.next, "⏰ " + next.second.format(java.time.format.DateTimeFormatter.ofPattern("EE HH:mm", java.util.Locale.GERMANY)))
                v.setViewVisibility(R.id.next, View.VISIBLE)
            } else v.setViewVisibility(R.id.next, View.GONE)
            val rows = listOf(Triple(R.id.p1, R.id.n1, R.id.c1), Triple(R.id.p2, R.id.n2, R.id.c2), Triple(R.id.p3, R.id.n3, R.id.c3))
            val places = Clock.places.take(3)
            rows.forEachIndexed { i, (row, name, clock) ->
                val p = places.getOrNull(i)
                if (p == null) v.setViewVisibility(row, View.GONE) else {
                    v.setViewVisibility(row, View.VISIBLE)
                    v.setTextViewText(name, p.name)
                    v.setString(clock, "setTimeZone", p.zone)
                }
            }
            v.setOnClickPendingIntent(R.id.root, Widgets.open(ctx, 40, "UHR", "tab:1"))
            v.setOnClickPendingIntent(R.id.time, Widgets.open(ctx, 41, "UHR", "tab:0"))
            return Widgets.styled(ctx, v, listOf(R.id.time to 48f) to 0, listOf(R.id.date to 14f, R.id.next to 14f) to 1,
                listOf(R.id.n1 to 14f, R.id.n2 to 14f, R.id.n3 to 14f, R.id.c1 to 14f, R.id.c2 to 14f, R.id.c3 to 14f) to 0)
        }
    }
}
