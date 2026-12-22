package com.multiapp.data.net

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.multiapp.data.Library
import com.multiapp.data.PathMap
import com.multiapp.data.Reading
import com.multiapp.data.SafeFile
import com.multiapp.data.SafeName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Own book servers in the Bibliothek (long-run 19A): Komga, Kavita, Calibre and everything else that speaks OPDS.
 * Nothing goes online until the person adds one. Tapping a book loads it into a cache and opens it; ⤓ keeps it in
 * Books/Vom Server, where it is a normal book of the Bibliothek.
 */
object BookServers {
    const val FILE = "book_servers.json"

    /** [address] is sealed too: Kavita's holds a key. */
    data class Server(val id: Long, val name: String, val kind: Opds.Kind, val address: String, val user: String = "", val pass: String = "") {
        fun toJson(): JSONObject = JSONObject().put("id", id).put("n", name).put("k", kind.name).put("a", address).put("usr", user).put("pw", pass)
        companion object { fun from(o: JSONObject) = Server(o.getLong("id"), o.optString("n"), runCatching { Opds.Kind.valueOf(o.optString("k")) }.getOrDefault(Opds.Kind.OTHER), o.optString("a"), o.optString("usr"), o.optString("pw")) }
    }

    val list = mutableStateListOf<Server>()
    /** book -> 0..1 while it loads (-1 = size unknown) */
    val loading = mutableStateMapOf<String, Float>()
    /** counts up when a book was kept or removed */
    var version by mutableStateOf(0)
        private set
    private var loaded = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Main thread. */
    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        runCatching { File(ctx.filesDir, FILE).takeIf { it.isFile }?.let { f -> val a = JSONArray(f.readText()); for (i in 0 until a.length()) list += Server.from(a.getJSONObject(i)) } }
    }
    fun reload(ctx: Context) { loaded = false; list.clear(); load(ctx) }
    private fun save(ctx: Context) { runCatching { SafeFile.write(File(ctx.filesDir, FILE), JSONArray(list.map { it.toJson() }).toString().toByteArray()) } }

    fun put(ctx: Context, s: Server) { val i = list.indexOfFirst { it.id == s.id }; if (i >= 0) list[i] = s else list += s; save(ctx) }
    fun remove(ctx: Context, s: Server) { list.removeAll { it.id == s.id }; save(ctx); scope.launch { File(cache(ctx), "${s.id}").deleteRecursively() } }

    // ---- asking the server ----

    private val http by lazy { OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).build() }

    class WrongLogin : IOException("Anmeldung oder Passwort falsch")

    /** [url] with the sign-in of [s]; the password only ever goes to the server it belongs to. */
    private fun call(s: Server, start: String, url: String): Response {
        val u = url.toHttpUrlOrNull() ?: throw IOException("Die Adresse ist nicht gültig")
        val home = start.toHttpUrlOrNull()
        val same = home != null && home.host == u.host && home.port == u.port && home.scheme == u.scheme
        val pw = if (s.user.isEmpty()) "" else Secret.open(s.pass)
        if (!u.isHttps && !LocalNet.isLocalHost(u.host)) throw IOException("Außerhalb deines Heimnetzes nur mit https://. Über http:// wäre das Passwort unterwegs lesbar.")
        // Basic only when nobody can read along or in the own network; Calibre's own server then asks for Digest
        fun go(auth: String?) = http.newCall(Request.Builder().url(u).apply { if (auth != null) header("Authorization", auth) }.header("Accept", "application/atom+xml, */*").build()).execute()
        var r = go(if (same && s.user.isNotEmpty()) Credentials.basic(s.user, pw, Charsets.UTF_8) else null)
        if (r.code == 401 && same && s.user.isNotEmpty()) {
            val h = r.headers("WWW-Authenticate").firstOrNull { it.startsWith("Digest", true) }
            val path = u.encodedPath + (u.encodedQuery?.let { "?$it" } ?: "")
            val a = h?.let { Opds.digest(it, s.user, pw, "GET", path, com.multiapp.data.Sync.random(8)) }
            if (a != null) { r.close(); r = go(a) }
        }
        if (r.code == 401 || r.code == 403) { r.close(); throw WrongLogin() }
        if (!r.isSuccessful) { val c = r.code; r.close(); throw IOException(if (c == 404) "Unter dieser Adresse antwortet kein Bücher-Server" else "Server antwortet $c") }
        return r
    }

    private fun startOf(s: Server): String = Secret.open(s.address).ifEmpty { throw IOException("Die Adresse ist auf diesem Handy nicht lesbar. Bitte den Server neu eintragen.") }

    /** One page of the catalogue ([url] null = the first). Blocking. */
    fun page(s: Server, url: String? = null): Opds.Page {
        val start = startOf(s); val at = url ?: start
        return call(s, start, at).use { r -> Opds.parse(XmlRead.bytes(r.body!!.byteStream()), r.request.url.toString()) }
    }

    fun search(s: Server, link: String, words: String): Opds.Page {
        val start = startOf(s)
        val direct = Opds.searchUrl(link, null, link, words)
        val url = direct ?: call(s, start, link).use { r -> Opds.searchUrl(link, XmlRead.bytes(r.body!!.byteStream(), 1 shl 20), r.request.url.toString(), words) } ?: throw IOException("Dieser Server kann nicht suchen")
        return page(s, url)
    }

    /** For the dialog: reads the first page with what was typed. */
    fun check(kind: Opds.Kind, typed: String, user: String, pw: String): Pair<Server, Opds.Page> {
        val s = Server(System.nanoTime(), "", kind, Secret.seal(Opds.start(kind, typed)), user.trim(), Secret.seal(pw))
        return s to page(s)
    }

    // ---- covers ----

    private val covers = object : LruCache<String, Bitmap>(24 shl 20) { override fun sizeOf(k: String, v: Bitmap) = v.byteCount }
    private fun sum(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    private fun cache(ctx: Context) = File(ctx.cacheDir, "books").apply { mkdirs() }

    fun cover(ctx: Context, s: Server, url: String): Bitmap? {
        covers.get(url)?.let { return it }
        return runCatching {
            val f = File(File(cache(ctx), "${s.id}/covers").apply { mkdirs() }, sum(url))
            if (!f.isFile) { val b = call(s, startOf(s), url).use { XmlRead.bytes(it.body!!.byteStream(), 12 shl 20) }; SafeFile.write(f, b) }
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o)
            var n = 1; while (o.outWidth / (n * 2) >= 300) n *= 2
            BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = n })
        }.getOrNull()?.also { covers.put(url, it) }
    }

    // ---- books ----

    private fun nameOf(e: Opds.Entry): String = SafeName.of((if (e.author.isNotEmpty() && e.author.length < 60 && !e.title.contains(e.author)) "${e.title} - ${e.author}" else e.title).take(110)) + "." + e.ext
    private fun tempOf(ctx: Context, s: Server, e: Opds.Entry) = File(File(cache(ctx), "${s.id}/${sum(e.file!!).take(16)}"), nameOf(e))
    fun keptOf(ctx: Context, s: Server, e: Opds.Entry): File = File(File(root(ctx), SafeName.of(s.name)), nameOf(e))
    private fun root(ctx: Context): File {
        val pub = File(com.multiapp.data.FileOps.root, "Books")
        return if (com.multiapp.data.FileOps.hasAccess()) File(pub, "Vom Server") else File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "Books")
    }

    private fun get(s: Server, e: Opds.Entry, to: File) {
        to.parentFile?.mkdirs()
        val part = File(to.parentFile, to.name + ".part")
        try {
            call(s, startOf(s), e.file!!).use { r ->
                val total = r.body!!.contentLength().takeIf { it > 0 } ?: e.size
                if (r.header("Content-Type").orEmpty().startsWith("text/html")) throw IOException("Der Server hat kein Buch geschickt")
                r.body!!.byteStream().use { i -> part.outputStream().use { o ->
                    val b = ByteArray(1 shl 16); var n = 0L; var told = 0f
                    while (true) { val x = i.read(b); if (x < 0) break; o.write(b, 0, x); n += x
                        val p = if (total > 0) (n.toFloat() / total).coerceAtMost(1f) else -1f
                        if (p - told > .02f) { told = p; val k = e.file; scope.launch(Dispatchers.Main) { if (k in loading) loading[k] = p } } }
                    if (r.body!!.contentLength() > 0 && n != r.body!!.contentLength()) throw IOException("Verbindung abgebrochen")
                } }
            }
            if (!part.renameTo(to)) throw IOException("Die Datei konnte nicht gespeichert werden")
        } finally { part.delete() }
    }

    /** The file to open: the kept one, the one still in the cache, or loaded now. Main thread. */
    suspend fun open(ctx: Context, s: Server, e: Opds.Entry): Result<File> {
        val k = e.file!!
        if (k in loading) return Result.failure(IOException("Wird schon geladen"))
        loading[k] = -1f
        return try {
            withContext(Dispatchers.IO) { runCatching {
                keptOf(ctx, s, e).takeIf { it.isFile } ?: tempOf(ctx, s, e).also { f -> if (!f.isFile) { get(s, e, f); trim(ctx, f) }; f.setLastModified(System.currentTimeMillis()) }
            } }
        } finally { loading.remove(k) }
    }

    /** ⤓: the book stays on the phone. The place where you stopped reading comes along. */
    suspend fun keep(ctx: Context, s: Server, e: Opds.Entry): Result<File> {
        val k = e.file!!
        if (k in loading) return Result.failure(IOException("Wird schon geladen"))
        loading[k] = -1f
        val r = try {
            withContext(Dispatchers.IO) { runCatching {
                val to = keptOf(ctx, s, e); val had = tempOf(ctx, s, e)
                if (!to.isFile) if (had.isFile) SafeFile.copy(had, to) else get(s, e, to)
                to to had
            } }
        } finally { loading.remove(k) }
        r.onSuccess { (to, had) ->
            Reading.moved(PathMap(mapOf(had.absolutePath to to.absolutePath)))
            version++
            withContext(Dispatchers.IO) { had.delete(); runCatching { android.media.MediaScannerConnection.scanFile(ctx, arrayOf(to.path), null, null) }; runCatching { Library.scan(ctx) } }
        }
        return r.map { it.first }
    }

    private const val CACHE_MAX = 1L shl 30
    /** Books only opened, not kept: the oldest go when they take more than 1 GB. */
    private fun trim(ctx: Context, fresh: File) {
        val l = cache(ctx).walkTopDown().filter { it.isFile && it.parentFile?.name != "covers" && it != fresh }.sortedByDescending { it.lastModified() }.toList()
        var sum = fresh.length()
        l.forEach { sum += it.length(); if (sum > CACHE_MAX) it.delete() }
    }
}
