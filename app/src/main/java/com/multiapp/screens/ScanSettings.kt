package com.multiapp.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.multiapp.data.Store
import com.multiapp.data.scan.AutoFormat
import com.multiapp.data.scan.PaperSize
import com.multiapp.data.scan.Preset
import com.multiapp.data.scan.ScanFormat
import com.multiapp.data.scan.ScanMode
import com.multiapp.data.scan.ScanSet
import com.multiapp.data.scan.ScanStore

/** Einstellungen › Dateien › Scanner (mockup item 7 C): every list also offers "Wie zuletzt". */
@Composable
fun ScannerPrefs() {
    val ctx = LocalContext.current
    val s = Store.prefs.scan
    fun set(n: ScanSet) { val p = Store.prefs; setPrefs(p.copy(scan = n)) }
    val last = "Wie zuletzt"

    PrefSwitch("Automatisch auslösen", "Das Foto wird gemacht, sobald die Seite ruhig liegt. Im Scanner jederzeit umschaltbar (Auto / Manuell).", s.auto, def = com.multiapp.data.scan.ScanSet().auto) { set(s.copy(auto = it)) }

    val presets = Preset.entries
    PrefChoice("Start-Filter", "So sehen neue Scans zuerst aus", listOf(last) + presets.map { it.label },
        if (s.filter == ScanSet.LAST) 0 else presets.indexOfFirst { it.name == s.filter } + 1) { i -> set(s.copy(filter = if (i == 0) ScanSet.LAST else presets[i - 1].name)) }

    val home = PaperSize.forCountry(Store.prefs.holCountry)
    val papers = PaperSize.entries
    val paperLabels = listOf(last, "Wie im Land üblich (${home.label})") + papers.map { if (it == PaperSize.LETTER) "Letter (USA, Kanada …)" else it.label }
    val paperSel = when (s.paper) { ScanSet.LAST -> 0; "" -> 1; else -> papers.indexOfFirst { it.name == s.paper } + 2 }
    PrefChoice("Seitengröße", "Papier im PDF und beim Drucken", paperLabels, paperSel) { i ->
        set(s.copy(paper = when (i) { 0 -> ScanSet.LAST; 1 -> ""; else -> papers[i - 2].name }))
    }

    val formats = ScanFormat.entries
    PrefChoice("Format", "Vorauswahl unter „Weiter“", listOf(last) + formats.map { if (it == ScanFormat.PDF) "PDF" else it.label },
        if (s.format == ScanSet.LAST) 0 else formats.indexOfFirst { it.name == s.format } + 1) { i -> set(s.copy(format = if (i == 0) ScanSet.LAST else formats[i - 1].name)) }

    val modes = ScanMode.entries
    PrefChoice("Startmodus", "Dokument, Buch (2 Seiten pro Foto), Ausweis (Vorder- und Rückseite auf einem Blatt) oder Whiteboard",
        listOf(last) + modes.map { it.label },
        if (s.mode == ScanSet.LAST) 0 else modes.indexOfFirst { it.name == s.mode } + 1) { i -> set(s.copy(mode = if (i == 0) ScanSet.LAST else modes[i - 1].name)) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            val name = androidx.documentfile.provider.DocumentFile.fromTreeUri(ctx, uri)?.name ?: "Eigener Ordner"
            set(Store.prefs.scan.copy(dir = uri.toString(), dirName = name))
        }
    }
    PrefChoice("Speicherort", if (s.dir.isEmpty()) "Scans bleiben bearbeitbar („Scan bearbeiten“ im PDF)" else "In einem eigenen Ordner sind PDFs nicht mehr bearbeitbar",
        listOf("Dokumente/Scans", if (s.dir.isEmpty()) "Eigener Ordner …" else s.dirName.ifBlank { "Eigener Ordner" }, "Anderen Ordner wählen …").let { if (s.dir.isEmpty()) it.dropLast(1) else it },
        if (s.dir.isEmpty()) 0 else 1) { i ->
        when {
            i == 0 -> set(s.copy(dir = "", dirName = ""))
            i == 1 && s.dir.isEmpty() || i == 2 -> pick.launch(null)
        }
    }

    // p6 item 8: "Automatisch speichern" as in Docs+ (off by default)
    PrefSwitch("Automatisch speichern", "Jeder fertige Scan wird beim Tippen auf „Weiter“ von selbst gespeichert. Teilen und Drucken gehen danach wie gewohnt.",
        s.autoSave, def = ScanSet().autoSave) { set(s.copy(autoSave = it)) }
    val autoPick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            val name = androidx.documentfile.provider.DocumentFile.fromTreeUri(ctx, uri)?.name ?: "Eigener Ordner"
            set(Store.prefs.scan.copy(autoDir = uri.toString(), autoDirName = name))
        }
    }
    if (s.autoSave) {
        PrefChoice("Ordner fürs automatische Speichern", if (s.autoDir.isEmpty()) "PDFs bleiben bearbeitbar („Scan bearbeiten“)" else "Wird bei jedem Scan dort abgelegt",
            listOf("Dokumente/Scans", if (s.autoDir.isEmpty()) "Eigener Ordner …" else s.autoDirName.ifBlank { "Eigener Ordner" }, "Anderen Ordner wählen …").let { if (s.autoDir.isEmpty()) it.dropLast(1) else it },
            if (s.autoDir.isEmpty()) 0 else 1) { i ->
            when {
                i == 0 -> set(s.copy(autoDir = "", autoDirName = ""))
                i == 1 && s.autoDir.isEmpty() || i == 2 -> autoPick.launch(null)
            }
        }
        val af = AutoFormat.entries
        PrefChoice("Format fürs automatische Speichern", "PDF mit Text ist durchsuchbar", af.map { it.label }, af.indexOf(s.autoFmt()).coerceAtLeast(0)) { i ->
            set(s.copy(autoFormat = af[i].name))
        }
    }

    val kept = remember { runCatching { ScanStore.count(ctx) to ScanStore.bytes(ctx) }.getOrDefault(0 to 0L) }
    if (kept.first > 0) Text("Für „Scan bearbeiten“ aufbewahrt: ${kept.first} Scans, ${android.text.format.Formatter.formatShortFileSize(ctx, kept.second)}. " +
        "Wird ein PDF gelöscht, verschwinden die Fotos nach 31 Tagen von selbst.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
