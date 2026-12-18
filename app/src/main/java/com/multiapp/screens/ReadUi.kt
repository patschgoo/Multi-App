package com.multiapp.screens

import android.content.Intent
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.multiapp.data.Speaker
import com.multiapp.data.Voice
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import java.util.Locale

// ------------------------------------------------------------------------------------------------ player

private val rates = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

/** „1,25×“ */
internal fun rateText(r: Float): String =
    String.format(Locale.GERMANY, "%.2f", r).trimEnd('0').trimEnd(',').let { if (!it.contains(',')) "$it,0" else it } + "×"

/**
 * The small player while something is read aloud: the current sentence, previous / pause / next sentence,
 * speed and stop. Shown over every screen (next to the + on the start page) and by „Vorlesen“ from other apps.
 */
@Composable
fun ReadPlayerBar(modifier: Modifier = Modifier, onStop: () -> Unit = {}) {
    if (!Speaker.active) return
    val ctx = LocalContext.current
    Surface(shape = rs(20), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp, tonalElevation = 2.dp,
        modifier = modifier.widthIn(max = 420.dp)) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 2.dp)) {
            Text(Speaker.current?.text.orEmpty(), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(end = 8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${Speaker.index + 1}/${Speaker.pieces.size}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1)
                IconButton(onClick = { Speaker.previous() }, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.SkipPrevious, "Vorheriger Satz") }
                IconButton(onClick = { Speaker.toggle() }, modifier = Modifier.size(40.dp)) {
                    Icon(if (Speaker.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (Speaker.playing) "Pause" else "Weiter lesen")
                }
                IconButton(onClick = { Speaker.next() }, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.SkipNext, "Nächster Satz") }
                TextButton(onClick = {
                    val i = rates.indexOfFirst { it >= Voice.rate - 0.01f }
                    Speaker.setRate(ctx, rates[if (i < 0) 0 else (i + 1) % rates.size])
                }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)) {
                    Text(rateText(Voice.rate), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
                IconButton(onClick = { Speaker.stop(); onStop() }, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.Close, "Vorlesen beenden") }
            }
        }
    }
}

/**
 * 🔊 that reads [text] (built when tapped) with the player, or stops when this [source] is being read.
 * Not shown at all while „Vorlesen“ is off.
 */
@Composable
fun ReadAloudButton(source: String, title: () -> String, tint: Color = Color.Unspecified, size: Dp = 48.dp,
                    intro: () -> String? = { null }, text: () -> String) {
    if (!Voice.readAloud) return
    val ctx = LocalContext.current
    val mine = Speaker.active && Speaker.source == source
    IconButton(onClick = { if (mine) Speaker.stop() else Speaker.read(ctx, text(), title(), source, intro()) }, modifier = Modifier.size(size)) {
        Icon(if (mine) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            if (mine) "Vorlesen beenden" else "Vorlesen", tint = if (tint == Color.Unspecified) androidx.compose.material3.LocalContentColor.current else tint)
    }
}

/** Marks the sentence being read in a text field showing the text of [source] (positions as in that text). */
@Composable
fun readHighlight(source: String, color: Color = MaterialTheme.colorScheme.tertiaryContainer, plus: VisualTransformation? = null): VisualTransformation {
    val r = Speaker.highlight(source)
    return remember(r, color, plus) {
        if (r == null) plus ?: VisualTransformation.None
        else VisualTransformation { t: AnnotatedString ->
            val base = plus?.filter(t) ?: TransformedText(t, OffsetMapping.Identity)
            if (r.last >= base.text.length || plus != null && base.offsetMapping != OffsetMapping.Identity) base
            else TransformedText(buildAnnotatedString { append(base.text); addStyle(SpanStyle(background = color), r.first, r.last + 1) }, base.offsetMapping)
        }
    }
}

/** 🔊 on the Heute card: reads the card (Termine, Aufgaben for today, countdown), or stops. */
@Composable
fun DayReadButton(events: List<com.multiapp.data.Ev>, countdown: List<com.multiapp.data.Countdown.Item>, tint: Color, size: Dp = 40.dp) {
    if (!Voice.dayButton) return
    val ctx = LocalContext.current
    val mine = Speaker.active && Speaker.source == "day"
    IconButton(onClick = {
        if (mine) Speaker.stop() else Speaker.read(ctx, com.multiapp.data.DayRead.text(ctx, events, countdown), "Dein Tag", "day")
    }, modifier = Modifier.size(size)) {
        Icon(if (mine) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, if (mine) "Vorlesen beenden" else "Tag vorlesen", tint = tint)
    }
}

/** „Morgens beim ersten Öffnen vorlesen“: once a day, before noon, never on silent or Nicht stören. */
@Composable
fun DayAutoRead() {
    if (!Voice.dayAuto) return
    val ctx = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (!com.multiapp.data.DayRead.autoDue(ctx)) return@LaunchedEffect
        val t = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.multiapp.data.DayRead.textInApp(ctx) }.getOrNull()
        } ?: return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        if (!com.multiapp.data.DayRead.autoDue(ctx)) return@LaunchedEffect
        com.multiapp.data.DayRead.markAuto(ctx)
        Speaker.read(ctx, t, "Dein Tag", "day")
    }
}

