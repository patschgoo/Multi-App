package com.multiapp.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Process
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Which app a screenshot was taken in, read from its file name. Pure, so it can be tested.
 * Samsung, Huawei, Motorola: `Screenshot_20261219_132301_Chrome` / `…_com.whatsapp`; Xiaomi: `Screenshot_2026-12-19-13-23-01-123_com.whatsapp`;
 * OnePlus, Oppo, realme (ColorOS): `Screenshot_2026-12-19-13-23-01-12_<32 letter code>` (the code is the MD5 of the app's package name);
 * Pixel and others: no app at all.
 */
object ShotApps {
    private val RX = Regex("""(?i)^screen[_-]?shots?[_-](?:\d{8}|\d{4}-\d{2}-\d{2})[-_](?:\d{6,9}|\d{2}-\d{2}-\d{2}(?:-\d{1,4})?)(?:[_-](.+))?$""")
    private val HEX = Regex("^[0-9a-fA-F]{32}$")
    private val KNOWN = mapOf("com.whatsapp" to "WhatsApp", "com.whatsapp.w4b" to "WhatsApp Business", "com.android.chrome" to "Chrome",
        "org.telegram.messenger" to "Telegram", "com.instagram.android" to "Instagram", "com.google.android.youtube" to "YouTube",
        "com.multiapp" to "Multi-App", "com.android.settings" to "Einstellungen", "com.sec.android.app.launcher" to "Startbildschirm",
        "com.google.android.apps.maps" to "Maps", "com.facebook.katana" to "Facebook", "com.facebook.orca" to "Messenger",
        "com.zhiliaoapp.musically" to "TikTok", "com.snapchat.android" to "Snapchat", "org.mozilla.firefox" to "Firefox",
        "com.sec.android.app.sbrowser" to "Samsung Internet", "com.google.android.gm" to "Gmail", "com.spotify.music" to "Spotify",
        "org.thoughtcrime.securesms" to "Signal", "com.discord" to "Discord", "com.reddit.frontpage" to "Reddit", "com.twitter.android" to "X")

    /** The app part of the name: a package (com.whatsapp), an app name (Chrome) or a 32 letter code; null when there is none. */
    fun key(name: String): String? {
        val base = name.substringBeforeLast('.').replace(Regex("""\s*(\(\d+\)|~\d+)$"""), "")
        return RX.find(base)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun isCode(key: String) = HEX.matches(key)
    fun isPackage(key: String) = key.count { it == '.' } >= 1 && !key.contains(' ') && key.first().isLetter()

    /** A readable name for a package or name key (not for codes). */
    fun label(key: String): String {
        KNOWN[key.lowercase()]?.let { return it }
        if (isPackage(key)) return key.split('.').last { it.isNotBlank() }.replaceFirstChar { it.uppercase() }
        return key.replace('_', ' ')
    }

    fun knownLabel(pkg: String): String? = KNOWN[pkg.lowercase()]
    fun knownPackage(label: String): String? = KNOWN.entries.firstOrNull { it.value.equals(label, true) }?.key

    /** The app name, when the file name tells it without looking at the phone's apps. */
    fun of(name: String): String? = key(name)?.takeIf { !isCode(it) }?.let { label(it) }

    fun md5(s: String): String = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    // ---------------------------------------------------------------------------------------- what the screenshot shows

    val KINDS = listOf("Chat", "Webseite", "Karte", "QR-Code", "Beleg", "Fotos")
    private val CHAT = setOf("WhatsApp", "WhatsApp Business", "Telegram", "Signal", "Messenger", "Nachrichten", "Messages", "Threema", "Discord", "Snapchat", "Teams", "Slack")
    private val WEB = setOf("Chrome", "Firefox", "Samsung Internet", "Internet", "Brave", "Opera", "Edge", "DuckDuckGo", "Vivaldi", "Browser")
    private val MAP = setOf("Maps", "Google Maps", "OsmAnd", "Waze", "HERE WeGo", "Organic Maps", "Karten", "Komoot")
    private val PHOTO = setOf("Instagram", "Kamera", "Camera", "Galerie", "Gallery", "Fotos", "Photos", "Pinterest", "TikTok")
    private val TIME = Regex("""\b([01]?\d|2[0-3]):[0-5]\d\b""")
    private val URL = Regex("""(?i)(https?://|www\.)|\b[\w-]+\.(com|de|org|net|io|eu|at|ch)\b""")
    private val ROUTE = Regex("""(?i)\b(route|navigation|ankunft|anfahrt|wegbeschreibung)\b""")
    private val DIST = Regex("""(?i)\b\d+([.,]\d)?\s?(km|min)\b""")
    private val RECEIPT = Regex("""(?i)\b(summe|gesamt|gesamtbetrag|total|mwst|ust|rechnung|quittung|bestellung|betrag|zahlung|bezahlt|kassenbon)\b""")
    private val MONEY = Regex("""\d+[.,]\d{2}\s?(€|eur\b)|€\s?\d""", RegexOption.IGNORE_CASE)

    /** A guess what a screenshot shows, from the app, the text read in it and whether it holds a code. */
    fun kinds(text: String, app: String?, hasCode: Boolean): Set<String> = buildSet {
        val t = text.trim()
        if (app in CHAT || TIME.findAll(t).count() >= 5) add("Chat")
        if (app in WEB || URL.containsMatchIn(t)) add("Webseite")
        if (app in MAP || (ROUTE.containsMatchIn(t) && DIST.containsMatchIn(t))) add("Karte")
        if (hasCode) add("QR-Code")
        if (RECEIPT.containsMatchIn(t) && MONEY.containsMatchIn(t)) add("Beleg")
        if (app in PHOTO || t.length < 25) add("Fotos")
    }
}

/**
 * Knows the app of each screenshot: from the name (all phone brands, codes matched against the installed apps), set by hand
 * („App festlegen“), or, when the person turned it on, the app that was open at that minute (Android's usage access).
 * Also reads the text in screenshots on the phone (ML Kit, no internet) for the search and the „Inhalt“ filter.
 * Kept on the phone only: filesDir/shotapps.json and shottext.json.
 */
object ShotIndex {
    data class App(val label: String, val pkg: String?)
    data class Text(val mtime: Long, val text: String, val kinds: Set<String>)

    const val OTHER = "Andere"
    private val io = Executors.newSingleThreadExecutor()
    private var dir: File? = null

    /** set by hand: "k:<key>" (all with this code/name) or "p:<path>" → package, or "=Label" */
    var manual by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    /** path → package that was open when it was taken ("" = looked, nothing found) */
    var seen by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var texts by mutableStateOf<Map<String, Text>>(emptyMap())
        private set
    /** bumps when the installed apps were read, so lists recompute */
    var ready by mutableIntStateOf(0)
        private set
    /** "124 von 154" while reading text, else null */
    var reading by mutableStateOf<String?>(null)
        private set

    @Volatile private var byHash: Map<String, String> = emptyMap()
    @Volatile private var labels: Map<String, String> = emptyMap()
    @Volatile private var byLabel: Map<String, String> = emptyMap()

    fun load(ctx: Context) {
        if (dir != null) return
        val d = ctx.filesDir
        dir = d
        runCatching {
            val o = JSONObject(File(d, "shotapps.json").readText())
            o.optJSONObject("manual")?.let { m -> manual = m.keys().asSequence().associateWith { m.optString(it) } }
            o.optJSONObject("seen")?.let { m -> seen = m.keys().asSequence().associateWith { m.optString(it) } }
        }
        runCatching {
            val o = JSONObject(File(d, "shottext.json").readText())
            texts = o.keys().asSequence().associateWith { k ->
                val e = o.getJSONObject(k)
                Text(e.optLong("m"), e.optString("t"), e.optString("k").split(',').filter { it.isNotBlank() }.toSet())
            }
        }
    }

    /** Reads the installed apps once (labels, package codes). Call from a background thread. */
    fun prepare(ctx: Context) {
        load(ctx)
        if (labels.isNotEmpty()) return
        val pm = ctx.packageManager
        val apps = runCatching { pm.getInstalledApplications(0) }.getOrDefault(emptyList<ApplicationInfo>())
        val l = HashMap<String, String>(); val h = HashMap<String, String>(); val b = HashMap<String, String>()
        apps.forEach { a ->
            val label = runCatching { pm.getApplicationLabel(a).toString() }.getOrDefault(a.packageName)
            l[a.packageName] = label
            h[ShotApps.md5(a.packageName)] = a.packageName
            val launcher = pm.getLaunchIntentForPackage(a.packageName) != null
            if (launcher || label.lowercase() !in b) b[label.lowercase()] = a.packageName
        }
        labels = l; byHash = h; byLabel = b
        ready++
    }

    fun installedLabel(pkg: String): String? = labels[pkg]

    /** Apps with a start screen, for „Andere App suchen …“ (after [prepare]). */
    fun launchable(ctx: Context): List<App> = labels.entries
        .filter { ctx.packageManager.getLaunchIntentForPackage(it.key) != null }
        .map { App(it.value, it.key) }.sortedBy { it.label.lowercase() }

    private fun fromValue(v: String): App? = when {
        v.isEmpty() -> null
        v.startsWith("=") -> App(v.drop(1), byLabel[v.drop(1).lowercase()])
        else -> App(labels[v] ?: ShotApps.label(v), v)
    }

    private fun fromPackage(pkg: String): App = App(ShotApps.knownLabel(pkg) ?: labels[pkg] ?: ShotApps.label(pkg), pkg.takeIf { labels.isEmpty() || it in labels })

    /** The app of the screenshot at [path] named [name]; [OTHER] when nothing tells it. */
    fun appOf(path: String, name: String): App {
        manual["p:$path"]?.let { v -> fromValue(v)?.let { return it } }
        val k = ShotApps.key(name)
        if (k != null) {
            manual["k:$k"]?.let { v -> fromValue(v)?.let { return it } }
            when {
                ShotApps.isCode(k) -> byHash[k.lowercase()]?.let { return fromPackage(it) }
                ShotApps.isPackage(k) -> return fromPackage(k)
                else -> {
                    val label = ShotApps.label(k)
                    return App(label, byLabel[label.lowercase()] ?: ShotApps.knownPackage(label))
                }
            }
        }
        seen[path]?.takeIf { it.isNotEmpty() }?.let { return fromPackage(it) }
        return App(OTHER, null)
    }

    fun appOf(f: File) = appOf(f.absolutePath, f.name)

    /** „App festlegen“: [app] null = back to what the name says. Same code or name → all of them; without one → only that file. */
    fun setApp(files: Collection<File>, app: App?) {
        val m = manual.toMutableMap()
        files.forEach { f ->
            val k = ShotApps.key(f.name)
            val slot = if (k != null) "k:$k" else "p:${f.absolutePath}"
            m.remove("p:${f.absolutePath}")
            if (app == null) m.remove(slot) else m[slot] = app.pkg ?: "=${app.label}"
        }
        manual = m
        saveApps()
    }

    fun hasManual(files: Collection<File>) = files.any { f -> "p:${f.absolutePath}" in manual || ShotApps.key(f.name)?.let { "k:$it" in manual } == true }

    // ---------------------------------------------------------------------------------------- the app that was open

    fun usageAllowed(ctx: Context): Boolean = runCatching {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        else @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    fun usageSettings(ctx: Context) {
        runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private val SKIP = Regex("""(?i)systemui|screenshot|screencapture|\.launcher|nexuslauncher""")

    /** For screenshots without an app in the name: asks Android which app was in front at that minute. Background thread. */
    fun learnOpen(ctx: Context, files: List<File>) {
        if (!Store.prefs.shotSeen || !usageAllowed(ctx)) return
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return
        val week = System.currentTimeMillis() - 10 * 86_400_000L
        val todo = files.filter { it.absolutePath !in seen && it.lastModified() > week && appOf(it).label == OTHER }
        if (todo.isEmpty()) return
        val m = seen.toMutableMap()
        todo.forEach { f ->
            val t = f.lastModified()
            var last = ""
            runCatching {
                val ev = usm.queryEvents(t - 30 * 60_000L, t + 1000)
                val e = UsageEvents.Event()
                while (ev.hasNextEvent()) {
                    ev.getNextEvent(e)
                    @Suppress("DEPRECATION")
                    if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && !SKIP.containsMatchIn(e.packageName)) last = e.packageName
                }
            }
            m[f.absolutePath] = last
        }
        seen = m
        saveApps()
    }

    private fun saveApps() {
        val d = dir ?: return
        val text = JSONObject().put("manual", JSONObject(manual)).put("seen", JSONObject(seen)).toString()
        io.execute { runCatching { val t = File(d, "shotapps.json.tmp"); t.writeText(text); t.renameTo(File(d, "shotapps.json")) } }
    }

    // ---------------------------------------------------------------------------------------- text in the picture

    fun textOf(f: File): Text? = texts[f.absolutePath]?.takeIf { it.mtime == f.lastModified() }

    /** Where [q] was found in the picture: „…Rechnung Nr. 42…“, or null. */
    fun snippet(f: File, q: String): String? {
        val t = textOf(f)?.text ?: return null
        val i = t.indexOf(q, ignoreCase = true)
        if (i < 0) return null
        val s = (i - 12).coerceAtLeast(0); val e = (i + q.length + 16).coerceAtMost(t.length)
        return "…" + t.substring(s, e).replace('\n', ' ').trim() + "…"
    }

    private val reader = Any()

    /** Reads the text of screenshots not read yet, newest first. Background thread; safe to call twice (the second waits). */
    fun readTexts(ctx: Context, files: List<File>) {
        if (!Store.prefs.shotRead) return
        load(ctx)
        synchronized(reader) {
            val todo = files.filter { textOf(it) == null }.sortedByDescending { it.lastModified() }
            if (todo.isEmpty()) return
            val scanner = runCatching { com.google.mlkit.vision.barcode.BarcodeScanning.getClient() }.getOrNull()
            try {
                var done = files.size - todo.size
                todo.forEachIndexed { i, f ->
                    reading = "${done} von ${files.size}"
                    val e = runCatching { read(f, scanner) }.getOrNull()
                    if (e != null) texts = texts + (f.absolutePath to e)
                    done++
                    if (i % 10 == 9) saveTexts(files)
                }
                saveTexts(files)
            } finally {
                reading = null
                runCatching { scanner?.close() }
            }
        }
    }

    private fun read(f: File, scanner: com.google.mlkit.vision.barcode.BarcodeScanner?): Text {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.absolutePath, o)
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / sample > 2400) sample *= 2
        val b = BitmapFactory.decodeFile(f.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return Text(f.lastModified(), "", emptySet())
        try {
            val text = runCatching { com.multiapp.data.scan.Ocr.read(b).text }.getOrDefault("")
            val code = scanner != null && runCatching {
                com.google.android.gms.tasks.Tasks.await(scanner.process(com.google.mlkit.vision.common.InputImage.fromBitmap(b, 0))).isNotEmpty()
            }.getOrDefault(false)
            val t = text.take(3000)
            return Text(f.lastModified(), t, ShotApps.kinds(t, appOf(f).label, code))
        } finally { b.recycle() }
    }

    private fun saveTexts(keep: List<File>) {
        val d = dir ?: return
        val live = keep.mapTo(HashSet()) { it.absolutePath }
        texts = texts.filterKeys { it in live }
        val o = JSONObject()
        texts.forEach { (k, v) -> o.put(k, JSONObject().put("m", v.mtime).put("t", v.text).put("k", v.kinds.joinToString(","))) }
        val text = o.toString()
        io.execute { runCatching { val t = File(d, "shottext.json.tmp"); t.writeText(text); t.renameTo(File(d, "shottext.json")) } }
    }

    fun forgetTexts(ctx: Context) {
        load(ctx)
        texts = emptyMap()
        val d = dir ?: return
        io.execute { File(d, "shottext.json").delete() }
    }

    private const val WORK = "shot-text"

    /** Reads new screenshots while the phone charges (every 12 hours at most). */
    fun schedule(ctx: Context) {
        runCatching {
            val wm = WorkManager.getInstance(ctx)
            if (!Store.prefs.shotRead) { wm.cancelUniqueWork(WORK); return }
            wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ShotTextWorker>(12, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiresCharging(true).build()).build())
        }
    }
}

class ShotTextWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        if (!FileOps.hasAccess()) return Result.success()
        runCatching {
            val l = CatQuery.files(applicationContext, Cat.SCREENSHOTS, limit = 5000)
            ShotIndex.prepare(applicationContext)
            ShotIndex.readTexts(applicationContext, l)
        }
        return Result.success()
    }
}
