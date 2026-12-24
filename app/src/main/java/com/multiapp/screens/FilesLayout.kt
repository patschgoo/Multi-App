package com.multiapp.screens

import com.multiapp.ui.anz

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FiberNew
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.multiapp.data.Cat
import com.multiapp.data.Prefs
import com.multiapp.data.Store
import com.multiapp.data.Volume
import com.multiapp.data.Volumes
import com.multiapp.ui.IconTile
import com.multiapp.ui.Mod

/** What the Dateien overview shows and in which order (Einstellungen › Dateien › Übersicht anpassen, or long-press on the overview). */
object FilesLayout {
    const val BM = "BM"; const val INT = "INT"; const val CATS = "CATS"; const val TOOLS = "TOOLS"; const val RECENT = "RECENT"
    const val TRASH = "TRASH"; const val SCAN = "SCAN"; const val NET = "NET"
    fun vol(v: Volume) = "VOL:" + v.root.absolutePath

    class TileInfo(val key: String, val title: String, val icon: ImageVector, val color: Color)

    private val tileInfo = listOf(
        TileInfo(Cat.DOWNLOADS.name, Cat.DOWNLOADS.title, Icons.Rounded.Download, Color(0xFF3D8BD9)),
        TileInfo(Cat.IMAGES.name, Cat.IMAGES.title, Icons.Rounded.Image, Color(0xFFE8823A)),
        TileInfo(Cat.VIDEOS.name, Cat.VIDEOS.title, Icons.Rounded.Movie, Color(0xFFE04F5F)),
        TileInfo(Cat.AUDIO.name, Cat.AUDIO.title, Icons.Rounded.MusicNote, Color(0xFF9C5FC9)),
        TileInfo(Cat.DOCS.name, Cat.DOCS.title, Icons.Rounded.Description, Color(0xFF4B9E4F)),
        TileInfo(Cat.INSTALL.name, Cat.INSTALL.title, Icons.Rounded.InstallMobile, Color(0xFF3F8F3A)),
        TileInfo(Cat.ARCHIVES.name, Cat.ARCHIVES.title, Icons.Rounded.FolderZip, Mod.ARCHIVE.color),
        TileInfo(Cat.EBOOKS.name, Cat.EBOOKS.title, Icons.AutoMirrored.Rounded.MenuBook, Color(0xFFA1887F)),
        TileInfo(Cat.SCREENSHOTS.name, Cat.SCREENSHOTS.title, Icons.Rounded.Screenshot, Color(0xFF26A69A)),
        TileInfo(Cat.NEW.name, Cat.NEW.title, Icons.Rounded.FiberNew, Color(0xFF5C6BC0)),
        TileInfo(Cat.LARGE.name, Cat.LARGE.title, Icons.Rounded.DataUsage, Color(0xFFEF6C00)),
        TileInfo(TRASH, "Papierkorb", Icons.Rounded.Delete, Color(0xFF757780)),
        TileInfo(SCAN, "Scannen", Icons.Rounded.DocumentScanner, Color(0xFF6B5FC9)),
        TileInfo(NET, "Netzwerk", Icons.Rounded.Lan, Color(0xFF3D8BD9)),
        TileInfo(Cat.WHATSAPP.name, Cat.WHATSAPP.title, Icons.Rounded.Chat, Color(0xFF25A244)),
    ).associateBy { it.key }

    /** Hidden parts and tiles. The WhatsApp tile starts hidden (picked 3A): it is on only while [Prefs.filesWa] is. */
    fun hidden(p: Prefs): Set<String> = if (p.filesWa) p.filesHidden else p.filesHidden + Cat.WHATSAPP.name

    fun info(key: String) = tileInfo[key]

    /** Puts keys that are missing from [saved] (new volumes, new tiles) at their standard place. */
    private fun merge(saved: List<String>, present: List<String>): List<String> {
        val out = saved.filter { it in present }.toMutableList()
        present.forEachIndexed { i, k ->
            if (k !in out) {
                val before = present.take(i).lastOrNull { it in out }
                out.add(if (before == null) 0 else out.indexOf(before) + 1, k)
            }
        }
        return out
    }

    /** The parts in their order, hidden ones included. */
    fun parts(p: Prefs, vols: List<Volume>): List<String> {
        val present = listOf(BM, INT) + vols.filter { it.removable }.map { vol(it) } + listOfNotNull(CATS, TOOLS.takeIf { p.filesTools == 0 }, RECENT)
        return merge(p.filesParts, present)
    }

