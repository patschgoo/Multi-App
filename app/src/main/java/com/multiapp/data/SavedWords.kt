package com.multiapp.data

/**
 * Words the app itself writes into its files: they are always saved in German, whatever the language of the app is
 * ([Tr.load], [Tr.store]), so a backup, the sync and a changed language keep working. The English must be the one of
 * tools/lang/en.json (tools/lang/check.py compares them).
 */
internal object SavedWords {
    val pairs = listOf(
        // the list every task starts in, the diary's notes folder
        "Aufgaben" to "Tasks", "Tagebuch" to "Diary",
        // filters of music, documents and library
        "Alle" to "All", "Intern" to "Internal", "Musik" to "Music", "Hörbücher" to "Audiobooks", "Töne" to "Sounds",
        // shift alarms
        "Früh" to "Early", "Spät" to "Late", "frei" to "off",
        // categories of Ausgaben
        "Lebensmittel" to "Groceries", "Haushalt" to "Household", "Essen gehen" to "Eating out", "Auto und Bahn" to "Car and train",
        "Gesundheit" to "Health", "Kleidung" to "Clothes", "Freizeit" to "Leisure", "Wohnen" to "Home", "Technik" to "Electronics", "Sonstiges" to "Other",
        // tile styles
        "Ruhig" to "Calm", "Bunt" to "Colorful", "Kompakt" to "Compact", "Klassisch" to "Classic", "Dunkel" to "Dark", "Luftig" to "Airy",
        "Akzent" to "Accent", "Leicht" to "Light-weight", "Raster" to "Grid",
    )
}
