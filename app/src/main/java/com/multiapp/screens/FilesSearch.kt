package com.multiapp.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.multiapp.data.CatQuery
import com.multiapp.data.NameSearch
import com.multiapp.ui.Choice
import com.multiapp.ui.ChoiceSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/** The chips of the name search in a folder (picked feature 1A): „Auch Unterordner“, Typ, Größe, Datum. */
class FileSearchOpts {
    var deep by mutableStateOf(false)
    var type by mutableStateOf("Alle")
    var size by mutableStateOf("Alle")
    var date by mutableStateOf("Alle")
    val filtered: Boolean get() = type != "Alle" || size != "Alle" || date != "Alle"
    fun reset() { deep = false; type = "Alle"; size = "Alle"; date = "Alle" }

    /** Type, size and date of one file (reads the disk only for a chip that is on). */
    fun fits(f: File, now: Long): Boolean {
        if (type != "Alle") {
            if (type == "Ordner") { if (!f.isDirectory) return false }
            else if (f.isDirectory || !CatQuery.matchesType(type, f)) return false
        }
        if (size != "Alle" && (f.isDirectory || !NameSearch.sizeOk(size, f.length()))) return false
        if (date != "Alle" && !NameSearch.dateOk(date, f.lastModified(), now)) return false
        return true
    }
}

/** One row (never two, owner's taste): the switch for sub-folders, then the three filter chips. */
@Composable
fun FileSearchChips(o: FileSearchOpts, modifier: Modifier = Modifier) {
    var sheet by remember { mutableStateOf<String?>(null) }
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        item {
            FilterChip(o.deep, { o.deep = !o.deep }, label = { Text("Auch Unterordner") },
                leadingIcon = { Icon(Icons.Rounded.AccountTree, null, Modifier.size(18.dp)) })
        }
        item { FilterChip(o.type != "Alle", { sheet = "Typ" }, label = { Text(if (o.type == "Alle") "Typ" else o.type) },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) }) }
        item { FilterChip(o.size != "Alle", { sheet = "Größe" }, label = { Text(if (o.size == "Alle") "Größe" else o.size) },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) }) }
        item { FilterChip(o.date != "Alle", { sheet = "Datum" }, label = { Text(if (o.date == "Alle") "Datum" else o.date) },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) }) }
    }
    when (sheet) {
        "Typ" -> ChoiceSheet("Typ", NameSearch.TYPES.map { Choice(it, it) }, o.type, onDismiss = { sheet = null }) { o.type = it }
        "Größe" -> ChoiceSheet("Größe", NameSearch.SIZES.map { Choice(it, it) }, o.size, onDismiss = { sheet = null }) { o.size = it }
        "Datum" -> ChoiceSheet("Geändert", NameSearch.DATES.map { Choice(it, it) }, o.date, onDismiss = { sheet = null }) { o.date = it }
    }
}

/** Hits from the folder and every folder below it; they come in while the walk goes on. */
class DeepHits {
    val files = mutableStateListOf<File>()
    var running by mutableStateOf(false)
    var folders by mutableIntStateOf(0)
    var capped by mutableStateOf(false)
}

private const val DEEP_MAX = 3000

/**
 * Walks [root] and its sub-folders in the background. A new query or chip restarts it (the old walk is cancelled with the
 * effect). Hidden folders only when [hidden]; app-private folders and the app's own bin are left out.
 */
@Composable
fun rememberDeepSearch(root: File, query: String, o: FileSearchOpts, hidden: Boolean): DeepHits {
    val hits = remember(root) { DeepHits() }
    LaunchedEffect(root, query, o.type, o.size, o.date, hidden) {
        hits.files.clear(); hits.folders = 0; hits.capped = false; hits.running = true
        delay(250) // typing: wait for a short pause
        val match = NameSearch.matcher(query)
        val now = System.currentTimeMillis()
        try {
            withContext(Dispatchers.IO) {
                val todo = ArrayDeque<File>().apply { add(root) }
                val buf = ArrayList<File>()
                var last = System.currentTimeMillis()
                var dirs = 0
                var total = 0
                while (todo.isNotEmpty() && total < DEEP_MAX) {
                    ensureActive()
                    val d = todo.removeFirst()
                    dirs++
                    val kids = d.listFiles() ?: continue
                    for (f in kids.sortedBy { it.name.lowercase() }) {
                        if (!hidden && f.name.startsWith(".")) continue
                        val isDir = f.isDirectory
                        if (isDir) {
                            val p = f.absolutePath
                            if (!p.contains("/Android/data") && !p.contains("/Android/obb") && !f.name.startsWith(".Papierkorb")) todo.add(f)
                        }
                        if (match(f.name) && o.fits(f, now)) { buf += f; total++ }
                    }
                    val t = System.currentTimeMillis()
                    if (buf.isNotEmpty() && t - last > 200 || t - last > 400) {
                        val out = ArrayList(buf); buf.clear(); last = t; val n = dirs
                        withContext(Dispatchers.Main) { hits.files.addAll(out); hits.folders = n }
                    }
                }
                val out = ArrayList(buf); val n = dirs; val cap = total >= DEEP_MAX
                withContext(Dispatchers.Main) { hits.files.addAll(out); hits.folders = n; hits.capped = cap }
            }
        } finally {
            hits.running = false
        }
    }
    return hits
}