    /** The tiles in their order, hidden ones included; Scannen and Netzwerk only when they are tiles. */
    fun tiles(p: Prefs): List<String> {
        val present = tileInfo.keys.filter { ((it != SCAN && it != NET) || p.filesTools == 1) && (it != Cat.WHATSAPP.name || com.multiapp.data.ChatFiles.hasWhatsApp()) }
        return merge(p.filesTiles, present)
    }

    fun partName(key: String, vols: List<Volume>) = when {
        key == BM -> "Lesezeichen"
        key == INT -> "Interner Speicher"
        key == CATS -> "Kacheln"
        key == TOOLS -> "Scannen und Netzwerk"
        key == RECENT -> "Zuletzt"
        else -> vols.firstOrNull { vol(it) == key }?.name ?: "Speicher"
    }

    fun partIcon(key: String, vols: List<Volume>): ImageVector = when {
        key == BM -> Icons.Rounded.Bookmarks
        key == INT -> Icons.Rounded.PhoneAndroid
        key == CATS -> Icons.Rounded.GridView
        key == TOOLS -> Icons.Rounded.DocumentScanner
        key == RECENT -> Icons.Rounded.History
        vols.firstOrNull { vol(it) == key }?.usb == true -> Icons.Rounded.Usb
        else -> Icons.Rounded.SdCard
    }

    fun set(p: Prefs) { Store.prefs = p; Store.save() }
    /** The Downloads tile: all files by day, or the normal folder. The day list always comes back as such, not as a plain file list. */
    fun withDownloadsDays(p: Prefs, days: Boolean) = p.copy(downloadsDays = days, catAsFiles = if (days) p.catAsFiles - Cat.DOWNLOADS.name else p.catAsFiles)
    fun toggle(key: String) { val p = Store.prefs; if (key == Cat.WHATSAPP.name) set(p.copy(filesWa = !p.filesWa)) else set(p.copy(filesHidden = if (key in p.filesHidden) p.filesHidden - key else p.filesHidden + key)) }
    /** The tiles as the overview shows them: own order, or by use when that is on (Einstellungen › Bedienung). */
    fun shownTiles(p: Prefs): List<String> = com.multiapp.data.ByUse.sort(com.multiapp.data.ByUse.FILES, tiles(p)) { it }
    /** [from] and [to] are places in [shownTiles]; while sorting by use, asks first. */
    fun moveTile(from: Int, to: Int) {
        byUseMove(com.multiapp.data.ByUse.FILES, shownTiles(Store.prefs), from, to) { set(Store.prefs.copy(filesTiles = it)) }
    }
    fun movePart(vols: List<Volume>, from: Int, to: Int) {
        val o = parts(Store.prefs, vols).toMutableList()
        if (from !in o.indices || to !in o.indices) return
        o.add(to, o.removeAt(from)); set(Store.prefs.copy(filesParts = o))
    }
    fun reset() {
        val d = Prefs()
        set(Store.prefs.copy(filesParts = d.filesParts, filesTiles = d.filesTiles, filesHidden = d.filesHidden, filesWa = d.filesWa, filesPerRow = d.filesPerRow,
            filesTools = d.filesTools, filesRecent = d.filesRecent, filesCounts = d.filesCounts, filesCompact = d.filesCompact))
    }
    val RECENT_COUNTS = listOf(3, 5, 10)
}

/** "Dateien anpassen": parts and tiles with eye + arrows, like Startseite anpassen. */
@Composable
fun FilesLayoutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fertig") } },
        dismissButton = { TextButton(onClick = { FilesLayout.reset() }) { Text("Standard") } },
        title = { Text("Dateien anpassen") },
        text = { com.multiapp.ui.DragScrollColumn { FilesLayoutContent() } },
    )
}

@Composable
private fun EditRow(icon: @Composable () -> Unit, title: String, hidden: Boolean, onEye: () -> Unit, handle: @Composable () -> Unit = {},
                    pin: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        icon()
        Text(title, Modifier.weight(1f).padding(start = 10.dp), color = if (hidden) MaterialTheme.colorScheme.outline else Color.Unspecified)
        IconButton(onClick = onEye, modifier = Modifier.size(36.dp)) {
            Icon(if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (hidden) "Einblenden" else "Ausblenden")
        }
        pin()
        handle()
    }
}

