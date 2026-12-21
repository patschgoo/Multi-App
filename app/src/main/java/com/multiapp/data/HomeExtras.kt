package com.multiapp.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.multiapp.MainActivity
import com.multiapp.data.NotifLook.look
import java.time.LocalDate

/**
 * „Bereiche arbeiten zusammen“ (picks 4A, 6A, 18A, 19A): the extra parts of the Heute card, the reminder
 * when the last backup is old, the tips on the start page and the year in review. Kept in their own small
 * preferences file, so nothing else has to change its format. Everything here works offline.
 */
object HomeExtras {
    private const val PREFS = "home_extras"
    private var loaded = false

    // ---- Heute card parts (6A): habits, next alarm, birthdays ----
    var cardHabits by mutableStateOf(true)
        private set
    var cardAlarm by mutableStateOf(true)
        private set
    var cardBirthdays by mutableStateOf(true)
        private set

    // ---- backups (4A) ----
    /** remind on the Heute card when the last backup is older than this many days (0 = never); default 14 */
    var nudgeDays by mutableStateOf(14)
        private set
    /** last backup that worked, by hand or automatic (ms) */
    var lastBackup by mutableStateOf(0L)
        private set
    /** the reminder was put away until this day (epochDay) */
    var nudgeHidden by mutableStateOf(0L)
        private set
    /** notify when an automatic backup fails (on by default) */
    var failNotify by mutableStateOf(true)
        private set

    // ---- tips (19A) ----
    var tipsOn by mutableStateOf(true)
        private set
    /** tips already shown (never shown again) */
    var tipsSeen by mutableStateOf<Set<String>>(emptySet())
        private set
    /** epochDay the last tip was first shown, and that tip (plain values: only [tipsSeen] and [tipsOn] redraw the banner) */
    private var tipDay = 0L
    private var tipNow = ""

    // ---- year in review (18A) ----
    /** year whose review card was put away */
    var reviewHidden by mutableStateOf(0)
        private set

