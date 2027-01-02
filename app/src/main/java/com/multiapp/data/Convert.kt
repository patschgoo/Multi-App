package com.multiapp.data

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Turning one thing into another (picked together 2A): text lines into tasks that keep their date, a note into an
 * event, a task into a calendar slot, an event into a meeting note, a calculation into a note. Also the deadline
 * found in a scan (13A) and the QR label of a note (21A). Everything works offline.
 */
object Convert {
    private val dm = DateTimeFormatter.ofPattern("d.M.yyyy")

    /** One task per non-empty line; „morgen“, „am 3.2.“, „um 9 Uhr“ become the due date and stay out of the title. */
    fun tasksFromLines(text: String, list: String): List<Task> {
        val now = System.currentTimeMillis()
        return Importers.parseTasks(text).mapIndexed { i, (line, done) ->
            val r = DateParse.parse(line, Store.taskLists, shortcuts = false)
            val at = if (done) null else r.time?.let { t -> (r.date ?: LocalDate.now()).atTime(t).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() }?.takeIf { it > now }
            Task(id = System.nanoTime() + i, title = if (r.date != null) r.title else line, list = list, done = done,
                doneAt = if (done) now else null, due = r.date?.toEpochDay(), created = now + i, reminder = at, repeat = r.repeat)
        }
    }

    /** A note as an event draft: date and time from the text when it has one, the rest as the description. */
    fun eventFromNote(n: Note): EventDraft {
        val text = if (n.checklist) n.items.filter { it.title.isNotBlank() }.joinToString("\n") { "• " + it.title } else n.body
        val parsed = BookingParser.parse(listOf(n.title, text).filter { it.isNotBlank() }.joinToString("\n"))
        return parsed.copy(
            title = n.title.trim().ifBlank { parsed.title.ifBlank { text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(80).orEmpty() } },
            description = parsed.description.ifBlank { text.trim() },
        )
    }

    /** „Im Kalender einplanen“: on the due day (else today) at the next full hour, one hour long. */
    fun eventFromTask(t: Task): EventDraft {
        val day = t.dueDate?.takeIf { !it.isBefore(LocalDate.now()) } ?: LocalDate.now()
        val start = if (day == LocalDate.now()) LocalTime.now().plusHours(1).withMinute(0).withSecond(0).withNano(0).let { if (it.hour == 0) LocalTime.of(23, 0) else it }
        else LocalTime.of(9, 0)
        val desc = listOf(t.note.trim(), t.steps.filter { !it.done }.joinToString("\n") { "• " + it.title }).filter { it.isNotBlank() }.joinToString("\n\n")
        return EventDraft(title = t.title, description = desc, date = day, start = start, end = start.plusHours(1).let { if (it.isBefore(start)) LocalTime.of(23, 59) else it })
    }

    /** „Besprechungsnotiz“: the built-in Besprechung template with the event's title, day and place filled in. */
    fun meetingNote(e: Ev): Note {
        val tpl = Templates.builtins.firstOrNull { it.name == "Besprechung" }
        val day = e.startDate.format(dm) + if (e.allDay) "" else ", " + java.time.Instant.ofEpochMilli(e.begin).atZone(java.time.ZoneId.systemDefault()).toLocalTime().toString().take(5) + " Uhr"
        val body = (tpl?.body ?: "Datum: \nTeilnehmer: \n\nThemen:\n- \n\nEntscheidungen:\n- \n\nNächste Schritte:\n- ")
            .replaceFirst("Datum: ", "Datum: $day" + if (e.location.isNotBlank()) "\nOrt: ${e.location.trim()}" else "")
        return Note(title = "Besprechung: " + e.title.trim().ifBlank { "Termin" }, body = body)
    }

    /** A line of the Rechner („12 × 3 = 36“) as note text. */
    fun calcNote(line: String): String = Calc.show(line)

    // ---------- deadline in a scanned letter (13A) ----------

    data class Deadline(val date: LocalDate, val words: String)

    private val deadlineWords = Regex(
        "(?<![\\p{L}])(?:zahlbar\\s+bis|zahlungsziel|spätestens(?:\\s+(?:am|bis))?|fällig(?:\\s+(?:am|bis))?|frist(?:\\s+bis)?|einzureichen\\s+bis|" +
            "bis\\s+(?:zum|spätestens)|bitte\\s+bis|due(?:\\s+(?:date|by|on))?|deadline|payable\\s+by|no\\s+later\\s+than)(?![\\p{L}])",
        RegexOption.IGNORE_CASE,
    )

    /** The first date after words like „zahlbar bis“, „Frist“, „fällig am“ that lies ahead (up to two years); null when none. */
    fun deadline(text: String, today: LocalDate = LocalDate.now()): Deadline? {
        for (m in deadlineWords.findAll(text)) {
            val after = text.substring(m.range.last + 1, (m.range.last + 48).coerceAtMost(text.length)).trimStart(' ', ':', '.', '\t')
            val r = DateParse.parse(after.lineSequence().firstOrNull().orEmpty(), shortcuts = false, today = today)
            val d = r.date ?: continue
            if (d.isBefore(today) || d.isAfter(today.plusYears(2))) continue
            return Deadline(d, m.value.trim().replaceFirstChar { it.uppercase() })
        }
        return null
    }

    // ---------- QR label of a note (21A) ----------

    private const val LABEL = "MA-NOTIZ:"
    private val labelRx = Regex("$LABEL(\\d{3,20})")

    /** What the label carries: the title for any other scanner, and the note's number for Multi-App's own. */
    fun labelText(n: Note): String = n.displayTitle.take(60).let { if (n.locked) "Notiz" else it } + "\n" + LABEL + n.id

    /** The note a scanned label points to, or null for any other code. */
    fun labelNote(raw: String): Long? = labelRx.find(raw)?.groupValues?.get(1)?.toLongOrNull()

    fun dayText(d: LocalDate): String = d.format(dm)
}
