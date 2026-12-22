package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** One alarm (Wecker). */
data class Alarm(
    val id: Long,
    val hour: Int,
    val minute: Int,
    /** 1 = Monday … 7 = Sunday; empty = rings once */
    val days: Set<Int> = emptySet(),
    /** a one-time alarm on this date (epochDay) instead of the next possible day */
    val date: Long? = null,
    val label: String = "",
    val on: Boolean = true,
    /** ringtone uri; null = the phone's alarm sound, "" = silent */
    val sound: String? = null,
    val vibrate: Boolean = true,
    /** gets louder over the first minute */
    val rise: Boolean = true,
    /** not on public holidays (country and region from Einstellungen › Kalender und Feiertage) */
    val noHolidays: Boolean = false,
    /** this one day (epochDay) is skipped once */
    val skip: Long? = null,
    /** snoozed: rings again at this moment (ms) */
    val snoozeUntil: Long? = null,
    /** not on own Urlaub days (own periods and events called „Urlaub“, see [Away]) */
    val noVacation: Boolean = false,
    /** after „Aus“: 0 nothing, 1 show my day („Guten Morgen“), 2 read my day aloud */
    val after: Int = 0,
    /** features 15A, task before „Aus“ works: 0 none (as before), 1 maths problem, 2 scan [wakeCode], 3 shake the phone */
    val wake: Int = 0,
    /** the QR or barcode to scan for [wake] = 2 */
    val wakeCode: String = "",
    /** „Bist du wach?“ 3 minutes after „Aus“; rings again when not answered */
    val awake: Boolean = false,
    /** features 12: [AlarmRepeat.WEEKDAYS] (as before), [AlarmRepeat.WEEKS], [AlarmRepeat.SHIFTS] or [AlarmRepeat.DAYS] */
    val repeat: Int = AlarmRepeat.WEEKDAYS,
    /** every N weeks / days (for [AlarmRepeat.WEEKS] and [AlarmRepeat.DAYS]) */
    val every: Int = 2,
    /** start day (epochDay) of „Alle N Wochen“, „Alle N Tage“ and the shift pattern */
    val from: Long? = null,
    /** the shift pattern for [AlarmRepeat.SHIFTS] */
    val shifts: List<AlarmRepeat.Shift> = emptyList(),
) {
    val time: String get() = "%02d:%02d".format(hour, minute)

    /** Rings only once and then switches off (no days and no other repeat, or on one date). */
    val once: Boolean get() = repeat == AlarmRepeat.WEEKDAYS && (days.isEmpty() || date != null)

    /** The time it rings on day [d] by its repeat rule (shift blocks can have their own time), or null. */
    fun ringTime(d: LocalDate): java.time.LocalTime? =
        AlarmRepeat.ringTime(repeat, days, every, from?.let { LocalDate.ofEpochDay(it) }, shifts, hour, minute, d)

    fun toJson(withState: Boolean = true): JSONObject = JSONObject()
        .put("id", id).put("hour", hour).put("minute", minute)
        .put("days", JSONArray(days.sorted()))
        .put("label", label).put("on", on).put("vibrate", vibrate).put("rise", rise).put("noHolidays", noHolidays)
        .put("noVacation", noVacation).put("after", after)
        .apply {
            if (wake != 0) put("wake", wake).put("wakeCode", wakeCode)
            if (awake) put("awake", true)
            if (repeat != AlarmRepeat.WEEKDAYS) {
                put("repeat", repeat).put("every", every)
                from?.let { put("from", LocalDate.ofEpochDay(it).toString()) }
                if (shifts.isNotEmpty()) put("shifts", JSONArray().apply {
                    shifts.forEach { s -> put(JSONObject().put("l", Tr.store(s.label)).put("n", s.days).put("off", s.off).apply { s.time?.let { put("t", it) } }) }
                })
            }
            date?.let { put("date", LocalDate.ofEpochDay(it).toString()) }
            sound?.let { put("sound", it) }
            if (withState) { skip?.let { put("skip", it) }; snoozeUntil?.let { put("snoozeUntil", it) } }
        }

    companion object {
        fun fromJson(o: JSONObject): Alarm? {
            val h = o.optInt("hour", -1); val m = o.optInt("minute", -1)
            if (h !in 0..23 || m !in 0..59) return null
            val days = o.optJSONArray("days")?.let { a -> (0 until a.length()).map { a.optInt(it) }.filter { it in 1..7 }.toSet() } ?: emptySet()
            return Alarm(
                id = o.optLong("id", 0L).takeIf { it != 0L } ?: Clock.newId(),
                hour = h, minute = m, days = days,
                date = o.optString("date", "").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it).toEpochDay() }.getOrNull() },
                label = o.optString("label", "").take(80),
                on = o.optBoolean("on", true),
                sound = if (o.has("sound") && !o.isNull("sound")) o.optString("sound") else null,
                vibrate = o.optBoolean("vibrate", true), rise = o.optBoolean("rise", true),
                noHolidays = o.optBoolean("noHolidays", false),
                noVacation = o.optBoolean("noVacation", false),
                after = o.optInt("after", 0).coerceIn(0, 2),
                wake = o.optInt("wake", 0).coerceIn(0, 3), wakeCode = o.optString("wakeCode", "").take(500),
                awake = o.optBoolean("awake", false),
                repeat = o.optInt("repeat", 0).takeIf { it in 0..3 } ?: 0,
                every = o.optInt("every", 2).coerceIn(1, 52),
                from = o.optString("from", "").takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it).toEpochDay() }.getOrNull() },
                shifts = o.optJSONArray("shifts")?.let { a ->
                    (0 until a.length()).mapNotNull { i -> a.optJSONObject(i) }.map { s ->
                        AlarmRepeat.Shift(Tr.load(s.optString("l", "")).take(30), s.optInt("n", 1).coerceIn(0, 60),
                            if (s.has("t")) s.optInt("t").coerceIn(0, 24 * 60 - 1) else null, s.optBoolean("off", false))
                    }.take(20)
                } ?: emptyList(),
                skip = if (o.has("skip")) o.optLong("skip") else null,
                snoozeUntil = if (o.has("snoozeUntil")) o.optLong("snoozeUntil") else null,
            )
        }
    }
}

