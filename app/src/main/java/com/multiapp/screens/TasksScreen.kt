package com.multiapp.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.rounded.Repeat
import com.multiapp.data.Repeat

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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

private const val F_MYDAY = "Mein Tag"
private const val F_IMPORTANT = "Wichtig"
private const val F_PLANNED = "Geplant"
private const val F_ALL = "Alle"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(nav: Nav) {
    var filter by remember { mutableStateOf(F_MYDAY) }
    var openId by remember { mutableStateOf<Long?>(null) }
    var adding by remember { mutableStateOf(false) }
    var newList by remember { mutableStateOf(false) }
    var showDone by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelList by remember { mutableStateOf(false) }

    var importText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val a = nav.take()
        if (a == "new") adding = true
        if (a?.startsWith("import:") == true) importText = a.removePrefix("import:")
        if (a?.startsWith("open:") == true) openId = a.removePrefix("open:").toLongOrNull()
    }

    openId?.let { id ->
        val t = Store.tasks.firstOrNull { it.id == id }
        if (t != null) { TaskDetail(t, nav) { openId = null }; return }
    }

    val today = LocalDate.now().toEpochDay()
    val matches: (Task) -> Boolean = { t ->
        when (filter) {
            F_MYDAY -> t.inMyDay || (t.due != null && t.due <= today)
            F_IMPORTANT -> t.important
            F_PLANNED -> t.due != null
            F_ALL -> true
            else -> t.list == filter
        }
    }
    val open = Store.tasks.filter { !it.done && matches(it) }
        .sortedWith(compareBy<Task>({ !it.important }, { it.due ?: Long.MAX_VALUE }, { it.created }))
    val done = Store.tasks.filter { it.done && matches(it) }.sortedByDescending { it.doneAt ?: 0 }
    val ownList = filter !in listOf(F_MYDAY, F_IMPORTANT, F_PLANNED, F_ALL)

    Scaffold(
        topBar = {
            ModuleTopBar("Aufgaben", nav) {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Aus Text importieren") }, onClick = { menu = false; importText = "" })
                    if (ownList && filter != Task.DEFAULT_LIST)
                        DropdownMenuItem(text = { Text("Liste „$filter“ löschen") }, onClick = { menu = false; confirmDelList = true })
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { adding = true }, icon = { Icon(Icons.Rounded.Add, null) }, text = { Text("Aufgabe") })
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val smart = listOf(F_MYDAY to Icons.Rounded.LightMode, F_IMPORTANT to Icons.Rounded.Star, F_PLANNED to Icons.Rounded.Event,
                    F_ALL to Icons.AutoMirrored.Rounded.List)
                items(smart) { (n, ic) ->
                    FilterChip(filter == n, { filter = n }, label = { Text(n) }, leadingIcon = { Icon(ic, null, Modifier.size(18.dp)) })
                }
                items(listOf(Task.DEFAULT_LIST) + Store.taskLists) { n ->
                    FilterChip(filter == n, { filter = n }, label = { Text(n) })
                }
                item { FilterChip(false, { newList = true }, label = { Text("+ Liste") }) }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 96.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 4.dp)) {
                        Text(filter, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                        Spacer(Modifier.weight(1f))
                        Text("${open.size} offen", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (open.isEmpty()) item {
                    Text(if (filter == F_MYDAY) "Nichts für heute. Tippe auf „Aufgabe“ oder füge Aufgaben über ihre Details zu „Mein Tag“ hinzu." else "Keine offenen Aufgaben.",
                        Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(open, key = { it.id }) { t -> TaskRow(t, filter) { openId = t.id } }
                if (done.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth().clickable { showDone = !showDone }.padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (showDone) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                            Text("Erledigt (${done.size})", Modifier.padding(start = 8.dp), fontWeight = FontWeight.Medium)
                        }
                    }
                    if (showDone) items(done, key = { it.id }) { t -> TaskRow(t, filter) { openId = t.id } }
                }
            }
        }
    }

    if (adding) QuickAddTask(filter) { adding = false }
    if (newList) NameDialog("Neue Liste", "") { name ->
        newList = false
        if (name != null && name.isNotBlank() && name !in Store.taskLists && name != Task.DEFAULT_LIST) {
            Store.taskLists.add(name.trim()); Store.save(); filter = name.trim()
        }
    }
    importText?.let { t ->
        TaskImportDialog(t, if (ownList) filter else Task.DEFAULT_LIST, onDismiss = { importText = null }) { l -> importText = null; filter = l }
    }
    if (confirmDelList) ConfirmDialog("Liste löschen?", "Die Liste „$filter“ und alle ihre Aufgaben werden gelöscht.", onDismiss = { confirmDelList = false }) {
        Store.tasks.removeAll { it.list == filter }
        Store.taskLists.remove(filter)
        Store.save()
        filter = F_MYDAY
    }
}