// ------------------------------------------------------------------------------------------------ settings

/** Einstellungen › Sprache und Vorlesen. Every switch is off until the person turns it on. */
@Composable
fun VoiceSettings() {
    val ctx = LocalContext.current
    @Composable fun Sw(title: String, sub: String?, on: Boolean, upd: Voice.(Boolean) -> Unit) =
        PrefSwitch(title, sub, on) { v -> Voice.set(ctx) { upd(this, v) } }

    Section("Sprechen") {
        Sw("Mikrofon in Eingabefeldern", "In „Neue Aufgabe“, im Termin-Titel und in den Suchfeldern", Voice.micFields) { micFields = it }
        Sw("„Sprechen“ im Plus-Menü", "Oben im + der Startseite: sagen, was dazukommen soll", Voice.speakAdd) { speakAdd = it }
        Sw("Schnell-Kachel „Sprechen“", "In den Schnelleinstellungen von Android", Voice.speakTile) { speakTile = it }
        Sw("+ gedrückt halten und sprechen", "Beim Loslassen: mit Uhrzeit ein Termin, sonst eine Aufgabe", Voice.holdPlus) { holdPlus = it }
        Sw("Diktieren in Notizen", "Hört zu, bis du stoppst; „Punkt“, „Komma“ … werden zu Satzzeichen", Voice.dictate) { dictate = it }
        Sw("Satzzeichen automatisch", "Wo die Spracherkennung es kann (ab Android 13)", Voice.autoPunct) { autoPunct = it }
        Sw("Sprachnotiz aufnehmen", "Aufnahme in der Notiz, mit dem erkannten Text darunter", Voice.voiceMemo) { voiceMemo = it }
        Sw("Mikrofon im Rechner", "Eine gesprochene Rechnung wird zur Eingabe", Voice.calcMic) { calcMic = it }
    }
    Section("Vorlesen") {
        Sw("Vorlesen", "In Notizen, Textdateien, gescanntem Text und der Hilfe. Liest auch bei ausgeschaltetem Bildschirm weiter", Voice.readAloud) { readAloud = it }
        Sw("🔊 auf der Heute-Karte", "Termine, Aufgaben für heute und den Countdown vorlesen", Voice.dayButton) { dayButton = it }
        Sw("🔊 in „Plane deinen Tag“", "Kleiner Knopf in der Benachrichtigung am Morgen", Voice.dayNotif) { dayNotif = it }
        Sw("Morgens beim ersten Öffnen vorlesen", "Einmal am Tag bis 12 Uhr; nie bei lautlos, Vibration oder Nicht stören", Voice.dayAuto) { dayAuto = it }
        Sw("🔊 neben dem Ergebnis im Rechner", null, Voice.calcSpeak) { calcSpeak = it }
        Sw("Erinnerungen ansagen", "Sagt, worum es geht, wenn eine Erinnerung klingelt. Nie bei lautlos, Vibration oder Nicht stören", Voice.announce) { announce = it }
        if (Voice.announce) ChoiceRow(listOf("Nur mit Kopfhörern", "Immer"), Voice.announceMode.coerceIn(0, 1)) { i -> Voice.set(ctx) { announceMode = i } }
        PrefSwitch("„Vorlesen“ im Textmenü", "Text markieren › Vorlesen, auch in anderen Apps", Voice.selectRead) { v ->
            Voice.set(ctx) { selectRead = v }; Speaker.syncSelectRead(ctx)
        }
    }
    Section("Stimme") { VoicePicker() }
    Section("Offline-Prüfung") { OfflineCheck() }
    Section("Gesprochene Satzzeichen") {
        Text("Beim Diktieren werden diese Wörter zu Zeichen:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        listOf("Punkt" to ".", "Komma" to ",", "Fragezeichen" to "?", "Ausrufezeichen" to "!", "Doppelpunkt" to ":", "neue Zeile" to "Zeilenumbruch").forEach { (w, c) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text("„$w“", Modifier.weight(1f))
                Text(c, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** Voice from the German offline voices of the phone's speech engine, speed and „Probe hören“. */
@Composable
private fun VoicePicker() {
    val ctx = LocalContext.current
    var voices by remember { mutableStateOf<List<android.speech.tts.Voice>?>(null) }
    DisposableEffect(Unit) {
        Speaker.init(ctx) { ok -> voices = if (ok) Speaker.germanVoices() else emptyList() }
        onDispose { }
    }
    val list = voices
    if (list == null) Text("Sprachausgabe startet …", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    else if (list.isEmpty()) Text("Keine deutsche Stimme auf dem Gerät. Unten bei „Offline-Prüfung“ laden.", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error)
    else {
        val labels = list.mapIndexed { i, v ->
            val land = v.locale.getDisplayCountry(Locale.GERMAN).ifBlank { "Deutsch" }
            "Stimme ${i + 1} · $land"
        }
        val sel = list.indexOfFirst { it.name == Voice.voiceName } + 1
        PrefChoice("Stimme", "Nur Stimmen, die ohne Internet sprechen", listOf("Standard") + labels, sel) { i ->
            Voice.set(ctx) { voiceName = if (i == 0) "" else list[i - 1].name }
            Speaker.applyVoice()
            Speaker.say(ctx, "So klingt diese Stimme.")
        }
    }
    LookSlider("Sprechtempo", Voice.rate, 0.5f..2.0f, rateText(Voice.rate), steps = 5) { r ->
        Voice.set(ctx) { rate = (Math.round(r * 4) / 4f).coerceIn(0.5f, 2.0f) }
        Speaker.applyVoice()
    }
    OutlinedButton(onClick = { Speaker.say(ctx, "Hallo! So klingt Multi-App beim Vorlesen. Heute ist ein guter Tag.") },
        enabled = !list.isNullOrEmpty(), modifier = Modifier.padding(top = 4.dp)) {
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, Modifier.size(18.dp)); Text("Probe hören", Modifier.padding(start = 8.dp))
    }
}

/** Is German there for reading aloud and for speech recognition without internet? With a way to load it. */
@Composable
private fun OfflineCheck() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    // checked again when coming back from Android's settings
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    var ttsOk by remember { mutableStateOf<Boolean?>(null) }
    DisposableEffect(tick) {
        Speaker.init(ctx) { ok -> ttsOk = ok }
        onDispose { }
    }
    val recOk = remember(tick) { runCatching { com.multiapp.data.SpeechIn.offlineAvailable(ctx) }.getOrDefault(false) }

    @Composable fun Line(title: String, ok: Boolean?, okText: String, missing: String, load: () -> Unit) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (ok == true) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null, Modifier.size(22.dp),
                tint = if (ok == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title)
                Text(when (ok) { null -> "Wird geprüft …"; true -> okText; false -> missing }, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (ok == false) TextButton(onClick = load) { Text("Laden") }
        }
    }
    Line("Vorlesen", ttsOk, "Deutsche Stimme ist auf dem Gerät", "Keine deutsche Offline-Stimme") {
        val install = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(install) }.recoverCatching { ctx.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { toast(ctx, "Bitte in den Android-Einstellungen unter Sprachausgabe laden") }
    }
    Line("Spracherkennung", recOk, "Deutsch funktioniert ohne Internet", "Deutsch ist nicht offline installiert") {
        var started = false
        if (Build.VERSION.SDK_INT >= 33) runCatching {
            if (android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)) {
                val r = android.speech.SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
                r.triggerModelDownload(Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "de-DE"))
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { r.destroy() } }, 10_000)
                started = true
                toast(ctx, "Download angefragt. Android lädt das deutsche Paket.")
            }
        }
        if (!started) runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .recoverCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    Text("Laden geht über die Einstellungen von Android und braucht dabei einmal Internet. Danach funktioniert alles offline.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    PrefSwitch("Nur auf dem Gerät", if (Voice.onDeviceOnly) "Spracherkennung bleibt auf dem Handy. Ohne deutsches Offline-Paket bleibt das Mikrofon aus."
        else "Aus: Ohne Offline-Paket darf die Spracherkennung von Android deine Sprache ins Internet schicken.", Voice.onDeviceOnly) { v ->
        Voice.set(ctx) { onDeviceOnly = v }
    }
}

