package com.multiapp.ui

import com.multiapp.data.Tr

/** German singular/plural for counts: anz(1, "Termin") = "1 Termin", anz(3, "Termin") = "3 Termine". */
private val PLURAL = mapOf(
    "Termin" to "Termine", "Notiz" to "Notizen", "Datei" to "Dateien", "Foto" to "Fotos", "Video" to "Videos",
    "Element" to "Elemente", "Aufgabe" to "Aufgaben", "Checkliste" to "Checklisten", "Bild" to "Bilder", "Seite" to "Seiten",
    "Dokument" to "Dokumente", "Gewohnheit" to "Gewohnheiten", "Eintrag" to "Einträge", "App" to "Apps", "Lied" to "Lieder",
    "Tag" to "Tage", "Archiv" to "Archive", "Serie" to "Serien", "Band" to "Bände", "Liste" to "Listen", "Woche" to "Wochen",
    "Monat" to "Monate", "Album" to "Alben", "Minute" to "Minuten", "Stunde" to "Stunden", "Runde" to "Runden", "Marke" to "Marken", "Bestätigungscode" to "Bestätigungscodes", "Code" to "Codes", "Ausgabe" to "Ausgaben", "Betrag" to "Beträge", "Karte" to "Karten",
    "Folge" to "Folgen", "neue Folge" to "neue Folgen", "geteilte Liste" to "geteilte Listen",
)

/** In English the words arrive translated ("Event") and are written small: "1 event", "3 events", "2 entries". */
private fun english(n: Long, one: String): String {
    val w = if (one.length > 1 && one[1].isUpperCase()) one else one.replaceFirstChar { it.lowercaseChar() }
    return when {
        n == 1L || w.endsWith("series") -> w
        w.endsWith("y") && w.length > 1 && w[w.length - 2] !in "aeiou" -> w.dropLast(1) + "ies"
        w.endsWith("s") || w.endsWith("x") || w.endsWith("ch") || w.endsWith("sh") -> w + "es"
        else -> w + "s"
    }
}

private fun plural(n: Long, one: String): String = if (Tr.en) english(n, one) else if (n == 1L) one else PLURAL[one] ?: one
fun plural(n: Int, one: String): String = plural(n.toLong(), one)

/** "1 Termin", "2 Termine" */
fun anz(n: Int, one: String): String = "$n ${plural(n, one)}"
fun anz(n: Long, one: String): String = "$n ${plural(n, one)}"

/** "wird" for one, "werden" for more */
fun wird(n: Int) = if (Tr.en) "will be" else if (n == 1) "wird" else "werden"

/** Joins counted parts and leaves out the ones that are 0: parts(0 to "Notiz", 2 to "Checkliste") = "2 Checklisten". */
fun parts(vararg p: Pair<Int, String>, sep: String = ", "): String = p.filter { it.first != 0 }.joinToString(sep) { anz(it.first, it.second) }
