package com.multiapp.data

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * Settings search (look 4B): every title of a PrefSwitch, PrefChoice or Label on the settings pages must be
 * one of the words in [SettingsTerms], so the search in Einstellungen finds it. Reads the screens' source files.
 */
class SettingsTermsTest {

    /**
     * Screen files whose PrefSwitch / PrefChoice / Label are not on a settings page (tool screens, dialogs of their own).
     * Every other file in screens/ is checked, so a new settings file is checked too.
     */
    private val notSettingsFiles = setOf(
        "ScanReview.kt", // switches of the scan editor
        "VideoStudio.kt", // GIF editor
        "WidgetSetup.kt", // the widget's own setup screen, with its own Label
        "SafeSecretsUi.kt", // Autofill dialog in the Tresor
    )

    /** Single titles in checked files that are not settings (e.g. a switch inside a dialog of one entry). */
    private val notSettings = setOf(
        "Zählt als Urlaub", // per period, in the period dialog of Kalender › Eigene Zeiträume (also in the terms anyway)
        "Eigene Zahl für dieses Album", // per album, in Galerie › Album › „Ansicht …“
        "Eigene Aufteilung für dieses Album", // the same place
        "Ganze Monate", // only the view right now, not saved
    )

    private fun screensDir(): File {
        val rel = "src/main/java/com/multiapp/screens"
        // unit tests run in the module folder (app/); also allow the project folder
        return listOf(File(rel), File("app/$rel"), File("../app/$rel")).firstOrNull { it.isDirectory }
            ?: throw AssertionError("screens folder not found from ${File(".").absolutePath}")
    }

    private val call = Regex("""\b(PrefSwitch|PrefChoice|Label)\(\s*(?:title\s*=\s*)?"((?:[^"\\]|\\.)*)"""")

    private fun titles(): List<Pair<String, String>> {
        val dir = screensDir()
        val all = dir.listFiles { f -> f.isFile && f.name.endsWith(".kt") }.orEmpty().sortedBy { it.name }
        assertTrue("no screen files in $dir", all.size > 20)
        // a known settings file must be among them (guards against reading the wrong folder)
        assertTrue("SettingsHub.kt not found in $dir", all.any { it.name == "SettingsHub.kt" })
        return all.filter { it.name !in notSettingsFiles }.flatMap { f ->
            val name = f.name
            call.findAll(f.readText(Charsets.UTF_8)).map { it.groupValues[2] }
                // titles built at run time ("„${e.label}“") can't be checked here
                .filter { '$' !in it }
                .map { name to it.replace("\\\"", "\"") }.toList()
        }
    }

    @Test
    fun everySettingTitleIsSearchable() {
        val all = SettingsTerms.byGroup.values.flatten().map { it.trim().lowercase() }.toSet()
        val found = titles()
        assertTrue("found too few titles; did the pattern break?", found.size > 50)
        val missing = found.filter { (_, t) -> t !in notSettings && t.trim().lowercase() !in all }.distinct()
        if (missing.isNotEmpty()) fail("Not in SettingsTerms (add each to its group):\n" + missing.joinToString("\n") { "  ${it.first}: ${it.second}" })
    }

    @Test
    fun groupsHaveWords() {
        val keys = listOf("look", "start", "cal", "clock", "tasks", "files", "gallery", "library", "calc", "tools", "feel", "voice", "widgets", "lock", "backup", "online", "about")
        keys.forEach { assertTrue("no words for $it", SettingsTerms.of(it).isNotEmpty()) }
    }
}
