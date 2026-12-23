package com.multiapp.data.cut

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

/**
 * The better model „Fein“ (pick 3B): not in the app, loaded once when the person taps „Laden“, then offline. It lies in
 * the app's own repository (extra-models/) and is only used when its checksum is right.
 */
object FineModel {
    const val NAME = "isnet-general.mapk"
    const val MB = 39
    private const val URL_ = "https://raw.githubusercontent.com/patschgoo/Multi-App/main/extra-models/isnet-general.mapk.gz"
    private const val SHA = "fbdcc78ac63e8679b58d10ebe1799f890d94e1599e16d91eda290d54178cd7d4"
    private const val SIZE = 38_861_592L

    fun file(ctx: Context) = File(File(ctx.filesDir, "models"), NAME)
    fun ready(ctx: Context) = file(ctx).let { it.isFile && it.length() > 1_000_000 }
    fun delete(ctx: Context) { Cutter.close(); file(ctx).delete() }

    /** Loads it; [stop] is asked between pieces. Null = done, else the reason in words. Background thread. */
    fun load(ctx: Context, stop: () -> Boolean, progress: (Float) -> Unit): String? {
        val to = file(ctx); to.parentFile?.mkdirs()
        val gz = File(to.path + ".gz.tmp"); val tmp = File(to.path + ".tmp")
        try {
            if (to.parentFile!!.usableSpace < SIZE * 7) return "Zu wenig Speicherplatz auf dem Handy"
            val sum = MessageDigest.getInstance("SHA-256")
            val c = URL(URL_).openConnection() as HttpURLConnection
            c.connectTimeout = 20_000; c.readTimeout = 30_000
            // the file itself is gzip: no second packing on the way
            c.setRequestProperty("Accept-Encoding", "identity")
            try {
                if (c.responseCode != 200) return "Der Server antwortet nicht (${c.responseCode})"
                DigestInputStream(c.inputStream, sum).use { i ->
                    gz.outputStream().use { o ->
                        val b = ByteArray(1 shl 16); var got = 0L
                        while (true) {
                            if (stop()) return "Abgebrochen"
                            val n = i.read(b); if (n < 0) break
                            got += n; if (got > SIZE) break
                            o.write(b, 0, n); progress((got.toFloat() / SIZE).coerceAtMost(1f))
                        }
                    }
                }
            } finally { c.disconnect() }
            if (gz.length() != SIZE || sum.digest().joinToString("") { "%02x".format(it) } != SHA) return "Die Datei kam nicht vollständig an"
            GZIPInputStream(gz.inputStream(), 1 shl 16).use { i -> tmp.outputStream().use { i.copyTo(it) } }
            to.delete()
            return if (tmp.renameTo(to)) null else "Konnte nicht gespeichert werden"
        } catch (e: java.io.IOException) { return "Keine Verbindung zum Internet" }
        finally { gz.delete(); tmp.delete() }
    }
}