/** One line for the settings overview. */
internal fun voiceSummary(): String {
    val n = listOf(Voice.micFields, Voice.speakAdd, Voice.speakTile, Voice.holdPlus, Voice.dictate, Voice.autoPunct, Voice.voiceMemo, Voice.calcMic,
        Voice.readAloud, Voice.dayButton, Voice.dayNotif, Voice.dayAuto, Voice.calcSpeak, Voice.announce, Voice.selectRead).count { it }
    return (if (n == 0) "Alles aus" else "$n an") + if (Voice.onDeviceOnly) " · nur auf dem Gerät" else " · auch online"
}

/** Search words for the group: every switch and setting. */
internal val voiceTerms = listOf(
    "Sprache", "Sprechen", "Mikrofon", "Mikrofon in Eingabefeldern", "Spracheingabe", "Sprechen im Plus-Menü", "Schnell-Kachel Sprechen",
    "Plus gedrückt halten", "Diktieren", "Satzzeichen automatisch", "Sprachnotiz", "Mikrofon im Rechner",
    "Vorlesen", "Heute-Karte vorlesen", "Plane deinen Tag vorlesen", "Morgens vorlesen", "Ergebnis vorlesen", "Erinnerungen ansagen", "Kopfhörer",
    "Vorlesen im Textmenü", "Stimme", "Sprechtempo", "Probe hören", "Offline-Prüfung", "Spracherkennung", "Sprachausgabe", "Nur auf dem Gerät",
    "Gesprochene Satzzeichen",
)
