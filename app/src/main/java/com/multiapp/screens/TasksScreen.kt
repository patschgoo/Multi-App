package com.multiapp.screens

import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Group
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import com.multiapp.ui.ThingSurface
import com.multiapp.ui.listCards
import com.multiapp.ui.thingOuter
import com.multiapp.ui.thingShape
import com.multiapp.ui.listMove
import com.multiapp.ui.appear
import com.multiapp.ui.anz

import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CreateNewFolder

import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow

import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.MoveDown
import androidx.compose.material.icons.rounded.MoveToInbox
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.foundation.combinedClickable

import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.RadioButton
import androidx.compose.material3.AlertDialog

import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Upgrade

import kotlinx.coroutines.launch
import com.multiapp.ui.rs
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.Repeat
import com.multiapp.data.Repeat

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.multiapp.data.Reminders
import com.multiapp.data.Step
import com.multiapp.data.Store
import com.multiapp.data.Task
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.DatePick
import com.multiapp.ui.Mod
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.RoundCheck
import com.multiapp.ui.TimePick
import com.multiapp.ui.de
import com.multiapp.ui.millisToDate
import com.multiapp.ui.millisToTime
import com.multiapp.ui.relDay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Check
import androidx.compose.ui.focus.focusRequester
import com.multiapp.ui.reorderArea
import com.multiapp.ui.reorderRow
import com.multiapp.ui.reorderHandle
import com.multiapp.ui.reorderViewport
import com.multiapp.ui.moved
import androidx.compose.foundation.horizontalScroll

