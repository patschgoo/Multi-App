package com.multiapp.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoveDown
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.multiapp.data.ApkOps
import com.multiapp.data.CalendarRepo
import com.multiapp.data.ErrorText
import com.multiapp.data.FileOps
import com.multiapp.data.ForeignImport
import com.multiapp.data.Haul
import com.multiapp.data.Move
import com.multiapp.data.OldApp
import com.multiapp.data.OldApps
import com.multiapp.data.OldArea
import com.multiapp.data.OldWay
import com.multiapp.data.PhoneCal
import com.multiapp.data.ShotIndex
import com.multiapp.data.Store
import com.multiapp.data.SwitchState.Status
import com.multiapp.data.Switching
import com.multiapp.data.Switching.Page
import com.multiapp.data.Task
import com.multiapp.ui.Act
import com.multiapp.ui.BtnLook
import com.multiapp.ui.ButtonRow
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.FitText
import com.multiapp.ui.IconTile
import com.multiapp.ui.Mod
import com.multiapp.ui.ModIcon
import com.multiapp.ui.Nav
import com.multiapp.ui.anz
import com.multiapp.ui.fmtSize
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Colour of the guide's own symbol. */
private val SwitchGreen = Color(0xFF4F7A73)

/** Counts up each time the person comes back to Multi-App. */
@Composable
private fun rememberReturns(): Int {
    var n by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) n++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return n
}

/** The old apps on this phone, read again on every return (one may be gone). Null while reading. */
@Composable
private fun rememberOldApps(returns: Int = rememberReturns()): List<Switching.Found>? {
    val ctx = LocalContext.current
    val l by produceState<List<Switching.Found>?>(null, returns) { value = withContext(Dispatchers.IO) { Switching.load(ctx); Switching.apps(ctx) } }
    return l
}

private fun toDo(l: List<Switching.Found>) = l.filter { it.app.way != OldWay.NOTHING }
private fun finished(l: List<Switching.Found>) = toDo(l).count { Switching.state.of(it.app.pkg) != Status.OPEN }

// ---------------------------------------------------------------------------------------------------- ways in

