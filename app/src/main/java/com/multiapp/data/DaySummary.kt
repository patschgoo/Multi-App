package com.multiapp.data

import com.multiapp.ui.anz

import java.time.LocalDate

/**
 * „Vorlesen: dein Tag“: the spoken text of the Heute card, built from the same data the card shows
 * (Termine with times, Aufgaben for today, the countdown), in the card's order and only the parts that are on.
 * Plain Kotlin (tested on the JVM); [DayRead] gathers the data on the phone.
 */
object DaySummary {
    data class Event(val title: String, val allDay: Boolean, val hour: Int = 0, val minute: Int = 0)
    data class Count(val title: String, val label: String)

    data class Input(
        val date: LocalDate,
        /** the card's order: "cd" countdown, "ev" Termine, "tk" Aufgaben ("nt", the pinned note, is not read) */
        val order: List<String> = listOf("cd", "ev", "tk"),
        val showCountdown: Boolean = true,
        val showEvents: Boolean = true,
        val showTasks: Boolean = true,
        val events: List<Event> = emptyList(),
        val tasks: List<String> = emptyList(),
        val countdown: List<Count> = emptyList(),
        /** the card asks to connect the calendar instead of listing Termine */
        val calendarMissing: Boolean = false,
    )

    private val days = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")
    private val months = listOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")

    fun heading(d: LocalDate) = "Dein Tag am ${days[d.dayOfWeek.value - 1]}, ${d.dayOfMonth}. ${months[d.monthValue - 1]}."

    /** „9 Uhr“, „9 Uhr 30“, „14 Uhr 5“: how a German speech engine reads a time well. */
    fun time(h: Int, m: Int) = if (Tr.en) "%d:%02d".format(h, m) else if (m == 0) "$h Uhr" else "$h Uhr $m"

    /** The card's short countdown labels in full words: „in 3 Std.“ → „in 3 Stunden“. */
    fun label(l: String): String = if (Tr.en) l
        .replace(Regex("\\bin (\\d+) h\\b")) { "in ${it.groupValues[1]} hour" + if (it.groupValues[1] == "1") "" else "s" }
        .replace(Regex("\\bin (\\d+) min\\b")) { "in ${it.groupValues[1]} minute" + if (it.groupValues[1] == "1") "" else "s" }
    else l
        .replace(Regex("in 1 Std\\.")) { "in einer Stunde" }
        .replace(Regex("in (\\d+) Std\\.")) { "in ${it.groupValues[1]} Stunden" }
        .replace(Regex("in 1 Min\\.")) { "in einer Minute" }
        .replace(Regex("in (\\d+) Min\\.")) { "in ${it.groupValues[1]} Minuten" }

    /** A title as its own sentence (ends with a dot unless it already ends with . ! ? …). */
    private fun sentence(t: String): String {
        val s = t.trim().replace('\n', ' ')
        return if (s.isEmpty() || s.last() in ".!?…") s else "$s."
    }

    fun text(i: Input): String {
        val parts = mutableListOf(heading(i.date))
        var any = false
        for (k in i.order.distinct()) when (k) {
            "cd" -> if (i.showCountdown && i.countdown.isNotEmpty()) {
                any = true
                i.countdown.forEach { c -> parts += sentence("${c.title.trim()}: ${label(c.label)}") }
            }
            "ev" -> if (i.showEvents && !(i.calendarMissing && i.events.isEmpty())) {
                any = true
                if (i.events.isEmpty()) parts += "Heute keine Termine."
                else {
                    parts += if (i.events.size == 1) "Heute ein Termin." else "Heute ${anz(i.events.size, "Termin")}."
                    i.events.forEach { e ->
                        parts += sentence((if (e.allDay) "Ganztägig: " else "Um ${time(e.hour, e.minute)}: ") + e.title.trim().ifEmpty { "Ohne Titel" })
                    }
                }
            }
            "tk" -> if (i.showTasks) {
                any = true
                if (i.tasks.isEmpty()) parts += "Keine Aufgaben für heute."
                else {
                    parts += if (i.tasks.size == 1) "Eine Aufgabe für heute." else "${anz(i.tasks.size, "Aufgabe")} für heute."
                    i.tasks.forEach { t -> parts += sentence(t.ifBlank { "Ohne Titel" }) }
                }
            }
        }
        if (!any) parts += "Auf der Heute-Karte ist nichts zum Vorlesen eingeschaltet."
        return parts.joinToString("\n")
    }
}
