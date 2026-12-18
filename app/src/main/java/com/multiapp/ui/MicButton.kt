package com.multiapp.ui

import android.Manifest
import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.multiapp.data.SpeechIn
import com.multiapp.data.VoiceMemo
import kotlinx.coroutines.delay
import java.io.File

/** State of one place where the app listens (a mic button, the dictation panel, „Sprechen“). */
@Stable
class SpeechController internal constructor() {
    /** listening right now */
    var listening by mutableStateOf(false); internal set
    /** grey text: still being recognised */
    var partial by mutableStateOf(""); internal set
    /** loudness 0..1 */
    var level by mutableFloatStateOf(0f); internal set
    /** recognition stays on the phone */
    var offline by mutableStateOf(false); internal set
    internal var explain by mutableStateOf<String?>(null)
    internal var session: SpeechIn.Session? = null
    internal var startFn: () -> Unit = {}

    /** Starts listening: first explains when it isn't possible here, asks for the microphone at the first use. */
    fun start() = startFn()
    /** Stops listening; what was said still arrives. */
    fun stop() { session?.stop() }
    /** Stops at once and drops what was said. */
    fun cancel() { session?.cancel(); session = null }
}

/**
 * Speech input for one place. [continuous] keeps listening (dictation), [punct] asks for automatic punctuation.
 * [startAfterGrant]: start right after the microphone was allowed (false for „hold and speak“, where the finger is
 * already up by then).
 */
@Composable
fun rememberSpeech(
    continuous: Boolean = false,
    punct: Boolean = false,
    startAfterGrant: Boolean = true,
    onError: ((String) -> Unit)? = null,
    onFinal: (String) -> Unit,
): SpeechController {
    val ctx = LocalContext.current
    val c = remember { SpeechController() }
    val final by rememberUpdatedState(onFinal)
    val err by rememberUpdatedState(onError)
    fun begin() {
        c.partial = ""
        val s = SpeechIn.start(ctx, continuous, punct, SpeechIn.Callbacks(
            onPartial = { c.partial = it },
            onFinal = { final(it) },
            onListening = { l ->
                c.listening = l
                if (!l) { c.session = null; c.partial = ""; c.level = 0f }
            },
            onError = { m -> err?.invoke(m) ?: toast(ctx, m) },
            onLevel = { c.level = it },
        ))
        c.session = s
        c.offline = s?.offline == true
        if (s != null) c.listening = true
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        when {
            !ok -> toast(ctx, "Ohne Mikrofon geht das Sprechen nicht. Erlauben kannst du es in den App-Einstellungen von Android.")
            startAfterGrant -> begin()
            else -> toast(ctx, "Mikrofon erlaubt. Jetzt noch einmal versuchen.")
        }
    }
    c.startFn = {
        when {
            !SpeechIn.usable(ctx) -> c.explain = SpeechIn.unusableText(ctx)
            !SpeechIn.hasPermission(ctx) -> runCatching { perm.launch(Manifest.permission.RECORD_AUDIO) }
            else -> begin()
        }
        Unit
    }
    DisposableEffect(Unit) { onDispose { c.cancel() } }
    c.explain?.let { text ->
        AlertDialog(
            onDismissRequest = { c.explain = null },
            title = { Text("Sprechen geht hier nicht") },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { c.explain = null }) { Text("OK") } },
        )
    }
    return c
}

/**
 * Mic button for a text field (Aufgabe, Termin-Titel, search fields). What is said is written into the field while
 * speaking; [replace] = true replaces the field (search), else it is added at the end.
 * Callers show it only when [com.multiapp.data.Voice.micFields] is on.
 */
@Composable
fun MicButton(value: String, onValue: (String) -> Unit, modifier: Modifier = Modifier, replace: Boolean = false) {
    val cur by rememberUpdatedState(value)
    val set by rememberUpdatedState(onValue)
    var base by remember { mutableStateOf("") }
    var started by remember { mutableStateOf(false) }
    var got by remember { mutableStateOf(false) }
    fun join(t: String) = if (replace || base.isBlank()) t else base.trimEnd() + " " + t
    val sp = rememberSpeech(onFinal = { t -> got = true; set(join(t)) })
    LaunchedEffect(sp.partial) { if (started && sp.partial.isNotEmpty() && !got) set(join(sp.partial)) }
    LaunchedEffect(sp.listening) {
        // nothing understood: the field goes back to what it was
        if (!sp.listening && started) { if (!got) set(base); started = false }
    }
    MicIcon(sp.listening, sp.level, modifier) {
        if (sp.listening) sp.stop()
        else { base = cur; got = false; started = true; sp.start() }
    }
}

