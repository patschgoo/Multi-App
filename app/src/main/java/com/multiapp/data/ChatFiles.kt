package com.multiapp.data

import android.content.Context
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.lang.ref.SoftReference

/**
 * Files that chat apps keep in their own folders (Android/media/<app>, or a folder of an old version). Android's file index can
 * miss them, sent files above all, so they are read from the folders themselves. Only looks, never changes anything.
 */
object ChatFiles {
    private class App(val pkg: String, val name: String)
    private val APPS = listOf(App("com.whatsapp", "WhatsApp"), App("com.whatsapp.w4b", "WhatsApp Business"),
        App("org.telegram.messenger", "Telegram"), App("org.telegram.messenger.web", "Telegram"), App("org.thunderdog.challegram", "Telegram X"),
        App("com.viber.voip", "Viber"), App("ch.threema.app", "Threema"), App("com.facebook.orca", "Messenger"), App("jp.naver.line.android", "LINE"))
    /** folders of older versions, right in the storage */
    private val OLD = mapOf("WhatsApp/Media" to "WhatsApp", "WhatsApp Business/Media" to "WhatsApp Business", "Telegram" to "Telegram")
    private const val MEDIA = "Android/media/"

    /** the chips of the WhatsApp page */
    val SECTIONS = listOf("Dokumente", "Bilder", "Videos", "Sprache")

    /** The chat app and direction of a file, e.g. „WhatsApp · Gesendet“; null for files that belong to no chat app. */
    fun origin(path: String): String? {
        val app = appOf(path) ?: return null
        return if (sent(path)) "$app · Gesendet" else app
    }

    fun sent(path: String) = "/Sent/" in path

    private fun appOf(path: String): String? {
        val at = path.indexOf("/$MEDIA")
        if (at >= 0) {
            val pkg = path.substring(at + MEDIA.length + 1).substringBefore('/')
            return APPS.firstOrNull { it.pkg == pkg }?.name
        }
        return OLD.entries.firstOrNull { "/${it.key}/" in path }?.value
    }

    /** One of [SECTIONS] for a file of a chat app: by its folder for voice messages, else by its kind. */
    fun section(f: File): String {
        val p = f.absolutePath
        return when {
            "Voice Notes/" in p || "/WhatsApp Audio/" in p || "/WhatsApp Business Audio/" in p -> "Sprache"
            else -> when (FileOps.kind(f)) { Kind.IMAGE -> "Bilder"; Kind.VIDEO -> "Videos"; Kind.AUDIO -> "Sprache"; else -> "Dokumente" }
        }
    }

    private fun roots(whatsAppOnly: Boolean): List<File> =
        (APPS.filter { !whatsAppOnly || it.name.startsWith("WhatsApp") }.map { File(FileOps.root, MEDIA + it.pkg) } +
            OLD.filter { !whatsAppOnly || it.value.startsWith("WhatsApp") }.keys.map { File(FileOps.root, it) }).filter { it.isDirectory }

    /** Whether WhatsApp has a folder on this phone: only then its tile and shortcut are offered. */
    fun hasWhatsApp(): Boolean = runCatching { roots(true).isNotEmpty() }.getOrDefault(false)

    /** Folders with nothing to look at: chat backups, stickers, backgrounds. */
    internal fun skip(dir: String) = dir.startsWith(".") || dir == "Databases" || dir == "Backups" || dir.endsWith("Stickers") || dir.endsWith("Sticker Packs") || dir == "WallPaper"

    /** Folders with only pictures, videos or voice messages; [others] leaves them out. */
    internal fun mediaOnly(dir: String) = dir.startsWith("WhatsApp") && listOf("Images", "Video", "Video Notes", "Animated Gifs", "Voice Notes", "Profile Photos").any { dir.endsWith(" $it") } ||
        dir == "Telegram Images" || dir == "Telegram Video"

    private fun walk(roots: List<File>, media: Boolean): List<File> {
        val out = ArrayList<File>()
        val todo = ArrayDeque(roots)
        while (todo.isNotEmpty()) {
            for (f in todo.removeFirst().listFiles() ?: continue) {
                if (f.isDirectory) { if (!skip(f.name) && (media || !mediaOnly(f.name))) todo.add(f) }
                else if (!f.name.startsWith(".")) out += f
            }
        }
        return out
    }

