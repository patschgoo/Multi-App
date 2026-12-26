package com.multiapp.data

import android.content.Context
import android.media.MediaScannerConnection
import android.provider.MediaStore
import java.io.File

/**
 * Android's own file list (MediaStore) after files left their place. Browsers ask that list whether a download's name is
 * still free, by name only: an entry of a file that was deleted or moved makes the next download "Name (1).apk".
 * Android doesn't notice such changes of an app with all-files access by itself, so it is told here.
 */
object FileIndex {
    /** [f] itself, and for a folder also everything in it. Read it before the files leave. */
    fun pathsOf(f: File): List<String> = if (f.isDirectory) f.walkTopDown().map { it.absolutePath }.toList() else listOf(f.absolutePath)

    /** The same paths while [now] is what lay at [before] until a moment ago. */
    fun pathsBefore(now: File, before: String): List<String> =
        pathsOf(now).map { before + it.removePrefix(now.absolutePath) }

    /** Android looks at [paths] again: entries of missing files go, new files are added. */
    fun changed(ctx: Context, paths: Collection<String>) {
        if (paths.isNotEmpty()) runCatching { MediaScannerConnection.scanFile(ctx.applicationContext, paths.toTypedArray(), null, null) }
    }

    /** Entries of downloads that are gone (deleted or moved earlier, also by other apps) no longer keep their names taken. Off the main thread. */
    fun freeDownloads(ctx: Context) {
        val gone = ArrayList<String>()
        @Suppress("DEPRECATION") val data = MediaStore.MediaColumns.DATA
        ctx.contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(data), null, null, null)?.use { c ->
            while (c.moveToNext()) c.getString(0)?.let { if (!File(it).exists()) gone += it }
        }
        changed(ctx, gone)
    }
}

/** Downloads with a number whose name without it is free again: „AudioVoice (2).apk“ can be „AudioVoice.apk“ (picked 2A). Pure JVM. */
object FreeName {
    // up to two digits, so a year like „Bericht (2025).pdf“ is no number
    private val NUMBERED = Regex("^(.*\\S) ?\\((\\d{1,2})\\)((?:\\.tar)?\\.[A-Za-z0-9]{1,10})$", RegexOption.IGNORE_CASE)
    private val UNFINISHED = setOf("crdownload", "part", "partial", "download", "tmp")

    /** The name without its number, null when [name] has none. */
    fun plain(name: String): String? {
        val m = NUMBERED.find(name) ?: return null
        if (name.substringAfterLast('.').lowercase() in UNFINISHED) return null
        return m.groupValues[1] + m.groupValues[3]
    }

    /**
     * Name to free name for the names of one folder, in the order given. Several numbers of one name, like
     * „Bild (1).jpg“ and „Bild (2).jpg“, are a series and stay as they are.
     */
    fun offers(names: List<String>): List<Pair<String, String>> {
        val taken = names.mapTo(HashSet()) { it.lowercase() }
        val found = names.mapNotNull { n -> plain(n)?.let { n to it } }
        val count = found.groupingBy { it.second.lowercase() }.eachCount()
        return found.filter { (_, p) -> p.lowercase() !in taken && count[p.lowercase()] == 1 }
    }
}
