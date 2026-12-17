package com.multiapp.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One help chapter: title, short summary and the tips in it. */
class HelpTopic(val key: String, val title: String, val summary: String, val tips: List<Pair<String, String>>)

/** Text of the in-app help (Einstellungen › Hilfe). Keep it in step with the README. */
object Help {
    var show by mutableStateOf(false)

    val topics = listOf(
        HelpTopic("start", "Startseite", "Heute-Karte, Kacheln, Suche und das Plus", listOf(
            "Heute-Karte" to "Zeigt Termine, Aufgaben für heute, eine angeheftete Notiz und Countdowns. Mit dem Auge ausblenden, unter Einstellungen › Startseite wieder einblenden und einzelne Teile wählen.",
            "Kacheln" to "Tippen öffnet den Bereich. Reihenfolge ändern und Kacheln ausblenden: Regler-Symbol oben rechts oder Einstellungen › Startseite. Alles passt auf einen Bildschirm.",
            "Plus-Knopf" to "Neuer Termin, neue Aufgabe, Notiz, Checkliste oder Foto-Notiz direkt von der Startseite.",
            "Suche" to "Lupe oben: sucht gleichzeitig in Aufgaben, Notizen, Terminen und Dateinamen.",
            "QR-Code" to "QR- und Barcodes scannen: Links öffnen, WLAN verbinden, Kontakte und Termine speichern oder als Notiz behalten.",
            "Zwischen Bereichen wechseln" to "In jedem Bereich oben das Raster-Symbol: alle Bereiche als Liste. Mit „Wischen zwischen Bereichen“ (Einstellungen › Bedienung) auch durch Wischen nach links oder rechts.",
            "Anordnung" to "Regler-Symbol oben rechts: 2 Spalten, 3 Spalten oder Liste, Kachelgröße, neutrale oder getönte Kacheln.",
            "Eigene Kachel" to "Kachel lange drücken (oder im Regler-Menü auf ihr Symbol tippen): eigene Farbe und eigenes Symbol. „Zurücksetzen“ stellt das Original wieder her.",
            "Heute-Karte gestalten" to "Im Regler-Menü: ausführlich, kompakt oder aus, Reihenfolge der Teile (Countdown, Termine, Aufgaben, Notiz) und eine Begrüßung mit deinem Namen.",
        )),
        HelpTopic("kalender", "Kalender", "Monat, Woche, Liste, Feiertage und der Offline-Kalender", listOf(
            "Ansichten" to "Oben zwischen Monat, Woche und Liste wechseln. Die Liste zeigt die nächsten 90 Tage.",
            "Monatsansicht anpassen" to "Einstellungen › Kalender › Ansicht: Termine als Punkte, Balken oder Titel, Wochenenden hervorheben und vergangene Tage abdunkeln.",
            "Neuer Termin" to "Plus-Knopf. Mit Ort, mehreren Erinnerungen, Kalender, Wiederholung und Farbe. Tippen auf einen Termin öffnet ihn zum Bearbeiten.",
            "Offline-Kalender" to "Kalender „Multi-App (nur auf diesem Handy)“: Termine ohne Konto und ohne Internet, mit Erinnerungen und Wiederholung. Sie sind in der Sicherung enthalten.",
            "Handy-Kalender" to "Mit der Kalender-Berechtigung zeigt und bearbeitet Multi-App die Kalender des Handys, z. B. Google Kalender, und bleibt mit ihnen synchron.",
            "Feiertage" to "Einstellungen › Kalender: Land und Region wählen (jedes Land), welche Arten von Tagen gezeigt werden (gesetzlich, christlich, jüdisch, islamisch, hinduistisch, orthodox, Aktionstage), einzelne Tage ausblenden und weitere Länder in eigener Farbe.",
            "KW und Wochenstart" to "Kalenderwochen-Spalte ein- oder ausschalten, Woche ab Montag, Sonntag oder Samstag.",
            "Schulferien" to "Optional und online: Schulferien deiner Region laden. Standardmäßig aus.",
            "Eigene Zeiträume" to "Urlaub, Projekte oder Prüfungsphasen als farbige Zeiträume im Kalender.",
            "Geburtstage" to "Mit der Kontakte-Berechtigung erscheinen Geburtstage aus deinen Kontakten.",
            "Aus anderen Apps" to "Multi-App erscheint bei „Zum Kalender hinzufügen“. Buchungen (Flug, Zug, Hotel) über „Teilen › Als Termin“ werden zu einem vorausgefüllten Termin.",
            ".ics-Dateien" to "Eine .ics-Datei in Dateien antippen oder teilen, um die Termine zu übernehmen.",
            "Countdown" to "Reisen und Urlaub zählen auf der Heute-Karte herunter. Andere Termine im Termin über „Countdown“ markieren.",
        )),
        HelpTopic("aufgaben", "Aufgaben", "Mein Tag, Listen, Erinnerungen und Wiederholungen", listOf(
            "Listen" to "Mein Tag, Wichtig, Geplant und eigene Listen. Aufgaben haben Schritte, Fälligkeit, Erinnerung und Notizen.",
            "Datum im Titel" to "„Zahnarzt morgen 9 Uhr“ setzt Datum und Uhrzeit, „!“ macht die Aufgabe wichtig, „#Einkauf“ legt sie in die Liste Einkauf. Abschaltbar.",
            "Plane deinen Tag" to "Vorschläge aus überfälligen und bald fälligen Aufgaben für Mein Tag, optional mit Benachrichtigung am Morgen.",
            "Wiederholen" to "Täglich, wöchentlich, monatlich, jährlich oder eigene Regeln: alle N Tage/Wochen/Monate, bestimmte Wochentage, mit Ende oder ab Erledigung.",
            "Erinnerungen" to "Kommen auf die Minute. In der Benachrichtigung „Erledigt“ oder „10 Min. später“.",
            "Importieren" to "Aufgaben aus Text oder über das Teilen-Menü anderer Apps anlegen.",
        )),
        HelpTopic("notizen", "Notizen", "Ordner, Checklisten, Sperre, Vorlagen und Versionen", listOf(
            "Notizen und Checklisten" to "Mit Farben, Ordnern, Fotos und Anheften. Alles speichert sich automatisch.",
            "Sperren" to "Einzelne Notizen mit Passwort sperren. Ihr Inhalt wird dann mit AES-256 verschlüsselt.",
            "Vorlagen" to "Packliste, Einkauf, Umzug, Besprechung, Wochenplan, Rezept und eigene Vorlagen aus jeder Notiz.",
            "Rückgängig und Versionen" to "Beim Schreiben rückgängig und wiederholen. Frühere Versionen einer Notiz wiederherstellen.",
            "Papierkorb" to "Gelöschte Notizen bleiben 30 Tage im Papierkorb, mit „Rückgängig“ direkt nach dem Löschen.",
            "Erinnerung" to "Eine Notiz kann zu einer Uhrzeit erinnern.",
            "Importieren" to ".txt-Dateien oder ganze Ordner als Notizen übernehmen.",
        )),
        HelpTopic("notizenansicht", "Notizen-Ansicht", "Kacheln, Liste, Vorschau und Sortierung", listOf(
            "Ansicht" to "Einstellungen › Notizen: Kacheln, Liste oder große Karten, Vorschau mit 1 Zeile, 3 Zeilen oder allem Text.",
            "Farben und Sortierung" to "Notizfarben ein- oder ausschalten, sortieren nach zuletzt geändert, erstellt oder A–Z.",
        )),
        HelpTopic("dateien", "Dateien", "Speicher, Typen, Betrachter, Kopieren und Papierkorb", listOf(
            "Speicher" to "Interner Speicher, jede SD-Karte und jeder USB-Stick mit Namen und freiem Platz. Sticks erscheinen und verschwinden beim Ein- und Ausstecken. „Auswerfen“ öffnet die Speicher-Einstellungen von Android.",
            "Typen" to "Bilder, Videos, Audio, Dokumente, Installierbar (APK, APKS, XAPK, APKM), Archive, E-Books, Screenshots, Neu und Groß, über alle Speicher. Filter in einer Zeile, z. B. Intern/SD oder PDF/Word.",
            "Ansicht" to "Sortieren nach Name, Datum, Größe oder Typ, versteckte Dateien zeigen, Raster mit Vorschaubildern.",
            "Kopieren und Verschieben" to "Läuft im Hintergrund mit Fortschritt, Pause und Abbrechen. Bei gleichen Namen: Überspringen, Ersetzen, Beide behalten oder Nur wenn neuer.",
            "Betrachter" to "Eigener Bildbetrachter (wischen), Texteditor und Musikplayer.",
            "Lesezeichen" to "Ordner merken, auch auf SD-Karte und im Netzwerk. Ordner als Verknüpfung auf den Startbildschirm legen, Lesezeichen-Widget.",
            "Eigenschaften" to "Größe, Ordnergröße, Datum und Prüfsummen (MD5, SHA-256).",
            "Papierkorb" to "Gelöschte Dateien landen in /.Papierkorb-MultiApp und werden nach 30 Tagen gelöscht. Der Papierkorb übersteht eine Neuinstallation.",
            "Speicheranalyse" to "Große und doppelte Dateien finden und aufräumen.",
            "APKs installieren" to "APK, APKS, XAPK und APKM direkt installieren. Die Liste zeigt, ob eine Datei neuer als die installierte App ist.",
        )),
        HelpTopic("netzwerk", "Netzwerk und PC", "Server, Zugriff vom PC und WLAN-Übertragung", listOf(
            "Server" to "Dateien › Netzwerk: Raspberry Pi oder Linux (SFTP), Windows- und NAS-Freigaben (SMB), FTP und Nextcloud (WebDAV). Durchsuchen, herunter- und hochladen. Passwörter werden verschlüsselt gespeichert.",
            "Zugriff vom PC" to "Das Handy wird zum FTP-Laufwerk, solange du es einschaltest. Adresse in den Windows-Explorer tippen.",
            "WLAN-Übertragung" to "Eine Adresse im Browser eines PCs öffnen, den Code eingeben und Dateien hinein ziehen oder herunterladen.",
            "Sicherheit" to "Beides läuft nur, solange du es einschaltest (Benachrichtigung mit „Stoppen“), und nur im eigenen WLAN.",
        )),
        HelpTopic("scanner", "Scanner", "Dokumente scannen und Text erkennen", listOf(
            "Scannen" to "Dateien › Dokument scannen: die Seite wird erkannt und automatisch aufgenommen. Zuschneiden mit Lupe, Verbesserung (Auto, Graustufen, Schwarzweiß, Farbe+).",
            "PDF" to "Gespeichert als durchsuchbares PDF in Dokumente/Scans, mit Namensvorschlag wie „Rechnung Telekom 2026-12“.",
            "Text" to "Den Text einer Seite erkennen (auf dem Handy, ohne Internet), kopieren oder als Notiz speichern.",
        )),
        HelpTopic("archive", "Archive", "Packen, entpacken und hineinschauen", listOf(
            "Entpacken" to "RAR4/RAR5, 7z, ZIP, TAR, GZ, BZ2, XZ, ISO, CAB und mehr, mit Passwort und geteilten Archiven.",
            "Hineinschauen" to "Ein Archiv in Dateien antippen: durch Ordner gehen, einzelne Dateien öffnen oder nur ausgewählte entpacken.",
            "Packen" to "Als ZIP, 7z (AES-256 mit Passwort) oder TAR.",
            "Testen" to "Prüft, ob ein Archiv beschädigt ist.",
        )),
        HelpTopic("rechner", "Rechner", "Rechnen, Umrechnen und Werkzeuge", listOf(
            "Rechner" to "Grundrechenarten, Klammern, Prozent und wissenschaftliche Funktionen (sin, cos, tan, ln, log, Wurzel, Potenz, DEG/RAD). Die letzten drei Rechnungen stehen über der Anzeige.",
            "Verlauf" to "Alle Rechnungen zum erneuten Verwenden.",
            "Umrechner" to "15 Kategorien wie Länge, Gewicht, Temperatur und Datenmenge. Währungen mit Kursen der EZB: einmal laden oder automatisch (Online-Funktion, standardmäßig aus).",
            "Werkzeuge" to "Mehrwertsteuer für jedes Land, Rabatt, Rechnung teilen, Prozent, Datum und Arbeitstage, Alter und eigene Formeln.",
            "Rechner-Einstellungen" to "Einstellungen › Rechner: Tasten rund, eckig oder flach, Vibration und Tastenton, Komma oder Punkt als Dezimalzeichen und die Zahl der Nachkommastellen.",
        )),
        HelpTopic("apps", "Apps sichern", "Installierte Apps als APK speichern", listOf(
            "Sichern" to "Apps auswählen und als APK speichern oder teilen. Apps mit mehreren Teilen werden als .apks-Bündel gespeichert.",
            "Filter" to "Benutzer- oder System-Apps, Suche und Sortieren.",
            "Details" to "App-Info öffnen und App deinstallieren.",
        )),
        HelpTopic("sicherung", "Sicherung", "Daten sichern und wiederherstellen", listOf(
            "Sicherung als Datei" to "Einstellungen › Sicherung: Aufgaben, Notizen mit Fotos, Offline-Termine, Vorlagen und Einstellungen in einer ZIP-Datei, optional mit Passwort (AES-256).",
            "Automatische Sicherung" to "Aufträge für App-Daten und Ordner: als ZIP nach Google Drive, Dropbox oder OneDrive (über deren App), in einen Ordner (SD-Karte, USB-Stick, Nextcloud-App) oder auf einen Server. Von Hand, täglich oder wöchentlich, optional nur im WLAN.",
            "Gespiegelte Ordner" to "Bei Ordner- und Server-Zielen werden nur neue und geänderte Dateien kopiert. Am Ziel wird nie etwas gelöscht.",
            "Wiederherstellen" to "„Wiederherstellen“ und die Sicherungsdatei wählen, auch direkt aus Google Drive. Ersetzt die aktuellen Daten.",
        )),
        HelpTopic("einstellungen", "Aussehen und Einstellungen", "Farben, Designs, App-Symbol, Sperre, Widgets und Online-Funktionen", listOf(
            "Aussehen" to "System, Hell oder Dunkel, Tiefschwarz für OLED, 8 Akzentfarben oder eine eigene Farbe.",
            "Farben vom Hintergrundbild" to "Ab Android 12: Farben aus deinem Hintergrundbild übernehmen. Der Farbstil (Lebhaft, Pastell, Neutral, Mono) gilt für alle Farben.",
            "Durchsichtig" to "Das Hintergrundbild des Handys scheint durch die App. Mit dem Regler stellst du ein, wie stark.",
            "Farbverlauf" to "Optional ein sanfter Farbverlauf hinter der Startseite.",
            "Ecken und Schrift" to "Ecken von eckig bis rund, Schrift (System, Rund, Serif, Mono) und Textgröße von 80 bis 140 %.",
            "Designs" to "Fertige Designs mit einem Tipp anwenden, das aktuelle Aussehen als eigenes Design speichern und als Code teilen oder einen Code einfügen.",
            "App-Symbol" to "Einstellungen › App-Symbol: Stil und Farbe des Symbols auf dem Startbildschirm. Danach muss das Symbol auf dem Startbildschirm eventuell neu abgelegt werden.",
            "Bedienung" to "Animationen (aus, schnell, normal, verspielt), Vibration und ihre Stärke, Wischen zwischen Bereichen und Konfetti, wenn eine Liste erledigt ist.",
            "Sperre" to "Die ganze App oder nur die Notizen mit Fingerabdruck oder Passwort schützen. Nach 30 Sekunden im Hintergrund wird wieder gesperrt.",
            "Widgets" to "Heute, Mein Tag, Schnelle Notiz und Lesezeichen für den Startbildschirm. Einstellungen › Widgets: Deckkraft (ab Android 12), Farben wie die App, hell oder dunkel, und Textgröße.",
            "Schnelleinstellungen" to "Kacheln für neue Notiz, neue Aufgabe, Rechner, Scanner und QR-Code im Wischmenü von oben.",
            "Online-Funktionen" to "Alles funktioniert offline. Automatische Updates, Währungskurse, Schulferien und Cloud-Sicherung gehen nur ins Internet, wenn du sie einschaltest. Updates und Kurse sind empfohlen.",
            "Updates" to "Einstellungen › Über: nach Updates suchen. Mit automatischen Updates prüft die App (zweimal täglich, täglich oder wöchentlich, wahlweise nur im WLAN) und installiert still.",
            "Einrichtung" to "Die Fragen vom ersten Start unter Einstellungen › Einrichtung erneut durchgehen.",
        )),
    )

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
