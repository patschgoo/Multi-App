package com.multiapp.screens

import android.graphics.Bitmap
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.multiapp.data.Card
import com.multiapp.data.Cards
import com.multiapp.data.QrScanner
import com.multiapp.data.Safe
import com.multiapp.data.SafeSecrets
import com.multiapp.ui.AddFabMenu
import com.multiapp.ui.AddKind
import com.multiapp.ui.EmptyState
import com.multiapp.ui.MenuLine
import com.multiapp.ui.Nav
import com.multiapp.ui.Undo
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private fun colorOf(c: Card) = Color(Cards.COLORS[c.color.mod(Cards.COLORS.size)])

/** Opens the scanner; what it reads becomes a new card. */
fun scanCard(onCard: (Card) -> Unit) {
    QrScanner.codeConsumer = { c -> onCard(Card(0, "", c.raw, Cards.norm(c.format), color = (0 until Cards.COLORS.size).random())) }
    QrScanner.result = null
    QrScanner.scanning = true
}

/** Werkzeuge › Karten (long-run 16A): scanned once, shown big and bright at the till. */
@Composable
fun CardsTool(nav: Nav, onBack: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { Cards.load(ctx) }
    var edit by remember { mutableStateOf<Card?>(null) }
    var show by remember { mutableStateOf<Card?>(null) }
    var fab by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(Cards.openId) {
        val id = Cards.openId ?: return@LaunchedEffect
        Cards.openId = null; Cards.load(ctx)
        show = if (id == 0L) Cards.sorted().firstOrNull() else Cards.list.firstOrNull { it.id == id }
    }
    val list = Cards.sorted()
    var bin by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (bin) { AllBin(BinKind.CARDS) { bin = false }; return }
    Scaffold(topBar = {
        ToolBar("Karten", nav, onBack) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(menu, { menu = false }) {
                    MenuLine(binLabel(BinKind.CARDS), Icons.Rounded.Delete) { menu = false; bin = true }
                    MenuLine("Hilfe zu Karten", Icons.AutoMirrored.Rounded.HelpOutline) { menu = false; com.multiapp.data.Help.open("karten") }
                }
            }
        }
    }, floatingActionButton = {
        AddFabMenu("Karte", listOf(
            AddKind(Icons.Rounded.Edit, "Nummer eintippen") { edit = Card(0, "", "", "CODE_128") },
            AddKind(Icons.Rounded.QrCodeScanner, "Karte scannen, auch aus einem Bild") { scanCard { edit = it } }), fab, { fab = it })
    }) { pad ->
        if (list.isEmpty()) EmptyState(Icons.Rounded.CreditCard, ToolPart.KARTEN.color, "Noch keine Karten",
            "Kundenkarte, Büchereiausweis oder Ticket einmal scannen, dann hier an der Kasse zeigen. Für private Karten wie den Ausweis gibt es „Karten“ im Tresor.", Modifier.padding(pad),
            action = "Karte scannen", onAction = { scanCard { edit = it } })
        else LazyVerticalGrid(GridCells.Fixed(2), Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(12.dp, 6.dp, 12.dp, 96.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // the card used last is ready to scan right here
            item("top", span = { GridItemSpan(2) }) { CodePaper(list[0], big = false, Modifier.clickable { show = list[0] }) }
            items(list.drop(1), key = { it.id }) { c ->
                Surface(onClick = { show = c }, shape = rs(18), color = colorOf(c), modifier = Modifier.fillMaxWidth().aspectRatio(1.6f)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Text(c.name.ifBlank { "Karte" }, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 17.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(Cards.kindName(c.format), color = Color.White.copy(alpha = .85f), fontSize = 12.sp)
                    }
                }
            }
        }
    }
    show?.let { c ->
        ShowCard(c, onDismiss = { Cards.touch(ctx, c.id); show = null }, onEdit = { show = null; edit = c }, onDelete = {
            show = null; Cards.remove(ctx, c.id); val bin = com.multiapp.data.ItemTrash.put(c)
            Undo.show("Karte gelöscht") { Cards.put(ctx, c); com.multiapp.data.ItemTrash.drop(bin) }
        })
    }
    edit?.let { c -> CardDialog(c, private = false, onDismiss = { edit = null }) { v, _ -> Cards.put(ctx, v); edit = null } }
}

