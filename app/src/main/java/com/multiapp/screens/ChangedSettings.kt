package com.multiapp.screens

import com.multiapp.data.GridArea
import android.content.Context
import com.multiapp.data.Clock
import com.multiapp.data.HomeExtras
import com.multiapp.data.Look
import com.multiapp.data.NoteExtras
import com.multiapp.data.PhotoMore
import com.multiapp.data.Prefs
import com.multiapp.data.Settings
import com.multiapp.data.Store
import com.multiapp.data.TaskMore
import com.multiapp.data.Updater
import com.multiapp.data.Voice
import com.multiapp.data.Widgets

/** A setting that isn't as after a fresh install (long run 6B): its settings [group], value [now], the standard [def] and the way back. */
class ChangedSetting(val group: String, val title: String, val now: String, val def: String, val reset: () -> Unit)

/** Collects the settings whose value differs from the standard. */
private class Changes {
    val list = mutableListOf<ChangedSetting>()

    fun <T> add(group: String, title: String, now: T, def: T, show: (T) -> String, reset: () -> Unit) {
        if (now != def) list += ChangedSetting(group, title, show(now), show(def), reset)
    }

    fun switch(group: String, title: String, now: Boolean, def: Boolean, reset: () -> Unit) = add(group, title, now, def, { if (it) "An" else "Aus" }, reset)

    fun pick(group: String, title: String, now: Int, def: Int, names: List<String>, reset: () -> Unit) =
        add(group, title, now, def, { names.getOrElse(it) { _ -> "Eigener Wert" } }, reset)
}

private fun percent(f: Float) = "${Math.round(f * 100)} %"

