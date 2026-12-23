package com.multiapp.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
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
import com.multiapp.data.ChatFiles
import com.multiapp.data.Endings
import com.multiapp.data.FileOps
import com.multiapp.data.NameSearch
import com.multiapp.data.PhoneFiles
import com.multiapp.ui.AppSheet
import com.multiapp.ui.Choice
import com.multiapp.ui.ChoiceSheet
import com.multiapp.ui.rs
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
        "Typ" -> TypeSheet(o.type, folders = true, onDismiss = { sheet = null }) { o.type = it }
        "Größe" -> ChoiceSheet("Größe", NameSearch.SIZES.map { Choice(it, it) }, o.size, onDismiss = { sheet = null }) { o.size = it }
        "Datum" -> ChoiceSheet("Geändert", NameSearch.DATES.map { Choice(it, it) }, o.date, onDismiss = { sheet = null }) { o.date = it }
    }
}

/** The row under „Überall suchen“ (picked 4B): „Alles“ is on while nothing is filtered. Files only as soon as one chip is on. */
@Composable
fun AllSearchChips(o: FileSearchOpts, modifier: Modifier = Modifier) {
    var sheet by remember { mutableStateOf<String?>(null) }
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        item { FilterChip(!o.filtered, { o.reset() }, label = { Text("Alles") }) }
        listOf(Triple("Dateityp", o.type, "Dateityp"), Triple("Größe", o.size, "Größe"), Triple("Datum", o.date, "Datum")).forEach { (name, now, key) ->
            item { FilterChip(now != "Alle", { sheet = key }, label = { Text(if (now == "Alle") name else now) },
                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp)) }) }
        }
    }
    when (sheet) {
        "Dateityp" -> TypeSheet(o.type, folders = false, onDismiss = { sheet = null }) { o.type = it }
        "Größe" -> ChoiceSheet("Größe", NameSearch.SIZES.map { Choice(it, it) }, o.size, onDismiss = { sheet = null }) { o.size = it }
        "Datum" -> ChoiceSheet("Geändert", NameSearch.DATES.map { Choice(it, it) }, o.date, onDismiss = { sheet = null }) { o.date = it }
    }
}

private const val ENDINGS_FIRST = 24

/** „Typ“ (picked 5A+B): the kinds, every file ending on this phone with how many files have it, and a field for any other ending. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TypeSheet(current: String, folders: Boolean, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // null while the phone is being read
    val endings by produceState<List<Pair<String, Int>>?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { Endings.count(PhoneFiles.walk(ctx)) }.getOrDefault(emptyList()) }
    }
    var typed by remember { mutableStateOf("") }
    var all by remember { mutableStateOf(false) }
    val own = Endings.fromField(typed)
    fun pick(t: String) { onPick(t); onDismiss() }
    AppSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().imePadding().padding(bottom = 12.dp)) {
            Text("Typ", style = MaterialTheme.typography.titleLarge)
            Text("Art", Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.labelLarge, color = muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NameSearch.TYPES.filter { folders || it != "Ordner" }.forEach { t -> FilterChip(current == t, { pick(t) }, label = { Text(t) }) }
            }
            Text("Endungen auf diesem Handy", Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.labelLarge, color = muted)
            val l = endings
            if (l == null) Text("Dateien werden gezählt …", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = muted)
            else {
                // while an ending is typed the list shows the ones that fit
                val fit = if (own == null) l else l.filter { it.first.startsWith(own) }
                val show = if (all || own != null) fit.take(300) else fit.take(ENDINGS_FIRST).let { f -> if (Endings.isEnding(current) && f.none { it.first == current }) f + l.filter { it.first == current } else f }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    show.forEach { (e, n) -> FilterChip(current == e, { pick(e) }, label = { Text("$e $n") }) }
                }
                if (!all && own == null && l.size > ENDINGS_FIRST) TextButton(onClick = { all = true }) { Text("Alle zeigen (${l.size})") }
            }
            OutlinedTextField(typed, { typed = it }, Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true, shape = rs(14),
                placeholder = { Text("Endung eingeben, z. B. jar") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                trailingIcon = if (own != null) { { IconButton(onClick = { pick(own) }) { Icon(Icons.Rounded.Check, "Übernehmen") } } } else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { own?.let { pick(it) } }))
        }
    }
}

/** File hits of „Überall suchen“: [done] while false the walk through all folders still goes on, [seen] files looked at so far. */
class FileHits(val files: List<File> = emptyList(), val done: Boolean = true, val seen: Int = 0, val capped: Boolean = false)

/**
 * Looks for files on the whole phone (picked 1B): Android's index and the chat folders answer at once, then every folder is read.
 * [words] is part of the name, a pattern with * and ?, or an ending („.jar“, picked 4A); empty when only the chips decide.
 */
suspend fun searchFiles(ctx: android.content.Context, words: String, o: FileSearchOpts, allowed: (File) -> Boolean, onHits: (FileHits) -> Unit) = withContext(Dispatchers.IO) {
    val ending = Endings.typed(words)
    val name = NameSearch.matcher(words)
    val match: (String) -> Boolean = if (ending != null) { n -> n.endsWith(ending, true) } else name
    val now = System.currentTimeMillis()
    val hits = LinkedHashMap<String, File>()
    fun add(f: File) { if (f.absolutePath !in hits && match(f.name) && (o.type == "Alle" || CatQuery.matchesType(o.type, f)) && f.isFile && allowed(f) && o.fits(f, now)) hits[f.absolutePath] = f }
    // newest first; each date is read once, and the list is only sorted again when there is something new
    var list = emptyList<File>(); var shown = 0
    fun sorted() = if (hits.size == shown) list else hits.values.map { it to it.lastModified() }.sortedByDescending { it.second }.map { it.first }.also { list = it; shown = hits.size }
    suspend fun tell(done: Boolean, seen: Int) { val h = FileHits(sorted(), done, seen, hits.size >= DEEP_MAX); withContext(Dispatchers.Main) { onHits(h) } }
    if (PhoneFiles.known() == null) {
        if (words.isNotBlank() && !NameSearch.isPattern(words)) FileOps.search(ctx, words, 200).forEach { add(it) }
        ChatFiles.others().forEach { add(it) }
        tell(false, 0)
    }
    var seen = 0
    PhoneFiles.walk(ctx) { part, _ ->
        seen += part.size
        for (p in part) { if (hits.size >= DEEP_MAX) break; if (match(p.substringAfterLast('/'))) { ensureActive(); add(File(p)) } }
        tell(false, seen)
    }
    tell(true, seen)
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
