package com.multiapp.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.multiapp.data.ErrorText
import com.multiapp.data.Gallery
import com.multiapp.data.Media
import com.multiapp.data.VideoExtras
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Videos › Mehr (picked 14A): Ton als M4A, Ohne Ton, Verkleinern, Drehen. */
@Composable
internal fun VideoMorePanel(m: Media, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf<String?>(null) }
    var turn by remember { mutableIntStateOf(0) }
    var sizeI by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf<String?>(null) }
    var prog by remember { mutableFloatStateOf(0f) }
    var job by remember { mutableStateOf<Job?>(null) }
    var result by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    BackHandler { if (job != null) job?.cancel() else onClose() }

    fun start(what: String, mime: String, where: String, work: suspend () -> Uri) {
        busy = what; prog = 0f; result = null
        job = scope.launch {
            runCatching { work() }
                .onSuccess { result = it to mime; toast(ctx, "Gespeichert in $where") }
                .onFailure { e -> if (e is kotlinx.coroutines.CancellationException) toast(ctx, "Abgebrochen") else toast(ctx, ErrorText.of(e)) }
            busy = null; job = null
        }
    }
    val videoWhere = Gallery.copyPath(m).trimEnd('/')

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(m.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            if (m.duration > 0) Text(Gallery.duration(m.duration) + if (m.width > 0) " · ${m.width} × ${m.height}" else "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val b = busy
            if (b != null) Surface(shape = rs(16), color = MaterialTheme.colorScheme.secondaryContainer) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text("$b … ${(prog * 100).toInt()} %")
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { job?.cancel() }) { Text("Abbrechen") }
                }
            }
            result?.let { (uri, mime) ->
                Surface(shape = rs(16), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, null)
                        Text("Gespeichert", Modifier.weight(1f).padding(start = 10.dp), fontWeight = FontWeight.Medium)
                        TextButton(onClick = {
                            runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Öffnen mit").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }) { Text("Öffnen") }
                        TextButton(onClick = {
                            runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }) { Text("Teilen") }
                    }
                }
            }
            val idle = busy == null
            MoreRow(Icons.Rounded.MusicNote, "Ton als M4A", "Nur die Tonspur, ohne Qualitätsverlust, in Musik/Multi-App", open == "sound") { open = "sound" }
            if (open == "sound") Button(enabled = idle, onClick = {
                start("Ton wird gespeichert", "audio/mp4", "Musik/Multi-App") { withContext(Dispatchers.IO) { VideoExtras.sound(ctx, m) { prog = it } } }
            }, modifier = Modifier.fillMaxWidth()) { Text("Ton speichern") }

            MoreRow(Icons.Rounded.VolumeOff, "Ohne Ton", "Eine Kopie ohne Tonspur, Bild unverändert", open == "mute") { open = "mute" }
            if (open == "mute") Button(enabled = idle, onClick = {
                start("Wird gespeichert", "video/mp4", videoWhere) { withContext(Dispatchers.IO) { VideoExtras.mute(ctx, m) { prog = it } } }
            }, modifier = Modifier.fillMaxWidth()) { Text("Kopie ohne Ton speichern") }

            MoreRow(Icons.Rounded.Compress, "Verkleinern", "Kleinere Datei zum Teilen, neu kodiert (H.264)", open == "small") { open = "small" }
            if (open == "small") {
                ChoiceRow(VideoExtras.SIZES.map { it.label }, sizeI) { sizeI = it }
                val s = VideoExtras.SIZES[sizeI]
                if (m.duration > 0) Text("Etwa " + android.text.format.Formatter.formatShortFileSize(ctx, VideoExtras.estimate(m.duration, s)) +
                    (if (m.size > 0) ", jetzt " + android.text.format.Formatter.formatShortFileSize(ctx, m.size) else ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(enabled = idle, onClick = {
                    start("Wird verkleinert", "video/mp4", videoWhere) { VideoExtras.smaller(ctx, m, s) { prog = it } }
                }, modifier = Modifier.fillMaxWidth()) { Text("Verkleinern") }
                Text("Dauert etwa so lange wie das Video, je nach Handy. Die App muss dabei offen bleiben.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            MoreRow(Icons.Rounded.RotateRight, "Drehen", "Hoch- oder Querformat richtigstellen, ohne Qualitätsverlust", open == "rotate") { open = "rotate" }
            if (open == "rotate") {
                ChoiceRow(listOf("90° rechts", "180°", "90° links"), turn) { turn = it }
                Button(enabled = idle, onClick = {
                    val deg = listOf(90, 180, 270)[turn]
                    start("Wird gedreht", "video/mp4", videoWhere) { withContext(Dispatchers.IO) { VideoExtras.rotate(ctx, m, deg) { prog = it } } }
                }, modifier = Modifier.fillMaxWidth()) { Text("Gedreht speichern") }
            }
            Text("Das Original bleibt unverändert; die Kopie liegt daneben.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MoreRow(icon: ImageVector, title: String, text: String, open: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = rs(16), color = if (open) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(title, fontWeight = FontWeight.Medium)
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
