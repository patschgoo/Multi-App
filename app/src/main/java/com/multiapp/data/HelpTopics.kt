package com.multiapp.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One help chapter: title, short summary and the tips in it. */
class HelpTopic(val key: String, val title: String, val summary: String, val tips: List<Pair<String, String>>)

/** Text of the in-app help (Einstellungen › Hilfe). Keep it in step with the README. */
object Help {
    var show by mutableStateOf(false)
    /** Chapter to open directly (e.g. from "Hilfe zu …" in an area's menu), null = overview. */
    var topic by mutableStateOf<String?>(null)
    /** Text to put into the search field when the help opens. */
    var query by mutableStateOf("")

    fun open(topic: String? = null) { this.topic = topic; query = ""; show = true }

    /** Help chapter for each area of the app, for "Hilfe zu …" in its menu. */
    val forModule = mapOf("KALENDER" to "kalender", "AUFGABEN" to "aufgaben", "NOTIZEN" to "notizen", "DATEIEN" to "dateien",
        "RECHNER" to "rechner", "UHR" to "uhr", "ARCHIVE" to "archive", "APPS" to "apps", "WERKZEUGE" to "werkzeuge", "TRESOR" to "tresor", "GALERIE" to "galerie", "BIBLIOTHEK" to "bibliothek", "MUSIK" to "musik", "EINSTELLUNGEN" to "einstellungen")

    /** Small symbols that tips show inline, written as {name} in the text. */
    val symbolWords = mapOf("add" to "Plus", "apps" to "Raster", "search" to "Lupe", "eye" to "Auge", "tune" to "Regler", "more" to "Mehr", "palette" to "Palette")

    /** Text without the {symbol} marks, for searching and sharing. */
    fun plain(t: String) = Regex("\\{(\\w+)}").replace(t) { "" }.replace("  ", " ")

    /** Numbered steps for how-to tips ("chapter/tip"). */
    val steps: Map<String, List<String>> = mapOf(
        "kalender/Feiertage" to listOf("Einstellungen › Kalender und Feiertage öffnen", "Land und Region wählen", "Arten von Tagen ankreuzen"),
        "kalender/Neuer Termin" to listOf("Im Kalender auf {add} tippen", "Titel, Zeit und Erinnerung eintragen", "Speichern"),
        "notizen/Sperren" to listOf("Notiz öffnen", "Unten auf „Sperren“ tippen", "Passwort festlegen"),
        "sicherung/Sicherung als Datei" to listOf("Einstellungen › Sicherung öffnen", "„Jetzt sichern“ tippen", "Ort wählen, z. B. Google Drive"),
        "aufgaben/Löschen und Papierkorb" to listOf("In der Liste oben {more} tippen", "„Papierkorb“ wählen", "Lange auf einen Eintrag tippen", "Unten „Wiederherstellen“ tippen"),
        "sicherung/Automatische Sicherung" to listOf("Einstellungen › Sicherung öffnen", "„Auftrag hinzufügen“", "Was, wohin und wann wählen"),
        "sicherung/Neues Handy" to listOf("Einstellungen › Sicherung › „Neues Handy“", "„Senden“ (z. B. Quick Share) oder „Speichern“", "Auf dem neuen Handy die Datei öffnen und die APK darin antippen", "Multi-App öffnen › „Aus Sicherung wiederherstellen“ › dieselbe Datei"),
        "lesen/Comics" to listOf("Comic in Dateien antippen", "Oben auf die Art tippen: Seiten, Manga oder Webtoon", "„Für alle Comics in … merken“ angekreuzt lassen, damit alle Bände im Ordner so öffnen"),
        "galerie/Standard-Galerie" to listOf("Kamera öffnen und ein Foto machen", "Auf das kleine Vorschaubild tippen", "„Multi-App Galerie“ wählen", "„Immer“ tippen"),
        "galerie/Ordner ausblenden" to listOf("In der Galerie oben {more} tippen", "„Ordneroptionen“ wählen", "Haken beim Ordner entfernen"),
        "start/Kacheln" to listOf("Auf der Startseite oben {tune} tippen", "Mit den Pfeilen sortieren oder mit dem Auge ausblenden"),
        "einstellungen/Sperre" to listOf("Einstellungen › Sperre und Berechtigungen öffnen", "Ganze App oder nur Notizen wählen", "Fingerabdruck oder Passwort festlegen"),
        "netzwerk/Zugriff vom PC" to listOf("Dateien › Netzwerk öffnen", "„Zugriff vom PC“ einschalten", "Die angezeigte Adresse im Windows-Explorer eingeben"),
        "aufgaben/Wiederholen" to listOf("Aufgabe öffnen", "„Wiederholen“ tippen", "Muster wählen oder „Benutzerdefiniert …“"),
        "uhr/Wecker exportieren" to listOf("Uhr öffnen", "Oben {more} tippen", "„Wecker exportieren“ und einen Ort wählen"),
        "sprache/Einschalten" to listOf("Einstellungen › Sprache und Vorlesen öffnen", "Unter Offline-Prüfung fehlende deutsche Sprachdaten laden", "Die gewünschten Schalter einschalten"),
    )

    /**
     * Where a tip's "Hinführen" button goes: "set:<group>" opens a settings page,
     * "mod:<AREA>" opens an area of the app.
     */
    val jumps: Map<String, Pair<String, String>> = mapOf(
        "start/Heute-Karte" to ("Zur Startseite-Einstellung" to "set:start"),
        "start/Kacheln" to ("Zur Startseite-Einstellung" to "set:start"),
        "kalender/Ansichten" to ("Kalender öffnen" to "mod:KALENDER"),
        "kalender/Monatsansicht anpassen" to ("Zur Einstellung" to "set:cal"),
        "kalender/Feiertage" to ("Zur Einstellung" to "set:cal"),
        "kalender/KW und Wochenstart" to ("Zur Einstellung" to "set:cal"),
        "kalender/Neuer Termin" to ("Kalender öffnen" to "mod:KALENDER"),
        "aufgaben/Datum im Titel" to ("Zur Einstellung" to "set:tasks"),
        "aufgaben/Plane deinen Tag" to ("Zur Einstellung" to "set:tasks"),
        "notizen/Sperren" to ("Notizen öffnen" to "mod:NOTIZEN"),
        "notizenansicht/Ansicht" to ("Zur Einstellung" to "set:tasks"),
        "dateien/Ansicht" to ("Zur Einstellung" to "set:files"),
        "rechner/Rechner-Einstellungen" to ("Zur Einstellung" to "set:calc"),
        "sicherung/Sicherung als Datei" to ("Zur Sicherung" to "set:backup"),
        "sicherung/Automatische Sicherung" to ("Zur Sicherung" to "set:backup"),
        "sicherung/Wiederherstellen" to ("Zur Sicherung" to "set:backup"),
        "sicherung/Neues Handy" to ("Zur Sicherung" to "set:backup"),
        "einstellungen/Aussehen" to ("Zum Aussehen" to "set:look"),
        "einstellungen/Farben vom Hintergrundbild" to ("Zum Aussehen" to "set:look"),
        "einstellungen/Designs" to ("Zu den Designs" to "set:look"),
        "einstellungen/App-Symbol" to ("Zum App-Symbol" to "set:look"),
        "einstellungen/Bedienung" to ("Zur Bedienung" to "set:feel"),
        "einstellungen/Sperre" to ("Zur Sperre" to "set:lock"),
        "aufgaben/Listen" to ("Aufgaben öffnen" to "mod:AUFGABEN"),
        "notizen/Werkzeuge" to ("Notizen öffnen" to "mod:NOTIZEN"),
        "einstellungen/Widgets" to ("Zu den Widgets" to "set:widgets"),
        "einstellungen/Schnelleinstellungen" to ("Zu den Schnelleinstellungen" to "set:widgets"),
        "einstellungen/Online-Funktionen" to ("Zu den Online-Funktionen" to "set:online"),
        "einstellungen/Updates" to ("Zu den Updates" to "set:about"),
        "sprache/Einschalten" to ("Zu Sprache und Vorlesen" to "set:voice"),
        "uhr/Wecker" to ("Uhr öffnen" to "mod:UHR"),
        "uhr/Weltuhr" to ("Uhr öffnen" to "mod:UHR"),
        "sprache/Stimme und Tempo" to ("Zu Sprache und Vorlesen" to "set:voice"),
        "sprache/Erinnerungen ansagen" to ("Zu Sprache und Vorlesen" to "set:voice"),
    )

