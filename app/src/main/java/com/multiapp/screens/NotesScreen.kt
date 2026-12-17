package com.multiapp.screens

import com.multiapp.data.Templates
import com.multiapp.data.NoteTemplate
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dashboard
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.Note
import com.multiapp.data.Step
import com.multiapp.data.Store
import com.multiapp.data.NoteVault
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.NoteColors
import com.multiapp.ui.millisToDate
import com.multiapp.ui.relDay
import com.multiapp.ui.toast
import java.io.File
import androidx.compose.material3.LocalContentColor
import com.multiapp.data.Reminders
import com.multiapp.ui.DatePick
import com.multiapp.ui.TimePick
import androidx.compose.material.icons.rounded.NotificationAdd
import androidx.compose.material.icons.rounded.NotificationsActive
import com.multiapp.data.Importers
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ALL = "Alle"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(nav: Nav) {
    val ctx = LocalContext.current
    var folder by remember { mutableStateOf(ALL) }
    var openId by remember { mutableStateOf<Long?>(null) }
    var unlockFor by remember { mutableStateOf<Note?>(null) }
    var unlocked by remember { mutableStateOf(setOf<Long>()) }
    var search by remember { mutableStateOf<String?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    var folderMenu by remember { mutableStateOf<String?>(null) }
    var pickTemplate by remember { mutableStateOf(false) }

    fun create(checklist: Boolean, image: String? = null) {
        val n = Note(folder = folder.takeIf { it != ALL }, checklist = checklist, image = image, items = if (checklist) listOf(Step("")) else emptyList())
        Store.upsertNote(n)
        openId = n.id
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp: Bitmap? ->
        if (bmp != null) {
            val dir = File(ctx.filesDir, "images").apply { mkdirs() }
            val f = File(dir, "${System.currentTimeMillis()}.jpg")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            create(false, f.absolutePath)
        }
    }
    var importMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pickTxt = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val docs = withContext(Dispatchers.IO) { Importers.docsFromFiles(ctx, uris) }
            toast(ctx, "${Importers.addNotes(docs, folder.takeIf { it != ALL })} Notizen importiert")
        }
    }
    val pickDir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) scope.launch {
            val docs = withContext(Dispatchers.IO) { runCatching { Importers.docsFromTree(ctx, tree) }.getOrDefault(emptyList()) }
            if (docs.isEmpty()) toast(ctx, "Keine Textdateien in diesem Ordner")
            else { val f = Importers.folderName(tree); toast(ctx, "${Importers.addNotes(docs, f)} Notizen importiert"); folder = f }
        }
    }
    LaunchedEffect(Unit) {
        when (val a = nav.take()) {
            "new" -> create(false)
            "newcheck" -> create(true)
            "photo" -> runCatching { camera.launch(null) }.onFailure { toast(ctx, "Keine Kamera-App gefunden") }
            "import" -> importMenu = true
            "templates" -> pickTemplate = true
            else -> if (a?.startsWith("text:") == true) {
                val text = a.removePrefix("text:")
                val n = Note(title = "", body = text, folder = folder.takeIf { it != ALL })
                Store.upsertNote(n); openId = n.id
            } else if (a?.startsWith("open:") == true) a.removePrefix("open:").toLongOrNull()?.let { id ->
                val n = Store.notes.firstOrNull { it.id == id }
                if (n?.locked == true) unlockFor = n else openId = id
            }
        }
    }

    openId?.let { id ->
        val n = Store.notes.firstOrNull { it.id == id }
        if (n != null) { NoteEditor(n, nav) { openId = null }; return }
    }

    val q = search?.trim()?.lowercase().orEmpty()
    val list = Store.notes
        .filter { folder == ALL || it.folder == folder }
        .filter { q.isEmpty() || (!it.locked && (it.title + " " + it.body + " " + it.items.joinToString(" ") { s -> s.title }).lowercase().contains(q)) || it.title.lowercase().contains(q) }
        .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.modified })

    if (pickTemplate) TemplatePicker(onDismiss = { pickTemplate = false }) { t ->
        pickTemplate = false
        val n = t.toNote(folder.takeIf { it != ALL })
        Store.upsertNote(n); openId = n.id
    }

    Scaffold(
        topBar = {
            ModuleTopBar("Notizen", nav) {
                IconButton(onClick = { search = if (search == null) "" else null }) { Icon(Icons.Rounded.Search, "Suchen") }
                IconButton(onClick = { create(true) }) { Icon(Icons.Rounded.Checklist, "Neue Checkliste") }
                IconButton(onClick = { pickTemplate = true }) { Icon(Icons.Rounded.Dashboard, "Aus Vorlage") }
                IconButton(onClick = { importMenu = true }) { Icon(Icons.Rounded.FileOpen, "Importieren") }
                DropdownMenu(importMenu, { importMenu = false }) {
                    DropdownMenuItem(text = { Text("Textdateien importieren (.txt)") }, onClick = { importMenu = false; pickTxt.launch(arrayOf("text/*")) })
                    DropdownMenuItem(text = { Text("Ganzen Ordner importieren") }, onClick = { importMenu = false; pickDir.launch(null) })
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { create(false) }, icon = { Icon(Icons.Rounded.Edit, null) }, text = { Text("Notiz") })
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            search?.let { s ->
                OutlinedTextField(s, { search = it }, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    placeholder = { Text("Notizen durchsuchen") }, singleLine = true, shape = RoundedCornerShape(28.dp),
                    leadingIcon = { Icon(Icons.Rounded.Search, null) })
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(ALL) + Store.folders) { f ->
                    Box {
                        FilterChip(folder == f, { folder = f }, label = {
                            Text(if (f == ALL) f else "$f (${Store.notes.count { it.folder == f }})")
                        }, modifier = Modifier)
                        if (f != ALL) DropdownMenu(folderMenu == f, { folderMenu = null }) {
                            DropdownMenuItem(text = { Text("Ordner löschen (Notizen bleiben)") }, onClick = {
                                folderMenu = null
                                Store.notes.filter { it.folder == f }.forEach { Store.upsertNote(it.copy(folder = null)) }
                                Store.folders.remove(f); Store.save(); folder = ALL
                            })
                        }
                    }
                }
                item { FilterChip(false, { newFolder = true }, label = { Text("+ Ordner") }) }
                if (folder != ALL) item { FilterChip(false, { folderMenu = folder }, label = { Text("…") }) }
            }
            if (list.isEmpty()) {
                Text(if (q.isNotEmpty()) "Keine Treffer." else "Noch keine Notizen. Tippe auf „Notiz“.",
                    Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(2),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalItemSpacing = 10.dp,
                modifier = Modifier.weight(1f),
            ) {
                items(list, key = { it.id }) { n ->
                    NoteCard(n) { if (n.locked && n.id !in unlocked) unlockFor = n else openId = n.id }
                }
            }
        }
    }

    unlockFor?.let { n ->
        PasswordDialog("„${n.displayTitle}“ entsperren", confirm = false, onDismiss = { unlockFor = null }) { pw ->
            if (NoteVault.unlock(n, pw)) { unlocked = unlocked + n.id; openId = n.id; unlockFor = null } else toast(ctx, "Falsches Passwort")
        }
    }
    if (newFolder) NameDialog("Neuer Ordner", "") { name ->
        newFolder = false
        if (!name.isNullOrBlank() && name.trim() !in Store.folders) { Store.folders.add(name.trim()); Store.save(); folder = name.trim() }
    }
}