    fun init(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        cardHabits = p.getBoolean("cardHabits", true)
        cardAlarm = p.getBoolean("cardAlarm", true)
        cardBirthdays = p.getBoolean("cardBirthdays", true)
        nudgeDays = p.getInt("nudgeDays", 14)
        lastBackup = p.getLong("lastBackup", 0L)
        nudgeHidden = p.getLong("nudgeHidden", 0L)
        failNotify = p.getBoolean("failNotify", true)
        tipsOn = p.getBoolean("tipsOn", true)
        tipsSeen = p.getStringSet("tipsSeen", emptySet()).orEmpty().toSet()
        tipDay = p.getLong("tipDay", 0L)
        tipNow = p.getString("tipNow", "").orEmpty()
        reviewHidden = p.getInt("reviewHidden", 0)
        // first start: count today as the first day, so a new phone is not reminded at once
        if (!p.contains("since")) p.edit().putLong("since", System.currentTimeMillis()).apply()
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun since(ctx: Context) = prefs(ctx).getLong("since", System.currentTimeMillis())

    fun setCardPart(ctx: Context, key: String, on: Boolean) {
        init(ctx)
        when (key) { "hb" -> cardHabits = on; "al" -> cardAlarm = on; "bd" -> cardBirthdays = on }
        prefs(ctx).edit().putBoolean(when (key) { "hb" -> "cardHabits"; "al" -> "cardAlarm"; else -> "cardBirthdays" }, on).apply()
    }

    fun partOn(key: String) = when (key) { "hb" -> cardHabits; "al" -> cardAlarm; "bd" -> cardBirthdays; else -> true }

    fun setNudgeDays(ctx: Context, d: Int) { init(ctx); nudgeDays = d; prefs(ctx).edit().putInt("nudgeDays", d).apply() }
    fun setFailNotify(ctx: Context, on: Boolean) { init(ctx); failNotify = on; prefs(ctx).edit().putBoolean("failNotify", on).apply() }

    /** Called after every backup that worked (file, automatic job, new phone). */
    fun backedUp(ctx: Context) {
        init(ctx)
        lastBackup = System.currentTimeMillis()
        prefs(ctx).edit().putLong("lastBackup", lastBackup).apply()
    }

    /** Days since the last backup that worked, when the Heute card should remind; else null. */
    fun nudge(ctx: Context, now: Long = System.currentTimeMillis()): Int? {
        init(ctx)
        if (nudgeDays <= 0) return null
        if (LocalDate.now().toEpochDay() < nudgeHidden) return null
        val jobs = Store.backupJobs.filter { it.lastOk && it.lastRun > 0 }.maxOfOrNull { it.lastRun } ?: 0L
        val last = maxOf(lastBackup, jobs)
        val from = if (last > 0) last else since(ctx)
        val days = ((now - from) / 86_400_000L).toInt()
        return days.takeIf { it >= nudgeDays }
    }

    /** „Später“: no reminder for 3 days. */
    fun hideNudge(ctx: Context) {
        nudgeHidden = LocalDate.now().toEpochDay() + 3
        prefs(ctx).edit().putLong("nudgeHidden", nudgeHidden).apply()
    }

    // ---- Sicherung (picked 9A, 2026-12-21) ----

    /** The settings of the Heute card, backup reminder and tips for the Sicherung (not when the last backup ran). */
    fun toJson(ctx: Context): org.json.JSONObject {
        init(ctx)
        return org.json.JSONObject()
            .put("cardHabits", cardHabits).put("cardAlarm", cardAlarm).put("cardBirthdays", cardBirthdays)
            .put("nudgeDays", nudgeDays).put("failNotify", failNotify)
            .put("tipsOn", tipsOn).put("tipsSeen", org.json.JSONArray(tipsSeen.toList()))
    }

    /** Takes back what [toJson] wrote; missing values stay as they are. */
    fun restore(ctx: Context, o: org.json.JSONObject) {
        init(ctx)
        val e = prefs(ctx).edit()
        if (o.has("cardHabits")) { cardHabits = o.optBoolean("cardHabits", true); e.putBoolean("cardHabits", cardHabits) }
        if (o.has("cardAlarm")) { cardAlarm = o.optBoolean("cardAlarm", true); e.putBoolean("cardAlarm", cardAlarm) }
        if (o.has("cardBirthdays")) { cardBirthdays = o.optBoolean("cardBirthdays", true); e.putBoolean("cardBirthdays", cardBirthdays) }
        if (o.has("nudgeDays")) { nudgeDays = o.optInt("nudgeDays", 14).coerceAtLeast(0); e.putInt("nudgeDays", nudgeDays) }
        if (o.has("failNotify")) { failNotify = o.optBoolean("failNotify", true); e.putBoolean("failNotify", failNotify) }
        if (o.has("tipsOn")) { tipsOn = o.optBoolean("tipsOn", true); e.putBoolean("tipsOn", tipsOn) }
        o.optJSONArray("tipsSeen")?.let { a ->
            tipsSeen = tipsSeen + (0 until a.length()).mapNotNull { a.optString(it).takeIf { k -> k.isNotEmpty() } }
            e.putStringSet("tipsSeen", tipsSeen)
        }
        e.apply()
    }

    // ---- tips ----

    fun setTips(ctx: Context, on: Boolean) { init(ctx); tipsOn = on; prefs(ctx).edit().putBoolean("tipsOn", on).apply() }

    /**
     * The tip for today: a new one every [EVERY] days, each only once. Null when tips are off,
     * when all were shown or when today's tip was closed.
     */
    fun tip(ctx: Context, today: Long = LocalDate.now().toEpochDay()): Tips.Tip? {
        init(ctx)
        if (!tipsOn) return null
        // not on the first days after setting up: the start page is new enough then
        if (System.currentTimeMillis() - since(ctx) < 2 * 86_400_000L) return null
        Tips.all.firstOrNull { it.key == tipNow }?.let { cur -> if (cur.key !in tipsSeen) return cur }
        if (tipDay != 0L && today - tipDay < EVERY) return null
        val next = Tips.all.firstOrNull { it.key !in tipsSeen } ?: return null
        tipNow = next.key; tipDay = today
        prefs(ctx).edit().putString("tipNow", tipNow).putLong("tipDay", tipDay).apply()
        return next
    }

    /** The tip was closed or followed: it never comes again. */
    fun tipDone(ctx: Context, key: String) {
        tipsSeen = tipsSeen + key
        prefs(ctx).edit().putStringSet("tipsSeen", tipsSeen).apply()
    }

    const val EVERY = 3

    // ---- year in review ----

    /** The year the review card is for: in December the running year (from the 15th), in January the last one. */
    fun reviewYear(d: LocalDate = LocalDate.now()): Int? = when {
        d.monthValue == 12 && d.dayOfMonth >= 15 -> d.year
        d.monthValue == 1 -> d.year - 1
        else -> null
    }

    fun hideReview(ctx: Context, year: Int) { reviewHidden = year; prefs(ctx).edit().putInt("reviewHidden", year).apply() }

    // ---- backup notifications (4A) ----

    private const val CH_FAIL = "backup-fail"

    /** An automatic backup did not work: say so, with the reason; a tap opens Einstellungen › Sicherung. */
    fun notifyFailed(ctx: Context, job: BackupJob, why: String) {
        init(ctx)
        if (!failNotify) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH_FAIL, "Sicherung fehlgeschlagen", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, 0x5AF0,
            OwnIntents.sign(ctx, Intent(ctx, MainActivity::class.java).putExtra("open", "EINSTELLUNGEN").putExtra("action", "set:backup")
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CH_FAIL)
            .look(NotifLook.Kind.BACKUP)
            .setContentTitle("Sicherung „${job.name}“ hat nicht geklappt")
            .setContentText(why)
            .setStyle(NotificationCompat.BigTextStyle().bigText(why + "\nAntippen: Einstellungen › Sicherung"))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify("backup-fail", (job.id % 100_000).toInt(), n) }
    }

