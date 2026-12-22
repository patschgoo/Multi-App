package com.multiapp.data

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * Files opened from another app are shown from a copy (second check 2A). This remembers where each copy came from, so
 * „Speichern“ in the text editor reaches the real file and not only the copy.
 */
object EditBack {
    class Source(val uri: Uri, /** the file on shared storage, when it is known and can be written */ val file: File?)

    private val from = java.util.concurrent.ConcurrentHashMap<String, Source>()

    fun remember(copy: File, s: Source) { from[copy.absolutePath] = s }
    /** [copy] was taken out of an archive or a mail: there is no place to write back to, the editor asks for one. */
    fun nowhere(copy: File) = remember(copy, Source(Uri.EMPTY, null))
    /** Is [f] only a copy of something opened from elsewhere? */
    fun isCopy(f: File) = from.containsKey(f.absolutePath)
    /** From now on [copy] belongs to the place chosen with „Speichern unter“. */
    fun moveTo(copy: File, uri: Uri) { from[copy.absolutePath] = Source(uri, null) }

    /**
     * Writes [bytes] into the real file behind [copy]. False when that isn't allowed (then the editor asks where to save).
     * Checked by reading the size back. Not on the main thread.
     */
    fun push(ctx: Context, copy: File, bytes: ByteArray): Boolean {
        val s = from[copy.absolutePath] ?: return true
        s.file?.let { f -> if (f.canWrite() && runCatching { TextCodec.writeAtomically(f, bytes) }.isSuccess) return true }
        return write(ctx, s.uri, bytes)
    }

    fun write(ctx: Context, uri: Uri, bytes: ByteArray): Boolean = uri != Uri.EMPTY && runCatching {
        (Backup.openTruncating(ctx, uri) ?: return false).use { it.write(bytes) }
        // some apps accept the write and throw it away: look whether it is really there
        ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().contentEquals(bytes) } ?: true
    }.getOrDefault(false)
}
