package com.multiapp.data

import com.multiapp.ui.anz

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Upcoming trips, holidays and events picked by hand, for the countdown on the start page. */
object Countdown {
    private val KEYWORDS = listOf(
        "✈", "🚆", "🏨", "flug", "flight", "urlaub", "reise", "ferien", "vacation", "holiday", "trip",
        "hotel", "konzert", "concert", "festival", "hochzeit", "wedding", "abflug", "kreuzfahrt",
    )

    data class Item(val ev: Ev, val days: Long, val label: String)

    fun isAuto(e: Ev): Boolean {
        val t = e.title.lowercase()
        if (KEYWORDS.any { t.contains(it) }) return true
        // Several whole days in a row usually mean time off or a trip.
        return e.allDay && e.id >= 0 && ChronoUnit.DAYS.between(e.startDate, e.endDate) >= 2
    }

    fun items(ctx: Context, pinned: Set<Long>, max: Int = 3): List<Item> {
        val today = LocalDate.now()
        val evs = CalendarRepo.events(ctx, today, today.plusDays(366))
        val now = System.currentTimeMillis()
        return evs.asSequence()
            .filter { it.begin > now || it.startDate.isAfter(today) }
            .filter { it.id in pinned || isAuto(it) || (it.id < 0 && !it.startDate.isAfter(today.plusDays(14))) }
            .distinctBy { it.id }
            .sortedBy { it.begin }
            .take(max)
            .map { e ->
                val d = ChronoUnit.DAYS.between(today, e.startDate)
                Item(e, d, label(e, d, now))
            }.toList()
    }

    fun label(e: Ev, days: Long, now: Long): String = when {
        days <= 0L -> {
            val h = (e.begin - now) / 3_600_000L
            if (e.allDay) "heute" else if (h >= 1) "in $h Std." else "in ${((e.begin - now) / 60_000L).coerceAtLeast(1)} Min."
        }
        days == 1L -> "morgen"
        days < 60 -> "noch ${anz(days, "Tag")}"
        else -> "in ${days / 7} Wochen"
    }

    fun date(e: Ev): LocalDate = Instant.ofEpochMilli(e.begin).atZone(ZoneId.systemDefault()).toLocalDate()
}