/** Name, code and number on white paper, as the till's scanner needs it. */
@Composable
private fun CodePaper(c: Card, big: Boolean, modifier: Modifier = Modifier) {
    val pic by produceState<Bitmap?>(null, c.code, c.format) { value = withContext(Dispatchers.Default) { Cards.bitmap(c.code, c.format) } }
    Column(modifier.fillMaxWidth().clip(rs(20)).background(Color.White).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(c.name.ifBlank { "Karte" }, Modifier.fillMaxWidth(), color = colorOf(c), fontWeight = FontWeight.Bold, fontSize = if (big) 24.sp else 18.sp)
        pic?.let { b ->
            Image(b.asImageBitmap(), "Code der Karte ${c.name}", Modifier.padding(vertical = 14.dp).then(
                if (Cards.square(c.format)) Modifier.fillMaxWidth(if (big) .9f else .5f).aspectRatio(1f) else Modifier.fillMaxWidth().aspectRatio(if (big) 2.2f else 3.2f)),
                contentScale = ContentScale.FillBounds, filterQuality = FilterQuality.None)
        }
        val n = Cards.spaced(c.code)
        if (n.isNotEmpty()) Text(n, Modifier.fillMaxWidth().padding(top = if (pic == null) 14.dp else 0.dp), color = Color(0xFF111111), textAlign = TextAlign.Center,
            fontSize = if (pic == null) 26.sp else 17.sp, letterSpacing = 1.sp)
    }
}

/** The card over the whole screen, as bright as it gets; the screen stays on. */
@Composable
private fun ShowCard(c: Card, onDismiss: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        DisposableEffect(Unit) {
            val w = (view.parent as? DialogWindowProvider)?.window
            w?.let {
                it.attributes = it.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL }
                it.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            onDispose { }
        }
        var zoom by remember { mutableStateOf<Bitmap?>(null) }
        Column(Modifier.fillMaxSize().background(if (c.code.isEmpty()) Color(0xFF17181F) else Color(0xFFF2F2F5)).systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val fg = if (c.code.isEmpty()) Color.White else Color(0xFF111111)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Schließen", tint = fg) }
                Text(if (c.code.isEmpty()) c.name.ifBlank { "Karte" } else "", Modifier.weight(1f), color = fg, style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, "Bearbeiten", tint = fg) }
                IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, "Löschen", tint = fg) }
            }
            if (c.code.isNotEmpty()) CodePaper(c, big = true)
            c.pics.forEachIndexed { i, id ->
                val b by produceState<Bitmap?>(null, id) { value = safePic(ctx, id) }
                b?.let { Image(it.asImageBitmap(), if (i == 0) "Vorderseite" else "Rückseite", Modifier.fillMaxWidth().clip(rs(16)).clickable { zoom = it }, contentScale = ContentScale.FillWidth) }
            }
            if (c.note.isNotBlank()) Text(c.note, color = fg)
        }
        zoom?.let { b -> Dialog({ zoom = null }, DialogProperties(usePlatformDefaultWidth = false)) {
            // a picture held sideways fills the screen
            val turned = remember(b) { if (b.width > b.height) Bitmap.createBitmap(b, 0, 0, b.width, b.height, android.graphics.Matrix().apply { postRotate(90f) }, true) else b }
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { zoom = null }, contentAlignment = Alignment.Center) {
                Image(turned.asImageBitmap(), "Groß", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            }
        } }
    }
}

private suspend fun safePic(ctx: android.content.Context, id: Long, max: Int = 1600): Bitmap? = withContext(Dispatchers.IO) {
    runCatching { Safe.bytes(ctx, id)?.let { com.multiapp.data.NotePhotos.decode(it, max) } }.getOrNull()
}

