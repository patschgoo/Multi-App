package com.multiapp.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.multiapp.ui.rs
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.multiapp.data.ArchiveJob
import com.multiapp.data.ArchiveOps
import androidx.compose.runtime.mutableIntStateOf
import com.multiapp.data.NeedsPassword
import com.multiapp.data.Store
import com.multiapp.ui.IconTile
import com.multiapp.ui.Mod
import com.multiapp.ui.ModuleTopBar
import com.multiapp.ui.Nav
import com.multiapp.ui.fmtDate
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.multiapp.data.PackFormat
import com.multiapp.data.WrongPassword
import androidx.compose.material3.FilterChip
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveScreen(nav: Nav) {
    // The same view as Dateien › Archive (like Bibliothek and Musik): your archives, Zuletzt geöffnet, test and unpack,
    // plus Packen / Entpacken … / Testen … for files from elsewhere. Back leaves to the start page.
    FilesScreen(nav, start = com.multiapp.data.Cat.ARCHIVES)
}

/** Name, format and optional password for a new archive. */
@Composable
fun PackDialog(defaultName: String, onDismiss: () -> Unit, onOk: (String, String?, PackFormat) -> Unit) {
    var name by remember { mutableStateOf(defaultName) }
    var fmt by remember { mutableStateOf(PackFormat.ZIP) }
    var usePw by remember { mutableStateOf(false) }
    var pw by remember { mutableStateOf("") }
    var level by remember { mutableIntStateOf(ArchiveOps.level) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Packen") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PackFormat.entries.forEach { f ->
                        FilterChip(selected = fmt == f, onClick = { fmt = f; if (!f.password) usePw = false }, label = { Text(f.label) })
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Archivname") }, singleLine = true, suffix = { Text(".${fmt.ext}") })
                if (fmt.password) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Mit Passwort schützen", Modifier.weight(1f))
                        Switch(usePw, { usePw = it })
                    }
                    if (usePw) OutlinedTextField(pw, { pw = it }, label = { Text("Passwort") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    if (usePw && fmt == PackFormat.SEVEN_Z) Text("7z verschlüsselt auch die Dateinamen.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else Text("TAR packt ohne Kompression und ohne Passwort.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (fmt != PackFormat.TAR) {
                    Text("Kompression", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Speichern", 1 to "Schnell", 5 to "Normal", 9 to "Beste").forEach { (l, n) ->
                            FilterChip(selected = level == l, onClick = { level = l }, label = { Text(n) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && (!usePw || pw.isNotEmpty()), onClick = { ArchiveOps.level = level; onOk(name.trim(), if (usePw) pw else null, fmt) }) { Text("Packen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
