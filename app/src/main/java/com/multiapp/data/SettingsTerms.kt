package com.multiapp.data

/**
 * Words the settings search knows, per settings group (Einstellungen, look 4B): the real names of the switches,
 * choices and headings on each page plus a few everyday words. Kept here, apart from the screens, so that
 * SettingsTermsTest can check that every PrefSwitch / PrefChoice / Label title of the settings pages is findable.
 * A new setting needs its title added to its group here (the test fails otherwise).
 */
object SettingsTerms {
    val byGroup: Map<String, List<String>> = linkedMapOf(
        "look" to listOf(
            "Design", "Hell", "Dunkel", "Tiefschwarz", "Akzentfarbe", "Eigene Farbe", "Farben vom Hintergrundbild", "Farbstil", "Durchsichtig",
            "Farbverlauf", "Ecken", "Schrift", "Textgröße", "Designs", "Design teilen", "App-Symbol", "Eigene Symbole in der App-Liste", "App-Liste", "Eigene App", "Kachel-Stil", "Kacheln", "Ruhig", "Bunt",
            "Kompakt", "Klassisch", "Luftig", "Akzent", "Live", "Leicht", "Raster", "Anordnung", "Farbverlauf auf der Startseite", "Fertige Symbole",
            "Form", "Hintergrund", "Farbe", "Größe aller Raster", "Raster", "Pro Reihe", "Eigene Zahlen pro Reihe", "Zeilenhöhe in Listen", "Zeilenhöhe", "Eigene Zeilenhöhen", "Reihen zum Wischen", "Das Neueste groß oben", "Listen-Stil", "Flach", "Karten", "Farbe der Benachrichtigungen", "Bereichsfarbe", "Symbol", "Abstände",
            "Info-Zeile", "Inhalt der Start-Kacheln", "Seiten", "Farben in Einstellungen", "Einheitlich", "Milchglas",
        ),
        "lang" to listOf("Sprache der App", "Sprache", "Deutsch", "Englisch", "English", "Language", "Wie das Handy"),
        "start" to listOf(
            "Kachel-Ordner", "Ordner", "Bereiche in „Wechseln zu“", "Einstellungen immer zeigen", "Gleiche Reihenfolge wie die Startseite", "Ausgewählte zuerst",
            "Kacheln", "Reihenfolge", "Kacheln ausblenden", "Heute-Karte", "Begrüßung", "Spalten", "Kachelgröße", "Countdown", "Plus-Menü", "Plus",
            "Schnell anlegen", "Gewohnheiten auf der Heute-Karte", "Nächster Wecker", "Geburtstage", "Tipps", "Kurzbefehle", "App-Symbol gedrückt halten",
            "Schnelleinstellungen", "Textmenü", "Ausrechnen", "Als Aufgabe", "In Notiz", "Kachelfarben",
        ),
        "cal" to listOf(
            "Handy-Kalender verbinden", "Nur in Multi-App", "Feiertage", "Land", "Region", "Kalenderwoche", "KW", "Wochenstart", "Schulferien",
            "Zeiträume", "Erinnerung für Termine", "Wochenenden", "Termine im Monat", "Kalender abonnieren", "Abo", "Link", "webcal", "ics", "DAVx5",
            "CalDAV", "Nextcloud", "Bundesland / Region", "Welche Termine", "Termine im Monat als", "Wochenenden hervorheben",
            "Vergangene Tage abdunkeln", "Kalenderwochen anzeigen", "Stundenhöhe", "Jahresansicht", "Woche beginnt am", "Eigene Zeiträume",
            "Zählt als Urlaub", "Erinnerung bei ganztägigen Terminen", "Dauer", "Kalender", "Gewohnheiten im Urlaub pausieren", "Tagesnotiz", "Ganztägiges oben",
            "Fotos zu Terminen",
        ),
        "clock" to listOf(
            "Wecker", "Wecker-Ansicht", "Schlummern", "Verstummt", "Lautstärketasten", "Hinweis vor dem Wecker", "Timer", "Timer-Ton", "Timer vibrieren",
            "Timer-Vorlagen", "Vorlagen", "Eier", "Fokus", "Bist du wach?", "Wach-Aufgabe", "Rechenaufgabe", "Schütteln", "Analoge Uhr", "Sekunden",
            "Heimatzeit", "Weltuhr", "Orte der Weltuhr", "Orte pro Reihe", "Zeitzone", "Zwei Wochen", "Schicht",
        ),
        "tasks" to listOf(
            "Gewohnheiten in Aufgaben", "Reiter",
            "Datum im Titel", "Plane deinen Tag", "Morgen-Benachrichtigung", "Erledigte Aufgaben löschen", "Wischen", "Papierkorb für Notizen",
            "Versionen", "Notizen-Ansicht", "Notizen zeigen als", "Vorschau", "Sortierung", "Formatierung", "Markdown", "Fett", "Überschrift", "Volle Formatierung",
            "Text in Fotos lesen", "Texterkennung", "Schlagwörter", "Schlummern", "Priorität", "Datum im Titel erkennen", "Morgens „Plane deinen Tag“",
            "Erledigte Aufgaben nach 90 Tagen löschen", "Nach rechts wischen", "Nach links wischen", "Gewohnheit antippen öffnet", "Gewohnheiten", "Gewohnheiten pro Reihe",
            "Frühere Versionen", "Ansicht", "Farben der Notizen", "Notizfarben im Dunkeln", "Sortieren", "Schlagwörter als Chips",
        ),
        "files" to listOf(
            "Übersicht anpassen", "Anordnen", "Ausblenden", "Kacheln pro Reihe", "Speicher kompakt", "Zuletzt", "Versteckte Dateien", "Raster", "Dateien zeigen als", "Nur der obere Teil", "App und Zeit darunter", "Screenshots pro Reihe", "Apps zeigen als", "Künstler zeigen als", "Playlists zeigen als",
            "Sortieren", "Papierkorb", "Kopieren", "Passwörter", "Schlüssel", "Sensible Dateien", "Vorschau", "Groß", "Blöcke", "Papierkorb als Raster",
            "Screenshots", "Aufräumen", "Tabs", "In Tab kopieren", "Leere Ordner", "WhatsApp-Medien", "Alte Downloads", "Unbenutzte Apps", "Downloads: alle Dateien nach Tagen", "Alte Installer im Download-Ordner", "Scanner",
            "Scannen", "Seitengröße", "Papier", "A4", "Letter", "Start-Filter", "Startmodus", "Buch", "Ausweis", "Whiteboard", "Visitenkarte", "Kontakt",
            "Speicherort", "Eigene Betrachter verwenden", "Bild im Bild", "Video", "Nur Ton weiterspielen", "Tabs in Ordnern", "Passwort- und Schlüsseldateien normal zeigen", "Groß als Blöcke nach Art",
            "Cloud-Ordner in Dateien (online)", "Screenshots nach App filtern", "App-Symbol auf jeder Vorschau", "Geöffnete App merken",
            "Text in Screenshots lesen", "Alte Screenshots aufräumen", "Alt heißt älter als", "Automatisch auslösen", "Format", "Automatisch speichern",
            "Ordner fürs automatische Speichern", "Format fürs automatische Speichern", "Bereiche", "Scannen und Netzwerk", "Speicher", "Vor dem Löschen fragen",
        ),
        "gallery" to listOf(
            "Galerie", "Beim Öffnen zeigen", "Alben pro Reihe", "Fotos pro Reihe", "Ansicht", "Aussehen der Alben", "Alben sortieren", "Name der Alben zeigen",
            "Anzahl in den Alben zeigen", "Knöpfe über den Alben", "Erstes Album groß", "Ganze Fotos", "Fotos aufteilen nach", "Aufteilen nach", "Datum zeigen", "Tage beim Auswählen zeigen", "Tage", "Wochen", "Monate", "Jahre", "Ohne Aufteilung", "Datumszeilen", "Griff rechts", "Alben anheften", "Name zeigen", "Anzahl zeigen", "Favoriten, Große Dateien, Papierkorb", "Videos als Reihe", "Betrachter", "Fotostreifen", "Positionslinie", "Vor 1 Jahr", "Erinnerungen",
            "Ähnliche Fotos", "Unscharfe Fotos", "Orte", "Text in Fotos", "Personen", "Tiere", "Dinge", "Gleiche Person", "Gesichter", "Entdecken",
            "Standard-Galerie", "Medien verwalten", "„Vor 1 Jahr“ in Galerie › Fotos", "„Vor 1 Jahr“ auf der Heute-Karte", "Personen, Tiere und Dinge",
        ),
        "library" to listOf(
            "Titelbilder", "Cover", "Comics", "Manga", "Webtoons", "Bücher", "Bilder der Kapitel", "Bild aus dem Buch", "Online suchen", "AniList",
            "MangaDex", "Open Library", "Dokumente", "PDF", "Dokumente unter Alle", "Weiterlesen", "Ausgeblendet", "Lesemodus",
        ),
        "calc" to listOf(
            "Tastenform", "Tastenton", "Vibration", "Dezimalzeichen", "Nachkommastellen", "Brüche", "a/b", "Programmierer", "HEX", "Binär", "Hexadezimal",
            "Tasten", "Vibration beim Tippen", "Mehr", "Tab „Programmierer“",
        ),
        "tools" to listOf(
            "Werkzeuge anpassen", "Karten", "Ausblenden", "Reihenfolge", "PDF", "Bilder", "Videos", "Text", "QR erstellen", "Messen", "Lautstärke",
            "Werkzeug-Listen", "Liste mit Satz", "Gruppen, 2 pro Reihe", "Kompakt gruppiert", "3 pro Reihe", "Kurzbeschreibung in den Kacheln",
        ),
        "feel" to listOf(
            "Animationen", "Vibration", "Wischen zwischen Bereichen", "Konfetti", "Zurück", "Zurück-Geste", "Reiter", "Tabs", "Nach Nutzung sortieren",
            "Meistgenutzt", "Anheften", "Umrechner", "Werkzeuge", "Vorlagen", "Kacheln", "Plus-Menü", "Vibration bei Aktionen",
            "Zurück aus Dateien-Bereichen zur Startseite", "Letzten Tab merken", "Bereiche in „Wechseln zu“", "Einstellungen immer zeigen", "Gleiche Reihenfolge wie die Startseite", "Ausgewählte zuerst",
        ),
        "voice" to listOf("Aufnahmen von selbst in Text",
            "Sprache", "Sprechen", "Mikrofon", "Mikrofon in Eingabefeldern", "Spracheingabe", "Sprechen im Plus-Menü", "Schnell-Kachel Sprechen",
            "Plus gedrückt halten", "Diktieren", "Satzzeichen automatisch", "Sprachnotiz", "Mikrofon im Rechner", "Vorlesen", "Heute-Karte vorlesen",
            "Plane deinen Tag vorlesen", "Morgens vorlesen", "Ergebnis vorlesen", "Erinnerungen ansagen", "Kopfhörer", "Vorlesen im Textmenü", "Stimme",
            "Sprechtempo", "Probe hören", "Offline-Prüfung", "Spracherkennung", "Sprachausgabe", "Nur auf dem Gerät", "Gesprochene Satzzeichen",
            "„Vorlesen“ im Textmenü", "Bücher vorlesen",
        ),
        "widgets" to listOf(
            "Widgets", "Deckkraft", "Kacheln im Schnellmenü", "Schnelleinstellungen", "Neue Notiz", "QR-Code", "Aufgabenliste", "Termine-Widget", "Monat",
            "Woche", "Gewohnheiten-Widget", "Musik-Widget", "Android Auto", "Auto", "Notiz anheften", "Statusleiste", "Stil", "Farben", "Textgröße",
            "Ecken", "App-Widgets", "1 × 1", "1x1", "Kleines Widget", "Aussehen", "Hell oder dunkel",
        ),
        "lock" to listOf(
            "Sperre", "Fingerabdruck", "Passwort", "Berechtigungen", "Kalender-Zugriff", "Kontakte", "Alle Dateien", "Benachrichtigungen", "Datenschutz",
            "Bildschirmfoto", "Screenshot", "Letzte Apps", "Tresor", "Zugangsdaten", "Passwort-Generator", "Bestätigungscodes", "2FA", "Autofill",
            "Tresor und gesperrte Notizen schützen",
        ),
        "backup" to listOf(
            "Sichern", "Wiederherstellen", "Neues Handy", "Umzug", "Handywechsel", "Passwort für Sicherung", "Automatische Sicherung", "Google Drive",
            "Dropbox", "OneDrive", "Nextcloud", "SD-Karte", "USB-Stick", "Erinnern", "Sicherung fehlgeschlagen", "Frühere Stände", "Importieren",
            "Aus anderer App", "Umzug von alten Apps", "Alte Apps aufräumen", "Microsoft To Do", "Simple Notepad", "Google Keep", "Google Tasks", "Takeout", "Evernote", "ColorNote", "Todoist", "TickTick", "Notion",
            "Obsidian", "CSV", "Mit Passwort schützen", "Anhänge mitsichern", "Aufnahmen mitsichern", "Handy-Kalender mitsichern", "Sicherung als Datei",
        ),
        "sync" to listOf(
            "Abgleich", "Synchronisieren", "Sync", "Geräte verbinden", "Tablet", "Zweites Handy", "Liste teilen", "Geteilte Listen", "Aufgaben und Gewohnheiten",
            "Notizen", "Multi-App Kalender", "Tresor: Zugangsdaten und Karten", "Direkt im selben WLAN", "Abgleich nur im WLAN", "Server oder Ordner", "Name für die anderen",
        ),
        "online" to listOf(
            "Wetter", "Auch im Kalender (Tag und Liste)", "Ort für das Wetter", "Open-Meteo",
            "Podcasts", "Regeln für Podcasts", "Neue Folgen laden", "Nur im WLAN laden", "Gehörte löschen", "Nicht gehörte löschen", "Bücher-Server", "Komga", "Kavita", "Calibre",
            "Automatische Updates", "Währungskurse", "Schulferien", "Feiertage", "Titelbilder", "Internet", "Liedtexte", "LRCLIB", "Lyrics",
            "Abonnierte Kalender", "Abo", "webcal", "ics-Link",
        ),
        "about" to listOf(
            "Hilfe", "Einrichtung", "Updates", "Version", "Über", "Fehlerberichte", "Absturz", "Dein Jahr", "Jahresrückblick",
            "Welche Updates", "Ruhig", "Sofort", "Vor jedem Update sichern", "Damit Updates weiter gehen", "Entwickleroptionen", "Nicht verifizierte Entwickler",
        ),
    )

    /** The words of the group [key] (empty for an unknown key). */
    fun of(key: String): List<String> = byGroup[key].orEmpty()
}
