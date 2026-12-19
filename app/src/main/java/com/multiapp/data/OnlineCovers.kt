package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.ConnectivityManager
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Covers from the internet, only when the person wants it: "Online suchen" by hand (asks once) or the automatic search
 * (Einstellungen › Bibliothek, off by default, Wi-Fi only). Only the title is sent, never files.
 * Comics, manga, webtoons: AniList and MangaDex. Books: Open Library.
 */
object OnlineCovers {
    data class Hit(val source: String, val title: String, val url: String, val names: List<String>)

    private val http by lazy { OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build() }
    private const val UA = "Multi-App (Android)"

    private fun get(url: String): String? = runCatching {
        http.newCall(Request.Builder().url(url).header("User-Agent", UA).build()).execute().use { r -> if (r.isSuccessful) r.body?.string() else null }
    }.getOrNull()

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun aniList(q: String): List<Hit> = runCatching {
        val query = "query(\$s:String){Page(perPage:6){media(search:\$s,type:MANGA){title{romaji english native} synonyms coverImage{extraLarge large}}}}"
        val body = JSONObject().put("query", query).put("variables", JSONObject().put("s", q)).toString().toRequestBody("application/json".toMediaType())
        val txt = http.newCall(Request.Builder().url("https://graphql.anilist.co").header("User-Agent", UA).header("Accept", "application/json").post(body).build())
            .execute().use { r -> if (r.isSuccessful) r.body?.string() else null } ?: return emptyList()
        val a = JSONObject(txt).getJSONObject("data").getJSONObject("Page").getJSONArray("media")
        (0 until a.length()).mapNotNull { i ->
            val m = a.getJSONObject(i)
            val t = m.optJSONObject("title")
            val names = listOfNotNull(t?.optString("english"), t?.optString("romaji"), t?.optString("native")).filter { it.isNotBlank() && it != "null" } +
                (m.optJSONArray("synonyms")?.let { s -> (0 until s.length()).map { s.optString(it) } } ?: emptyList())
            val url = m.optJSONObject("coverImage")?.let { c -> c.optString("extraLarge").ifBlank { c.optString("large") } }?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
            Hit("AniList", names.firstOrNull() ?: q, url, names)
        }
    }.getOrDefault(emptyList())

    private fun mangaDex(q: String): List<Hit> = runCatching {
        val txt = get("https://api.mangadex.org/manga?title=${enc(q)}&limit=6&includes%5B%5D=cover_art&contentRating%5B%5D=safe&contentRating%5B%5D=suggestive") ?: return emptyList()
        val a = JSONObject(txt).getJSONArray("data")
        (0 until a.length()).mapNotNull { i ->
            val m = a.getJSONObject(i)
            val id = m.optString("id").ifBlank { return@mapNotNull null }
            val at = m.optJSONObject("attributes")
            val names = ArrayList<String>()
            at?.optJSONObject("title")?.let { t -> t.keys().forEach { names += t.optString(it) } }
            at?.optJSONArray("altTitles")?.let { alt -> for (k in 0 until alt.length()) alt.optJSONObject(k)?.let { t -> t.keys().forEach { names += t.optString(it) } } }
            val rel = m.optJSONArray("relationships") ?: return@mapNotNull null
            val file = (0 until rel.length()).map { rel.getJSONObject(it) }.firstOrNull { it.optString("type") == "cover_art" }
                ?.optJSONObject("attributes")?.optString("fileName")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Hit("MangaDex", names.firstOrNull() ?: q, "https://uploads.mangadex.org/covers/$id/$file.512.jpg", names)
        }
    }.getOrDefault(emptyList())

    private fun openLibrary(q: String): List<Hit> = runCatching {
        val txt = get("https://openlibrary.org/search.json?q=${enc(q)}&limit=8&fields=title,author_name,cover_i") ?: return emptyList()
        val a = JSONObject(txt).getJSONArray("docs")
        (0 until a.length()).mapNotNull { i ->
            val d = a.getJSONObject(i)
            val c = d.optLong("cover_i", 0L).takeIf { it > 0 } ?: return@mapNotNull null
            val t = d.optString("title")
            val au = d.optJSONArray("author_name")?.optString(0)
            Hit("Open Library", if (au.isNullOrBlank()) t else "$t · $au", "https://covers.openlibrary.org/b/id/$c-L.jpg", listOf(t))
        }
    }.getOrDefault(emptyList())

    /** Blocking. */
    fun search(q: String, comic: Boolean): List<Hit> =
        if (comic) (aniList(q) + mangaDex(q)).distinctBy { it.url } else openLibrary(q)

    /** Blocking. */
    fun download(url: String, maxW: Int = 800): Bitmap? = runCatching {
        val bytes = http.newCall(Request.Builder().url(url).header("User-Agent", UA).build()).execute().use { r -> if (r.isSuccessful) r.body?.bytes() else null } ?: return null
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))) { d, info, _ ->
            var s = 1; while (info.size.width / (s * 2) >= maxW) s *= 2
            d.setTargetSampleSize(s); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }.getOrNull()

    private fun unmetered(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        cm.activeNetwork != null && !cm.isActiveNetworkMetered
    }.getOrDefault(false)

    /**
     * The automatic search: for a series without a real cover in its files, if switched on and on Wi-Fi.
     * A found cover is kept in filesDir/webcovers; no match is remembered for 7 days.
     */
    fun auto(ctx: Context, title: String, comic: Boolean): Bitmap? {
        if (!Store.prefs.coverWeb) return null
        val h = MessageDigest.getInstance("SHA-1").digest("$comic:$title".toByteArray()).take(10).joinToString("") { "%02x".format(it) }
        val dir = File(ctx.filesDir, "webcovers").apply { mkdirs() }
        val f = File(dir, "$h.jpg"); val none = File(dir, "$h.none")
        if (f.exists()) return android.graphics.BitmapFactory.decodeFile(f.path)
        if (none.exists() && System.currentTimeMillis() - none.lastModified() < 7 * 86_400_000L) return null
        if (!unmetered(ctx)) return null
        val hit = search(title, comic).firstOrNull { hit -> hit.names.any { LibNames.sameTitle(title, it) } }
        val bmp = hit?.let { download(it.url) }
        if (bmp == null) { runCatching { none.writeText("") ; none.setLastModified(System.currentTimeMillis()) }; return null }
        runCatching { f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
        return bmp
    }

    /** Forgets automatic results (switching off, or "Titelbilder neu suchen"). */
    fun clear(ctx: Context) { File(ctx.filesDir, "webcovers").deleteRecursively() }
}
