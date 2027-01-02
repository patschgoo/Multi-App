package com.multiapp.data

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.multiapp.data.net.RFile
import com.multiapp.data.net.Remote
import com.multiapp.data.net.SafeUpload
import com.multiapp.data.net.Secret
import com.multiapp.data.net.ServerConf
import com.multiapp.data.net.SyncLan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * One Abgleich (long-run 14): either between the person's own devices ([list] null) or one task list shared with others.
 * Everyone who has the [key] belongs to it; what lies on the server or in the folder can't be read without it.
 */
data class SyncRoom(
    val id: String,
    /** 32 random bytes, sealed with this phone's Keystore */
    val key: String,
    /** the shared list on this phone; null = own devices */
    val list: String? = null,
    /** own devices: tasks (with habits), notes, cal, safe */
    val parts: Set<String> = setOf("tasks", "notes", "cal"),
    /** directly in the same Wi-Fi while the app is open on both */
    val lan: Boolean = true,
    val target: Target = Target.NONE,
    val serverId: Long = 0, val path: String = "", val uri: String = "", val where: String = "",
    val wifiOnly: Boolean = true,
    /** this device in the Abgleich */
    val dev: String = Sync.random(4),
    val seq: Long = 0,
    /** what was in the file last written */
    val sum: String = "",
    /** newest file read of every other device */
    val read: Map<String, Long> = emptyMap(),
    /** first round, or the first one after a restore */
    val fresh: Boolean = true,
    val lastAt: Long = 0, val lastOk: Boolean = true, val lastMsg: String = "",
    /** so many entries are missing here that the person is asked first */
    val ask: Int = 0,
) {
    enum class Target { NONE, SERVER, FOLDER }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("key", key).put("list", list ?: JSONObject.NULL).put("parts", JSONArray(parts.toList())).put("lan", lan)
        .put("target", target.name).put("server", serverId).put("path", path).put("uri", uri).put("where", where).put("wifi", wifiOnly)
        .put("dev", dev).put("seq", seq).put("sum", sum).put("read", JSONObject(read)).put("fresh", fresh)
        .put("at", lastAt).put("ok", lastOk).put("msg", lastMsg).put("ask", ask)

    companion object {
        fun from(o: JSONObject) = SyncRoom(o.getString("id"), o.getString("key"), if (o.isNull("list")) null else o.optString("list"),
            o.optJSONArray("parts")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet(), o.optBoolean("lan", true),
            runCatching { Target.valueOf(o.optString("target")) }.getOrDefault(Target.NONE), o.optLong("server"), o.optString("path"), o.optString("uri"), o.optString("where"),
            o.optBoolean("wifi", true), o.getString("dev"), o.optLong("seq"), o.optString("sum"),
            o.optJSONObject("read")?.let { r -> r.keys().asSequence().associateWith { r.getLong(it) } } ?: emptyMap(), o.optBoolean("fresh"),
            o.optLong("at"), o.optBoolean("ok", true), o.optString("msg"), o.optInt("ask"))
    }
}

/** Where the files of an Abgleich lie: a server, a picked folder, or another device in the same Wi-Fi. */
interface SyncBox : AutoCloseable {
    class Item(val name: String, val time: Long, val ref: Any? = null)
    fun list(): List<Item>
    fun get(item: Item, to: File)
    fun put(name: String, f: File)
    fun delete(item: Item)
    /** only this device writes there, so nothing is put (the other device fetches by itself) */
    val readOnly: Boolean get() = false
    override fun close() {}
}

/**
 * „Abgleich“ (long-run 14A, B, C). Every device writes only its own file, so two devices never write over each other;
 * everybody reads the files of all others and puts them together ([SyncDoc]). Off until the person sets one up.
 */
