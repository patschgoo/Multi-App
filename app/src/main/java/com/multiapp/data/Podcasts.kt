package com.multiapp.data

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.multiapp.data.net.XmlRead
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Podcasts in Musik (long-run 19B): subscribe by name or feed address, new episodes load on Wi-Fi, heard and old ones go by
 * themselves. Nothing goes online until the first one is added. Only the feeds themselves are asked, straight from the
 * phone; the search by name asks Apple's public podcast list and sends just the words typed.
 */
object Podcasts {
    const val FILE = "podcasts.json"

    data class Show(
        val id: String, val url: String, val title: String, val author: String = "", val text: String = "", val image: String = "",
        val since: Long = System.currentTimeMillis(), val last: Long = 0, val error: String = "", val tag: String = "", val eps: List<PodFeed.Ep> = emptyList(),
        /** episodes that stay whatever the rules say, and ones the person deleted (not loaded again) */
        val kept: Set<String> = emptySet(), val gone: Set<String> = emptySet(),
        /** episode -> when it was heard to the end */
        val heard: Map<String, Long> = emptyMap(),
        /** when the page was last open: newer episodes are „neu“ */
        val looked: Long = System.currentTimeMillis(),
    ) {
        val fresh get() = eps.count { it.date > looked && it.guid !in heard }
        fun toJson(): JSONObject = JSONObject().put("id", id).put("url", url).put("title", title).put("author", author).put("text", text).put("image", image).put("since", since).put("last", last)
            .put("error", error).put("tag", tag).put("kept", JSONArray(kept.toList())).put("gone", JSONArray(gone.toList())).put("heard", JSONObject(heard)).put("looked", looked)
            .put("eps", JSONArray(eps.map { JSONObject().put("g", it.guid).put("t", it.title).put("u", it.url).put("d", it.date).put("s", it.seconds).put("x", it.text).put("z", it.size).put("e", it.ext) }))
        companion object {
            fun from(o: JSONObject): Show {
                fun set(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty()
                return Show(idOf(o.getString("url")), o.getString("url"), o.optString("title"), o.optString("author"), o.optString("text"), o.optString("image"), o.optLong("since"), o.optLong("last"),
                    o.optString("error"), o.optString("tag"), o.optJSONArray("eps")?.let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { e ->
                        PodFeed.Ep(e.getString("g"), e.optString("t"), e.optString("u"), e.optLong("d"), e.optInt("s"), e.optString("x"), e.optLong("z"), e.optString("e", "mp3").filter { it.isLetterOrDigit() }.take(5)) } } }.orEmpty(),
                    set("kept"), set("gone"), o.optJSONObject("heard")?.let { h -> h.keys().asSequence().associateWith { h.getLong(it) } }.orEmpty(), o.optLong("looked"))
            }
        }
    }

    /** [auto] newest episodes load by themselves (0 = none); days after which heard and old ones go (-1 / 0 = never). */
    data class Rules(val auto: Int = 3, val wifi: Boolean = true, val heardDays: Int = 1, val oldDays: Int = 30)

    val shows = mutableStateListOf<Show>()
    var rules by mutableStateOf(Rules())
        private set
    /** episode address -> 0..1 while it loads (-1 = size unknown) */
    val loading = mutableStateMapOf<String, Float>()
    var refreshing by mutableStateOf(false)
        private set
    /** counts up when files came or went */
    var version by mutableStateOf(0)
        private set
    @Volatile private var loaded = false
    @Volatile private var dir: File? = null
    /** file -> show and episode; read from the player's threads */
    @Volatile private var index: Map<String, Pair<Show, PodFeed.Ep>> = emptyMap()
    private val lock = Mutex()

    fun idOf(s: String): String = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

    /** Any thread; read ahead at the start because the player's last queue may hold episodes. */
    @Synchronized fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "podcasts")
        val f = File(ctx.filesDir, FILE)
        if (f.isFile) runCatching {
            val o = JSONObject(f.readText())
            o.optJSONObject("rules")?.let { r -> rules = Rules(r.optInt("auto", 3), r.optBoolean("wifi", true), r.optInt("heard", 1), r.optInt("old", 30)) }
            val a = o.getJSONArray("shows")
            val l = (0 until a.length()).mapNotNull { runCatching { Show.from(a.getJSONObject(it)) }.getOrNull() }
            shows.clear(); shows.addAll(l.distinctBy { it.id })
        }
        reindex()
    }
    fun reload(ctx: Context) { loaded = false; load(ctx); schedule(ctx) }

    private fun reindex() { index = shows.flatMap { s -> s.eps.map { fileOf(s, it).path to (s to it) } }.toMap() }
    private val saver = java.util.concurrent.Executors.newSingleThreadExecutor()
    private fun save(ctx: Context) {
        reindex()
        val l = shows.toList(); val r = rules; val f = File(ctx.filesDir, FILE)
        saver.execute { runCatching { SafeFile.write(f, JSONObject().put("rules", JSONObject().put("auto", r.auto).put("wifi", r.wifi).put("heard", r.heardDays).put("old", r.oldDays))
            .put("shows", JSONArray(l.map { it.toJson() })).toString().toByteArray()) } }
    }
    fun setRules(ctx: Context, r: Rules) { rules = r; save(ctx); schedule(ctx) }
    private fun set(ctx: Context, id: String, f: (Show) -> Show) { val i = shows.indexOfFirst { it.id == id }; if (i >= 0) { shows[i] = f(shows[i]); save(ctx) } }

    fun folder(s: Show) = File(dir ?: File("/"), s.id)
    fun fileOf(s: Show, e: PodFeed.Ep) = File(folder(s), idOf(e.guid) + "." + e.ext)
    fun coverOf(s: Show) = File(folder(s), "cover.jpg")

    // ---- for the player: an episode that isn't on the phone plays from the internet ----

    fun find(f: File): Pair<Show, PodFeed.Ep>? = index[f.path]
    fun uriOf(f: File): Uri? = find(f)?.takeIf { !f.isFile }?.let { Uri.parse(it.second.url) }
    fun track(f: File): AudioLib.Track? = find(f)?.let { (s, e) -> AudioLib.Track(f, e.title, s.title, s.title, "pod|${s.id}", 0, 0, e.seconds * 1000L, e.date, false, false, true, true) }
    /** Heard to the end. Any thread. */
    fun heard(f: File) {
        val (s, e) = find(f) ?: return
        val now = System.currentTimeMillis()
        android.os.Handler(android.os.Looper.getMainLooper()).post { set(Store.app, s.id) { it.copy(heard = it.heard + (e.guid to now)) } }
    }
    fun setHeard(ctx: Context, s: Show, e: PodFeed.Ep, on: Boolean) {
        set(ctx, s.id) { it.copy(heard = if (on) it.heard + (e.guid to System.currentTimeMillis()) else it.heard - e.guid) }
        track(fileOf(s, e))?.let { AudioLib.setDone(ctx, it, on) }
    }
    fun setKept(ctx: Context, s: Show, e: PodFeed.Ep, on: Boolean) = set(ctx, s.id) { it.copy(kept = if (on) it.kept + e.guid else it.kept - e.guid) }
    fun looked(ctx: Context, s: Show) { if (s.fresh > 0) set(ctx, s.id) { it.copy(looked = System.currentTimeMillis()) } }

    /** Plays [e] and then the newer episodes, the way a podcast goes on. */
    fun play(ctx: Context, s: Show, e: PodFeed.Ep) {
        val i = s.eps.indexOf(e); if (i < 0) return
        Music.playQueue(ctx, s.eps.subList((i - 20).coerceAtLeast(0), i + 1).reversed().map { fileOf(s, it) }, 0)
    }

    // ---- online ----

    private val http by lazy { OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).build() }
    private fun req(url: String): Request.Builder = Request.Builder().url(url.toHttpUrlOrNull() ?: throw IOException("Die Adresse ist nicht gültig")).header("User-Agent", "Multi-App (Android)")

    class Hit(val title: String, val author: String, val feed: String, val image: String, val count: Int)

    /** Podcasts by name. Blocking. */
    fun search(words: String): List<Hit> {
        val c = Locale.getDefault().country.takeIf { it.length == 2 } ?: "DE"
        val t = http.newCall(req("https://itunes.apple.com/search?media=podcast&limit=30&country=$c&term=" + URLEncoder.encode(words.trim(), "UTF-8")).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("Server antwortet ${r.code}"); String(XmlRead.bytes(r.body!!.byteStream(), 4 shl 20)) }
        val a = JSONObject(t).optJSONArray("results") ?: return emptyList()
        return (0 until a.length()).mapNotNull { i -> a.getJSONObject(i).let { o ->
            Hit(o.optString("collectionName"), o.optString("artistName"), o.optString("feedUrl").ifEmpty { return@mapNotNull null }, o.optString("artworkUrl600").ifEmpty { o.optString("artworkUrl100") }, o.optInt("trackCount")) } }
    }

    private class Got(val feed: PodFeed.Feed?, val tag: String)
    private fun fetch(url: String, tag: String): Got = http.newCall(req(url).apply { if (tag.isNotEmpty()) header("If-None-Match", tag) }.build()).execute().use { r ->
        if (r.code == 304) return Got(null, tag)
        if (!r.isSuccessful) throw IOException(if (r.code == 404 || r.code == 410) "Unter dieser Adresse liegt kein Podcast mehr" else "Server antwortet ${r.code}")
        Got(PodFeed.parse(XmlRead.bytes(r.body!!.byteStream()), r.request.url.toString()), r.header("ETag").orEmpty())
    }

    fun cleanUrl(typed: String): String { val t = typed.trim(); return when { t.startsWith("feed://") -> "https://" + t.removePrefix("feed://"); t.startsWith("feed:") -> t.removePrefix("feed:"); "://" in t -> t; else -> "https://$t" } }
    fun isAddress(t: String) = t.trim().let { "://" in it || (!it.contains(' ') && Regex("[^/]+\\.[a-z]{2,}(/.*)?", RegexOption.IGNORE_CASE).matches(it)) }

    /** Subscribes to the feed at [typed]. */
    suspend fun add(ctx: Context, typed: String): Result<Show> {
        load(ctx)
        val url = cleanUrl(typed); val id = idOf(url)
        shows.firstOrNull { it.id == id }?.let { return Result.success(it) }
        val r = withContext(Dispatchers.IO) { runCatching { fetch(url, "") } }
        return r.map { g -> val f = g.feed!!
            val s = Show(id, url, f.title, f.author, f.text, f.image, last = System.currentTimeMillis(), tag = g.tag, eps = f.eps)
            if (shows.none { it.id == id }) shows.add(0, s)
            save(ctx); schedule(ctx)
            withContext(Dispatchers.IO) { picture(s) }
            version++
            s
        }
    }

    private fun picture(s: Show) {
        val f = coverOf(s)
        if (f.isFile || s.image.isEmpty()) return
        runCatching {
            val b = http.newCall(req(s.image).build()).execute().use { r -> if (!r.isSuccessful) return; XmlRead.bytes(r.body!!.byteStream(), 20 shl 20) }
            // feeds often carry pictures of 3000 points and more: a small copy is enough
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }; android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size, o)
            var n = 1; while (o.outWidth / (n * 2) >= 512) n *= 2
            val bmp = android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = n }) ?: return
            SafeFile.write(f, java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray())
        }
    }

    /** Into the Papierkorb; its loaded episodes go from the phone at once. Returns its number there. */
    fun remove(ctx: Context, s: Show): Long {
        if (Music.current?.path?.startsWith(folder(s).path) == true) Music.stop()
        shows.removeAll { it.id == s.id }; save(ctx); schedule(ctx)
        val d = folder(s); saver.execute { d.deleteRecursively() }
        return ItemTrash.put(s)
    }
    fun putBack(ctx: Context, s: Show) {
        load(ctx)
        if (shows.any { it.id == s.id }) return
        shows.add(0, s); save(ctx); schedule(ctx); version++
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch { picture(s); withContext(Dispatchers.Main) { version++ } }
    }

    /** ⤓ on an episode. Main thread. */
    suspend fun download(ctx: Context, s: Show, e: PodFeed.Ep): Result<File> {
        if (e.url in loading) return Result.failure(IOException("Wird schon geladen"))
        loading[e.url] = -1f
        val to = fileOf(s, e)
        val r = try { withContext(Dispatchers.IO) { runCatching { get(e, to); to } } } finally { loading.remove(e.url) }
        if (r.isSuccess) { version++; set(ctx, s.id) { it.copy(gone = it.gone - e.guid) } }
        return r
    }

    private fun get(e: PodFeed.Ep, to: File) {
        if (to.isFile) return
        to.parentFile?.mkdirs()
        val part = File(to.path + ".part")
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        // goes on where it stopped, but only when it is still the same file: two versions glued together would be broken sound
        val mark = File(part.path + ".tag")
        val same = if (mark.isFile) runCatching { mark.readText() }.getOrDefault("") else ""
        if (same.isEmpty()) part.delete()
        val had = part.length()
        http.newCall(req(e.url).apply { if (had > 0) header("Range", "bytes=$had-").header("If-Range", same) }.build()).execute().use { r ->
            if (r.code == 416) { part.delete(); mark.delete(); throw IOException("Verbindung abgebrochen") }
            if (!r.isSuccessful) throw IOException("Server antwortet ${r.code}")
            val on = r.code == 206
            if (on && PodFeed.rangeStart(r.header("Content-Range")) != had) { part.delete(); mark.delete(); throw IOException("Verbindung abgebrochen") }
            if (!on) runCatching { PodFeed.sameMark(r.header("ETag"), r.header("Last-Modified")).let { if (it.isEmpty()) mark.delete() else mark.writeText(it) } }
            if (r.header("Content-Type").orEmpty().startsWith("text/html")) throw IOException("Der Server hat keine Folge geschickt")
            val len = r.body!!.contentLength(); val total = if (len > 0) len + (if (on) had else 0) else e.size
            var n = if (on) had else 0L; var told = 0f
            r.body!!.byteStream().use { i -> java.io.FileOutputStream(part, on).use { o ->
                val b = ByteArray(1 shl 16)
                while (true) { val x = i.read(b); if (x < 0) break; o.write(b, 0, x); n += x
                    val p = if (total > 0) (n.toFloat() / total).coerceAtMost(1f) else -1f
                    if (p - told > .02f) { told = p; main.post { if (e.url in loading) loading[e.url] = p } } }
            } }
            if (len > 0 && n != total) throw IOException("Verbindung abgebrochen")
        }
        mark.delete()
        if (!part.renameTo(to)) throw IOException("Die Datei konnte nicht gespeichert werden")
    }

    /** Removes the file of an episode; it isn't loaded again by itself. */
    fun drop(ctx: Context, s: Show, e: PodFeed.Ep) {
        val f = fileOf(s, e)
        if (Music.current?.path == f.path) Music.stop()
        f.delete(); set(ctx, s.id) { it.copy(gone = it.gone + e.guid, kept = it.kept - e.guid) }; version++
    }

    private fun onWifi(ctx: Context) = CloudBackup.onWifi(ctx)

    /** Asks all feeds for new episodes, loads and removes by the [rules]. [hand] = pulled by the person: feeds always, files only as allowed. */
    suspend fun refresh(ctx: Context, hand: Boolean): Int {
        withContext(Dispatchers.Main) { load(ctx) }
        if (shows.isEmpty() || !lock.tryLock()) return 0
        var new = 0
        try {
            withContext(Dispatchers.Main) { refreshing = true }
            for (s in shows.toList()) {
                if (!hand && System.currentTimeMillis() - s.last < 3 * 3600_000L) continue
                val r = withContext(Dispatchers.IO) { runCatching { fetch(s.url, s.tag) } }
                withContext(Dispatchers.Main) { set(ctx, s.id) { o -> r.fold({ g ->
                    val f = g.feed
                    if (f == null) o.copy(last = System.currentTimeMillis(), error = "") else {
                        new += f.eps.count { e -> o.eps.none { it.guid == e.guid } }
                        // episodes the feed dropped stay in the list while their file is here
                        val old = o.eps.filter { e -> f.eps.none { it.guid == e.guid } && fileOf(o, e).isFile }
                        val all = f.eps + old; val ids = all.map { it.guid }.toSet()
                        o.copy(title = f.title, author = f.author, text = f.text, image = f.image, eps = all, tag = g.tag, last = System.currentTimeMillis(), error = "",
                            heard = o.heard.filterKeys { it in ids }, gone = o.gone.filter { it in ids }.toSet(), kept = o.kept.filter { it in ids }.toSet())
                    }
                }, { o.copy(error = ErrorText.of(it)) }) } }
                withContext(Dispatchers.IO) { picture(s) }
            }
        } finally { lock.unlock(); withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) { refreshing = false } }
        tidy(ctx)
        return new
    }

    /** Loads new episodes and deletes heard and old ones by the rules. */
    private suspend fun tidy(ctx: Context) {
        val now = System.currentTimeMillis()
        for (id in withContext(Dispatchers.Main) { shows.map { it.id } }) {
            val s = withContext(Dispatchers.Main) { shows.firstOrNull { it.id == id } } ?: continue
            val on = withContext(Dispatchers.IO) { s.eps.mapNotNull { e -> fileOf(s, e).takeIf { it.isFile }?.let { e.guid to it.lastModified() } }.toMap() }
            val p = PodFeed.plan(s.eps, on, s.heard, s.kept, s.gone, rules.auto, rules.heardDays, rules.oldDays, s.since, now)
            val playing = withContext(Dispatchers.Main) { Music.queue.map { it.path }.toSet() }
            p.drop.map { fileOf(s, it) }.filter { it.path !in playing }.forEach { withContext(Dispatchers.IO) { it.delete() } }
            // half-loaded files nobody finished
            withContext(Dispatchers.IO) { folder(s).listFiles()?.filter { (it.name.endsWith(".part") || it.name.endsWith(".part.tag")) && now - it.lastModified() > 3 * 86_400_000L }?.forEach { it.delete() } }
            if (p.drop.isNotEmpty()) withContext(Dispatchers.Main) { version++ }
            if (rules.wifi && !onWifi(ctx)) continue
            for (e in p.load) withContext(Dispatchers.Main) { download(ctx, s, e) }
        }
    }

    private const val WORK = "podcasts"
    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        if (shows.isEmpty()) { wm.cancelUniqueWork(WORK); return }
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, PeriodicWorkRequestBuilder<PodcastWorker>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(if (rules.wifi) NetworkType.UNMETERED else NetworkType.CONNECTED).setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).build()).build())
    }
}

class PodcastWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        withContext(Dispatchers.Main) { Store.load(applicationContext) }
        Podcasts.refresh(applicationContext, hand = false)
        return Result.success()
    }
}