/** Every setting the person changed, in the order of the settings groups. Own lists, colours per tile and orders are not in it. */
fun changedSettings(ctx: Context): List<ChangedSetting> = Changes().apply {
    val s = Store.settings; val s0 = Settings()
    val p = Store.prefs; val p0 = Prefs()
    val l = Store.look; val l0 = Look()
    fun st(change: Settings.() -> Settings): () -> Unit = { Store.settings = Store.settings.change(); Store.save() }
    fun pr(change: Prefs.() -> Prefs): () -> Unit = { setPrefs(Store.prefs.change()) }
    fun lk(change: Look.() -> Look): () -> Unit = { setLook(Store.look.change()) }
    fun wd(change: Look.() -> Look): () -> Unit = { setLook(Store.look.change()); Widgets.requestUpdate(ctx); Widgets.publishPreviews(ctx) }

    val lang = com.multiapp.data.Tr.pick
    add("lang", "Sprache der App", lang, com.multiapp.data.Tr.Pick.AUTO,
        { listOf("Wie das Handy", "Deutsch", "English")[it.ordinal] }) { setLanguage(ctx, com.multiapp.data.Tr.Pick.AUTO) }

    // Aussehen
    pick("look", "Hell oder dunkel", s.themeMode, s0.themeMode, listOf("System", "Hell", "Dunkel"), st { copy(themeMode = s0.themeMode) })
    switch("look", "Tiefschwarz", s.black, s0.black, st { copy(black = s0.black) })
    add("look", "Akzentfarbe", s.accent, s0.accent, { com.multiapp.ui.Accents.getOrNull(it)?.first ?: "Eigene Farbe" }, st { copy(accent = s0.accent) })
    switch("look", "Farben vom Hintergrundbild", l.dynamic, l0.dynamic, lk { copy(dynamic = l0.dynamic) })
    pick("look", "Farbstil", l.colorStyle, l0.colorStyle, listOf("Lebhaft", "Pastell", "Neutral", "Mono"), lk { copy(colorStyle = l0.colorStyle) })
    switch("look", "Durchsichtig", l.seeThrough, l0.seeThrough, lk { copy(seeThrough = l0.seeThrough) })
    if (l.seeThrough) {
        add("look", "Wie viel durchscheint", l.seeAmount, l0.seeAmount, ::percent, lk { copy(seeAmount = l0.seeAmount) })
        switch("look", "Milchglas", l.frost, l0.frost, lk { copy(frost = l0.frost) })
    }
    switch("look", "Farbverlauf auf der Startseite", l.gradient, l0.gradient, lk { copy(gradient = l0.gradient) })
    add("look", "Ecken", l.corners, l0.corners, { "$it" }, lk { copy(corners = l0.corners) })
    pick("look", "Schrift", l.font, l0.font, listOf("System", "Rund", "Serif", "Mono"), lk { copy(font = l0.font) })
    add("look", "Textgröße", l.textScale, l0.textScale, ::percent, lk { copy(textScale = l0.textScale) })
    add("look", "Kachel-Stil", p.tileStyle, p0.tileStyle, { it.shownName }, pr { copy(tileStyle = p0.tileStyle) })
    add("look", "Eigene Symbole in der App-Liste", p.areaIcons.size, 0, { "$it" }) { com.multiapp.data.AreaIcons.clear(ctx) }
    pick("look", "Größe aller Raster", p.gridSize, p0.gridSize, listOf("Groß", "Normal", "Klein"), pr { copy(gridSize = p0.gridSize) })
    // numbers per row chosen in the areas without a settings page of their own for them
    val rows = p.gridCols.filterKeys { it != GridArea.ALBUMS.key && it != GridArea.PHOTOS.key }
    add("look", "Eigene Zahlen pro Reihe", rows.size, 0, { "$it" }, pr { copy(gridCols = gridCols - rows.keys) })
    val v = p.views; val v0 = p0.views
    fun vw(change: com.multiapp.data.Views.() -> com.multiapp.data.Views): () -> Unit = pr { copy(views = views.change()) }
    pick("look", "Zeilenhöhe in Listen", v.rowSize, v0.rowSize, listOf("Kompakt", "Normal", "Groß"), vw { copy(rowSize = v0.rowSize) })
    add("look", "Eigene Zeilenhöhen", v.rows.size, 0, { "$it" }, vw { copy(rows = emptyMap()) })
    add("look", "Reihen zum Wischen", v.shelves.count { it.value != com.multiapp.data.RowSize.NORMAL }, 0, { "$it" }, vw { copy(shelves = emptyMap()) })
    add("look", "Das Neueste groß oben", v.shelfBig.size, 0, { "$it" }, vw { copy(shelfBig = emptySet()) })
    pick("look", "Listen-Stil", l.listStyle, l0.listStyle, listOf("Flach", "Karten"), lk { copy(listStyle = l0.listStyle) })
    pick("look", "Farbe der Benachrichtigungen", l.notifColor, l0.notifColor, listOf("Bereichsfarbe", "Akzentfarbe"), lk { copy(notifColor = l0.notifColor) })
    pick("look", "Farben in Einstellungen", p.setColors, p0.setColors, listOf("Wie die Bereiche", "Einheitlich"), pr { copy(setColors = p0.setColors) })

    // Startseite
    switch("start", "Heute-Karte", s.showCard, s0.showCard, st { copy(showCard = s0.showCard) })
    pick("start", "Heute-Karte: Ansicht", l.cardStyle, l0.cardStyle, listOf("Ausführlich", "Kompakt"), lk { copy(cardStyle = l0.cardStyle) })
    switch("start", "Begrüßung mit Namen", l.greet, l0.greet, lk { copy(greet = l0.greet) })
    switch("start", "Kachel-Ordner", s.foldersOn, s0.foldersOn, st { copy(foldersOn = s0.foldersOn) })
    switch("start", "Kacheln nach Nutzung sortieren", s.tilesByUse, s0.tilesByUse, st { copy(tilesByUse = s0.tilesByUse) })
    pick("start", "Bereiche in „Wechseln zu“", p.switchMode, p0.switchMode, listOf("Wie Startseite", "Alle", "Eigene"), pr { copy(switchMode = p0.switchMode, switchOrder = p0.switchOrder, switchOff = p0.switchOff) })
    switch("start", "Gleiche Reihenfolge wie die Startseite", p.switchSame, p0.switchSame, pr { copy(switchSame = p0.switchSame) })
    switch("start", "Ausgewählte zuerst", p.switchOffLast, p0.switchOffLast, pr { copy(switchOffLast = p0.switchOffLast) })
    switch("start", "Einstellungen immer zeigen", p.switchSettings, p0.switchSettings, pr { copy(switchSettings = p0.switchSettings) })
    HomeExtras.init(ctx)
    switch("start", "Tipps auf der Startseite", HomeExtras.tipsOn, true) { HomeExtras.setTips(ctx, true) }

    // Kalender
    pick("cal", "Termine im Monat als", l.calMarks, l0.calMarks, listOf("Punkte", "Balken", "Titel"), lk { copy(calMarks = l0.calMarks) })
    switch("cal", "Wochenenden hervorheben", l.weekendTint, l0.weekendTint, lk { copy(weekendTint = l0.weekendTint) })
    switch("cal", "Vergangene Tage abdunkeln", l.dimPast, l0.dimPast, lk { copy(dimPast = l0.dimPast) })
    switch("cal", "Kalenderwochen anzeigen", p.showKw, p0.showKw, pr { copy(showKw = p0.showKw) })
    add("cal", "Stundenhöhe", p.hourH, p0.hourH, { when (it) { 40 -> "Klein"; 56 -> "Normal"; 72 -> "Groß"; else -> "Eigene" } }, pr { copy(hourH = p0.hourH) })
    add("cal", "Ganztägiges oben", p.allDayAll, p0.allDayAll, { if (it) "Alle zeigen" else "Drei zeigen" }, pr { copy(allDayAll = p0.allDayAll) })
    pick("cal", "Jahresansicht", p.yearLayout, p0.yearLayout, listOf("Alle 12 Monate", "Größere Monate"), pr { copy(yearLayout = p0.yearLayout) })
    add("cal", "Woche beginnt am", p.weekStart, p0.weekStart, { java.time.DayOfWeek.of(it.coerceIn(1, 7)).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMAN) },
        pr { copy(weekStart = p0.weekStart) })
    switch("cal", "Schulferien", p.schoolHol, p0.schoolHol, pr { copy(schoolHol = p0.schoolHol) })
    switch("cal", "Eigene Zeiträume", p.ownPeriodsOn, p0.ownPeriodsOn, pr { copy(ownPeriodsOn = p0.ownPeriodsOn) })
    add("cal", "Erinnerung bei ganztägigen Terminen", p.allDayRem, p0.allDayRem, { if (it < 0) "Keine" else reminderLabel(it, true) }, pr { copy(allDayRem = p0.allDayRem) })
    add("cal", "Erinnerung für Termine", p.evReminders, p0.evReminders, { r -> r.joinToString(", ") { reminderLabel(it, false) }.ifEmpty { "Keine" } }, pr { copy(evReminders = p0.evReminders) })
    add("cal", "Dauer neuer Termine", p.evDuration, p0.evDuration, { "$it Min." }, pr { copy(evDuration = p0.evDuration) })
    switch("cal", "Tagesnotiz", p.dayNote, p0.dayNote, pr { copy(dayNote = p0.dayNote) })
    switch("cal", "Fotos zu Terminen", p.evPhotos, p0.evPhotos, pr { copy(evPhotos = p0.evPhotos) })
    switch("cal", "Gewohnheiten im Urlaub pausieren", p.habitsPauseAway, p0.habitsPauseAway) {
        setPrefs(Store.prefs.copy(habitsPauseAway = p0.habitsPauseAway))
        com.multiapp.data.Away.refresh(ctx, force = true); com.multiapp.data.Habits.scheduleAll(ctx)
    }

    // Uhr
    Clock.load(ctx)
    fun clock(change: () -> Unit): () -> Unit = { change(); Clock.save(ctx) }
    pick("clock", "Orte der Weltuhr", if (v.worldTwo) 1 else 0, 0, listOf("1 pro Reihe", "2 pro Reihe, hell und dunkel"), vw { copy(worldTwo = false) })
    pick("clock", "Wecker-Ansicht", p.alarmView, p0.alarmView, listOf("Karten", "Wochentage", "Kompakt", "2 pro Reihe"), pr { copy(alarmView = p0.alarmView) })
    switch("clock", "Zwei-Wochen-Streifen", p.alarmStrip, p0.alarmStrip, pr { copy(alarmStrip = p0.alarmStrip) })
    add("clock", "Wecker: Schlummern", Clock.snoozeMin, 10, { "$it Min." }, clock { Clock.snoozeMin = 10 })
    add("clock", "Wecker verstummt nach", Clock.silenceMin, 10, { if (it == 0) "Nie" else "$it Min." }, clock { Clock.silenceMin = 10 })
    pick("clock", "Lautstärketasten beim Klingeln", Clock.volumeKeys, 1, listOf("Nichts", "Schlummern", "Ausschalten"), clock { Clock.volumeKeys = 1 })
    switch("clock", "Mein Tag vor dem Entsperren", Clock.morningLocked, false, clock { Clock.morningLocked = false })
    switch("clock", "Hinweis vor dem Wecker", Clock.preNotify, true, clock { Clock.preNotify = true; com.multiapp.data.ClockAlarms.rescheduleAll(ctx) })
    switch("clock", "Timer vibrieren", Clock.timerVibrate, true, clock { Clock.timerVibrate = true })
    switch("clock", "Timer-Vorlagen", Clock.presetsOn, false, clock { Clock.presetsOn = false })
    switch("clock", "Analoge Uhr", Clock.analog, false, clock { Clock.analog = false })
    switch("clock", "Sekunden zeigen", Clock.seconds, false, clock { Clock.seconds = false })
    switch("clock", "Heimatzeit auf Reisen", Clock.homeAuto, true, clock { Clock.homeAuto = true })

    // Aufgaben und Notizen
    pick("tasks", "Gewohnheiten pro Reihe", if (v.habitsTwo) 1 else 0, 0, listOf("1", "2"), vw { copy(habitsTwo = false) })
    pick("tasks", "Datum im Titel erkennen", p.dateParse, p0.dateParse, listOf("Aus", "Automatisch", "Nur vorschlagen"), pr { copy(dateParse = p0.dateParse) })
    switch("tasks", "Morgens „Plane deinen Tag“", p.planNotif, p0.planNotif) {
        setPrefs(Store.prefs.copy(planNotif = p0.planNotif)); com.multiapp.data.Reminders.schedulePlan(ctx)
    }
    add("tasks", "Gewohnheiten in Aufgaben", p.habitTabs, p0.habitTabs, { if (it) "Reiter oben" else "Chip" }, pr { copy(habitTabs = p0.habitTabs) })
    switch("tasks", "Erledigte Aufgaben nach 90 Tagen löschen", p.purgeDone, p0.purgeDone, pr { copy(purgeDone = p0.purgeDone) })
    val swipes = SWIPE_ACTIONS.toMap()
    add("tasks", "Nach rechts wischen", p.taskSwipeRight, p0.taskSwipeRight, { swipes[it] ?: it }, pr { copy(taskSwipeRight = p0.taskSwipeRight) })
    add("tasks", "Nach links wischen", p.taskSwipeLeft, p0.taskSwipeLeft, { swipes[it] ?: it }, pr { copy(taskSwipeLeft = p0.taskSwipeLeft) })
    pick("tasks", "Gewohnheit antippen öffnet", l.habitTap, l0.habitTap, listOf("Nichts Neues", "Ausführliche Seite", "Einfache Seite"), lk { copy(habitTap = l0.habitTap) })
    TaskMore.ensure(ctx)
    switch("tasks", "Schlagwörter als Chips", TaskMore.tagChips, true) { TaskMore.changeTagChips(true) }
    add("tasks", "Schlummern in Erinnerungen", TaskMore.snooze, TaskMore.DEFAULT_SNOOZE, { k -> k.joinToString(", ") { TaskMore.label(it) } }) { TaskMore.changeSnooze(TaskMore.DEFAULT_SNOOZE) }
    switch("tasks", "Papierkorb für Notizen", p.noteTrash, p0.noteTrash, pr { copy(noteTrash = p0.noteTrash) })
    switch("tasks", "Frühere Versionen", p.noteVersions, p0.noteVersions, pr { copy(noteVersions = p0.noteVersions) })
    switch("tasks", "Text in Fotos lesen", NoteExtras.photoText, true) { NoteExtras.setPhotoText(ctx, true) }
    pick("tasks", "Notizen: Ansicht", l.notesView, l0.notesView, listOf("Kacheln", "Liste", "Groß"), lk { copy(notesView = l0.notesView) })
    pick("tasks", "Notizen: Vorschau", l.notePreview, l0.notePreview, listOf("1 Zeile", "3 Zeilen", "Alles"), lk { copy(notePreview = l0.notePreview) })
    switch("tasks", "Farben der Notizen", l.noteColors, l0.noteColors, lk { copy(noteColors = l0.noteColors) })
    pick("tasks", "Notizfarben im Dunkeln", l.noteDark, l0.noteDark, com.multiapp.ui.NoteDarkNames, lk { copy(noteDark = l0.noteDark) })
    pick("tasks", "Notizen sortieren", l.noteSort, l0.noteSort, listOf("Geändert", "Erstellt", "A–Z"), lk { copy(noteSort = l0.noteSort) })

    // Dateien
    pick("files", "Vor dem Löschen fragen", p.askDelete, p0.askDelete, listOf("Nie", "Ab 10 Dateien", "Immer"), pr { copy(askDelete = p0.askDelete) })
    pick("files", "Dateien sortieren", s.fileSort, s0.fileSort, listOf("Name", "Datum", "Größe", "Typ"), st { copy(fileSort = s0.fileSort, fileDesc = s0.fileDesc) })
    add("files", "Dateien: Ansicht", s.fileGrid, s0.fileGrid, { if (it) "Raster" else "Liste" }, st { copy(fileGrid = s0.fileGrid) })
    switch("files", "Versteckte Dateien", s.showHidden, s0.showHidden, st { copy(showHidden = s0.showHidden) })
    switch("files", "Eigene Betrachter verwenden", p.ownViewers, p0.ownViewers, pr { copy(ownViewers = p0.ownViewers) })
    switch("files", "Passwort- und Schlüsseldateien normal zeigen", p.showSensitive, p0.showSensitive, pr { copy(showSensitive = p0.showSensitive) })
    switch("files", "Downloads: alle Dateien nach Tagen", p.downloadsDays, p0.downloadsDays, pr { copy(downloadsDays = p0.downloadsDays) })
    switch("files", "Alte Installer im Download-Ordner", p.downloadsCard, p0.downloadsCard, pr { copy(downloadsCard = p0.downloadsCard) })
    switch("files", "Groß als Blöcke nach Art", p.largeBlocks, p0.largeBlocks, pr { copy(largeBlocks = p0.largeBlocks) })
    switch("files", "Cloud-Ordner in Dateien", p.cloudOn, p0.cloudOn, pr { copy(cloudOn = p0.cloudOn) })
    switch("files", "Papierkorb als Raster", p.trashGrid, p0.trashGrid, pr { copy(trashGrid = p0.trashGrid) })
    switch("files", "Nur der obere Teil", v.shotTop, v0.shotTop, vw { copy(shotTop = false) })
    switch("files", "App und Zeit darunter", v.shotNames, v0.shotNames, vw { copy(shotNames = false) })
    pick("files", "Apps zeigen als", v.apps, v0.apps, listOf("Liste", "Symbole", "Kacheln"), vw { copy(apps = v0.apps) })
    pick("files", "Künstler zeigen als", if (v.artistPics) 1 else 0, 0, listOf("Liste", "Bilder"), vw { copy(artistPics = false) })
    pick("files", "Playlists zeigen als", if (v.listCovers) 1 else 0, 0, listOf("Liste", "Cover"), vw { copy(listCovers = false) })
    switch("files", "Screenshots nach App filtern", p.shotApps, p0.shotApps, pr { copy(shotApps = p0.shotApps) })
    switch("files", "App-Symbol auf jeder Vorschau", p.shotIcon, p0.shotIcon, pr { copy(shotIcon = p0.shotIcon) })
    switch("files", "Geöffnete App merken", p.shotSeen, p0.shotSeen, pr { copy(shotSeen = p0.shotSeen) })
    switch("files", "Text in Screenshots lesen", p.shotRead, p0.shotRead, pr { copy(shotRead = p0.shotRead) })
    switch("files", "Alte Screenshots aufräumen", p.shotClean, p0.shotClean, pr { copy(shotClean = p0.shotClean) })
    pick("files", "Scannen und Netzwerk", p.filesTools, p0.filesTools, listOf("Karten", "Kacheln", "Oben in der Leiste"), pr { copy(filesTools = p0.filesTools) })
    add("files", "Dateien: Kacheln pro Reihe", p.filesPerRow, p0.filesPerRow, { "$it" }, pr { copy(filesPerRow = p0.filesPerRow) })
    switch("files", "Anzahl unter den Kacheln", p.filesCounts, p0.filesCounts, pr { copy(filesCounts = p0.filesCounts) })
    switch("files", "Kompakt: alle Speicher in einer Karte", p.filesCompact, p0.filesCompact, pr { copy(filesCompact = p0.filesCompact) })

    // Galerie
    pick("gallery", "Galerie öffnet mit", p.galStart, p0.galStart, listOf("Fotos", "Alben", "Zuletzt", "Entdecken"), pr { copy(galStart = p0.galStart) })
    fun own(area: GridArea) = add("gallery", area.label, p.gridCols[area.key] ?: 0, 0, { if (it == 0) "Automatisch" else "$it" }, pr { copy(gridCols = gridCols - area.key) })
    own(GridArea.ALBUMS); own(GridArea.PHOTOS)
    pick("gallery", "Aussehen der Alben", p.albumLook + 1, 0, listOf("Wie der Kachel-Stil", "Name darunter", "Name im Bild", "Liste", "Eins groß pro Reihe", "Nur Bilder"), pr { copy(albumLook = -1) })
    pick("gallery", "Alben sortieren", p.galSort, p0.galSort, listOf("Zuletzt", "A–Z", "Z–A", "Größe", "Anzahl"), pr { copy(galSort = p0.galSort) })
    switch("gallery", "Name der Alben zeigen", p.albumName, p0.albumName, pr { copy(albumName = true) })
    switch("gallery", "Anzahl in den Alben zeigen", p.albumCount, p0.albumCount, pr { copy(albumCount = true) })
    switch("gallery", "Knöpfe über den Alben", p.albumShortcuts, p0.albumShortcuts, pr { copy(albumShortcuts = true) })
    switch("gallery", "Erstes Album groß", p.albumHero, p0.albumHero, pr { copy(albumHero = false) })
    pick("gallery", "Fotos aufteilen nach", p.views.photoSplit.ordinal, p0.views.photoSplit.ordinal, com.multiapp.data.PhotoSplit.entries.map { it.label }, pr { copy(views = views.copy(photoSplit = p0.views.photoSplit)) })
    switch("gallery", "Monat beim Scrollen zeigen", p.views.dateScroll, p0.views.dateScroll, pr { copy(views = views.copy(dateScroll = p0.views.dateScroll)) })
    switch("gallery", "Monat auf dem ersten Foto", p.views.datePhoto, p0.views.datePhoto, pr { copy(views = views.copy(datePhoto = p0.views.datePhoto)) })
    switch("gallery", "Griff rechts zum schnellen Scrollen", p.views.dateHandle, p0.views.dateHandle, pr { copy(views = views.copy(dateHandle = p0.views.dateHandle)) })
    switch("gallery", "Tage beim Auswählen zeigen", p.views.splitChoosing, p0.views.splitChoosing, pr { copy(views = views.copy(splitChoosing = p0.views.splitChoosing)) })
    switch("gallery", "Ganze Fotos", p.galWhole, p0.galWhole, pr { copy(galWhole = false) })
    pick("gallery", "Betrachter unten", p.viewerStyle, p0.viewerStyle, listOf("Fotostreifen", "Positionslinie"), pr { copy(viewerStyle = p0.viewerStyle) })
    val m = PhotoMore.load(ctx); val m0 = PhotoMore.Settings()
    fun ph(change: PhotoMore.Settings.() -> PhotoMore.Settings): () -> Unit = { PhotoMore.set(ctx, PhotoMore.settings.change()) }
    switch("gallery", "„Vor 1 Jahr“ in Galerie › Fotos", m.memGallery, m0.memGallery, ph { copy(memGallery = m0.memGallery) })
    switch("gallery", "„Vor 1 Jahr“ auf der Heute-Karte", m.memHeute, m0.memHeute, ph { copy(memHeute = m0.memHeute) })
    switch("gallery", "Ähnliche Fotos", m.similar, m0.similar, ph { copy(similar = m0.similar) })
    switch("gallery", "Unscharfe Fotos", m.blurry, m0.blurry, ph { copy(blurry = m0.blurry) })
    switch("gallery", "Orte", m.places, m0.places, ph { copy(places = m0.places) })
    switch("gallery", "Text in Fotos", m.text, m0.text, ph { copy(text = m0.text) })
    switch("gallery", "Personen, Tiere und Dinge", m.things, m0.things, ph { copy(things = m0.things) })
    // „Gleiche Person“ is left out: switching it off forgets the faces and names, which a reset here must not do in passing

    // Bibliothek
    pick("library", "Kapitelbilder", p.chapterPic, p0.chapterPic, listOf("Bestes Bild", "Erste echte Seite"), pr { copy(chapterPic = p0.chapterPic) })
    switch("library", "Bild aus dem Buch als Titelbild", p.bookPics, p0.bookPics, pr { copy(bookPics = p0.bookPics) })

    // Rechner
    pick("calc", "Tasten", l.keyStyle, l0.keyStyle, listOf("Rund", "Eckig", "Flach"), lk { copy(keyStyle = l0.keyStyle) })
    switch("calc", "Vibration beim Tippen", l.keyVibrate, l0.keyVibrate, lk { copy(keyVibrate = l0.keyVibrate) })
    switch("calc", "Tastenton", l.keySound, l0.keySound, lk { copy(keySound = l0.keySound) })
    add("calc", "Dezimalzeichen", l.decimalPoint, l0.decimalPoint, { if (it) ". (Punkt)" else ", (Komma)" }, lk { copy(decimalPoint = l0.decimalPoint) })
    add("calc", "Nachkommastellen", l.decimals, l0.decimals, { if (it == 0) "Auto" else "$it" }, lk { copy(decimals = l0.decimals) })
    switch("calc", "Brüche", p.calcFrac, p0.calcFrac, pr { copy(calcFrac = p0.calcFrac) })
    switch("calc", "Tab „Programmierer“", p.calcProg, p0.calcProg, pr { copy(calcProg = p0.calcProg) })

    // Werkzeuge
    pick("tools", "Werkzeug-Listen", p.toolList, p0.toolList, listOf("Liste", "2 pro Reihe", "Kompakt", "3 pro Reihe"), pr { copy(toolList = p0.toolList) })
    switch("tools", "Kurzbeschreibung in den Kacheln", p.toolSubs, p0.toolSubs, pr { copy(toolSubs = p0.toolSubs) })

    // Bedienung
    pick("feel", "Animationen", l.anim, l0.anim, listOf("Aus", "Schnell", "Normal", "Verspielt"), lk { copy(anim = l0.anim) })
    switch("feel", "Vibration bei Aktionen", l.haptics, l0.haptics, lk { copy(haptics = l0.haptics) })
    switch("feel", "Wischen zwischen Bereichen", l.swipeModules, l0.swipeModules, lk { copy(swipeModules = l0.swipeModules) })
    switch("feel", "Konfetti", l.confetti, l0.confetti, lk { copy(confetti = l0.confetti) })
    switch("feel", "Zurück aus Dateien-Bereichen zur Startseite", p.catBackStart, p0.catBackStart, pr { copy(catBackStart = p0.catBackStart) })
    switch("feel", "Letzten Tab merken", p.lastTabs, p0.lastTabs, pr { copy(lastTabs = p0.lastTabs) })

    // Sprache und Vorlesen
    fun vo(change: Voice.() -> Unit): () -> Unit = { Voice.set(ctx, change) }
    switch("voice", "Aufnahmen von selbst in Text", p.recText, p0.recText, pr { copy(recText = p0.recText) })
    switch("voice", "Mikrofon in Eingabefeldern", Voice.micFields, false, vo { micFields = false })
    switch("voice", "„Sprechen“ im Plus-Menü", Voice.speakAdd, false, vo { speakAdd = false })
    switch("voice", "Schnell-Kachel „Sprechen“", Voice.speakTile, false, vo { speakTile = false })
    switch("voice", "+ gedrückt halten und sprechen", Voice.holdPlus, false, vo { holdPlus = false })
    switch("voice", "Diktieren in Notizen", Voice.dictate, false, vo { dictate = false })
    switch("voice", "Satzzeichen automatisch", Voice.autoPunct, false, vo { autoPunct = false })
    switch("voice", "Sprachnotiz aufnehmen", Voice.voiceMemo, false, vo { voiceMemo = false })
    switch("voice", "Mikrofon im Rechner", Voice.calcMic, false, vo { calcMic = false })
    switch("voice", "Vorlesen", Voice.readAloud, false, vo { readAloud = false })
    switch("voice", "🔊 auf der Heute-Karte", Voice.dayButton, false, vo { dayButton = false })
    switch("voice", "🔊 in „Plane deinen Tag“", Voice.dayNotif, false, vo { dayNotif = false })
    switch("voice", "Morgens beim ersten Öffnen vorlesen", Voice.dayAuto, false, vo { dayAuto = false })
    switch("voice", "🔊 neben dem Ergebnis im Rechner", Voice.calcSpeak, false, vo { calcSpeak = false })
    switch("voice", "Erinnerungen ansagen", Voice.announce, false, vo { announce = false })
    switch("voice", "„Vorlesen“ im Textmenü", Voice.selectRead, false) { Voice.set(ctx) { selectRead = false }; com.multiapp.data.Speaker.syncSelectRead(ctx) }
    switch("voice", "Nur auf dem Gerät", Voice.onDeviceOnly, true, vo { onDeviceOnly = true })

    // Widgets
    pick("widgets", "App-Widgets", l.wTile, l0.wTile, listOf("Kachel mit Namen", "Name in der Kachel", "Rund"), wd { copy(wTile = l0.wTile) })
    pick("widgets", "App-Widgets: Hell oder dunkel", l.wTileTheme, l0.wTileTheme, listOf("Wie die App", "Immer hell", "Immer dunkel"), wd { copy(wTileTheme = l0.wTileTheme) })
    pick("widgets", "Widgets: Stil", l.wStyle, l0.wStyle, listOf("Fläche", "Glas", "Ohne", "Kontur", "Hintergrund"), wd { copy(wStyle = l0.wStyle) })
    add("widgets", "Widgets: Deckkraft", l.wAlpha, l0.wAlpha, ::percent, wd { copy(wAlpha = l0.wAlpha) })
    pick("widgets", "Widgets: Farben", l.wColors, l0.wColors, listOf("Wie die App", "Klassisch blau"), wd { copy(wColors = l0.wColors) })
    pick("widgets", "Widgets: Hell oder dunkel", l.wTheme, l0.wTheme, listOf("Wie die App", "Hell", "Dunkel"), wd { copy(wTheme = l0.wTheme) })
    add("widgets", "Widgets: Textgröße", l.wText, l0.wText, ::percent, wd { copy(wText = l0.wText) })
    add("widgets", "Widgets: Ecken", l.wCorner, l0.wCorner, { when (it) { 0 -> "Eckig"; 2 -> "Leicht"; 4 -> "Rund"; else -> "Wie die App" } }, wd { copy(wCorner = l0.wCorner) })

    // Datenschutz, Sicherung, Online, Updates (the lock itself is changed on its page only: it asks for the fingerprint first)
    switch("lock", "Tresor und gesperrte Notizen schützen", p.secureShots, p0.secureShots, pr { copy(secureShots = p0.secureShots) })
    switch("backup", "Mit Passwort schützen", s.backupPw, s0.backupPw, st { copy(backupPw = s0.backupPw) })
    switch("backup", "Aufnahmen mitsichern", p.backupRec, p0.backupRec, pr { copy(backupRec = p0.backupRec) })
    switch("backup", "Anhänge mitsichern", p.backupAtt, p0.backupAtt, pr { copy(backupAtt = p0.backupAtt) })
    switch("backup", "Handy-Kalender mitsichern", p.backupCal, p0.backupCal, pr { copy(backupCal = p0.backupCal) })
    add("backup", "An die Sicherung erinnern", HomeExtras.nudgeDays, 14, { if (it <= 0) "Nie" else "nach $it Tagen" }) { HomeExtras.setNudgeDays(ctx, 14) }
    switch("backup", "Melden, wenn eine Sicherung fehlschlägt", HomeExtras.failNotify, true) { HomeExtras.setFailNotify(ctx, true) }
    switch("online", "Automatische Updates", Updater.auto, false) { Updater.setAuto(ctx, false) }
    switch("online", "Wechselkurse von selbst laden", s.ratesAuto, s0.ratesAuto, st { copy(ratesAuto = s0.ratesAuto) })
    switch("online", "Feiertage online", p.holOnline, p0.holOnline, pr { copy(holOnline = p0.holOnline) })
    switch("online", "Titelbilder online", p.coverWeb, p0.coverWeb, pr { copy(coverWeb = p0.coverWeb) })
    switch("online", "Liedtexte online", p.lyricsWeb, p0.lyricsWeb, pr { copy(lyricsWeb = p0.lyricsWeb) })
    switch("online", "Wetter", p.weather, p0.weather, pr { copy(weather = p0.weather) })
    add("about", UPDATE_WHICH, Updater.calm, false, { if (it) "Ruhig" else "Sofort" }) { Updater.setCalm(ctx, false) }
    switch("about", "Vor jedem Update sichern", Updater.backup, true) { Updater.setBackup(ctx, true) }
}.list