private fun noteFg(n: Note): Color? = if (n.color > 0) Color(0xFF1A1B21) else null

@Composable
private fun NoteCard(n: Note, onClick: () -> Unit) {
    val bg = if (n.color > 0) NoteColors[n.color] else MaterialTheme.colorScheme.surfaceContainerLowest
    val fg = noteFg(n) ?: MaterialTheme.colorScheme.onSurface
    Surface(
        onClick = onClick, shape = RoundedCornerShape(16.dp), color = bg, contentColor = fg,
        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f), RoundedCornerShape(16.dp)),
    ) {
        Column {
            if (n.image != null && !n.locked) {
                val bmp = remember(n.image) { runCatching { BitmapFactory.decodeFile(n.image) }.getOrNull() }
                bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(110.dp), contentScale = ContentScale.Crop) }
            }
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(n.displayTitle, Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (n.pinned) Icon(Icons.Rounded.PushPin, "Angeheftet", Modifier.size(16.dp))
                    if (n.locked) Icon(Icons.Rounded.Lock, "Gesperrt", Modifier.size(16.dp))
                }
                val sub = fg.copy(alpha = .75f)
                when {
                    n.locked -> Text("Gesperrt", color = sub, style = MaterialTheme.typography.bodySmall)
                    n.checklist -> {
                        n.items.filter { it.title.isNotBlank() }.take(5).forEach { s ->
                            Text((if (s.done) "☑ " else "☐ ") + s.title, color = sub, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                                textDecoration = if (s.done) TextDecoration.LineThrough else null)
                        }
                        val total = n.items.count { it.title.isNotBlank() }
                        if (total > 0) Text("${n.items.count { it.done && it.title.isNotBlank() }}/$total erledigt", color = sub,
                            style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                    }
                    else -> Text(n.body, color = sub, style = MaterialTheme.typography.bodySmall, maxLines = 8, overflow = TextOverflow.Ellipsis)
                }
                Text(relDay(millisToDate(n.modified)) + (n.folder?.let { " · $it" } ?: ""), color = sub.copy(alpha = .6f),
                    style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoteEditor(n: Note, nav: Nav, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val plain = remember(n.id) { NoteVault.plain(n) }
    var title by remember(n.id) { mutableStateOf(plain.title) }
    var body by remember(n.id) { mutableStateOf(plain.body) }
    var items by remember(n.id) { mutableStateOf(plain.items) }
    var deleted by remember(n.id) { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var palette by remember { mutableStateOf(false) }
    var lockDlg by remember { mutableStateOf(false) }
    var folderDlg by remember { mutableStateOf(false) }
    var saveTpl by remember { mutableStateOf<String?>(null) }
    var confirmDel by remember { mutableStateOf(false) }
    var remPick by remember { mutableStateOf("") }
    var remDate by remember { mutableStateOf<java.time.LocalDate?>(null) }

    fun put(x: Note) = Store.upsertNote(NoteVault.seal(x))
    fun current() = (Store.notes.firstOrNull { it.id == n.id } ?: n).copy(title = title, body = body, items = items)
    fun isEmpty(x: Note) = x.title.isBlank() && x.body.isBlank() && x.items.none { it.title.isNotBlank() } && x.image == null
    fun save(x: Note = current()) {
        if (deleted) return
        if (isEmpty(x)) { Store.deleteNote(x.id); deleted = true }
        else put(x.copy(items = x.items.filter { it.title.isNotBlank() || x.items.size == 1 }))
    }
    fun close() { save(); onClose() }
    // Autosave while typing, and when the editor is left any other way (module switch, app closed).
    var saved by remember(n.id) { mutableStateOf(Triple(plain.title, plain.body, plain.items)) }
    LaunchedEffect(title, body, items) {
        kotlinx.coroutines.delay(800)
        val now = Triple(title, body, items)
        if (!deleted && now != saved && !isEmpty(current())) { put(current()); saved = now }
    }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(n.id) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP && !deleted && !isEmpty(current())) put(current())
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); save() }
    }
    BackHandler { close() }

    val bg = if (n.color > 0) NoteColors[n.color] else MaterialTheme.colorScheme.surface
    val fg = noteFg(n) ?: MaterialTheme.colorScheme.onSurface
    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        focusedTextColor = fg, unfocusedTextColor = fg, focusedPlaceholderColor = fg.copy(alpha = .5f), unfocusedPlaceholderColor = fg.copy(alpha = .5f),
    )

    Scaffold(
        containerColor = bg,
        topBar = {
            CompositionLocalProvider(LocalContentColor provides fg) {
                ModuleTopBar("", nav, onBack = { close() }) {
                    IconButton(onClick = { put(current().copy(pinned = !n.pinned)) }) {
                        Icon(Icons.Rounded.PushPin, if (n.pinned) "Lösen" else "Anheften",
                            tint = if (n.pinned) MaterialTheme.colorScheme.primary else fg)
                    }
                    IconButton(onClick = {
                        if (n.reminder != null) { Store.setNoteReminder(n, null); Reminders.cancel(ctx, n); toast(ctx, "Erinnerung entfernt") }
                        else remPick = "date"
                    }) {
                        Icon(if (n.reminder != null) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationAdd,
                            if (n.reminder != null) "Erinnerung entfernen" else "Erinnern",
                            tint = if (n.reminder != null) MaterialTheme.colorScheme.primary else fg)
                    }
                    IconButton(onClick = { lockDlg = true }) { Icon(if (n.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, "Sperren") }
                    IconButton(onClick = { palette = !palette }) { Icon(Icons.Rounded.Palette, "Farbe") }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text(if (n.checklist) "In Text umwandeln" else "In Checkliste umwandeln") }, onClick = {
                            menu = false
                            val c = current()
                            val x = if (c.checklist) c.copy(checklist = false, body = c.items.joinToString("\n") { it.title }, items = emptyList())
                            else c.copy(checklist = true, items = c.body.lines().filter { it.isNotBlank() }.map { Step(it.trim()) }.ifEmpty { listOf(Step("")) }, body = "")
                            body = x.body; items = x.items; put(x)
                        })
                        DropdownMenuItem(text = { Text("In Ordner verschieben") }, onClick = { menu = false; folderDlg = true })
                        DropdownMenuItem(text = { Text("Als Vorlage speichern") }, onClick = { menu = false; saveTpl = current().title.ifBlank { current().displayTitle } })
                        DropdownMenuItem(text = { Text("Teilen") }, onClick = {
                            menu = false
                            val c = current()
                            val text = c.title + "\n\n" + if (c.checklist) c.items.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.title } else c.body
                            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text.trim()), "Teilen"))
                        })
                        DropdownMenuItem(text = { Text("Löschen") }, onClick = { menu = false; confirmDel = true })
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).imePadding()) {
            if (palette) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NoteColors.forEachIndexed { i, c ->
                        Box(
                            Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(if (i == 0) MaterialTheme.colorScheme.surface else c)
                                .border(if (i == n.color) 3.dp else 1.dp, if (i == n.color) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable { put(current().copy(color = i)); palette = false },
                            contentAlignment = Alignment.Center,
                        ) { if (i == n.color) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = Color(0xFF1A1B21)) }
                    }
                }
            }
            n.image?.let { path ->
                val bmp = remember(path) { runCatching { BitmapFactory.decodeFile(path) }.getOrNull() }
                bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().heightIn(max = 320.dp).padding(horizontal = 16.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop) }
            }
            TextField(title, { title = it }, Modifier.fillMaxWidth(), placeholder = { Text("Titel") },
                textStyle = MaterialTheme.typography.headlineSmall, colors = fieldColors)
            if (n.checklist) {
                items.forEachIndexed { i, s ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp)) {
                        IconButton(onClick = { items = items.toMutableList().also { it[i] = s.copy(done = !s.done) }; save() }) {
                            Icon(if (s.done) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, null, tint = fg)
                        }
                        TextField(
                            s.title, { v -> items = items.toMutableList().also { it[i] = s.copy(title = v) } }, Modifier.weight(1f),
                            colors = fieldColors, singleLine = true, placeholder = { Text("Eintrag") },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (s.done) TextDecoration.LineThrough else null),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { items = items.toMutableList().also { it.add(i + 1, Step("")) } }),
                        )
                        IconButton(onClick = { items = items.toMutableList().also { it.removeAt(i) } }) { Icon(Icons.Rounded.Close, "Entfernen", tint = fg.copy(alpha = .6f)) }
                    }
                }
                TextButton(onClick = { items = items + Step("") }, modifier = Modifier.padding(start = 8.dp)) {
                    Icon(Icons.Rounded.Add, null); Text("Eintrag hinzufügen")
                }
            } else {
                TextField(body, { body = it }, Modifier.fillMaxWidth().heightIn(min = 400.dp), placeholder = { Text("Notiz") },
                    colors = fieldColors, textStyle = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    if (lockDlg) {
        if (n.locked) ConfirmDialog("Sperre entfernen?", "Die Notiz ist dann ohne Passwort lesbar.", "Entfernen", { lockDlg = false }) {
            NoteVault.forget(n.id); put(current().copy(passHash = null, cipher = null))
        } else PasswordDialog("Passwort festlegen", confirm = true, onDismiss = { lockDlg = false }) { pw ->
            NoteVault.remember(n.id, pw); put(current().copy(passHash = NoteVault.MARK, pinned = false)); lockDlg = false
            toast(ctx, "Notiz gesperrt")
        }
    }
    saveTpl?.let { name ->
        AlertDialog(
            onDismissRequest = { saveTpl = null },
            title = { Text("Als Vorlage speichern") },
            text = { OutlinedTextField(name, { saveTpl = it }, label = { Text("Name der Vorlage") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { Templates.saveFrom(current(), name); toast(ctx, "Vorlage gespeichert"); saveTpl = null }) { Text("Speichern") } },
            dismissButton = { TextButton(onClick = { saveTpl = null }) { Text("Abbrechen") } },
        )
    }
    if (folderDlg) AlertDialog(
        onDismissRequest = { folderDlg = false },
        title = { Text("Ordner wählen") },
        text = {
            Column {
                (listOf<String?>(null) + Store.folders).forEach { f ->
                    Text(f ?: "Kein Ordner", Modifier.fillMaxWidth().clickable { put(current().copy(folder = f)); folderDlg = false }.padding(vertical = 12.dp),
                        fontWeight = if (f == n.folder) FontWeight.Bold else FontWeight.Normal)
                }
            }
        },
        confirmButton = { TextButton(onClick = { folderDlg = false }) { Text("Schließen") } },
    )
    when (remPick) {
        "date" -> DatePick(java.time.LocalDate.now(), { if (remDate == null) remPick = "" }) { remDate = it; remPick = "time" }
        "time" -> TimePick(java.time.LocalTime.now().plusHours(1).withMinute(0), { remPick = ""; remDate = null }) { time ->
            val at = (remDate ?: java.time.LocalDate.now()).atTime(time).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            Store.setNoteReminder(n, at)
            toast(ctx, "Erinnerung gesetzt")
            remPick = ""; remDate = null
        }
    }
    if (confirmDel) ConfirmDialog("Notiz löschen?", "„${n.displayTitle}“ wird endgültig gelöscht.", onDismiss = { confirmDel = false }) {
        deleted = true; Store.deleteNote(n.id); onClose()
    }
}

@Composable
fun PasswordDialog(title: String, confirm: Boolean, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(a, { a = it }, label = { Text("Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                if (confirm) OutlinedTextField(b, { b = it }, label = { Text("Passwort bestätigen") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), isError = b.isNotEmpty() && a != b)
            }
        },
        confirmButton = { TextButton(enabled = a.isNotEmpty() && (!confirm || a == b), onClick = { onOk(a) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}


@Composable
private fun TemplatePicker(onDismiss: () -> Unit, onPick: (NoteTemplate) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aus Vorlage") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Templates.all().forEach { t ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(t) }.padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (t.checklist) Icons.Rounded.Checklist else Icons.Rounded.Edit, null, Modifier.size(20.dp))
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(t.name, fontWeight = FontWeight.Medium)
                            val preview = if (t.checklist) t.items.take(4).joinToString(", ") else t.body.lineSequence().filter { it.isNotBlank() }.take(3).joinToString(" · ")
                            Text(preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        if (!t.builtin) IconButton(onClick = { Templates.delete(t) }) { Icon(Icons.Rounded.Delete, "Vorlage löschen") }
                    }
                }
                Text("Eigene Vorlagen: Notiz öffnen › ⋮ › Als Vorlage speichern", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
