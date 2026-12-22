package com.multiapp.data

import java.time.LocalDate

/**
 * The text Microsoft To Do makes for „Kopie senden“ (read from its own app, 2.178): the list name, an empty line, then
 * "  ❏ Aufgabe (Morgen) ✭" with two spaces for a task and "   ❏ Schritt" with three for its steps; "✔" means done.
 * „Mein Tag“, „Wichtig“ and the like have the name of the list as a line of its own above its tasks. Pure (unit-tested).
 */
object ToDoText {
    data class Item(val title: String, val done: Boolean = false, val important: Boolean = false, val due: LocalDate? = null,
        val steps: List<Step> = emptyList(), val list: String? = null)
    data class Copy(val name: String?, val items: List<Item>)

    private val LINE = Regex("""^(\s*)([❏❑✔])\s+(.*\S)\s*$""")
    private val STAR = Regex("""\s*[✭★✯✰]\s*$""")
    private val DUE = Regex("""\s+\(([^()]{3,30})\)$""")

    /** null when [text] is not such a copy. */
    fun parse(text: String, today: LocalDate = LocalDate.now()): Copy? {
        val lines = text.lines()
        if (lines.none { l -> l.trimStart().let { it.startsWith("❏ ") || it.startsWith("❑ ") } || Regex("^ {2,3}✔ ").containsMatchIn(l) }) return null
        var name: String? = null
        var list: String? = null
        val out = mutableListOf<Item>()
        lines.forEachIndexed { i, raw ->
            if (raw.isBlank()) return@forEachIndexed
            val m = LINE.find(raw)
            if (m == null) {
                val t = raw.trim()
                if (i == lines.indexOfFirst { it.isNotBlank() }) name = t
                // a day as a heading („Geplant“) is no list, the tasks have the day behind their title
                else list = t.takeIf { day(it, today) == null }
                return@forEachIndexed
            }
            val done = m.groupValues[2] == "✔"
            var t = m.groupValues[3]
            if (m.groupValues[1].length >= 3 && out.isNotEmpty()) {
                out[out.lastIndex] = out.last().let { it.copy(steps = it.steps + Step(t, done)) }
                return@forEachIndexed
            }
            val star = STAR.containsMatchIn(t)
            if (star) t = t.replace(STAR, "")
            val d = DUE.find(t)
            val due = d?.let { day(it.groupValues[1], today) }
            if (due != null) t = t.removeRange(d.range)
            out += Item(t.trim(), done, star, due, list = list)
        }
        return Copy(name, out).takeIf { out.isNotEmpty() }
    }

    private val MONTHS = listOf(listOf("jan", "jän"), listOf("feb"), listOf("mär", "mar", "mrz"), listOf("apr"), listOf("mai", "may"), listOf("jun"),
        listOf("jul"), listOf("aug"), listOf("sep"), listOf("okt", "oct"), listOf("nov"), listOf("dez", "dec"))

    /** „Heute“, „Mi., 24. Dez.“, „Dec 24, 2025“: the day; without a year it is this year's. */
    fun day(s: String, today: LocalDate): LocalDate? {
        when (s.trim().lowercase()) {
            "heute", "today" -> return today
            "morgen", "tomorrow" -> return today.plusDays(1)
            "gestern", "yesterday" -> return today.minusDays(1)
        }
        // the weekday at the front is of no use
        val t = s.trim().lowercase().replace(Regex("""^\p{L}+\.?,\s*"""), "")
        val m = Regex("""^(\d{1,2})\.?\s+(\p{L}{3,9})\.?,?(?:\s+(\d{4}))?$""").find(t)
        val e = Regex("""^(\p{L}{3,9})\.?\s+(\d{1,2})(?:,?\s+(\d{4}))?$""").find(t)
        val (d, mon, y) = when {
            m != null -> m.destructured
            e != null -> Regex("(.*) (.*) (.*)").find("${e.groupValues[2]} ${e.groupValues[1]} ${e.groupValues[3]}")!!.destructured
            else -> return null
        }
        val month = MONTHS.indexOfFirst { l -> l.any { mon.startsWith(it) } } + 1
        if (month == 0) return null
        return runCatching { LocalDate.of(y.ifEmpty { null }?.toInt() ?: today.year, month, d.toInt()) }.getOrNull()
    }

    /**
     * What an older version made of the same copy: every step a task of its own, the signs left in the title and the
     * list name as a task. Found by the "❏" in the title; the ones made in the same moment belong to them.
     */
    fun leftovers(tasks: List<Task>, copy: Copy): List<Task> {
        val names = copy.items.flatMap { i -> listOf(i.title) + i.steps.map { it.title } }.toSet() + listOfNotNull(copy.name)
        fun plain(t: String) = parse(t)?.items?.firstOrNull()?.title ?: t
        val signed = tasks.filter { it.title.startsWith("❏ ") && plain(it.title) in names }
        if (signed.isEmpty()) return emptyList()
        return tasks.filter { t -> t in signed || (t.title in names && t.steps.isEmpty() && signed.any { kotlin.math.abs(it.created - t.created) < 1000 }) }
    }
}