    /** "Neu in dieser Version": what the latest updates brought. Add new entries at the top with each release. */
    val news = listOf(
        "Auswahl überall gleich: Bibliothek (Serien, Dokumente, Kapitel), Wecker und Speicheranalyse wählen lange gedrückt aus; ⋮ in jeder Auswahl mit „Auswahl umkehren“; „Leiste anpassen“ in jeder Leiste; Galerie, Dokumente und Musik: Umbenennen, Details und Kopieren nach … unter Mehr",
        "Termin lange drücken: Bearbeiten, Duplizieren, Verschieben auf …, Teilen, Löschen; Timer und eigene Vorlagen lange drücken: Löschen (mit Rückgängig); Weltuhr: Ort antippen zeigt Details, lange drücken das Menü",
        "Auswahl-Leiste passt zur Art: Bilder Bearbeiten/Als PDF/Collage, Videos Als GIF/Kürzen, PDFs Zusammenfügen, Archive Entpacken/Testen; was nicht passt, fehlt statt grau. Leiste lange drücken: eigene drei vorne",
        "„Verschieben nach …“ und „Kopieren nach …“ außerhalb von Ordnern: Ziel gleich wählen (Zuletzt, Lesezeichen, Speicher, neuer Ordner)",
        "Videos: Kürzen und Als GIF (Teil wählen, Größe, Bilder pro Sekunde, Tempo), GIF aus mehreren Fotos; auch in Werkzeuge › Videos",
        "Rechner: lange Rechnungen auf bis zu 3 Zeilen ohne Überlappen, Tausenderpunkte beim Tippen, Cursor per Tippen und ◀ ▶ (auch ganz vorne einfügen), nach „=“ Ergebnis groß mit Rechnung darüber, Hinweis bei Fehlern (z. B. durch 0)",
        "Rechner rechnet exakt (34 Stellen, auch große Zahlen) und richtig: −2^2 = −4, 2e, (2)3 und √4√9; neue Tasten ±, 1/x, ∛, |x|, nCr, nPr, Speicher MC MR M+ M−, INV für eˣ, 10ˣ, x², ʸ√x; Anzeige lange drücken: kopieren und einfügen",
        "Nach Nutzung sortieren jetzt auch für Dateien-Kacheln, Umrechner, Werkzeuge und Notiz-Vorlagen (Einstellungen › Bedienung, alles aus, bis du es einschaltest). Von Hand verschieben fragt: ausschalten oder an dieser Stelle anheften",
        "Plus-Menü der Startseite: neu Dokument scannen, QR-Code, Timer und Wecker; schmalere Knöpfe; „Menü anpassen …“ (auch + lange drücken) zum Aus- und Einblenden und Sortieren, auf Wunsch nach Nutzung",
        "Auswahl überall gleich: Kreis rechts an jeder Zeile, oben rechts auf Bildern und Kacheln; gewählte Bilder und Kacheln werden etwas kleiner (Videolänge jetzt unten rechts)",
        "Lange drücken neu: Dateien auf einem Server, QR-Verlauf und Gewohnheiten auswählen; Server-Zeile, Termin, Aufgabe auf der Heute-Karte und Rechnungen im Rechner-Verlauf öffnen ein Menü",
        "Ordner-, Listen- und Regal-Chips lange drücken: Umbenennen oder Löschen",
        "Kalender: einen Tag (Monat) oder eine Stunde (Woche) lange drücken legt dort einen neuen Termin an",
        "Einstellungen: lange drücken auf eine Einstellung bietet „Auf Standard zurücksetzen“ und „Was macht das?“",
        "Lange drücken heißt überall dasselbe: Listen (Dateien, Fotos, Dokumente, Musik, Notizen, Aufgaben, Apps, Tresor) wählen aus, einzelne große Dinge (Serie, Album, Startkachel) öffnen ein Menü",
        "Notizen und Aufgaben lassen sich jetzt mehrere auf einmal auswählen: Notizen in einen Ordner, Farbe, Anheften; Aufgaben Erledigt, Datum, Liste, Mein Tag",
        "Gleiche Leiste oben beim Auswählen: Stern (wo es Favoriten gibt), Teilen, Alle auswählen, Papierkorb, ⋮; unten bis zu drei passende Knöpfe für die Auswahl und „Mehr“ mit einer Liste",
        "Beim Auswählen zeigt jede Zeile einen Kreis, auch in Groß; keine Knöpfe mehr auf Archiv-, Musik- und Dokument-Zeilen",
        "Papierkorb ohne Rückfrage, dafür „Rückgängig“ unten; nur Galerie und Dokumente fragen vorher, beide gleich",
        "Jede Zeile in den ⋮-Menüs hat ein Symbol, „Hilfe zu …“ steht immer unten nach einem Strich",
        "Bibliothek: lange auf eine Serie tippen öffnet das Menü ganz, oben Weiter, Favorit, Gelesen und Teilen, darunter kurze Zeilen; neu: Als ungelesen markieren, Lesemodus für die Serie, In Dateien zeigen, Details, Auf den Startbildschirm, Ausblenden und In den Papierkorb (mit Rückgängig)",
        "Bibliothek: neuer Bereich „Dokumente“ mit der ersten Seite als Titelbild, als Raster oder Liste; ein- und ausschalten im ⋮ der Bibliothek, dazu wahlweise eine Dokumente-Reihe unter „Alle“",
        "Titelbilder: Gesichter zählen mehr, Schriftzüge, Geräusche und Speedlines weniger; die Bibliothek sucht in den ersten drei Kapiteln nach dem besten Bild",
        "Startseite: Kachel lange drücken und ziehen verschiebt sie; still halten, bis der Ring voll ist, öffnet Symbol und Farbe",
        "Dateien-Übersicht anordnen wie die Startseite: lange drücken, Kacheln ziehen, Bereiche und jede SD-Karte aus- und einblenden, Kacheln pro Reihe, Scannen und Netzwerk als Karten, Kacheln oder oben in der Leiste",
        "Archive-Kachel zeigt dieselbe Ansicht wie Dateien › Archive: alle Archive, „Zuletzt geöffnet“ mit Typ und was du zuletzt gemacht hast, oben Packen, Entpacken … und Testen … für Dateien von woanders",
        "Archive testen: im Inhalt mit dem Prüf-Symbol oder im ⋮ jeder Zeile, „Alle testen“ im ⋮ oben; jede Zeile zeigt danach geprüft, beschädigt oder Passwort",
        "Archiv-Zeilen mit kleinem Entpacken-Knopf und ⋮ (Inhalt ansehen, Entpacken nach …, Testen, Teilen, In den Tresor); beim Auswählen Entpacken und Testen in der unteren Leiste, „In den Tresor“ als Schloss oben statt Menü über den Filtern",
        "Startseite: alle 14 Kacheln von Anfang an (auch Bibliothek und Musik), die Einrichtung fragt, welche du willst",
        "Suchfeld als breites Feld unter der Leiste (Dokumente, Musik, Bibliothek, Galerie, Dateien, Aufgaben, Tresor); Titel passen immer in eine Zeile",
        "Zurück schließt erst die Suche, dann die Filter (z. B. Sensibel) und verlässt erst danach die Ansicht, mit Geste und Pfeil",
        "Sensible Dateien besser erkannt (Base64-Schlüssel, einzelne Passwörter, Namen wie Zugang oder Login) und von Hand markierbar",
        "Filterzeile und „Zuletzt geöffnet“ scrollen mit, die Filterzeile kommt beim Hochscrollen zurück; ⋮-Menü in Dokumente einzeilig",
        "Neue Kachel Musik (ausgeblendet, unter Startseite › Kacheln einblenden): zeigt, was läuft, mit Abspielen/Pause direkt auf der Kachel",
        "Scanner wie Docs+: Scan | Text mit Zeile antippen zum Kopieren und korrigierbarem Text, „Verbessern“ (Schatten, Falten, Finger, Helligkeit, Kontrast, Schärfe), Modi Buch, Ausweis und Whiteboard, speichern als PDF, JPG, PNG, Word oder Text, drucken, „Scan bearbeiten“ im PDF und Scanner-Einstellungen",
        "Texterkennung und QR-Codes schicken keine Statistik mehr an Google",
        "Dateien schöner: Bilder und Videos als Galerie (jeweils nur ihre Art), Installierbar mit App-Symbolen, Archive mit Typ und Entpacken, Screenshots als Hochformat-Vorschauen nach App, Neu und Downloads nach Tagen, Groß mit Balken, Papierkorb mit restlichen Tagen; überall „Als Dateiliste“",
        "Galerie: Videos mit ▶ und Länge; auf Wunsch Videos als Reihe oben (Galerie-Einstellungen)",
        "Zurück verhält sich überall gleich: aus Audio, E-Books und Dokumente zurück zu Dateien, Suchfeld und Auswahl schließen zuerst, Sprünge (Heute, Suche, Kalender-Einstellungen) führen zurück, woher du kamst",
        "„Zuletzt geöffnet“ in Dokumente (auch im Raster) und oben in Bilder, Videos, Archive, Installierbar …; Suche in Galerie, Aufgaben, Tresor und Dateien; Fotos aus Dateien im Galerie-Betrachter",
        "QR-Scanner: 12 Rahmen-Designs zur Wahl (Palette oben), Hinweis direkt unter dem Rahmen, Knöpfe nicht mehr unter der Navigationsleiste",
        "Galerie: wählen, ob Fotos oder Alben zuerst kommen (Galerie-Einstellungen). Startseite: neue Standard-Reihenfolge, auf Wunsch nach Nutzung sortiert",
        "Lesen: Comics (Seiten, Manga, Webtoon mit Auto-Scroll), EPUB, FB2, PDF mit Suche, DjVu, Lesezeichen und „Weiterlesen“ auf der Heute-Karte",
        "Viele neue Formate: Videos mit Untertiteln, FLAC/Opus, Playlists, Word/Excel/PowerPoint-Vorschau, E-Mails, Kontakte, GPX-Strecken, Tickets, 3D-Modelle und mehr",
        "Fotos in Notizen in voller Größe, auch aus der Galerie und mehrere pro Notiz",
        "Gesperrte Notizen: auch Titel, Fotos und Sprachmemo verschlüsselt",
        "Erledigte Aufgaben mit einem Tipp aufräumen, Dateiübertragung schaltet sich nach 30 Minuten ohne Nutzung aus",
        "Sprache und Vorlesen: sprechen statt tippen, Diktieren, Sprachmemos, Vorlesen mit Bildschirm aus, dein Tag zum Anhören. Alles offline und standardmäßig aus",
        "Sicherer speichern: tägliche Sicherheitskopien unter Einstellungen › Sicherung › Frühere Stände",
        "Ordner werden beim Kopieren zusammengeführt, ersetzte Dateien kommen in den Papierkorb",
        "Papierkorb auf SD-Karte und USB-Stick, Sperre verbirgt alles und hat „Passwort vergessen?“",
        "Heute-Karte an vollen Tagen kompakt, gut lesbare Farben, keine abgeschnittenen Texte",
        "Erinnerungen pünktlich, Drehen behält die Ansicht, Rechner rundet richtig",
        "Neue App-Symbole: 12 fertige oder selbst zusammengestellt, mit Neon und Transparent",
        "Durchsichtig schaltet sofort um",
        "Einstellungen in Gruppen, mit Suche und Schnellschaltern",
        "Hilfe mit Themen, Treffern, Schritten und „Hinführen“",
        "Aufgaben: Listen als Kacheln mit Anzahl, Papierkorb",
        "Notizen: Suchfeld, Plus-Menü und Werkzeugleiste im Editor",
        "Termine in einem großen Fenster",
        "Anpassen: Farben vom Hintergrundbild, Designs, Schrift, Ecken, App-Symbol",
        "Startseite in 2 oder 3 Spalten oder als Liste, eigene Kachel-Farben",
    )