/** A countdown timer. Running while [endAt] is set; paused or not started otherwise ([left] ms remain). */
data class ClockTimer(
    val id: Long,
    val label: String = "",
    val total: Long,
    val left: Long = total,
    val endAt: Long? = null,
    /** time is up and it rings (or rang) */
    val done: Boolean = false,
) {
    val running get() = endAt != null
    /** [endAt] is in [Clock.mono] time, so a changed phone clock doesn't make the timer jump. */
    fun remaining(now: Long = Clock.mono()): Long = endAt?.let { it - now } ?: left

    fun toJson(): JSONObject = JSONObject().put("id", id).put("label", label).put("total", total).put("left", left).put("done", done)
        .apply { endAt?.let { put("endAt", it) } }

    companion object {
        fun fromJson(o: JSONObject): ClockTimer? {
            val total = o.optLong("total", 0L); if (total <= 0) return null
            return ClockTimer(o.optLong("id", Clock.newId()), o.optString("label", ""), total, o.optLong("left", total),
                if (o.has("endAt")) o.optLong("endAt") else null, o.optBoolean("done", false))
        }
    }
}

/** A place on the world clock. */
data class Place(val name: String, val zone: String)

/** Alarms, timers, stopwatch, world clock and Schlafenszeit. Kept in its own small file, saved at once. */
object Clock {
    private const val PREFS = "clock"
    private var loaded = false

    val alarms = mutableStateListOf<Alarm>()
    val timers = mutableStateListOf<ClockTimer>()
    val places = mutableStateListOf<Place>()

