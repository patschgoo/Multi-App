package com.multiapp.data

import java.io.File

/** File names that come from outside (document pickers, servers, archives) never leave the folder they are meant for. */
object SafeName {
    /** Only the last part of [raw], without characters that file systems reject; "." / ".." / empty become [fallback]. */
    fun of(raw: String?, fallback: String = "Datei"): String {
        val last = (raw ?: "").replace('\\', '/').substringAfterLast('/')
        val clean = last.replace(Regex("[\\u0000-\\u001f:*?\"<>|]"), "_").trim()
        return if (clean.isEmpty() || clean == "." || clean == "..") fallback else clean
    }

    /** Is [child] really inside [dir] (after resolving "..", links)? */
    fun inside(dir: File, child: File): Boolean {
        val d = runCatching { dir.canonicalPath }.getOrNull() ?: return false
        val c = runCatching { child.canonicalPath }.getOrNull() ?: return false
        return c.startsWith(d + File.separator)
    }
}
