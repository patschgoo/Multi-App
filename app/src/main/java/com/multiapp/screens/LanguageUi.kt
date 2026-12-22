package com.multiapp.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.multiapp.data.Store
import com.multiapp.data.Tr
import com.multiapp.data.Updater
import com.multiapp.ui.FitSegments
import com.multiapp.ui.toast

/** The names of the choices: each language in its own words, so it is found from the other one. */
private val LANGUAGES get() = listOf("Wie das Handy", "Deutsch", "English")

/** „Sprache der App“: German, English or like the phone (long-run 7B). */
@Composable
fun LanguageSection(hints: Boolean = true) {
    val ctx = LocalContext.current
    var pick by remember { mutableStateOf(Tr.pick) }
    Column(Modifier.fillMaxWidth()) {
        FitSegments(LANGUAGES, pick.ordinal) { i -> Tr.Pick.entries[i].let { if (it != pick) { pick = it; setLanguage(ctx, it) } } }
        if (hints) {
            Hint("Wie das Handy", "Deutsch auf einem deutschen Handy, sonst Englisch. Beim Wechseln startet die App kurz neu.")
            Hint("Sprechen und Vorlesen", "Folgen der Sprache der App, auf dem Handy und ohne Internet.")
            Hint("Tippen", "Datum und Uhrzeit werden in dieser Sprache erkannt: „Zahnarzt morgen 9 Uhr“.")
            Hint("Widgets", "Ihr Inhalt folgt der App. Die Namen in der Widget-Liste folgen der Sprache des Handys.")
        }
    }
}

@Composable
private fun Hint(title: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** How the language is set now, for the overview. */
fun languageSummary(): String = when (Tr.pick) {
    Tr.Pick.AUTO -> "Wie das Handy · " + if (Tr.en) "English" else "Deutsch"
    Tr.Pick.DE -> "Deutsch"
    Tr.Pick.EN -> "English"
}

/** Keeps the choice; if the app's texts change with it, the app starts anew (not while something runs, then at its next start). */
fun setLanguage(ctx: Context, p: Tr.Pick) {
    Tr.set(ctx, p)
    if (!Tr.stale(ctx)) return
    val why = Updater.working(ctx)
    if (why != null) toast(ctx, "$why. Die Sprache wechselt beim nächsten Start der App.") else restartApp(ctx)
}

/** Saves everything and starts the app from the beginning. */
fun restartApp(ctx: Context) {
    val app = ctx.applicationContext
    val start = app.packageManager.getLaunchIntentForPackage(app.packageName)?.component ?: return
    Store.flushSync()
    app.startActivity(Intent.makeRestartActivityTask(start))
    Runtime.getRuntime().exit(0)
}
