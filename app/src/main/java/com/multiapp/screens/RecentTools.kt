package com.multiapp.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.ToolFiles
import com.multiapp.data.ToolRecent
import com.multiapp.ui.IconTile
import com.multiapp.ui.Nav
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Werkzeuge › Zuletzt erstellt: what the tools saved lately, newest first; tap opens, share on the right. */
@Composable
fun RecentTools(nav: Nav, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf<List<ToolRecent.Entry>?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) { list = withContext(Dispatchers.IO) { ToolRecent.present(ctx) } }
    var menu by remember { mutableStateOf(false) }
    Scaffold(topBar = {
        ToolBar("Zuletzt erstellt", nav, onBack) {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Liste leeren") }, leadingIcon = { Icon(Icons.Rounded.ClearAll, null) },
                    onClick = { menu = false; ToolRecent.clear(ctx); reload++; toast(ctx, "Liste geleert, die Dateien bleiben") })
            }
        }
    }) { pad ->
        val l = list
        when {
            l == null -> Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            l.isEmpty() -> Box(Modifier.padding(pad).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text("Noch nichts erstellt. Was PDF, Bilder, Videos und QR erstellen speichern, steht hier.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(l, key = { it.uri.toString() }) { e ->
                    Row(Modifier.fillMaxWidth().clickable { if (!ToolFiles.open(ctx, e.saved())) toast(ctx, "Keine App zum Öffnen gefunden") }
                        .padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val (icon, color) = kindOf(e.mime)
                        IconTile(icon, color, 40.dp)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${whenText(e.time)} · ${e.where}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { ToolFiles.share(ctx, listOf(e.saved())) }) { Icon(Icons.Rounded.Share, "Teilen") }
                    }
                }
            }
        }
    }
}

private fun kindOf(mime: String) = when {
    mime == "application/pdf" -> Icons.Rounded.PictureAsPdf to androidx.compose.ui.graphics.Color(0xFFD32F2F)
    mime.startsWith("image/") -> Icons.Rounded.Image to androidx.compose.ui.graphics.Color(0xFF0277BD)
    mime.startsWith("video/") -> Icons.Rounded.Movie to androidx.compose.ui.graphics.Color(0xFF7B1FA2)
    mime.startsWith("audio/") -> Icons.Rounded.MusicNote to androidx.compose.ui.graphics.Color(0xFFEF6C00)
    mime.startsWith("text/") -> Icons.Rounded.Description to androidx.compose.ui.graphics.Color(0xFF5D4037)
    else -> Icons.Rounded.InsertDriveFile to androidx.compose.ui.graphics.Color(0xFF546E7A)
}

private fun whenText(t: Long): String {
    val dt = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())
    val time = dt.format(DateTimeFormatter.ofPattern("HH:mm"))
    return when (dt.toLocalDate()) {
        LocalDate.now() -> "Heute $time"
        LocalDate.now().minusDays(1) -> "Gestern $time"
        else -> dt.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    }
}
