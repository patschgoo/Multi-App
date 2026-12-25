package com.multiapp.screens

import androidx.compose.material.icons.rounded.GridView
import com.multiapp.ui.appear
import com.multiapp.ui.listMove
import com.multiapp.ui.rowActions
import com.multiapp.ui.anz
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.ui.focus.onFocusChanged
import com.multiapp.data.NoteMarkup
import com.multiapp.data.NoteSum
import androidx.compose.material.icons.rounded.Functions
import com.multiapp.data.NoteExtras

import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.TextFields

import androidx.compose.ui.draw.scale

import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FindReplace

import com.multiapp.ui.rs
import com.multiapp.data.NoteVersion
import com.multiapp.data.NoteVersions
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoveDown
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import com.multiapp.data.NotePhotos
import androidx.compose.foundation.gestures.transformable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.produceState
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Fullscreen
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.Mod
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
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.ui.focus.focusRequester
import com.multiapp.ui.reorderArea
import com.multiapp.ui.reorderRow
import com.multiapp.ui.reorderHandle
import com.multiapp.ui.reorderViewport
import com.multiapp.ui.moved

private const val ALL = "Alle"
/** the „Archiv“ chip (picked 6C); not a folder name a person can type */
private const val ARCH = "\u0000Archiv"
/** a #tag chip as the current "folder" (features 7A): TAGP + the tag */
private const val TAGP = "\u0001#"
/** the folder a new note goes into (none for Alle, Archiv and #tags) */
private fun realFolder(f: String) = f.takeIf { it != ALL && it != ARCH && !it.startsWith(TAGP) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(nav: Nav) {
    val ctx = LocalContext.current
    // kept when the phone is rotated or the screen is recreated (a locked note must be unlocked again)
    var folder by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(ALL) }
    var openId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
    var unlockFor by remember { mutableStateOf<Note?>(null) }
    var unlockErr by remember { mutableStateOf<String?>(null) }
    // a locked note open before a rotation or restart must be unlocked again (checked once, when the screen is rebuilt)
    remember { openId?.let { id -> if (Store.notes.firstOrNull { it.id == id }?.locked == true) openId = null }; 0 }
    var search by remember { mutableStateOf<String?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    var folderMenu by remember { mutableStateOf<String?>(null) }
    var renameFolder by remember { mutableStateOf<String?>(null) }
    var pickTemplate by remember { mutableStateOf(false) }
    var trashView by remember { mutableStateOf(false) }

    fun create(checklist: Boolean, photos: List<String> = emptyList()) {
        val n = Note(folder = realFolder(folder), checklist = checklist, photos = photos, items = if (checklist) listOf(Step("")) else emptyList())
        Store.upsertNote(n)
        openId = n.id
    }
    var viewSheet by remember { mutableStateOf(false) }
    var importMenu by remember { mutableStateOf(false) }
    var foreign by remember { mutableStateOf(false) }
    if (foreign) ForeignImportDialog(onDismiss = { foreign = false })
    var fabOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = fabOpen) { fabOpen = false }
    // long-press selects notes (like files): share, select all, trash on top; Ordner, Farbe, Anheften below
    var picked by remember { mutableStateOf(setOf<Long>()) }
    var pickFolder by remember { mutableStateOf(false) }
    var pickColor by remember { mutableStateOf(false) }
    var saveFiles by remember { mutableStateOf<List<Note>?>(null) }
    BackHandler(enabled = picked.isNotEmpty() && !fabOpen) { picked = emptySet() }
    // a note opened from elsewhere (Heute card, Kalender, Suche): closing it returns there
    var leaveOnClose by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // features 9A: a new „Zeichnung“ note opens the drawing pad first; it is only kept when something was drawn
    var newDrawing by remember { mutableStateOf(false) }
    if (newDrawing) DrawPad("Zeichnung", emptyList(), 4f / 3f, onCancel = { newDrawing = false }) { strokes ->
        newDrawing = false
        if (strokes.isNotEmpty()) scope.launch {
            val d = com.multiapp.data.DrawData.Drawing(strokes)
            val path = withContext(Dispatchers.IO) { saveDrawingPicture(ctx, d) }
            if (path == null) { toast(ctx, "Die Zeichnung konnte nicht gespeichert werden."); return@launch }
            val n = Note(folder = realFolder(folder), photos = listOf(path), drawing = com.multiapp.data.DrawData.toJson(d))
            Store.upsertNote(n); openId = n.id
        }
    }
    // features 8A: the text in note photos is read in the background (offline), so the search finds it
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { NoteExtras.load(ctx) }; NoteExtras.indexAll(ctx) }
    // Foto-Notiz: the camera app saves the full photo into a temp file, which becomes the note's photo
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile?.let { File(it) }
        cameraFile = null
        if (f != null) scope.launch {
            val path = if (ok) withContext(Dispatchers.IO) { NotePhotos.importFile(ctx, f) } else { f.delete(); null }
            if (path != null) create(false, listOf(path)) else if (ok) toast(ctx, "Das Foto konnte nicht gespeichert werden.")
        }
    }
    fun takePhoto() {
        val (f, uri) = NotePhotos.cameraTarget(ctx)
        cameraFile = f.absolutePath
        runCatching { camera.launch(uri) }.onFailure { cameraFile = null; toast(ctx, "Keine Kamera-App gefunden") }
    }
    val gallery = rememberMediaPicker(Pickers.Kind.IMAGES, 10) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val paths = withContext(Dispatchers.IO) { uris.mapNotNull { NotePhotos.import(ctx, it) } }
            if (paths.isNotEmpty()) create(false, paths) else toast(ctx, "Die Fotos konnten nicht gelesen werden.")
        }
    }
    val pickTxt = rememberFilePicker("Textdateien wählen", listOf("text/*")) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val docs = withContext(Dispatchers.IO) { Importers.docsFromFiles(ctx, uris) }
            toast(ctx, anz(Importers.addNotes(docs, realFolder(folder)), "Notiz") + " importiert")
        }
    }
    val pickDir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) scope.launch {
            val docs = withContext(Dispatchers.IO) { runCatching { Importers.docsFromTree(ctx, tree) }.getOrDefault(emptyList()) }
            if (docs.isEmpty()) toast(ctx, "Keine Textdateien in diesem Ordner")
            else { val f = Importers.folderName(tree); toast(ctx, anz(Importers.addNotes(docs, f), "Notiz") + " importiert"); folder = f }
        }
    }
    // keyed on the action, so a reminder, widget or tile used while Notizen is already open works too
    LaunchedEffect(nav.pending) {
        when (val a = nav.takeFor(Mod.NOTIZEN) ?: return@LaunchedEffect) {
            "new" -> create(false)
            "newcheck" -> create(true)
            "photo" -> takePhoto()
            "import" -> importMenu = true
            "templates" -> pickTemplate = true
            else -> if (a?.startsWith("text:") == true) {
                val text = a.removePrefix("text:")
                val n = Note(title = "", body = text, folder = realFolder(folder))
                Store.upsertNote(n); openId = n.id
            } else if (a?.startsWith("open:") == true) a.removePrefix("open:").toLongOrNull()?.let { id ->
                leaveOnClose = true
                val n = Store.notes.firstOrNull { it.id == id }
                if (n?.locked == true) unlockFor = n else openId = id
            }
        }
    }

    openId?.let { id ->
        val n = Store.notes.firstOrNull { it.id == id }
        val epoch = NoteVault.epoch
        // The app lock locked again and the note's key was forgotten: close it (its text was saved before).
        if (n != null && n.locked && n.cipher != null && !NoteVault.isOpen(n.id)) LaunchedEffect(epoch) { openId = null }
        else if (n != null) {
            // an unlocked locked note: protected from screenshots and the „Letzte Apps“ preview (setting, on by default)
            if (n.locked) com.multiapp.ui.SecureWhileShown()
            Box(Modifier.fillMaxSize().appear()) {
                NoteEditor(n, nav, onTrashed = { id -> com.multiapp.ui.Undo.show("In den Papierkorb verschoben") { Store.restoreNote(id) } }, onOpenNote = { id ->
                    // [[Verweis]] or „Verlinkt von“ (features 7A): the other note opens instead (this one is saved when it closes)
                    val o = Store.notes.firstOrNull { it.id == id }
                    if (o?.locked == true && !NoteVault.isOpen(o.id)) { openId = null; unlockFor = o } else openId = id
                }) { openId = null; if (leaveOnClose) { leaveOnClose = false; nav.back() } }
            }
            return
        }
    }

    val q = search?.trim()?.lowercase().orEmpty()
    val list = Store.notes
        // archived notes only under „Archiv“, never in „Alle“ or a folder
        .filter {
            when {
                folder == ARCH -> it.archived
                folder.startsWith(TAGP) -> !it.archived && it.hasTag(folder.removePrefix(TAGP))
                else -> !it.archived && (folder == ALL || it.folder == folder)
            }
        }
        // the text read from the note's photos counts too (features 8A)
        .filter { q.isEmpty() || (!it.locked && (it.title + " " + it.body + " " + it.items.joinToString(" ") { s -> s.title } + " " + NoteExtras.textOf(it)).lowercase().contains(q)) || it.title.lowercase().contains(q) }
        .sortedWith(compareByDescending<Note> { it.pinned }.let { c ->
            when (Store.look.noteSort) { 1 -> c.thenByDescending { it.created }; 2 -> c.thenBy { it.displayTitle.lowercase() }; else -> c.thenByDescending { it.modified } }
        })

    if (pickTemplate) TemplatePicker(onDismiss = { pickTemplate = false }) { t ->
        pickTemplate = false
        val n = t.toNote(realFolder(folder))
        Store.upsertNote(n); openId = n.id
    }

    if (trashView) { AllBin(BinKind.NOTES) { trashView = false }; return }
    saveFiles?.let { l -> SaveNotesAsFile(l) { saveFiles = null } }

    // a note deleted elsewhere drops out of the selection
    if (picked.isNotEmpty() && picked.any { id -> Store.notes.none { it.id == id } }) picked = picked.filter { id -> Store.notes.any { it.id == id } }.toSet()
    val pickedNotes = Store.notes.filter { it.id in picked }
    Scaffold(
        bottomBar = {
            if (picked.isNotEmpty()) {
                val allPinned = pickedNotes.all { it.pinned }
                com.multiapp.ui.SelBar(listOf(
                    com.multiapp.ui.SelAction(Icons.Rounded.FolderOpen, "Ordner") { pickFolder = true },
                    com.multiapp.ui.SelAction(Icons.Rounded.Palette, "Farbe") { pickColor = true },
                    com.multiapp.ui.SelAction(Icons.Rounded.PushPin, if (allPinned) "Lösen" else "Anheften", key = "pin") {
                        pickedNotes.forEach { Store.upsertNote(it.copy(pinned = !allPinned)) }
                        picked = emptySet()
                    },
                    run {
                        val allArch = pickedNotes.all { it.archived }
                        com.multiapp.ui.SelAction(if (allArch) Icons.Rounded.Unarchive else Icons.Rounded.Archive, if (allArch) "Zurückholen" else "Archivieren", key = "arch") {
                            val ids = pickedNotes.map { it.id }
                            pickedNotes.forEach { Store.upsertNote(it.copy(archived = !allArch)) }
                            picked = emptySet()
                            com.multiapp.ui.Undo.show(if (allArch) "Aus dem Archiv geholt" else if (ids.size == 1) "Archiviert" else "${anz(ids.size, "Notiz")} archiviert") {
                                ids.forEach { id -> Store.notes.firstOrNull { it.id == id }?.let { Store.upsertNote(it.copy(archived = allArch)) } }
                            }
                        }
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.SaveAlt, "Als Datei speichern", key = "save") { saveFiles = pickedNotes; picked = emptySet() },
                ), title = pickedNotes.singleOrNull()?.displayTitle ?: "${anz(pickedNotes.size, "Notiz")}", kind = "notes")
            }
        },
        topBar = {
            if (picked.isNotEmpty()) com.multiapp.ui.SelTopBar(
                picked.size, onClose = { picked = emptySet() },
                onShare = {
                    // locked notes stay private: only open ones are shared
                    val open = pickedNotes.filter { !it.locked }
                    if (open.size < pickedNotes.size) toast(ctx, "Gesperrte Notizen werden nicht geteilt.")
                    val text = open.joinToString("\n\n———\n\n") { c ->
                        (c.title + "\n\n" + if (c.checklist) c.items.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.title } else c.body).trim()
                    }
                    if (text.isNotBlank()) ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Teilen"))
                },
                shareEnabled = pickedNotes.any { !it.locked },
                onSelectAll = { picked = list.map { it.id }.toSet() },
                onRange = { picked = com.multiapp.ui.fillRange(list.map { it.id }, picked) },
                onDelete = {
                    val ids = picked.toList()
                    ids.forEach { Store.deleteNote(it) }
                    picked = emptySet()
                    com.multiapp.ui.Undo.show(if (ids.size == 1) "In den Papierkorb gelegt" else "${anz(ids.size, "Notiz")} in den Papierkorb gelegt") {
                        ids.forEach { Store.restoreNote(it) }
                    }
                },
                menu = { close ->
                    DropdownMenuItem(text = { Text("Auswahl umkehren") }, leadingIcon = { Icon(Icons.Rounded.FlipToBack, null) },
                        onClick = { close(); picked = list.map { it.id }.filterNot { it in picked }.toSet() })
                },
            ) else
            ModuleTopBar("Notizen", nav) {
                IconButton(onClick = { importMenu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(importMenu, { importMenu = false }) {
                    com.multiapp.ui.MenuLine("Ansicht …", Icons.Rounded.GridView) { importMenu = false; viewSheet = true }
                    DropdownMenuItem(text = { Text("Textdateien importieren (.txt)") }, leadingIcon = { Icon(Icons.Rounded.FileOpen, null) },
                        onClick = { importMenu = false; pickTxt() })
                    DropdownMenuItem(text = { Text("Ganzen Ordner importieren") }, leadingIcon = { Icon(Icons.Rounded.FolderOpen, null) },
                        onClick = { importMenu = false; pickDir.launch(null) })
                    DropdownMenuItem(text = { Text("Umzug von alten Apps") }, leadingIcon = { Icon(Icons.Rounded.MoveDown, null) }, onClick = { importMenu = false; com.multiapp.data.Switching.start(ctx) })
                    DropdownMenuItem(text = { Text("Aus anderer App übernehmen …") }, leadingIcon = { Icon(Icons.Rounded.MoveToInbox, null) },
                        onClick = { importMenu = false; foreign = true })
                    DropdownMenuItem(text = { Text(binLabel(BinKind.NOTES)) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { importMenu = false; trashView = true })
                    HelpMenuItem(Mod.NOTIZEN) { importMenu = false }
                }
            }
        },
        floatingActionButton = {
            if (picked.isEmpty())
            // + opens Notiz, Checkliste, Aus Vorlage and Foto-Notiz (the shared fan-out, picked 1A)
            com.multiapp.ui.AddFabMenu("Notiz", listOf(
                com.multiapp.ui.AddKind(Icons.Rounded.PhotoLibrary, "Aus Galerie") { gallery() },
                com.multiapp.ui.AddKind(Icons.Rounded.PhotoCamera, "Foto-Notiz") { takePhoto() },
                com.multiapp.ui.AddKind(Icons.Rounded.Dashboard, "Aus Vorlage") { pickTemplate = true },
                com.multiapp.ui.AddKind(Icons.Rounded.Gesture, "Zeichnung") { newDrawing = true },
                com.multiapp.ui.AddKind(Icons.Rounded.Checklist, "Checkliste") { create(true) },
                // picked features 23B: a new note that starts recording right away (gone again if nothing is recorded)
                com.multiapp.ui.AddKind(Icons.Rounded.Mic, "Nur Sprachaufnahme") {
                    val n = Note(folder = folder.takeIf { it != ALL && it != ARCH })
                    Store.upsertNote(n)
                    com.multiapp.data.VoiceMemo.startFor = n.id
                    openId = n.id
                },
                com.multiapp.ui.AddKind(Icons.Rounded.Edit, "Notiz") { create(false) }), fabOpen, { fabOpen = it })
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            // always visible search field
            com.multiapp.ui.SearchBox(search.orEmpty(), { search = it.ifEmpty { null } }, "Notizen durchsuchen")
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(ALL) + Store.folders) { f ->
                    // long-press a folder chip: Umbenennen, Löschen (the notes stay)
                    com.multiapp.ui.LongChip(folder == f, if (f == ALL) f else "$f (${Store.notes.count { it.folder == f && !it.archived }})",
                        onLong = if (f == ALL) null else ({ folderMenu = f }),
                        menu = {
                            if (f != ALL) DropdownMenu(folderMenu == f, { folderMenu = null }) {
                                DropdownMenuItem(text = { Text("Umbenennen") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { folderMenu = null; renameFolder = f })
                                DropdownMenuItem(text = { Text("Ordner löschen (Notizen bleiben)") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = {
                                    folderMenu = null
                                    Store.notes.filter { it.folder == f }.forEach { Store.upsertNote(it.copy(folder = null)) }
                                    Store.folders.remove(f); Store.save(); if (folder == f) folder = ALL
                                })
                            }
                        }) { folder = f }
                }
                // #tags in the notes as chips next to the folders (features 7A)
                items(noteTagCounts()) { (t, c) ->
                    com.multiapp.ui.LongChip(folder == TAGP + t, "#$t ($c)") { folder = if (folder == TAGP + t) ALL else TAGP + t }
                }
                val archN = Store.notes.count { it.archived }
                if (archN > 0 || folder == ARCH) item { com.multiapp.ui.LongChip(folder == ARCH, "Archiv ($archN)", leading = Icons.Rounded.Archive) { folder = ARCH } }
                item { com.multiapp.ui.LongChip(false, "Ordner", leading = Icons.Rounded.Add) { newFolder = true } }
            }
            if (list.isEmpty()) {
                if (q.isNotEmpty()) com.multiapp.ui.EmptyState(Icons.Rounded.Search, MaterialTheme.colorScheme.primary, "Keine Treffer", "Keine Notiz enthält „${search?.trim()}“.",
                    size = com.multiapp.ui.EmptySize.SEARCH, onSearchAll = com.multiapp.ui.searchAllFor(search))
                else com.multiapp.ui.EmptyState(Icons.Rounded.StickyNote2, Mod.NOTIZEN.color, "Noch keine Notizen",
                    if (folder == ARCH) "Im Archiv liegt nichts mehr." else if (folder.startsWith(TAGP)) "Keine Notiz enthält #${folder.removePrefix(TAGP)}." else if (folder == ALL) "Schreib deine erste Notiz, Checkliste oder Foto-Notiz." else "In „$folder“ liegt noch nichts.",
                    // picked look 8A: the same word as the + button
                    action = if (folder == ARCH) null else "+ Notiz", onAction = { create(false) })
            }
            PinchRows(com.multiapp.data.RowArea.NOTES, Modifier.weight(1f), on = Store.look.notesView == 1) {
            PinchGrid(com.multiapp.data.GridArea.NOTES, Modifier.fillMaxSize(), on = Store.look.notesView == 0) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(if (Store.look.notesView == 0) gridCols(com.multiapp.data.GridArea.NOTES) else 1),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalItemSpacing = if (Store.look.notesView == 1) rowLook(com.multiapp.data.RowArea.NOTES).pad(10) else 10.dp,
                modifier = Modifier.fillMaxSize(),
            ) {
                items(list, key = { it.id }) { n ->
                    // picked look 15A: the other notes glide into place when one goes or comes
                    Box(Modifier.listMove(this)) {
                    NoteCard(n, selected = n.id in picked, selecting = picked.isNotEmpty(),
                        onLong = { picked = if (n.id in picked) picked - n.id else picked + n.id }) {
                        if (picked.isNotEmpty()) picked = if (n.id in picked) picked - n.id else picked + n.id
                        else if (n.locked && !NoteVault.isOpen(n.id)) unlockFor = n else openId = n.id
                    }
                    }
                }
            }
            }
            }
        }
    }

    if (viewSheet) ViewSheet({ viewSheet = false }, "Zwei Finger zusammen oder auseinander ändern die Zahl der Kacheln und die Höhe der Zeilen auch direkt.") {
        Label("Notizen zeigen als")
        // the stored numbers stay: 0 Kacheln, 1 Liste, 2 Groß
        ChoiceRow(listOf("Kacheln", "Liste", "Groß"), Store.look.notesView) { setLook(Store.look.copy(notesView = it)) }
        if (Store.look.notesView == 0) GridNumberRow(com.multiapp.data.GridArea.NOTES)
        if (Store.look.notesView == 1) RowSizeRow(com.multiapp.data.RowArea.NOTES)
    }

    unlockFor?.let { n ->
        PasswordDialog("„${n.displayTitle}“ entsperren", confirm = false, onDismiss = { unlockFor = null; unlockErr = null }, error = unlockErr) { pw ->
            unlockFor = null; unlockErr = null
            // The key is derived off the main thread (slow on purpose); older notes get encrypted right away.
            scope.launch {
                val ok = withContext(Dispatchers.Default) { NoteVault.unlock(n, pw) }
                if (ok) { NoteVault.encryptOld(n.id); openId = n.id } else { unlockErr = "Falsches Passwort. Bitte noch einmal."; unlockFor = n }
            }
        }
    }
    // from the bottom, one tap (picked 2A); „Rückgängig“ puts the notes back where they were (picked 12A)
    if (pickFolder) {
        val inFolders = pickedNotes.map { it.folder }.distinct()
        com.multiapp.ui.ChoiceSheet("In Ordner verschieben",
            (listOf<String?>(null) + Store.folders).map { f -> com.multiapp.ui.Choice(f ?: "", f ?: "Kein Ordner", if (f == null) Icons.Rounded.Close else Icons.Rounded.FolderOpen) },
            selected = if (inFolders.size == 1) inFolders[0] ?: "" else null,
            onDismiss = { pickFolder = false },
            actions = listOf(com.multiapp.ui.ChoiceAction("Neuer Ordner …", Icons.Rounded.Add) { pickFolder = false; newFolder = true })) { v ->
            val f = v.ifEmpty { null }
            val before = pickedNotes.associate { it.id to it.folder }
            val moved = pickedNotes.filter { it.folder != f }
            moved.forEach { Store.upsertNote(it.copy(folder = f)) }
            picked = emptySet()
            if (moved.isNotEmpty()) {
                val what = if (moved.size == 1) "Notiz" else com.multiapp.ui.anz(moved.size, "Notiz")
                com.multiapp.ui.Undo.show(if (f == null) "$what aus dem Ordner genommen" else "$what nach „$f“ verschoben") {
                    moved.forEach { m -> Store.notes.firstOrNull { it.id == m.id }?.let { cur -> Store.upsertNote(cur.copy(folder = before[m.id])) } }
                }
            }
        }
    }
    if (pickColor) AlertDialog(onDismissRequest = { pickColor = false }, title = { Text("Farbe") },
        text = {
            // evenly spaced circles over the whole width
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                NoteColors.forEachIndexed { i, c ->
                    Box(Modifier.size(32.dp).clip(CircleShape).background(if (i == 0) MaterialTheme.colorScheme.surfaceContainerHighest else c)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape).clickable {
                            pickColor = false
                            pickedNotes.forEach { Store.upsertNote(it.copy(color = i)) }
                            picked = emptySet()
                        }, contentAlignment = Alignment.Center) {
                        if (pickedNotes.isNotEmpty() && pickedNotes.all { it.color == i }) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = Color(0xFF1A1B21))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { pickColor = false }) { Text("Abbrechen") } })
    renameFolder?.let { old ->
        NameDialog("Ordner umbenennen", old) { name ->
            renameFolder = null
            val n = name?.trim()
            if (!n.isNullOrBlank() && n != old && n !in Store.folders) {
                Store.notes.filter { it.folder == old }.forEach { Store.upsertNote(it.copy(folder = n)) }
                val i = Store.folders.indexOf(old); if (i >= 0) Store.folders[i] = n
                Store.save(); if (folder == old) folder = n
            }
        }
    }
    if (newFolder) NameDialog("Neuer Ordner", "") { name ->
        newFolder = false
        if (!name.isNullOrBlank() && name.trim() !in Store.folders) { Store.folders.add(name.trim()); Store.save(); folder = name.trim() }
    }
}

