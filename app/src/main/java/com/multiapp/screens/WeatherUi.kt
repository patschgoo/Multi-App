package com.multiapp.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.multiapp.data.Forecast
import com.multiapp.data.Store
import com.multiapp.data.Weather
import com.multiapp.ui.rs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Keeps the forecast fresh while something that shows it is on screen; does nothing while Wetter is off. */
@Composable
fun WeatherWatch() {
    val ctx = LocalContext.current
    val p = Store.prefs
    LaunchedEffect(p.weather, p.weatherTown) {
        while (p.weather && p.weatherTown.isNotEmpty()) { Weather.refresh(ctx); delay(600_000L) }
    }
}

/** „🌨️ 4° / −1°“ next to a day in the calendar (long-run 18B). */
@Composable
fun DayWeather(d: LocalDate, modifier: Modifier = Modifier) {
    if (!Store.prefs.weatherCal) return
    val x = Weather.day(d) ?: return
    Text("${Forecast.sky(x.code).emoji} ${Forecast.span(x)}", modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
}

/** The next days of the chosen town; opened from the Heute card. */
@Composable
fun WeatherDays(onDismiss: () -> Unit) {
    val f = Weather.now
    val fmt = remember { DateTimeFormatter.ofPattern("EE d. MMM", Locale.GERMANY) }
    var town by remember { mutableStateOf(false) }
    if (town) { TownDialog { town = false }; return }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Wetter in ${Weather.town?.name.orEmpty()}") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            f?.days.orEmpty().filterKeys { !it.isBefore(LocalDate.now()) }.forEach { (d, x) ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (d == LocalDate.now()) "Heute" else d.format(fmt), Modifier.width(92.dp))
                    Text(Forecast.sky(x.code).emoji, Modifier.width(32.dp))
                    Text(Forecast.sky(x.code).word + if (x.chance >= 20 && Forecast.sky(x.code).wet) " ${x.chance} %" else "", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    Text(Forecast.span(x))
                }
            }
            Text("Wetterdaten: Open-Meteo.com (CC BY 4.0)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Schließen") } }, dismissButton = { TextButton(onClick = { town = true }) { Text("Ort ändern") } })
}

/** Chooses the town and switches the weather on. */
@Composable
fun TownDialog(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<Weather.Town>?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }
    fun search() {
        if (q.trim().length < 2 || busy) return
        busy = true; hint = null
        scope.launch {
            val l = Weather.find(q)
            busy = false; found = l
            hint = if (l == null) "Keine Verbindung zu open-meteo.com" else if (l.isEmpty()) "Keinen Ort gefunden" else null
        }
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Ort für das Wetter") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Sucht den Ort bei open-meteo.com. Gesendet wird nur, was du hier eingibst.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Stadt oder Postleitzahl") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search() }),
                trailingIcon = { IconButton(onClick = { search() }) { Icon(Icons.Rounded.Search, "Suchen") } })
            if (busy) BusyRow("Wird gesucht …")
            hint?.let { Text(it, Modifier.padding(top = 10.dp)) }
            found.orEmpty().forEach { t ->
                Column(Modifier.fillMaxWidth().clip(rs(12)).clickable {
                    setPrefs(Store.prefs.copy(weather = true, weatherTown = "${t.name}|${t.lat}|${t.lon}")); onDismiss()
                }.padding(12.dp)) {
                    Text(t.name)
                    if (t.more.isNotEmpty()) Text(t.more, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }, confirmButton = { TextButton(enabled = q.trim().length >= 2 && !busy, onClick = { search() }) { Text("Suchen") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } })
}