object Sync {
    const val INVITE = "multiapp-abgleich:1:"
    const val FOLDER = "Multi-App-Abgleich"
    private const val WORK = "sync"
    private const val SOON = "sync-soon"
    /** notes, tasks … open for writing right now: they are matched when closed */
    val open: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet())

    val rooms = mutableStateListOf<SyncRoom>()
    /** how the others see this device, and the person in shared lists */
    var me by mutableStateOf("")
    var running by mutableStateOf(false)
        private set
    private val lock = Mutex()
    @Volatile private var loaded = false

    fun random(bytes: Int): String = ByteArray(bytes).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    private fun dir(ctx: Context) = File(ctx.filesDir, "sync").apply { mkdirs() }
    private fun tmp(ctx: Context) = File(ctx.cacheDir, "sync").apply { mkdirs() }
    private fun images(ctx: Context) = File(ctx.filesDir, "images").apply { mkdirs() }

    /** Reads the settings once. Main thread. */
    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        me = Build.MODEL.orEmpty().ifBlank { "Handy" }
        val f = File(dir(ctx), "rooms.json")
        if (f.isFile) runCatching {
            val o = JSONObject(f.readText())
            o.optString("me").takeIf { it.isNotBlank() }?.let { me = it }
            val a = o.getJSONArray("rooms")
            rooms.clear(); for (i in 0 until a.length()) rooms += SyncRoom.from(a.getJSONObject(i))
        }
    }

    fun save(ctx: Context) {
        val text = JSONObject().put("me", me).put("rooms", JSONArray(rooms.map { it.toJson() })).toString()
        runCatching { SafeFile.write(File(dir(ctx), "rooms.json"), text.toByteArray()) }
    }

    fun rename(ctx: Context, name: String) { me = name.trim().take(40).ifBlank { me }; rooms.indices.forEach { rooms[it] = rooms[it].copy(sum = "") }; save(ctx) }

    private fun set(ctx: Context, id: String, f: (SyncRoom) -> SyncRoom) {
        val i = rooms.indexOfFirst { it.id == id }
        if (i >= 0) { rooms[i] = f(rooms[i]); save(ctx) }
    }

    /** A change made in the settings. */
    fun change(ctx: Context, id: String, f: (SyncRoom) -> SyncRoom) { set(ctx, id, f); schedule(ctx); SyncLan.refresh(ctx); soon(ctx) }

    fun own() = rooms.firstOrNull { it.list == null }
    fun shared(list: String) = rooms.firstOrNull { it.list == list }

    // ---- setting up ----

    fun create(ctx: Context, list: String?, edit: (SyncRoom) -> SyncRoom = { it }): SyncRoom {
        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val r = edit(SyncRoom(random(8), Secret.seal(Base64.encodeToString(raw, Base64.NO_WRAP)), list, parts = if (list == null) setOf("tasks", "notes", "cal") else setOf("tasks")))
        rooms += r; save(ctx); schedule(ctx); SyncLan.refresh(ctx)
        return r
    }

    /** The text of the QR code another device scans. Whoever has it can read along, so it is only shown when asked for. */
    fun invite(r: SyncRoom): String? {
        val k = rawKey(r) ?: return null
        val o = JSONObject().put("i", r.id).put("k", Base64.encodeToString(k, URL)).put("w", me).put("lan", r.lan)
        r.list?.let { o.put("l", it) } ?: o.put("p", JSONArray(r.parts.toList()))
        if (r.target == SyncRoom.Target.SERVER) Store.servers.firstOrNull { it.id == r.serverId }?.let { s ->
            // the server without its password: that is typed on the other device
            o.put("s", s.copy(pass = "").toJson().apply { remove("pass"); remove("id") }).put("sp", r.path)
        }
        if (r.target == SyncRoom.Target.FOLDER) o.put("f", r.where)
        return INVITE + Base64.encodeToString(o.toString().toByteArray(), URL)
    }
    private const val URL = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING

    class Invitation(val id: String, val key: ByteArray, val from: String, val list: String?, val parts: Set<String>, val lan: Boolean, val server: ServerConf?, val path: String, val folder: String?)

    fun read(text: String): Invitation? = runCatching {
        val at = text.indexOf(INVITE); if (at < 0) return null
        val o = JSONObject(String(Base64.decode(text.substring(at + INVITE.length).trim().takeWhile { !it.isWhitespace() }, URL)))
        val key = Base64.decode(o.getString("k"), URL)
        val id = o.getString("i")
        require(key.size == 32 && id.matches(Regex("[0-9a-f]{16}")))
        Invitation(id, key, o.optString("w"), if (o.has("l")) o.getString("l") else null,
            o.optJSONArray("p")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: setOf("tasks"), o.optBoolean("lan", true),
            o.optJSONObject("s")?.let { ServerConf.from(it.put("id", 0L)) }, o.optString("sp"), if (o.has("f")) o.getString("f") else null)
    }.getOrNull()

    /** Joins with an [inv] read from another device; [edit] sets where the files lie. Null = already part of it. */
    fun join(ctx: Context, inv: Invitation, edit: (SyncRoom) -> SyncRoom): SyncRoom? {
        if (rooms.any { it.id == inv.id } || inv.list == null && own() != null) return null
        var list = inv.list
        if (list != null) {
            // a list of the same name here stays the person's own
            if (list == Task.DEFAULT_LIST || list in Store.taskLists) { var n = 1; val base = "$list (${inv.from.ifBlank { "geteilt" }})"; list = base; while (list in Store.taskLists) list = "$base ${++n}" }
            Store.taskLists.add(list!!); Store.save()
        }
        val r = edit(SyncRoom(inv.id, Secret.seal(Base64.encodeToString(inv.key, Base64.NO_WRAP)), list, inv.parts - "safe", inv.lan))
        rooms += r; save(ctx); schedule(ctx); SyncLan.refresh(ctx); soon(ctx)
        return r
    }

    /** Ends it on this device only: everything already here stays, the others keep theirs. */
    fun leave(ctx: Context, id: String) {
        rooms.removeAll { it.id == id }; save(ctx)
        docs.remove(id)
        dir(ctx).listFiles()?.filter { it.name.startsWith(id) }?.forEach { it.delete() }
        File(tmp(ctx), id).deleteRecursively()
        schedule(ctx); SyncLan.refresh(ctx)
    }

    /** Another part of the app joins or leaves: what the others have of it is looked at as in a first round. */
    fun setPart(ctx: Context, id: String, part: String, on: Boolean) =
        change(ctx, id) { it.copy(parts = if (on) it.parts + part else it.parts - part, fresh = it.fresh || on, read = if (on) emptyMap() else it.read) }

    /** The list was deleted or renamed here. */
    fun listGone(ctx: Context, name: String) { load(ctx); shared(name)?.let { leave(ctx, it.id) } }
    fun listRenamed(ctx: Context, old: String, new: String) { load(ctx); shared(old)?.let { r -> set(ctx, r.id) { it.copy(list = new) } } }

    /** After a backup was put back: nothing missing in it counts as deleted, and newer things from the others win. */
    fun onRestored(ctx: Context) {
        load(ctx)
        if (rooms.isEmpty()) return
        rooms.indices.forEach { rooms[it] = rooms[it].copy(fresh = true, read = emptyMap(), ask = 0) }
        save(ctx)
    }

    // ---- keys ----

    private fun rawKey(r: SyncRoom): ByteArray? = Secret.open(r.key).takeIf { it.isNotEmpty() }?.let { Base64.decode(it, Base64.NO_WRAP) }
    internal fun keyOf(r: SyncRoom): SecretKeySpec? = rawKey(r)?.let { SecretKeySpec(it, "AES") }

    /** The Tresor part has a second lock: a password typed on each device, kept inside the Tresor. */
    private fun safeFile(ctx: Context, r: SyncRoom) = File(dir(ctx), "${r.id}-safe.bin")
    private fun safeState(ctx: Context, r: SyncRoom): JSONObject? = Safe.key()?.let { k -> safeFile(ctx, r).takeIf { it.isFile }?.let { f -> runCatching { JSONObject(String(ChunkCrypt.decryptBytes(k, f))) }.getOrNull() } }

    /** Slow (key from password): background thread, Tresor open. */
    fun setSafePassword(ctx: Context, r: SyncRoom, pw: String) {
        val k = Safe.key() ?: error("Der Tresor ist zu")
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pw.toCharArray(), ("multiapp-tresor-" + r.id).toByteArray(), 310_000, 256)).encoded
        ChunkCrypt.encryptBytes(k, JSONObject().put("k", Base64.encodeToString(raw, Base64.NO_WRAP)).toString().toByteArray(), safeFile(ctx, r))
    }

    // ---- what is matched ----

    private const val NOTE_FILES = "photos"
    private val HABIT_SETS = setOf("x", "sk"); private val HABIT_MAPS = setOf("am", "dn")
    private val EVENT_SETS = setOf("x")
    /** in a shared list these belong to each person alone */
    private val PRIVATE = setOf("list", "myDay", "rem", "ord")

    /** One look at this device: the entries as fields and the objects they came from (to notice changes made meanwhile). */
    private class Here(val cur: HashMap<String, Map<String, String>>, val from: HashMap<String, Any>, val made: HashMap<String, Long>, val files: HashMap<String, File>)

    private suspend fun look(ctx: Context, r: SyncRoom): Here {
        class Raw(val tasks: List<Task>, val lists: List<String>, val notes: List<Note>, val folders: List<String>, val habits: List<Habit>, val events: List<LocalEvent>)
        val own = r.list == null
        val raw = withContext(Dispatchers.Main) {
            roundPrint = Store.contentPrint()
            Raw(if ("tasks" in r.parts) Store.tasks.filter { own || it.list == r.list } else emptyList(), if (own && "tasks" in r.parts) Store.taskLists.toList() else emptyList(),
                if (own && "notes" in r.parts) Store.notes.toList() else emptyList(), if (own && "notes" in r.parts) Store.folders.toList() else emptyList(),
                if (own && "tasks" in r.parts) Store.habits.toList() else emptyList(), if (own && "cal" in r.parts) Store.localEvents.toList() else emptyList())
        }
        val h = Here(HashMap(), HashMap(), HashMap(), HashMap())
        fun add(k: String, f: Map<String, String>, o: Any, made: Long) { h.cur[k] = f; h.from[k] = o; h.made[k] = made.coerceAtLeast(1) }
        val dir = images(ctx)
        val all = dir.listFiles()?.filter { it.isFile }.orEmpty()
        val attached = all.filter { it.name.startsWith(Attachments.PREFIX) }.groupBy { it.name.removePrefix(Attachments.PREFIX).substringBefore('_') }
        fun files(l: List<File>) = l.forEach { f -> if (f.isFile && f.length() <= MAX_FILE) h.files["fl:" + f.name] = f }
        raw.tasks.forEach { t ->
            add("t:${t.id}", SyncDoc.flat(Store.taskTo(t), skip = if (own) emptySet() else PRIVATE), t, maxOf(t.created, t.doneAt ?: 0L))
            files(attached[Attachments.taskKey(t.id)].orEmpty())
        }
        raw.lists.forEach { l -> add("tl:$l", mapOf("n" to "1", "s" to (rooms.firstOrNull { it.list == l }?.id ?: "")).filterValues { it.isNotEmpty() }, l, 1) }
        raw.notes.forEach { n -> add("n:${n.id}", noteFields(n), n, n.modified); files(n.files.map(::File).filter { it.parentFile == dir }) }
        raw.folders.forEach { f -> add("nf:${Tr.store(f)}", mapOf("n" to "1"), f, 1) }
        raw.habits.forEach { x -> add("h:${x.id}", SyncDoc.flat(x.toJson(), HABIT_SETS, HABIT_MAPS), x, x.created * 86_400_000L) }
        raw.events.forEach { e -> add("e:${e.id}", SyncDoc.flat(e.toJson(), EVENT_SETS), e, 1); files(attached[Attachments.eventKey(e.id)].orEmpty()) }
        val sums = Sums(ctx)
        h.files.forEach { (k, f) -> h.cur[k] = mapOf("h" to sums.of(f)); h.from[k] = f.name; h.made[k] = f.lastModified().coerceAtLeast(1) }
        sums.save()
        return h
    }

    /** Photos and voice memos go by their names: the folder is another one on each phone. „modified“ alone is no change. */
    private fun noteFields(n: Note): Map<String, String> {
        val o = Store.noteTo(n)
        o.remove("image")
        if (n.photos.isEmpty()) o.remove(NOTE_FILES) else o.put(NOTE_FILES, JSONArray(n.photos.map { File(it).name }))
        n.memo?.let { o.put("memo", File(it).name) }
        return SyncDoc.flat(o)
    }

    private fun noteOf(ctx: Context, f: Map<String, String>): Note {
        val o = SyncDoc.unflat(f); val d = images(ctx)
        // only names, never a path from outside
        o.optJSONArray(NOTE_FILES)?.let { a -> o.put(NOTE_FILES, JSONArray((0 until a.length()).map { File(d, File(a.getString(it)).name).path })) }
        o.optString("memo").takeIf { it.isNotEmpty() }?.let { o.put("memo", File(d, File(it).name).path) }
        return Store.noteFrom(o)
    }

    private const val MAX_FILE = 200L shl 20

    /** Sums of files, kept so unchanged files are read only once. */
    private class Sums(ctx: Context) {
        private val f = File(dir(ctx), "sums.json")
        private val old = runCatching { JSONObject(f.readText()) }.getOrDefault(JSONObject())
        private val now = JSONObject()
        fun of(x: File): String {
            val tag = "${x.length()}-${x.lastModified()}"
            val was = old.optString(x.name)
            val v = if (was.startsWith("$tag ")) was else {
                val md = MessageDigest.getInstance("SHA-256")
                x.inputStream().use { i -> val b = ByteArray(1 shl 16); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
                "$tag " + md.digest().joinToString("") { "%02x".format(it) }
            }
            now.put(x.name, v)
            return v.substringAfter(' ')
        }
        // sums of files of another Abgleich stay
        fun save() { old.keys().forEach { if (!now.has(it) && now.length() < 20_000) now.put(it, old.get(it)) }; val t = now.toString(); if (t != old.toString()) runCatching { SafeFile.write(f, t.toByteArray()) } }
    }

    private fun blobName(r: SyncRoom, sum: String): String {
        val md = MessageDigest.getInstance("SHA-256"); md.update(rawKey(r) ?: ByteArray(0)); md.update(sum.toByteArray())
        return "b-" + md.digest().joinToString("") { "%02x".format(it) }.take(40)
    }

    // ---- putting it into the app ----

    /** Applies [todo]; entries changed here since [here] was made, or open for writing, wait for the next round. Main thread. */
    private fun apply(ctx: Context, r: SyncRoom, doc: SyncDoc, here: Here, todo: Map<String, Map<String, String>?>): Int {
        var n = 0
        val own = r.list == null
        // lists first, so tasks and new names have their place
        val order = todo.keys.sortedBy { if ((it.startsWith("tl:") || it.startsWith("nf:")) && todo[it] != null) 0 else if (it.startsWith("tl:") || it.startsWith("nf:")) 2 else 1 }
        for (k in order) {
            if (k in open || k.startsWith("fl:")) continue
            val v = todo[k]
            val kind = k.substringBefore(':'); val name = k.substringAfter(':').let { if (kind == "nf") Tr.load(it) else it }
            val id = name.toLongOrNull()
            val was = here.from[k]
            val ok = runCatching {
                when (kind) {
                    "t" -> {
                        val now = Store.tasks.firstOrNull { it.id == id }
                        // in a shared list a task may have been moved to another list here: then it is no longer part of it
                        if (now !== was && (own || was != null || now?.list == r.list)) return@runCatching false
                        if (v == null) { now?.let { Store.deleteTask(it.id) } }
                        else {
                            if (!own && now != null && now.list != r.list) return@runCatching false
                            val f = if (own) v else v + (now?.let { SyncDoc.flat(Store.taskTo(it)).filterKeys { x -> x in PRIVATE } } ?: SyncDoc.flat(JSONObject().put("list", r.list)))
                            val t = Store.taskFrom(SyncDoc.unflat(f).put("id", id))
                            val i = Store.tasks.indexOfFirst { it.id == id }
                            if (i >= 0) { Reminders.cancel(ctx, Store.tasks[i]); Store.tasks[i] = t } else { Store.taskTrash.removeAll { it.first.id == id }; Store.tasks.add(t) }
                            Reminders.schedule(ctx, t)
                        }
                        true
                    }
                    "n" -> {
                        val now = Store.notes.firstOrNull { it.id == id }
                        if (now !== was) return@runCatching false
                        if (v == null) { now?.let { Store.deleteNote(it.id) } }
                        else {
                            val x = noteOf(ctx, v)
                            val i = Store.notes.indexOfFirst { it.id == id }
                            if (i >= 0) {
                                val old = Store.notes[i]
                                Reminders.cancel(ctx, old)
                                if (x.locked) { if (!old.locked) NoteVersions.drop(x.id) }
                                else if (Store.prefs.noteVersions && !old.locked && old.cipher == null && (old.body != x.body || old.title != x.title || old.items != x.items)) NoteVersions.keep(ctx, old)
                                Store.notes[i] = x
                            } else { Store.noteTrash.removeAll { it.first.id == id }; Store.notes.add(x) }
                            Reminders.schedule(ctx, x)
                        }
                        true
                    }
                    "h" -> {
                        val now = Store.habits.firstOrNull { it.id == id }
                        if (now !== was) return@runCatching false
                        if (v == null) id?.let { Habits.delete(ctx, it) } else Habits.upsert(ctx, Habit.from(SyncDoc.unflat(v, HABIT_SETS, HABIT_MAPS)))
                        true
                    }
                    "e" -> {
                        val now = Store.localEvents.firstOrNull { it.id == id }
                        if (now !== was) return@runCatching false
                        if (v == null) now?.let { ItemTrash.put(it); LocalCal.delete(ctx, it.id) } else LocalCal.save(ctx, LocalEvent.from(SyncDoc.unflat(v, EVENT_SETS)))
                        true
                    }
                    "tl" -> {
                        if (v != null) {
                            // a shared list got another name on the other device
                            val sid = v["s"].orEmpty()
                            if (sid.isNotEmpty()) rooms.firstOrNull { it.id == sid && it.list != name }?.let { o -> set(ctx, o.id) { it.copy(list = name) } }
                            if (name !in Store.taskLists && name != Task.DEFAULT_LIST) Store.taskLists.add(name)
                        } else if (Store.tasks.none { it.list == name }) { listGone(ctx, name); Store.taskLists.remove(name) }
                        true
                    }
                    "nf" -> { if (v != null) { if (name !in Store.folders) Store.folders.add(name) } else if (Store.notes.none { it.folder == name }) Store.folders.remove(name); true }
                    else -> true
                }
            }.getOrDefault(false)
            if (!ok) continue
            // what it looks like here now, so reading it back is no change
            val back: Map<String, String>? = when (kind) {
                "t" -> Store.tasks.firstOrNull { it.id == id }?.let { SyncDoc.flat(Store.taskTo(it), skip = if (own) emptySet() else PRIVATE) }
                "n" -> Store.notes.firstOrNull { it.id == id }?.let { noteFields(it) }
                "h" -> Store.habits.firstOrNull { it.id == id }?.let { SyncDoc.flat(it.toJson(), HABIT_SETS, HABIT_MAPS) }
                "e" -> Store.localEvents.firstOrNull { it.id == id }?.let { SyncDoc.flat(it.toJson(), EVENT_SETS) }
                else -> v
            }
            // fields this version does not know stay in the Abgleich; they are not looked for here
            doc.done(k, back); n++
        }
        if (n > 0) Store.save()
        return n
    }

    /** Two devices wrote in the same note: the version that did not win becomes a note of its own, the same on every device. */
    private fun keepClashes(doc: SyncDoc, clashes: List<SyncDoc.Clash>, dev: String): Int {
        var n = 0
        clashes.filter { it.key.startsWith("n:") }.groupBy { it.key }.forEach { (key, l) ->
            if (l.none { it.field in setOf("body", "items", "enc", "draw") }) return@forEach
            val r = doc.recs[key] ?: return@forEach
            val t = l.maxOf { it.old.t }
            val id = SyncDoc.idOf("$key/$t")
            if ("n:$id" in doc.recs) return@forEach
            val v = r.values().toMutableMap(); l.forEach { v[it.field] = it.old.v }
            v.remove(NOTE_FILES); v.remove("memo"); v.remove("rem"); v.remove("pinned")
            v["id"] = JSONArray().put(id).toString()
            val title = v["title"]?.let { JSONArray(it).optString(0) }.orEmpty()
            v["title"] = JSONArray().put(title.ifBlank { "Notiz" } + " (andere Fassung)").toString()
            doc.recs["n:$id"] = SyncDoc.Rec(v.filterValues { it.isNotEmpty() }.mapValuesTo(HashMap()) { SyncDoc.Fld(it.value, t, 0, dev, true) })
            n++
        }
        return n
    }

    // ---- reading and writing the files ----

    private val docs = HashMap<String, SyncDoc>()

    private fun docFile(ctx: Context, r: SyncRoom) = File(dir(ctx), "${r.id}.json")
    private fun docOf(ctx: Context, r: SyncRoom): SyncDoc = docs.getOrPut(r.id) {
        val f = docFile(ctx, r)
        if (!f.isFile) SyncDoc() else SyncDoc.from(JSONObject(GZIPInputStream(f.inputStream()).use { it.readBytes() }.toString(Charsets.UTF_8)))
    }
    private fun gz(b: ByteArray) = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
    private fun saveDoc(ctx: Context, r: SyncRoom, d: SyncDoc) = SafeFile.write(docFile(ctx, r), gz(d.toJson(true).toString().toByteArray()))

    private fun pack(key: SecretKeySpec, d: SyncDoc, to: File) = ChunkCrypt.encryptBytes(key, gz(d.toJson(false).toString().toByteArray()), to)
    private fun unpack(key: SecretKeySpec, f: File): SyncDoc =
        SyncDoc.from(JSONObject(GZIPInputStream(ByteArrayInputStream(ChunkCrypt.decryptBytes(key, f))).use { it.readBytes() }.toString(Charsets.UTF_8)))

    private val STATE = Regex("([sv])-([0-9a-f]{8})-(\\d{1,12})")

    private class Ask(val n: Int) : Exception()
    private const val ASK_FROM = 20

    /** Looks at this device and notes what changed since the last round. Returns null when the person has to be asked first. */
    private suspend fun scan(ctx: Context, r: SyncRoom, doc: SyncDoc, now: Long): Here {
        val here = look(ctx, r)
        if (!r.fresh && r.ask >= 0) {
            val seen = doc.seen.keys.count { !it.startsWith("fl:") }
            val gone = doc.seen.keys.count { !it.startsWith("fl:") && it !in here.cur && kindOn(r, it) }
            if (gone > ASK_FROM && gone * 2 > seen) throw Ask(gone)
        }
        if (r.fresh) doc.seen.clear()
        // a part that was switched off is not looked at any more: nothing of it counts as deleted
        doc.seen.keys.filter { !kindOn(r, it) }.forEach { doc.seen.remove(it) }
        doc.names[r.dev] = me to now / DAY * DAY
        doc.scan(here.cur, r.dev, now, r.fresh) { here.made[it] ?: 1L }
        doc.prune(now)
        whoChanged(r, doc)
        return here
    }
    private const val DAY = 86_400_000L

    private fun kindOn(r: SyncRoom, key: String): Boolean = when (key.substringBefore(':')) {
        "t", "tl", "h" -> "tasks" in r.parts; "n", "nf" -> "notes" in r.parts; "e" -> "cal" in r.parts
        "fl" -> key.startsWith("fl:" + Attachments.PREFIX).let { att -> if (!att) "notes" in r.parts else if (key.startsWith("fl:" + Attachments.PREFIX + "ev")) "cal" in r.parts else "tasks" in r.parts }
        else -> false
    }

    /** One round with one [box]: read the others, put it in here, write the own file. Returns what came and went. */
    private suspend fun round(ctx: Context, r0: SyncRoom, box: SyncBox): String {
        var r = r0
        val key = keyOf(r) ?: error("Der Schlüssel ist auf diesem Handy nicht lesbar. Bitte den Abgleich beenden und neu verbinden.")
        val doc = docOf(ctx, r)
        val now = System.currentTimeMillis()
        val here = scan(ctx, r, doc, now)
        val work = File(tmp(ctx), r.id).apply { mkdirs() }
        val items = box.list()
        // newest file of every other device, read only when it is new
        val read = r.read.toMutableMap()
        val clashes = mutableListOf<SyncDoc.Clash>()
        var unreadable = 0; var good = 0
        items.mapNotNull { i -> STATE.matchEntire(i.name)?.takeIf { it.groupValues[1] == "s" && it.groupValues[2] != r.dev }?.let { m -> Triple(m.groupValues[2], m.groupValues[3].toLong(), i) } }
            .groupBy { it.first }.forEach { (dev, l) ->
                for ((_, seq, item) in l.sortedByDescending { it.second }) {
                    if (seq <= (read[dev] ?: -1L)) break
                    val f = File(work, "in")
                    // a file still being written or changed: the one before it, or the next round
                    val other = try { box.get(item, f); unpack(key, f) } catch (e: java.io.IOException) { throw e } catch (e: IllegalStateException) { throw e } catch (e: Exception) { unreadable++; null } finally { f.delete() }
                    if (other != null) { clashes += doc.merge(other); read[dev] = seq; good++; break }
                }
            }
        if (unreadable > 0 && good == 0 && read.isEmpty()) error("Die Dateien der anderen Geräte sind nicht lesbar. Bitte neu verbinden.")
        val copies = keepClashes(doc, clashes, r.dev)
        // files first, so a note never comes without its picture when it can be had
        val todo = doc.todo().filterKeys { kindOn(r, it) }
        val names = items.associateBy { it.name }
        var missing = 0
        for ((k, v) in todo) if (k.startsWith("fl:") && v != null) {
            val name = k.removePrefix("fl:"); val sum = v["h"].orEmpty()
            if (name.contains('/') || name.startsWith(".") || sum.isEmpty()) continue
            val to = File(images(ctx), name)
            val item = names[blobName(r, sum)]
            if (item == null) { missing++; continue }
            val enc = File(work, "blob"); val dec = File(work, "file")
            try {
                box.get(item, enc)
                dec.outputStream().use { ChunkCrypt.decrypt(key, enc, it) }
                SafeFile.copy(dec, to); doc.done(k, v); Attachments.version++
            } finally { enc.delete(); dec.delete() }
        }
        var came = 0
        withContext(Dispatchers.Main) {
            // typed since [look]: not in this round yet; what [apply] writes itself is no change of the person
            if (Store.contentPrint() != roundPrint) late = true
            came = apply(ctx, r, doc, here, todo)
            roundPrint = Store.contentPrint()
            // files nobody uses any more
            todo.forEach { (k, v) -> if (k.startsWith("fl:") && v == null) {
                val f = File(images(ctx), k.removePrefix("fl:"))
                if (Store.notes.none { f.path in it.files } && Store.noteTrash.none { f.path in it.first.files }) { if (f.name.startsWith(Attachments.PREFIX)) f.delete(); Attachments.version++ }
                doc.done(k, null)
            } }
        }
        whoChanged(r, doc)
        val sum = doc.sum()
        val was = r
        if (sum != r.sum || r.seq == 0L) r = r.copy(seq = r.seq + 1, sum = sum)
        r = r.copy(read = read, fresh = false, ask = 0)
        saveDoc(ctx, r, doc)
        withContext(Dispatchers.Main) { set(ctx, r.id) { it.copy(seq = r.seq, sum = r.sum, read = r.read, fresh = false, ask = 0) } }
        var sent = false
        if (!box.readOnly) {
            // files of notes and tasks, each only once
            for ((k, f) in here.files) {
                val s = doc.recs[k]?.values()?.get("h") ?: continue
                val n = blobName(r, s)
                if (n in names || here.cur[k]?.get("h") != s) continue
                val enc = File(work, "out")
                try { enc.outputStream().use { o -> FileInputStream(f).use { ChunkCrypt.encrypt(key, it, o) } }; box.put(n, enc) } finally { enc.delete() }
            }
            val mine = "s-${r.dev}-${r.seq}"
            if (mine !in names) {
                val f = File(work, "state")
                try { pack(key, doc, f); box.put(mine, f) } finally { f.delete() }
                sent = was.sum != r.sum
                // the own older files go once the new one is there
                items.filter { i -> STATE.matchEntire(i.name)?.let { it.groupValues[1] == "s" && it.groupValues[2] == r.dev && it.groupValues[3].toLong() < r.seq } == true }.forEach { runCatching { box.delete(it) } }
            }
            // files no entry needs any more, two days later
            val used = doc.recs.filter { it.key.startsWith("fl:") && it.value.alive }.values.mapNotNull { it.values()["h"] }.map { blobName(r, it) }.toSet()
            if (good > 0 || unreadable == 0) items.filter { it.name.startsWith("b-") && it.name !in used && it.time in 1L..(now - 2 * DAY) }.forEach { runCatching { box.delete(it) } }
            doc.sent(); saveDoc(ctx, r, doc)
        }
        val safe = if (r.list == null && "safe" in r.parts) runCatching { safeRound(ctx, r, box, items, work, now) }.getOrElse { "Tresor: ${ErrorText.of(it)}" } else null
        return listOfNotNull(if (came > 0) "${com.multiapp.ui.anz(came, "Eintrag")} übernommen" else null, if (sent) "Änderungen gesendet" else null,
            if (copies > 0) "${com.multiapp.ui.anz(copies, "Notiz")} doppelt geändert, beide Fassungen behalten" else null,
            if (missing > 0) "${com.multiapp.ui.anz(missing, "Datei")} kommt später" else null, safe).joinToString(" · ").ifEmpty { "Alles gleich" }
    }

    /** Logins, codes, passkeys and cards of the Tresor: only while it is open, and locked with a password of their own. */
    private suspend fun safeRound(ctx: Context, r: SyncRoom, box: SyncBox, items: List<SyncBox.Item>, work: File, now: Long): String? {
        val vault = Safe.key() ?: return "Tresor zu, wird beim nächsten Öffnen abgeglichen"
        if (!SafeSecrets.loaded || SafeSecrets.problem) return null
        val st = safeState(ctx, r) ?: return "Tresor-Passwort fehlt"
        val key = SecretKeySpec(Base64.decode(st.getString("k"), Base64.NO_WRAP), "AES")
        val doc = st.optJSONObject("d")?.let { SyncDoc.from(it) } ?: SyncDoc()
        var seq = st.optLong("q")
        val read = st.optJSONObject("r") ?: JSONObject()
        val first = !st.has("d") || r.fresh
        val cur = withContext(Dispatchers.Main) { SafeSecrets.entries() }.mapValues { SyncDoc.flat(it.value) }
        if (first) doc.seen.clear()
        else doc.gone(cur.keys).let { if (it > ASK_FROM && it * 2 > doc.seen.size) error("Im Tresor fehlen viele Einträge. Bitte den Tresor-Abgleich neu einschalten.") }
        doc.scan(cur, r.dev, now, first) { k -> cur[k]?.get("c")?.let { JSONArray(it).optLong(0) } ?: 1L }
        var bad = false
        items.mapNotNull { i -> STATE.matchEntire(i.name)?.takeIf { it.groupValues[1] == "v" && it.groupValues[2] != r.dev }?.let { m -> Triple(m.groupValues[2], m.groupValues[3].toLong(), i) } }
            .groupBy { it.first }.forEach { (dev, l) ->
                val (_, q, item) = l.maxByOrNull { it.second }!!
                if (q > read.optLong(dev, -1)) {
                    val f = File(work, "vin")
                    try { box.get(item, f); val o = unpack(key, f); doc.merge(o); read.put(dev, q) } catch (e: javax.crypto.AEADBadTagException) { bad = true } finally { f.delete() }
                }
            }
        if (bad) return "Tresor: Das Passwort für den Abgleich ist auf den Geräten verschieden"
        val todo = doc.todo()
        val ok = todo.isEmpty() || withContext(Dispatchers.Main) {
            // changed meanwhile, or closed: next round
            Safe.open && SafeSecrets.entries().mapValues { SyncDoc.flat(it.value) } == cur && SafeSecrets.take(ctx, todo.mapValues { (_, v) -> v?.let { SyncDoc.unflat(it) } })
        }
        if (!ok) return null
        todo.forEach { (k, v) -> doc.done(k, v) }
        val sum = doc.sum()
        val changed = sum != st.optString("s")
        if (changed) seq++
        fun keep() = ChunkCrypt.encryptBytes(vault, JSONObject().put("k", st.getString("k")).put("d", doc.toJson(true)).put("q", seq).put("r", read).put("s", sum).toString().toByteArray(), safeFile(ctx, r))
        keep()
        if (!box.readOnly && items.none { it.name == "v-${r.dev}-$seq" }) {
            val f = File(work, "vout")
            try { pack(key, doc, f); box.put("v-${r.dev}-$seq", f) } finally { f.delete() }
            items.filter { it.name.startsWith("v-${r.dev}-") }.forEach { runCatching { box.delete(it) } }
        }
        return if (todo.isNotEmpty()) "${com.multiapp.ui.anz(todo.size, "Eintrag")} im Tresor" else null
    }

    // ---- for the other device in the same Wi-Fi ----

    /** The files this device offers directly, made fresh when nothing else runs. Name → makes the file. */
    internal suspend fun offer(ctx: Context, r0: SyncRoom): Map<String, () -> File> {
        val work = File(tmp(ctx), r0.id + "-lan").apply { mkdirs() }
        val key = keyOf(r0) ?: return emptyMap()
        val made = kotlinx.coroutines.withTimeoutOrNull(3000) { lock.withLock {
            val r = rooms.firstOrNull { it.id == r0.id } ?: return@withLock null
            runCatching {
                val doc = docOf(ctx, r)
                val here = scan(ctx, r, doc, System.currentTimeMillis())
                val sum = doc.sum()
                val n = if (sum != r.sum || r.seq == 0L) r.copy(seq = r.seq + 1, sum = sum) else r
                saveDoc(ctx, n, doc)
                withContext(Dispatchers.Main) { set(ctx, r.id) { it.copy(seq = n.seq, sum = n.sum, fresh = false) } }
                work.listFiles()?.forEach { it.delete() }
                val f = File(work, "s-${n.dev}-${n.seq}")
                pack(key, doc, f)
                // what is offered counts as known to the others: the next change here is made on top of it
                doc.sent(); saveDoc(ctx, n, doc)
                val out = HashMap<String, () -> File>()
                out[f.name] = { f }
                here.files.forEach { (k, x) -> doc.recs[k]?.values()?.get("h")?.let { s -> blobName(r, s).let { b -> out[b] = {
                    File(work, b).also { o -> if (!o.isFile) o.outputStream().use { w -> FileInputStream(x).use { ChunkCrypt.encrypt(key, it, w) } } } } } } }
                if ("safe" in r.parts) safeState(ctx, r)?.takeIf { it.has("d") }?.let { st ->
                    val v = File(work, "v-${n.dev}-${st.optLong("q")}")
                    pack(SecretKeySpec(Base64.decode(st.getString("k"), Base64.NO_WRAP), "AES"), SyncDoc.from(st.getJSONObject("d")), v); out[v.name] = { v }
                }
                out
            }.getOrNull()
        } }
        return made ?: work.listFiles()?.filter { STATE.matches(it.name) }?.associate { f -> f.name to { f } }.orEmpty()
    }

    // ---- running ----

    /** One Abgleich now, over everything it is set to. [by] = a device in the same Wi-Fi that asked for it. */
    suspend fun run(ctx: Context, id: String, hand: Boolean = false, by: SyncBox? = null): Result<String> {
        withContext(Dispatchers.Main) { Store.load(ctx); load(ctx) }
        if (!Store.isLoaded || Store.loadProblem != null) return Result.failure(IllegalStateException("Die Daten der App sind noch nicht vollständig gelesen"))
        return lock.withLock {
            val r = rooms.firstOrNull { it.id == id } ?: return@withLock Result.failure(IllegalStateException("Der Abgleich wurde beendet"))
            if (r.ask > 0) return@withLock Result.failure(IllegalStateException("Es fehlen viele Einträge. Bitte zuerst unter Abgleich entscheiden."))
            if (r.target != SyncRoom.Target.NONE && by == null && !hand && r.wifiOnly && !CloudBackup.onWifi(ctx) && !r.lan) return@withLock Result.success("")
            withContext(Dispatchers.Main) { running = true; late = false; roundPrint = Store.contentPrint() }
            var res: Result<String> = Result.success("")
            try {
                res = withContext(Dispatchers.IO) { runCatching {
                    if (by != null) round(ctx, r, by) else {
                        val said = mutableListOf<String>()
                        var failed: Throwable? = null
                        var met = 0
                        if (r.lan) {
                            val peers = SyncLan.peers(ctx, r, if (hand) 6000L else 3000L)
                            for (p in peers) runCatching { p.use { round(ctx, rooms.firstOrNull { it.id == id } ?: r, it) } }
                                .onSuccess { said += it; met++ }.onFailure { if (it is Ask) throw it; failed = it }
                        }
                        if (r.target != SyncRoom.Target.NONE && (hand || !r.wifiOnly || CloudBackup.onWifi(ctx))) {
                            said += box(ctx, r).use { round(ctx, rooms.firstOrNull { it.id == id } ?: r, it) }; met++
                        }
                        if (met == 0) failed?.let { throw it }
                        if (met == 0 && hand) error(if (r.lan) "Kein anderes Gerät gefunden. Beide müssen im selben WLAN sein und die App offen haben." else "Kein Ziel eingestellt")
                        said.distinct().let { l -> l.filter { it != "Alles gleich" }.ifEmpty { l } }.joinToString(" · ")
                    }
                } }
            } finally {
                val out = res
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) {
                    running = false
                    val e = out.exceptionOrNull()
                    val said = out.getOrNull()
                    if (e is Ask) set(ctx, id) { it.copy(ask = e.n, lastAt = System.currentTimeMillis(), lastOk = false, lastMsg = "Es fehlen viele Einträge") }
                    else if (e != null) set(ctx, id) { it.copy(lastAt = System.currentTimeMillis(), lastOk = false, lastMsg = ErrorText.of(e)) }
                    else if (!said.isNullOrEmpty()) set(ctx, id) { it.copy(lastAt = System.currentTimeMillis(), lastOk = true, lastMsg = said) }
                    print = Store.contentPrint()
                    if (print != roundPrint) late = true
                    // changed while the round was running: one more after it (check 0102, 12B), never an endless row of them
                    if (!late) lateRounds = 0 else if (lateRounds < 3) { lateRounds++; soon(ctx, after = true) }
                }
            }
            res
        }
    }

    /** Own devices first: a task moved to another list there must not look deleted in a shared one. */
    suspend fun runAll(ctx: Context, hand: Boolean = false): Result<String> {
        withContext(Dispatchers.Main) { load(ctx) }
        var last: Result<String> = Result.success("")
        for (r in rooms.sortedBy { it.list != null }) { val x = run(ctx, r.id, hand); if (x.isFailure || last.isSuccess && x.getOrNull()?.isNotEmpty() == true) last = x }
        return last
    }

    /** The answer to „Es fehlen viele Einträge“: delete them everywhere, or get them back. */
    fun answer(ctx: Context, id: String, delete: Boolean) {
        val r = rooms.firstOrNull { it.id == id } ?: return
        // -1: asked and agreed, for the next round
        if (delete) set(ctx, id) { it.copy(ask = -1) } else set(ctx, id) { it.copy(ask = 0, fresh = true, read = emptyMap()) }
        soon(ctx, 0); if (r.lan) SyncLan.refresh(ctx)
    }

    // ---- where the files lie ----

    private suspend fun box(ctx: Context, r: SyncRoom): SyncBox = when (r.target) {
        SyncRoom.Target.SERVER -> {
            val conf = Store.servers.firstOrNull { it.id == r.serverId } ?: error("Server wurde gelöscht")
            val (remote, learned) = Remote.open(conf, Secret.open(conf.pass), acceptNew = conf.hostKey == null)
            if (learned.hostKey != conf.hostKey) withContext(Dispatchers.Main) {
                val i = Store.servers.indexOfFirst { it.id == conf.id }
                if (i >= 0 && Store.servers[i].hostKey == null) { Store.servers[i] = Store.servers[i].copy(hostKey = learned.hostKey); Store.save() }
            }
            ServerBox(remote, r)
        }
        SyncRoom.Target.FOLDER -> TreeBox(ctx, r)
        SyncRoom.Target.NONE -> error("Kein Ziel eingestellt")
    }

    private class ServerBox(private val remote: Remote, r: SyncRoom) : SyncBox {
        private val dir: String
        init {
            val base = r.path.ifEmpty { remote.home }
            runCatching { remote.mkdir(base) }
            val top = Remote.join(base, FOLDER); runCatching { remote.mkdir(top) }
            dir = Remote.join(top, r.id); runCatching { remote.mkdir(dir) }
        }
        override fun list() = remote.list(dir).filter { !it.dir }.map { SyncBox.Item(it.name, it.time, it) }
        override fun get(item: SyncBox.Item, to: File) { to.outputStream().use { remote.download((item.ref as RFile).path, it) {} } }
        override fun put(name: String, f: File) { SafeUpload.put(remote, dir, name, null, f.length(), open = { f.inputStream() }) }
        override fun delete(item: SyncBox.Item) = remote.delete(item.ref as RFile)
        override fun close() = remote.close()
    }

    private class TreeBox(private val ctx: Context, r: SyncRoom) : SyncBox {
        private val dir: Uri
        init {
            val root = androidx.documentfile.provider.DocumentFile.fromTreeUri(ctx, Uri.parse(r.uri))?.takeIf { it.canWrite() } ?: error("Ziel-Ordner nicht erreichbar. Bitte neu auswählen.")
            fun sub(d: Uri, name: String) = TreeKids.list(ctx, d)[name]?.takeIf { it.dir }?.uri ?: TreeKids.mkdir(ctx, d, name)
            dir = sub(sub(root.uri, FOLDER), r.id)
        }
        override fun list() = TreeKids.list(ctx, dir).values.filter { !it.dir }.map { SyncBox.Item(it.name, it.time, it.uri) }
        override fun get(item: SyncBox.Item, to: File) { (ctx.contentResolver.openInputStream(item.ref as Uri) ?: error("${item.name} nicht lesbar")).use { i -> to.outputStream().use { i.copyTo(it) } } }
        override fun put(name: String, f: File) {
            val u = TreeKids.create(ctx, dir, name)
            f.inputStream().use { TreeKids.write(ctx, u, it) }
        }
        override fun delete(item: SyncBox.Item) { android.provider.DocumentsContract.deleteDocument(ctx.contentResolver, item.ref as Uri) }
    }

    // ---- by itself ----

    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        val l = rooms.filter { it.target != SyncRoom.Target.NONE }
        if (l.isEmpty()) { wm.cancelUniqueWork(WORK); if (rooms.isEmpty()) wm.cancelUniqueWork(SOON); return }
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS).setConstraints(net(l)).build())
    }

    private fun net(l: List<SyncRoom>) = Constraints.Builder().setRequiredNetworkType(if (l.all { it.wifiOnly || it.target == SyncRoom.Target.NONE }) NetworkType.UNMETERED else NetworkType.CONNECTED).build()

    /** A moment after a change (many changes = one round). */
    fun soon(ctx: Context, seconds: Long = 20, /** waits for the round that is running instead of stopping it */ after: Boolean = false) {
        if (rooms.isEmpty()) return
        WorkManager.getInstance(ctx).enqueueUniqueWork(SOON, if (after) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SyncWorker>().setInitialDelay(seconds, TimeUnit.SECONDS).setConstraints(net(rooms.toList())).build())
    }

    private var print = 0L
    /** [Store.contentPrint] as the running round knows it; [late]: something changed that it does not have. Main thread. */
    private var roundPrint = 0L
    private var late = false
    private var lateRounds = 0
    /** Called when the app's data was written: tasks, notes, habits or events changed? Main thread. */
    fun touched(ctx: Context) {
        if (!loaded || rooms.isEmpty()) return
        val p = Store.contentPrint()
        if (p == print) return
        val had = print != 0L
        print = p
        // never while a round is running: it would stop itself; [run] starts one more when it is done
        if (had && !running) { lateRounds = 0; soon(ctx) }
    }

    /** The app came to the front. */
    fun onForeground(ctx: Context) {
        load(ctx)
        if (rooms.isEmpty()) return
        if (print == 0L) print = Store.contentPrint()
        SyncLan.start(ctx)
        if (rooms.any { System.currentTimeMillis() - it.lastAt > 3 * 60_000L }) soon(ctx, 1)
    }
    fun onBackground() = SyncLan.stop()

    // ---- for the screens ----

    /** Who changed a task of a shared list last, when it was someone else. */
    fun lastBy(list: String, task: Long): Pair<String, Long>? = shared(list)?.let { by[it.id]?.get(task) }

    /** list id -> task -> who and when; a copy made after each look, because the rounds run in the background */
    private var by by mutableStateOf<Map<String, Map<Long, Pair<String, Long>>>>(emptyMap())
    private suspend fun whoChanged(r: SyncRoom, doc: SyncDoc) {
        if (r.list == null) return
        val m = HashMap<Long, Pair<String, Long>>()
        for ((k, x) in doc.recs) {
            val f = if (k.startsWith("t:")) x.last() else null
            if (f == null || f.d == r.dev) continue
            m[k.substring(2).toLongOrNull() ?: continue] = (doc.names[f.d]?.first ?: continue) to f.t
        }
        withContext(Dispatchers.Main) { if (by[r.id] != m) by = by + (r.id to m) }
    }

    /** The other devices of an Abgleich with the day they were last there. Reads a file: background thread. */
    suspend fun members(ctx: Context, r: SyncRoom): List<Pair<String, Long>> = withContext(Dispatchers.IO) {
        lock.withLock { runCatching { docOf(ctx, r).names.filterKeys { it != r.dev }.values.sortedBy { it.first } }.getOrDefault(emptyList()) }
    }
}

class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Sync.runAll(applicationContext)
        withContext(Dispatchers.Main) { Store.flush() }
        return Result.success()
    }
}