/** TalkBack (picked look 16A): the whole note is read at once, with Anheften, Teilen and Löschen in the actions menu. */
@Composable
private fun Modifier.noteActions(n: Note): Modifier {
    val ctx = LocalContext.current
    return rowActions(
        (if (n.pinned) "Lösen" else "Anheften") to { Store.upsertNote(n.copy(pinned = !n.pinned)) },
        "Teilen" to (if (n.locked) null else ({
            val text = n.title + "\n\n" + if (n.checklist) n.items.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.title } else NoteMarkup.plain(n.body)
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text.trim()), "Teilen"))
        })),
        "Löschen" to {
            Store.deleteNote(n.id)
            com.multiapp.ui.Undo.show("In den Papierkorb gelegt") { Store.restoreNote(n.id) }
        },
    )
}

/** List view: colour strip, title, first line, date. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun NoteRow(n: Note, selected: Boolean, selecting: Boolean, onLong: () -> Unit, onClick: () -> Unit) {
    val row = rowLook(com.multiapp.data.RowArea.NOTES)
    val look = Store.look
    val strip = if (n.color > 0 && look.noteColors) NoteColors[n.color] else MaterialTheme.colorScheme.outlineVariant
    val preview = when {
        n.locked -> "Gesperrt"
        n.checklist -> n.items.filter { it.title.isNotBlank() }.joinToString("  ") { (if (it.done) "☑ " else "☐ ") + it.title }
        else -> NoteMarkup.preview(n.body)
    }
    Surface(shape = rs(14), color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().clip(rs(14)).combinedClickable(onClick = onClick, onLongClick = onLong).noteActions(n)) {
        Row(Modifier.height(IntrinsicSize.Min).padding(horizontal = 10.dp, vertical = row.pad(10)), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(5.dp).fillMaxHeight().clip(rs(3)).background(strip))
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(n.displayTitle, Modifier.weight(1f), style = row.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (n.pinned) Icon(Icons.Rounded.PushPin, "Angeheftet", Modifier.size(16.dp))
                    if (n.locked) Icon(Icons.Rounded.Lock, "Gesperrt", Modifier.size(16.dp))
                }
                if (preview.isNotBlank() && !row.compact) Text(preview, style = if (row.big) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = when (look.notePreview) { 0 -> if (row.big) 3 else 1; 1 -> if (row.big) 6 else 3; else -> Int.MAX_VALUE }, overflow = TextOverflow.Ellipsis)
            }
            Text(relDay(millisToDate(n.modified)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp))
            if (selecting) com.multiapp.ui.SelCircle(selected, Modifier.padding(start = 10.dp))
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(n: Note, selected: Boolean = false, selecting: Boolean = false, onLong: () -> Unit = {}, onClick: () -> Unit) {
    val look = Store.look
    if (look.notesView == 1) { NoteRow(n, selected, selecting, onLong, onClick); return }
    val colored = n.color > 0 && look.noteColors
    // light: pastel card; dark: the person's choice of Notizfarben im Dunkeln (picked 1, default Zart)
    val tone = com.multiapp.ui.noteTone(n.color, MaterialTheme.colorScheme.surfaceContainerLowest, colored)
    val bg = tone.bg
    val fg = tone.fg
    val lines = when (look.notePreview) { 0 -> 1; 1 -> 3; else -> Int.MAX_VALUE }
    val big = look.notesView == 2
    // picked: smaller with a frame, the same shrink as every grid (SelShrink)
    com.multiapp.ui.SelShrink(selected, Modifier.fillMaxWidth()) {
    Surface(
        shape = rs(16), color = bg, contentColor = fg,
        modifier = Modifier.fillMaxWidth()
            .border(if (selected) 2.dp else tone.borderWidth.dp, if (selected) MaterialTheme.colorScheme.primary else tone.border ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f), rs(16))
            .clip(rs(16)).combinedClickable(onClick = onClick, onLongClick = onLong).noteActions(n),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
        tone.stripe?.let { Box(Modifier.width(6.dp).fillMaxHeight().background(it)) }
        Column(Modifier.weight(1f)) {
            if (n.image != null && !n.locked) {
                val path = n.image!!
                val bmp by produceState<Bitmap?>(null, path) { value = withContext(Dispatchers.IO) { NotePhotos.load(n.id, path, 720) } }
                bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(110.dp), contentScale = ContentScale.Crop) }
            }
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(n.displayTitle, Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
                    if (n.pinned) Icon(Icons.Rounded.PushPin, "Angeheftet", Modifier.size(16.dp))
                    if (n.locked) Icon(Icons.Rounded.Lock, "Gesperrt", Modifier.size(16.dp))
                    if (selecting) com.multiapp.ui.SelCircle(selected, Modifier.padding(start = 6.dp), size = 22.dp)
                }
                val sub = fg.copy(alpha = .75f)
                when {
                    n.locked -> Text("Gesperrt", color = sub, style = MaterialTheme.typography.bodySmall)
                    n.checklist -> {
                        n.items.filter { it.title.isNotBlank() }.take(if (lines == Int.MAX_VALUE) Int.MAX_VALUE else lines + 2).forEach { s ->
                            Text((if (s.done) "☑ " else "☐ ") + s.title, color = sub, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                                textDecoration = if (s.done) TextDecoration.LineThrough else null)
                        }
                        val total = n.items.count { it.title.isNotBlank() }
                        if (total > 0) Text("${n.items.count { it.done && it.title.isNotBlank() }}/$total erledigt", color = sub,
                            style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                    }
                    else -> Text(NoteMarkup.preview(n.body), color = sub, style = if (big) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall, maxLines = lines, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    tone.dot?.let { Box(Modifier.padding(end = 6.dp).size(10.dp).clip(CircleShape).background(it)) }
                    Text(relDay(millisToDate(n.modified)) + (n.folder?.let { " · $it" } ?: ""), color = sub.copy(alpha = .6f),
                        style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun NoteEditor(n: Note, nav: Nav, onTrashed: (Long) -> Unit = {}, onOpenNote: (Long) -> Unit = {}, onClose: () -> Unit) {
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
    var newFolderDlg by remember { mutableStateOf(false) }
    var saveTpl by remember { mutableStateOf<String?>(null) }
    var confirmDel by remember { mutableStateOf(false) }
    var remPick by remember { mutableStateOf("") }
    var remDate by remember { mutableStateOf<java.time.LocalDate?>(null) }
    val askNotif = com.multiapp.ui.rememberNotificationAsk()
    var versions by remember { mutableStateOf(false) }
    // speaking: „Diktieren“ panel, voice memo recording, memo text being recognised
    var dictating by remember(n.id) { mutableStateOf(false) }
    var recording by remember(n.id) { mutableStateOf(false) }
    // „Nur Sprachaufnahme“ from the + menu: recording starts as soon as the note is open
    LaunchedEffect(n.id) { if (com.multiapp.data.VoiceMemo.startFor == n.id) { com.multiapp.data.VoiceMemo.startFor = null; recording = true } }
    var transcribing by remember(n.id) { mutableStateOf(false) }
    var delMemo by remember { mutableStateOf(false) }
    var viewPhoto by remember(n.id) { mutableStateOf<String?>(null) }
    var findReplace by remember { mutableStateOf(false) }
    var fontDlg by remember { mutableStateOf(false) }
    var saveFile by remember { mutableStateOf(false) }
    var qrLabel by remember { mutableStateOf(false) }
    // features 6: the text with its cursor (for the formatting bar); [body] stays the plain text
    var bodyField by remember(n.id) { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(plain.body)) }
    var bodyFocused by remember { mutableStateOf(false) }
    // features 9: the drawing pad for this „Zeichnung“ note, or for marking a photo (its path)
    var editDrawing by remember { mutableStateOf(false) }
    var markPhoto by remember { mutableStateOf<String?>(null) }
    var markBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var readingText by remember { mutableStateOf(false) }
    // „Verknüpfen …“ (Zusammenspiel 14A): events, tasks, lists, files and other notes
    var linking by remember { mutableStateOf(false) }
    val alive = remember(n.id) { java.util.concurrent.atomic.AtomicBoolean(true) }
    val photoScope = rememberCoroutineScope()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    // checklist: the line that gets the keyboard next (after Enter), and the ⠿ order mode
    var focusAt by remember(n.id) { mutableStateOf(-1) }
    var arrange by remember(n.id) { mutableStateOf(false) }
    val reorder = remember(n.id) { com.multiapp.ui.ReorderState() }
    // Undo/redo while editing: snapshots of (title, body, items), taken after a short pause in typing.
    val undo = remember(n.id) { mutableStateListOf<Triple<String, String, List<Step>>>() }
    val redo = remember(n.id) { mutableStateListOf<Triple<String, String, List<Step>>>() }
    var last by remember(n.id) { mutableStateOf(Triple(plain.title, plain.body, plain.items)) }
    LaunchedEffect(title, body, items) {
        kotlinx.coroutines.delay(600)
        val now = Triple(title, body, items)
        if (now != last) { undo.add(last); if (undo.size > 100) undo.removeAt(0); redo.clear(); last = now }
    }
    fun apply(t: Triple<String, String, List<Step>>) { title = t.first; body = t.second; items = t.third; last = t }

    // not matched with other devices while it is open for writing
    androidx.compose.runtime.DisposableEffect(n.id) { val k = "n:${n.id}"; com.multiapp.data.Sync.open.add(k); onDispose { com.multiapp.data.Sync.open.remove(k) } }
    fun put(x: Note) = Store.upsertNote(NoteVault.seal(x))
    fun current() = (Store.notes.firstOrNull { it.id == n.id } ?: n).copy(title = title, body = body, items = items)
    fun isEmpty(x: Note) = x.title.isBlank() && x.body.isBlank() && x.items.none { it.title.isNotBlank() } && x.photos.isEmpty() && x.memo == null
    fun save(x: Note = current()) {
        if (deleted) return
        if (isEmpty(x)) { Store.deleteNote(x.id, forGood = true); deleted = true }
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
        onDispose { alive.set(false); owner.lifecycle.removeObserver(obs); save() }
    }
    BackHandler { close() }
    BackHandler(enabled = arrange) { arrange = false }
    if (findReplace) FindReplaceDialog(body, onDismiss = { findReplace = false }) { body = it; findReplace = false }
    if (fontDlg) NoteFontDialog(n.font, n.textSize, onDismiss = { fontDlg = false }) { f, sz -> fontDlg = false; put(current().copy(font = f, textSize = sz)) }
    if (saveFile) SaveNotesAsFile(listOf(current())) { saveFile = false }
    if (qrLabel) NoteQrLabel(current()) { qrLabel = false }

    // more photos: camera (full size) or gallery; on a locked note they are encrypted right after (NoteVault.seal)
    fun addPhotos(paths: List<String>) {
        if (paths.isEmpty()) { toast(ctx, "Das Foto konnte nicht gespeichert werden."); return }
        val c = current()
        put(c.copy(photos = c.photos + paths))
    }
    var cameraFile by rememberSaveable(n.id) { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile?.let { File(it) }
        cameraFile = null
        if (f != null) photoScope.launch {
            if (!ok) { f.delete(); return@launch }
            addPhotos(listOfNotNull(withContext(Dispatchers.IO) { NotePhotos.importFile(ctx, f) }))
        }
    }
    var sticker by remember { mutableStateOf(false) }
    if (sticker) StickerPick({ sticker = false }) { s ->
        photoScope.launch { addPhotos(listOfNotNull(withContext(Dispatchers.IO) { NotePhotos.sticker(ctx, com.multiapp.data.cut.Stickers.file(ctx, s)) })) }
    }
    val gallery = rememberMediaPicker(Pickers.Kind.IMAGES, 10) { uris ->
        if (uris.isNotEmpty()) photoScope.launch { addPhotos(withContext(Dispatchers.IO) { uris.mapNotNull { NotePhotos.import(ctx, it) } }) }
    }

    val tone = com.multiapp.ui.noteTone(n.color, MaterialTheme.colorScheme.surface)
    val bg = tone.bg
    val fg = tone.fg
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
                    // „Vorlesen“ (the note is open, so a locked note is unlocked here); the lock screen only sees „Notiz“ while notes can lock
                    ReadAloudButton("note:${n.id}", title = { if (com.multiapp.data.AppLock.hidesNotes(ctx) || n.locked) "Notiz" else title.ifBlank { "Notiz" } },
                        intro = { title }, text = { if (n.checklist) items.filter { it.title.isNotBlank() }.joinToString("\n") { it.title } else body })
                    IconButton(onClick = { val now = Triple(title, body, items); val p = undo.removeAt(undo.lastIndex); redo.add(now); apply(p) }, enabled = undo.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Rounded.Undo, "Rückgängig")
                    }
                    IconButton(onClick = { val now = Triple(title, body, items); val p = redo.removeAt(redo.lastIndex); undo.add(now); apply(p) }, enabled = redo.isNotEmpty()) {
                        Icon(Icons.AutoMirrored.Rounded.Redo, "Wiederholen")
                    }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Checklist, null) }, text = { Text(if (n.checklist) "In Text umwandeln" else "In Checkliste umwandeln") }, onClick = {
                            menu = false
                            val c = current()
                            val x = if (c.checklist) c.copy(checklist = false, body = c.items.joinToString("\n") { it.title }, items = emptyList())
                            else c.copy(checklist = true, items = c.body.lines().filter { it.isNotBlank() }.map { Step(it.trim()) }.ifEmpty { listOf(Step("")) }, body = "")
                            body = x.body; items = x.items; put(x)
                        })
                        // checklist tools
                        if (n.checklist && items.any { it.title.isNotBlank() }) {
                            val allDone = items.filter { it.title.isNotBlank() }.all { it.done }
                            DropdownMenuItem(text = { Text(if (allDone) "Alle abwählen" else "Alle abhaken") }, leadingIcon = { Icon(Icons.Rounded.DoneAll, null) }, onClick = {
                                menu = false; items = items.map { it.copy(done = !allDone) }
                            })
                            if (items.any { it.done }) {
                                DropdownMenuItem(text = { Text("Erledigte nach unten") }, leadingIcon = { Icon(Icons.Rounded.Sort, null) }, onClick = {
                                    menu = false; items = items.sortedBy { it.done }
                                })
                                DropdownMenuItem(text = { Text("Erledigte löschen (${items.count { it.done }})") }, leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null) }, onClick = {
                                    menu = false; items = items.filter { !it.done }.ifEmpty { listOf(Step("")) }
                                })
                            }
                        }
                        if (!n.checklist) DropdownMenuItem(text = { Text("Suchen und Ersetzen") }, leadingIcon = { Icon(Icons.Rounded.FindReplace, null) }, onClick = {
                            menu = false; findReplace = true
                        })
                        DropdownMenuItem(text = { Text("Foto aufnehmen") }, leadingIcon = { Icon(Icons.Rounded.AddAPhoto, null) }, onClick = {
                            menu = false
                            val (f, uri) = NotePhotos.cameraTarget(ctx)
                            cameraFile = f.absolutePath
                            runCatching { camera.launch(uri) }.onFailure { cameraFile = null; toast(ctx, "Keine Kamera-App gefunden") }
                        })
                        DropdownMenuItem(text = { Text("Foto aus Galerie") }, leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, null) }, onClick = {
                            menu = false; gallery()
                        })
                        DropdownMenuItem(text = { Text("Sticker einfügen") }, leadingIcon = { Icon(StickerIcon, null) }, onClick = { menu = false; sticker = true })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.FolderOpen, null) }, text = { Text("In Ordner verschieben") }, onClick = { menu = false; folderDlg = true })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Link, null) }, text = { Text("Verknüpfen …") }, onClick = { menu = false; save(); linking = true })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.TextFields, null) }, text = { Text("Schrift …") }, onClick = { menu = false; fontDlg = true })
                        // long-run 15B
                        val sumOn = NoteSum.shown(n.sum, if (n.checklist) items.map { it.title } else body.lines()) != null
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Functions, null) }, text = { Text(if (sumOn) "Summe ausblenden" else "Summe zeigen") }, onClick = {
                            menu = false
                            if (!sumOn && NoteSum.of(if (n.checklist) items.map { it.title } else body.lines(), always = true) == null) toast(ctx, "Am Ende der Zeilen steht noch keine Zahl")
                            put(current().copy(sum = if (sumOn) 2 else 1))
                        })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.SaveAlt, null) }, text = { Text("Als Datei speichern") }, onClick = { menu = false; save(); saveFile = true })
                        // features 3A: this note as a widget on the home screen, or pinned in the status bar
                        if (!n.locked) {
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Dashboard, null) }, text = { Text("Auf Startbildschirm") }, onClick = {
                                menu = false; save()
                                if (!com.multiapp.data.MoreWidgets.pinNote(ctx, n.id))
                                    toast(ctx, "Dein Startbildschirm kann das nicht. Lege das Widget „Schnelle Notiz“ von Hand an und wähle dort die Notiz.")
                            })
                            val inBar = remember(menu) { com.multiapp.data.NotePin.isPinned(ctx, n.id) }
                            DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.PushPin, null) },
                                text = { Text(if (inBar) "Aus Statusleiste lösen" else "In Statusleiste anheften") }, onClick = {
                                    menu = false; save()
                                    com.multiapp.data.Store.notes.firstOrNull { it.id == n.id }?.let { com.multiapp.data.NotePin.set(ctx, it, !inBar) }
                                    if (!inBar && !androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled())
                                        toast(ctx, "Mitteilungen für Multi-App sind aus. Schalte sie in den Android-Einstellungen ein, dann erscheint die Notiz.")
                                })
                        }
                        // picked together 2A: one thing into another; the note stays as it is
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.AddTask, null) }, text = { Text("Als Aufgaben …") }, onClick = {
                            menu = false; save()
                            val c = current()
                            val lines = if (c.checklist) c.items.filter { it.title.isNotBlank() }.joinToString("\n") { (if (it.done) "[x] " else "") + it.title } else c.body
                            if (lines.isBlank()) toast(ctx, "Die Notiz hat keinen Text") else nav.jump(Mod.AUFGABEN, "convert:" + lines)
                        })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.EventAvailable, null) }, text = { Text("Als Termin") }, onClick = {
                            menu = false; save()
                            com.multiapp.data.EventDraft.pending = com.multiapp.data.Convert.eventFromNote(current())
                            nav.jump(Mod.KALENDER, "draft")
                        })
                        // picked together 21A: a printable label; Multi-App's own QR scanner opens this note
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.QrCode2, null) }, text = { Text("Als QR-Etikett") }, onClick = { menu = false; save(); qrLabel = true })
                        DropdownMenuItem(leadingIcon = { Icon(if (n.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive, null) },
                            text = { Text(if (n.archived) "Aus dem Archiv holen" else "Archivieren") }, onClick = {
                                menu = false
                                val arch = !n.archived
                                put(current().copy(archived = arch))
                                if (arch) { toast(ctx, "Archiviert: bleibt unter „Archiv“"); close() }
                            })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Dashboard, null) }, text = { Text("Als Vorlage speichern") }, onClick = { menu = false; saveTpl = current().title.ifBlank { current().displayTitle } })
                        if (Store.prefs.noteVersions && !n.locked) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.History, null) }, text = { Text("Frühere Versionen") }, onClick = { menu = false; versions = true })
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Delete, null) }, text = { Text("Löschen") }, onClick = { menu = false; confirmDel = true })
                        HelpMenuItem(Mod.NOTIZEN) { menu = false }
                    }
                }
            }
        },
        bottomBar = {
            if (dictating) com.multiapp.ui.DictationPanel(
                onPiece = { body = com.multiapp.data.SpokenText.append(body, it) },
                onMark = { body = com.multiapp.data.SpokenText.insertMark(body, it) },
                onClose = { dictating = false },
            ) else if (recording) com.multiapp.ui.MemoRecordPanel(onSaved = { f ->
                recording = false
                val old = current().memo
                put(current().copy(memo = f.absolutePath))
                old?.let { File(it).delete() }
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    transcribing = true
                    com.multiapp.data.SpeechIn.transcribeFile(ctx, f) { t ->
                        transcribing = false
                        if (t.isNullOrBlank()) { toast(ctx, "Im Sprachmemo wurde kein Text erkannt"); return@transcribeFile }
                        val add = "🎤 " + com.multiapp.data.SpokenText.convert(t)
                        fun withMemo(b: String) = if (b.isBlank()) add else b.trimEnd() + "\n\n" + add
                        if (alive.get()) body = withMemo(body)
                        else Store.notes.firstOrNull { it.id == n.id }?.let { x -> put(NoteVault.plain(x).let { p -> p.copy(body = withMemo(p.body)) }) }
                    }
                } else toast(ctx, "Sprachmemo gespeichert. Den Text dazu erkennt das Handy erst ab Android 13.")
            }, onCancel = { recording = false })
            // the note's tools, labelled and spread across the width (easy to reach with the thumb)
            else CompositionLocalProvider(LocalContentColor provides fg) {
                // all tool names shrink together when they do not fit
                val toolFit = com.multiapp.ui.rememberFitGroup()
                Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) {
                // formatting over the keyboard while the text is being written (features 6A/6C)
                if (bodyFocused && !n.checklist) NoteFormatBar(bodyField, fg) { v -> bodyField = v; body = v.text }
                Row(Modifier.fillMaxWidth().background(fg.copy(alpha = .06f)).padding(vertical = 4.dp)) {
                    @Composable fun androidx.compose.foundation.layout.RowScope.Tool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
                        Column(Modifier.weight(1f).clip(rs(12)).clickable(onClick = onClick).padding(horizontal = 2.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(icon, null, tint = if (active) MaterialTheme.colorScheme.primary else fg)
                            com.multiapp.ui.FitText(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall,
                                color = if (active) MaterialTheme.colorScheme.primary else fg.copy(alpha = .8f), group = toolFit)
                        }
                    }
                    Tool(Icons.Rounded.Palette, "Farbe", palette) { palette = !palette }
                    Tool(if (n.reminder != null) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationAdd, if (n.reminder != null) "Erinnert" else "Erinnern", n.reminder != null) {
                        if (n.reminder != null) { Store.setNoteReminder(n, null); Reminders.cancel(ctx, n); toast(ctx, "Erinnerung entfernt") }
                        else remPick = "date"
                    }
                    Tool(Icons.Rounded.PushPin, if (n.pinned) "Angeheftet" else "Anheften", n.pinned) { put(current().copy(pinned = !n.pinned)) }
                    if (com.multiapp.data.Voice.dictate && !n.checklist) Tool(Icons.Rounded.Mic, "Diktieren") { focus.clearFocus(); dictating = true }
                    // not on locked notes: the recording is plain on disk while the phone reads its text
                    if (com.multiapp.data.Voice.voiceMemo && !n.locked && !n.checklist) Tool(Icons.Rounded.FiberManualRecord, "Aufnehmen") {
                        focus.clearFocus(); recording = true
                    }
                    if (n.drawing == null || n.locked) Tool(if (n.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen, if (n.locked) "Gesperrt" else "Sperren", n.locked) {
                        // the memo text is still being read from the recording: lock (and encrypt it) afterwards
                        if (transcribing) toast(ctx, "Einen Moment, der Text zum Sprachmemo wird noch erkannt.") else lockDlg = true
                    }
                    Tool(Icons.Rounded.Share, "Teilen") {
                        val c = current()
                        val text = c.title + "\n\n" + if (c.checklist) c.items.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.title } else NoteMarkup.plain(c.body)
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text.trim()), "Teilen"))
                    }
                }
                }
            }
        },
    ) { pad ->
        val noteScroll = rememberScrollState()
        Column(Modifier.padding(pad).fillMaxSize().reorderViewport(reorder).verticalScroll(noteScroll)) {
            // "Streifen" in dark mode: the note's colour as a thin bar under the top bar
            tone.stripe?.let { Box(Modifier.fillMaxWidth().height(4.dp).background(it)) }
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
            // photos: one fills the width, several scroll sideways; tap shows it big
            if (n.drawing != null && n.photos.isNotEmpty()) {
                // a „Zeichnung“ note (features 9A): tap the picture to draw on
                NotePhoto(n.id, n.photos[0], 1600, Modifier.fillMaxWidth().heightIn(max = 480.dp).padding(horizontal = 16.dp).clip(rs(16))
                    .border(1.dp, fg.copy(alpha = .2f), rs(16)).clickable { editDrawing = true })
                TextButton(onClick = { editDrawing = true }, modifier = Modifier.padding(start = 8.dp)) { Icon(Icons.Rounded.Gesture, null); Text("Zeichnung bearbeiten") }
            } else if (n.photos.size == 1) NotePhoto(n.id, n.photos[0], 1600,
                Modifier.fillMaxWidth().heightIn(max = 320.dp).padding(horizontal = 16.dp).clip(rs(16)).clickable { viewPhoto = n.photos[0] })
            else if (n.photos.size > 1) LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(n.photos) { p -> NotePhoto(n.id, p, 720, Modifier.size(width = 200.dp, height = 160.dp).clip(rs(16)).clickable { viewPhoto = p }) }
            }
            n.memo?.takeIf { File(it).exists() }?.let { path ->
                com.multiapp.ui.MemoPlayer(path, onDelete = { delMemo = true }, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp), noteId = n.id)
            }
            if (transcribing) Text("Text zum Sprachmemo wird erkannt …", Modifier.padding(horizontal = 20.dp),
                style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = .7f))
            // what this note is linked with (an event, a list, a file …); only shown when there is something
            LinkedWith(com.multiapp.data.Links.End.note(n), nav, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), add = false)
            TextField(title, { title = it }, Modifier.fillMaxWidth(), placeholder = { Text("Titel") },
                textStyle = noteTextStyle(MaterialTheme.typography.headlineSmall, n.font, 0), colors = fieldColors)
            if (n.checklist) {
                // Enter jumps into the new line; long-press a box shows ⠿ to drag lines into another order
                Column(Modifier.reorderArea(reorder, arrange, noteScroll) { from, to -> items = items.moved(from, to); save() }) {
                    items.forEachIndexed { i, s ->
                        val fr = remember { androidx.compose.ui.focus.FocusRequester() }
                        LaunchedEffect(focusAt, items.size) { if (focusAt == i) { runCatching { fr.requestFocus() }; focusAt = -1 } }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.reorderRow(reorder, i, items.size)
                            .background(if (reorder.dragging == i) fg.copy(alpha = .12f) else Color.Transparent).padding(start = 4.dp)) {
                            if (arrange) Spacer(Modifier.width(16.dp))
                            else Box(Modifier.size(48.dp).clip(CircleShape).combinedClickable(
                                onClick = { items = items.toMutableList().also { it[i] = s.copy(done = !s.done) }; save() },
                                onLongClick = { com.multiapp.data.Feel.tick(ctx); focus.clearFocus(); arrange = true }), contentAlignment = Alignment.Center) {
                                Icon(if (s.done) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank, "Erledigt", tint = fg)
                            }
                            if (arrange) Text(s.title.ifBlank { "Eintrag" }, Modifier.weight(1f).padding(vertical = 16.dp),
                                style = MaterialTheme.typography.bodyLarge.copy(textDecoration = if (s.done) TextDecoration.LineThrough else null),
                                color = if (s.title.isBlank()) fg.copy(alpha = .5f) else fg)
                            else TextField(
                                s.title, { v -> items = items.toMutableList().also { it[i] = s.copy(title = v) } }, Modifier.weight(1f).focusRequester(fr),
                                colors = fieldColors, singleLine = true, placeholder = { Text("Eintrag") },
                                textStyle = noteTextStyle(MaterialTheme.typography.bodyLarge, n.font, n.textSize).copy(textDecoration = if (s.done) TextDecoration.LineThrough else null),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { items = items.toMutableList().also { it.add(i + 1, Step("")) }; focusAt = i + 1 }),
                            )
                            if (arrange) Icon(Icons.Rounded.DragIndicator, "Verschieben", Modifier.reorderHandle(reorder, i).padding(12.dp), tint = fg.copy(alpha = .7f))
                            else IconButton(onClick = { items = items.toMutableList().also { it.removeAt(i) } }) { Icon(Icons.Rounded.Close, "Entfernen", tint = fg.copy(alpha = .6f)) }
                        }
                    }
                }
                if (arrange) TextButton(onClick = { arrange = false }, modifier = Modifier.padding(start = 8.dp)) {
                    Icon(Icons.Rounded.Check, null); Text("Reihenfolge fertig")
                } else TextButton(onClick = { items = items + Step(""); focusAt = items.lastIndex }, modifier = Modifier.padding(start = 8.dp)) {
                    Icon(Icons.Rounded.Add, null); Text("Eintrag hinzufügen")
                }
            } else {
                // the text field keeps its cursor; the text changed elsewhere (undo, dictation, find/replace …) is taken over
                if (bodyField.text != body) bodyField = androidx.compose.ui.text.input.TextFieldValue(body, androidx.compose.ui.text.TextRange(body.length))
                val linkColor = MaterialTheme.colorScheme.primary
                val markup = remember(linkColor, fg, NoteExtras.format) { NoteMarkup.transformation(linkColor, fg.copy(alpha = .45f), NoteExtras.format == 1) }
                TextField(bodyField, { v -> val nv = NoteMarkup.continueList(bodyField.text, v); bodyField = nv; body = nv.text },
                    Modifier.fillMaxWidth().heightIn(min = 400.dp).onFocusChanged { bodyFocused = it.isFocused }, placeholder = { Text("Notiz") },
                    colors = fieldColors, textStyle = noteTextStyle(MaterialTheme.typography.bodyLarge, n.font, n.textSize),
                    visualTransformation = readHighlight("note:${n.id}", plus = markup))
                // [[Verweise]] and „Verlinkt von“ (features 7A)
                NoteLinksPanel(n, body, fg, onOpen = { id -> save(); onOpenNote(id) }) { t ->
                    save()
                    val x = Note(title = t, folder = n.folder)
                    Store.upsertNote(x); onOpenNote(x.id)
                }
            }
            // „Summe 83,67 €“ under a list of amounts (long-run 15B)
            val lines = if (n.checklist) items.map { it.title } else body.lines()
            remember(lines, n.sum) { NoteSum.shown(n.sum, lines) }?.let { s ->
                val open = if (n.checklist && items.any { it.done }) NoteSum.of(items.filter { !it.done }.map { it.title }, always = true) else null
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).background(fg.copy(alpha = .08f), rs(12))
                    .clickable { com.multiapp.ui.copyText(ctx, com.multiapp.data.Tr.num(com.multiapp.data.Money.format(s.total)), "Summe") }.padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Summe", color = fg, fontWeight = FontWeight.Medium)
                        Text(com.multiapp.ui.anz(s.count, "Betrag") + (open?.let { " · offen " + NoteSum.text(it) } ?: ""), color = fg.copy(alpha = .7f), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(NoteSum.text(s), color = fg, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    if (linking) LinkPicker(com.multiapp.data.Links.End.note(n), onDismiss = { linking = false })
    if (lockDlg) {
        if (n.locked) ConfirmDialog("Sperre entfernen?", "Die Notiz ist dann ohne Passwort lesbar.", "Entfernen", { lockDlg = false }) {
            val c = current()
            kotlinx.coroutines.MainScope().launch {
                withContext(Dispatchers.IO) { NoteVault.awaitFiles(); NoteVault.openFiles(c) }
                NoteVault.forget(n.id); put(current().copy(passHash = null, cipher = null))
            }
        } else PasswordDialog("Passwort festlegen", confirm = true, onDismiss = { lockDlg = false }) { pw ->
            lockDlg = false
            // Not tied to this screen: the lock is applied even if the note is closed meanwhile.
            kotlinx.coroutines.MainScope().launch {
                withContext(Dispatchers.Default) { NoteVault.remember(n.id, pw) }
                put(current().copy(passHash = NoteVault.MARK, pinned = false))
                toast(ctx, "Notiz gesperrt")
            }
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
    if (folderDlg) com.multiapp.ui.ChoiceSheet("In Ordner verschieben",
        (listOf<String?>(null) + Store.folders).map { f -> com.multiapp.ui.Choice(f ?: "", f ?: "Kein Ordner", if (f == null) Icons.Rounded.Close else Icons.Rounded.FolderOpen) },
        selected = current().folder ?: "", onDismiss = { folderDlg = false },
        actions = listOf(com.multiapp.ui.ChoiceAction("Neuer Ordner …", Icons.Rounded.Add) { folderDlg = false; newFolderDlg = true })) { v ->
        put(current().copy(folder = v.ifEmpty { null }))
    }
    if (newFolderDlg) NameDialog("Neuer Ordner", "") { name ->
        newFolderDlg = false
        val t = name?.trim().orEmpty()
        if (t.isNotEmpty()) {
            if (t !in Store.folders) { Store.folders.add(t); Store.save() }
            put(current().copy(folder = t))
        }
    }
    when (remPick) {
        "date" -> DatePick(java.time.LocalDate.now(), { if (remDate == null) remPick = "" }) { remDate = it; remPick = "time" }
        "time" -> TimePick(java.time.LocalTime.now().plusHours(1).withMinute(0), { remPick = ""; remDate = null }) { time ->
            val at = (remDate ?: java.time.LocalDate.now()).atTime(time).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            Store.setNoteReminder(n, at)
            toast(ctx, "Erinnerung gesetzt")
            askNotif()
            remPick = ""; remDate = null
        }
    }
    fun remove() {
        if (!isEmpty(current())) put(current())
        deleted = true
        com.multiapp.data.Feel.tick(ctx)
        if (Store.deleteNote(n.id)) onTrashed(n.id)
        onClose()
    }
    // into the Papierkorb: as set in „Vor dem Löschen fragen“ (second check 22); without a Papierkorb always
    if (confirmDel) {
        if (Store.prefs.noteTrash && !com.multiapp.ui.DeleteAsk.needed(1)) androidx.compose.runtime.LaunchedEffect(Unit) { confirmDel = false; remove() }
        else ConfirmDialog("Notiz löschen?",
            if (Store.prefs.noteTrash) "„${n.displayTitle}“ kommt in den Papierkorb und bleibt dort 30 Tage." else "„${n.displayTitle}“ wird endgültig gelöscht.",
            onDismiss = { confirmDel = false }) { confirmDel = false; remove() }
    }
    viewPhoto?.let { p ->
        PhotoViewer(n.id, p, onClose = { viewPhoto = null },
            // features 8A: the photo's text below the note's text (or as checklist lines)
            onTakeText = {
                viewPhoto = null
                if (!readingText) photoScope.launch {
                    readingText = true
                    val t = withContext(Dispatchers.IO) { NoteExtras.read(ctx, current(), p) }
                    readingText = false
                    if (t.isNullOrBlank()) { toast(ctx, "Im Foto wurde kein Text gefunden"); return@launch }
                    if (n.checklist) items = items.filter { it.title.isNotBlank() } + t.lines().filter { it.isNotBlank() }.map { Step(it.trim()) }
                    else body = if (body.isBlank()) t else body.trimEnd() + "\n\n" + t
                    toast(ctx, "Text übernommen")
                }
            },
            // features 9B: circle, arrow, mark on the photo
            onMark = {
                viewPhoto = null
                photoScope.launch {
                    val b = withContext(Dispatchers.IO) { NotePhotos.load(n.id, p, 2048) }
                    if (b == null) toast(ctx, "Das Foto konnte nicht geöffnet werden.") else { markBitmap = b; markPhoto = p }
                }
            }) {
            viewPhoto = null
            put(current().copy(photos = current().photos - p))
            File(p).delete()
            toast(ctx, "Foto entfernt")
        }
    }
    if (readingText) androidx.compose.ui.window.Dialog(onDismissRequest = {}) {
        Surface(shape = rs(20)) {
            Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.CircularProgressIndicator(Modifier.size(24.dp)); Spacer(Modifier.width(16.dp)); Text("Text im Foto wird gelesen …")
            }
        }
    }
    if (editDrawing && n.drawing != null) {
        val d = remember(n.drawing) { com.multiapp.data.DrawData.fromJson(n.drawing) }
        DrawPad(title.ifBlank { "Zeichnung" }, d.strokes, d.ratio, onCancel = { editDrawing = false }) { strokes ->
            editDrawing = false
            val nd = d.copy(strokes = strokes)
            photoScope.launch {
                val path = withContext(Dispatchers.IO) { saveDrawingPicture(ctx, nd) }
                if (path == null) { toast(ctx, "Die Zeichnung konnte nicht gespeichert werden."); return@launch }
                val c = current()
                val old = c.photos.firstOrNull()
                put(c.copy(drawing = com.multiapp.data.DrawData.toJson(nd), photos = listOf(path) + c.photos.drop(1)))
                old?.let { File(it).delete() }
            }
        }
    }
    markPhoto?.let { p ->
        val b = markBitmap
        if (b != null) DrawPad("Foto markieren", emptyList(), 1f, photo = b, onCancel = { markPhoto = null; markBitmap = null }) { strokes ->
            markPhoto = null; markBitmap = null
            if (strokes.isEmpty()) return@DrawPad
            photoScope.launch {
                val path = withContext(Dispatchers.IO) { saveMarkedPhoto(ctx, b, strokes) }
                if (path == null) { toast(ctx, "Das Foto konnte nicht gespeichert werden."); return@launch }
                val c = current()
                put(c.copy(photos = c.photos.map { if (it == p) path else it }))
                File(p).delete()
                toast(ctx, "Foto markiert")
            }
        }
    }
    if (delMemo) ConfirmDialog("Sprachmemo löschen?", "Die Aufnahme wird gelöscht. Der erkannte Text bleibt in der Notiz.",
        onDismiss = { delMemo = false }) {
        delMemo = false
        val old = current().memo
        put(current().copy(memo = null))
        old?.let { File(it).delete() }
    }
    if (versions) VersionsSheet(n, onDismiss = { versions = false }) { v ->
        versions = false
        val c = current()
        NoteVersions.keep(ctx, c.copy(modified = System.currentTimeMillis()))
        undo.add(Triple(title, body, items))
        apply(Triple(v.title, v.body, v.items))
        put(c.copy(title = v.title, body = v.body, items = v.items, checklist = v.checklist))
        toast(ctx, "Version wiederhergestellt")
    }
}

@Composable
fun PasswordDialog(title: String, confirm: Boolean, onDismiss: () -> Unit, error: String? = null, onOk: (String) -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    // a wrong password shows right under the field (picked 6C), until you type again
    var shownError by remember(error) { mutableStateOf(error) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(a, { a = it; shownError = null }, label = { Text("Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    isError = shownError != null, supportingText = shownError?.let { e -> { Text(e) } })
                if (confirm) OutlinedTextField(b, { b = it }, label = { Text("Passwort bestätigen") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), isError = b.isNotEmpty() && a != b)
            }
        },
        confirmButton = { TextButton(enabled = a.isNotEmpty() && (!confirm || a == b), onClick = { onOk(a) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}


// from the bottom like every other picker (picked 2A): one tap on a row creates the note
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TemplatePicker(onDismiss: () -> Unit, onPick: (NoteTemplate) -> Unit) {
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = rs(28)) {
            Text("Aus Vorlage", style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp).semantics { heading() })
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 16.dp)) {
                val list = remember { com.multiapp.data.ByUse.sort(com.multiapp.data.ByUse.TPL, Templates.all()) { it.name } }
                list.filter { it in Templates.all() }.forEach { t ->
                    // own templates: long-press = menu with Löschen (no button on the row, picked 14A)
                    var tMenu by remember { mutableStateOf(false) }
                    Box {
                    Row(Modifier.fillMaxWidth().clip(rs(12)).combinedClickable(onLongClick = if (t.builtin) null else ({ tMenu = true })) {
                        com.multiapp.data.ByUse.count(com.multiapp.data.ByUse.TPL, t.name); onPick(t) }.heightIn(min = 52.dp).padding(vertical = 8.dp, horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (t.checklist) Icons.Rounded.Checklist else Icons.Rounded.Edit, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text(t.name, fontWeight = FontWeight.Medium)
                            val preview = if (t.checklist) t.items.take(4).joinToString(", ") else t.body.lineSequence().filter { it.isNotBlank() }.take(3).joinToString(" · ")
                            Text(preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                    DropdownMenu(tMenu, { tMenu = false }) {
                        DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Delete, null) }, text = { Text("Vorlage löschen") }, onClick = {
                            tMenu = false; Templates.delete(t)
                            com.multiapp.ui.Undo.show("Vorlage gelöscht") { Store.templates.add(t); Store.save() }
                        })
                    }
                    }
                }
                Text("Eigene Vorlagen: Notiz öffnen › ⋮ › Als Vorlage speichern", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp, top = 8.dp))
            }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VersionsSheet(n: Note, onDismiss: () -> Unit, onRestore: (Note) -> Unit) {
    val ctx = LocalContext.current
    val list = remember(n.id) { NoteVersions.of(ctx, n.id) }
    var preview by remember { mutableStateOf<NoteVersion?>(null) }
    val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("EEE, d. MMM yyyy, HH:mm", java.util.Locale.GERMAN) }
    fun whenOf(v: NoteVersion) = java.time.Instant.ofEpochMilli(v.time).atZone(java.time.ZoneId.systemDefault()).format(fmt)
    fun textOf(x: Note) = if (x.checklist) x.items.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.title } else x.body
    com.multiapp.ui.AppSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text("Frühere Versionen", style = MaterialTheme.typography.titleLarge)
            Text("Für jeden Tag mit Änderungen wird der letzte Stand aufbewahrt (bis zu 30).",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
            if (list.isEmpty()) com.multiapp.ui.EmptyState(androidx.compose.material.icons.Icons.Rounded.History, MaterialTheme.colorScheme.primary,
                "Noch keine früheren Versionen", "Sie entstehen, wenn du die Notiz an einem anderen Tag änderst.", size = com.multiapp.ui.EmptySize.SECTION)
            val p = preview
            if (p != null) {
                Text(whenOf(p), fontWeight = FontWeight.Bold)
                Text(p.note.title.ifBlank { "(ohne Titel)" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                Text(textOf(p.note), Modifier.padding(vertical = 8.dp).heightIn(max = 320.dp).verticalScroll(rememberScrollState()))
                com.multiapp.ui.DialogButtons(com.multiapp.ui.Act("Diese Version wiederherstellen") { onRestore(p.note) }, com.multiapp.ui.Act("Zurück") { preview = null })
            } else androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 480.dp)) {
                items(list) { v ->
                    Column(Modifier.fillMaxWidth().clickable { preview = v }.padding(vertical = 10.dp)) {
                        Text(whenOf(v), fontWeight = FontWeight.SemiBold)
                        Text(textOf(v.note).replace("\n", " ").take(90), maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** One note photo, loaded in the background (decrypted when the note is locked and open). */