    /** A USB stick or SD card was put in: run the jobs that wait for it (at most once an hour each). */
    fun onMounted(ctx: Context) {
        Store.load(ctx)
        if (Store.backupJobs.none { it.onUsb }) return
        WorkManager.getInstance(ctx).enqueueUniqueWork("cloud-backup-usb", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<BackupWorker>()
                .setInputData(workDataOf(BackupWorker.USB to true))
                // give the stick a moment to be ready
                .setInitialDelay(20, java.util.concurrent.TimeUnit.SECONDS)
                .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).build())
                .build())
    }
}

/** ACTION_MEDIA_MOUNTED (a USB stick or SD card was put in); allowed in the manifest on every Android version. */
class MountReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MEDIA_MOUNTED) return
        runCatching { HomeExtras.onMounted(ctx.applicationContext) }
    }
}

/** Short tips on the start page (19A): each shows once, every few days, with „Zeigen“ and ✕. */
object Tips {
    /** [go] is where „Zeigen“ leads: "mod:NAME[:action]", "set:<group>" or "help:<chapter>" */
    data class Tip(val key: String, val text: String, val go: String)

    val all = listOf(
        Tip("swipe", "Eine Aufgabe nach rechts wischen hakt sie ab, nach links macht sie wichtig. Die Richtungen lassen sich ändern.", "set:tasks"),
        Tip("search", "Die Lupe oben sucht überall gleichzeitig: Notizen, Termine, Dateien, Musik und sogar Text in Screenshots.", "help:start"),
        Tip("tilehold", "Halte eine Kachel gedrückt, bis der Ring voll ist: eigene Farbe und eigenes Symbol.", "help:start"),
        Tip("plus", "Das + lange drücken passt das Plus-Menü an.", "set:start"),
        Tip("cardparts", "Die Heute-Karte kann auch Gewohnheiten, den nächsten Wecker und Geburtstage zeigen.", "set:start"),
        Tip("habits", "Gewohnheiten findest du in Aufgaben. Abhaken geht auch direkt auf der Heute-Karte.", "mod:AUFGABEN:habits"),
        Tip("backup", "Eine automatische Sicherung kann jeden Tag laufen, auch auf einen USB-Stick, sobald er steckt.", "set:backup"),
        Tip("newphone", "Neues Handy? „Neues Handy“ packt App und Daten in eine Datei, ganz ohne Internet.", "set:backup"),
        Tip("scan", "Dokumente scannen: + › Dokument scannen. Der Text wird auf dem Handy erkannt.", "help:dateien"),
        Tip("qr", "Das QR-Symbol oben liest QR- und Barcodes, auch aus einem Bild.", "help:start"),
        Tip("speak", "Mit dem Mikrofon in den Textfeldern diktierst du statt zu tippen. Einschalten unter Sprache und Vorlesen.", "set:voice"),
        Tip("readday", "Der Lautsprecher auf der Heute-Karte liest dir deinen Tag vor.", "help:start"),
        Tip("trash", "Gelöschtes liegt 30 Tage im Papierkorb, auch Notizen und Aufgaben.", "help:dateien"),
        Tip("lock", "Die Sperre kann nur Notizen oder die ganze App schützen, mit Fingerabdruck.", "set:lock"),
        Tip("tresor", "Im Tresor liegen Fotos und Dateien verschlüsselt, nur mit deinem Passwort lesbar.", "mod:TRESOR"),
        Tip("widgets", "Heute, Aufgaben, Uhr und Schnelle Notiz gibt es auch als Widget auf dem Startbildschirm.", "set:widgets"),
        Tip("quicktiles", "Schnell-Kacheln im Android-Schnellmenü: neue Notiz, QR-Code und mehr.", "set:widgets"),
        Tip("design", "Farben, Ecken und Schrift stellst du unter Aussehen und Designs ein. Designs lassen sich als Code teilen.", "set:look"),
        Tip("skipalarm", "Ein Wecker lässt sich einmal überspringen, ohne ihn auszuschalten, auch auf der Heute-Karte.", "mod:UHR"),
        Tip("stats", "Aufgaben › ⋮ › Statistik zeigt, wie viel du pro Woche, Monat und Jahr geschafft hast.", "mod:AUFGABEN"),
        Tip("countdown", "Markiere einen Termin mit „Countdown“: er zählt dann auf der Heute-Karte herunter.", "mod:KALENDER"),
        Tip("library", "Bibliothek merkt sich, wo du in Büchern, Comics und PDFs warst. „Weiterlesen“ steht auf der Heute-Karte.", "mod:BIBLIOTHEK"),
    )
}
