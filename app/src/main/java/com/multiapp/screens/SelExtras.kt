package com.multiapp.screens

import androidx.compose.runtime.Composable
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
    NameDialog("Umbenennen", f.name) { name ->
        onDismiss()
        val n = name?.trim().orEmpty()
        if (n.isEmpty() || n == f.name) return@NameDialog
        if (n.contains('/')) { toast(ctx, "Der Name darf kein „/“ enthalten"); return@NameDialog }
        val to = File(f.parentFile, n)
        if (to.exists() && !to.path.equals(f.path, ignoreCase = true)) { toast(ctx, "„$n“ gibt es hier schon"); return@NameDialog }
        if (f.renameTo(to)) {
            android.media.MediaScannerConnection.scanFile(ctx, arrayOf(f.absolutePath, to.absolutePath), null, null)
            onDone(to)
        } else toast(ctx, "Umbenennen fehlgeschlagen")
    }
}
