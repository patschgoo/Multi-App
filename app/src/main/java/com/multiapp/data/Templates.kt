package com.multiapp.data

/** A starting point for a new note or checklist. */
data class NoteTemplate(
    val name: String,
    val checklist: Boolean,
    val body: String = "",
    val items: List<String> = emptyList(),
    val builtin: Boolean = false,
) {
    fun toNote(folder: String?) = Note(
        title = name, body = body, folder = folder, checklist = checklist,
        items = if (checklist) items.map { Step(it) }.ifEmpty { listOf(Step("")) } else emptyList(),
    )
}

object Templates {
    val builtins = listOf(
        NoteTemplate("Packliste Urlaub", true, items = listOf(
            "Personalausweis / Reisepass", "Tickets / Bordkarte", "Geldbörse, Bank- und Kreditkarte", "Krankenversicherungskarte",
            "Handy und Ladekabel", "Powerbank", "Kopfhörer", "Reiseadapter", "Medikamente", "Zahnbürste und Zahnpasta",
            "Duschgel und Shampoo", "Deo", "Sonnencreme", "Sonnenbrille", "Unterwäsche", "Socken", "T-Shirts", "Hosen",
            "Pullover / Jacke", "Schlafsachen", "Badesachen", "Schuhe", "Hausschlüssel", "Pflanzen gießen lassen", "Fenster zu, Herd aus",
        ), builtin = true),
        NoteTemplate("Packliste Wochenende", true, items = listOf(
            "Ausweis", "Geldbörse", "Handy und Ladekabel", "Zahnbürste", "Unterwäsche und Socken", "Wechselkleidung",
            "Schlafsachen", "Medikamente", "Schlüssel",
        ), builtin = true),
        NoteTemplate("Einkaufsliste", true, items = listOf(
            "Obst", "Gemüse", "Brot", "Milch", "Eier", "Käse", "Butter", "Kaffee", "Nudeln / Reis", "Getränke", "Drogerie",
        ), builtin = true),
        NoteTemplate("Umzug", true, items = listOf(
            "Alte Wohnung kündigen", "Umzugstermin festlegen", "Helfer oder Umzugsfirma", "Kartons besorgen", "Halteverbot beantragen",
            "Strom, Gas, Internet ummelden", "Nachsendeauftrag Post", "Adresse ändern (Bank, Versicherung, Arbeit)",
            "Ummelden beim Bürgeramt", "Wohnungsübergabe mit Protokoll", "Zählerstände notieren",
        ), builtin = true),
        NoteTemplate("Besprechung", false, body = "Datum: \nTeilnehmer: \n\nThemen:\n- \n\nEntscheidungen:\n- \n\nNächste Schritte:\n- ", builtin = true),
        NoteTemplate("Wochenplan", false, body = listOf("Montag", "Dienstag", "Mittwoch", "Donnerstag", "Freitag", "Samstag", "Sonntag")
            .joinToString("\n\n") { "$it:\n- " }, builtin = true),
        NoteTemplate("Rezept", false, body = "Portionen: \nZeit: \n\nZutaten:\n- \n\nZubereitung:\n1. ", builtin = true),
    )

    fun all(): List<NoteTemplate> = Store.templates + builtins

    /** Saves a note as a template; a template with the same name is replaced. */
    fun saveFrom(n: Note, name: String) {
        val t = NoteTemplate(name.trim().ifEmpty { n.displayTitle }, n.checklist, n.body, n.items.map { it.title }.filter { it.isNotBlank() })
        Store.templates.removeAll { it.name == t.name }
        Store.templates.add(0, t)
        Store.save()
    }

    fun delete(t: NoteTemplate) { Store.templates.removeAll { it.name == t.name }; Store.save() }
}