@Composable
private fun NotePhoto(noteId: Long, path: String, maxSide: Int, modifier: Modifier) {
    val bmp by produceState<Bitmap?>(null, path) { value = withContext(Dispatchers.IO) { NotePhotos.load(noteId, path, maxSide) } }
    bmp?.let { Image(it.asImageBitmap(), null, modifier, contentScale = ContentScale.Crop) }
        ?: Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
}

/** A note photo over the whole screen: pinch to zoom, remove or close. */
@Composable
private fun PhotoViewer(noteId: Long, path: String, onClose: () -> Unit, onTakeText: () -> Unit = {}, onMark: () -> Unit = {}, onRemove: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val zoom = androidx.compose.foundation.gestures.rememberTransformableState { z, pan, _ ->
        scale = (scale * z).coerceIn(1f, 6f)
        offset = if (scale == 1f) androidx.compose.ui.geometry.Offset.Zero else offset + pan
    }
    val bmp by produceState<Bitmap?>(null, path) { value = withContext(Dispatchers.IO) { NotePhotos.load(noteId, path, 2560) } }
    androidx.compose.ui.window.Dialog(onClose, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            bmp?.let {
                Image(it.asImageBitmap(), "Foto", Modifier.fillMaxSize().transformable(zoom)
                    .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }, contentScale = ContentScale.Fit)
            }
            Row(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Schließen", tint = Color.White) }
            }
            // Teilen-like bar at the bottom: Text übernehmen (8A), Markieren (9B), Löschen
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = .6f)).navigationBarsPadding().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly) {
                @Composable fun Act(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
                    Column(Modifier.clip(rs(12)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(icon, null, tint = Color.White); Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Act(Icons.Rounded.TextFields, "Text übernehmen", onTakeText)
                Act(Icons.Rounded.Gesture, "Markieren", onMark)
                Act(Icons.Rounded.Delete, "Löschen") { confirm = true }
            }
        }
    }
    if (confirm) ConfirmDialog("Foto entfernen?", "Das Foto wird aus der Notiz gelöscht.", onDismiss = { confirm = false }) { confirm = false; onRemove() }
}