@Composable
fun FilesLayoutContent() {
    val ctx = LocalContext.current
    val p = Store.prefs
    val vols = androidx.compose.runtime.remember { Volumes.all(ctx) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Label("Bereiche", 0)
    val parts = FilesLayout.parts(p, vols)
    com.multiapp.ui.DragRows(parts, { a, b -> FilesLayout.movePart(vols, a, b) }) { _, k, handle ->
        EditRow({ Icon(FilesLayout.partIcon(k, vols), null, Modifier.size(26.dp), tint = muted) }, FilesLayout.partName(k, vols), k in FilesLayout.hidden(p),
            { FilesLayout.toggle(k) }, handle)
    }
    if (parts.none { it.startsWith("VOL:") })
        Text("SD-Karte und USB-Stick erscheinen hier, sobald sie eingesteckt sind.", style = MaterialTheme.typography.bodySmall, color = muted)

    Label("Scannen und Netzwerk")
    ChoiceRow(listOf("Karten", "Kacheln", "Oben in der Leiste"), p.filesTools) { FilesLayout.set(Store.prefs.copy(filesTools = it)) }
    if (p.filesTools != 1) listOf(FilesLayout.SCAN, FilesLayout.NET).forEach { k ->
        val info = FilesLayout.info(k)!!
        EditRow({ IconTile(info.icon, info.color, 26.dp) }, info.title, k in FilesLayout.hidden(p), { FilesLayout.toggle(k) })
    }

    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Kacheln", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        if (p.filesTiles.isNotEmpty()) TextButton(onClick = { com.multiapp.data.ByUse.clearPins(com.multiapp.data.ByUse.FILES); FilesLayout.set(Store.prefs.copy(filesTiles = emptyList())) }) { Text("Standard-Reihenfolge") }
    }
    Text("Pro Reihe", style = MaterialTheme.typography.bodySmall, color = muted)
    ChoiceRow(listOf("3", "4", "5"), p.filesPerRow - 3) { FilesLayout.set(Store.prefs.copy(filesPerRow = it + 3)) }
    SwitchRow("Anzahl unter den Kacheln", p.filesCounts) { FilesLayout.set(Store.prefs.copy(filesCounts = it)) }
    ByUseSwitch(com.multiapp.data.ByUse.FILES, onText = "Die Kacheln, die du am meisten öffnest, stehen vorn. Deine eigene Reihenfolge gilt wieder, wenn du es ausschaltest.",
        offText = "Aus: Die Kacheln bleiben in der Reihenfolge unten.")
    com.multiapp.ui.DragRows(FilesLayout.shownTiles(p), FilesLayout::moveTile) { _, k, handle ->
        val info = FilesLayout.info(k) ?: return@DragRows
        EditRow({ IconTile(info.icon, info.color, 26.dp) }, info.title, k in FilesLayout.hidden(p), { FilesLayout.toggle(k) }, handle,
            pin = { ByUsePin(com.multiapp.data.ByUse.FILES, k, info.title) })
    }

    Label("Speicher")
    SwitchRow("Kompakt: alle Speicher in einer Karte", p.filesCompact) { FilesLayout.set(Store.prefs.copy(filesCompact = it)) }

    Label("Zuletzt")
    ChoiceRow(FilesLayout.RECENT_COUNTS.map { "${anz(it, "Datei")}" }, FilesLayout.RECENT_COUNTS.indexOf(p.filesRecent).coerceAtLeast(0)) {
        FilesLayout.set(Store.prefs.copy(filesRecent = FilesLayout.RECENT_COUNTS[it]))
    }
    Box(Modifier.padding(top = 8.dp)) {
        Text("Tipp: Auf der Dateien-Übersicht etwas lange drücken, um direkt dort anzuordnen.", style = MaterialTheme.typography.bodySmall, color = muted)
    }
}

/** Row in Einstellungen › Dateien that opens the editor. */
@Composable
fun FilesLayoutPref() {
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val p = Store.prefs
    val hidden = p.filesHidden.size
    PrefValue("Übersicht anpassen", if (hidden > 0) "$hidden ausgeblendet" else "Alles sichtbar",
        "Bereiche und Kacheln ein- und ausblenden, Reihenfolge, Kacheln pro Reihe, Scannen und Netzwerk, Zuletzt") { open = true }
    if (open) FilesLayoutDialog { open = false }
}
