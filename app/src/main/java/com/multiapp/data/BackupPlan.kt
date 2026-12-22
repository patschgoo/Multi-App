package com.multiapp.data

import java.io.File

/** The rules of the backup jobs that need no phone (unit-tested): folder names at the target, when a job is due, what arrived. */
object BackupPlan {
    /**
     * The name of each folder at the target. Two „Bilder“ (phone and SD card) must not end up in one folder: the later
     * one gets its storage's name added. Names already given ([known], also of folders taken out again) stay as they are.
     */
    fun names(folders: List<String>, known: Map<String, String>, storage: (String) -> String): Map<String, String> {
        val out = LinkedHashMap(known)
        for (p in folders) {
            if (p in out) continue
            fun used(n: String) = out.values.any { it.equals(n, ignoreCase = true) }
            val plain = File(p).name.ifEmpty { storage(p) }
            var n = plain
            if (used(n)) n = "$plain (${storage(p)})".replace(Regex("[\\\\/:*?\"<>|]"), "_")
            var i = 2
            while (used(n)) n = "$plain (${i++})"
            out[p] = n
        }
        return out
    }

    fun fatName(n: String): String = n.map { if (it < ' ' || it.code == 127 || it in "\"*/:<>?\\|") '_' else it }.joinToString("")

    private const val H = 3600_000L

    /** [schedule] 1 = täglich, 2 = wöchentlich. A run that failed is due again after one hour instead of a whole period. */
    fun due(schedule: Int, lastRun: Long, lastOk: Boolean, now: Long): Boolean {
        if (schedule !in 1..2) return false
        // the clock was set back: don't wait until it has caught up
        if (lastRun > now + H) return true
        if (!lastOk) return now - lastRun >= H - 5 * 60_000L
        return now - lastRun > if (schedule == 1) 23 * H else 6 * 24 * H + 23 * H
    }

    /** Names of files in [sent] (name to bytes) that [there] doesn't have in full. A size of null is unknown and counts as fine. */
    fun missing(sent: Map<String, Long>, there: Map<String, Long?>): List<String> =
        sent.filter { (n, bytes) -> n !in there || there[n].let { it != null && it != bytes && !(it == 0L && bytes == 0L) } }.keys.toList()

    /** „a.jpg, b.jpg und 3 weitere“ */
    fun some(names: List<String>, max: Int = 3): String =
        names.take(max).joinToString(", ") + if (names.size > max) " und ${names.size - max} weitere" else ""
}
