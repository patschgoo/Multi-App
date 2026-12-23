package com.multiapp.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.multiapp.data.Store
import com.multiapp.data.Updater

/** One name for the lyrics feature, here and in the player (re-check 10A). */
const val LYRICS_ONLINE = "Liedtexte online suchen (lrclib.net)"

/** Small green "Empfohlen" label next to online features that are worth turning on. */
@Composable
fun RecommendedBadge() {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
        Text("Empfohlen", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) // fits: the text beside it makes room
    }
}

@Composable
private fun OnlineRow(title: String, why: String, on: Boolean, recommended: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, fill = false), fontWeight = FontWeight.Medium)
                if (recommended) { Spacer(Modifier.width(8.dp)); RecommendedBadge() }
            }
            Text(why, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(on, onChange)
    }
}

/**
 * Everything in Multi-App that goes online. All of it is off until switched on here
 * (first-start setup and Einstellungen › Online-Funktionen).
 */
@Composable
fun OnlineContent() {
    val ctx = LocalContext.current
    Text("Multi-App funktioniert komplett offline. Diese Funktionen gehen nur ins Internet, wenn du sie einschaltest:",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    AutoUpdatePref()
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    OnlineRow("Währungskurse laden", "Aktuelle Kurse der Europäischen Zentralbank für den Währungsrechner, höchstens alle 6 Stunden.",
        Store.settings.ratesAuto, true) { Store.settings = Store.settings.copy(ratesAuto = it); Store.save() }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    OnlineRow("Schulferien im Kalender", "Lädt die Ferien für dein Land und deine Region von openholidaysapi.org, einmal pro Jahr.",
        Store.prefs.schoolHol, false) { setPrefs(Store.prefs.copy(schoolHol = it)) }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    OnlineRow("Feiertage für weitere Länder laden", "Feiertage werden offline berechnet. Nur für Länder ohne eingebaute Regeln (in der Länderliste mit „online“ markiert) kommen sie von date.nager.at, einmal pro Jahr.",
        Store.prefs.holOnline, true) { setPrefs(Store.prefs.copy(holOnline = it)) }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    OnlineRow("Titelbilder online suchen", "Für Comics, Manga und Bücher ohne echtes Titelbild in den Dateien: AniList, MangaDex, Open Library, nur im WLAN. Gesendet wird nur der Titel.",
        Store.prefs.coverWeb, false) { setPrefs(Store.prefs.copy(coverWeb = it)); if (!it) com.multiapp.data.OnlineCovers.clear(ctx) }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    OnlineRow(LYRICS_ONLINE, "Für Lieder ohne .lrc-Datei und ohne Text in der Datei. Gesendet werden nur Titel, Interpret, Album und Länge.",
        Store.prefs.lyricsWeb, false) { setPrefs(Store.prefs.copy(lyricsWeb = it)); if (!it) com.multiapp.data.Lyrics.clearOnline(ctx) }
    // the same „Nur im WLAN“ as in the player (re-check 10A)
    if (Store.prefs.lyricsWeb) Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Nur im WLAN", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(Store.prefs.lyricsWifi, { setPrefs(Store.prefs.copy(lyricsWifi = it)) })
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    // long-run 18
    var town by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (town) TownDialog { town = false }
    OnlineRow("Wetter", "Für einen Ort deiner Wahl, auf der Heute-Karte und im Kalender. Lädt höchstens einmal in der Stunde von open-meteo.com; gesendet wird nur der Ort, nie dein Standort.",
        Store.prefs.weather, false) { v -> if (v && com.multiapp.data.Weather.town == null) town = true else { setPrefs(Store.prefs.copy(weather = v)); if (!v) com.multiapp.data.Weather.clear(ctx) } }
    if (Store.prefs.weather) {
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Ort: ${com.multiapp.data.Weather.town?.name.orEmpty()}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.TextButton(onClick = { town = true }) { Text("Ändern") }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Auch im Kalender (Tag und Liste)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(Store.prefs.weatherCal, { setPrefs(Store.prefs.copy(weatherCal = it)) })
        }
        Text("Wetterdaten: Open-Meteo.com (CC BY 4.0)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    // calendar subscriptions go online too (re-check 10A): no switch, they are on as long as one exists
    androidx.compose.runtime.remember { runCatching { com.multiapp.data.CalSubs.load(ctx) } }
    val subs = com.multiapp.data.CalSubs.subs
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("Abonnierte Kalender", fontWeight = FontWeight.Medium)
        Text(if (subs.isEmpty()) "Keine. Aus, bis du unter Einstellungen › Kalender und Feiertage › Abonnierte Kalender einen Link hinzufügst."
            else "${subs.size} ${if (subs.size == 1) "Abo lädt" else "Abos laden"} Termine von ihrem Link: " +
                subs.joinToString(", ") { s -> s.label + " (" + listOf("von Hand", "täglich", "wöchentlich").getOrElse(s.every) { "täglich" } + (if (s.wifiOnly) ", nur im WLAN" else "") + ")" } +
                ". Ändern oder entfernen unter Einstellungen › Kalender und Feiertage › Abonnierte Kalender.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    // long-run 19: podcasts and book servers have no switch either, they are off until one is added
    androidx.compose.runtime.LaunchedEffect(Unit) { com.multiapp.data.Podcasts.load(ctx); com.multiapp.data.net.BookServers.load(ctx) }
    var podRules by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    if (podRules) PodcastRules { podRules = false }
    val pods = com.multiapp.data.Podcasts.shows
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Podcasts", fontWeight = FontWeight.Medium)
            Text(if (pods.isEmpty()) "Keine. Aus, bis du unter Musik › Podcasts einen hinzufügst." else "Lädt neue Folgen von: " + pods.joinToString(", ") { it.title } + ". Entfernen unter Musik › Podcasts.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (pods.isNotEmpty()) androidx.compose.material3.TextButton(onClick = { podRules = true }) { Text("Regeln") }
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    val books = com.multiapp.data.net.BookServers.list
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text("Bücher-Server", fontWeight = FontWeight.Medium)
        Text(if (books.isEmpty()) "Keiner. Aus, bis du in der Bibliothek unter ⋮ › „Bücher-Server hinzufügen“ deinen eigenen Server einträgst." else "Verbindet sich nur mit: " + books.joinToString(", ") { it.name } + ", sobald du ihn in der Bibliothek antippst.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    OnlineRow("Cloud-Ordner in Dateien", "Eine Karte „Cloud“ in Dateien für Ordner von OneDrive, Dropbox, Nextcloud … Die Verbindung macht die jeweilige App, Multi-App nutzt nur Androids Auswahl.",
        Store.prefs.cloudOn, false) { setPrefs(Store.prefs.copy(cloudOn = it)) }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    Text("Texterkennung und QR-Codes laufen immer komplett auf dem Handy. Die Statistik-Meldung der Google-Bibliothek dafür ist ausgebaut: nichts geht ins Internet.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    Text("Cloud-Sicherung (Google Drive, Dropbox, OneDrive, Nextcloud, eigener Server) richtest du unter Sicherung ein. Sie ist aus, bis du einen Auftrag anlegst. Dasselbe gilt für den Abgleich zwischen deinen Geräten (Einstellungen › Abgleich): Er geht nur zu deinem Server, in deinen Ordner oder direkt ins WLAN.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
}

/** Automatic updates: switch, how often, Wi-Fi only; also on the „Einfach“ page of Updates. */
@Composable
internal fun AutoUpdatePref() {
    val ctx = LocalContext.current
    OnlineRow("Automatische Updates", "Neue Funktionen und Fehlerbehebungen kommen von selbst. Fragt bei GitHub nach und installiert still.",
        Updater.auto, true) { Updater.setAuto(ctx, it) }
    if (Updater.auto) {
        val hours = listOf(12, 24, 168)
        ChoiceRow(hours.map { Updater.everyLabel(it) }, hours.indexOf(Updater.every)) { Updater.setAuto(ctx, true, hours = hours[it]) }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Nur im WLAN", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Switch(Updater.wifi, { Updater.setAuto(ctx, true, wifi = it) })
        }
    }
}
