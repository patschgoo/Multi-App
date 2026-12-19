package com.multiapp.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.multiapp.data.ApkOps
import com.multiapp.data.ShotIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val shotIcons = HashMap<String, ImageBitmap?>()

/** The app's own icon, or a coloured letter when the app isn't installed (or unknown: „?“). */
@Composable
fun ShotAppIcon(app: ShotIndex.App, size: Dp) {
    val ctx = LocalContext.current
    val pkg = app.pkg
    val bmp by produceState(pkg?.let { shotIcons[it] }, pkg) {
        if (pkg != null && !shotIcons.containsKey(pkg)) {
            value = withContext(Dispatchers.IO) { runCatching { ApkOps.icon(ctx, pkg)?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull() }
            shotIcons[pkg] = value
        }
    }
    val b = bmp
    if (b != null) Image(b, app.label, Modifier.size(size).clip(RoundedCornerShape(size / 4)))
    else {
        val hue = (app.label.hashCode() and 0x7fffffff) % 360
        val bg = if (app.label == ShotIndex.OTHER) Color(0xFF757780) else Color.hsl(hue.toFloat(), 0.45f, 0.45f)
        Box(Modifier.size(size).background(bg, RoundedCornerShape(size / 4)), contentAlignment = Alignment.Center) {
            Text(if (app.label == ShotIndex.OTHER) "?" else app.label.take(1).uppercase(), color = Color.White,
                fontSize = (size.value * 0.55f).sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** The apps of [apps] with how many screenshots each, most first; „Andere“ always last. */
fun shotAppCounts(apps: Collection<ShotIndex.App>): List<Pair<ShotIndex.App, Int>> =
    apps.groupBy { it.label }.map { (_, l) -> (l.firstOrNull { it.pkg != null } ?: l.first()) to l.size }
        .sortedWith(compareBy<Pair<ShotIndex.App, Int>> { it.first.label == ShotIndex.OTHER }.thenByDescending { it.second }.thenBy { it.first.label })

/** One chip per app, in a row that scrolls sideways (inside a LazyRow). [selected] is a label or null for „Alle“. */
fun LazyListScope.shotAppChips(counts: List<Pair<ShotIndex.App, Int>>, selected: String?, onSelect: (String?) -> Unit) {
    item(key = "app-all") { FilterChip(selected == null, { onSelect(null) }, label = { Text("Alle") }) }
    items(counts, key = { "app-" + it.first.label }) { (app, n) ->
        FilterChip(selected == app.label, { onSelect(if (selected == app.label) null else app.label) },
            leadingIcon = { ShotAppIcon(app, 20.dp) },
            label = { Text("${app.label}  $n", maxLines = 1) })
    }
}

/** Galerie: the chip that leads back from the app chips to the normal ones. */
@Composable
fun ShotBackChip(onClick: () -> Unit) {
    FilterChip(true, onClick, label = { Text("Screenshots") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück", Modifier.size(18.dp)) })
}

/** „App festlegen“: the apps already found, or any app on the phone. */
@Composable
fun ShotAppDialog(count: Int, known: List<ShotIndex.App>, canReset: Boolean, onPick: (ShotIndex.App?) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var search by remember { mutableStateOf<String?>(null) }
    val all by produceState(emptyList<ShotIndex.App>(), search != null) {
        if (search != null) value = withContext(Dispatchers.IO) { ShotIndex.prepare(ctx); ShotIndex.launchable(ctx) }
    }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text("App festlegen") },
        text = {
            Column {
                Text(if (count == 1) "1 Screenshot ausgewählt · gilt auch für weitere mit demselben Namen oder Code"
                    else "$count Screenshots ausgewählt · gilt auch für weitere mit demselben Namen oder Code",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val q = search
                if (q == null) {
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(known.filter { it.label != ShotIndex.OTHER }, key = { it.label }) { a -> AppLine(a) { onPick(a) } }
                        item {
                            Row(Modifier.fillMaxWidth().clickable { search = "" }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Icon(Icons.Rounded.Search, null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Andere App suchen …")
                            }
                        }
                    }
                } else {
                    OutlinedTextField(q, { search = it }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, placeholder = { Text("App-Name") })
                    val shown = remember(all, q) { all.filter { it.label.contains(q.trim(), true) } }
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        if (all.isEmpty()) item { Text("Lade Apps …", Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        items(shown, key = { it.pkg ?: it.label }) { a -> AppLine(a) { onPick(a) } }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
        dismissButton = { if (canReset) TextButton(onClick = { onPick(null) }) { Text("Zurücksetzen") } },
    )
}

@Composable
private fun AppLine(a: ShotIndex.App, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        ShotAppIcon(a, 26.dp)
        Text(a.label, maxLines = 1)
    }
}