/** The round mic icon: plain, or filled and pulsing with the voice while listening. */
@Composable
fun MicIcon(listening: Boolean, level: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier) {
        Box(
            Modifier.size(36.dp).scale(if (listening) 1f + level * .18f else 1f).clip(CircleShape)
                .background(if (listening) MaterialTheme.colorScheme.primary else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Mic, if (listening) "Zuhören beenden" else "Sprechen",
                tint = if (listening) MaterialTheme.colorScheme.onPrimary else LocalContentColor.current)
        }
    }
}

/**
 * „Diktieren“ in the note editor: keeps listening until stopped. Each finished piece goes to [onPiece]
 * (spoken punctuation is turned into characters by the caller via SpokenText), the chips to [onMark].
 * „Fertig“ waits for the last piece, then [onClose].
 */
@Composable
fun DictationPanel(onPiece: (String) -> Unit, onMark: (String) -> Unit, onClose: () -> Unit) {
    val auto = SpeechIn.autoPunctActive()
    val sp = rememberSpeech(continuous = true, punct = auto, onFinal = onPiece)
    var closing by remember { mutableStateOf(false) }
    var secs by remember { mutableIntStateOf(0) }
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(Unit) { sp.start() }
    LaunchedEffect(sp.listening) {
        if (!sp.listening && closing) close()
        while (sp.listening) { delay(1000); secs++ }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            if (sp.partial.isNotEmpty()) Text(sp.partial, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .75f),
                fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 6.dp))
            if (!auto) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Punkt" to ".", "Komma" to ",", "Neue Zeile" to "\n", "Fragezeichen" to "?", "Ausrufezeichen" to "!", "Doppelpunkt" to ":")
                        .forEach { (l, m) -> AssistChip(onClick = { onMark(m) }, label = { Text(l) }) }
                }
            } else Text("Satzzeichen setzt die Erkennung selbst", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(when { closing -> "Wird beendet …"; sp.listening -> "Ich höre zu …"; else -> "Pausiert" },
                        style = MaterialTheme.typography.titleSmall)
                    Text("Deutsch · ${if (sp.offline) "offline" else "Spracherkennung des Handys"} · ${VoiceMemo.clock(secs * 1000L)}",
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledIconButton(onClick = { if (sp.listening) sp.stop() else sp.start() }, modifier = Modifier.size(56.dp),
                    enabled = !closing, colors = IconButtonDefaults.filledIconButtonColors()) {
                    Icon(if (sp.listening) Icons.Rounded.Stop else Icons.Rounded.Mic, if (sp.listening) "Anhalten" else "Weiter zuhören",
                        Modifier.size(30.dp))
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { if (sp.listening) { closing = true; sp.stop() } else close() }, enabled = !closing) { Text("Fertig") }
            }
        }
    }
}

/**
 * Records a voice memo while shown: „Speichern“ hands the file to [onSaved], „Verwerfen“ (or leaving) throws it away.
 * Asks for the microphone at the first use.
 */
