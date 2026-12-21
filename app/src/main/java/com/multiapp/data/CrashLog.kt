package com.multiapp.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Offline crash reports (picked 19C). A crash writes files/crash/<time>.txt with the error, the version, the area and
 * the last 20 steps (which area or screen was opened: names only, never content). At the next start Android's own
 * record (Android 11+) adds hangs (ANR) and crashes in native parts (PDF, scanner, archives). Nothing is ever sent:
 * the person can look at, copy or share a report in Einstellungen › Hilfe und Über › Fehlerberichte.
 */
object CrashLog {
    private const val MAX_STEPS = 20
    private const val MAX_FILES = 20
    private val steps = ArrayDeque<String>()
    @Volatile var area: String = "Start"
    private var installed = false
    private val time = SimpleDateFormat("HH:mm:ss", Locale.GERMANY)
    private val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US)
    private val shown = SimpleDateFormat("d. MMM, HH:mm", Locale.GERMANY)

    class Report(val file: File, val title: String, val sub: String, val anr: Boolean)

    fun dir(ctx: Context) = File(ctx.filesDir, "crash").apply { mkdirs() }

    /** One step, e.g. „Dateien“ or „Tresor geöffnet“ (no file names, no text). */
    fun step(s: String) = synchronized(steps) {
        steps.addLast(time.format(Date()) + " " + s)
        while (steps.size > MAX_STEPS) steps.removeFirst()
    }

    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
                write(app, "Absturz", "Thread: ${t.name}\n\n$sw")
            }
            prev?.uncaughtException(t, e)
        }
    }

    private fun header(ctx: Context, kind: String): String {
        val v = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
        val st = synchronized(steps) { steps.toList() }
        return buildString {
            append("Multi-App $v · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}\n")
            append("$kind in: $area\n")
            append("Zeit: ${shown.format(Date())}\n")
            if (st.isNotEmpty()) { append("\nLetzte Schritte:\n"); st.forEach { append("  ").append(it).append('\n') } }
        }
    }

    fun write(ctx: Context, kind: String, body: String, at: Long = System.currentTimeMillis()) {
        val d = dir(ctx)
        File(d, stamp.format(Date(at)) + "_" + kind.lowercase(Locale.ROOT).replace(' ', '-') + ".txt").writeText(header(ctx, kind) + "\n" + body)
        ctx.getSharedPreferences("crash", Context.MODE_PRIVATE).edit().putBoolean("unseen", true).commit()
        d.listFiles()?.sortedByDescending { it.name }?.drop(MAX_FILES)?.forEach { it.delete() }
    }

    /** At start: hangs and native crashes Android recorded since the last look (Android 11+). */
    fun checkExits(ctx: Context) {
        if (Build.VERSION.SDK_INT < 30) return
        runCatching {
            val sp = ctx.getSharedPreferences("crash", Context.MODE_PRIVATE)
            val last = sp.getLong("lastExit", 0L)
            val am = ctx.getSystemService(ActivityManager::class.java) ?: return
            val l = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 10)
            var newest = last
            l.filter { it.timestamp > last }.forEach { x ->
                newest = maxOf(newest, x.timestamp)
                val kind = when (x.reason) {
                    ApplicationExitInfo.REASON_ANR -> "Hänger"
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> "Absturz (nativ)"
                    else -> null
                } ?: return@forEach
                if (last == 0L) return@forEach   // first run with this feature: don't report old history
                val trace = runCatching { x.traceInputStream?.bufferedReader()?.useLines { it.take(200).joinToString("\n") } }.getOrNull()
                write(ctx, kind, (x.description ?: "") + (trace?.let { "\n\n$it" } ?: ""), x.timestamp)
            }
            sp.edit().putLong("lastExit", maxOf(newest, if (last == 0L) System.currentTimeMillis() else newest)).apply()
        }
    }

    /** true once after a new report, then false until the next one. */
    fun takeUnseen(ctx: Context): Boolean {
        val sp = ctx.getSharedPreferences("crash", Context.MODE_PRIVATE)
        val u = sp.getBoolean("unseen", false)
        if (u) sp.edit().putBoolean("unseen", false).apply()
        return u
    }

    fun list(ctx: Context): List<Report> = (dir(ctx).listFiles()?.filter { it.isFile && it.name.endsWith(".txt") } ?: emptyList())
        .sortedByDescending { it.name }.map { f ->
            val lines = runCatching { f.useLines { it.take(3).toList() } }.getOrDefault(emptyList())
            val kindArea = lines.getOrNull(1).orEmpty()                       // „Absturz in: Dateien“
            val whenText = lines.getOrNull(2).orEmpty().removePrefix("Zeit: ")
            Report(f, "$whenText · ${kindArea.substringAfter("in: ")}", lines.firstOrNull().orEmpty().substringBefore(" · Android") + " · " + kindArea.substringBefore(" in:"),
                kindArea.startsWith("Hänger"))
        }
}