/** New or changed card. [onSave] also gets the Tresor pictures that are no longer needed. */
@Composable
private fun CardDialog(c0: Card, private: Boolean, onDismiss: () -> Unit, onSave: (Card, Set<Long>) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(c0) { mutableStateOf(c0.name) }
    var code by remember(c0) { mutableStateOf(c0.code) }
    var format by remember(c0) { mutableStateOf(Cards.norm(c0.format)) }
    var color by remember(c0) { mutableStateOf(c0.color.mod(Cards.COLORS.size)) }
    var note by remember(c0) { mutableStateOf(c0.note) }
    // front and back: ids in the Tresor
    var pics by remember(c0) { mutableStateOf(listOf(c0.pics.getOrNull(0), c0.pics.getOrNull(1))) }
    var added by remember(c0) { mutableStateOf(setOf<Long>()) }
    var slot by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    fun take(uri: Uri, tidy: File?) {
        busy = true
        val at = slot
        scope.launch {
            val id = withContext(Dispatchers.IO) {
                try {
                    val b = com.multiapp.data.Gallery.decode(ctx, uri, 2000) ?: return@withContext null
                    val out = java.io.ByteArrayOutputStream()
                    b.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    val side = if (at == 0) "Vorderseite" else "Rückseite"
                    runCatching { Safe.add(ctx, "${name.trim().ifBlank { "Karte" }} $side.jpg", "image/jpeg", out.toByteArray().inputStream()).also { Safe.commit(ctx) }.id }.getOrNull()
                } finally { tidy?.delete() }
            }
            busy = false
            if (id == null) toast(ctx, "Das Bild konnte nicht in den Tresor gelegt werden")
            else { added = added + id; pics = pics.toMutableList().also { it[at] = id } }
        }
    }
    var cameraFile by remember { mutableStateOf<File?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile; cameraFile = null
        if (f != null) { if (ok && f.length() > 0L) take(com.multiapp.data.FileOps.uri(ctx, f), f) else f.delete() }
    }
    val pick = rememberFilePicker("Bild der Karte wählen", listOf("image/*"), multiple = false) { l -> l.firstOrNull()?.let { take(it, null) } }
    fun leave() { val a = added; if (a.isNotEmpty()) Safe.delete(ctx, a); onDismiss() }

    val drawable = remember(code, format) { code.isBlank() || format.isEmpty() || Cards.bitmap(code.trim(), format, 300, 100) != null }
    AlertDialog(onDismissRequest = { leave() }, title = { Text(if (c0.id == 0L) "Neue Karte" else "Karte bearbeiten") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
            OutlinedTextField(code, { code = it }, Modifier.fillMaxWidth(), label = { Text(if (private) "Nummer oder Code (muss nicht sein)" else "Nummer oder Code") }, isError = !drawable, maxLines = 3,
                supportingText = if (!drawable) ({ Text("Daraus lässt sich kein ${Cards.kindName(format)} machen") }) else null,
                trailingIcon = { IconButton(onClick = { scanCard { code = it.code; format = it.format } }) { Icon(Icons.Rounded.QrCodeScanner, "Scannen") } })
            PrefChoiceLine(format) { format = it }
            if (!private) {
                Text("Farbe", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Cards.COLORS.forEachIndexed { i, v ->
                        Box(Modifier.weight(1f).padding(2.dp).aspectRatio(1f).clip(rs(50)).background(Color(v)).border(if (i == color) 3.dp else 0.dp, if (i == color) MaterialTheme.colorScheme.onSurface else Color.Transparent, rs(50))
                            .clickable(onClickLabel = "Farbe ${i + 1}") { color = i }, contentAlignment = Alignment.Center) {
                            if (i == color) Icon(Icons.Rounded.Check, "Gewählt", Modifier.size(16.dp), tint = Color.White)
                        }
                    }
                }
            } else listOf("Vorderseite", "Rückseite").forEachIndexed { i, side ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val b by produceState<Bitmap?>(null, pics[i]) { value = pics[i]?.let { safePic(ctx, it, 240) } }
                    Box(Modifier.size(64.dp, 42.dp).clip(rs(8)).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                        b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: Icon(Icons.Rounded.Badge, null)
                    }
                    Text(side, Modifier.weight(1f).padding(start = 12.dp))
                    if (pics[i] != null) IconButton(onClick = { pics = pics.toMutableList().also { it[i] = null } }) { Icon(Icons.Rounded.Close, "$side entfernen") }
                    IconButton(enabled = !busy, onClick = { slot = i; pick() }) { Icon(Icons.Rounded.PhotoLibrary, "$side aus Galerie") }
                    IconButton(enabled = !busy, onClick = {
                        slot = i
                        val (f, uri) = com.multiapp.data.NotePhotos.cameraTarget(ctx)
                        cameraFile = f
                        runCatching { camera.launch(uri) }.onFailure { cameraFile = null; f.delete(); toast(ctx, "Keine Kamera-App gefunden") }
                    }) { Icon(Icons.Rounded.PhotoCamera, "$side fotografieren") }
                }
            }
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Notiz") })
        }
    }, confirmButton = {
        TextButton(enabled = !busy && drawable && (code.isNotBlank() || pics.any { it != null }) , onClick = {
            val keep = pics.filterNotNull()
            onSave(c0.copy(name = name.trim(), code = code.trim(), format = format, color = color, note = note.trim(), pics = keep), (c0.pics + added).toSet() - keep.toSet())
        }) { Text("Speichern") }
    }, dismissButton = { TextButton(onClick = { leave() }) { Text("Abbrechen") } })
}