    // ---- stopwatch ----
    /** start of the running part ([mono] ms), null = stopped */
    var swStart by mutableStateOf<Long?>(null)
    /** time collected before the running part */
    var swAcc by mutableStateOf(0L)
    /** total time at each lap press */
    val laps = mutableStateListOf<Long>()

    // ---- settings ----
    var snoozeMin by mutableStateOf(10)
    /** the alarm stops by itself after this many minutes (0 = never) */
    var silenceMin by mutableStateOf(10)
    /** volume buttons while it rings: 0 nothing, 1 snooze, 2 off */
    var volumeKeys by mutableStateOf(1)
    /** re-check 1B: before the first unlock after a restart show a reduced „Mein Tag“ (no names) instead of waiting for the unlock */
    var morningLocked by mutableStateOf(false)
    /** notification some hours before an alarm, with „Überspringen“ */
    var preNotify by mutableStateOf(true)
    var timerSound by mutableStateOf<String?>(null)
    var timerVibrate by mutableStateOf(true)
    /** world clock: analog instead of digital */
    var analog by mutableStateOf(false)
    var seconds by mutableStateOf(false)
    /** shows the home clock while travelling in another time zone */
    var homeAuto by mutableStateOf(true)
    var homeZone by mutableStateOf("")

    // ---- Schlafenszeit ----
    var bedOn by mutableStateOf(false)
    /** minutes after midnight */
    var bedTime by mutableStateOf(22 * 60 + 30)
    var bedDays by mutableStateOf(setOf(1, 2, 3, 4, 5, 6, 7))
    /** reminder this many minutes before (0 = at the time) */
    var bedRemind by mutableStateOf(15)
    /** Nicht stören from bedtime until the wake-up alarm (needs the phone's permission) */
    var bedDnd by mutableStateOf(false)
    /** id of the wake-up alarm, 0 = none */
    var wakeAlarm by mutableStateOf(0L)

    // ---- timer presets (features 15B): chips above the keypad; off until switched on in Uhr-Einstellungen ----
    data class Preset(val name: String, val ms: Long)
    var presetsOn by mutableStateOf(false)
    val presets = mutableStateListOf<Preset>()
    val DEFAULT_PRESETS = listOf(Preset("🥚 Eier", 7 * 60_000L), Preset("🍝 Nudeln", 10 * 60_000L), Preset("🫖 Tee", 4 * 60_000L), Preset("🧺 Wäsche", 90 * 60_000L))

    // ---- Fokus (features 12B): rounds of work and break, not tied to tasks ----
    var focusWork by mutableStateOf(25)
    var focusBreak by mutableStateOf(5)
    var focusRounds by mutableStateOf(4)
    /** Nicht stören while a work round runs (needs the phone's permission) */
    var focusDnd by mutableStateOf(false)
    /** 0 idle, 1 work, 2 break */
    var focusPhase by mutableStateOf(0)
    var focusRound by mutableStateOf(1)
    /** end of the running phase ([mono] ms), null = paused or idle */
    var focusEnd by mutableStateOf<Long?>(null)
    /** ms left while paused */
    var focusLeft by mutableStateOf(0L)
    /** minutes of finished work rounds today, and which day ([focusDay] epochDay) */
    var focusToday by mutableStateOf(0)
    var focusDay by mutableStateOf(0L)

    private var lastId = 0L
    @Synchronized fun newId(): Long { val t = System.currentTimeMillis(); lastId = if (t > lastId) t else lastId + 1; return lastId }

    @Synchronized fun load(ctx: Context, force: Boolean = false) {
        if (loaded && !force) return
        if (bootWall == null) initBoot(ctx)
        // device-protected storage, so alarms can ring before the first unlock after a restart
        val sp = DirectBoot.clockPrefs(ctx, PREFS) ?: return
        loaded = true
        val text = sp.getString("json", null)
        val o = text?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
        fromJson(o)
        if (homeZone.isBlank()) { homeZone = ZoneId.systemDefault().id; save(ctx) }
    }

