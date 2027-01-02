package com.multiapp.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

/**
 * „Kalender abonnieren (Link)“ (features 14B): read-only calendars from an .ics link (Abfuhrkalender, Spielplan,
 * Stundenplan …). Online, so nothing happens until the user adds one. Each has its own colour and refreshes
 * daily, weekly or only by hand, on request only over Wi-Fi. Occurrences are worked out at each refresh for
 * two years back and three years ahead and kept in cal_subs.json (part of the backup).
 */
object CalSubs {
    const val FILE = "cal_subs.json"
    /** event ids of subscribed calendars lie at or below this (birthdays use small negative ids) */
    const val EV_BASE = -(1L shl 40)

    /** [key]: stable number from the event's UID and start, so links and attachments keep their event after a refresh (re-check 8A) */
    data class Occ(val title: String, val location: String, val description: String, val begin: Long, val end: Long, val allDay: Boolean,
                   val key: Int = CalSubs.keyOf(null, title, begin))

    /** 0 … 9 999 999, from UID (or title) and start */
    fun keyOf(uid: String?, title: String, begin: Long): Int = Math.floorMod(((uid ?: title) + "@" + begin).hashCode(), 10_000_000)

    data class Sub(
        val num: Int, val name: String, val url: String, val color: Int,
        /** 0 = only by hand, 1 = daily, 2 = weekly */
        val every: Int = 1,
        val wifiOnly: Boolean = true,
        val lastRun: Long = 0, val lastOk: Long = 0, val error: String? = null,
        val occ: List<Occ> = emptyList(),
    ) {
        /** the calendar id used for show/hide (Prefs.calHidden) and in Ev.calId */
        val calId: Long get() = -1000L - num
        val label: String get() = name.ifBlank { "Abo" }
    }

    var subs by mutableStateOf<List<Sub>>(emptyList())
        private set
    /** bumps on every change, for screens that cache */
    var version by mutableIntStateOf(0)
        private set
    var refreshing by mutableStateOf<Int?>(null)
        private set

    private var loadedStamp = -1L

    private fun file(ctx: Context) = File(ctx.filesDir, FILE)

    @Synchronized
    fun load(ctx: Context) {
        val f = file(ctx)
        val stamp = if (f.exists()) f.lastModified() else 0L
        if (stamp == loadedStamp) return
        loadedStamp = stamp
        val o = if (f.exists()) SideFiles.readObject(f, "Abonnierte Kalender", ctx) else null
        subs = o?.optJSONArray("subs")?.let { a -> (0 until a.length()).mapNotNull { i -> runCatching { subFrom(a.getJSONObject(i)) }.getOrNull() } }.orEmpty()
        version++
    }

    /**
     * Restore (re-check 8A): the subscriptions of a backup next to the phone's. One with the same link stays the phone's;
     * the others get a free number, so two never share a calendar or event ids. Pure JSON, no network.
     */
    fun mergeText(phone: String?, backup: String): String {
        val mine = phone?.let { runCatching { JSONObject(it).optJSONArray("subs") }.getOrNull() } ?: JSONArray()
        val theirs = runCatching { JSONObject(backup).optJSONArray("subs") }.getOrNull() ?: JSONArray()
        val urls = HashSet<String>(); var max = 0
        for (i in 0 until mine.length()) mine.optJSONObject(i)?.let { urls += it.optString("url"); max = maxOf(max, it.optInt("n")) }
        val out = JSONArray(); for (i in 0 until mine.length()) out.put(mine.get(i))
        for (i in 0 until theirs.length()) {
            val o = theirs.optJSONObject(i) ?: continue
            if (!urls.add(o.optString("url"))) continue
            out.put(JSONObject(o.toString()).put("n", ++max))
        }
        return JSONObject().put("subs", out).toString()
    }

    /** Reads cal_subs.json again and plans the refreshes (after a restore). */
    fun reload(ctx: Context) { synchronized(this) { loadedStamp = -1L }; load(ctx); Store.calVersion++; schedule(ctx) }

    @Synchronized
    private fun save(ctx: Context, list: List<Sub>) {
        subs = list
        val a = JSONArray()
        list.forEach { a.put(subJson(it)) }
        val f = file(ctx)
        SideFiles.write(f, JSONObject().put("subs", a).toString())
        loadedStamp = f.lastModified()
        version++
        Store.calVersion++
    }

    private fun subJson(s: Sub): JSONObject = JSONObject().put("n", s.num).put("name", s.name).put("url", s.url).put("c", s.color)
        .put("every", s.every).put("wifi", s.wifiOnly).put("run", s.lastRun).put("ok", s.lastOk).apply { s.error?.let { put("err", it) } }
        .put("occ", JSONArray().apply {
            s.occ.forEach { o -> put(JSONObject().put("t", o.title).put("l", o.location).put("d", o.description).put("b", o.begin).put("e", o.end).put("a", o.allDay).put("k", o.key)) }
        })