/** Which kind of code the number is shown as. */
@Composable
private fun PrefChoiceLine(format: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Surface(onClick = { open = true }, shape = rs(12), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Text("Zeigen als", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Cards.KINDS.firstOrNull { it.first == format }?.second ?: "Strichcode (${format.replace('_', ' ')})")
            }
        }
        DropdownMenu(open, { open = false }) { Cards.KINDS.forEach { (f, l) -> MenuLine(l) { open = false; onPick(f) } } }
    }
}

/** Tresor chip „Karten“ (long-run 16B): private cards with their code and pictures of both sides, encrypted. */
@Composable
fun SafeCards(find: String?, edit: Card?, onEdit: (Card?) -> Unit) {
    val ctx = LocalContext.current
    var show by remember { mutableStateOf<Card?>(null) }
    val q = find?.trim().orEmpty()
    val list = SafeSecrets.cards.filter { q.isEmpty() || it.name.contains(q, true) || it.note.contains(q, true) }.sortedBy { it.name.lowercase() }
    if (list.isEmpty()) EmptyState(Icons.Rounded.CreditCard, SafeViolet, if (q.isEmpty()) "Noch keine Karten" else "Nichts gefunden",
        if (q.isEmpty()) "Personalausweis, Versicherungskarte oder eine Kundenkarte: Code und Bilder von Vorder- und Rückseite liegen verschlüsselt im Tresor." else "Keine Karte passt zu „$q“.",
        action = if (q.isEmpty()) "+ Karte" else null, onAction = if (q.isEmpty()) ({ onEdit(Card(0, "", "", "CODE_128")) }) else null)
    else LazyColumn(contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items(list, key = { it.id }) { c ->
            Surface(onClick = { show = c }, shape = rs(16), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (c.pics.isNotEmpty() && c.code.isEmpty()) Icons.Rounded.Badge else Icons.Rounded.CreditCard, null, tint = SafeViolet)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(c.name.ifBlank { "Karte" })
                        Text(listOfNotNull(Cards.kindName(c.format).takeIf { c.code.isNotEmpty() }, when (c.pics.size) { 0 -> null; 1 -> "1 Bild"; else -> "Vorder- und Rückseite" }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    show?.let { c -> ShowCard(c, onDismiss = { show = null }, onEdit = { show = null; onEdit(c) }, onDelete = {
        show = null; SafeSecrets.removeCard(ctx, c.id); Undo.show("Karte gelöscht, noch 30 Tage unter „Gelöscht“") { SafeSecrets.restoreCard(ctx, c.id) }
    }) }
    edit?.let { c -> CardDialog(c, private = true, onDismiss = { onEdit(null) }) { v, gone ->
        if (SafeSecrets.putCard(ctx, v)) { if (gone.isNotEmpty()) Safe.delete(ctx, gone) } else toast(ctx, "Speichern hat nicht geklappt")
        onEdit(null)
    } }
}
