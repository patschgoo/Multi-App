package com.multiapp.ui

/** German singular/plural for counts: anz(1, "Termin") = "1 Termin", anz(3, "Termin") = "3 Termine". */
private val PLURAL = mapOf(
    "Termin" to "Termine", "Notiz" to "Notizen", "Datei" to "Dateien", "Foto" to "Fotos", "Video" to "Videos",
    "Element" to "Elemente", "Aufgabe" to "Aufgaben", "Checkliste" to "Checklisten", "Bild" to "Bilder", "Seite" to "Seiten",
    "Dokument" to "Dokumente", "Gewohnheit" to "Gewohnheiten", "Eintrag" to "Einträge", "App" to "Apps", "Lied" to "Lieder",
    "Tag" to "Tage", "Archiv" to "Archive", "Serie" to "Serien", "Band" to "Bände", "Liste" to "Listen", "Woche" to "Wochen",
    "Monat" to "Monate", "Album" to "Alben", "Minute" to "Minuten", "Stunde" to "Stunden", "Runde" to "Runden", "Marke" to "Marken", "Bestätigungscode" to "Bestätigungscodes", "Code" to "Codes", "Ausgabe" to "Ausgaben", "Betrag" to "Beträge", "Karte" to "Karten",
    "Folge" to "Folgen", "neue Folge" to "neue Folgen", "geteilte Liste" to "geteilte Listen",
)

fun plural(n: Int, one: String): String = if (n == 1) one else PLURAL[one] ?: one

/** "1 Termin", "2 Termine" */
fun anz(n: Int, one: String): String = "$n ${plural(n, one)}"
fun anz(n: Long, one: String): String = "$n ${if (n == 1L) one else PLURAL[one] ?: one}"

/** "wird" for one, "werden" for more */
fun wird(n: Int) = if (n == 1) "wird" else "werden"

/** Joins counted parts and leaves out the ones that are 0: parts(0 to "Notiz", 2 to "Checkliste") = "2 Checklisten". */
fun parts(vararg p: Pair<Int, String>, sep: String = ", "): String = p.filter { it.first != 0 }.joinToString(sep) { anz(it.first, it.second) }