@Composable
private fun TaskRow(t: Task, filter: String, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    Surface(
        onClick = onOpen, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
    ) {
        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundCheck(t.done) {
                val n = t.copy(done = !t.done, doneAt = System.currentTimeMillis())
                Store.upsertTask(n); Reminders.schedule(ctx, n)
            }
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(t.title, textDecoration = if (t.done) TextDecoration.LineThrough else null,
                    color = if (t.done) MaterialTheme.colorScheme.outline else Color.Unspecified)
                val parts = buildList {
                    if (filter != t.list) add(t.list)
                    if (t.steps.isNotEmpty()) add("${t.steps.count { it.done }} von ${t.steps.size}")
                    t.dueDate?.let { add(if (t.overdue) "Überfällig, ${relDay(it)}" else relDay(it)) }
                    t.reminder?.let { add("Erinnerung ${millisToTime(it).de()}") }
                    Repeat.of(t.repeat)?.let { add(it.label) }
                }
                if (parts.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
                    if (t.steps.isNotEmpty()) Icon(Icons.Rounded.AccountTree, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                        color = if (t.overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 3.dp))
                }
            }
            IconButton(onClick = { Store.upsertTask(t.copy(important = !t.important)) }) {
                Icon(if (t.important) Icons.Rounded.Star else Icons.Rounded.StarBorder, "Wichtig",
                    tint = if (t.important) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickAddTask(filter: String, onDone: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var myDay by remember { mutableStateOf(filter == F_MYDAY) }
    var important by remember { mutableStateOf(filter == F_IMPORTANT) }
    var due by remember { mutableStateOf<LocalDate?>(if (filter == F_PLANNED) LocalDate.now() else null) }
    val list = if (filter in Store.taskLists || filter == Task.DEFAULT_LIST) filter else Task.DEFAULT_LIST
    var pickDate by remember { mutableStateOf(false) }
    fun add() {
        if (title.isBlank()) return
        Store.upsertTask(Task(title = title.trim(), list = list, important = important,
            myDay = if (myDay) LocalDate.now().toEpochDay() else null, due = due?.toEpochDay()))
        title = ""
    }
    ModalBottomSheet(onDismissRequest = { add(); onDone() }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 24.dp).imePadding()) {
            OutlinedTextField(
                title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Neue Aufgabe in „$list“") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }),
            )
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(myDay, { myDay = !myDay }, label = { Text("Mein Tag") }, leadingIcon = { Icon(Icons.Rounded.LightMode, null, Modifier.size(18.dp)) })
                FilterChip(important, { important = !important }, label = { Text("Wichtig") }, leadingIcon = { Icon(Icons.Rounded.Star, null, Modifier.size(18.dp)) })
                FilterChip(due != null, { if (due != null) due = null else pickDate = true },
                    label = { Text(due?.let { relDay(it) } ?: "Fällig") }, leadingIcon = { Icon(Icons.Rounded.Event, null, Modifier.size(18.dp)) })
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { add(); onDone() }) { Text("Fertig") }
                TextButton(onClick = { add() }, enabled = title.isNotBlank()) { Text("Hinzufügen") }
            }
        }
    }
    if (pickDate) DatePick(due, { pickDate = false }) { due = it }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskDetail(t: Task, nav: Nav, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var title by remember(t.id) { mutableStateOf(t.title) }
    var note by remember(t.id) { mutableStateOf(t.note) }
    var newStep by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf("") }
    var listMenu by remember { mutableStateOf(false) }
    var confirmDel by remember { mutableStateOf(false) }
    var remDate by remember { mutableStateOf<LocalDate?>(null) }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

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
    BackHandler { close() }

    Scaffold(topBar = {
        ModuleTopBar(t.list, nav, onBack = { close() }) {
            IconButton(onClick = { confirmDel = true }) { Icon(Icons.Rounded.Delete, "Löschen") }
        }
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundCheck(t.done) { upd(t.copy(done = !t.done, doneAt = System.currentTimeMillis())) }
                TextField(title, { title = it }, Modifier.weight(1f), textStyle = MaterialTheme.typography.titleLarge, colors = clearColors())
                IconButton(onClick = { upd(t.copy(important = !t.important)) }) {
                    Icon(if (t.important) Icons.Rounded.Star else Icons.Rounded.StarBorder, "Wichtig",
                        tint = if (t.important) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                }
            }
            t.steps.forEachIndexed { i, s ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
                    RoundCheck(s.done, size = 18.dp) { upd(t.copy(steps = t.steps.toMutableList().also { it[i] = s.copy(done = !s.done) })) }
                    Text(s.title, Modifier.weight(1f), textDecoration = if (s.done) TextDecoration.LineThrough else null)
                    IconButton(onClick = { upd(t.copy(steps = t.steps.toMutableList().also { it.removeAt(i) })) }) {
                        Icon(Icons.Rounded.Close, "Schritt entfernen", Modifier.size(18.dp))
                    }
                }
            }
            OutlinedTextField(
                newStep, { newStep = it }, Modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp),
                placeholder = { Text("+ Schritt hinzufügen") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (newStep.isNotBlank()) { upd(cur().copy(steps = cur().steps + Step(newStep.trim()))); newStep = "" }
                }),
            )
            Spacer(Modifier.height(12.dp))
            DetailRow(Icons.Rounded.LightMode, if (t.inMyDay) "Zu „Mein Tag“ hinzugefügt" else "Zu „Mein Tag“ hinzufügen", t.inMyDay,
                onClear = { upd(t.copy(myDay = null)) }) { upd(t.copy(myDay = LocalDate.now().toEpochDay())) }
            DetailRow(Icons.Rounded.Notifications,
                t.reminder?.let { "Erinnerung: ${relDay(millisToDate(it))}, ${millisToTime(it).de()}" } ?: "Erinnerung",
                t.reminder != null, onClear = { upd(t.copy(reminder = null)) }) {
                if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                pick = "remDate"
            }
            DetailRow(Icons.Rounded.Event, t.dueDate?.let { "Fällig: ${relDay(it)}" } ?: "Fälligkeitsdatum hinzufügen", t.due != null,
                onClear = { upd(t.copy(due = null)) }) { pick = "due" }
            Box {
                val rep = Repeat.of(t.repeat)
                DetailRow(Icons.Rounded.Repeat, rep?.let { "Wiederholen: ${it.label}" } ?: "Wiederholen", rep != null,
                    onClear = { upd(t.copy(repeat = null)) }) { repeatMenu = true }
                DropdownMenu(repeatMenu, { repeatMenu = false }) {
                    Repeat.entries.forEach { r ->
                        DropdownMenuItem(text = { Text(r.label) }, onClick = {
                            repeatMenu = false
                            upd(cur().copy(repeat = r.key, due = cur().due ?: LocalDate.now().toEpochDay()))
                        })
                    }
                }
            }
            Row {
                DetailRow(Icons.AutoMirrored.Rounded.List, "Liste: ${t.list}", false, onClear = {}) { listMenu = true }
                DropdownMenu(listMenu, { listMenu = false }) {
                    (listOf(Task.DEFAULT_LIST) + Store.taskLists).forEach { l ->
                        DropdownMenuItem(text = { Text(l) }, onClick = { listMenu = false; upd(t.copy(list = l)) })
                    }
                }
            }
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth().padding(top = 8.dp).height(140.dp), placeholder = { Text("Notiz hinzufügen") })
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
    if (confirmDel) ConfirmDialog("Aufgabe löschen?", "„${t.title}“ wird endgültig gelöscht.", onDismiss = { confirmDel = false }) {
        gone = true; Reminders.cancel(ctx, t); Store.deleteTask(t.id); onClose()
    }
}

@Composable
private fun DetailRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, onClear: () -> Unit, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Text(label, Modifier.weight(1f).padding(start = 14.dp, top = 10.dp, bottom = 10.dp),
                color = if (active) MaterialTheme.colorScheme.primary else Color.Unspecified)
            if (active) IconButton(onClick = onClear) { Icon(Icons.Rounded.Close, "Entfernen") }
        }
    }
}

@Composable
fun clearColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
)

@Composable
fun NameDialog(title: String, initial: String, onResult: (String?) -> Unit) {
    var v by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = { onResult(null) },
        title = { Text(title) },
        text = { OutlinedTextField(v, { v = it }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onResult(v) }, enabled = v.isNotBlank()) { Text("OK") } },
        dismissButton = { TextButton(onClick = { onResult(null) }) { Text("Abbrechen") } },
    )
}