    val topics = listOf(
        HelpTopic("start", "Startseite", "Heute-Karte, Kacheln, Suche und das Plus", listOf(
            "Heute-Karte" to "Zeigt Termine, Aufgaben für heute, eine angeheftete Notiz und Countdowns. Sie nimmt höchstens 40 % der Höhe ein; an vollen Tagen zeigt „+ N weitere“ den ganzen Tag. Mit dem Auge {eye} ausblenden, unter Einstellungen › Startseite wieder einblenden und einzelne Teile wählen.",
            "Kacheln" to "Tippen öffnet den Bereich. Reihenfolge ändern und Kacheln ausblenden: Regler-Symbol {tune} oben rechts oder Einstellungen › Startseite. „Standard-Reihenfolge“ stellt die Kacheln wieder so: Aufgaben, Notizen, Kalender, Uhr, Rechner, Dateien, Tresor, Galerie, Bibliothek, Musik, Archive, Werkzeuge, Apps sichern, Einstellungen. Neu eingerichtet sind alle Kacheln an; die Einrichtung fragt, welche du willst. „Nach Nutzung sortieren“ (aus, bis du es einschaltest) stellt die meistgenutzten Bereiche der letzten 4 Wochen nach oben. Alles passt auf einen Bildschirm: Werden die Kacheln bei vielen Bereichen zu niedrig, rückt die Startseite sie von selbst in eine Spalte mehr.",
            "Plus-Knopf" to "Neuer Termin, Aufgabe, Notiz, Checkliste, Foto-Notiz, Dokument scannen, QR-Code scannen, Timer und Wecker direkt von der Startseite. „Menü anpassen …“ unten im Menü, + lange drücken oder Einstellungen › Startseite › Plus-Menü: Einträge mit dem Auge aus- und einblenden (auch „Notiz aus Vorlage“), mit den Pfeilen sortieren, und auf Wunsch „Nach Nutzung sortieren“ (aus, bis du es einschaltest): dann steht das Meistgenutzte unten beim Daumen.",
            "Suche" to "Lupe {search} oben: sucht gleichzeitig in Aufgaben, Notizen, Terminen, Gewohnheiten, Weckern, Timern, Countdowns, im Rechner-Verlauf, in den Einstellungen und in Dateinamen. Termine stehen nach Nähe: erst die kommenden, dann die vergangenen. Ein Termin öffnet sich im Kalender der App. Ab drei Buchstaben listet „Wecker“, „Timer“, „Countdown“ oder „Gewohnheit“ alle dieser Art.",
            "QR-Code" to "QR- und Barcodes mit dem eigenen Scanner lesen (auch aus einem Bild, mit Taschenlampe und Verlauf): Links öffnen, WLAN verbinden, Kontakte und Termine speichern oder als Notiz behalten.",
            "Zwischen Bereichen wechseln" to "In jedem Bereich oben das Raster-Symbol {apps}: alle Bereiche als Liste, dazu das runde Fragezeichen für die Hilfe zu dem Bereich, in dem du gerade bist. Mit „Wischen zwischen Bereichen“ (Einstellungen › Bedienung) auch durch Wischen nach links oder rechts.",
            "Anordnung" to "Regler-Symbol {tune} oben rechts: 2 Spalten, 3 Spalten oder Liste, Kachelgröße, neutrale oder getönte Kacheln.",
            "Kachel verschieben" to "Kachel lange drücken: sie hebt sich an. Jetzt ziehen und auf einer anderen Kachel loslassen. Ist „Nach Nutzung sortieren“ an, fragt die App: ausschalten (deine Reihenfolge gilt) oder an lassen (die Kachel bleibt dort angeheftet, der Rest sortiert sich weiter).",
            "Nach Nutzung sortieren" to "Einstellungen › Bedienung › Nach Nutzung sortieren: für Startkacheln, Plus-Menü, Dateien-Kacheln, Umrechner, Werkzeuge und Notiz-Vorlagen je ein eigener Schalter, alle aus, bis du sie einschaltest. Das Meistgenutzte steht dann vorn (im Plus-Menü unten beim Daumen). Verschiebst du etwas von Hand, fragt die App, ob „Nach Nutzung“ aus soll oder ob das Verschobene an dieser Stelle angeheftet bleibt. Angeheftetes zeigt in der Liste eine Stecknadel; Tippen darauf löst es wieder.",
            "Eigene Kachel" to "Kachel lange drücken und still halten, bis der Ring voll ist (oder im Regler-Menü auf ihr Symbol tippen): eigene Farbe und eigenes Symbol. „Zurücksetzen“ stellt das Original wieder her.",
            "Heute-Karte gestalten" to "Im Regler-Menü: ausführlich, kompakt oder aus, Reihenfolge der Teile (Countdown, Termine, Aufgaben, Notiz) und eine Begrüßung mit deinem Namen.",
        )),
        HelpTopic("kalender", "Kalender", "Monat, Woche, Liste, Feiertage und der Offline-Kalender", listOf(
            "Uhrzeit wählen" to "Im Uhrzeit-Fenster wechselt das Symbol unten links zwischen Zifferblatt und Tastatur; auf kleinen Bildschirmen lässt es sich scrollen.",
            "Lange drücken" to "Einen Tag in der Monatsansicht lange drücken legt dort einen neuen Termin an, in der Woche eine Stunde: der Termin beginnt dann zu dieser Uhrzeit. Einen Termin antippen öffnet ihn; lange drücken öffnet ein Menü: Bearbeiten, Duplizieren, Verschieben auf …, Teilen, Löschen.",
            "Ansichten" to "Oben zwischen Monat, Woche und Liste wechseln. Die Liste zeigt die nächsten 90 Tage.",
            "Löschen" to "Termin antippen › „Löschen“ (oder lange drücken › Löschen): er ist sofort weg, bei Wiederholungen alle. Unten erscheint „Rückgängig“ und legt ihn wieder an.",
            "Monatsansicht anpassen" to "Einstellungen › Kalender und Feiertage › Ansicht: Termine als Punkte, Balken oder Titel, Wochenenden hervorheben und vergangene Tage abdunkeln.",
            "Neuer Termin" to "Plus-Knopf {add}: ein großes Fenster mit Zeit, Wiederholung, Ort, mehreren Erinnerungen, Kalender, Farbe und Notiz. Das Fenster ist nur so groß wie nötig und wächst mit der Notiz. Tippen auf einen Termin öffnet ihn zum Bearbeiten; dort auch „Duplizieren“ für eine Kopie.",
            "Offline-Kalender" to "Kalender „Multi-App (nur auf diesem Handy)“: Termine ohne Konto und ohne Internet, mit Erinnerungen und Wiederholung. Sie sind in der Sicherung enthalten.",
            "Handy-Kalender" to "Mit der Kalender-Berechtigung zeigt und bearbeitet Multi-App die Kalender des Handys, z. B. Google Kalender, und bleibt mit ihnen synchron. Unter Einstellungen › Kalender und Feiertage › Welche Termine wählst du Handy-Kalender, Nur in Multi-App (offline) oder Beides.",
            "Feiertage" to "Einstellungen › Kalender und Feiertage: Land und Region wählen (jedes Land; für Länder ohne eingebaute Regeln nur, wenn du das Laden aus dem Internet erlaubst), welche Arten von Tagen gezeigt werden (gesetzlich, christlich, jüdisch, islamisch, hinduistisch, orthodox, Aktionstage), einzelne Tage ausblenden und weitere Länder in eigener Farbe.",
            "KW und Wochenstart" to "Kalenderwochen-Spalte ein- oder ausschalten, Woche ab Montag, Sonntag oder Samstag.",
            "Schulferien" to "Optional und online: Schulferien deiner Region laden. Standardmäßig aus.",
            "Eigene Zeiträume" to "Urlaub, Projekte oder Prüfungsphasen als farbige Zeiträume im Kalender.",
            "Geburtstage" to "Mit der Kontakte-Berechtigung erscheinen Geburtstage aus deinen Kontakten.",
            "Aus anderen Apps" to "Multi-App erscheint bei „Zum Kalender hinzufügen“. Buchungen (Flug, Zug, Hotel) über „Teilen › Als Termin“ werden zu einem vorausgefüllten Termin.",
            ".ics-Dateien" to "Eine .ics-Datei in Dateien antippen oder teilen, um die Termine zu übernehmen.",
            "Countdown" to "Reisen und Urlaub zählen auf der Heute-Karte herunter. Andere Termine im Termin über „Countdown“ markieren.",
        )),
        HelpTopic("aufgaben", "Aufgaben", "Mein Tag, Listen, Erinnerungen und Wiederholungen", listOf(
            "Listen umbenennen" to "Den Chip einer eigenen Liste lange drücken: Umbenennen oder Liste löschen. Auf der Heute-Karte der Startseite öffnet eine Aufgabe lange gedrückt: Erledigt, Auf morgen, Öffnen. Gewohnheiten lange drücken wählt sie aus: Pausieren oder Löschen.",
            "Suchen" to "Oben {search} tippen: findet Wörter in Titel und Notiz über alle Listen. Zurück schließt die Suche.",
            "Listen" to "Oben die vier Kacheln Mein Tag, Wichtig, Geplant und Alle mit der Zahl offener Aufgaben, darunter deine eigenen Listen. Aufgaben haben Schritte, Fälligkeit, Erinnerung und Notizen.",
            "Mehrere auswählen" to "Lange auf eine Aufgabe tippen, dann weitere antippen; der Kreis ist rechts, wichtige Aufgaben zeigen weiter den gelben Stern vor dem Titel. Oben Stern (gefüllt: alle wichtig, halb: gemischt), Teilen, Alle auswählen und Papierkorb mit „Rückgängig“; unten Erledigt, Datum, Liste und Mein Tag. {more} › „Datum entfernen“.",
            "Löschen und Papierkorb" to "Der Papierkorb in einer Aufgabe löscht sofort, unten erscheint „Rückgängig“. Gelöschte Aufgaben bleiben 30 Tage unter {more} › Papierkorb: antippen zeigt sie mit Wiederherstellen und Endgültig löschen, lange tippen wählt mehrere aus. Eine ganze Liste löschen geht ebenfalls mit „Rückgängig“. {more} › „Erledigte aufräumen“ legt alle erledigten Aufgaben der Liste auf einmal dorthin. Auf Wunsch kommen sie nach 90 Tagen von selbst dorthin (Einstellungen › Aufgaben und Notizen).",
            "Wischen" to "Eine Aufgabe nach rechts wischen hakt sie ab, nach links macht sie wichtig. Unter Einstellungen › Aufgaben lässt sich jede Richtung ändern: Erledigt, Wichtig, Mein Tag, Papierkorb (mit „Rückgängig“) oder Nichts. Beim Auswählen ist Wischen aus.",
            "Datum im Titel" to "„Zahnarzt morgen 9 Uhr“ setzt Datum und Uhrzeit, „!“ macht die Aufgabe wichtig, „#Einkauf“ legt sie in die Liste Einkauf. Abschaltbar.",
            "Plane deinen Tag" to "Vorschläge aus überfälligen und bald fälligen Aufgaben für Mein Tag, optional mit Benachrichtigung am Morgen.",
            "Wiederholen" to "Täglich, wöchentlich, monatlich, jährlich oder eigene Regeln: alle N Tage/Wochen/Monate, bestimmte Wochentage, mit Ende oder ab Erledigung.",
            "Erinnerungen" to "Kommen auf die Minute. In der Benachrichtigung „Erledigt“ oder „10 Min. später“.",
            "Importieren" to "Aufgaben aus Text oder über das Teilen-Menü anderer Apps anlegen. {more} › „Aus anderer App übernehmen“ liest Google Tasks (Takeout), Todoist, TickTick und andere CSV-Listen. Mehrere Zeilen auf einmal ins Eingabefeld einfügen: jede Zeile wird eine Aufgabe.",
            "Sortieren und teilen" to "{more} › „Sortieren …“ für jede Liste einzeln: wichtige zuerst, nach Fälligkeit, alphabetisch, neueste oder älteste zuerst oder „Eigene Reihenfolge“: dann oben „Reihenfolge ändern“ und die Aufgaben am Griff ⠿ verschieben. {more} › „Liste als Text teilen“ schickt die Liste z. B. per Messenger.",
            "Schritte bearbeiten" to "In einer Aufgabe einen Schritt antippen ändert seinen Text. Lange drücken zeigt Griffe ⠿ zum Verschieben; „Reihenfolge fertig“ beendet das.",
            "Schritt zur Aufgabe" to "In einer Aufgabe beim Schritt auf den Pfeil nach oben tippen: der Schritt wird eine eigene Aufgabe in derselben Liste.",
            "Gewohnheiten" to "Der Chip „Gewohnheiten“ über den Listen: jeden Tag (oder an gewählten Wochentagen) einmal abhaken. Die Karte zeigt die Serie 🔥, den Rekord und wie oft in 30 Tagen. Die letzten 7 Tage lassen sich antippen, falls du einen Tag vergessen hast. Freie Tage unterbrechen die Serie nicht, pausierte Tage auch nicht (sie sind grau). Optional eine tägliche Erinnerung, die nur kommt, wenn noch nicht abgehakt; „Erledigt“ geht direkt in der Benachrichtigung.",
        )),
        HelpTopic("notizen", "Notizen", "Ordner, Checklisten, Sperre, Vorlagen und Versionen", listOf(
            "Ordner umbenennen" to "Den Chip eines Ordners lange drücken: Umbenennen oder Ordner löschen (die Notizen bleiben).",
            "Notizen und Checklisten" to "Plus-Knopf {add}: Notiz, Checkliste, aus Vorlage oder Foto-Notiz. Mit Farben, Ordnern, Fotos und Anheften. Alles speichert sich automatisch. Das Suchfeld steht immer oben.",
            "Werkzeuge" to "In einer Notiz unten: Farbe, Erinnern, Anheften, Sperren und Teilen. Oben Rückgängig, Wiederholen und {more} für Ordner, Vorlage, Versionen und Löschen.",
            "Fotos" to "In einer Notiz {more} › „Foto aufnehmen“ oder „Foto aus Galerie“, auch mehrere. Antippen zeigt das Foto groß (mit zwei Fingern zoomen), dort lässt es sich auch entfernen.",
            "Sperren" to "Einzelne Notizen mit Passwort sperren. Titel, Text, Fotos und Sprachmemo werden dann mit AES-256 verschlüsselt; in der Liste steht nur „Gesperrte Notiz“.",
            "Vorlagen" to "Packliste, Einkauf, Umzug, Besprechung, Wochenplan, Rezept und eigene Vorlagen aus jeder Notiz. Eine eigene Vorlage lange drücken: Löschen (mit Rückgängig).",
            "Rückgängig und Versionen" to "Beim Schreiben rückgängig und wiederholen. Frühere Versionen einer Notiz wiederherstellen.",
            "Mehrere auswählen" to "Lange auf eine Notiz tippen, dann weitere antippen. Oben Teilen (gesperrte Notizen nicht), Alle auswählen und Papierkorb; unten In Ordner, Farbe und Anheften.",
            "Papierkorb" to "Gelöschte Notizen bleiben 30 Tage im Papierkorb ({more} › Papierkorb), mit „Rückgängig“ direkt nach dem Löschen. Dort antippen zeigt die Notiz mit Wiederherstellen und Endgültig löschen; lange tippen wählt mehrere aus.",
            "Erinnerung" to "Eine Notiz kann zu einer Uhrzeit erinnern.",
            "Importieren" to ".txt- und .md-Dateien oder ganze Ordner als Notizen übernehmen. {more} › „Aus anderer App übernehmen“ liest Simple Notepad (.snz), Google Keep (Takeout), Evernote (.enex), ColorNote, Notion und Obsidian.",
            "Checklisten-Werkzeuge" to "In einer Checkliste unter {more}: alle abhaken oder abwählen, erledigte nach unten, erledigte löschen. Enter legt einen neuen Eintrag an und springt hinein. Ein Kästchen lange drücken zeigt Griffe ⠿ zum Verschieben; „Reihenfolge fertig“ beendet das.",
            "Suchen und Ersetzen" to "In einer Textnotiz {more} › „Suchen und Ersetzen“, mit Zählung von Wörtern und Zeichen.",
        )),
        HelpTopic("notizenansicht", "Notizen-Ansicht", "Kacheln, Liste, Vorschau und Sortierung", listOf(
            "Ansicht" to "Einstellungen › Aufgaben und Notizen: Kacheln, Liste oder große Karten, Vorschau mit 1 Zeile, 3 Zeilen oder allem Text.",
            "Farben und Sortierung" to "Notizfarben ein- oder ausschalten, sortieren nach zuletzt geändert, erstellt oder A–Z.",
        )),
        HelpTopic("dateien", "Dateien", "Speicher, Typen, Betrachter, Kopieren und Papierkorb", listOf(
            "Speicher" to "Interner Speicher, jede SD-Karte und jeder USB-Stick mit Namen und freiem Platz. Sticks erscheinen und verschwinden beim Ein- und Ausstecken. „Auswerfen“ öffnet die Speicher-Einstellungen von Android.",
            "Typen" to "Bilder, Videos, Audio, Dokumente, Installierbar (APK, APKS, XAPK, APKM), Archive, E-Books, Screenshots, Neu und Groß, über alle Speicher. Ein Chip „Filter“ für Speicher, Typ und Größe, aktive Filter daneben. Audio und Dokumente haben eigene Ansichten, siehe Hilfe › Musik und Dokumente.",
            "Ansicht" to "Sortieren nach Name, Datum, Größe oder Typ, versteckte Dateien zeigen, Raster mit Vorschaubildern.",
            "Übersicht anpassen" to "Etwas auf der Dateien-Übersicht lange drücken: Kacheln halten und ziehen zum Verschieben, antippen zum Ausblenden, Bereiche (Speicher, jede SD-Karte und jeder USB-Stick, Kacheln, Scannen und Netzwerk, Zuletzt) mit Auge und Pfeilen. {tune} oben öffnet „Dateien anpassen“, das es auch unter Einstellungen › Dateien gibt: 3, 4 oder 5 Kacheln pro Reihe, Anzahl unter den Kacheln, alle Speicher in einer Karte, wie viele Dateien „Zuletzt“ zeigt, und Scannen und Netzwerk als Karten, als Kacheln oder oben in der Leiste. „Standard“ stellt alles zurück.",
            "Kopieren und Verschieben" to "Läuft im Hintergrund mit Fortschritt, Pause und Abbrechen. Bei gleichen Namen: Dateien überspringen, ersetzen, beide behalten oder nur wenn neuer; Ordner werden zusammengeführt. Ersetzte Dateien kommen in den Papierkorb, und ein Abbruch lässt alles, wie es war.",
            "Betrachter" to "Fast jede Datei öffnet in der App: Bilder (auch HEIC, AVIF, SVG, RAW, bewegte GIF/WebP), Videos mit Untertiteln, Musik und Playlists, Texte, Tabellen, Office-Dateien, E-Mails und mehr. Siehe Hilfe › Lesen und Betrachter.",
            "Lesezeichen" to "Ordner merken, auch auf SD-Karte und im Netzwerk. Ordner als Verknüpfung auf den Startbildschirm legen, Lesezeichen-Widget.",
            "Eigenschaften" to "Größe, Ordnergröße, Datum und Prüfsummen (MD5, SHA-256).",
            "Papierkorb" to "Gelöschte Dateien landen im Ordner .Papierkorb-MultiApp auf demselben Speicher (intern, SD-Karte oder USB-Stick) und werden nach 30 Tagen gelöscht. Er übersteht eine Neuinstallation. Hier in Dateien stehen alle gelöschten Dateien, nach Tagen geordnet, mit Chips nach Art und „aus <Ordner> · noch N Tage“ (rot, wenn es bald weg ist). Antippen zeigt eine Vorschau mit Wiederherstellen und Endgültig löschen; lange tippen wählt aus, unten Wiederherstellen und Endgültig löschen, oben Alle auswählen und {more} (Auswahl umkehren, Papierkorb leeren). Gibt es den Namen schon, fragt die App: Ersetzen, Beide behalten oder Abbrechen; ein fehlender Ordner wird neu angelegt. Galerie, Dokumente, Musik und Bibliothek haben unter {more} › Papierkorb denselben Papierkorb, nur mit ihren Dateien. Als Raster: Einstellungen › Dateien.",
            "Speicheranalyse" to "Große und doppelte Dateien finden und aufräumen: lange drücken wählt aus, oben der Papierkorb (mit Rückgängig). Ist der Speicher zu 90 % voll, warnt die Dateien-Kachel auf der Startseite.",
            "Leiste unten" to "Die Leiste unten zeigt, was zur Auswahl passt: Bilder Bearbeiten, Als PDF, Collage, Als GIF; Videos Als GIF und Kürzen; mehrere PDFs Zusammenfügen; Archive Entpacken, Testen, Entpacken nach …; APKs Installieren. Was nicht passt (z. B. Collage bei einem Video), fehlt. In Ordnern stehen Kopieren und Verschieben vorne (dann im Zielordner „Hier einfügen“); in Bilder, Videos, Archive … heißen sie „Kopieren nach …“ und „Verschieben nach …“ und fragen gleich nach dem Ziel. Leiste lange drücken oder Mehr › Leiste anpassen: bis zu drei eigene Aktionen vorne, je Art.",
            "Videos kürzen und GIFs" to "Ein Video auswählen (Galerie, Dateien) oder im Video unten „Kürzen“ / „Als GIF“, oder Werkzeuge › Videos. Kürzen speichert eine kürzere Kopie ohne Qualitätsverlust (beginnt am Schlüsselbild kurz vor dem Anfang). Als GIF: Teil wählen, Größe, Bilder pro Sekunde, Tempo; die Vorschau läuft in einer Schleife. Mehrere Fotos auswählen › Als GIF macht eine Diashow-GIF. Gespeichert in Bilder › GIFs, alles offline.",
            "Auswahl" to "Lange tippen wählt aus, danach antippen nimmt weitere dazu; jede Zeile zeigt einen Kreis. Oben Teilen, Alle auswählen, Papierkorb und {more} (Details, Auswahl umkehren). Unten bis zu drei Knöpfe, die zur Auswahl passen (Archive: Entpacken, APKs: Installieren, ein PDF oder Bild: Bearbeiten), dann Kopieren, Verschieben, Umbenennen; „Mehr“ öffnet den Rest als Liste (Packen, In den Tresor, In Dateien zeigen …). Der Papierkorb fragt nicht, unten erscheint „Rückgängig“.",
            "APKs installieren" to "Installierbar zeigt APK, APKS, XAPK und APKM mit dem echten App-Symbol und Namen, dazu „Update“, „Installiert“ oder „Nicht installiert“ und den passenden Knopf: Aktualisieren, Öffnen oder Installieren.",
            "Archive" to "Dieselbe Ansicht wie die Archive-Kachel: jedes Archiv mit Typ (ZIP, RAR, 7z …), Anzahl der Dateien und Ordner, einem Schloss, wenn es ein Passwort hat, und nach einem Test geprüft, beschädigt oder Passwort. Antippen zeigt den Inhalt. Lange drücken wählt aus: unten Entpacken, Testen und „Mehr“ (Entpacken nach …, Packen, In den Tresor), oben Teilen. Chips oben: ZIP, RAR, 7z, Mit Passwort.",
            "Screenshots" to "Hochformat-Vorschauen nach Tagen. Über ihnen eine Reihe App-Chips mit Symbol und Anzahl (WhatsApp, Instagram …), meiste zuerst, „Andere“ am Ende. Die App kommt aus dem Dateinamen, bei allen Handy-Marken (bei OnePlus, Oppo und realme steht dort ein Code, der mit den Apps auf dem Handy verglichen wird). Falsch oder unter „Andere“? Auswählen, {more} › „App festlegen“; das gilt auch für spätere mit demselben Code. Die Suche findet auch Wörter im Bild, und unter „Filter“ gibt es „Inhalt“ (Chat, Webseite, Karte, QR-Code, Beleg, Fotos, geraten aus dem Text). Der Text wird auf dem Handy gelesen, ohne Internet. In Einstellungen › Dateien: „App-Symbol auf jeder Vorschau“ (aus), „Geöffnete App merken“ (aus, für Handys ohne App im Namen, braucht Nutzungszugriff), „Text in Screenshots lesen“ (an) und „Alte Screenshots aufräumen“ (aus).",
            "Neu, Groß, Downloads" to "Neu ist nach Heute, Gestern, Diese Woche geordnet. Groß zeigt Größen-Balken; lange drücken wählt aus (Kreis rechts), um mehrere auf einmal in den Papierkorb zu legen (oder als Blöcke nach Art, Einstellungen › Dateien). Downloads zeigt den Download-Ordner nach Tagen, mit Chips für Apps, PDF, Bilder, Bücher und einer Karte für schon installierte Installer; oben das Ordner-Symbol öffnet den Ordner selbst.",
            "Als Dateiliste" to "Jede eigene Ansicht (Installierbar, Archive, Screenshots, Neu, Groß, Downloads, Papierkorb) lässt sich über {more} › „Als Dateiliste“ gegen die einfache Liste tauschen. Der Chip „Übersicht“ dort führt zurück.",
            "Zuletzt geöffnet" to "Oben in jedem Typ (Bilder, Videos, Archive …) stehen die Dateien, die du zuletzt in der App geöffnet hast; Videos mit rotem Balken, wie weit du geschaut hast. Auch über Suche, Heute-Karte oder „Öffnen mit“ geöffnete Dateien zählen.",
            "Suchen" to "In Ordnern und Typen oben {search} tippen und einen Namen eingeben. Zurück schließt die Suche.",
            "Zurück" to "Zurück (Geste oder Pfeil) geht eine Ebene hoch: aus einem Typ wie Audio oder Dokumente zur Dateien-Startseite, aus Downloads, Meine Scans oder einem Lesezeichen dorthin, woher du kamst. Wer lieber direkt zur Startseite will: Einstellungen › Bedienung › „Zurück aus Dateien-Bereichen zur Startseite“.",
            "Fotos" to "Ein Foto öffnet im Galerie-Betrachter: wischen durch den Ordner, Bearbeiten, Favorit, Teilen und Löschen (in den Papierkorb, mit „Rückgängig“).",
            "Bilder und Videos" to "Dateien › Bilder und Videos zeigen die Galerie-Ansicht mit Tagen, Alben, Suche und Editor. Bilder zeigt nur Bilder (Chips Kamera, Screenshots, WhatsApp, Download, Favoriten), Videos nur Videos (Kamera, Bildschirm, WhatsApp …). Die Galerie-Kachel zeigt beides. {more} › „Als Dateiliste“ zeigt die einfache Liste, der Chip „Übersicht“ dort führt zurück.",
        )),
        HelpTopic("lesen", "Lesen und Betrachter", "Comics, E-Books, PDF und alle anderen Formate", listOf(
            "Comics" to "CBZ, CBR, CB7 und CBT. Drei Arten: Seiten (wischen), Manga (von rechts nach links) und Webtoon (senkrecht scrollen, mit Auto-Scroll und Tempo). Die Art wird pro Datei oder für die ganze Serie (Ordner) gemerkt, ebenso die letzte Seite.",
            "E-Books" to "EPUB, FB2 und FBZ, dazu TXT, Markdown, Word, RTF und OpenDocument im Lesemodus. Kapitel-Liste, Schriftgröße, Schrift mit oder ohne Serifen, Zeilenabstand, Rand, Tag/Sepia/Nacht, Suche im Kapitel. Tippen links/rechts blättert.",
            "PDF und DjVu" to "Zoomen mit zwei Fingern, zu einer Seite springen, Text suchen, Nachtmodus. Passwortgeschützte PDFs werden nicht geöffnet.",
            "Lesezeichen" to "Im Leser oben das Lesezeichen-Symbol merkt die Stelle. Im Menü {more} › „Lesezeichen“ stehen alle, antippen springt hin.",
            "Weiterlesen" to "Die Heute-Karte zeigt, was du zuletzt gelesen hast, mit Fortschritt. Ausschalten im Regler-Menü der Startseite oder im Buch-Leser unter „Schrift und Farben“. In Dateien steht bei Büchern „x % gelesen“, und die E-Books-Liste zeigt Titelbilder.",
            "Videos und Musik" to "MP4, MKV, WebM und mehr, mit Untertiteln (SRT, VTT, ASS/SSA) aus derselben Datei oder daneben. Merkt die Stelle. Musik auch FLAC, OGG, Opus und MIDI; M3U- und PLS-Playlists spielen als Warteschlange.",
            "Dokumente" to "Nur ansehen: Word (DOCX, ODT, RTF), Excel (XLSX, ODS, CSV) als Tabelle mit Filter, PowerPoint (PPTX, ODP) mit Notizen, HTML/MHT ohne Internet, JSON/XML/Logs farbig, SQLite-Datenbanken mit eigenen Abfragen.",
            "Weitere Formate" to "E-Mails (EML, MSG) mit Anhängen, Kontakte (VCF) importieren, Schriften (TTF, OTF) als Vorschau, GPX/KML-Strecken mit Höhenprofil (ohne Karte), Tickets (PKPASS) mit Barcode, Torrent-Infos, Zertifikate, 3D-Modelle (STL, OBJ, GLB) zum Drehen, APK-Infos mit Berechtigungen.",
            "Unbekannte Dateien" to "Öffnen als Hex-Ansicht mit Typ-Erkennung und Prüfsummen (MD5, SHA-1, SHA-256) zum Vergleichen.",
            "Aus anderen Apps öffnen" to "Multi-App erscheint bei „Öffnen mit“ für diese Formate, z. B. aus dem Browser-Download oder einem Mail-Anhang.",
        )),
        HelpTopic("bibliothek", "Bibliothek", "Bücher und Comics nach Serien, mit Titelbildern und Fortschritt", listOf(
            "Regale umbenennen" to "Den Chip eines eigenen Regals lange drücken: Umbenennen oder Regal löschen.",
            "Wo" to "Dateien › E-Books zeigt alle Bücher und Comics als Bibliothek. Dazu gibt es die Kachel „Bibliothek“ auf der Startseite (ausblenden über {tune} › Kacheln). {more} › „Als Dateiliste“ zeigt wieder die einfache Liste, der Chip „Bibliothek“ dort führt zurück.",
            "Regale" to "Oben Weiterlesen, darunter Neue Kapitel (nur Serien, die du angefangen hast), Favoriten, deine eigenen Regale, Comics, Bücher und Fertig gelesen. Jede Reihe scrollt zur Seite; „Alle ›“ zeigt sie als Raster.",
            "Filter" to "Chips in einer Zeile: Alle, Comics, Bücher, Favoriten und deine Regale; „+ Regal“ legt ein neues an. Sortieren (zuletzt gelesen, neu hinzugefügt, Name) und Speicher (Intern, SD-Karte, USB) unter dem Sortieren-Symbol oben.",
            "Serien" to "Die Serie kommt aus der Datei selbst (ComicInfo.xml in CBZ/CBR, Reihe in EPUB und FB2), sonst aus dem Ordner, sonst aus dem Dateinamen. Kapitel werden nach ihrer Nummer sortiert, auch wenn der Name „www.seite.com_Chapter 87_f05a2b.cbz“ heißt.",
            "Serie bearbeiten" to "Lange auf eine Serie tippen (oder {more} auf der Serienseite): umbenennen, mit einer anderen Serie zusammenführen, Kapitel herausnehmen, Titelbild ändern, in ein Regal legen, Favorit. „Änderungen zurücksetzen“ macht alles rückgängig. Deine Dateien werden dabei nicht umbenannt.",
            "Auswählen" to "Lange drücken wählt Serien, Dokumente oder Kapitel aus, wie überall (Kreis oben rechts). Oben Favorit, Teilen, Alle, Papierkorb (mit Rückgängig) und {more} › Auswahl umkehren. Unten bei Serien Gelesen, In Regal, Titelbild, Umbenennen, In Dateien zeigen, Ausblenden und „Weitere Optionen …“; bei Dokumenten In Dateien zeigen, Verschieben nach …, Umbenennen, Details; bei Kapiteln Gelesen, Bis hier gelesen, Aus der Serie nehmen. Zurück hebt die Auswahl auf.",
            "Menü einer Serie" to "In der Serie {more} oben oder „Weitere Optionen …“ bei einer gewählten Serie öffnet das Menü ganz. Oben vier Knöpfe: Weiter (liest dort weiter, wo du warst), Favorit, Gelesen (alles gelesen, nochmal tippen = ungelesen) und Teilen. Darunter: Serie öffnen, umbenennen, Titelbild, In Regal legen, zusammenführen, Kapitel herausnehmen, Als ungelesen markieren, Lesemodus für die Serie (Seiten, Manga, Webtoon), In Dateien zeigen, Details (Größe, Ort, Dateien), Auf den Startbildschirm, Aus der Bibliothek ausblenden (die Dateien bleiben; zurückholen im {more} › Ausgeblendete) und In den Papierkorb (mit Rückgängig).",
            "Dokumente" to "Der Chip „Dokumente“ zeigt PDF, Word, Tabellen, Präsentationen und Texte mit der ersten Seite als Titelbild, zuletzt geöffnete zuerst. Das Symbol oben rechts im Bereich wechselt zwischen Raster und Liste. Ein- und ausschalten im {more} der Bibliothek oder unter Einstellungen › Bibliothek; dort auch „Auch unter Alle und Weiterlesen“ (aus): eine Dokumente-Reihe auf der Übersicht und angefangene Dokumente gleich nach Weiterlesen. Passwort-Dateien zeigen nur ein Schloss.",
            "Titelbild" to "Automatisch aus den Dateien: zuerst ein echtes Titelbild (in ComicInfo.xml als Cover markiert, cover.jpg im Archiv oder neben den Kapiteln, das Bild eines EPUB). Sonst das beste Bild der ersten drei Kapitel (Gesichter zählen mehr, Schriftzüge, Geräusche und Speedlines weniger): Hinweisseiten der Übersetzer (Werbung, Discord, QR-Codes, „read at …“) werden übersprungen, auch weil sie in jedem Kapitel gleich sind. Webtoons, die die Seite in viele Dateien zerschneiden, werden wieder zusammengesetzt, und das größte Bild wird ausgeschnitten, auch wenn es über zwei Dateien geht. Bei einer Doppelseite zählt die bessere Hälfte. Bücher ohne eigenes Bild bekommen ein gestaltetes Titelbild mit Titel und Autor (oder das erste Bild im Buch, siehe Einstellungen › Bibliothek).",
            "Titelbild ändern" to "Lange auf eine Serie tippen › Titelbild ändern: Vorschläge aus mehreren Kapiteln, alle Seiten eines Kapitels, ein eigenes Bild oder „Online suchen“ (AniList und MangaDex, bei Büchern Open Library; fragt beim ersten Mal, gesendet wird nur der Titel). Nach dem Antippen wählst du mit einem 2:3-Rahmen den Ausschnitt: verschieben, mit zwei Fingern größer oder kleiner.",
            "Bilder der Kapitel" to "Im Kapitel-Raster zeigt jedes Kapitel sein bestes Bild, ausgeschnitten. Unter Einstellungen › Bibliothek stattdessen „Erste echte Seite“ wählen. Dort auch: „Titelbilder neu suchen“ und die automatische Online-Suche (aus, nur im WLAN).",
            "Serienseite" to "Großer Knopf „Weiterlesen · Kapitel 88“, darunter alle Kapitel mit Häkchen für Gelesenes, Fortschritt beim angefangenen und „neu“ bei ungelesenen. Oben rechts in der Liste zwischen Liste und Raster mit Vorschaubildern wechseln. Lange auf ein Kapitel tippen: als gelesen markieren, bis hier gelesen, aus der Serie nehmen.",
            "Kapitelende" to "Im Seiten- und Manga-Modus kommt nach der letzten Seite eine Karte „Kapitel 87 fertig“ mit dem nächsten Kapitel; weiter wischen öffnet es. Im Webtoon-Modus geht es ohne Pause weiter, mit einem kleinen Hinweis zwischen den Kapiteln.",
            "Offline" to "Alles wird nur auf dem Handy gelesen; nichts wird heruntergeladen, außer du nutzt „Online suchen“ oder schaltest die automatische Online-Suche für Titelbilder ein. Serien, Regale und Titelbilder stehen in der App (library.json).",
        )),
        HelpTopic("musik", "Musik und Hörbücher", "Dateien › Audio als Musik-Bibliothek mit großem Player", listOf(
            "Kachel" to "Die Kachel Musik ist neu eingerichtet an (ausblenden über {tune} › Kacheln). Sie zeigt den laufenden Titel und hat Abspielen/Pause direkt auf der Kachel.",
            "Wo" to "Dateien › Audio zeigt deine Musik als Bibliothek: Start mit Regalen (Weiterhören, Zuletzt gespielt, Hörbücher und Podcasts, Neu hinzugefügt, Meistgespielt) und Reiter für Titel, Alben, Künstler, Ordner und Playlists. {more} › „Als Dateiliste“ zeigt die einfache Liste, der Chip „Musik-Bibliothek“ dort führt zurück.",
            "Klingeltöne" to "Klingel-, Benachrichtigungs- und Wecktöne sind ausgeblendet. {more} › „Klingel- und Systemtöne zeigen“ blendet sie ein, oder Filter › Art › Töne.",
            "Alben" to "Titel stehen in der Reihenfolge der Titelnummer. Haben die Dateien Tags, bietet die Albumseite an, die Dateien danach umzubenennen („04 - Titel.mp3“), mit Vorschau vorher.",
            "Titelbilder" to "Automatisch das eingebaute Bild, sonst cover.jpg oder folder.jpg im Ordner, sonst eine Farbkachel. „Cover ändern“ auf der Albumseite: Bild aus der Galerie, aus den Dateien oder eine Farbe.",
            "Player" to "Unten der kleine Player, antippen öffnet den großen: Zufall, Wiederholen, Schlaf-Timer (Minuten oder Ende des Titels), Tempo, Klang (Equalizer) und die Warteschlange zum Umsortieren und Entfernen.",
            "Hörbücher und Podcasts" to "Werden erkannt und merken die Stelle, mit ±30 Sekunden und eigenem Tempo. {more} › „Hörbücher und Podcasts erkennen …“: Automatisch (Name, M4B, Länge), jede Datei über X Minuten, oder nur von Hand. Auf der Albumseite einen Ordner als Hörbuch, Podcast oder Musik festlegen.",
            "Playlists" to "Automatisch: Favoriten, Zuletzt hinzugefügt, Meistgespielt, Lange nicht gehört. Eigene Playlists anlegen, umbenennen, sortieren; M3U importieren und als M3U8 nach Music/Playlists exportieren.",
            "Auswählen" to "Lange auf einen Titel tippen wählt aus. Oben Stern, Teilen, Alle auswählen und Papierkorb (mit „Rückgängig“); unten Abspielen, Warteschlange, Zur Playlist und unter „Mehr“ Als Nächstes, gehört/ungehört, Zum Album, in eigenen Playlists auch Nach oben, Nach unten und Entfernen. Auf der Albumseite {more} › „Behandeln als“ Musik, Hörbuch oder Podcast.",
            "Offline" to "Alles bleibt auf dem Handy (audio.json in der App).",
        )),
        HelpTopic("dokumente", "Dokumente", "Übersicht, Projekte, Suche im Inhalt, Favoriten und Tags", listOf(
            "Wo" to "Dateien › Dokumente zeigt eine Übersicht: Zuletzt geöffnet, Nach Typ, Favoriten, Projekte (Ordner mit mehreren Dokumenten) und Alle Dokumente. Oben zwischen Übersicht, Liste und Raster wechseln; „Zuletzt geöffnet“ steht in allen drei oben. Ein gewählter Filter bleibt, Zurück verlässt Dokumente. {more} › „Als Dateiliste“ zeigt die einfache Liste, der Chip „Übersicht“ dort führt zurück.",
            "Filter" to "Ein Chip „Filter“ (Regler-Symbol) öffnet Auswahl (Favoriten, Zuletzt geöffnet, Sensibel, Tags), Typ (PDF, Word, Tabellen, Folien, Text), Speicher und Größe. Daneben stehen die Typen mit Anzahl in derselben Zeile, antippen zeigt nur diesen Typ. Aktive Filter stehen als Chips darunter.",
            "Namen" to "Lange Nummern am Anfang und Unterstriche verschwinden aus der Anzeige, „Kein Titel“-Texte heißen nach ihrer ersten Zeile, Export-Ordner wie „2026-12-18 211606“ heißen „Export vom 18.12.2026, 21:16“. Die Dateien selbst bleiben unverändert.",
            "Favoriten und Tags" to "Lange tippen wählt Dokumente aus: oben Stern (Favorit), Teilen, Alle auswählen und Papierkorb (fragt vorher, wie in der Galerie). Unten Tags (eigene farbige Etiketten, eines gewählt), In den Tresor, In Dateien und „Mehr“. Favoriten zeigen einen kleinen Stern nach dem Namen.",
            "Suche im Inhalt" to "Die Suche findet Wörter auch im Text von PDF, Word, Tabellen, Folien und Textdateien, mit Seite oder Zeile. Das Suchverzeichnis liegt nur in der App und wird beim Laden aufgefrischt; {more} › „Suchverzeichnis neu aufbauen“.",
            "Sensible Dateien" to "Dateien mit Passwörtern, Schlüsseln oder Keystores (nach Name und Inhalt, nur auf dem Handy geprüft, nichts wird gesendet) bekommen ein Schloss. Der Hinweis bietet „In den Tresor“ an; „Nicht mehr fragen“ blendet ihn aus. Erkannt werden auch Schlüssel als Base64 (beginnen mit „MII…“) und Dateien, die nur ein Passwort enthalten. Lange drücken › „Als sensibel markieren“ oder „Nicht sensibel“ korrigiert die Prüfung von Hand.",
            "Leere Dateien" to "Werden grau mit „Leer“ gezeigt. {more} › „Leere Dateien zeigen“ blendet sie aus, „Leere Dateien aufräumen …“ legt sie nach Rückfrage in den Papierkorb.",
            "Geöffnete Dokumente" to "Texte öffnen in der Leseansicht (Stift oben = bearbeiten). Word: „Seite“ zeigt A4-Seiten mit Seitenzahlen (zoomen mit zwei Fingern), „Lesen“ fließt wie ein E-Book. Folien: „Folie“ einzeln zum Wischen mit Leiste unten, „Alle“ untereinander, „Vorführen“ im Vollbild (tippen = weiter). Tabellen: feste Kopfzeile und erste Spalte, Zahlen rechtsbündig, Blätter unten, oder „Karten“ je Zeile. Oben eine Infokarte mit Seiten, Wörtern, Lesezeit und „Zuletzt bei …“.",
        )),
        HelpTopic("netzwerk", "Netzwerk und PC", "Server, Zugriff vom PC und WLAN-Übertragung", listOf(
            "Lange drücken" to "Auf eine Server-Zeile: Lesezeichen, Bearbeiten, Löschen. In einem Server wählt lange drücken Dateien aus: unten Herunterladen, oben Alle auswählen und Löschen (fragt vorher, auf dem Server ist es endgültig).",
            "Server" to "Dateien › Netzwerk: Raspberry Pi oder Linux (SFTP), Windows- und NAS-Freigaben (SMB), FTP und Nextcloud (WebDAV). Durchsuchen, herunter- und hochladen. Passwörter werden verschlüsselt gespeichert. Bei der ersten SFTP-Verbindung zeigt die App den Fingerabdruck des Servers; das Passwort geht erst danach raus.",
            "Zugriff vom PC" to "Das Handy wird zum FTP-Laufwerk, solange du es einschaltest. Adresse in den Windows-Explorer tippen. Nach 30 Minuten ohne Nutzung schaltet es sich selbst aus.",
            "WLAN-Übertragung" to "Eine Adresse im Browser eines PCs öffnen, den Code eingeben und Dateien hinein ziehen oder herunterladen.",
            "Sicherheit" to "Beides läuft nur, solange du es einschaltest (Benachrichtigung mit „Stoppen“) und höchstens 30 Minuten ohne Nutzung, nur im WLAN oder mit eingeschaltetem Hotspot und nur für Geräte im selben Netz. Nach 10 falschen Codes ist Schluss, bis du es neu startest.",
        )),
        HelpTopic("scanner", "Scanner", "Dokumente scannen, verbessern, Text erkennen, speichern und teilen", listOf(
            "Scannen" to "Werkzeuge › Dokument scannen oder Dateien › Dokument scannen: die Seite wird erkannt und automatisch aufgenommen (Auto / Manuell oben). Zuschneiden mit Lupe unter „Ränder“.",
            "Modi" to "Über dem Auslöser: Dokument, Buch (ein Foto vom offenen Buch wird zu zwei Seiten), Ausweis (Vorder- und Rückseite in echter Größe auf einem Blatt) und Whiteboard (kräftige Farben, gleichmäßiges Licht).",
            "Aussehen" to "Original, Auto, Graustufen, Schwarzweiß oder Farbe+ für alle Seiten. „Verbessern“ pro Seite: Magisch säubern, Schatten entfernen, Falten glätten, Finger entfernen, Helligkeit, Kontrast und Schärfe, auf Wunsch „Auf alle Seiten“.",
            "Text" to "Reiter „Scan“: eine Zeile antippen kopiert genau diese Zeile (Betrag, IBAN, Rechnungsnummer). Reiter „Text“: den erkannten Text korrigieren, alles kopieren, als Notiz speichern oder vorlesen. Korrekturen landen auch im durchsuchbaren PDF, in Word und Text. Alles läuft auf dem Handy, ohne Internet.",
            "Speichern und teilen" to "„Weiter“: Format (PDF, JPG, PNG, Word, Text), durchsuchbar, Qualität (Klein, Mittel, Hoch), dann Speichern (Dokumente/Scans oder dein Ordner), Teilen, Drucken, Als Notiz, Ordner wählen …, E-Mail, Text kopieren oder In Galerie (Bilder/Scans). Seitengröße: A4, Letter, Legal, A5 oder wie gescannt.",
            "Scan bearbeiten" to "Als PDF in Dokumente/Scans gespeicherte Scans bleiben bearbeitbar: im PDF unten „Scan bearbeiten“ (oder {more}) öffnet alle Seiten wieder, zum Nachschneiden, Drehen, Verbessern oder für weitere Seiten. Gespeichert wird über das alte PDF. Die Fotos dafür bleiben in der App und verschwinden 31 Tage nach dem Löschen des PDFs.",
            "Einstellungen" to "Einstellungen › Dateien › Scanner: automatisch auslösen, Start-Filter, Seitengröße, Format, Startmodus und Speicherort, jeweils auch „Wie zuletzt“.",
        )),
        HelpTopic("werkzeuge", "Werkzeuge", "PDF, Bilder, Dokument-Scanner und QR-Code", listOf(
            "PDF zusammenfügen" to "Mehrere PDFs wählen, Reihenfolge mit den Pfeilen ändern, zu einer PDF zusammenfügen.",
            "PDF teilen" to "Seitenbereiche wie „1-3, 5, 8-“ (jeder Bereich eine Datei) oder jede Seite als eigene PDF.",
            "Seiten ordnen" to "Alle Seiten als Vorschau. Eine Seite antippen, dann verschieben, drehen oder löschen, und als neue PDF speichern.",
            "Unterschreiben" to "Unterschrift mit dem Finger zeichnen (bleibt nur auf dem Handy gespeichert), Seite wählen, Unterschrift hinschieben und in der Größe anpassen.",
            "Formulare" to "Ausfüllbare PDF-Formulare: Textfelder, Kästchen und Auswahllisten. „Fixieren“ macht daraus normalen Text, der sich nicht mehr ändern lässt.",
            "Bilder" to "Ein Bild zuschneiden (frei oder 1:1, 4:3, 3:2, 16:9, 9:16) und drehen, oder viele auf einmal verkleinern (Prozent oder höchstens 1080/1600/2048 Pixel), als JPG, PNG oder WebP mit wählbarer Qualität.",
            "Standort entfernen" to "„Standort entfernen“ löscht nur die GPS-Daten, Bild und Qualität bleiben gleich. „Alle Daten“ entfernt auch Kamera, Datum und Co. Gut vor dem Teilen.",
            "Wo landet was" to "PDFs in Dokumente/Multi-App/PDF, Bilder in Bilder/Multi-App. Das Original bleibt immer unverändert. Danach direkt Öffnen oder Teilen.",
            "Dokument scannen" to "Öffnet den Scanner (siehe „Scanner“).",
            "QR-Code" to "Eigener Scanner in Multi-App: Code in den Rahmen halten, mit Taschenlampe, oder einen Code aus einem Bild der Galerie lesen. Oben {palette} wählt eins von 12 Rahmen-Designs (Ecken ist der Standard; Klassisch, Laser, Neon, Radar, Bunt, Raster, Puls, Pixel, Sucher, Polarlicht, Ziel). Die letzten 100 Scans stehen im Verlauf (nur auf dem Handy). Läuft offline; die Kamera braucht einmal die Erlaubnis.",
            "Aus Dateien" to "In Dateien eine PDF oder ein Bild lange antippen, dann {more} › „Mit Werkzeugen bearbeiten“.",
        )),
        HelpTopic("tresor", "Tresor", "Verschlüsselte Fotos und Dateien", listOf(
            "Suchen" to "Im offenen Tresor oben {search} tippen und einen Namen eingeben.",
            "Einrichten" to "Beim ersten Öffnen ein Tresor-Passwort festlegen. Wer es vergisst, kommt nicht mehr an die Dateien; es gibt keine Hintertür.",
            "Hineinlegen" to "„Hinzufügen“ oder in Dateien lange tippen › {more} › „In den Tresor“. Danach fragt die App, ob die Originale gelöscht werden sollen, damit sie nicht mehr in der Galerie stehen (nur die, die wirklich im Tresor sind; sie kommen erst in den Papierkorb).",
            "Verschlüsselung" to "AES-256, auch Dateinamen und Vorschaubilder. Ohne Passwort kann niemand die Dateien öffnen, auch nicht über einen PC.",
            "Fingerabdruck" to "{more} › „Mit Fingerabdruck öffnen“. Werden am Handy Fingerabdrücke geändert, geht wieder nur das Passwort.",
            "Ansehen und herausholen" to "Bilder zeigt der Tresor selbst. Andere Dateien öffnen in einer App über eine kurzzeitige Kopie, die beim Schließen gelöscht wird. Lange tippen zum Auswählen, dann „Herausholen“ in einen Ordner oder löschen.",
            "Schließen" to "Mit dem Schloss oben, und von selbst nach 30 Sekunden im Hintergrund oder wenn die App-Sperre greift.",
            "Neues Handy" to "Der Tresor ist nicht in der normalen Sicherung. {more} › „Tresor sichern …“ speichert ihn verschlüsselt als ZIP; auf dem neuen Handy mit „Tresor wiederherstellen …“ und demselben Passwort öffnen.",
        )),
        HelpTopic("archive", "Archive", "Packen, entpacken und hineinschauen", listOf(
            "Eine Ansicht" to "Die Kachel Archive zeigt dasselbe wie Dateien › Archive: alle Archive auf dem Handy, oben „Zuletzt geöffnet“ mit Typ und was du zuletzt gemacht hast (Inhalt angesehen, Entpackt, Getestet).",
            "Entpacken" to "RAR4/RAR5, 7z, ZIP, TAR, GZ, BZ2, XZ, ISO, CAB und mehr, mit Passwort und geteilten Archiven. Lange drücken wählt aus, unten „Entpacken“ packt in einen Ordner daneben aus, „Mehr“ › „Entpacken nach …“ in einen Ordner deiner Wahl.",
            "Hineinschauen" to "Ein Archiv antippen: durch Ordner gehen, einzelne Dateien öffnen oder nur ausgewählte entpacken.",
            "Packen" to "Oben „Packen“ für Dateien aus anderen Apps, oder Dateien auswählen und „Packen“. Als ZIP, 7z (AES-256 mit Passwort) oder TAR, mit wählbarer Kompression: Speichern, Schnell, Normal oder Beste.",
            "Testen" to "Prüft, ob ein Archiv beschädigt ist: im Inhalt mit dem Prüf-Symbol, auswählen und unten „Testen“, oder {more} oben › „Alle testen“ (läuft im Hintergrund weiter). Danach steht an der Zeile geprüft, beschädigt oder Passwort. „Testen …“ oben prüft ein Archiv aus einer anderen App.",
        )),
        HelpTopic("rechner", "Rechner", "Rechnen, Umrechnen und Werkzeuge", listOf(
            "Verlauf" to "Eine Rechnung im Verlauf antippen übernimmt das Ergebnis; lange drücken: Ergebnis kopieren, Rechnung kopieren oder Löschen (mit Rückgängig).",
            "Rechner" to "Grundrechenarten, Klammern, Prozent und wissenschaftliche Funktionen (Pfeil ⌄: sin, cos, tan, ln, log, Wurzel, Potenz, !, ±, 1/x, ∛, |x|, nCr, nPr, DEG/RAD; INV macht daraus asin, eˣ, 10ˣ, x², ʸ√x). Gerechnet wird exakt mit 34 Stellen. Tippe in die Rechnung, um den Cursor dorthin zu setzen, oder schiebe ihn mit ◀ ▶ neben DEG; Tasten fügen dort ein. Speicher: MC löscht, M+ und M− zählen das Ergebnis dazu oder ab, MR setzt ihn an die Stelle der Zahl, die du gerade tippst. Eingefügtes wie „1e5“ oder „2.5e-3“ gilt als Zehnerpotenz. Nach „=“ lässt sich die ganze Rechnung scrollen und antippen, um dort weiterzuschreiben. Anzeige lange drücken: Ergebnis oder Rechnung kopieren, Einfügen. Stimmt etwas nicht (z. B. durch 0), steht der Grund unter der Rechnung. Die letzten drei Rechnungen stehen über der Anzeige.",
            "Verlauf" to "Alle Rechnungen zum erneuten Verwenden. „Verlauf löschen“ leert ihn, mit „Rückgängig“.",
            "Umrechner" to "15 Kategorien wie Länge, Gewicht, Temperatur und Datenmenge. Einen Wert lange drücken: Kopieren oder Einfügen. Auch die Ergebnisse der Werkzeuge lassen sich antippen und kopieren. Währungen mit Kursen der EZB: einmal laden oder automatisch (Online-Funktion, standardmäßig aus).",
            "Werkzeuge" to "Mehrwertsteuer für jedes Land, Rabatt, Rechnung teilen, Prozent, Datum und Arbeitstage, Alter und eigene Formeln.",
            "Rechner-Einstellungen" to "Einstellungen › Rechner: Tasten rund, eckig oder flach, Vibration und Tastenton, Komma oder Punkt als Dezimalzeichen und die Zahl der Nachkommastellen.",
        )),
        HelpTopic("uhr", "Uhr", "Wecker, Weltuhr, Timer, Stoppuhr und Schlafenszeit", listOf(
            "Wecker" to "Auf {add} tippen und die Uhrzeit wählen. Antippen öffnet Name, Tage, Datum, Weckton (auch eigene Audiodatei), Vibration, „Langsam lauter“ und „Nicht an Feiertagen“ (Land aus Einstellungen › Kalender und Feiertage). Er klingelt auch im Lautlos-Modus und über dem Sperrbildschirm. Lange drücken wählt Wecker aus: unten Ein/Aus und Bearbeiten, oben Löschen (mit Rückgängig). „Löschen“ im geöffneten Wecker fragt nicht mehr, unten erscheint „Rückgängig“.",
            "Klingeln" to "Groß „Aus“ oder „Schlummern“. Die Lautstärketasten schlummern (einstellbar). Nach 10 Minuten verstummt er von selbst und hinterlässt „Verpasster Wecker“.",
            "Überspringen" to "Zwei Stunden vorher kommt ein Hinweis mit „Nur diesmal überspringen“. Im Wecker geht das auch mit „Nächsten überspringen“.",
            "Wecker exportieren" to "Oben {more} › „Wecker exportieren“ speichert alle Wecker als JSON-Datei, „Wecker importieren“ holt sie zurück (doppelte werden übersprungen). Sie sind auch in der normalen Sicherung.",
            "Weltuhr" to "Uhrzeit hier und an beliebig vielen Orten, ganz ohne Internet. Antippen eines Orts zeigt groß Uhrzeit, Datum und Zeitunterschied; lange drücken: sortieren, als Heimatzeit, entfernen (mit Rückgängig). Auf Reisen zeigt sie automatisch „Zuhause“.",
            "Timer" to "Ziffern tippen wie bei der Mikrowelle (1, 3, 0 = 1:30) oder eine Schnellwahl. Mehrere Timer gleichzeitig, mit Namen, Pause und +1 Min., auch in der Benachrichtigung. Einen Timer lange drücken: Löschen (mit Rückgängig).",
            "Stoppuhr" to "Start, Runde, Pause, Zurücksetzen (mit „Rückgängig“). Schnellste Runde grün, langsamste rot. Runden teilen oder als CSV speichern. Läuft weiter, wenn die App zu ist.",
            "Schlafenszeit" to "Erinnerung vor dem Schlafengehen, Weckzeit mit Schlafdauer, optional „Nicht stören“ bis zum Wecker. Einschlafgeräusche (Rauschen, Wellen, Regen) werden auf dem Handy erzeugt und am Ende leiser.",
            "Nachtuhr" to "Das Mond-Symbol oben zeigt eine große, gedimmte Uhr für den Nachttisch. Antippen schließt sie.",
            "Andere Apps" to "„Wecker stellen“ und „Timer stellen“ aus anderen Apps oder dem Assistenten können Multi-App Uhr wählen. Widget „Uhr“: Uhrzeit, nächster Wecker und bis zu drei Orte.",
        )),
        HelpTopic("apps", "Apps sichern", "Installierte Apps als APK speichern", listOf(
            "Sichern" to "Apps auswählen und als APK speichern oder teilen. Apps mit mehreren Teilen werden als .apks-Bündel gespeichert.",
            "Filter" to "Oben „Benutzer | System“, Suche und Sortieren über das Symbol in der Leiste oben.",
            "Details" to "App-Info öffnen und App deinstallieren („Deinstallieren“).",
        )),
        HelpTopic("galerie", "Galerie", "Fotos, Alben, Videos, Bearbeiten und Papierkorb", listOf(
            "Suchen" to "Oben {search} tippen: findet Fotos und Videos nach Dateiname oder Album.",
            "Fotos" to "Alle Fotos und Videos nach Tagen, neueste oben. Filter in einer Zeile: Alle, Fotos, Videos, Favoriten, Screenshots. Bei „Screenshots“ wird die Zeile zu App-Chips (WhatsApp, Instagram …); der Chip „← Screenshots“ oder Zurück bringt die normalen Chips wieder. Über {more} größere oder kleinere Vorschau.",
            "Alben" to "Jeder Ordner mit Fotos, die Kamera zuerst; SD-Karte und USB-Stick sind markiert. Sortieren nach Datum, Name, Größe oder Anzahl. Oben Favoriten, Große Dateien und Papierkorb.",
            "Ordner ausblenden" to "{more} › Ordneroptionen: Haken weg, und der Ordner erscheint nicht mehr in Fotos und Alben. Lange auf ein Album tippen geht auch.",
            "Ansehen" to "Wischen zum nächsten Bild, mit zwei Fingern oder doppeltem Tippen zoomen. Oben der Stern für Favoriten, unter {more} Diashow, Verwenden als (Hintergrund, Kontakt) und In anderer App bearbeiten.",
            "Videos" to "Spielen direkt in der Galerie, mit Position, Pause und Ton aus. „Schneiden“ speichert Anfang bis Ende als neues Video.",
            "Bearbeiten" to "Zuschneiden (frei oder 1:1, 4:3, 16:9 …), drehen, spiegeln, Automatisch, 11 Filter und Regler für Helligkeit, Kontrast, Farbe und Wärme. „Kopie speichern“ lässt das Original stehen, „Ersetzen“ überschreibt es in voller Größe mit Datum und Ort; die alte Fassung kommt in den Papierkorb. HEIC-Fotos werden als JPEG-Kopie gespeichert.",
            "Mehrere auswählen" to "Lange auf ein Bild tippen, dann weitere antippen; ein Tipp auf das Datum nimmt den ganzen Tag. Oben Favorit, Teilen, Alle auswählen und Papierkorb (fragt vorher, wie in Dokumente). Unten In Album, Collage (2 bis 9 Fotos), Als PDF und unter „Mehr“ In Album kopieren und In den Tresor.",
            "Info" to "Datum, Größe, Auflösung, Ordner, Kamera und Belichtung. Hat das Foto einen Ort, öffnet ihn deine Karten-App.",
            "Papierkorb" to "{more} › Papierkorb. Derselbe Papierkorb wie in Dateien, hier nur mit Fotos und Videos: als Raster nach Löschtag, unten rechts die restlichen Tage, unten links die Länge eines Videos. Nach 30 Tagen wird endgültig gelöscht. Antippen zeigt das Bild mit Wiederherstellen und Endgültig löschen; lange tippen wählt mehrere aus. Ohne Zugriff auf alle Dateien nutzt die Galerie den Papierkorb von Android; was dort noch liegt, steht auch hier.",
            "Standard-Galerie" to "Kamera öffnen, auf das kleine Vorschaubild tippen, „Multi-App Galerie“ und „Immer“ wählen. Ob die Kamera fragt, entscheidet die Kamera-App; die Samsung-Kamera öffnet immer die Samsung-Galerie.",
            "Fotos oder Alben zuerst" to "{more} › Galerie-Einstellungen › „Beim Öffnen zeigen“: Fotos, Alben oder Zuletzt (der Tab, den du zuletzt benutzt hast).",
            "Weniger Nachfragen" to "Android fragt vor Papierkorb und Verschieben. Mit „Medien verwalten“ ({more} › Galerie-Einstellungen, ab Android 12) oder dem Zugriff auf alle Dateien fällt die Frage weg.",
            "Offline" to "Die Galerie arbeitet nur auf dem Handy, ohne Internet und ohne Konto.",
        )),
        HelpTopic("sicherung", "Sicherung", "Daten sichern und wiederherstellen", listOf(
            "Sicherung als Datei" to "Einstellungen › Sicherung: Aufgaben, Notizen mit Fotos und früheren Versionen, Offline-Termine, Vorlagen und Einstellungen in einer ZIP-Datei, optional mit Passwort (AES-256). Die Sperre ist nicht dabei.",
            "Frühere Stände" to "Multi-App legt jeden Tag eine Sicherheitskopie auf dem Handy an (ohne Internet). Einstellungen › Sicherung › Frühere Stände zeigt die letzten 7 Tage zum Zurückholen. Ist die Datei mit deinen Daten beschädigt, fragt die App beim Start, ob sie den letzten Stand zurückholen soll.",
            "Google-Sicherung" to "Multi-App gibt keine Daten an die Google-Cloud-Sicherung des Handys. Beim Umzug direkt von Handy zu Handy kommen sie mit, sonst über „Sicherung als Datei“.",
            "Automatische Sicherung" to "Aufträge für App-Daten und Ordner: als ZIP nach Google Drive, Dropbox oder OneDrive (über deren App), in einen Ordner (SD-Karte, USB-Stick, Nextcloud-App) oder auf einen Server. Von Hand, täglich oder wöchentlich, optional nur im WLAN. Die neue Sicherung wird erst fertig gebaut und geprüft, dann ersetzt sie die alte.",
            "Gespiegelte Ordner" to "Bei Ordner- und Server-Zielen werden nur neue und geänderte Dateien kopiert. Am Ziel wird nie etwas gelöscht.",
            "Wiederherstellen" to "„Wiederherstellen“ und die Sicherungsdatei wählen, auch direkt aus Google Drive. Auch eine Umzug-Datei geht. Ersetzt die aktuellen Daten.",
            "Neues Handy" to "Einstellungen › Sicherung › „Neues Handy“ packt Multi-App selbst (zum Installieren) und alle Daten in eine Datei, standardmäßig mit Passwort. Per Quick Share, Bluetooth, Kabel, USB-Stick oder E-Mail aufs neue Handy, ohne Internet. Dort die APK in der Datei antippen, Multi-App öffnen und beim Start „Aus Sicherung wiederherstellen“ mit derselben Datei. Sperre und Berechtigungen richtest du dort neu ein. Andere Apps nimmt das nicht mit: Android lässt keine App die Daten einer anderen lesen. Dafür beim Einrichten des neuen Handys „Apps und Daten kopieren“ nutzen.",
            "Aus anderer App übernehmen" to "Einstellungen › Sicherung, oder in Notizen und Aufgaben {more}: Export- oder Sicherungsdatei einer anderen App wählen. Simple Notepad (.snz), Google Keep, Google Tasks und Google Kalender (Takeout-ZIP), Evernote (.enex), ColorNote-Sicherung (Passwort sonst 0000), Todoist, TickTick und andere CSV-Listen, Notion-Export und Markdown. Vorher siehst du, was drin ist. Alles bleibt offline, schon vorhandene Notizen und Aufgaben werden übersprungen. Wie du an die Datei kommst, steht im Fenster unter „So bekommst du die Datei“. Gesperrte Notizen und Bilder kommen nicht mit.",
        )),
        HelpTopic("sprache", "Sprache und Vorlesen", "Sprechen statt tippen, Diktieren und Vorlesen, offline", listOf(
            "Einschalten" to "Alles ist zuerst aus. Einstellungen › Sprache und Vorlesen: jede Funktion einzeln einschalten. Es wird nur Deutsch auf dem Handy erkannt und gesprochen, ohne Internet („Nur auf dem Gerät“ ist an). Die Offline-Prüfung zeigt, ob die Sprachdaten da sind, und lädt sie mit „Laden“.",
            "Mikrofon in Eingabefeldern" to "Ein Mikrofon in Aufgabe, Termin-Titel, den Suchfeldern und der Einstellungen-Suche. Antippen und sprechen, der Text erscheint beim Sprechen. Beim ersten Mal fragt Android nach dem Mikrofon.",
            "Sprechen zum Anlegen" to "„Sprechen“ im Plus-Menü {add}: sagen, was du willst, z. B. „Zahnarzt morgen halb zehn“. Danach Aufgabe, Termin oder Notiz wählen. Auch als Schnell-Kachel „Sprechen“, oder das Plus gedrückt halten, sprechen und loslassen: mit Uhrzeit wird es ein Termin, sonst eine Aufgabe, „Notiz …“ macht eine Notiz. „Rückgängig“ nimmt es zurück.",
            "Diktieren" to "In einer Notiz „Diktieren“: das Handy hört weiter zu, bis du „Fertig“ tippst. Satzzeichen über Knöpfe (Punkt, Komma, Neue Zeile …) oder gesprochen („Punkt“, „Komma“). Mit „Satzzeichen automatisch“ setzt die Erkennung sie selbst (ab Android 13).",
            "Sprachmemo" to "In einer Notiz „Aufnehmen“: eine Sprachaufnahme in der Notiz, mit Player. Ab Android 13 wird der Text dazu auf dem Handy erkannt und unter „🎤“ in die Notiz geschrieben. Nicht bei gesperrten Notizen und Checklisten; wird eine Notiz danach gesperrt, wird auch das Sprachmemo verschlüsselt. Wer die Notiz während der Aufnahme verlässt, behält das bis dahin Aufgenommene.",
            "Vorlesen" to "Notizen (🔊 oben in der Notiz), Textdateien ({more}), erkannter Text beim Scannen und jeder Hilfe-Tipp lassen sich vorlesen, auch bei ausgeschaltetem Bildschirm. Der Player zeigt den aktuellen Satz: zurück, Pause, weiter, Tempo 0,75× bis 2,0×. Steuern geht auch über die Benachrichtigung, den Sperrbildschirm und Kopfhörer-Tasten.",
            "Dein Tag zum Anhören" to "Ein kleines 🔊 auf der Heute-Karte und in der Benachrichtigung „Plane deinen Tag“ liest Termine, Aufgaben und Countdowns vor. Optional morgens beim ersten Öffnen (vor 12 Uhr, nie bei lautlos oder Nicht stören).",
            "Rechner" to "Mikrofon im Rechner: „zwölf Komma fünf mal vier“ wird zur Rechnung. 🔊 neben DEG/RAD liest das Ergebnis vor.",
            "Erinnerungen ansagen" to "Erinnerungen werden zusätzlich angesagt, nur mit Kopfhörern oder immer. Nie bei lautlos, Vibration, Nicht stören oder während eines Anrufs. Bei eingeschalteter Sperre sagt die App nur „Erinnerung“.",
            "Vorlesen im Textmenü" to "In anderen Apps Text markieren › „Vorlesen“. In Multi-App selbst bieten die Textfelder diesen Eintrag nicht an.",
            "Stimme und Tempo" to "Deutsche Stimme des Handys und Sprechtempo wählen, mit „Probe hören“.",
        )),
        HelpTopic("einstellungen", "Aussehen und Einstellungen", "Farben, Designs, App-Symbol, Sperre, Widgets und Online-Funktionen", listOf(
            "Lange drücken" to "Auf eine Einstellung: „Auf Standard zurücksetzen“ (zeigt, wie sie neu eingerichtet ist) und „Was macht das?“, das die Hilfe dazu sucht.",
            "Einstellungen finden" to "Einstellungen zeigt Gruppen mit ihrem aktuellen Stand. Oben suchen (z. B. „Tiefschwarz“) und vier Schnellschalter: Dunkel, Sperre, Updates und Sichern. In jeder Gruppe führt das Fragezeichen zur passenden Hilfe.",
            "Hilfe" to "Themen mit Symbolen, Suche nach einzelnen Tipps mit Sprung zur Einstellung, Schritt-für-Schritt-Anleitungen und „Neu in Version …“. Aus jedem Bereich über das Raster-Symbol {apps} › Hilfe zu …",
            "Aussehen" to "System, Hell oder Dunkel, Tiefschwarz für OLED, 8 Akzentfarben oder eine eigene Farbe.",
            "Farben vom Hintergrundbild" to "Ab Android 12: Farben aus deinem Hintergrundbild übernehmen. Der Farbstil (Lebhaft, Pastell, Neutral, Mono) gilt für alle Farben.",
            "Durchsichtig" to "Das Hintergrundbild des Handys scheint durch die App. Mit dem Regler stellst du ein, wie stark (bis 70 %, damit Texte lesbar bleiben).",
            "Farbverlauf" to "Optional ein sanfter Farbverlauf hinter der Startseite.",
            "Ecken und Schrift" to "Ecken von eckig bis rund, Schrift (System, Rund, Serif, Mono) und Textgröße von 80 bis 140 %.",
            "Designs" to "Fertige Designs mit einem Tipp anwenden, das aktuelle Aussehen als eigenes Design speichern und als Code teilen oder einen Code einfügen.",
            "App-Symbol" to "Einstellungen › Aussehen und Designs › App-Symbol: eines der 12 fertigen Symbole antippen, oder unter „Eigenes Symbol zusammenstellen“ Form (Kacheln, Blüte, Symbole, Stapel, Monogramm), Hintergrund (Farbe, Dunkel, Hell, Verlauf, Neon, Transparent) und Farbe wählen. Danach muss das Symbol auf dem Startbildschirm eventuell neu abgelegt werden.",
            "Bedienung" to "Animationen (aus, schnell, normal, verspielt), Vibration und ihre Stärke, Wischen zwischen Bereichen und Konfetti, wenn eine Liste erledigt ist. „Zurück aus Dateien-Bereichen zur Startseite“ und „Letzten Reiter merken“ (Uhr und Rechner öffnen auf dem zuletzt benutzten Reiter).",
            "Sperre" to "Die ganze App oder nur die Notizen mit Fingerabdruck oder Passwort schützen. Nach 30 Sekunden im Hintergrund wird wieder gesperrt. Gesperrt zeigen Widgets, Heute-Karte, Erinnerungen und die Vorschau der letzten Apps keinen Inhalt. „Passwort vergessen?“ entsperrt mit der Displaysperre des Handys.",
            "Widgets" to "Heute, Mein Tag, Schnelle Notiz und Lesezeichen für den Startbildschirm. Einstellungen › Widgets und Schnelleinstellungen: Deckkraft (ab Android 12), Farben „Wie die App“ (Design und Akzentfarbe) oder „Klassisch blau“, hell oder dunkel, und Textgröße.",
            "Schnelleinstellungen" to "Kacheln für neue Notiz, neue Aufgabe, Rechner, Scanner und QR-Code im Wischmenü von oben, dazu „Sprechen“, wenn es unter Sprache und Vorlesen eingeschaltet ist.",
            "Online-Funktionen" to "Alles funktioniert offline. Automatische Updates, Währungskurse, Schulferien, Feiertage für Länder ohne eingebaute Regeln und Cloud-Sicherung gehen nur ins Internet, wenn du sie einschaltest. Updates und Kurse sind empfohlen.",
            "Updates" to "Einstellungen › Hilfe und Über: nach Updates suchen. Mit automatischen Updates prüft die App (zweimal täglich, täglich oder wöchentlich, wahlweise nur im WLAN) und installiert still.",
            "Einrichtung" to "Die Fragen vom ersten Start unter Einstellungen › Hilfe und Über › Einrichtung erneut durchgehen.",
        )),
    )

    /** One search hit: a single tip with the chapter it is in. */
    class Hit(val topic: HelpTopic, val title: String, val body: String)

    fun hits(q: String): List<Hit> {
        val t = q.trim()
        if (t.isEmpty()) return emptyList()
        return topics.flatMap { h ->
            h.tips.filter { it.first.contains(t, true) || plain(it.second).contains(t, true) }.map { Hit(h, it.first, it.second) } +
                // a chapter whose title matches but none of its tips: show its first tip
                (if (h.title.contains(t, true) && h.tips.none { it.first.contains(t, true) || plain(it.second).contains(t, true) })
                    listOfNotNull(h.tips.firstOrNull()?.let { Hit(h, it.first, it.second) }) else emptyList())
        }
    }

    fun search(q: String): List<HelpTopic> {
        val t = q.trim()
        if (t.isEmpty()) return topics
        return topics.mapNotNull { h ->
            val hit = h.title.contains(t, true) || h.summary.contains(t, true)
            val tips = if (hit) h.tips else h.tips.filter { it.first.contains(t, true) || it.second.contains(t, true) }
            if (tips.isEmpty()) null else HelpTopic(h.key, h.title, h.summary, tips)
        }
    }
}