    /** Everything WhatsApp keeps, for its page. Reads the disk. */
    fun whatsApp(): List<File> = runCatching { walk(roots(true), media = true) }.getOrDefault(emptyList())

    /** Documents and other files of all chat apps, received and sent, without pictures and videos (picked 2A). Reads the disk. */
    fun others(): List<File> = runCatching { walk(roots(false), media = false) }.getOrDefault(emptyList())
        .filter { val k = FileOps.kind(it); k != Kind.IMAGE && k != Kind.VIDEO }
}

/**
 * The paths of all files on every storage, read from the folders themselves (picked 1B) for „Überall suchen“ and for the list of
 * file endings. Kept for two minutes, so typing on does not walk the phone again; Android may drop it when memory is short.
 */
object PhoneFiles {
    private const val FRESH = 120_000L
    private var kept: SoftReference<List<String>>? = null
    private var at = 0L

    /** The paths of the last walk while they are fresh, else null. */
    @Synchronized fun known(): List<String>? = kept?.get()?.takeIf { android.os.SystemClock.elapsedRealtime() - at < FRESH }
    @Synchronized private fun keep(l: List<String>) { kept = SoftReference(l); at = android.os.SystemClock.elapsedRealtime() }

    /** Call when files were deleted or moved, so a search does not work with the old list. */
    @Synchronized fun forget() { kept = null }

    /** Folders the walk leaves out: private data of apps (closed to every app), hidden folders, the Papierkorb. */
    fun skipDir(path: String, name: String) = name.startsWith(".") || path.endsWith("/Android/data") || path.endsWith("/Android/obb")

    /**
     * All paths. [onPart] gets the new paths of each stretch and how many folders are done, about four times a second. Stops when
     * the calling coroutine is cancelled. Call off the main thread.
     */
    suspend fun walk(ctx: Context, onPart: suspend (List<String>, Int) -> Unit = { _, _ -> }): List<String> {
        known()?.let { onPart(it, 0); return it }
        val all = ArrayList<String>()
        val todo = ArrayDeque(Volumes.all(ctx).map { it.root })
        var from = 0; var dirs = 0; var last = System.currentTimeMillis()
        while (todo.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val d = todo.removeFirst(); dirs++
            d.listFiles()?.forEach { f ->
                if (f.isDirectory) { if (!skipDir(f.absolutePath, f.name)) todo.add(f) }
                else if (!f.name.startsWith(".")) all += f.absolutePath
            }
            val t = System.currentTimeMillis()
            if (t - last > 250) { last = t; onPart(ArrayList(all.subList(from, all.size)), dirs); from = all.size }
        }
        onPart(ArrayList(all.subList(from, all.size)), dirs)
        keep(all)
        return all
    }
}

/** File endings as filters: „.jar“ (picked 4A+B, 5A+B, 6A). Pure, so it is unit tested. */
object Endings {
    private val TYPED = Regex("\\*?\\.([\\p{L}\\p{N}]{1,10})")

    /** „.jar“ for a search text that is only an ending („.jar“, „*.jar“), else null. */
    fun typed(q: String): String? = TYPED.matchEntire(q.trim())?.let { "." + it.groupValues[1].lowercase() }

    /** What was typed into the ending field („jar“, „.jar“, „*.jar“) as „.jar“; null while it is no ending. */
    fun fromField(t: String): String? = typed("." + t.trim().removePrefix("*").removePrefix("."))

    fun isEnding(chip: String) = chip.startsWith(".")

    /** The ending of a file name; null for none and for things that are no type („Foto.2024“, „a.b c“). */
    fun of(name: String): String? {
        val at = name.lastIndexOf('.')
        if (at <= 0 || at == name.lastIndex) return null
        val e = name.substring(at + 1)
        return if (e.length <= 8 && e.all { it.isLetterOrDigit() } && e.any { it.isLetter() }) "." + e.lowercase() else null
    }

    /** Endings with how many files have them, most first, equal ones by name. */
    fun count(names: Iterable<String>): List<Pair<String, Int>> {
        val m = HashMap<String, Int>()
        names.forEach { n -> of(n.substringAfterLast('/'))?.let { m[it] = (m[it] ?: 0) + 1 } }
        return m.toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
    }
}