@Composable
fun MemoRecordPanel(onSaved: (File) -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    var rec by remember { mutableStateOf<VoiceMemo.Recorder?>(null) }
    var secs by remember { mutableIntStateOf(0) }
    var level by remember { mutableFloatStateOf(0f) }
    val cancel by rememberUpdatedState(onCancel)
    val saved by rememberUpdatedState(onSaved)
    fun begin() {
        val r = VoiceMemo.Recorder(ctx, VoiceMemo.newFile(ctx))
        if (r.start()) rec = r else { toast(ctx, "Das Mikrofon ist gerade nicht verfügbar."); cancel() }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) begin() else { toast(ctx, "Ohne Mikrofon geht keine Aufnahme. Erlauben kannst du es in den App-Einstellungen von Android."); cancel() }
    }
    LaunchedEffect(Unit) {
        if (SpeechIn.hasPermission(ctx)) begin() else runCatching { perm.launch(Manifest.permission.RECORD_AUDIO) }.onFailure { cancel() }
    }
    LaunchedEffect(rec) { while (rec != null) { delay(200); level = rec?.level() ?: 0f; secs = (((System.currentTimeMillis() - (rec?.startedAt ?: 0L)) / 1000).toInt()) } }
    // Leaving the note while recording keeps what was recorded so far.
    DisposableEffect(Unit) {
        onDispose {
            val r = rec ?: return@onDispose
            rec = null
            if (r.stop()) { saved(r.file); toast(ctx, "Sprachmemo gespeichert") }
        }
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(14.dp).scale(1f + level * .6f).clip(CircleShape).background(MaterialTheme.colorScheme.error))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(if (rec != null) "Aufnahme läuft" else "Mikrofon …", style = MaterialTheme.typography.titleSmall)
                Text("Sprachmemo · ${VoiceMemo.clock(secs * 1000L)}", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { rec?.cancel(); rec = null; cancel() }) { Text("Verwerfen") }
            FilledIconButton(onClick = {
                val r = rec ?: return@FilledIconButton
                rec = null
                if (r.stop()) onSaved(r.file) else { toast(ctx, "Die Aufnahme ist leer."); cancel() }
            }, modifier = Modifier.size(52.dp), enabled = rec != null) { Icon(Icons.Rounded.Stop, "Aufnahme beenden und speichern") }
        }
    }
}

/** Play a note's voice memo: play/pause, progress, length, remove. */
@Composable
fun MemoPlayer(path: String, onDelete: () -> Unit, modifier: Modifier = Modifier, noteId: Long? = null) {
    // A locked note's memo is encrypted on disk: it is decrypted into memory only and played from there.
    var bytes by remember(path) { mutableStateOf<ByteArray?>(null) }
    var total by remember(path) { mutableLongStateOf(0L) }
    LaunchedEffect(path, noteId) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val sealed = noteId != null && com.multiapp.data.NoteVault.isSealed(File(path))
            if (sealed) {
                bytes = com.multiapp.data.NoteVault.readFile(noteId!!, path)
                total = bytes?.let { VoiceMemo.durationMs(it) } ?: 0L
            } else total = VoiceMemo.durationMs(path)
        }
    }
    var player by remember(path) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(path) { mutableStateOf(false) }
    var pos by remember(path) { mutableLongStateOf(0L) }
    val ctx = LocalContext.current
    DisposableEffect(path) { onDispose { runCatching { player?.release() }; player = null } }
    LaunchedEffect(playing) { while (playing) { pos = runCatching { player?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L); delay(200) } }
    fun toggle() {
        val p = player ?: runCatching {
            MediaPlayer().apply {
                val b = bytes
                if (b != null) setDataSource(VoiceMemo.Source(b)) else setDataSource(path)
                prepare()
                setOnCompletionListener { playing = false; pos = 0L }
            }
        }.getOrNull()?.also { player = it }
        if (p == null) { toast(ctx, "Das Sprachmemo kann nicht abgespielt werden."); return }
        if (playing) { p.pause(); playing = false } else { p.start(); playing = true }
    }
    Surface(shape = rs(18), color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 6.dp, end = 2.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledIconButton(onClick = { toggle() }) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Sprachmemo abspielen")
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                LinearProgressIndicator(progress = { if (total > 0) (pos.toFloat() / total).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape))
                Row(Modifier.padding(top = 4.dp)) {
                    Icon(Icons.Rounded.Mic, null, Modifier.size(14.dp))
                    Text(" Sprachmemo", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    Text(if (playing || pos > 0) "${VoiceMemo.clock(pos)} / ${VoiceMemo.clock(total)}" else VoiceMemo.clock(total),
                        style = MaterialTheme.typography.labelMedium)
                }
            }
            IconButton(onClick = { runCatching { player?.release() }; player = null; playing = false; onDelete() }) {
                Icon(Icons.Rounded.Close, "Sprachmemo entfernen")
            }
        }
    }
}