private const val F_MYDAY = "Mein Tag"
private const val F_IMPORTANT = "Wichtig"
private const val F_PLANNED = "Geplant"
private const val F_ALL = "Alle"
private const val F_HABITS = "Gewohnheiten"
/** filter key of an own view (features 10C) */
private const val VIEW = "view:"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(nav: Nav, /** the own tile „Gewohnheiten“ (long run 4A): only the habits */ habitsOnly: Boolean = false) {
    // kept when the phone is rotated or the screen is recreated
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(if (habitsOnly) F_HABITS else F_MYDAY) }
    // „Aufgaben | Gewohnheiten“ on top (long run 4B); the list chosen before comes back with the first tab
    val tabs = !habitsOnly && Store.prefs.habitTabs
    var lastList by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(F_MYDAY) }
    if (filter != F_HABITS) lastList = filter
    var openId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Long?>(null) }
    var viewSheet by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var newList by remember { mutableStateOf(false) }
    var showDone by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var delList by remember { mutableStateOf<String?>(null) }
    var habitAsk by remember { mutableStateOf<List<com.multiapp.data.Habit>?>(null) }
    var listAsk by remember { mutableStateOf<String?>(null) }
    var listMenu by remember { mutableStateOf<String?>(null) }
    var shareList by remember { mutableStateOf<String?>(null) }
    var renameList by remember { mutableStateOf<String?>(null) }
    // list colour/emoji and groups (picked 5B)
    var styleList by remember { mutableStateOf<String?>(null) }
    // task lists from templates with dates (picked together 16C)
    var tplList by remember { mutableStateOf(false) }
    var saveTpl by remember { mutableStateOf<String?>(null) }
    var groupList by remember { mutableStateOf<String?>(null) }
    var linkList by remember { mutableStateOf<String?>(null) }
    var groupMenu by remember { mutableStateOf<String?>(null) }
    var renameGroup by remember { mutableStateOf<String?>(null) }
    var openGroups by remember { mutableStateOf(setOf<String>()) }
    var addMenu by remember { mutableStateOf(false) }
    var newGroup by remember { mutableStateOf(false) }

    var importText by remember { mutableStateOf<String?>(null) }
    var importDated by remember { mutableStateOf(false) }
    var foreign by remember { mutableStateOf(false) }
    if (foreign) ForeignImportDialog(onDismiss = { foreign = false })
    // picked 18B: Statistik per week, month and year
    var stats by remember { mutableStateOf(false) }
    var suggest by remember { mutableStateOf(false) }
    var trashView by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    /** Deleted in the details: show "Rückgängig" once back in the list. */
    var justDeleted by remember { mutableStateOf<Task?>(null) }
    LaunchedEffect(justDeleted) {
        val d = justDeleted ?: return@LaunchedEffect
        // the same „Rückgängig“ as every other delete (picked 9A)
        com.multiapp.ui.Undo.show("In den Papierkorb gelegt") { Store.restoreTask(d.id); Reminders.schedule(ctx, d) }
        justDeleted = null
    }
    // keyed on the action, so a reminder or widget tapped while Aufgaben is already open works too
    // a task opened from elsewhere (Kalender, Suche, a reminder): closing it returns there
    var leaveOnClose by remember { mutableStateOf(false) }
    var newHabit by remember { mutableStateOf(false) }
    LaunchedEffect(nav.pending) {
        if (habitsOnly) { if (nav.takeFor(Mod.GEWOHNHEITEN) == "new") newHabit = true; return@LaunchedEffect }
        val a = nav.takeFor(Mod.AUFGABEN) ?: return@LaunchedEffect
        if (a == "new") adding = true
        // the + of a list widget (features 1A): a new task in that list
        if (a?.startsWith("newin:") == true) { a.removePrefix("newin:").takeIf { it in TaskListMeta.all() }?.let { filter = it }; adding = true }
        if (a?.startsWith("import:") == true) importText = a.removePrefix("import:")
        // picked together 2A: lines of a note or a photo's text; dates in the lines become due dates
        if (a?.startsWith("convert:") == true) { importDated = true; importText = a.removePrefix("convert:") }
        if (a?.startsWith("open:") == true) { openId = a.removePrefix("open:").toLongOrNull(); leaveOnClose = true }
        if (a == "plan") { filter = F_MYDAY; suggest = true }
        if (a == "habits") filter = F_HABITS
        // a linked list (Zusammenspiel 14A)
        if (a?.startsWith("list:") == true) a.removePrefix("list:").takeIf { it in TaskListMeta.all() }?.let { filter = it }
    }

    openId?.let { id ->
        val t = Store.tasks.firstOrNull { it.id == id }
        if (t != null) {
            Box(Modifier.fillMaxSize().appear()) { TaskDetail(t, nav, onDeleted = { justDeleted = it }) { openId = null; if (leaveOnClose) { leaveOnClose = false; nav.back() } } }
            return
        }
    }

    // the tasks' own Papierkorb, shown like every bin (picked 4A–6A)
    if (trashView) { AllBin(if (filter == F_HABITS) BinKind.HABITS else BinKind.TASKS) { trashView = false }; return }

    // read as state: the lists move on at midnight and on coming back on a new day (picked 15A)
    val today = com.multiapp.ui.rememberToday().toEpochDay()
    // Search: words in the title or note, across all lists
    var find by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = find != null) { find = null }
    // long-press selects tasks: Wichtig, Teilen, Alle auswählen, Papierkorb on top; Erledigt, Datum, Liste, Mein Tag below
    var picked by remember { mutableStateOf(setOf<Long>()) }
    var pickDate by remember { mutableStateOf(false) }
    var pickList by remember { mutableStateOf(false) }
    BackHandler(enabled = picked.isNotEmpty()) { picked = emptySet() }
    BackHandler(enabled = HabitSel.on) { HabitSel.picked = emptySet() }
    LaunchedEffect(filter) { picked = emptySet(); HabitSel.picked = emptySet() }
    val words = find?.trim().orEmpty()
    val matches: (Task) -> Boolean = { t ->
        if (words.isNotEmpty()) t.title.contains(words, true) || t.note.contains(words, true) else when (filter) {
            F_MYDAY -> t.inMyDay || (t.due != null && t.due <= today)
            F_IMPORTANT -> t.important
            F_PLANNED -> t.due != null
            F_ALL -> true
            // @tag chips and own views (features 10C)
            else -> if (filter.startsWith("@")) filter.drop(1) in t.tags
                else if (filter.startsWith(VIEW)) com.multiapp.data.TaskMore.views.firstOrNull { it.name == filter.removePrefix(VIEW) }?.matches(t, today) == true
                else t.list == filter
        }
    }
    val sortMode = Store.prefs.taskSort[filter] ?: 0
    val open = Store.tasks.filter { !it.done && matches(it) }.sortedWith(when (sortMode) {
        1 -> compareBy<Task>({ it.due ?: Long.MAX_VALUE }, { it.created })
        2 -> compareBy<Task> { it.title.lowercase() }
        3 -> compareByDescending<Task> { it.created }
        4 -> compareBy<Task> { it.created }
        5 -> compareBy<Task>({ it.order ?: Long.MAX_VALUE }, { it.created })
        // features 10C: high first, then by due date
        6 -> compareBy<Task>({ -it.prio }, { it.due ?: Long.MAX_VALUE }, { it.created })
        else -> compareBy<Task>({ !it.important }, { it.due ?: Long.MAX_VALUE }, { it.created })
    })
    var sortMenu by remember { mutableStateOf(false) }
    // „Eigene Reihenfolge“: ⠿ mode to drag open tasks
    var arrangeTasks by remember { mutableStateOf(false) }
    val taskOrder = remember { com.multiapp.ui.ReorderState() }
    val taskListState = androidx.compose.foundation.lazy.rememberLazyListState()
    BackHandler(enabled = arrangeTasks) { arrangeTasks = false }
    LaunchedEffect(filter) { arrangeTasks = false }
    val done = Store.tasks.filter { it.done && matches(it) }.sortedByDescending { it.doneAt ?: 0 }
    val ownList = filter !in listOf(F_MYDAY, F_IMPORTANT, F_PLANNED, F_ALL, F_HABITS) && !filter.startsWith("@") && !filter.startsWith(VIEW)
    var newView by remember { mutableStateOf(false) }
    var viewMenu by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { com.multiapp.data.TaskMore.ensure(ctx) }
    val habits = filter == F_HABITS
    if (stats) StatsDialog(habits) { stats = false }
    var habitEdit by remember { mutableStateOf<com.multiapp.data.Habit?>(null) }
    LaunchedEffect(newHabit) { if (newHabit) { habitEdit = com.multiapp.data.Habit(name = ""); newHabit = false } }

    if (picked.isNotEmpty() && picked.any { id -> Store.tasks.none { it.id == id } }) picked = picked.filter { id -> Store.tasks.any { it.id == id } }.toSet()
    val pickedTasks = Store.tasks.filter { it.id in picked }
    val shownTasks = open + (if (showDone) done else emptyList())
    fun toggle(t: Task) { picked = if (t.id in picked) picked - t.id else picked + t.id }
    fun updAll(f: (Task) -> Task) { pickedTasks.forEach { val n = f(it); Store.upsertTask(n); Reminders.schedule(ctx, n) }; picked = emptySet() }

    Scaffold(
        bottomBar = {
            if (habits && HabitSel.on) {
                val hs = Store.habits.filter { it.id in HabitSel.picked }
                val allPaused = hs.isNotEmpty() && hs.all { it.paused }
                com.multiapp.ui.SelBar(listOf(
                    com.multiapp.ui.SelAction(if (allPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (allPaused) "Fortsetzen" else "Pausieren", key = "pause") {
                        hs.forEach { com.multiapp.data.Habits.upsert(ctx, it.withPause(!allPaused)) }; HabitSel.picked = emptySet()
                    },
                ), title = hs.singleOrNull()?.name ?: "${anz(hs.size, "Gewohnheit")}", kind = "habits")
            } else if (picked.isNotEmpty()) {
                val allDone = pickedTasks.all { it.done }
                val allDay = pickedTasks.all { it.inMyDay }
                com.multiapp.ui.SelBar(listOf(
                    com.multiapp.ui.SelAction(Icons.Rounded.TaskAlt, if (allDone) "Offen" else "Erledigt", key = "done") {
                        updAll { it.copy(done = !allDone, doneAt = System.currentTimeMillis()) }
                        if (!allDone) com.multiapp.data.Feel.tick(ctx)
                    },
                    com.multiapp.ui.SelAction(Icons.Rounded.Event, "Datum") { pickDate = true },
                    com.multiapp.ui.SelAction(Icons.Rounded.SwapVert, "Liste") { pickList = true },
                    com.multiapp.ui.SelAction(Icons.Rounded.LightMode, if (allDay) "Aus Mein Tag" else "Mein Tag", key = "myday") {
                        updAll { it.copy(myDay = if (allDay) null else today) }
                    },
                ), title = pickedTasks.singleOrNull()?.title ?: "${anz(pickedTasks.size, "Aufgabe")}", kind = "tasks")
            }
        },
        topBar = {
            if (habits && HabitSel.on) com.multiapp.ui.SelTopBar(
                HabitSel.picked.size, onClose = { HabitSel.picked = emptySet() },
                onSelectAll = { HabitSel.picked = Store.habits.map { it.id }.toSet() },
                onInvert = { HabitSel.picked = Store.habits.map { it.id }.toSet() - HabitSel.picked },
                // habits have no bin: ask first, then „Gelöscht · Rückgängig“ (p6 2A)
                onDelete = { habitAsk = Store.habits.filter { it.id in HabitSel.picked } },
            ) else if (picked.isNotEmpty()) com.multiapp.ui.SelTopBar(
                picked.size, onClose = { picked = emptySet() },
                fav = pickedTasks.isNotEmpty() && pickedTasks.all { it.important },
                favMixed = pickedTasks.any { it.important } && !pickedTasks.all { it.important },
                // tap: all important; again: none (picked 10A)
                onFav = { val all = pickedTasks.all { it.important }; updAll { it.copy(important = !all) } },
                onShare = {
                    val text = pickedTasks.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.title +
                        (it.dueDate?.let { d -> " (" + relDay(d) + ")" } ?: "") }
                    ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND)
                        .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), "Teilen"))
                },
                onSelectAll = { picked = shownTasks.map { it.id }.toSet() },
                onRange = { picked = com.multiapp.ui.fillRange(shownTasks.map { it.id }, picked) },
                onDelete = {
                    val gone = pickedTasks
                    gone.forEach { Reminders.cancel(ctx, it); Store.deleteTask(it.id) }
                    picked = emptySet()
                    com.multiapp.ui.Undo.show(if (gone.size == 1) "In den Papierkorb gelegt" else "${anz(gone.size, "Aufgabe")} in den Papierkorb gelegt") {
                        gone.forEach { Store.restoreTask(it.id); Reminders.schedule(ctx, it) }
                    }
                },
                menu = { close ->
                    DropdownMenuItem(text = { Text("Auswahl umkehren") }, leadingIcon = { Icon(Icons.Rounded.FlipToBack, null) },
                        onClick = { close(); picked = shownTasks.map { it.id }.filterNot { it in picked }.toSet() })
                    DropdownMenuItem(text = { Text("Datum entfernen") }, leadingIcon = { Icon(Icons.Rounded.EventBusy, null) },
                        onClick = { close(); updAll { it.copy(due = null) } })
                },
            ) else
            ModuleTopBar(if (habitsOnly) "Gewohnheiten" else "Aufgaben", nav, onBack = { if (find != null) find = null else nav.back() }) {
                if (find == null && !(habits && (tabs || habitsOnly))) IconButton(onClick = { find = "" }) { Icon(Icons.Rounded.Search, "Suchen") }
                if (filter == F_MYDAY) IconButton(onClick = { suggest = true }) {
                    Icon(Icons.Rounded.Lightbulb, "Vorschläge")
                }
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(menu, { menu = false }) {
                    com.multiapp.ui.MenuLine("Ansicht …", Icons.Rounded.GridView) { menu = false; viewSheet = true }
                    if (!habits) DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.FileOpen, null) }, text = { Text("Aus Text importieren") }, onClick = { menu = false; importText = "" })
                    if (!habits) DropdownMenuItem(text = { Text("Sortieren …") }, leadingIcon = { Icon(Icons.Rounded.SwapVert, null) }, onClick = { menu = false; sortMenu = true })
                    if (!habits) DropdownMenuItem(text = { Text("Eigene Ansicht …") }, leadingIcon = { Icon(Icons.Rounded.FilterList, null) }, onClick = { menu = false; newView = true })
                    if (!habits && open.isNotEmpty()) DropdownMenuItem(text = { Text("Liste als Text teilen") }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = {
                        menu = false
                        val txt = filter + "\n" + open.joinToString("\n") { "☐ " + it.title + (it.dueDate?.let { d -> " (" + relDay(d) + ")" } ?: "") } +
                            if (done.isNotEmpty()) "\n" + done.joinToString("\n") { "☑ " + it.title } else ""
                        runCatching { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(android.content.Intent.EXTRA_TEXT, txt), "Liste teilen")) }
                    })
                    // features 15A: the list on paper or as PDF, with boxes
                    if (!habits && (open.isNotEmpty() || done.isNotEmpty())) DropdownMenuItem(text = { Text("Drucken / als PDF") }, leadingIcon = { Icon(Icons.Rounded.Print, null) }, onClick = {
                        menu = false
                        if (!com.multiapp.data.PrintPages.print(ctx, com.multiapp.data.PrintPages.taskList(filter, open, done)))
                            com.multiapp.ui.toast(ctx, "Drucken ist auf diesem Gerät nicht möglich")
                    })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.BarChart, null) }, text = { Text("Statistik") }, onClick = { menu = false; stats = true })
                    DropdownMenuItem(text = { Text("Umzug von alten Apps") }, leadingIcon = { Icon(Icons.Rounded.MoveDown, null) }, onClick = { menu = false; com.multiapp.data.Switching.start(ctx) })
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.MoveToInbox, null) }, text = { Text("Aus anderer App übernehmen …") }, onClick = { menu = false; foreign = true })
                    // all finished tasks shown here at once into the Papierkorb, with "Rückgängig"
                    if (done.isNotEmpty())
                        DropdownMenuItem(text = { Text("Erledigte aufräumen (${done.size})") },
                            leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null) }, onClick = {
                                menu = false
                                val gone = done.toList()
                                gone.forEach { Store.deleteTask(it.id) }
                                com.multiapp.ui.Undo.show(if (gone.size == 1) "In den Papierkorb gelegt" else "${gone.size} erledigte Aufgaben in den Papierkorb gelegt") {
                                    gone.forEach { Store.restoreTask(it.id) }
                                }
                            })
                    DropdownMenuItem(text = { Text(binLabel(if (habits) BinKind.HABITS else BinKind.TASKS)) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; trashView = true })
                    HelpMenuItem(com.multiapp.ui.Mod.AUFGABEN) { menu = false }
                }
            }
        },
        floatingActionButton = {
            if (picked.isNotEmpty() || (habits && HabitSel.on)) Unit
            else if (habits) com.multiapp.ui.AddFab("Gewohnheit", { habitEdit = com.multiapp.data.Habit(name = "") })
            else com.multiapp.ui.AddFab("Aufgabe", { adding = true })
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            find?.let { q ->
                com.multiapp.ui.SearchField(q, { find = it }, "In allen Listen suchen", onClose = { find = null })
            }
            if (tabs) {
                val hOpen = com.multiapp.data.Habits.openToday()
                com.multiapp.ui.FitTabs(listOf("Aufgaben", if (hOpen > 0) "$F_HABITS · $hOpen" else F_HABITS), if (habits) 1 else 0) {
                    if (it == 1) { find = null; filter = F_HABITS } else if (habits) filter = lastList
                }
            }
            if (!(habits && (tabs || habitsOnly))) {
            // the four smart lists as equal tiles with their counts, own lists in one chip row below
            val openCount: (String) -> Int = { f ->
                Store.tasks.count { t -> !t.done && when (f) {
                    F_MYDAY -> t.inMyDay || (t.due != null && t.due <= today)
                    F_IMPORTANT -> t.important
                    F_PLANNED -> t.due != null
                    F_ALL -> true
                    else -> t.list == f
                } }
            }
            val listFit = com.multiapp.ui.rememberFitGroup()
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple(F_MYDAY, Icons.Rounded.LightMode, Color(0xFFE0B400)), Triple(F_IMPORTANT, Icons.Rounded.Star, Color(0xFFE05A8A)),
                    Triple(F_PLANNED, Icons.Rounded.Event, Color(0xFFE5534B)), Triple(F_ALL, Icons.AutoMirrored.Rounded.List, Color(0xFF6C8CFF))).forEach { (n, ic, c) ->
                    val on = filter == n
                    Surface(onClick = { filter = n }, shape = rs(16), modifier = Modifier.weight(1f),
                        color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = if (on) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null) {
                        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(ic, null, Modifier.size(20.dp), tint = if (on) MaterialTheme.colorScheme.onSecondaryContainer else c)
                                Spacer(Modifier.weight(1f))
                                Text("${openCount(n)}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                            }
                            com.multiapp.ui.FitText(n, style = MaterialTheme.typography.labelMedium, textAlign = null,
                                color = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp), group = listFit)
                        }
                    }
                }
            }
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!tabs) item {
                    val hOpen = com.multiapp.data.Habits.openToday()
                    FilterChip(habits, { filter = F_HABITS }, label = { Text(if (hOpen > 0) "$F_HABITS · $hOpen" else F_HABITS) },
                        leadingIcon = { Icon(Icons.Rounded.LocalFireDepartment, null, Modifier.size(18.dp)) })
                }
                // lists without a group, then each group as a folder chip that opens its lists (picked 5B)
                TaskListMeta.grouped().forEach { (g, lists) ->
                    val open = g == null || g in openGroups || filter in lists
                    if (g != null) item(key = "g:$g") {
                        val gc = lists.sumOf { openCount(it) }
                        ListChip(false, if (gc > 0) "$g · $gc" else g, null, folder = true, open = open,
                            onLong = { groupMenu = g },
                            menu = {
                                DropdownMenu(groupMenu == g, { groupMenu = null }) {
                                    DropdownMenuItem(text = { Text("Gruppe umbenennen") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { groupMenu = null; renameGroup = g })
                                    DropdownMenuItem(text = { Text("Gruppe auflösen") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = {
                                        groupMenu = null
                                        val before = Store.prefs
                                        TaskListMeta.dissolve(g)
                                        com.multiapp.ui.Undo.show("Gruppe „$g“ aufgelöst") { setPrefs(Store.prefs.copy(taskGroups = before.taskGroups, listGroup = before.listGroup)) }
                                    })
                                }
                            }) { openGroups = if (g in openGroups) openGroups - g else openGroups + g }
                    }
                    if (open) items(lists, key = { "l:$it" }) { n ->
                        val c = openCount(n)
                        val lbl = TaskListMeta.label(n)
                        // long-press a list: Umbenennen, Farbe und Symbol, In Gruppe, Liste löschen
                        ListChip(filter == n, if (c > 0) "$lbl · $c" else lbl, TaskListMeta.color(n),
                            onLong = { listMenu = n },
                            menu = {
                                DropdownMenu(listMenu == n, { listMenu = null }) {
                                    if (n != Task.DEFAULT_LIST) DropdownMenuItem(text = { Text("Umbenennen") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { listMenu = null; renameList = n })
                                    DropdownMenuItem(text = { Text("Farbe und Symbol …") }, leadingIcon = { Icon(Icons.Rounded.Palette, null) }, onClick = { listMenu = null; styleList = n })
                                    DropdownMenuItem(text = { Text("In Gruppe …") }, leadingIcon = { Icon(Icons.Rounded.Folder, null) }, onClick = { listMenu = null; groupList = n })
                                    DropdownMenuItem(text = { Text(if (com.multiapp.data.Sync.shared(n) == null) "Liste teilen …" else "Geteilt mit …") }, leadingIcon = { Icon(Icons.Rounded.Group, null) }, onClick = { listMenu = null; shareList = n })
                                    DropdownMenuItem(text = { Text("Als Vorlage speichern") }, leadingIcon = { Icon(Icons.Rounded.BookmarkAdd, null) }, onClick = { listMenu = null; saveTpl = n })
                                    DropdownMenuItem(text = { Text("Verknüpfungen …") }, leadingIcon = { Icon(Icons.Rounded.Link, null) }, onClick = { listMenu = null; linkList = n })
                                    if (n != Task.DEFAULT_LIST) DropdownMenuItem(text = { Text("Liste löschen") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { listMenu = null; listAsk = n })
                                }
                            }) { filter = n }
                    }
                }
                item {
                    com.multiapp.ui.LongChip(false, "Liste", leading = Icons.Rounded.Add, onLong = { addMenu = true }, menu = {
                        DropdownMenu(addMenu, { addMenu = false }) {
                            DropdownMenuItem(text = { Text("Neue Liste") }, leadingIcon = { Icon(Icons.Rounded.Add, null) }, onClick = { addMenu = false; newList = true })
                            DropdownMenuItem(text = { Text("Neue Gruppe") }, leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, null) }, onClick = { addMenu = false; newGroup = true })
                            DropdownMenuItem(text = { Text("Liste aus Vorlage …") }, leadingIcon = { Icon(Icons.Rounded.Bookmarks, null) }, onClick = { addMenu = false; tplList = true })
                        }
                    }) { newList = true }
                }
            }
            // @tags and own views (features 10C): one more row, only when there are some
            val tagList = com.multiapp.data.TaskTags.all()
            val views = com.multiapp.data.TaskMore.views
            if (!habits && com.multiapp.data.TaskMore.tagChips && (tagList.isNotEmpty() || views.isNotEmpty())) {
                LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    items(views, key = { "v:" + it.name }) { v ->
                        val key = VIEW + v.name
                        val c = Store.tasks.count { !it.done && v.matches(it, today) }
                        com.multiapp.ui.LongChip(filter == key, if (c > 0) "${v.name} · $c" else v.name, leading = Icons.Rounded.FilterList,
                            onLong = { viewMenu = v.name }, menu = {
                                DropdownMenu(viewMenu == v.name, { viewMenu = null }) {
                                    DropdownMenuItem(text = { Text("Ansicht löschen") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = {
                                        viewMenu = null
                                        com.multiapp.data.TaskMore.removeView(v.name)
                                        if (filter == key) filter = F_MYDAY
                                        com.multiapp.ui.Undo.show("Ansicht „${v.name}“ gelöscht") { com.multiapp.data.TaskMore.addView(v) }
                                    })
                                }
                            }) { filter = key }
                    }
                    items(tagList, key = { "t:$it" }) { tg ->
                        val key = "@$tg"
                        val c = Store.tasks.count { !it.done && tg in it.tags }
                        FilterChip(filter == key, { filter = if (filter == key) F_ALL else key }, label = { Text(if (c > 0) "@$tg · $c" else "@$tg") })
                    }
                    item {
                        com.multiapp.ui.LongChip(false, "Ansicht", leading = Icons.Rounded.Add, onLong = { newView = true }) { newView = true }
                    }
                }
            }
            }
            if (habits) HabitsPane(Modifier.weight(1f)) { habitEdit = it }
            else PinchRows(com.multiapp.data.RowArea.TASKS, Modifier.weight(1f), on = !arrangeTasks) {
            LazyColumn(Modifier.fillMaxSize().reorderViewport(taskOrder), state = taskListState, contentPadding = PaddingValues(bottom = 96.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(filter.removePrefix(VIEW), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                        if (sortMode == 5 && open.size > 1 && picked.isEmpty())
                            Text(if (arrangeTasks) "Fertig" else "Reihenfolge ändern", Modifier.clickable { arrangeTasks = !arrangeTasks }.padding(horizontal = 8.dp),
                                color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        else Text("${open.size} offen", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
                // long-run 14B: who else is in this list
                if (com.multiapp.data.Sync.shared(filter) != null) item { SharedLine(filter, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { shareList = filter } }
                // picked look 8A: a button with the same word as „+ Aufgabe“; a search without hits offers „Überall suchen“
                if (open.isEmpty()) item {
                    if (words.isNotEmpty()) { if (done.isEmpty()) com.multiapp.ui.EmptyState(Icons.Rounded.SearchOff, MaterialTheme.colorScheme.primary, "Nichts gefunden für „$words“",
                        "Gesucht wird in Titel und Notiz aller Listen.", size = com.multiapp.ui.EmptySize.SEARCH, onSearchAll = com.multiapp.ui.searchAllFor(words)) }
                    else if (filter == F_MYDAY) com.multiapp.ui.EmptyState(Icons.Rounded.LightMode, Color(0xFFE0B400), "Dein Tag ist noch frei",
                        "Leg eine Aufgabe an oder hol dir Aufgaben mit der Glühbirne oben aus deinen Listen.", action = "+ Aufgabe", onAction = { adding = true })
                    else com.multiapp.ui.EmptyState(Icons.Rounded.TaskAlt, MaterialTheme.colorScheme.primary, "Alles erledigt",
                        if (done.isEmpty()) "Hier ist noch nichts. Leg deine erste Aufgabe an." else "Keine offenen Aufgaben in „$filter“.",
                        action = "+ Aufgabe", onAction = { adding = true })
                }
                if (arrangeTasks && sortMode == 5) item {
                    // drag on the ⠿ handle (the rest scrolls); the order is kept per task (also in the backup)
                    Column(Modifier.reorderArea(taskOrder, true, taskListState) { from, to -> Store.setTaskOrder(open.map { it.id }.moved(from, to)) }) {
                        open.forEachIndexed { i, t ->
                            Row(Modifier.fillMaxWidth().reorderRow(taskOrder, i, open.size)
                                .background(if (taskOrder.dragging == i) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                                .padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(t.title, Modifier.weight(1f).padding(start = 12.dp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Icon(Icons.Rounded.DragIndicator, "Verschieben", Modifier.reorderHandle(taskOrder, i).padding(8.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else items(open, key = { it.id }) { t -> TaskRow(t, filter, t.id in picked, picked.isNotEmpty(), { toggle(t) }, Modifier.listMove(this)) { if (picked.isNotEmpty()) toggle(t) else openId = t.id } }
                if (done.isNotEmpty() && !arrangeTasks) {
                    item {
                        Row(Modifier.fillMaxWidth().clickable { showDone = !showDone }.padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (showDone) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                            Text("Erledigt (${done.size})", Modifier.padding(start = 8.dp).semantics { heading() }, fontWeight = FontWeight.Medium)
                        }
                    }
                    if (showDone) items(done, key = { it.id }) { t -> TaskRow(t, filter, t.id in picked, picked.isNotEmpty(), { toggle(t) }, Modifier.listMove(this)) { if (picked.isNotEmpty()) toggle(t) else openId = t.id } }
                }
            }
            }
        }
    }

    if (viewSheet) {
        if (habits) ViewSheet({ viewSheet = false }, "Auch mit zwei Fingern: zusammen für zwei pro Reihe, auseinander für eine.") {
            Label("Gewohnheiten pro Reihe")
            ChoiceRow(listOf("1", "2"), if (Store.prefs.views.habitsTwo) 1 else 0) { n -> setViews { copy(habitsTwo = n == 1) } }
        } else RowSheet(com.multiapp.data.RowArea.TASKS) { viewSheet = false }
    }
    if (adding) QuickAddTask(filter) { adding = false }
    if (pickDate) com.multiapp.ui.DatePick(pickedTasks.firstOrNull()?.dueDate, { pickDate = false }) { d ->
        pickDate = false; updAll { it.copy(due = d.toEpochDay()) }
    }
    if (pickList) {
        // one choice sheet (picked 5A): the list the selected tasks are in is ticked
        val now = pickedTasks.map { it.list }.distinct().singleOrNull()
        com.multiapp.ui.ChoiceSheet("In Liste verschieben",
            TaskListMeta.grouped().flatMap { (g, lists) -> lists.mapIndexed { i, l ->
                com.multiapp.ui.Choice(l, TaskListMeta.label(l), Icons.Rounded.Checklist, header = if (i == 0) g else null) } },
            now, onDismiss = { pickList = false }) { l -> updAll { it.copy(list = l) } }
    }
    if (sortMenu) com.multiapp.ui.ChoiceSheet("„$filter“ sortieren",
        listOf("Wichtige, dann nach Fälligkeit" to Icons.Rounded.Star, "Nach Fälligkeit" to Icons.Rounded.Event, "Alphabetisch" to Icons.Rounded.SortByAlpha,
            "Neueste zuerst" to Icons.Rounded.ArrowDownward, "Älteste zuerst" to Icons.Rounded.ArrowUpward, "Eigene Reihenfolge" to Icons.Rounded.DragIndicator,
            "Nach Priorität" to Icons.Rounded.Flag)
            .mapIndexed { i, (l, ic) -> com.multiapp.ui.Choice(i, l, ic) },
        sortMode, onDismiss = { sortMenu = false }) { i ->
        Store.prefs = Store.prefs.copy(taskSort = Store.prefs.taskSort + (filter to i)); Store.save()
    }
    habitEdit?.let { h -> HabitDialog(h) { habitEdit = null } }
    if (newView) NewTaskViewDialog(filter.takeIf { it.startsWith("@") }?.drop(1), onDismiss = { newView = false }) { v ->
        newView = false; com.multiapp.data.TaskMore.addView(v); filter = VIEW + v.name
    }
    if (suggest) SuggestSheet { suggest = false }
    if (newList) NameDialog("Neue Liste", "") { name ->
        newList = false
        // compared trimmed: „Einkauf “ is the same list as „Einkauf“ (no second chip with the same key)
        val n = name?.trim()
        if (!n.isNullOrBlank() && n !in Store.taskLists && n != Task.DEFAULT_LIST) {
            Store.taskLists.add(n); Store.save(); filter = n
        } else if (!n.isNullOrBlank() && n in Store.taskLists) filter = n
    }
    importText?.let { t ->
        TaskImportDialog(t, if (ownList) filter else Task.DEFAULT_LIST, dates = importDated, onDismiss = { importText = null; importDated = false }) { l -> importText = null; importDated = false; filter = l }
    }
    habitAsk?.let { gone ->
        com.multiapp.ui.ConfirmDialog(if (gone.size == 1) "Gewohnheit löschen?" else "${anz(gone.size, "Gewohnheit")} löschen?",
            (if (gone.size == 1) "„${gone[0].name}“ und alle abgehakten Tage werden" else "Sie und alle abgehakten Tage werden") +
                " gelöscht. Für Gewohnheiten gibt es keinen Papierkorb.", onDismiss = { habitAsk = null }) {
            habitAsk = null
            HabitSel.picked = emptySet()
            deleteHabits(ctx, gone)
        }
    }
    // deleting a list asks first (p6 2A); its tasks go to „Zuletzt gelöscht“, „Rückgängig“ brings everything back
    listAsk?.let { l ->
        val n = Store.tasks.count { it.list == l }
        com.multiapp.ui.ConfirmDialog("Liste „$l“ löschen?",
            if (n == 0) "Die Liste ist leer." else if (n == 1) "Die Liste und ihre Aufgabe werden gelöscht." else "Die Liste und ihre ${anz(n, "Aufgabe")} werden gelöscht.",
            onDismiss = { listAsk = null }) { listAsk = null; delList = l }
    }
    delList?.let { l ->
        LaunchedEffect(l) {
            delList = null
            val gone = Store.tasks.filter { it.list == l }
            // a shared list ends only here; the others keep theirs
            com.multiapp.data.Sync.listGone(ctx, l)
            val at = Store.taskLists.indexOf(l)
            gone.forEach { Reminders.cancel(ctx, it); Store.deleteTask(it.id) }
            Store.taskLists.remove(l)
            Store.save()
            if (filter == l) filter = F_MYDAY
            com.multiapp.ui.Undo.show("Liste „$l“ gelöscht") {
                if (l !in Store.taskLists) Store.taskLists.add(at.coerceIn(0, Store.taskLists.size), l)
                gone.forEach { Store.restoreTask(it.id) }
                Store.save()
            }
        }
    }
    renameList?.let { old ->
        NameDialog("Liste umbenennen", old) { name ->
            renameList = null
            val n = name?.trim()
            if (!n.isNullOrBlank() && n != old && n !in Store.taskLists && n != Task.DEFAULT_LIST) {
                Store.tasks.filter { it.list == old }.forEach { Store.upsertTask(it.copy(list = n)) }
                val i = Store.taskLists.indexOf(old); if (i >= 0) Store.taskLists[i] = n
                TaskListMeta.rename(old, n)
                com.multiapp.data.Sync.listRenamed(ctx, old, n)
                com.multiapp.data.Links.rekey(ctx, com.multiapp.data.Links.Kind.LIST, old, n, n)
                Store.save(); if (filter == old) filter = n
            }
        }
    }
    styleList?.let { l -> ListStyleDialog(l) { styleList = null } }
    if (tplList) ListFromTemplateDialog(onDismiss = { tplList = false }) { name -> filter = name }
    saveTpl?.let { l -> SaveListTemplateDialog(l) { saveTpl = null } }
    shareList?.let { l -> ShareListDialog(l) { shareList = null } }
    groupList?.let { l -> ListGroupDialog(l) { groupList = null } }
    linkList?.let { l -> LinksSheet(com.multiapp.data.Links.End.list(l), nav) { linkList = null } }
    renameGroup?.let { old ->
        NameDialog("Gruppe umbenennen", old) { name ->
            renameGroup = null
            val n = name?.trim()
            if (!n.isNullOrBlank() && n != old) TaskListMeta.renameGroup(old, n)
        }
    }
    if (newGroup) NameDialog("Neue Gruppe", "") { name ->
        newGroup = false
        val n = name?.trim()
        if (!n.isNullOrBlank() && n !in Store.prefs.taskGroups) {
            setPrefs(Store.prefs.copy(taskGroups = Store.prefs.taskGroups + n)); openGroups = openGroups + n
            com.multiapp.ui.toast(ctx, "Halte eine Liste gedrückt › In Gruppe …, um sie hineinzulegen")
        }
    }
}

/** What a swipe does on a task row (Einstellungen › Aufgaben, picked 11C). */
val SWIPE_ACTIONS = listOf("done" to "Erledigt", "important" to "Wichtig", "myday" to "Mein Tag", "trash" to "Papierkorb", "none" to "Nichts")

private fun swipeIcon(a: String) = when (a) {
    "done" -> Icons.Rounded.TaskAlt; "important" -> Icons.Rounded.Star; "myday" -> Icons.Rounded.LightMode; else -> Icons.Rounded.Delete
}

private fun swipeStatus(a: String) = when (a) {
    "done" -> com.multiapp.ui.Status.GUT; "important" -> com.multiapp.ui.Status.ACHTUNG; "myday" -> com.multiapp.ui.Status.INFO; else -> com.multiapp.ui.Status.FEHLER
}

/** Runs a swipe action on [t]; deleting shows „Rückgängig“. */
private fun swipeDo(ctx: android.content.Context, a: String, t: Task) {
    when (a) {
        "done" -> {
            val n = t.copy(done = !t.done, doneAt = System.currentTimeMillis())
            Store.upsertTask(n); Reminders.schedule(ctx, n)
            if (n.done) com.multiapp.data.Feel.tick(ctx)
        }
        "important" -> Store.upsertTask(t.copy(important = !t.important))
        "myday" -> Store.upsertTask(t.copy(myDay = if (t.inMyDay) null else LocalDate.now().toEpochDay()))
        "trash" -> {
            Reminders.cancel(ctx, t); Store.deleteTask(t.id)
            com.multiapp.ui.Undo.show("In den Papierkorb gelegt") { Store.restoreTask(t.id); Reminders.schedule(ctx, t) }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TaskRow(t: Task, filter: String, selected: Boolean, selecting: Boolean, onLong: () -> Unit, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    val right = Store.prefs.taskSwipeRight
    val left = Store.prefs.taskSwipeLeft
    // ticked: the title strikes through first (200 ms), then the task moves to "Erledigt"
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var ticking by remember(t.id) { mutableStateOf(false) }
    val shownDone = t.done || ticking
    val strike by androidx.compose.animation.core.animateFloatAsState(if (shownDone) 1f else 0f,
        com.multiapp.ui.motionSpec(200), label = "strike")
    fun toggle() {
        val n = t.copy(done = !t.done, doneAt = System.currentTimeMillis())
        fun commit() {
            Store.upsertTask(n); Reminders.schedule(ctx, n)
            if (n.done) { com.multiapp.data.Feel.tick(ctx); if (Store.tasks.none { !it.done && it.list == n.list }) com.multiapp.data.Feel.celebrate() }
        }
        val wait = com.multiapp.ui.Motion.ms(ctx, 200)
        if (n.done && wait > 0) { ticking = true; scope.launch { kotlinx.coroutines.delay(wait.toLong()); ticking = false; commit() } } else commit()
    }
    val due = t.dueDate?.let { if (t.overdue) "überfällig, ${relDay(it)}" else "fällig ${relDay(it)}" }
    val spoken = listOfNotNull(t.plainTitle, if (t.done) "erledigt" else "nicht erledigt", if (t.important) "wichtig" else null,
        PRIO_NAMES.getOrNull(t.prio)?.takeIf { t.prio > 0 }?.let { "Priorität $it" }, t.tags.takeIf { it.isNotEmpty() }?.joinToString(" ") { "@$it" }, due,
        t.reminder?.let { "Erinnerung ${millisToTime(it).de()}" }, if (filter != t.list) "Liste ${t.list}" else null).joinToString(", ")
    com.multiapp.ui.SwipeRow(
        toRight = !selecting && right != "none", toLeft = !selecting && left != "none",
        onSwipe = { r -> swipeDo(ctx, if (r) right else left, t) },
        modifier = modifier.thingOuter(),
        behind = { toRight, armed ->
            val a = if (toRight) right else left
            // grey until the finger is far enough, then in the colour of the action
            val on = if (armed) swipeStatus(a).on() else MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                Modifier.fillMaxSize().clip(thingShape()).background(if (armed) swipeStatus(a).bg() else MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 20.dp),
                horizontalArrangement = if (toRight) Arrangement.Start else Arrangement.End, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(swipeIcon(a), null, tint = on)
                Text(SWIPE_ACTIONS.firstOrNull { it.first == a }?.second.orEmpty(), color = on, fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = 8.dp))
            }
        },
    ) {
    val look = rowLook(com.multiapp.data.RowArea.TASKS)
    ThingSurface(
        selected, min = look.min(56),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else if (listCards()) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.background,
        modifier = Modifier.combinedClickable(onClick = onOpen, onLongClick = onLong)
            // TalkBack reads the row as one ("Milch kaufen, nicht erledigt, fällig morgen") and offers the actions
            .clearAndSetSemantics {
                contentDescription = spoken
                onClick("Öffnen") { onOpen(); true }
                onLongClick("Auswählen") { onLong(); true }
                customActions = listOf(
                    CustomAccessibilityAction(if (t.done) "Nicht erledigt" else "Erledigt") { toggle(); true },
                    CustomAccessibilityAction(if (t.important) "Nicht mehr wichtig" else "Wichtig") { swipeDo(ctx, "important", t); true },
                    CustomAccessibilityAction("Verschieben …") { onLong(); true },
                    CustomAccessibilityAction("In den Papierkorb") { swipeDo(ctx, "trash", t); true },
                )
            },
    ) {
        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            PrioCheck(shownDone, t.prio, look.icon(24).coerceIn(20.dp, 30.dp)) { toggle() }
            Column(Modifier.weight(1f).padding(vertical = look.pad(10), horizontal = 0.dp).padding(end = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Wichtig: a small yellow star before the title, also while selecting (picked 9A; no star button on the row, 14A)
                    if (t.important) Icon(Icons.Rounded.Star, "Wichtig", Modifier.padding(end = 4.dp).size(17.dp), tint = Color(0xFFF6C344))
                    val lineColor = MaterialTheme.colorScheme.outline
                    Text(t.plainTitle, style = look.title, maxLines = if (look.compact) 1 else Int.MAX_VALUE, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textDecoration = if (t.done && strike >= .999f) TextDecoration.LineThrough else null,
                        color = if (shownDone) MaterialTheme.colorScheme.outline else Color.Unspecified,
                        modifier = Modifier.drawWithContent {
                            drawContent()
                            // the strike line grows from left to right while the tick happens
                            if (strike > 0.001f && !(t.done && strike >= .999f)) drawLine(lineColor,
                                androidx.compose.ui.geometry.Offset(0f, size.height / 2), androidx.compose.ui.geometry.Offset(size.width * strike, size.height / 2), 1.5.dp.toPx())
                        })
                }
                val parts = buildList {
                    if (filter != t.list) add(t.list)
                    if (t.steps.isNotEmpty()) add("${t.steps.count { it.done }} von ${t.steps.size}")
                    t.dueDate?.let { add(if (t.overdue) "Überfällig, ${relDay(it)}" else relDay(it)) }
                    t.reminder?.let { add("Erinnerung ${millisToTime(it).de()}") }
                    com.multiapp.data.RepeatRule.labelOf(t.repeat)?.let { add(it) }
                    com.multiapp.data.Sync.lastBy(t.list, t.id)?.let { (who, at) -> add("von $who · ${agoShort(at)}") }
                }
                // @tags as small chips under the title (features 10C)
                if (t.tags.isNotEmpty() && !look.compact) Row(Modifier.padding(top = 2.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    t.tags.take(4).forEach { tg -> TagPill(tg) }
                }
                if (parts.isNotEmpty() && !look.compact) Row(verticalAlignment = Alignment.CenterVertically) {
                    if (t.steps.isNotEmpty()) Icon(Icons.Rounded.AccountTree, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                        color = if (t.overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 3.dp))
                }
            }
            // Kompakt: only when it is due, at the end of the line
            if (look.compact) t.dueDate?.let { Text(relDay(it), Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodySmall, maxLines = 1, softWrap = false,
                color = if (t.overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant) }
            if (selecting) com.multiapp.ui.SelCircle(selected, Modifier.padding(if (look.compact) 6.dp else 12.dp))
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickAddTask(filter: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var title by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var myDay by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(filter == F_MYDAY) }
    var important by remember { mutableStateOf(filter == F_IMPORTANT) }
    var due by remember { mutableStateOf<LocalDate?>(if (filter == F_PLANNED) LocalDate.now() else null) }
    val baseList = if (filter in Store.taskLists || filter == Task.DEFAULT_LIST) filter else Task.DEFAULT_LIST
    var pickDate by remember { mutableStateOf(false) }
    // features 10C: priority chip, and the @tag of the tag chip that is open
    var prio by remember { mutableStateOf(0) }
    val tagOfView = filter.takeIf { it.startsWith("@") }?.drop(1)
    fun withTag(s: String) = if (tagOfView != null && tagOfView !in com.multiapp.data.TaskTags.of(s)) "$s @$tagOfView" else s
    val mode = Store.prefs.dateParse
    /** words the user wants to keep as typed (tapped ✕ on a chip) */
    var keepWords by remember { mutableStateOf(false) }
    /** "only suggest" mode: the suggestion was accepted */
    var accepted by remember { mutableStateOf(false) }
    val parsed = remember(title) { com.multiapp.data.DateParse.parse(title, listOf(Task.DEFAULT_LIST) + Store.taskLists) }
    LaunchedEffect(title) { if (!parsed.found) { keepWords = false; accepted = false } }
    val use = parsed.found && !keepWords && (mode == 1 || (mode == 2 && accepted))
    fun add() {
        if (title.isBlank()) return
        // several lines pasted at once: every line becomes a task
        val lines = title.lines().map { it.trim().trimStart('-', '*', '•', '–').trim() }.filter { it.isNotBlank() }
        if (lines.size > 1) {
            lines.forEach { l -> Store.upsertTask(Task(title = withTag(l), list = baseList, important = important,
                myDay = if (myDay) LocalDate.now().toEpochDay() else null, due = due?.toEpochDay(), prio = prio)) }
            com.multiapp.ui.toast(ctx, "${anz(lines.size, "Aufgabe")} angelegt")
            title = ""; keepWords = false; accepted = false
            return
        }
        val p = if (use) parsed else null
        val list = p?.list ?: baseList
        if (p?.list != null && p.list != Task.DEFAULT_LIST && p.list !in Store.taskLists) { Store.taskLists.add(p.list); Store.save() }
        val d = p?.date ?: due
        val rem = p?.time?.let { (d ?: LocalDate.now()).atTime(it).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
        val t = Task(title = withTag((p?.title ?: title).trim()), list = list, important = important || p?.important == true,
            myDay = if (myDay) LocalDate.now().toEpochDay() else null, due = d?.toEpochDay(), reminder = rem, prio = prio, repeat = p?.repeat)
        Store.upsertTask(t)
        if (rem != null) Reminders.schedule(ctx, t)
        title = ""; keepWords = false; accepted = false
    }
    val hiColor = MaterialTheme.colorScheme.secondaryContainer
    val hiText = MaterialTheme.colorScheme.onSecondaryContainer
    val tagColor = MaterialTheme.colorScheme.primary
    val visual = remember(parsed, use, hiColor, tagColor) {
        androidx.compose.ui.text.input.VisualTransformation { t ->
            val b = androidx.compose.ui.text.AnnotatedString.Builder(t.text)
            if (use) parsed.spans.forEach { r ->
                if (r.last < t.text.length) b.addStyle(androidx.compose.ui.text.SpanStyle(background = hiColor, color = hiText), r.first, r.last + 1)
            }
            // @tags show in the accent colour while typing (features 10C)
            com.multiapp.data.TaskTags.spans(t.text).forEach { r ->
                if (r.last < t.text.length) b.addStyle(androidx.compose.ui.text.SpanStyle(color = tagColor, fontWeight = FontWeight.Medium), r.first, r.last + 1)
            }
            androidx.compose.ui.text.input.TransformedText(b.toAnnotatedString(), androidx.compose.ui.text.input.OffsetMapping.Identity)
        }
    }
    com.multiapp.ui.AppSheet(onDismissRequest = { add(); onDone() }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 24.dp).imePadding()) {
            OutlinedTextField(
                title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Neue Aufgabe in „${(if (use) parsed.list else null) ?: baseList}“") }, singleLine = true,
                visualTransformation = visual,
                trailingIcon = if (com.multiapp.data.Voice.micFields) { { com.multiapp.ui.MicButton(title, { title = it }) } } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }),
            )
            if (parsed.found && mode != 0) {
                // one row that scrolls sideways (never cut off with big text)
                Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (mode == 2 && !accepted) {
                        val what = listOfNotNull(parsed.date?.let { relDay(it) }, parsed.time?.de(), com.multiapp.data.RepeatRule.labelOf(parsed.repeat)).joinToString(" · ")
                        androidx.compose.material3.AssistChip({ accepted = true }, label = { Text("${what.ifBlank { "Erkannt" }} übernehmen?") },
                            leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(18.dp)) })
                    } else if (use) {
                        parsed.date?.let { androidx.compose.material3.InputChip(true, { keepWords = true }, label = { Text(relDay(it)) },
                            leadingIcon = { Icon(Icons.Rounded.Event, null, Modifier.size(16.dp)) }, trailingIcon = { Icon(Icons.Rounded.Close, "Als Text lassen", Modifier.size(16.dp)) }) }
                        parsed.time?.let { androidx.compose.material3.InputChip(true, { keepWords = true }, label = { Text(it.de()) },
                            leadingIcon = { Icon(Icons.Rounded.Notifications, null, Modifier.size(16.dp)) }, trailingIcon = { Icon(Icons.Rounded.Close, "Als Text lassen", Modifier.size(16.dp)) }) }
                        com.multiapp.data.RepeatRule.labelOf(parsed.repeat)?.let { androidx.compose.material3.InputChip(true, { keepWords = true }, label = { Text(it) },
                            leadingIcon = { Icon(Icons.Rounded.Repeat, null, Modifier.size(16.dp)) }, trailingIcon = { Icon(Icons.Rounded.Close, "Als Text lassen", Modifier.size(16.dp)) }) }
                        if (parsed.important) androidx.compose.material3.InputChip(true, { keepWords = true }, label = { Text("Wichtig") },
                            leadingIcon = { Icon(Icons.Rounded.Star, null, Modifier.size(16.dp)) })
                        parsed.list?.let { androidx.compose.material3.InputChip(true, { keepWords = true }, label = { Text(it) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.List, null, Modifier.size(16.dp)) }) }
                    }
                }
            }
            Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(myDay, { myDay = !myDay }, label = { Text("Mein Tag") }, leadingIcon = { Icon(Icons.Rounded.LightMode, null, Modifier.size(18.dp)) })
                FilterChip(important, { important = !important }, label = { Text("Wichtig") }, leadingIcon = { Icon(Icons.Rounded.Star, null, Modifier.size(18.dp)) })
                FilterChip(due != null, { if (due != null) due = null else pickDate = true },
                    label = { Text(due?.let { relDay(it) } ?: "Fällig") }, leadingIcon = { Icon(Icons.Rounded.Event, null, Modifier.size(18.dp)) })
                // tap: Hoch → Mittel → Niedrig → none (features 10C)
                FilterChip(prio > 0, { prio = when (prio) { 0 -> 3; 3 -> 2; 2 -> 1; else -> 0 } },
                    label = { Text(if (prio > 0) PRIO_NAMES[prio] else "Priorität") },
                    leadingIcon = { Icon(Icons.Rounded.Flag, null, Modifier.size(18.dp), tint = if (prio > 0) prioColor(prio) else androidx.compose.material3.LocalContentColor.current) })
            }
            if (com.multiapp.data.TaskTags.all().isEmpty()) Text("Tipp: @wort im Titel wird zum Schlagwort, z. B. „Druckerpapier @büro“.", Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { add(); onDone() }) { Text("Fertig") }
                TextButton(onClick = { add() }, enabled = title.isNotBlank()) { Text("Hinzufügen") }
            }
        }
    }
    if (pickDate) DatePick(due, { pickDate = false }) { due = it }
}

/** "Mein Tag" suggestions: from yesterday, overdue, due soon. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SuggestSheet(onDone: () -> Unit) {
    val (y, o, soon) = Reminders.suggestions()
    val today = LocalDate.now().toEpochDay()
    com.multiapp.ui.AppSheet(onDismissRequest = onDone) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lightbulb, null, tint = MaterialTheme.colorScheme.tertiary)
                Text("Vorschläge für heute", Modifier.weight(1f).padding(start = 10.dp), style = MaterialTheme.typography.titleMedium)
                if (y.isNotEmpty() || o.isNotEmpty()) TextButton(onClick = { Reminders.takeOver() }) { Text("Alle übernehmen") }
            }
            if (y.isEmpty() && o.isEmpty() && soon.isEmpty())
                com.multiapp.ui.EmptyState(Icons.Rounded.TaskAlt, MaterialTheme.colorScheme.tertiary, "Keine Vorschläge",
                    "Alles erledigt oder geplant.", Modifier.padding(vertical = 12.dp), size = com.multiapp.ui.EmptySize.SECTION)
            listOf("Von gestern" to y, "Überfällig" to o, "Bald fällig" to soon).forEach { (h, l) ->
                if (l.isEmpty()) return@forEach
                Text(h, Modifier.padding(top = 14.dp, bottom = 4.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                l.forEach { t ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t.title)
                            Text(listOfNotNull(t.list, t.dueDate?.let { "Fällig: ${relDay(it)}" }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { Store.upsertTask(t.copy(myDay = today)) }) {
                            Icon(Icons.Rounded.AddCircleOutline, "Zu Mein Tag", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Custom repeat: every N days/weeks/months/years, weekdays, end, count from completion. With [event] (the calendar's
 * „Eigene Regel …“, picked 4A+B) monthly by weekday instead of the count from completion.
 */
@Composable
internal fun CustomRepeatDialog(initial: com.multiapp.data.RepeatRule?, due: LocalDate, event: Boolean = false, onDismiss: () -> Unit, onOk: (com.multiapp.data.RepeatRule) -> Unit) {
    val i0 = initial ?: com.multiapp.data.RepeatRule(if (event) 2 else 1, 'w', setOf(due.dayOfWeek.value))
    var nth by remember { mutableStateOf(i0.nth) }
    var every by remember { mutableStateOf(i0.every.toString()) }
    var unit by remember { mutableStateOf(i0.unit) }
    var days by remember { mutableStateOf(i0.days) }
    var endKind by remember { mutableStateOf(if (i0.until != null) 1 else if (i0.count != null) 2 else 0) }
    var until by remember { mutableStateOf(i0.until?.let { LocalDate.ofEpochDay(it) } ?: due.plusMonths(3)) }
    var count by remember { mutableStateOf((i0.count ?: 10).toString()) }
    var fromDone by remember { mutableStateOf(i0.fromDone) }
    var pickUntil by remember { mutableStateOf(false) }
    var unitMenu by remember { mutableStateOf(false) }
    val units = listOf('d' to "Tage", 'w' to "Wochen", 'm' to "Monate", 'y' to "Jahre")
    val byDay = event && unit == 'm' && nth != null
    fun rule() = com.multiapp.data.RepeatRule(every.toIntOrNull()?.coerceIn(1, 999) ?: 1, unit,
        if (unit == 'w') days else if (byDay) setOf(due.dayOfWeek.value) else emptySet(), nth = if (byDay) nth else null,
        until = if (endKind == 1) until.toEpochDay() else null, count = if (endKind == 2) count.toIntOrNull()?.coerceAtLeast(1) else null, fromDone = fromDone)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Wiederholen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Alle ")
                    OutlinedTextField(every, { v -> every = v.filter { it.isDigit() }.take(3) }, Modifier.size(width = 72.dp, height = 56.dp), singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                    Box(Modifier.padding(start = 8.dp)) {
                        androidx.compose.material3.OutlinedButton(onClick = { unitMenu = true }) { Text(units.first { it.first == unit }.second + " ▾") }
                        DropdownMenu(unitMenu, { unitMenu = false }) {
                            units.forEach { (u, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { unit = u; unitMenu = false }) }
                        }
                    }
                }
                if (unit == 'w') {
                    Text("An diesen Tagen", Modifier.padding(top = 12.dp, bottom = 6.dp), style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        com.multiapp.data.RepeatRule.DOW.forEachIndexed { i, d ->
                            val on = (i + 1) in days
                            Surface(onClick = { days = if (on) days - (i + 1) else days + (i + 1) }, shape = androidx.compose.foundation.shape.CircleShape,
                                color = if (on) MaterialTheme.colorScheme.primary else Color.Transparent,
                                border = if (on) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.size(34.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(d.dropLast(1), style = MaterialTheme.typography.labelMedium,
                                        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
                if (event && unit == 'm') {
                    val dow = due.dayOfWeek.value
                    val n = com.multiapp.data.EvRules.nthOf(due)
                    Spacer(Modifier.height(6.dp))
                    (listOf(null) + listOfNotNull(n.takeIf { it < 5 }) + listOf(-1)).forEach { k ->
                        Row(Modifier.fillMaxWidth().clickable { nth = k }, verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.RadioButton(if (k == null || k < 0) nth == k else nth != null && nth != -1, { nth = k })
                            Text(if (k == null) "Am ${due.dayOfMonth}." else "Am " + com.multiapp.data.EvRules.nthText(k, dow))
                        }
                    }
                }
                Text("Endet", Modifier.padding(top = 12.dp, bottom = 2.dp), style = MaterialTheme.typography.labelLarge)
                listOf("Nie", "Am ${until.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy"))}", "Nach … Mal").forEachIndexed { k, l ->
                    Row(Modifier.fillMaxWidth().clickable { endKind = k; if (k == 1) pickUntil = true }, verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.RadioButton(endKind == k, { endKind = k; if (k == 1) pickUntil = true })
                        if (k == 2) {
                            Text("Nach ")
                            OutlinedTextField(count, { v -> count = v.filter { it.isDigit() }.take(3); endKind = 2 }, Modifier.size(width = 72.dp, height = 56.dp), singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                            Text(" Mal")
                        } else Text(l)
                    }
                }
                if (!event) Row(Modifier.fillMaxWidth().padding(top = 8.dp).clickable { fromDone = !fromDone }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Ab Erledigung zählen")
                        Text("Die nächste kommt erst nach dem Abhaken", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(fromDone, { fromDone = it })
                }
                Text(if (event) com.multiapp.data.EvRules.label(com.multiapp.data.EvRules.toRule(rule(), due, true), due) else rule().label, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { onOk(rule()) }, enabled = unit != 'w' || days.isNotEmpty() || !event) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
    if (pickUntil) DatePick(until, { pickUntil = false }) { until = if (event && it.isBefore(due)) due else it; endKind = 1 }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TaskDetail(t: Task, nav: Nav, onDeleted: (Task) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var title by remember(t.id) { mutableStateOf(t.title) }
    var note by remember(t.id) { mutableStateOf(t.note) }
    var newStep by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf("") }
    var listMenu by remember { mutableStateOf(false) }
    var remDate by remember { mutableStateOf<LocalDate?>(null) }
    val askNotif = com.multiapp.ui.rememberNotificationAsk()

    androidx.compose.runtime.DisposableEffect(t.id) { val k = "t:${t.id}"; com.multiapp.data.Sync.open.add(k); onDispose { com.multiapp.data.Sync.open.remove(k) } }
    fun cur() = Store.tasks.firstOrNull { it.id == t.id } ?: t
    fun upd(n: Task) { Store.upsertTask(n); Reminders.schedule(ctx, n) }
    var gone by remember(t.id) { mutableStateOf(false) }
    fun persist() {
        if (gone || Store.tasks.none { it.id == t.id }) return
        val c = cur()
        val n = c.copy(title = title.ifBlank { c.title }, note = note)
        if (n != c) upd(n)
    }
    fun close() { persist(); onClose() }
    // Autosave title and note while typing and whenever the detail is left.
    LaunchedEffect(title, note) { kotlinx.coroutines.delay(800); persist() }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(t.id) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) persist() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); persist() }
    }
    var repeatMenu by remember { mutableStateOf(false) }
    var prioMenu by remember { mutableStateOf(false) }
    var customRepeat by remember { mutableStateOf(false) }
    BackHandler { close() }
    // steps: which one is being edited, and the ⠿ order mode
    var editStep by remember(t.id) { mutableStateOf(-1) }
    var stepText by remember(t.id) { mutableStateOf("") }
    var arrangeSteps by remember(t.id) { mutableStateOf(false) }
    val stepOrder = remember(t.id) { com.multiapp.ui.ReorderState() }
    BackHandler(enabled = arrangeSteps || editStep >= 0) { arrangeSteps = false; editStep = -1 }

    Scaffold(topBar = {
        ModuleTopBar(t.list, nav, onBack = { close() }) {
            // picked together 2A: a slot in the calendar for this task (on its due day, else today)
            IconButton(onClick = {
                persist()
                com.multiapp.data.EventDraft.pending = com.multiapp.data.Convert.eventFromTask(cur())
                nav.jump(Mod.KALENDER, "draft")
            }) { Icon(Icons.Rounded.EditCalendar, "Im Kalender einplanen") }
            IconButton(onClick = {
                // deleted at once; the list shows "Rückgängig", and it stays 30 days in the task Papierkorb
                val c = cur(); gone = true; com.multiapp.data.Feel.tick(ctx); Reminders.cancel(ctx, c); Store.deleteTask(c.id); onDeleted(c); onClose()
            }) { Icon(Icons.Rounded.Delete, "Löschen") }
        }
    }) { pad ->
        val stepScroll = rememberScrollState()
        Column(Modifier.padding(pad).fillMaxSize().reorderViewport(stepOrder).verticalScroll(stepScroll).padding(horizontal = 12.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // picked 6A: three cards. 1) title with steps
            DetailCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrioCheck(t.done, t.prio, size = 28.dp) { if (!t.done) com.multiapp.data.Feel.tick(ctx); upd(t.copy(done = !t.done, doneAt = System.currentTimeMillis())) }
                    TextField(title, { title = it }, Modifier.weight(1f), textStyle = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp), colors = clearColors())
                    IconButton(onClick = { upd(t.copy(important = !t.important)) }) {
                        Icon(if (t.important) Icons.Rounded.Star else Icons.Rounded.StarBorder, "Wichtig",
                            tint = if (t.important) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                    }
                }
                // tap a step to change its text; long-press shows ⠿ to drag steps into another order
                Column(Modifier.reorderArea(stepOrder, arrangeSteps, stepScroll) { from, to -> upd(cur().copy(steps = cur().steps.moved(from, to))) }) {
                    t.steps.forEachIndexed { i, s ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.reorderRow(stepOrder, i, t.steps.size)
                            .background(if (stepOrder.dragging == i) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                            .padding(start = 12.dp)) {
                            if (arrangeSteps) Spacer(Modifier.width(8.dp))
                            else RoundCheck(s.done, size = 18.dp) { upd(t.copy(steps = t.steps.toMutableList().also { it[i] = s.copy(done = !s.done) })) }
                            if (editStep == i && !arrangeSteps) {
                                val fr = remember { androidx.compose.ui.focus.FocusRequester() }
                                LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
                                fun done() {
                                    val v = stepText.trim()
                                    if (v.isNotEmpty() && v != s.title) upd(cur().copy(steps = cur().steps.toMutableList().also { l -> if (i in l.indices) l[i] = l[i].copy(title = v) }))
                                    editStep = -1
                                }
                                OutlinedTextField(stepText, { stepText = it }, Modifier.weight(1f).focusRequester(fr), singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { done() }),
                                    trailingIcon = { IconButton(onClick = { done() }) { Icon(Icons.Rounded.Check, "Übernehmen") } })
                            } else Text(s.title, Modifier.weight(1f).combinedClickable(
                                    onClick = { if (!arrangeSteps) { editStep = i; stepText = s.title } },
                                    onLongClick = { com.multiapp.data.Feel.tick(ctx); editStep = -1; arrangeSteps = true })
                                .padding(vertical = 12.dp), textDecoration = if (s.done) TextDecoration.LineThrough else null)
                            if (arrangeSteps) Icon(Icons.Rounded.DragIndicator, "Verschieben", Modifier.reorderHandle(stepOrder, i).padding(8.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!arrangeSteps && editStep != i) {
                                // a step that grew: becomes a task of its own in the same list (the step goes)
                                if (!s.done) IconButton(onClick = {
                                    Store.upsertTask(Task(title = s.title, list = t.list, due = t.due, myDay = t.myDay))
                                    upd(t.copy(steps = t.steps.toMutableList().also { it.removeAt(i) }))
                                    com.multiapp.ui.toast(ctx, "„${s.title}“ ist jetzt eine eigene Aufgabe")
                                }) { Icon(Icons.Rounded.Upgrade, "Zur eigenen Aufgabe machen", Modifier.size(18.dp)) }
                                IconButton(onClick = { upd(t.copy(steps = t.steps.toMutableList().also { it.removeAt(i) })) }) {
                                    Icon(Icons.Rounded.Close, "Schritt entfernen", Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                if (arrangeSteps) TextButton(onClick = { arrangeSteps = false }, modifier = Modifier.padding(start = 12.dp)) {
                    Icon(Icons.Rounded.Check, null); Text("Reihenfolge fertig")
                }
                TextField(
                    newStep, { newStep = it }, Modifier.fillMaxWidth().padding(start = 4.dp).heightIn(min = 44.dp),
                    placeholder = { Text("+ Schritt") }, singleLine = true, colors = clearColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (newStep.isNotBlank()) { upd(cur().copy(steps = cur().steps + Step(newStep.trim()))); newStep = "" }
                    }),
                )
            }
            // 2) Planen: label left, value right in primary, ✕ to clear
            DetailCard("Planen") {
                PlanRow(Icons.Rounded.LightMode, "Mein Tag", if (t.inMyDay) "Heute" else null, onClear = { upd(t.copy(myDay = null)) }) {
                    upd(t.copy(myDay = LocalDate.now().toEpochDay()))
                }
                PlanDivider()
                PlanRow(Icons.Rounded.Event, "Fällig", t.dueDate?.let { relDay(it) }, onClear = { upd(t.copy(due = null)) }) { pick = "due" }
                PlanDivider()
                PlanRow(Icons.Rounded.Notifications, "Erinnerung", t.reminder?.let { "${relDay(millisToDate(it))}, ${millisToTime(it).de()}" },
                    onClear = { upd(t.copy(reminder = null)) }) { askNotif(); pick = "remDate" }
                // at a place, with Bluetooth or a Wi-Fi (long-run 17A+B)
                PlanDivider()
                TriggerRows(t.id) { askNotif() }
                // features 13A: this reminder rings full screen like an alarm
                if (t.reminder != null || com.multiapp.data.Triggers.of(t.id).isNotEmpty()) {
                    PlanDivider()
                    val ring = com.multiapp.data.TaskMore.rings("task", t.id)
                    PlanRow(Icons.Rounded.Alarm, "Wie ein Wecker erinnern", if (ring) "An" else "Aus", clearable = false, onClear = {}) {
                        com.multiapp.data.TaskMore.setRing("task", t.id, !ring)
                    }
                }
                PlanDivider()
                // features 10C: three levels as a coloured circle
                Box {
                    PlanRow(Icons.Rounded.Flag, "Priorität", PRIO_NAMES.getOrNull(t.prio)?.takeIf { t.prio > 0 }, onClear = { upd(cur().copy(prio = 0)) }) { prioMenu = true }
                    // re-check 15A: the choice sheet instead of a menu
                    if (prioMenu) com.multiapp.ui.ChoiceSheet(
                        title = "Priorität",
                        options = listOf(3, 2, 1, 0).map { p -> com.multiapp.ui.Choice(p, if (p == 0) "Keine" else PRIO_NAMES[p], Icons.Rounded.Flag) },
                        selected = cur().prio,
                        onDismiss = { prioMenu = false },
                    ) { p -> upd(cur().copy(prio = p)) }
                }
                PlanDivider()
                Box {
                    PlanRow(Icons.Rounded.Repeat, "Wiederholen", com.multiapp.data.RepeatRule.labelOf(t.repeat), onClear = { upd(t.copy(repeat = null)) }) { repeatMenu = true }
                    DropdownMenu(repeatMenu, { repeatMenu = false }) {
                        Repeat.entries.forEach { r ->
                            DropdownMenuItem(text = { Text(r.label) }, onClick = {
                                repeatMenu = false
                                upd(cur().copy(repeat = r.key, due = cur().due ?: LocalDate.now().toEpochDay()))
                            })
                        }
                        DropdownMenuItem(text = { Text("Benutzerdefiniert …") }, onClick = { repeatMenu = false; customRepeat = true })
                    }
                }
            }
            // 3) Mehr: list, attachments, note
            DetailCard("Mehr") {
                Box {
                    PlanRow(Icons.AutoMirrored.Rounded.List, "Liste", TaskListMeta.label(t.list), clearable = false, onClear = {}) { listMenu = true }
                    DropdownMenu(listMenu, { listMenu = false }) {
                        TaskListMeta.all().forEach { l ->
                            DropdownMenuItem(text = { Text(TaskListMeta.group(l)?.let { "$it › " }.orEmpty() + TaskListMeta.label(l)) }, onClick = { listMenu = false; upd(t.copy(list = l)) })
                        }
                    }
                }
                PlanDivider()
                // attachments (picked 5B): photos and files, copied into the app and opened with its own viewers
                Row(Modifier.padding(horizontal = 2.dp, vertical = 4.dp)) {
                    Icon(AttachIcon, null, Modifier.padding(top = 10.dp).size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) { AttachmentList(com.multiapp.data.Attachments.taskKey(t.id)) }
                }
                PlanDivider()
                // „Verknüpft mit“ (Zusammenspiel 14A): a note, an event, a file … ; both sides show it
                Row(Modifier.padding(horizontal = 2.dp, vertical = 4.dp)) {
                    Icon(Icons.Rounded.Link, null, Modifier.padding(top = 10.dp).size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    LinkedWith(com.multiapp.data.Links.End.task(t), nav, Modifier.weight(1f).padding(start = 16.dp, top = 4.dp), title = false)
                }
                PlanDivider()
                TextField(note, { note = it }, Modifier.fillMaxWidth().heightIn(min = 96.dp), placeholder = { Text("Notiz hinzufügen") }, colors = clearColors())
            }
            Text(
                (if (t.done && t.doneAt != null) "Erledigt ${relDay(millisToDate(t.doneAt))}" else "Erstellt ${relDay(millisToDate(t.created))}"),
                Modifier.fillMaxWidth().padding(top = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(40.dp))
        }
    }
    when (pick) {
        "due" -> DatePick(t.dueDate, { pick = "" }) { upd(cur().copy(due = it.toEpochDay())) }
        "remDate" -> DatePick(LocalDate.now(), { if (remDate == null) pick = "" }) { remDate = it; pick = "remTime" }
        "remTime" -> TimePick(LocalTime.now().plusHours(1).withMinute(0), { pick = ""; remDate = null }) { time ->
            val d = remDate ?: LocalDate.now()
            upd(cur().copy(reminder = d.atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()))
        }
    }
    if (customRepeat) CustomRepeatDialog(com.multiapp.data.RepeatRule.of(t.repeat)?.takeIf { t.repeat?.startsWith("c|") == true }, cur().dueDate ?: LocalDate.now(),
        onDismiss = { customRepeat = false }) { rule -> customRepeat = false; upd(cur().copy(repeat = rule.key(), due = cur().due ?: LocalDate.now().toEpochDay())) }
}

/** A card of the opened task (picked 6A): rs(18), surfaceContainerLowest, optional small title. */
@Composable
private fun DetailCard(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(rs(18)).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(horizontal = 10.dp, vertical = 8.dp)) {
        if (title != null) Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp))
        content()
    }
}

@Composable
private fun PlanDivider() = HorizontalDivider(Modifier.padding(start = 46.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f))

/** One "Planen" row: 52dp, icon, label, the value on the right in primary, ✕ to clear it. */
@Composable
private fun PlanRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String?, clearable: Boolean = true,
                    onClear: () -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(rs(12)).clickable(onClick = onClick).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(24.dp), tint = if (value != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, Modifier.weight(1f).padding(start = 18.dp))
        Text(value ?: "Hinzufügen", color = if (value != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.padding(start = 8.dp).widthIn(max = 180.dp),
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if (value != null && clearable) IconButton(onClick = onClear, modifier = Modifier.size(40.dp)) { Icon(Icons.Rounded.Close, "Entfernen", Modifier.size(18.dp)) }
        else Spacer(Modifier.width(8.dp))
    }
}

@Composable
fun clearColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
)

@Composable
fun NameDialog(title: String, initial: String, check: (String) -> String? = { null }, onResult: (String?) -> Unit) {
    // the keyboard opens right away and the old name is selected, so typing replaces it
    var v by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(initial, androidx.compose.ui.text.TextRange(0, initial.length))) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = { onResult(null) },
        title = { Text(title) },
        // problems with the name show right under the field while typing (picked 6C)
        text = {
            val err = if (v.text.isBlank()) null else check(v.text.trim())
            OutlinedTextField(v, { v = it }, Modifier.focusRequester(focus), singleLine = true,
            isError = err != null, supportingText = err?.let { e -> { Text(e) } },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (v.text.isNotBlank() && err == null) onResult(v.text) })) },
        confirmButton = { TextButton(onClick = { onResult(v.text) }, enabled = v.text.isNotBlank() && check(v.text.trim()) == null) { Text("OK") } },
        dismissButton = { TextButton(onClick = { onResult(null) }) { Text("Abbrechen") } },
    )
}


/** Priority names, index = [Task.prio] (features 10C). */
internal val PRIO_NAMES = listOf("", "Niedrig", "Mittel", "Hoch")

internal fun prioColor(p: Int): Color = when (p) { 3 -> Color(0xFFE53935); 2 -> Color(0xFFFB8C00); 1 -> Color(0xFF1E88E5); else -> Color.Unspecified }

/** The tick circle; with a priority its ring is red, orange or blue (features 10C). */
@Composable
private fun PrioCheck(checked: Boolean, prio: Int, size: androidx.compose.ui.unit.Dp = 24.dp, onToggle: () -> Unit) {
    if (prio <= 0 || checked) { RoundCheck(checked, size = size, onToggle = onToggle); return }
    val c = prioColor(prio)
    Box(
        Modifier.size(size + 16.dp).clip(androidx.compose.foundation.shape.CircleShape)
            .toggleable(value = false, role = androidx.compose.ui.semantics.Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = "Erledigt, Priorität ${PRIO_NAMES[prio]}" },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).background(c.copy(alpha = .14f))
            .border(2.5.dp, c, androidx.compose.foundation.shape.CircleShape))
    }
}

/** A small @tag pill under a task title. */
@Composable
private fun TagPill(tag: String) {
    Text("@$tag", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.clip(rs(6)).background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 6.dp, vertical = 1.dp))
}

/** „Eigene Ansicht“ (features 10C): a name and what it shows. */
@Composable
private fun NewTaskViewDialog(tag: String?, onDismiss: () -> Unit, onOk: (com.multiapp.data.TaskView) -> Unit) {
    var name by remember { mutableStateOf(tag?.let { "@$it" } ?: "") }
    var kind by remember { mutableStateOf(if (tag != null) "tag" else "due") }
    var value by remember { mutableStateOf(tag ?: "heute") }
    val kinds = listOf("tag" to "Schlagwort", "due" to "Fälligkeit", "list" to "Liste", "star" to "Wichtig", "prio" to "Priorität")
    val values: List<Pair<String, String>> = when (kind) {
        "tag" -> com.multiapp.data.TaskTags.all().map { it to "@$it" }
        "due" -> listOf("heute" to "Heute und überfällig", "woche" to "Nächste 7 Tage", "ueberfaellig" to "Überfällig", "ohne" to "Ohne Datum", "alle" to "Mit Datum")
        "list" -> TaskListMeta.all().map { it to TaskListMeta.label(it) }
        "prio" -> listOf("3" to "Nur Hoch", "2" to "Mittel und Hoch", "1" to "Mit Priorität")
        else -> emptyList()
    }
    LaunchedEffect(kind) { if (values.none { it.first == value }) value = values.firstOrNull()?.first ?: "" }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Eigene Ansicht") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
                Text("Zeigt offene Aufgaben nach", Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    kinds.forEach { (k, l) -> FilterChip(kind == k, { kind = k }, label = { Text(l) }) }
                }
                if (values.isNotEmpty()) {
                    Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        values.forEach { (k, l) -> FilterChip(value == k, { value = k }, label = { Text(l) }) }
                    }
                } else if (kind == "tag") Text("Noch keine Schlagwörter. Schreib @wort in einen Aufgabentitel.", Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            val ok = name.isNotBlank() && (kind == "star" || value.isNotBlank())
            TextButton(onClick = { onOk(com.multiapp.data.TaskView(name.trim(), kind, value)) }, enabled = ok) { Text("Anlegen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