/** Suchen und Ersetzen in a text note, with word and character count. */
@Composable
private fun FindReplaceDialog(text: String, onDismiss: () -> Unit, onApply: (String) -> Unit) {
    var find by remember { mutableStateOf("") }
    var repl by remember { mutableStateOf("") }
    var case by remember { mutableStateOf(false) }
    val hits = remember(find, case, text) { if (find.isEmpty()) 0 else Regex(Regex.escape(find), if (case) emptySet() else setOf(RegexOption.IGNORE_CASE)).findAll(text).count() }
    val words = remember(text) { text.split(Regex("\\s+")).count { it.isNotBlank() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Suchen und Ersetzen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(find, { find = it }, label = { Text("Suchen") }, singleLine = true,
                    supportingText = { Text(if (find.isEmpty()) " " else if (hits == 1) "1 Treffer" else "$hits Treffer") })
                OutlinedTextField(repl, { repl = it }, label = { Text("Ersetzen durch") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(case, { case = it }); Text("Groß-/Kleinschreibung beachten")
                }
                Text("$words Wörter · ${text.length} Zeichen · ${text.count { !it.isWhitespace() }} ohne Leerzeichen",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = hits > 0, onClick = {
                onApply(Regex(Regex.escape(find), if (case) emptySet() else setOf(RegexOption.IGNORE_CASE)).replace(text, Regex.escapeReplacement(repl)))
            }) { Text("Alle ersetzen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Schließen") } },
    )
}