    fun save(ctx: Context) {
        if (!loaded) return
        val sp = DirectBoot.clockPrefs(ctx, PREFS) ?: return
        sp.edit().putString("json", toJson().toString()).apply()
        if (!DirectBoot.locked(ctx)) Widgets.requestUpdate(ctx, setOf(Widgets.Kind.CLOCK))
    }

    /** Small extra flags of the Uhr (e.g. "dndByUs", "relAsked"), in the same storage as the alarms. */
    fun flags(ctx: Context): android.content.SharedPreferences? = DirectBoot.clockPrefs(ctx, PREFS)

    fun toJson(): JSONObject = JSONObject()
        .put("alarms", JSONArray().apply { alarms.forEach { put(it.toJson()) } })
        .put("timers", JSONArray().apply { timers.forEach { put(it.toJson()) } })
        .put("places", JSONArray().apply { places.forEach { put(JSONObject().put("name", it.name).put("zone", it.zone)) } })
        .put("sw", JSONObject().put("acc", swAcc).put("laps", JSONArray(laps.toList())).apply { swStart?.let { put("start", it) } })
        .put("set", JSONObject().put("snooze", snoozeMin).put("silence", silenceMin).put("keys", volumeKeys).put("mlk", morningLocked).put("pre", preNotify)
            .put("tVib", timerVibrate).put("analog", analog).put("seconds", seconds).put("homeAuto", homeAuto).put("home", homeZone)
            .apply { timerSound?.let { put("tSound", it) } })
        .put("bed", JSONObject().put("on", bedOn).put("time", bedTime).put("days", JSONArray(bedDays.sorted()))
            .put("remind", bedRemind).put("dnd", bedDnd).put("wake", wakeAlarm))
        .put("presetsOn", presetsOn)
        .put("presets", JSONArray().apply { presets.forEach { put(JSONObject().put("n", it.name).put("ms", it.ms)) } })
        .put("focus", JSONObject().put("work", focusWork).put("brk", focusBreak).put("rounds", focusRounds).put("dnd", focusDnd)
            .put("phase", focusPhase).put("round", focusRound).put("left", focusLeft).put("today", focusToday).put("day", focusDay)
            .apply { focusEnd?.let { put("end", it) } })