    private fun subFrom(o: JSONObject): Sub = Sub(
        o.getInt("n"), o.optString("name"), o.optString("url"), o.optInt("c", 0xFF8D6E63.toInt()), o.optInt("every", 1), o.optBoolean("wifi", true),
        o.optLong("run"), o.optLong("ok"), if (o.has("err")) o.optString("err") else null,
        o.optJSONArray("occ")?.let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { x ->
            val t = x.optString("t"); val b = x.getLong("b")
            Occ(t, x.optString("l"), x.optString("d"), b, x.getLong("e"), x.optBoolean("a"), if (x.has("k")) x.optInt("k") else keyOf(null, t, b))
        } } }.orEmpty(),
    )

    fun isSub(evId: Long) = evId <= EV_BASE

    private fun evId(s: Sub, o: Occ) = EV_BASE - s.num * 10_000_000L - o.key

    /** The subscribed occurrence behind an [Ev] id, with its calendar. */
    fun find(evId: Long): Pair<Sub, Occ>? {
        if (!isSub(evId)) return null
        val rest = EV_BASE - evId
        val num = (rest / 10_000_000L).toInt(); val k = (rest % 10_000_000L).toInt()
        val s = subs.firstOrNull { it.num == num } ?: return null
        return s.occ.firstOrNull { it.key == k }?.let { s to it }
    }

    /** Occurrences of the shown subscriptions that overlap [from, to) (epoch ms). */
    fun events(ctx: Context, from: Long, to: Long): List<Ev> {
        load(ctx)
        val hidden = Store.prefs.calHidden
        return subs.filter { it.calId !in hidden }.flatMap { s ->
            s.occ.mapNotNull { o -> if (o.begin < to && o.end > from) Ev(evId(s, o), o.title, o.begin, o.end, o.allDay, o.location, s.color, s.calId) else null }
        }
    }

    fun calendars(ctx: Context): List<CalendarRepo.Cal> {
        load(ctx)
        return subs.map { CalendarRepo.Cal(it.calId, it.label, "Abonniert (nur lesen)", "subscription", it.color, false) }
    }

    /** webcal:// and webcals:// are plain https links */
    fun normalize(url: String): String {
        val u = url.trim()
        return when {
            u.startsWith("webcals://", true) -> "https://" + u.substring(10)
            u.startsWith("webcal://", true) -> "https://" + u.substring(9)
            !u.contains("://") -> "https://$u"
            else -> u
        }
    }

    /** Adds a subscription and loads it at once. Returns an error text or null. */
    fun add(ctx: Context, name: String, url: String, color: Int, every: Int, wifiOnly: Boolean): String? {
        load(ctx)
        val num = (subs.maxOfOrNull { it.num } ?: 0) + 1
        val s = Sub(num, name.trim(), normalize(url), color, every, wifiOnly)
        val err = fetchInto(ctx, s, force = true)
        if (err != null) return err
        schedule(ctx)
        return null
    }

    fun update(ctx: Context, s: Sub) {
        load(ctx)
        save(ctx, subs.map { if (it.num == s.num) s else it })
        schedule(ctx)
    }

    fun remove(ctx: Context, num: Int) {
        load(ctx)
        val s = subs.firstOrNull { it.num == num } ?: return
        val p = Store.prefs
        if (s.calId in p.calHidden) { Store.prefs = p.copy(calHidden = p.calHidden - s.calId); Store.save() }
        save(ctx, subs.filter { it.num != num })
        schedule(ctx)
    }

    private fun onWifi(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val c = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(false)

    /** Loads [s] from its link and stores it (new or replacing the one with the same number). Error text or null. */
    fun fetchInto(ctx: Context, s: Sub, force: Boolean): String? {
        if (!force && s.wifiOnly && !onWifi(ctx)) return "Nur über WLAN"
        refreshing = s.num
        try {
            val text = runCatching { download(s.url) }
            val now = System.currentTimeMillis()
            val parsed = text.mapCatching { t ->
                if (!t.contains("BEGIN:VCALENDAR", true)) error("Unter dem Link liegt kein Kalender (.ics)")
                Ics.parse(t)
            }
            load(ctx)
            // only the refresh results go into the subscription as it is NOW: a rename or colour change made during the download stays (re-check 8A)
            val cur = subs.firstOrNull { it.num == s.num } ?: s
            val updated = parsed.fold(
                onSuccess = { evs -> cur.copy(lastRun = now, lastOk = now, error = null, occ = expandAll(evs, now)) },
                onFailure = { e -> cur.copy(lastRun = now, error = ErrorText.of(e)) },
            )
            save(ctx, if (subs.any { it.num == s.num }) subs.map { if (it.num == s.num) updated else it }
                else if (parsed.isSuccess) subs + updated else subs)
            return updated.error
        } finally { refreshing = null }
    }

    private fun download(url: String): String {
        var u = URL(url)
        repeat(5) {
            val c = (u.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000; readTimeout = 30_000; instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Multi-App Kalender-Abo")
                setRequestProperty("Accept", "text/calendar, */*")
            }
            try {
                val code = c.responseCode
                if (code in 300..399) { c.getHeaderField("Location")?.let { u = URL(u, it); return@repeat } }
                if (code !in 200..299) error("Der Server antwortet mit Fehler $code")
                val bytes = c.inputStream.use { it.readBytes() }
                if (bytes.size > 20 * 1024 * 1024) error("Der Kalender ist zu groß")
                return String(bytes, Charsets.UTF_8)
            } finally { c.disconnect() }
        }
        error("Zu viele Weiterleitungen")
    }

    /** Refreshes every subscription that is due (worker) or all ([force], „Jetzt aktualisieren“). */
    fun refreshDue(ctx: Context, force: Boolean = false) {
        load(ctx)
        val now = System.currentTimeMillis()
        subs.forEach { s ->
            val due = force || when (s.every) {
                1 -> now - s.lastRun > 20 * 3_600_000L
                2 -> now - s.lastRun > 6 * 86_400_000L
                else -> false
            }
            if (due) fetchInto(ctx, s, force)
        }
    }

    private const val WORK = "cal-subs"

    fun schedule(ctx: Context) {
        runCatching {
            load(ctx)
            val wm = WorkManager.getInstance(ctx)
            val auto = subs.filter { it.every != 0 }
            if (auto.isEmpty()) { wm.cancelUniqueWork(WORK); return }
            val net = if (auto.all { it.wifiOnly }) NetworkType.UNMETERED else NetworkType.CONNECTED
            wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<CalSubsWorker>(12, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(net).build()).build())
        }
    }

    // ------------------------------------------------------------------------------------------------ repeat rules

    private fun expandAll(evs: List<IcsEvent>, now: Long): List<Occ> {
        val from = now - 2L * 366 * 86_400_000L
        val to = now + 3L * 366 * 86_400_000L
        val out = ArrayList<Occ>()
        val used = HashSet<Int>()
        for (e in evs) {
            val dur = (e.end - e.start).coerceAtLeast(0)
            val starts = if (e.rrule.isNullOrBlank()) listOf(e.start) else expand(e.start, e.allDay, e.tz, e.rrule, from, to)
            val ex = e.exdates.toHashSet()
            for (b in starts) {
                if (b in ex) continue
                if (b + maxOf(dur, 1) <= from || b >= to) continue
                // a clash of two keys (rare) moves the second one on
                var k = keyOf(e.uid, e.title, b)
                while (!used.add(k)) k = (k + 1) % 10_000_000
                out += Occ(e.title, e.location, e.description, b, b + dur, e.allDay, k)
                if (out.size >= 20_000) return out
            }
        }
        out.sortBy { it.begin }
        return out
    }

    private val DAYS = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")

    /**
     * Start times of a repeating event (RFC 5545 RRULE: FREQ, INTERVAL, COUNT, UNTIL, BYDAY with or without a number,
     * BYMONTHDAY, BYMONTH, BYSETPOS, WKST) up to [to]. Pure JVM.
     */
    fun expand(start: Long, allDay: Boolean, tz: String?, rrule: String, from: Long, to: Long): List<Long> {
        val zone: ZoneId = if (allDay) ZoneOffset.UTC else tz?.takeIf { it.isNotBlank() }?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
        val p = rrule.trim().removePrefix("RRULE:").split(';').filter { it.contains('=') }
            .associate { it.substringBefore('=').trim().uppercase() to it.substringAfter('=').trim().uppercase() }
        val freq = p["FREQ"] ?: return listOf(start)
        val interval = p["INTERVAL"]?.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val count = p["COUNT"]?.toIntOrNull()
        val until = p["UNTIL"]?.let { untilMs(it, zone) }
        val byDay = p["BYDAY"]?.split(',')?.mapNotNull { d ->
            val code = d.takeLast(2); val n = d.dropLast(2).toIntOrNull()
            val idx = DAYS.indexOf(code); if (idx < 0) null else (n to DayOfWeek.of(idx + 1))
        }
        val byMonthDay = p["BYMONTHDAY"]?.split(',')?.mapNotNull { it.toIntOrNull() }
        val byMonth = p["BYMONTH"]?.split(',')?.mapNotNull { it.toIntOrNull() }
        val setPos = p["BYSETPOS"]?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.isNotEmpty() }
        val weekStart = DayOfWeek.of((DAYS.indexOf(p["WKST"]).takeIf { it >= 0 } ?: 0) + 1)
        val base = LocalDateTime.ofInstant(Instant.ofEpochMilli(start), zone)
        val time = base.toLocalTime()
        val d0 = base.toLocalDate()

        fun monthDays(y: Int, m: Int): List<LocalDate> {
            val first = LocalDate.of(y, m, 1)
            val len = first.lengthOfMonth()
            val out = mutableListOf<LocalDate>()
            if (byMonthDay != null) byMonthDay.forEach { md ->
                val day = if (md > 0) md else len + md + 1
                if (day in 1..len) out += first.withDayOfMonth(day)
            }
            if (byDay != null) byDay.forEach { (n, dow) ->
                if (n == null) {
                    var d = first.with(TemporalAdjusters.nextOrSame(dow))
                    while (d.monthValue == m) { out += d; d = d.plusWeeks(1) }
                } else if (n > 0) first.with(TemporalAdjusters.dayOfWeekInMonth(n, dow)).takeIf { it.monthValue == m }?.let { out += it }
                else first.with(TemporalAdjusters.lastInMonth(dow)).minusWeeks((-n - 1).toLong()).takeIf { it.monthValue == m }?.let { out += it }
            }
            if (byMonthDay != null && byDay != null) {
                // both given: a day must match both
                return out.groupBy { it }.filter { it.value.size > 1 }.keys.sorted()
            }
            if (byMonthDay == null && byDay == null) d0.dayOfMonth.let { if (it <= len) out += first.withDayOfMonth(it) }
            return out.distinct().sorted()
        }

        val result = ArrayList<Long>()
        var n = 0
        var period = 0L
        val maxPeriods = 40_000
        while (period < maxPeriods) {
            val all: List<LocalDate> = when (freq) {
                "DAILY" -> listOf(d0.plusDays(period * interval)).filter { d ->
                    (byMonth == null || d.monthValue in byMonth) && (byDay == null || byDay.any { it.second == d.dayOfWeek }) &&
                        (byMonthDay == null || byMonthDay.any { md -> md == d.dayOfMonth || md == d.dayOfMonth - d.lengthOfMonth() - 1 })
                }
                "WEEKLY" -> {
                    val wk = d0.with(TemporalAdjusters.previousOrSame(weekStart)).plusWeeks(period * interval)
                    val days = byDay?.map { it.second } ?: listOf(d0.dayOfWeek)
                    days.map { wk.plusDays(((it.value - weekStart.value + 7) % 7).toLong()) }.filter { byMonth == null || it.monthValue in byMonth }.sorted()
                }
                "MONTHLY" -> {
                    val ym = d0.withDayOfMonth(1).plusMonths(period * interval)
                    if (byMonth != null && ym.monthValue !in byMonth) emptyList() else monthDays(ym.year, ym.monthValue)
                }
                "YEARLY" -> {
                    val y = d0.year + (period * interval).toInt()
                    val months = byMonth ?: listOf(d0.monthValue)
                    if (byMonth == null && byDay == null && byMonthDay == null) {
                        listOfNotNull(runCatching { d0.withYear(y) }.getOrNull()?.takeIf { it.dayOfMonth == d0.dayOfMonth })
                    } else months.flatMap { m -> monthDays(y, m) }
                }
                else -> return listOf(start)
            }
            val candidates = if (setPos == null) all
                else setPos.mapNotNull { n -> all.getOrNull(if (n > 0) n - 1 else all.size + n) }.distinct().sorted()
            var stop = false
            for (d in candidates) {
                val ms = d.atTime(time).atZone(zone).toInstant().toEpochMilli()
                if (ms < start) continue
                if (until != null && ms > until) { stop = true; break }
                if (count != null && n >= count) { stop = true; break }
                n++
                if (ms >= to) { stop = true; break }
                result += ms
            }
            if (stop) break
            period++
            if (result.size > 10_000) break
        }
        return result.filter { it < to }
    }

    internal fun untilMs(v: String, zone: ZoneId): Long? = runCatching {
        if (v.length == 8) LocalDate.of(v.substring(0, 4).toInt(), v.substring(4, 6).toInt(), v.substring(6, 8).toInt())
            .plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        else {
            val t = LocalDateTime.of(v.substring(0, 4).toInt(), v.substring(4, 6).toInt(), v.substring(6, 8).toInt(),
                v.substring(9, 11).toInt(), v.substring(11, 13).toInt(), v.substring(13, 15).toInt())
            (if (v.endsWith("Z")) t.atZone(ZoneOffset.UTC) else t.atZone(zone)).toInstant().toEpochMilli()
        }
    }.getOrNull()
}

class CalSubsWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        runCatching { CalSubs.refreshDue(applicationContext) }
        return Result.success()
    }
}
