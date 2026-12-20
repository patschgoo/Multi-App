package com.multiapp.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.LocalContext
import com.multiapp.ui.toast
import java.io.File

/**
 * „Umbenennen“ from a selection outside Dateien (Galerie, Dokumente, Audio; picked 13A).
 * Never overwrites: if the name is taken in that folder, it says so and keeps the old name.
 */
@Composable
fun RenameFileDialog(f: File, onDismiss: () -> Unit, onDone: (File) -> Unit) {
    val ctx = LocalContext.current
    FileNameDialog(f) { name ->
        onDismiss()
        val n = name?.trim().orEmpty()
        if (n.isEmpty() || n == f.name) return@FileNameDialog
        if (n.contains('/')) { toast(ctx, "Der Name darf kein „/“ enthalten"); return@FileNameDialog }
        val to = File(f.parentFile, n)
        if (to.exists() && !to.path.equals(f.path, ignoreCase = true)) { toast(ctx, "„$n“ gibt es hier schon"); return@FileNameDialog }
        if (f.renameTo(to)) {
            android.media.MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath, to.absolutePath), null, null)
            onDone(to)
        } else toast(ctx, "Umbenennen fehlgeschlagen")
    }
}

/**
 * Rename a file (picked 2A): the keyboard opens, the name without its ending is selected (so typing keeps „.jpg“),
 * and a hint warns when the ending changes, because the file may then not open any more. Folders get the whole name selected.
 */
@Composable
fun FileNameDialog(f: File, title: String = "Umbenennen", onResult: (String?) -> Unit) {
    val name = f.name
    val dot = if (f.isDirectory) -1 else name.lastIndexOf('.').takeIf { it > 0 } ?: -1
    var v by remember { mutableStateOf(TextFieldValue(name, TextRange(0, if (dot > 0) dot else name.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val oldExt = if (dot > 0) name.substring(dot + 1) else ""
    val t = v.text.trim()
    val newExt = t.lastIndexOf('.').takeIf { it > 0 }?.let { t.substring(it + 1) } ?: ""
    val extChanged = !f.isDirectory && oldExt.isNotEmpty() && !newExt.equals(oldExt, ignoreCase = true)
    AlertDialog(
        onDismissRequest = { onResult(null) },
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(v, { v = it }, Modifier.focusRequester(focus), singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (t.isNotEmpty()) onResult(t) }))
                if (extChanged) Text(
                    if (newExt.isEmpty()) "Die Endung „.$oldExt“ fehlt. Die Datei lässt sich dann vielleicht nicht mehr öffnen."
                    else "Die Endung ändert sich von „.$oldExt“ zu „.$newExt“. Die Datei lässt sich dann vielleicht nicht mehr öffnen.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = { onResult(t) }, enabled = t.isNotEmpty()) { Text("OK") } },
        dismissButton = { TextButton(onClick = { onResult(null) }) { Text("Abbrechen") } },
    )
}
