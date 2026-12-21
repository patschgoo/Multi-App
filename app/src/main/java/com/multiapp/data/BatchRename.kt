package com.multiapp.data

import java.io.File

/**
 * Renaming several files at once (picked 7A, like Dateimanager+): numbering with a pattern or find/replace.
 * Pure, so it is unit-tested; the endings (.jpg …) always stay as they were.
 */
object BatchRename {
    enum class Mode { NUMBER, REPLACE }

    /**
     * New names, in the order of [names]. NUMBER: „Urlaub_###“ → Urlaub_001, Urlaub_002 … (one # = no padding;
     * without # the number is added at the end with „_“). REPLACE: every [find] in the name part (not the ending) becomes [replace].
     */
    fun plan(names: List<String>, mode: Mode, pattern: String, find: String, replace: String, start: Int = 1, ignoreCase: Boolean = true, isDir: (Int) -> Boolean = { false }): List<String> =
        names.mapIndexed { i, n ->
            val dot = if (isDir(i)) -1 else n.lastIndexOf('.').takeIf { it > 0 } ?: -1
            val base = if (dot > 0) n.substring(0, dot) else n
            val ext = if (dot > 0) n.substring(dot) else ""
            when (mode) {
                Mode.NUMBER -> {
                    val num = start + i
                    val p = pattern.trim()
                    val m = Regex("#+").find(p)
                    val nb = if (m == null) (if (p.isEmpty()) base else p) + "_" + num
                        else p.replaceRange(m.range, num.toString().padStart(m.value.length, '0'))
                    nb + ext
                }
                Mode.REPLACE -> (if (find.isEmpty()) base else base.replace(find, replace, ignoreCase)) + ext
            }
        }

    /** Why the plan can't run, or null: empty or bad names, two files getting the same name, or a name taken by another file. */
    fun problem(files: List<File>, newNames: List<String>, exists: (File, String) -> Boolean): String? {
        newNames.forEach { n -> if (n.isBlank() || n == "." || n == ".." || n.contains('/')) return "Ungültiger Name: „$n“" }
        // only files in the same folder can clash (a selection can span folders, e.g. in Bilder or Galerie)
        val dup = files.indices.groupBy { (files[it].parentFile?.absolutePath.orEmpty() + "/" + newNames[it]).lowercase() }
            .filter { it.value.size > 1 }.values.firstOrNull()
        if (dup != null) return "Zwei Dateien im selben Ordner würden „${newNames[dup.first()]}“ heißen"
        val own = files.map { it.absolutePath.lowercase() }.toSet()
        files.forEachIndexed { i, f ->
            val n = newNames[i]
            val target = File(f.parentFile, n)
            if (n != f.name && exists(f, n) && target.absolutePath.lowercase() !in own) return "„$n“ gibt es schon"
        }
        return null
    }

    /**
     * Renames in two steps (first to hidden temporary names), so swapping names like a↔b works.
     * Returns the pairs (old, new) that were renamed; on a failure the rest keeps its old name.
     */
    fun run(files: List<File>, newNames: List<String>): List<Pair<File, File>> {
        val todo = files.indices.filter { files[it].name != newNames[it] }
        val tmp = todo.map { i -> val f = files[i]; i to File(f.parentFile, ".multiapp-ren-${System.nanoTime()}-$i") }
        val moved = tmp.filter { (i, t) -> files[i].renameTo(t) }
        val done = mutableListOf<Pair<File, File>>()
        moved.forEach { (i, t) ->
            val dest = File(files[i].parentFile, newNames[i])
            if (t.renameTo(dest)) done += files[i] to dest
            else if (!t.renameTo(files[i])) {
                // the old name is gone too: never leave the file under its hidden temporary name
                val safe = free(files[i].parentFile!!, newNames[i])
                if (t.renameTo(safe)) done += files[i] to safe
            }
        }
        return done
    }

    /** „name (2).ext“, „name (3).ext“ … the first that doesn't exist yet. */
    private fun free(dir: File, name: String): File {
        val base = name.substringBeforeLast('.'); val ext = name.substringAfterLast('.', "").let { if (it.isEmpty() || !name.contains('.')) "" else ".$it" }
        var n = 2; var f = File(dir, "$base ($n)$ext")
        while (f.exists()) { n++; f = File(dir, "$base ($n)$ext") }
        return f
    }
}
