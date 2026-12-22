package com.multiapp.data.net

import java.io.InputStream

/**
 * Uploads that never touch a file already on the server before the new one has fully arrived: the upload goes to a
 * hidden part file first, then the old file steps aside, the new one takes its name, and only then the old one goes.
 * Cancelling or a lost connection only removes the part file.
 */
object SafeUpload {
    enum class Clash { REPLACE, KEEP_BOTH, SKIP }

    fun partName(name: String) = ".$name.multiapp-part"
    private fun oldName(name: String) = ".$name.multiapp-alt"

    /** The entry in [there] that has the same name as [name] on this server, or null. */
    fun clash(name: String, there: List<RFile>, ignoreCase: Boolean): RFile? =
        there.firstOrNull { it.name == name } ?: if (ignoreCase) there.firstOrNull { it.name.equals(name, ignoreCase = true) } else null

    /** „Bericht.pdf“ → „Bericht (2).pdf“, the first one that is free. */
    fun freeName(name: String, taken: Collection<String>): String {
        fun used(n: String) = taken.any { it.equals(n, ignoreCase = true) }
        if (!used(name)) return name
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        var i = 2
        while (used("${name.substring(0, dot)} ($i)${name.substring(dot)}")) i++
        return "${name.substring(0, dot)} ($i)${name.substring(dot)}"
    }

    /**
     * Puts the content of [open] as [name] into [dir]. [old] is the file that is replaced (null = nothing there).
     * [open] can be asked twice (servers that can't rename). Returns the bytes sent.
     */
    fun put(r: Remote, dir: String, name: String, old: RFile?, size: Long = -1, open: () -> InputStream, progress: (Long) -> Unit = {}): Long {
        val part = Remote.join(dir, partName(name))
        val target = Remote.join(dir, name)
        var sent = 0L
        fun send(to: String) { sent = 0L; open().use { r.upload(it, to, size) { n -> sent = n; progress(n) } } }
        fun drop(p: String) { runCatching { r.delete(RFile(p.substringAfterLast('/'), p, false, 0, 0)) } }
        try {
            send(part)
            if (size > 0 && sent != size) throw java.io.IOException("Hochladen unvollständig ($sent von $size Bytes)")
        } catch (e: Throwable) { drop(part); throw e }
        if (old == null) {
            if (runCatching { r.rename(part, target) }.isSuccess) return sent
            // a server that can't rename: the part file goes, the upload runs once more under the real name
            drop(part)
            try { send(target) } catch (e: Throwable) { drop(target); throw e }
            return sent
        }
        val aside = Remote.join(dir, oldName(name))
        drop(aside)
        try { r.rename(old.path, aside) } catch (e: Throwable) {
            drop(part)
            throw java.io.IOException("Der Server lässt „${old.name}“ nicht ersetzen. Die alte Datei ist unverändert.", e)
        }
        try { r.rename(part, target) } catch (e: Throwable) {
            r.rename(aside, old.path)
            drop(part)
            throw e
        }
        drop(aside)
        return sent
    }
}