/** Einstellungen › Sicherung (picked 1A): the guide, or only one file. */
@Composable
fun SwitchSection() {
    val ctx = LocalContext.current
    val apps = rememberOldApps()
    var file by remember { mutableStateOf(false) }
    val n = toDo(apps.orEmpty()).size
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(Icons.Rounded.MoveDown, SwitchGreen, 42.dp)
        Column(Modifier.padding(start = 12.dp)) {
            Text("Umzug von alten Apps", style = MaterialTheme.typography.titleMedium)
            Text(when {
                apps == null -> "Sucht deine alten Apps …"
                n == 0 -> "Keine alte App zum Mitnehmen gefunden"
                Switching.state.started == 0L -> "${anz(n, "App")} zum Mitnehmen gefunden"
                else -> "${finished(apps)} von ${anz(n, "App")} erledigt"
            }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Text("Holt Notizen, Aufgaben, Termine und Wecker Schritt für Schritt aus deinen alten Apps. Alles bleibt auf dem Handy, doppelte werden übersprungen.",
        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Button({ Switching.start(ctx) }, Modifier.fillMaxWidth().padding(top = 10.dp)) { Text(if (Switching.state.started == 0L) "Umzug starten" else "Umzug öffnen") }
    OutlinedButton({ file = true }, Modifier.fillMaxWidth().padding(top = 4.dp)) { Text("Nur eine Datei wählen") }
    if (file) ForeignImportDialog(onDismiss = { file = false })
}

/** On the start page while something is still open, only after the guide was started (picked 1C). */
@Composable
fun SwitchBanner() {
    val ctx = LocalContext.current
    Switching.load(ctx)
    val s = Switching.state
    if (s.started == 0L || s.cardOff) return
    val apps = rememberOldApps() ?: return
    val open = toDo(apps).filter { s.of(it.app.pkg) == Status.OPEN }
    if (open.isEmpty()) return
    Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Rounded.MoveDown, SwitchGreen, 36.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("Umzug von alten Apps", style = MaterialTheme.typography.titleSmall)
                    Text("Noch offen: " + open.map { it.app.area.title }.distinct().joinToString(", "), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = {
                    Switching.hideCard(ctx)
                    toast(ctx, "Weiter geht es unter Einstellungen › Sicherung")
                }) { Icon(Icons.Rounded.Close, "Ausblenden", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Progress(finished(apps), toDo(apps).size, Modifier.weight(1f))
                TextButton({ Switching.start(ctx) }) { Text("Weitermachen") }
            }
        }
    }
}

/** The step in the first setup (picked 1B): [picked] are the ticked apps. */
@Composable
fun SwitchSetupStep(apps: List<Switching.Found>, picked: Set<String>, onPick: (Set<String>) -> Unit) {
    apps.forEach { f ->
        val on = f.app.pkg in picked
        Row(Modifier.fillMaxWidth().toggleable(on) { onPick(if (it) picked + f.app.pkg else picked - f.app.pkg) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AppIcon(f.app.pkg, 38)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(f.app.name)
                Text(f.app.area.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Checkbox(on, null)
        }
    }
    Text("Fotos, Dateien und Archive sind schon da. Der Umzug startet nach der Einrichtung.", Modifier.padding(top = 8.dp),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

// ---------------------------------------------------------------------------------------------------- the guide

/** The guide over every screen, while [Switching.stack] has a page. */
@Composable
fun SwitchHost(nav: Nav) {
    val page = Switching.stack.lastOrNull() ?: return
    if (Switching.hold > 0) return
    Dialog(onDismissRequest = { Switching.back() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = com.multiapp.ui.overPage(MaterialTheme.colorScheme.background)) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { Switching.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
                    Text(when (page) {
                        Page.Files -> "Schon da"
                        is Page.Arrived -> "Alles angekommen?"
                        Page.Tidy -> "Alte Apps aufräumen"
                        else -> "Umzug von alten Apps"
                    }, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = { Switching.close() }) { Icon(Icons.Rounded.Close, "Schließen") }
                }
                val returns = rememberReturns()
                val apps = rememberOldApps(returns)
                val ctx = LocalContext.current
                androidx.compose.runtime.LaunchedEffect(returns) { Switching.returned(ctx) }
                if (apps == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else androidx.compose.runtime.key(page) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (page) {
                            Page.Overview -> Overview(apps)
                            is Page.App -> apps.firstOrNull { it.app.pkg == page.pkg }?.let { AppPage(it, page.going, apps, returns, nav) } ?: Lead("Diese App ist nicht mehr auf dem Handy.")
                            Page.Files -> FilesPage(apps, returns, nav)
                            is Page.Arrived -> Switching.state.moves.firstOrNull { it.id == page.move }?.let { ArrivedPage(it, apps, nav) }
                            Page.Tidy -> TidyPage(apps, returns, nav)
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        }
    }
    // alarms read from pictures are checked in Uhr; when another area is open, right here
    if (nav.current != Mod.UHR) AlarmImportHost { }
}

@Composable
private fun Lead(text: String) = Text(text, Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Head(text: String) = Text(text, Modifier.padding(start = 12.dp, top = 6.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)

@Composable
private fun Small(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) = Text(text, style = MaterialTheme.typography.bodySmall, color = color)

@Composable
private fun Box1(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Surface(shape = rs(18), color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
        Column((if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun Progress(done: Int, of: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(of) { i -> Box(Modifier.weight(1f).height(5.dp).background(if (i < done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest, rs(3))) }
    }
}

@Composable
private fun Pill(text: String, good: Boolean = false, quiet: Boolean = false) {
    val st = com.multiapp.ui.Status.GUT
    val bg = if (good) st.bg() else if (quiet) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.secondaryContainer
    Text(text, Modifier.background(bg, rs(10)).padding(horizontal = 8.dp, vertical = 3.dp), maxLines = 1, softWrap = false, // fits: at most three short words
        style = MaterialTheme.typography.labelMedium, color = if (good) st.on() else if (quiet) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSecondaryContainer)
}

@Composable
private fun Value(label: String, value: String, warn: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, Modifier.weight(1.2f), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End,
            color = if (warn) com.multiapp.ui.Status.ACHTUNG.fg() else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A numbered step; a tick once it is done. */
@Composable
private fun StepRow(n: Int, title: String, sub: String? = null, done: Boolean = false, content: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val st = com.multiapp.ui.Status.GUT
        Box(Modifier.size(26.dp).background(if (done) st.bg() else MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            if (done) Icon(Icons.Rounded.Check, null, Modifier.size(17.dp), tint = st.on())
            else Text("$n", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Column(Modifier.weight(1f).padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (sub != null) Small(sub)
            content?.invoke()
        }
    }
}

@Composable
private fun Note1(icon: ImageVector, text: String) {
    val c = com.multiapp.ui.Status.ACHTUNG.fg()
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(icon, null, Modifier.size(20.dp), tint = c); Text(text, style = MaterialTheme.typography.bodyMedium, color = c) }
}

@Composable
private fun AppHead(a: OldApp, sub: String) {
    Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(a.pkg, 48)
        Column(Modifier.padding(start = 14.dp)) {
            Text(a.name, style = MaterialTheme.typography.titleMedium)
            Small(sub)
        }
    }
}

/** „heute, 12:41“, „24.12.2026, 21:04“ */
private fun whenText(ms: Long): String {
    val day = com.multiapp.ui.millisToDate(ms)
    val time = SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(ms))
    return if (day == java.time.LocalDate.now()) "heute, $time" else SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(Date(ms)) + ", $time"
}

private fun counts(m: Move) = m.rows.filter { it.here > 0 }.joinToString(" · ") { "${it.label}: ${it.here}" }

/** Sorted by what comes along (picked 2C). */
@Composable
private fun Overview(apps: List<Switching.Found>) {
    val ctx = LocalContext.current
    val s = Switching.state
    var file by remember { mutableStateOf(false) }
    val work = toDo(apps)
    val done = finished(apps)
    if (work.isNotEmpty()) Progress(done, work.size, Modifier.padding(horizontal = 12.dp))
    Lead(if (work.isEmpty()) "Auf diesem Handy ist keine alte App mit Notizen, Aufgaben, Terminen oder Weckern, die ich kenne." else "Was möchtest du mitnehmen?")
    if (done < work.size) Button({ Switching.next(apps) }, Modifier.fillMaxWidth()) { Text(if (done == 0) "Los geht's" else "Weitermachen") }
    OldArea.entries.forEach { area ->
        val mine = apps.filter { it.app.area == area }
        if (mine.isEmpty()) return@forEach
        val nothing = mine.all { it.app.way == OldWay.NOTHING }
        val open = mine.any { it.app.way != OldWay.NOTHING && s.of(it.app.pkg) == Status.OPEN }
        val skipped = !nothing && mine.all { s.of(it.app.pkg) == Status.SKIPPED }
        fun go(f: Switching.Found) {
            val m = s.move(f.app.pkg)
            when {
                f.app.way == OldWay.NOTHING -> Switching.push(Page.Files)
                m != null && s.of(f.app.pkg) == Status.DONE -> Switching.push(Page.Arrived(m.id))
                else -> Switching.push(Page.App(f.app.pkg, false))
            }
        }
        Box1(onClick = { go(mine.firstOrNull { s.of(it.app.pkg) == Status.OPEN } ?: mine.first()) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ModIcon(area.mod, 42.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(area.title, style = MaterialTheme.typography.titleMedium)
                    Small(if (nothing) "Bleiben, wo sie sind" else mine.mapNotNull { s.move(it.app.pkg) }.map { counts(it) }.filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty {
                        when (area) {
                            OldArea.NOTES -> "Mit Checklisten und Ordnern"
                            OldArea.TASKS -> "Mit Schritten und Sternen"
                            OldArea.CAL -> "Meist schon zu sehen"
                            else -> "Uhrzeit, Tage und Name"
                        }
                    })
                }
                Pill(if (nothing) "Nichts zu tun" else if (open) "Offen" else if (skipped) "Übersprungen" else "Fertig", good = !nothing && !open && !skipped, quiet = nothing || skipped)
            }
            if (nothing) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Small("aus"); mine.take(8).forEach { AppIcon(it.app.pkg, 24) }
                if (mine.size == 1) Small(mine[0].app.name)
            } else mine.forEach { f ->
                Row(Modifier.fillMaxWidth().clip(rs(8)).clickable { go(f) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(f.app.pkg, 24)
                    Text("aus ${f.app.name}", Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (mine.size > 1) Small(when (s.of(f.app.pkg)) { Status.OPEN -> "Offen"; Status.DONE -> "Fertig"; Status.SKIPPED -> "Übersprungen" })
                }
            }
        }
    }
    OutlinedButton({ file = true }, Modifier.fillMaxWidth()) { Text("Andere App oder Datei …") }
    if (apps.isNotEmpty()) OutlinedButton({ Switching.push(Page.Tidy) }, Modifier.fillMaxWidth()) { Text("Alte Apps aufräumen") }
    if (s.moves.isNotEmpty()) {
        Head("Bisher übernommen")
        Box1 {
            s.moves.forEach { m ->
                Row(Modifier.fillMaxWidth().clip(rs(8)).clickable { Switching.push(Page.Arrived(m.id)) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(m.name); Small(whenText(m.id) + if (m.undone) " · rückgängig gemacht" else "") }
                    Icon(if (m.complete) Icons.Rounded.CheckCircle else Icons.Rounded.Info, null, tint = if (m.undone) MaterialTheme.colorScheme.outline
                        else if (m.complete) com.multiapp.ui.Status.GUT.fg() else com.multiapp.ui.Status.ACHTUNG.fg())
                }
            }
        }
    }
    if (file) ForeignImportDialog(onDismiss = { file = false })
}

/** One old app on a page of its own (picked 2B): what comes along, then its steps (3A, 4A+B). */
@Composable
private fun AppPage(f: Switching.Found, going: Boolean, apps: List<Switching.Found>, returns: Int, nav: Nav) {
    val ctx = LocalContext.current
    val a = f.app
    val work = toDo(apps)
    val at = work.indexOfFirst { it.app.pkg == a.pkg }
    Progress(finished(apps), work.size, Modifier.padding(horizontal = 12.dp))
    if (!going) {
        Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            AppIcon(a.pkg, 84)
            Text("App ${at + 1} von ${work.size}", Modifier.padding(top = 14.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(a.name, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(a.what, Modifier.padding(horizontal = 20.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        Box1 {
            Value("Dauert etwa", a.time)
            Value("Landet in", a.area.mod.title)
            if (a.lost.isNotEmpty()) Value("Kommt nicht mit", a.lost, warn = true)
        }
        Button({ Switching.turn(Page.App(a.pkg, true)) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Los") }
        OutlinedButton({ Switching.mark(ctx, a.pkg, Status.SKIPPED); Switching.next(apps) }, Modifier.fillMaxWidth()) { Text("Diese App überspringen") }
        TextButton({ Switching.stack = listOf(Page.Overview) }, Modifier.fillMaxWidth()) { Text("Alle Apps zeigen") }
        return
    }
    Switching.state.move(a.pkg)?.takeIf { Switching.state.of(a.pkg) == Status.DONE }?.let { m ->
        Box1(onClick = { Switching.push(Page.Arrived(m.id)) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CheckCircle, null, tint = com.multiapp.ui.Status.GUT.fg())
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text("Schon übernommen"); Small("${whenText(m.id)} · ${counts(m)}") }
            }
        }
    }
    when (a.way) {
        OldWay.FILE -> FileSteps(a, returns)
        OldWay.COPY -> CopySteps(a, apps)
        OldWay.READ -> ReadSteps(a, apps)
        OldWay.CALENDAR -> CalendarSteps(a, apps, returns)
        OldWay.NOTHING -> Lead(a.what)
    }
}

/** A backup file: the old app opens with a button, and its newest backup is found on return (picked 3A). */
@Composable
private fun FileSteps(a: OldApp, returns: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val access = remember(returns, tick) { FileOps.hasAccess() }
    val found by produceState<File?>(null, returns, access) { value = withContext(Dispatchers.IO) { runCatching { Switching.findBackup(ctx, a) }.getOrNull() } }
    var chosen by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(false) }
    val pick = rememberFilePicker("Datei aus ${a.name} wählen", multiple = false) { l -> l.firstOrNull()?.let { chosen = it } }
    val uri = chosen ?: found?.let { Uri.fromFile(it) }
    val read by produceState<Result<Haul>?>(null, uri, found?.lastModified()) {
        value = null
        if (uri != null) value = withContext(Dispatchers.IO) { runCatching { ForeignImport.read(ctx, uri) } }
    }
    AppHead(a, a.what)
    Box1 {
        a.steps.forEachIndexed { i, t -> StepRow(i + 1, t, done = uri != null) }
        val h = read?.getOrNull()
        if (uri == null) StepRow(a.steps.size + 1, if (a.file == null) "Die Datei hier wählen" else if (access) "Die neue Datei findet Multi-App dann von selbst" else "Die Datei finden",
            if (a.file != null && !access) "Dafür braucht Multi-App den Zugriff auf Dateien. Oder du wählst die Datei selbst." else null) {
            if (a.file != null && !access) TextButton({ FileOps.askAccess(ctx) { legacy.launch(FileOps.LEGACY_PERMS) } }) { Text("Zugriff erlauben") }
        } else StepRow(a.steps.size + 1, if (chosen == null) "Sicherung gefunden" else "Datei gewählt",
            listOfNotNull(if (chosen == null) found?.name else com.multiapp.data.ArchiveOps.displayName(ctx, uri), if (chosen == null) found?.let { whenText(it.lastModified()) } else null).joinToString(", ")) {
            when {
                read == null -> Small("Lese Datei …")
                h == null -> Small(ErrorText.of(read?.exceptionOrNull()).takeIf { it != ErrorText.UNKNOWN } ?: "Die Datei ließ sich nicht lesen.", MaterialTheme.colorScheme.error)
                h.needsPassword || h.ics.isNotEmpty() -> Button({ dialog = true }, Modifier.fillMaxWidth()) { Text("Ansehen und übernehmen") }
                h.notes.isEmpty() && h.tasks.isEmpty() -> Small("Nichts gefunden, das sich übernehmen lässt.", MaterialTheme.colorScheme.error)
                else -> {
                    val lists = h.tasks.map { it.list ?: Task.DEFAULT_LIST }.distinct().size
                    val folders = h.notes.mapNotNull { it.folder }.distinct().size
                    Small(listOfNotNull(
                        (h.notes.size + h.locked.size).takeIf { it > 0 }?.let { anz(it, "Notiz") + if (folders > 0) if (folders == 1) " in 1 Ordner" else " in $folders Ordnern" else "" },
                        h.tasks.size.takeIf { it > 0 }?.let { anz(it, "Aufgabe") + " in " + if (lists == 1) "1 Liste" else "$lists Listen" },
                        h.locked.size.takeIf { it > 0 }?.let { "$it davon gesperrt" }).joinToString(", "))
                    Button(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            runCatching { Switching.takeFile(ctx, h, a.pkg, com.multiapp.data.ArchiveOps.displayName(ctx, uri) ?: "") }
                                .onSuccess { Switching.turn(Page.Arrived(it.id)) }
                                .onFailure { toast(ctx, "Übernehmen fehlgeschlagen: ${ErrorText.of(it)}") }
                            busy = false
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Übernimmt …" else "Übernehmen") }
                }
            }
        }
    }
    OutlinedButton({ if (!Switching.openApp(ctx, a)) toast(ctx, "${a.name} lässt sich nicht öffnen") }, Modifier.fillMaxWidth()) {
        Text(if (a.web != null) "Browser öffnen" else "${a.name} öffnen")
    }
    TextButton({ pick() }, Modifier.fillMaxWidth()) { Text(if (uri == null) "Datei wählen" else "Andere Datei wählen") }
    if (a.pkg == OldApps.NOTEPAD) Lead("Mit Passwort gesperrte Notizen kommen nicht mit. Entsperre sie vorher in Simple Notepad.")
    if (dialog) ForeignImportDialog(onDismiss = { dialog = false }, start = uri, pkg = a.pkg)
}

/** Microsoft To Do: one list after the other (picked 3A). */
@Composable
private fun CopySteps(a: OldApp, apps: List<Switching.Found>) {
    val ctx = LocalContext.current
    AppHead(a, "Eine Liste nach der anderen")
    Box1 {
        a.steps.forEachIndexed { i, t -> StepRow(i + 1, t) }
        Button({ if (!Switching.openApp(ctx, a)) toast(ctx, "${a.name} lässt sich nicht öffnen") }, Modifier.fillMaxWidth()) { Text("To Do öffnen") }
    }
    val m = Switching.state.move(a.pkg)
    if (m != null && m.rows.isNotEmpty()) {
        Head("Schon übernommen")
        Box1 {
            m.rows.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, null, Modifier.size(19.dp), tint = com.multiapp.ui.Status.GUT.fg())
                    Text(r.label, Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Small(anz(r.here, "Aufgabe"))
                }
            }
        }
    }
    OutlinedButton(enabled = m != null, onClick = { Switching.mark(ctx, a.pkg, Status.DONE); if (m != null) Switching.turn(Page.Arrived(m.id)) else Switching.next(apps) },
        modifier = Modifier.fillMaxWidth()) { Text("Das waren alle Listen") }
}

/** Another clock app: the alarm reader of Uhr. */
@Composable
private fun ReadSteps(a: OldApp, apps: List<Switching.Found>) {
    val ctx = LocalContext.current
    var read by remember { mutableStateOf(false) }
    val pictures = rememberAlarmPictures()
    AppHead(a, "Wecker mit Uhrzeit, Tagen und Name")
    Box1 {
        StepRow(1, "Multi-App liest die Wecker vom Bildschirm der alten Uhr", "Dafür fragt Android einmal nach der Bedienungshilfe. Danach schaltet sie sich selbst wieder aus.")
        StepRow(2, "Du prüfst die Liste und übernimmst sie")
        StepRow(3, "Schalte die Wecker in der alten Uhr aus", "Sonst klingeln beide.")
        Button({ read = true }, Modifier.fillMaxWidth()) { Text("Wecker lesen") }
    }
    OutlinedButton({ pictures() }, Modifier.fillMaxWidth()) { Text("Lieber aus Screenshots") }
    if (Switching.state.of(a.pkg) != Status.OPEN) TextButton({ Switching.next(apps) }, Modifier.fillMaxWidth()) { Text("Weiter") }
    else TextButton({ Switching.mark(ctx, a.pkg, Status.DONE); Switching.next(apps) }, Modifier.fillMaxWidth()) { Text("Ich brauche dort keine Wecker") }
    if (read) AlarmReadIntro(a.pkg, onPictures = pictures) { read = false }
}

/** Google Kalender: stays connected, or is copied once (picked 4A+B). */
@Composable
private fun CalendarSteps(a: OldApp, apps: List<Switching.Found>, returns: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++; Store.calVersion++ }
    val may = remember(returns, tick) { CalendarRepo.canRead(ctx) }
    val offline = remember(returns, tick, Store.prefs.calMode) { CalendarRepo.offlineOnly(ctx) }
    val cals by produceState<List<PhoneCal.Source>?>(null, may) { value = if (!may) emptyList() else withContext(Dispatchers.IO) { runCatching { PhoneCal.copy(ctx) }.getOrDefault(emptyList()) } }
    var copy by remember { mutableStateOf(false) }
    var off by remember { mutableStateOf(emptySet<Long>()) }
    var busy by remember { mutableStateOf(false) }
    AppHead(a, "Verbunden lassen oder einmal kopieren?")
    listOf(Triple(false, "Mit Google verbunden lassen", "Bleibt mit deinem Google-Konto und dem PC auf dem gleichen Stand."),
        Triple(true, "Einmal kopieren, dann ohne Google", "Alle Termine liegen danach nur in Multi-App.")).forEach { (v, title, sub) ->
        Surface(shape = rs(18), color = if (copy == v) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.selectable(copy == v) { copy = v }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(copy == v, null)
                Column(Modifier.padding(start = 12.dp)) { Text(title); Small(sub) }
            }
        }
    }
    if (!may) {
        Box1 {
            Note1(Icons.Rounded.Info, "Multi-App darf den Kalender noch nicht lesen.")
            Button({ perm.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)) }, Modifier.fillMaxWidth()) { Text("Kalender erlauben") }
        }
        return
    }
    val l = cals
    if (l == null) { Lead("Lade Kalender …"); return }
    if (l.isEmpty()) {
        Box1 { Note1(Icons.Rounded.Info, "Keine eigenen Termine auf dem Handy gefunden. Prüfe in Google Kalender: Menü › Einstellungen › Allgemein › „Daten mit anderen Apps teilen“ an.") }
    }
    if (!copy) {
        if (offline) Box1 {
            Note1(Icons.Rounded.Info, "Der Kalender steht auf „Nur in Multi-App“ und zeigt deine Google-Termine nicht.")
            Button({ setPrefs(Store.prefs.copy(calMode = 2)); Store.calVersion++ }, Modifier.fillMaxWidth()) { Text("Handy-Kalender anzeigen") }
        }
        if (l.isNotEmpty()) Box1 {
            l.forEach { c ->
                val hidden = offline || c.id in Store.prefs.calHidden
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (hidden) Icons.Rounded.Info else Icons.Rounded.CheckCircle, null, Modifier.size(19.dp), tint = if (hidden) com.multiapp.ui.Status.ACHTUNG.fg() else com.multiapp.ui.Status.GUT.fg())
                    Text(c.name, Modifier.weight(1f).padding(horizontal = 8.dp))
                    if (hidden && !offline) TextButton({ setPrefs(Store.prefs.copy(calHidden = Store.prefs.calHidden - c.id)); Store.calVersion++ }) { Text("Einblenden") }
                    else Small(anz(c.events.size, "Termin"))
                }
            }
        }
        Head("Damit es so bleibt")
        Box1 {
            StepRow(1, "Google Kalender installiert lassen", "Er holt neue Termine aus deinem Google-Konto. Ohne ihn kommt nichts Neues mehr.")
            StepRow(2, "Dort „Daten mit anderen Apps teilen“ an lassen", "Google Kalender › Menü › Einstellungen › Allgemein")
            StepRow(3, "Seine Mitteilungen ausschalten", "Sonst erinnern beide an jeden Termin.") { NotifButton(a.pkg) }
        }
        Button(enabled = l.isNotEmpty() && !offline, onClick = { Switching.mark(ctx, a.pkg, Status.DONE); Switching.next(apps) }, modifier = Modifier.fillMaxWidth()) { Text("Passt so, weiter") }
    } else if (l.isNotEmpty()) {
        val take = l.filter { it.id !in off }
        val odd = remember(take.map { it.id }, l) { take.sumOf { Switching.refused(it.events).size } }
        Box1 {
            Text("Welche Kalender kopieren?")
            l.forEach { c ->
                Row(Modifier.fillMaxWidth().toggleable(c.id !in off, enabled = !busy) { off = if (it) off - c.id else off + c.id }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(c.id !in off, null)
                    Text(c.name, Modifier.weight(1f).padding(horizontal = 12.dp))
                    Small(anz(c.events.size, "Termin"))
                }
            }
            Value("Kopieren nach", "Nur in Multi-App")
            if (odd > 0) Small("Ein paar seltene Wiederholungen (z. B. nach Kalenderwochen) kann der Kalender in Multi-App nicht. Davon betroffen: $odd. Danach siehst du, welche.", com.multiapp.ui.Status.ACHTUNG.fg())
            Button(enabled = take.isNotEmpty() && !busy, onClick = {
                busy = true
                scope.launch {
                    runCatching { Switching.copyCalendars(ctx, take) }
                        .onSuccess { Switching.turn(Page.Arrived(it.id)) }
                        .onFailure { toast(ctx, "Kopieren fehlgeschlagen: ${ErrorText.of(it)}") }
                    busy = false
                }
            }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Kopiert …" else "${anz(take.sumOf { it.events.size }, "Termin")} kopieren") }
        }
        Box1 { Note1(Icons.Rounded.Info, "Danach laufen beide getrennt. Was du am PC oder die Familie in Google einträgt, siehst du hier nicht mehr. Die kopierten Kalender werden hier ausgeblendet, damit nichts doppelt steht.") }
    }
}

@Composable
private fun NotifButton(pkg: String) {
    val ctx = LocalContext.current
    TextButton({
        runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { runCatching { ApkOps.appInfo(ctx, pkg) } }
    }) { Text("Mitteilungen öffnen") }
}

/** Closes the guide and opens [m]; it goes on from the start page or Einstellungen › Sicherung. */
private fun leaveTo(nav: Nav, m: Mod, action: String? = null) { Switching.close(); nav.open(m, action) }

/** Apps with nothing to move, and two checks for Dateimanager+ (picked 5B). */
@Composable
private fun FilesPage(apps: List<Switching.Found>, returns: Int, nav: Nav) {
    val mine = apps.filter { it.app.way == OldWay.NOTHING }
    Lead("Diese Apps haben nur gezeigt, was auf dem Handy liegt. Das sieht Multi-App auch." + if (mine.any { it.app.pkg == OldApps.FILE_MANAGER }) " Zwei Dinge solltest du prüfen." else "")
    mine.forEach { f ->
        Box1 {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(f.app.pkg, 36)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(f.app.name); Small(f.app.what) }
                if (f.app.keep == null) Icon(Icons.Rounded.CheckCircle, null, tint = com.multiapp.ui.Status.GUT.fg())
            }
            if (f.app.pkg == OldApps.FILE_MANAGER) FileManagerChecks(returns, nav)
        }
    }
}

@Composable
private fun FileManagerChecks(returns: Int, nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    val access = remember(returns, tick) { FileOps.hasAccess() }
    var ask by remember { mutableStateOf(false) }
    val bin by produceState<Result<Switching.OldBin?>?>(null, returns, tick) { value = withContext(Dispatchers.IO) { runCatching { Switching.bin(ctx) } } }
    val b = bin?.getOrNull()
    when {
        !access -> {
            Note1(Icons.Rounded.Delete, "Ob im alten Papierkorb noch Dateien liegen, sieht Multi-App erst mit Zugriff auf Dateien.")
            TextButton({ FileOps.askAccess(ctx) { legacy.launch(FileOps.LEGACY_PERMS) } }) { Text("Zugriff erlauben") }
        }
        bin == null -> Small("Prüft den alten Papierkorb …")
        b == null -> Small("Der alte Papierkorb ist leer.")
        else -> {
            Note1(Icons.Rounded.Delete, "Im alten Papierkorb liegen noch ${anz(b.files, "Datei")}, ${fmtSize(b.bytes)}.")
            ButtonRow(listOf(Act("Ansehen") { leaveTo(nav, Mod.DATEIEN, "dir:${b.dirs.first().absolutePath}") }, Act("Löschen …", look = BtnLook.OUTLINED) { ask = true }))
        }
    }
    Note1(Icons.Rounded.Lan, "Server und Cloud musst du neu anmelden. Die Passwörter gibt die alte App nicht her.")
    TextButton({ leaveTo(nav, Mod.DATEIEN, "net") }) { Text("Server hinzufügen") }
    if (ask && b != null) ConfirmDialog("Alten Papierkorb leeren?", "${anz(b.files, "Datei")} (${fmtSize(b.bytes)}) aus dem Papierkorb von Dateimanager+ werden endgültig gelöscht.",
        "Endgültig löschen", { ask = false }) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { Switching.emptyBin(b) }.getOrDefault(false) }
            toast(ctx, if (ok) "Alter Papierkorb geleert" else "Einige Dateien ließen sich nicht löschen")
            tick++
        }
    }
}

/** What was in the file and what is here (picked 6A), and taking it back (7A). */
@Composable
private fun ArrivedPage(m: Move, apps: List<Switching.Found>, nav: Nav) {
    val ctx = LocalContext.current
    var undo by remember { mutableStateOf(false) }
    Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (m.pkg.isNotEmpty()) AppIcon(m.pkg, 48) else IconTile(Icons.Rounded.MoveDown, SwitchGreen, 48.dp)
        Column(Modifier.padding(start = 14.dp)) {
            Text(m.name, style = MaterialTheme.typography.titleMedium)
            Small("Übernommen: ${whenText(m.id)}")
            if (m.file.isNotEmpty()) Small(m.file)
        }
    }
    if (m.undone) { Lead("Diese Übernahme hast du rückgängig gemacht."); return }
    val totals = m.rows.any { it.inFile != null }
    Box1 {
        Row {
            Spacer(Modifier.weight(1f))
            if (totals) HeadCell(if (m.cal != null) "In Google" else if (m.alarms.isNotEmpty()) "Gelesen" else "In der Datei")
            HeadCell("Multi-App"); Spacer(Modifier.width(26.dp))
        }
        m.rows.forEach { r ->
            val ok = r.inFile == null || r.here >= r.inFile
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                if (totals) Text(r.inFile?.toString() ?: "", Modifier.width(76.dp), textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${r.here}", Modifier.width(76.dp), textAlign = TextAlign.End)
                Icon(if (ok) Icons.Rounded.Check else Icons.Rounded.Info, if (ok) "Angekommen" else "Nicht alles angekommen", Modifier.padding(start = 6.dp).size(20.dp),
                    tint = if (ok) com.multiapp.ui.Status.GUT.fg() else com.multiapp.ui.Status.ACHTUNG.fg())
            }
        }
        if (m.twice > 0) Small("${m.twice} davon gab es hier schon, sie wurden nicht doppelt angelegt.")
    }
    if (!totals) Lead("To Do nennt keine Gesamtzahl. Vergleiche kurz, ob alle Listen dabei sind.")
    // series with their own rule (every 2 weeks, last Friday …) come along too (picked 4C): name them, so nobody has to look for them
    val own = remember(m.id) {
        if (m.cal == null) emptyList() else com.multiapp.data.Store.localEvents.filter { e -> e.id in m.events && e.rrule != null && CalendarRepo.repeats.none { it.first == e.rrule } }
    }
    if (own.isNotEmpty()) {
        Head("Auch diese sind dabei")
        Box1 {
            own.take(20).forEach { e -> Column {
                Text(e.title, style = MaterialTheme.typography.bodyMedium)
                Small(com.multiapp.data.EvRules.label(e.rrule.orEmpty(), com.multiapp.data.EvRules.dayOf(e.begin, e.allDay)))
            } }
            if (own.size > 20) Small("+ ${own.size - 20} weitere")
        }
    }
    if (m.missing.isNotEmpty()) {
        Head("Nicht mitgekommen")
        Box1 {
            m.missing.take(50).forEach { x -> Column { if (x.title.isNotEmpty()) Text(x.title, style = MaterialTheme.typography.bodyMedium); Small(x.why) } }
            if (m.missing.size > 50) Small("+ ${m.missing.size - 50} weitere")
            when {
                m.cal != null -> Small("Lege sie in Multi-App neu an, oder blende den Google-Kalender unter Kalender › Kalender auswählen wieder ein.")
                m.pkg == OldApps.NOTEPAD && m.missing.any { it.title.isNotEmpty() } -> Small("Dort entsperren, neue Sicherung machen, nochmal übernehmen. Doppelte werden übersprungen.")
            }
        }
    }
    if (m.cal != null) Box1 { Text("Damit nicht beide erinnern, schalte die Mitteilungen von Google Kalender aus.", style = MaterialTheme.typography.bodyMedium); NotifButton(OldApps.CALENDAR) }
    val left = toDo(apps).any { Switching.state.of(it.app.pkg) == Status.OPEN }
    Button({ if (Switching.state.started > 0) Switching.next(apps) else Switching.close() }, Modifier.fillMaxWidth()) {
        Text(if (Switching.state.started == 0L) "Fertig" else if (left) "Weiter mit der nächsten App" else "Alte Apps aufräumen")
    }
    val (mod, look) = when {
        m.alarms.isNotEmpty() -> Mod.UHR to "Wecker ansehen"
        m.cal != null -> Mod.KALENDER to "Kalender ansehen"
        m.notes.isEmpty() && m.tasks.isNotEmpty() -> Mod.AUFGABEN to "Aufgaben ansehen"
        else -> Mod.NOTIZEN to "Notizen ansehen"
    }
    OutlinedButton({ leaveTo(nav, mod) }, Modifier.fillMaxWidth()) { Text(look) }
    if (m.added > 0) {
        OutlinedButton({ undo = true }, Modifier.fillMaxWidth()) { Text("Diese Übernahme rückgängig") }
        Lead(if (m.alarms.isNotEmpty()) "Nur die Wecker aus dieser App werden gelöscht. Was du danach geändert hast, bleibt."
            else "Nur was aus dieser App kam, geht in den Papierkorb. Was du danach selbst geschrieben oder geändert hast, bleibt.")
    }
    if (undo) ConfirmDialog("Übernahme rückgängig?", "Was aus ${m.name} kam und seitdem gleich geblieben ist, wird wieder entfernt." +
        (if (m.alarms.isEmpty()) " Es liegt danach im Papierkorb." else "") + if (m.cal != null) " Die Google-Kalender werden wieder eingeblendet." else "", "Rückgängig", { undo = false }) {
        val (gone, kept) = Switching.undo(ctx, m)
        toast(ctx, "$gone entfernt" + if (kept > 0) ", $kept geändert und deshalb geblieben" else "")
    }
}

@Composable
private fun HeadCell(label: String) = FitText(label, Modifier.width(76.dp).padding(start = 6.dp), style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)

/** What can go, what still holds something, what must stay (picked 8A), and the reminder (8B). */
@Composable
private fun TidyPage(apps: List<Switching.Found>, returns: Int, nav: Nav) {
    val ctx = LocalContext.current
    val s = Switching.state
    val bin by produceState<Switching.OldBin?>(null, returns) { value = withContext(Dispatchers.IO) { runCatching { Switching.bin(ctx) }.getOrNull() } }
    val by = apps.groupBy { Switching.tidy(it, bin) }
    Lead("Android fragt vor jedem Entfernen nach. Multi-App entfernt nie selbst eine App.")
    by[Switching.Tidy.GO]?.let { l ->
        Head("Kann weg")
        Box1 {
            l.forEach { f ->
                TidyRow(f.app, when {
                    f.app.way == OldWay.CALENDAR -> "Kopiert. Neue Google-Termine kommen dann nicht mehr"
                    f.app.way == OldWay.NOTHING -> f.app.what
                    else -> s.move(f.app.pkg)?.let { counts(it) }?.ifEmpty { null } ?: "Fertig"
                }, if (f.system) "Ausschalten" else "Entfernen") {
                    runCatching { if (f.system) ApkOps.appInfo(ctx, f.app.pkg) else ApkOps.uninstall(ctx, f.app.pkg) }
                        .onFailure { toast(ctx, "Die Einstellungen konnten nicht geöffnet werden") }
                }
            }
            if (l.any { it.system }) Small("Apps, die mit dem Handy kamen, lassen sich nur ausschalten: App-Info › „Deaktivieren“.")
        }
    }
    by[Switching.Tidy.NOT_YET]?.let { l ->
        Head("Noch nicht")
        Box1 {
            l.forEach { f ->
                val b = bin
                if (f.app.way == OldWay.NOTHING && b != null) TidyRow(f.app, "${fmtSize(b.bytes)} im alten Papierkorb", "Ansehen") { Switching.push(Page.Files) }
                else TidyRow(f.app, if (s.of(f.app.pkg) == Status.SKIPPED) "Übersprungen" else "Umzug noch offen", "Umziehen") { Switching.push(Page.App(f.app.pkg, false)) }
            }
        }
    }
    Head("Bitte behalten")
    Box1 {
        by[Switching.Tidy.KEEP].orEmpty().forEach { f -> TidyRow(f.app, f.app.keep ?: "Holt deine Google-Termine", null) { } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Rounded.Storage, MaterialTheme.colorScheme.outline, 36.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text("Kalenderspeicher"); Small("Teil von Android, hält alle Termine") }
            Icon(Icons.Rounded.Lock, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val notif = com.multiapp.ui.rememberNotificationAsk()
    val allowed = remember(returns) { ShotIndex.usageAllowed(ctx) }
    Head("Erinnern")
    Box1 {
        SwitchRow("Nach 14 Tagen erinnern", s.remind) { on ->
            Switching.setRemind(ctx, on)
            if (on) { if (!allowed) ShotIndex.usageSettings(ctx) else notif() }
        }
        Small("Wenn du eine alte App 14 Tage nicht mehr geöffnet hast. Einmal am Tag wird kurz nachgesehen, alles bleibt auf dem Handy.")
        if (s.remind && !allowed) {
            Small("Dafür braucht Multi-App den „Nutzungszugriff“.", com.multiapp.ui.Status.ACHTUNG.fg())
            TextButton({ ShotIndex.usageSettings(ctx) }) { Text("Nutzungszugriff erlauben") }
        } else if (s.remind && !com.multiapp.ui.notificationsAllowed(ctx)) TextButton({ notif() }) { Text("Benachrichtigungen erlauben") }
    }
}

@Composable
private fun TidyRow(a: OldApp, sub: String, act: String?, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AppIcon(a.pkg, 36)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Text(a.name); Small(sub) }
        if (act != null) TextButton(onClick) { Text(act) } else Icon(Icons.Rounded.Lock, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
