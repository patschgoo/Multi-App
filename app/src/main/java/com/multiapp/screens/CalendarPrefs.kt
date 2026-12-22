package com.multiapp.screens

import com.multiapp.ui.choice
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.multiapp.data.CalendarRepo
import com.multiapp.data.Holidays
import com.multiapp.data.Period
import com.multiapp.data.Store
import com.multiapp.ui.DatePick
import com.multiapp.ui.deLong
import java.time.LocalDate

/** Country picker over every country. Countries without offline rules are marked: their holidays are downloaded once. */
@Composable
fun CountryPicker(title: String, allowNone: Boolean = false, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val all = remember { Holidays.allCountries() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                com.multiapp.ui.SearchBox(q, { q = it }, "Land suchen", outer = androidx.compose.foundation.layout.PaddingValues(0.dp))
                Text("Länder mit „online“ haben keine eingebauten Regeln: ihre Feiertage kommen einmal pro Jahr aus dem Internet (date.nager.at), wenn du das erlaubst. Alle anderen funktionieren offline.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp))
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    if (allowNone && q.isBlank()) item {
                        Text("Keine Feiertage", Modifier.fillMaxWidth().clickable { onPick("") }.padding(vertical = 10.dp))
                    }
                    val list = all.filter { q.isBlank() || Holidays.countryName(it).contains(q.trim(), true) || it.equals(q.trim(), true) }
                        .sortedBy { if (it in Holidays.OFFLINE) 0 else 1 }
                    items(list) { cc ->
                        Row(Modifier.fillMaxWidth().clickable { onPick(cc) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(Holidays.countryName(cc), Modifier.weight(1f))
                            if (cc !in Holidays.OFFLINE) Text("online", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

private val PERIOD_COLORS = listOf(0xFFE0A100, 0xFF2E9E5B, 0xFF3E8BFF, 0xFF8E6CEF, 0xFFE5484D, 0xFF00A2C7).map { it.toInt() }
private val PERIOD_COLOR_NAMES = listOf("Gelb", "Grün", "Blau", "Lila", "Rot", "Türkis")

/** Country, region, kinds of days and more countries. Also a step of the first-start setup. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HolidayPrefs() {
    val p = Store.prefs
    var dlg by remember { mutableStateOf("") }
    PrefValue("Land", if (p.holCountry.isEmpty()) "Keins" else Holidays.countryName(p.holCountry)) { dlg = "country" }
    Holidays.REGIONS[p.holCountry]?.let { regs ->
        PrefChoice("Bundesland / Region", "Regionale Feiertage (z. B. Fronleichnam)", listOf("Nur landesweite") + regs.map { it.second },
            regs.indexOfFirst { it.first == p.holRegion } + 1) { i -> setPrefs(p.copy(holRegion = if (i == 0) "" else regs[i - 1].first)) }
    }
    Text("Welche Tage anzeigen", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp))
    Holidays.KINDS.forEach { (k, label) ->
        Row(Modifier.fillMaxWidth().clickable { setPrefs(p.copy(holKinds = if (k in p.holKinds) p.holKinds - k else p.holKinds + k)) },
            verticalAlignment = Alignment.CenterVertically) {
            Checkbox(k in p.holKinds, { on -> setPrefs(p.copy(holKinds = if (on) p.holKinds + k else p.holKinds - k)) })
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(Holidays.KIND_COLORS.getValue(k))))
            Text(label, Modifier.padding(start = 8.dp))
        }
    }
    Text("Islamische Feste können je nach Mondsichtung um einen Tag abweichen. Einzelne Tage blendest du im Kalender aus: Tag antippen › „Diesen Tag ausblenden“.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (p.holHidden.isNotEmpty()) PrefValue("Ausgeblendete Tage", "${p.holHidden.size} · alle zeigen") { setPrefs(p.copy(holHidden = emptySet())) }
    Text("Feiertage weiterer Länder (eigene Farbe)", Modifier.padding(top = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        p.holExtra.forEach { cc ->
            InputChip(true, { setPrefs(p.copy(holExtra = p.holExtra - cc)) }, label = { Text(Holidays.countryName(cc)) },
                trailingIcon = { Icon(Icons.Rounded.Close, "Entfernen", Modifier.size(16.dp)) })
        }
        InputChip(false, { dlg = "extra" }, label = { Text("Land hinzufügen") }, leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(16.dp)) })
    }
    // a country without offline rules: ask once whether its holidays may be loaded from the internet
    var askOnline by remember { mutableStateOf<String?>(null) }
    fun picked(cc: String) { if (cc.isNotEmpty() && cc !in Holidays.OFFLINE && !Store.prefs.holOnline) askOnline = cc }
    when (dlg) {
        "country" -> CountryPicker("Feiertage für", allowNone = true, onDismiss = { dlg = "" }) { cc ->
            dlg = ""; setPrefs(p.copy(holCountry = cc, holRegion = "")); picked(cc)
        }
        "extra" -> CountryPicker("Weiteres Land", onDismiss = { dlg = "" }) { cc ->
            dlg = ""; if (cc.isNotEmpty() && cc !in p.holExtra) { setPrefs(p.copy(holExtra = p.holExtra + cc)); picked(cc) }
        }
    }
    askOnline?.let { cc ->
        AlertDialog(
            onDismissRequest = { askOnline = null },
            title = { Text("Feiertage aus dem Internet laden?") },
            text = { Text("Für ${Holidays.countryName(cc)} hat Multi-App keine eingebauten Regeln. Die Feiertage kommen dann einmal pro Jahr von date.nager.at. Das schaltet „Feiertage für weitere Länder laden“ unter Online-Funktionen ein.") },
            confirmButton = { TextButton(onClick = { askOnline = null; setPrefs(Store.prefs.copy(holOnline = true)) }) { Text("Laden") } },
            dismissButton = { TextButton(onClick = { askOnline = null }) { Text("Nicht laden") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarPrefs() {
    val ctx = LocalContext.current
    val p = Store.prefs
    var dlg by remember { mutableStateOf("") }
    var periodEdit by remember { mutableStateOf<Pair<Int, Period>?>(null) }

    // Which calendar: the choice from the Einrichtung, kept as a setting
    var permTick by remember { mutableStateOf(0) }
    val calPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permTick++; Store.calVersion++ }
    fun setMode(m: Int) {
        setPrefs(Store.prefs.copy(calMode = m))
        Store.settings = Store.settings.copy(lastCal = if (m == 0) null else com.multiapp.data.LocalCal.ID); Store.save()
        if (m != 1 && !CalendarRepo.canRead(ctx)) calPerm.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
        Store.calVersion++
    }
    androidx.compose.runtime.key(permTick) {
        val mode = CalendarRepo.mode(ctx)
        Text("Termine", fontWeight = FontWeight.Medium)
        PrefChoice("Welche Termine", null, listOf("Handy-Kalender", "Nur in Multi-App (offline)", "Beides"), mode) { setMode(it) }
        if (mode == 1 || !CalendarRepo.canRead(ctx))
            TextButton(onClick = { setMode(if (mode == 1) 2 else mode) }) { Text("Handy-Kalender verbinden") }
        // per-calendar show/hide (picked 3A): only in Multi-App, the phone's calendar app is not changed
        val hiddenN = p.calHidden.size
        Row(Modifier.fillMaxWidth().clip(com.multiapp.ui.rs(10)).clickable { dlg = "cals" }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Angezeigte Kalender")
                Text(if (hiddenN == 0) "Alle Kalender werden angezeigt" else "$hiddenN ausgeblendet (nur in Multi-App)",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (dlg == "cals") CalendarsDialog { dlg = "" }
    HorizontalDivider(Modifier.padding(vertical = 10.dp))

    Text("Feiertage und besondere Tage", fontWeight = FontWeight.Medium)
    HolidayPrefs()
    HorizontalDivider(Modifier.padding(vertical = 10.dp))

    Text("Ansicht", fontWeight = FontWeight.Medium)
    Label("Termine im Monat als", 4)
    ChoiceRow(listOf("Punkte", "Balken", "Titel"), Store.look.calMarks) { setLook(Store.look.copy(calMarks = it)) }
    PrefSwitch("Wochenenden hervorheben", null, Store.look.weekendTint, def = com.multiapp.data.Look().weekendTint) { setLook(Store.look.copy(weekendTint = it)) }
    PrefSwitch("Vergangene Tage abdunkeln", null, Store.look.dimPast, def = com.multiapp.data.Look().dimPast) { setLook(Store.look.copy(dimPast = it)) }
    PrefSwitch("Kalenderwochen anzeigen", "KW-Spalte links in der Monatsansicht", p.showKw, def = com.multiapp.data.Prefs().showKw) { setPrefs(p.copy(showKw = it)) }
    val hours = listOf(40 to "Klein", 56 to "Normal", 72 to "Groß")
    PrefChoice("Stundenhöhe", "Woche, 3 Tage und Tag. Mit zwei Fingern auseinanderziehen geht auch.", hours.map { it.second },
        hours.indexOfFirst { it.first == p.hourH }.let { if (it < 0) hours.indices.minBy { i -> kotlin.math.abs(hours[i].first - p.hourH) } else it },
        def = 1) { setPrefs(p.copy(hourH = hours[it].first)) }
    PrefChoice("Ganztägiges oben", "In Woche, 3 Tage und Tag: Termine, Feiertage und Aufgaben ohne Uhrzeit", listOf("Alle zeigen", "Drei zeigen, dann „+2“ zum Antippen"), if (p.allDayAll) 0 else 1, def = 0) { setPrefs(p.copy(allDayAll = it == 0)) }
    PrefChoice("Jahresansicht", null, listOf("Alle 12 Monate auf einen Blick", "Größere Monate, zwei pro Reihe"), p.yearLayout,
        def = com.multiapp.data.Prefs().yearLayout) { setPrefs(p.copy(yearLayout = it)) }
    val starts = listOf(1 to "Montag", 7 to "Sonntag", 6 to "Samstag")
    PrefChoice("Woche beginnt am", null, starts.map { it.second }, starts.indexOfFirst { it.first == p.weekStart }.coerceAtLeast(0)) {
        setPrefs(p.copy(weekStart = starts[it].first))
    }
    PrefSwitch("Schulferien", "Lädt die Ferien für dein Land und deine Region aus dem Internet (openholidaysapi.org). Ausgeschaltet wird nichts geladen.",
        p.schoolHol) { setPrefs(p.copy(schoolHol = it)) }
    if (p.schoolHol && Holidays.REGIONS[p.holCountry] != null && p.holRegion.isEmpty())
        Text("Tipp: Wähle oben dein Bundesland, sonst erscheinen die Ferien aller Regionen.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error)
    PrefSwitch("Eigene Zeiträume", "Urlaub, Betriebsferien, Semester … als farbiger Balken im Kalender", p.ownPeriodsOn, def = com.multiapp.data.Prefs().ownPeriodsOn) { setPrefs(p.copy(ownPeriodsOn = it)) }
    if (p.ownPeriodsOn) {
        p.periods.forEachIndexed { i, per ->
            Row(Modifier.fillMaxWidth().clickable { periodEdit = i to per }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(per.color)))
                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                    Text(per.name)
                    Text(LocalDate.ofEpochDay(per.from).deLong() + " – " + LocalDate.ofEpochDay(per.to).deLong(),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        TextButton(onClick = {
            val t = LocalDate.now().toEpochDay()
            periodEdit = -1 to Period("Urlaub", t, t + 6, PERIOD_COLORS[p.periods.size % PERIOD_COLORS.size])
        }) { Icon(Icons.Rounded.Add, null); Text("Zeitraum hinzufügen") }
    }
    // which names count as Urlaub for events from other calendars (bugs 15B, words in several languages 15C)
    PrefValue("Urlaubs-Wörter", (p.awayWords ?: com.multiapp.data.Away.DEFAULT_WORDS).joinToString(", ").ifEmpty { "Keine" },
        "Termine und Zeiträume mit einem dieser Wörter im Namen zählen als Urlaub") { dlg = "awayWords" }
    if (dlg == "awayWords") AwayWordsDialog(p.awayWords, onDismiss = { dlg = "" }) { w ->
        setPrefs(Store.prefs.copy(awayWords = w)); dlg = ""
        awayChanged(ctx)
    }
    // picked together 8A / 20A / 15A
    TogetherCalendarPrefs()
    HorizontalDivider(Modifier.padding(vertical = 10.dp))

    Text("Neue Termine", fontWeight = FontWeight.Medium)
    Text("Erinnerungen", Modifier.padding(top = 6.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        p.evReminders.forEach { m ->
            InputChip(true, { setPrefs(p.copy(evReminders = p.evReminders - m)) }, label = { Text(reminderLabel(m, false)) },
                trailingIcon = { Icon(Icons.Rounded.Close, "Entfernen", Modifier.size(16.dp)) })
        }
        Box {
            InputChip(false, { dlg = "rem" }, label = { Text(if (p.evReminders.isEmpty()) "Keine · hinzufügen" else "Hinzufügen") },
                leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(16.dp)) })
            DropdownMenu(dlg == "rem", { dlg = "" }) {
                reminderChoices.mapNotNull { it.first }.filter { it !in p.evReminders }.forEach { m ->
                    DropdownMenuItem(text = { Text(reminderLabel(m, false)) }, onClick = { dlg = ""; setPrefs(p.copy(evReminders = (p.evReminders + m).sorted())) })
                }
            }
        }
    }
    AllDayRemPref()
    val durs = listOf(15, 30, 45, 60, 90, 120)
    PrefChoice("Dauer", null, durs.map { if (it < 60) "$it Min." else if (it % 60 == 0) "${it / 60} Std." else "${it / 60},5 Std." },
        durs.indexOf(p.evDuration).coerceAtLeast(0)) { setPrefs(p.copy(evDuration = durs[it])) }
    val cals = remember { runCatching { CalendarRepo.writableCalendars(ctx) }.getOrDefault(emptyList()) }
    if (cals.size > 1) PrefChoice("Kalender", null, listOf("Zuletzt verwendeter") + cals.map { it.name },
        cals.indexOfFirst { it.id == p.evCalendar } + 1) { i -> setPrefs(p.copy(evCalendar = if (i == 0) -1 else cals[i - 1].id)) }

    periodEdit?.let { (i, per) -> PeriodDialog(per, i >= 0, onDismiss = { periodEdit = null }, onDelete = {
        setPrefs(Store.prefs.copy(periods = Store.prefs.periods.filterIndexed { k, _ -> k != i })); periodEdit = null
        awayChanged(ctx)
    }) { np ->
        val l = Store.prefs.periods
        setPrefs(Store.prefs.copy(periods = if (i < 0) l + np else l.mapIndexed { k, o -> if (k == i) np else o }))
        awayChanged(ctx)
        periodEdit = null
    } }
}

/** When all-day events remind; also on the „Einfach“ page of Erinnerungen. */
@Composable
internal fun AllDayRemPref() {
    val p = Store.prefs
    PrefChoice("Erinnerung bei ganztägigen Terminen", null, listOf("Keine") + allDayReminderChoices.map { reminderLabel(it, true) },
        allDayReminderChoices.indexOf(p.allDayRem) + 1) { i -> setPrefs(p.copy(allDayRem = if (i == 0) -1 else allDayReminderChoices[i - 1])) }
}

@Composable
private fun PeriodDialog(p: Period, existing: Boolean, onDismiss: () -> Unit, onDelete: () -> Unit, onSave: (Period) -> Unit) {
    var name by remember { mutableStateOf(p.name) }
    var from by remember { mutableStateOf(LocalDate.ofEpochDay(p.from)) }
    var to by remember { mutableStateOf(LocalDate.ofEpochDay(p.to)) }
    var color by remember { mutableStateOf(p.color) }
    var pick by remember { mutableStateOf("") }
    // „Zählt als Urlaub“ (bugs 15A/B): follows the name until switched by hand
    var away by remember { mutableStateOf(p.away) }
    val awayShown = away ?: com.multiapp.data.Away.isAwayName(name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing) "Zeitraum ändern" else "Neuer Zeitraum") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                PrefValue("Von", from.deLong()) { pick = "from" }
                PrefValue("Bis", to.deLong()) { pick = "to" }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PERIOD_COLORS.forEachIndexed { i, c ->
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(Color(c))
                            .border(if (c == color) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                            .choice(PERIOD_COLOR_NAMES.getOrElse(i) { "Farbe ${i + 1}" }, c == color) { color = c },
                            contentAlignment = Alignment.Center) { if (c == color) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = Color.White) }
                    }
                }
                PrefSwitch("Zählt als Urlaub", "Wecker mit „Nicht im Urlaub“ bleiben still", awayShown) { away = it }
                if (existing) TextButton(onClick = onDelete) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onSave(Period(name.trim(), minOf(from, to).toEpochDay(), maxOf(from, to).toEpochDay(), color, awayShown))
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
    when (pick) {
        "from" -> DatePick(from, { pick = "" }) { from = it; if (to.isBefore(it)) to = it; pick = "" }
        "to" -> DatePick(to, { pick = "" }) { to = it; pick = "" }
    }
}

/** Edits the Urlaubs-Wörter, one per line or split by commas; „Standard“ goes back to the built-in list (null). */
@Composable
private fun AwayWordsDialog(words: List<String>?, onDismiss: () -> Unit, onSave: (List<String>?) -> Unit) {
    val def = com.multiapp.data.Away.DEFAULT_WORDS
    var text by remember { mutableStateOf((words ?: def).joinToString(", ")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Urlaubs-Wörter") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Mit Komma trennen. Ein Wort zählt auch in längeren Namen („Ferien“ in „Sommerferien“), sehr kurze Wörter nur am Wortanfang.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp), label = { Text("Wörter") })
                TextButton(onClick = { text = def.joinToString(", ") }) { Text("Standard") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val l = text.split(',', '\n', ';').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
                onSave(if (l == def) null else l)
            }) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** Own Urlaub periods changed: alarms with „Nicht im Urlaub“ and habit reminders are set again (picked together 8A). */
private fun awayChanged(ctx: android.content.Context) {
    com.multiapp.data.Away.refresh(ctx, force = true)
    runCatching { if (com.multiapp.data.Clock.alarms.any { it.noVacation }) com.multiapp.data.ClockAlarms.rescheduleAll(ctx) }
    runCatching { com.multiapp.data.Habits.scheduleAll(ctx) }
}