    fun fromJson(o: JSONObject) {
        alarms.clear(); timers.clear(); places.clear(); laps.clear()
        o.optJSONArray("alarms")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let(Alarm::fromJson)?.let { alarms += it } }
        o.optJSONArray("timers")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let(ClockTimer::fromJson)?.let { timers += it } }
        val pl = o.optJSONArray("places")
        if (pl == null) places += defaultPlaces()
        else for (i in 0 until pl.length()) pl.optJSONObject(i)?.let { p ->
            val z = p.optString("zone"); if (runCatching { ZoneId.of(z) }.isSuccess) places += Place(p.optString("name", z), z)
        }
        o.optJSONObject("sw").let { s ->
            swAcc = s?.optLong("acc", 0L) ?: 0L
            swStart = if (s?.has("start") == true) s.optLong("start") else null
            s?.optJSONArray("laps")?.let { a -> for (i in 0 until a.length()) laps += a.optLong(i) }
        }
        o.optJSONObject("set").let { s ->
            snoozeMin = s?.optInt("snooze", 10)?.coerceIn(1, 60) ?: 10
            silenceMin = s?.optInt("silence", 10)?.coerceIn(0, 60) ?: 10
            volumeKeys = s?.optInt("keys", 1)?.coerceIn(0, 2) ?: 1
            morningLocked = s?.optBoolean("mlk", false) ?: false
            preNotify = s?.optBoolean("pre", true) ?: true
            timerSound = if (s?.has("tSound") == true) s.optString("tSound") else null
            timerVibrate = s?.optBoolean("tVib", true) ?: true
            analog = s?.optBoolean("analog", false) ?: false
            seconds = s?.optBoolean("seconds", false) ?: false
            homeAuto = s?.optBoolean("homeAuto", true) ?: true
            homeZone = s?.optString("home", "")?.takeIf { z -> z.isNotBlank() && runCatching { ZoneId.of(z) }.isSuccess } ?: ""
        }
        o.optJSONObject("bed").let { b ->
            bedOn = b?.optBoolean("on", false) ?: false
            bedTime = b?.optInt("time", 22 * 60 + 30)?.coerceIn(0, 24 * 60 - 1) ?: (22 * 60 + 30)
            bedDays = b?.optJSONArray("days")?.let { a -> (0 until a.length()).map { a.optInt(it) }.filter { it in 1..7 }.toSet() } ?: setOf(1, 2, 3, 4, 5, 6, 7)
            bedRemind = b?.optInt("remind", 15)?.coerceIn(0, 120) ?: 15
            bedDnd = b?.optBoolean("dnd", false) ?: false
            wakeAlarm = b?.optLong("wake", 0L) ?: 0L
        }
        presetsOn = o.optBoolean("presetsOn", false)
        presets.clear()
        val pr = o.optJSONArray("presets")
        if (pr == null) presets += DEFAULT_PRESETS
        else for (i in 0 until pr.length()) pr.optJSONObject(i)?.let { p ->
            val ms = p.optLong("ms", 0L); if (ms > 0) presets += Preset(p.optString("n", "").take(30), ms)
        }
        o.optJSONObject("focus").let { f ->
            focusWork = f?.optInt("work", 25)?.coerceIn(1, 180) ?: 25
            focusBreak = f?.optInt("brk", 5)?.coerceIn(1, 60) ?: 5
            focusRounds = f?.optInt("rounds", 4)?.coerceIn(1, 12) ?: 4
            focusDnd = f?.optBoolean("dnd", false) ?: false
            focusPhase = f?.optInt("phase", 0)?.coerceIn(0, 2) ?: 0
            focusRound = f?.optInt("round", 1)?.coerceAtLeast(1) ?: 1
            focusEnd = if (f?.has("end") == true) f.optLong("end") else null
            focusLeft = f?.optLong("left", 0L) ?: 0L
            focusToday = f?.optInt("today", 0) ?: 0
            focusDay = f?.optLong("day", 0L) ?: 0L
        }
    }

    private fun defaultPlaces(): List<Place> = emptyList()

    // ---------------------------------------------------------------- alarms

    fun alarm(id: Long) = alarms.firstOrNull { it.id == id }

    fun upsert(ctx: Context, a: Alarm) {
        val i = alarms.indexOfFirst { it.id == a.id }
        if (i >= 0) alarms[i] = a else alarms += a
        save(ctx)
        ClockAlarms.schedule(ctx, a)
    }

    fun delete(ctx: Context, a: Alarm) {
        ClockAlarms.cancel(ctx, a)
        alarms.removeAll { it.id == a.id }
        if (wakeAlarm == a.id) wakeAlarm = 0L
        save(ctx)
        ClockAlarms.refreshSystem(ctx)
    }

    /** Next moment [a] rings after [now], or null when it is off or will not ring again. */
    fun next(a: Alarm, now: LocalDateTime = LocalDateTime.now(), isHoliday: (LocalDate) -> Boolean = { holiday(it) },
             isAway: (LocalDate) -> Boolean = { Away.on(it.toEpochDay()) }): LocalDateTime? {
        if (!a.on) return null
        val zone = ZoneId.systemDefault()
        a.snoozeUntil?.let { s ->
            val t = java.time.Instant.ofEpochMilli(s).atZone(zone).toLocalDateTime()
            if (t.isAfter(now)) return t
        }
        a.date?.takeIf { a.repeat == AlarmRepeat.WEEKDAYS }?.let { d ->
            val t = LocalDate.ofEpochDay(d).atTime(a.hour, a.minute)
            return if (t.isAfter(now)) t else null
        }
        if (a.repeat != AlarmRepeat.WEEKDAYS && !AlarmRepeat.canRing(a.repeat, a.shifts)) return null
        var d = now.toLocalDate()
        // two years: enough for „alle 52 Wochen“ and long shift cycles
        repeat(740) {
            val t = a.ringTime(d)?.let { d.atTime(it) }
            val ok = t != null && t.isAfter(now) &&
                a.skip != d.toEpochDay() &&
                !(a.noHolidays && isHoliday(d)) &&
                !(a.noVacation && isAway(d))
            if (ok) return t!!
            d = d.plusDays(1)
        }
        return null
    }

    /** As [next], in ms. A time in the summer-time gap (e.g. 02:30 on the last Sunday in March) rings an hour later, at 03:30. */
    fun nextMillis(a: Alarm, now: LocalDateTime = LocalDateTime.now(), zone: ZoneId = ZoneId.systemDefault()): Long? =
        next(a, now)?.atZone(zone)?.toInstant()?.toEpochMilli()

    /** The alarm that rings next and when. */
    fun upcoming(now: LocalDateTime = LocalDateTime.now()): Pair<Alarm, LocalDateTime>? =
        alarms.mapNotNull { a -> next(a, now)?.let { a to it } }.minByOrNull { it.second }

    fun holiday(d: LocalDate): Boolean = runCatching {
        val p = Store.prefs
        p.holCountry.isNotEmpty() && Holidays.legal(p.holCountry, p.holRegion, d.year).any { it.date == d }
    }.getOrDefault(false)

    // ---------------------------------------------------------------- texts

    private val DOW = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

    fun daysLabel(a: Alarm): String = when {
        a.repeat == AlarmRepeat.WEEKS -> (if (a.every == 1) "Jede Woche" else "Alle ${a.every} Wochen") +
            (if (a.days.isNotEmpty()) ": " + a.days.sorted().joinToString(", ") { DOW[it - 1] } else "")
        a.repeat == AlarmRepeat.DAYS -> if (a.every == 1) "Täglich" else "Alle ${a.every} Tage"
        a.repeat == AlarmRepeat.SHIFTS -> "Schicht: " + AlarmRepeat.shiftsText(a.shifts).ifBlank { "leer" }
        a.date != null -> java.time.format.DateTimeFormatter.ofPattern("EE, d. MMM yyyy", java.util.Locale.GERMANY).format(LocalDate.ofEpochDay(a.date))
        a.days.isEmpty() -> "Einmalig"
        a.days.size == 7 -> "Täglich"
        a.days == setOf(1, 2, 3, 4, 5) -> "Werktags"
        a.days == setOf(6, 7) -> "Wochenende"
        else -> a.days.sorted().joinToString(", ") { DOW[it - 1] }
    }

    /** The time an alarm shows in the list and, for a shift plan, the shift's name: what really rings next (second check 24). */
    fun shown(a: Alarm, now: LocalDateTime = LocalDateTime.now()): Pair<String, String?> {
        if (a.repeat != AlarmRepeat.SHIFTS) return a.time to null
        val at = next(a.copy(on = true, snoozeUntil = null), now) ?: return a.time to null
        val s = AlarmRepeat.shiftOn(a.from?.let { LocalDate.ofEpochDay(it) }, a.shifts, at.toLocalDate())
        val d = at.toLocalDate()
        val day = when (d) { now.toLocalDate() -> "heute"; now.toLocalDate().plusDays(1) -> "morgen"; else -> DOW[d.dayOfWeek.value - 1] }
        return "%02d:%02d".format(at.hour, at.minute) to (s?.label?.takeIf { it.isNotBlank() } ?: "Schicht") + ", " + day
    }

    /** „in 7 Std. 20 Min.“ */
    fun inText(ms: Long): String {
        val m = (ms + 59_999) / 60_000
        val d = m / 1440; val h = (m % 1440) / 60; val mm = m % 60
        return "in " + buildList {
            if (d > 0) add("$d ${if (d == 1L) "Tag" else "Tagen"}")
            if (h > 0) add("$h Std.")
            if (mm > 0 || (d == 0L && h == 0L)) add("$mm Min.")
        }.joinToString(" ")
    }

    /** 1:02:03 or 02:03 (with tenths when [tenths]). */
    fun fmtDuration(ms: Long, tenths: Boolean = false): String {
        val neg = ms < 0
        val a = kotlin.math.abs(ms)
        val s = a / 1000; val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        val base = if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
        return (if (neg) "−" else "") + base + if (tenths) ",%d".format((a % 1000) / 100) else ""
    }

    // ---------------------------------------------------------------- export / import

    const val EXPORT_TYPE = "multiapp-alarms"

    /** All alarms as a readable JSON file (no snooze state). */
    fun exportText(): String = JSONObject()
        .put("type", EXPORT_TYPE).put("version", 1)
        .put("exported", LocalDateTime.now().withNano(0).toString())
        .put("alarms", JSONArray().apply { alarms.forEach { put(it.toJson(withState = false)) } })
        .toString(2)

    /**
     * Reads alarms from an export (also a bare list of alarms). Alarms that are already here (same time, days,
     * date and name) are left out. Returns the alarms to add, with new ids.
     */
    fun parseImport(text: String, existing: List<Alarm> = alarms): List<Alarm> {
        val t = text.trim()
        val arr = if (t.startsWith("[")) JSONArray(t) else JSONObject(t).let { o ->
            o.optJSONArray("alarms") ?: throw IllegalArgumentException("Keine Wecker in dieser Datei")
        }
        val out = mutableListOf<Alarm>()
        for (i in 0 until arr.length()) {
            val a = arr.optJSONObject(i)?.let(Alarm::fromJson) ?: continue
            val dup = (existing + out).any { it.hour == a.hour && it.minute == a.minute && it.days == a.days && it.date == a.date && it.label == a.label &&
                it.repeat == a.repeat && it.every == a.every && it.from == a.from && it.shifts == a.shifts }
            if (!dup) out += a.copy(id = newId(), skip = null, snoozeUntil = null)
        }
        return out
    }

    // ---------------------------------------------------------------- stopwatch

    fun swElapsed(now: Long = mono()): Long = swAcc + (swStart?.let { now - it } ?: 0L)

    // ---------------------------------------------------------------- time that doesn't jump

    /** Wall clock at boot, kept for this boot, so [mono] runs on even when the phone's clock is set or synced. */
    private var bootWall: Long? = null

    private fun bootBase(): Long = bootWall ?: (System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime())

    /**
     * Time for timers and the stopwatch: like the wall clock (ms), but counted from boot, so a time change
     * (network sync, summer time, set by hand) doesn't make them jump.
     */
    fun mono(): Long = bootBase() + android.os.SystemClock.elapsedRealtime()

    /** A [mono] time as elapsedRealtime (for AlarmManager). */
    fun toElapsed(m: Long): Long = m - bootBase()

    /** A [mono] time as wall clock (for notifications and "fertig um"). */
    fun toWall(m: Long): Long = m - mono() + System.currentTimeMillis()

    private fun initBoot(ctx: Context) {
        val sp = DirectBoot.clockPrefs(ctx, PREFS + "_boot")
        val count = runCatching { android.provider.Settings.Global.getInt(ctx.contentResolver, android.provider.Settings.Global.BOOT_COUNT) }.getOrDefault(-1)
        val stored = sp?.getLong("wall", Long.MIN_VALUE) ?: Long.MIN_VALUE
        bootWall = if (count >= 0 && sp?.getInt("count", -2) == count && stored != Long.MIN_VALUE) stored
        else (System.currentTimeMillis() - android.os.SystemClock.elapsedRealtime()).also { w ->
            if (sp != null) sp.edit().putInt("count", count).putLong("wall", w).apply()
        }
    }
}
