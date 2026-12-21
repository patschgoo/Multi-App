package com.multiapp.data

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.mlkit.vision.barcode.common.Barcode
import java.time.LocalDate
import java.time.LocalTime

/**
 * QR and barcode scanner inside Multi-App: CameraX + ML Kit's bundled barcode model (offline, no Google
 * screen). [scanning] shows [com.multiapp.screens.QrScanScreen] over the app; the result goes to [result].
 */
object QrScanner {
    /** The last scan result, shown by [com.multiapp.screens.QrResultDialog]. */
    var result by mutableStateOf<Barcode?>(null)
    /** True while the scanner screen is shown. */
    var scanning by mutableStateOf(false)
    /**
     * Set by an area that scans for itself (Tresor › Codes): the read text goes only there, not into the history and
     * not into the result window (a 2FA secret must not stay anywhere unencrypted). Cleared when the scanner closes.
     */
    var consumer: ((String) -> Unit)? = null

    /** Opens the scanner (kept with the old signature for the start page, tiles and the result dialog). */
    @Suppress("UNUSED_PARAMETER")
    fun start(activity: Activity, onError: (String) -> Unit = {}) { result = null; scanning = true }

    /** A scan kept in the history. */
    data class Entry(val raw: String, val kind: String, val time: Long)

    private const val PREFS = "qr"
    val history = androidx.compose.runtime.mutableStateListOf<Entry>()
    private var loaded = false

    fun loadHistory(ctx: android.content.Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val a = org.json.JSONArray(ctx.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getString("history", "[]"))
            for (i in 0 until a.length()) a.getJSONObject(i).let { history.add(Entry(it.optString("r"), it.optString("k"), it.optLong("t"))) }
        }
    }

    /** Reads the history again (after a Sicherung was merged into it). Main thread. */
    fun reloadHistory(ctx: android.content.Context) {
        history.clear()
        loaded = false
        loadHistory(ctx)
    }

    private fun saveHistory(ctx: android.content.Context) {
        val a = org.json.JSONArray(history.map { org.json.JSONObject().put("r", it.raw).put("k", it.kind).put("t", it.time) })
        ctx.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putString("history", a.toString()).apply()
    }

    fun remember(ctx: android.content.Context, b: Barcode) {
        loadHistory(ctx)
        val raw = b.rawValue ?: b.displayValue ?: return
        history.removeAll { it.raw == raw }
        history.add(0, Entry(raw, kindOf(b), System.currentTimeMillis()))
        while (history.size > 100) history.removeAt(history.lastIndex)
        saveHistory(ctx)
    }

    fun clearHistory(ctx: android.content.Context) { history.clear(); saveHistory(ctx) }
    fun forget(ctx: android.content.Context, e: Entry) { history.remove(e); saveHistory(ctx) }
    fun forget(ctx: android.content.Context, l: Collection<Entry>) { history.removeAll(l.toSet()); saveHistory(ctx) }
    /** „Rückgängig“: puts removed scans back in time order. */
    fun restore(ctx: android.content.Context, l: Collection<Entry>) {
        val back = (history + l.filter { e -> history.none { it.time == e.time } }).sortedByDescending { it.time }
        history.clear(); history.addAll(back); saveHistory(ctx)
    }

    fun kindOf(b: Barcode): String = when (b.valueType) {
        Barcode.TYPE_URL -> "Link"; Barcode.TYPE_WIFI -> "WLAN"; Barcode.TYPE_CONTACT_INFO -> "Kontakt"
        Barcode.TYPE_CALENDAR_EVENT -> "Termin"; Barcode.TYPE_PHONE -> "Telefonnummer"; Barcode.TYPE_EMAIL -> "E-Mail"
        Barcode.TYPE_SMS -> "SMS"; Barcode.TYPE_GEO -> "Ort"; Barcode.TYPE_ISBN -> "Buch (ISBN)"; Barcode.TYPE_PRODUCT -> "Produkt"
        else -> if (b.format == Barcode.FORMAT_QR_CODE) "QR-Code" else "Barcode"
    }

    /** A calendar QR code (VEVENT) as an editable event. */
    fun eventDraft(b: Barcode): EventDraft? {
        val e = b.calendarEvent ?: return null
        fun date(d: Barcode.CalendarDateTime?) = d?.takeIf { it.year > 0 }?.let { runCatching { LocalDate.of(it.year, it.month, it.day) }.getOrNull() }
        fun time(d: Barcode.CalendarDateTime?) = d?.takeIf { it.hours >= 0 }?.let { runCatching { LocalTime.of(it.hours, it.minutes.coerceAtLeast(0)) }.getOrNull() }
        // times written in UTC ("…T170000Z") are shown in the phone's time zone (18:00 in Berlin in winter)
        fun local(d: Barcode.CalendarDateTime?): Pair<LocalDate, LocalTime?>? {
            val day = date(d) ?: return null
            val t = time(d) ?: return day to null
            if (d?.isUtc != true) return day to t
            val z = java.time.LocalDateTime.of(day, t).atOffset(java.time.ZoneOffset.UTC).atZoneSameInstant(java.time.ZoneId.systemDefault())
            return z.toLocalDate() to z.toLocalTime()
        }
        val (sd, st) = local(e.start) ?: return null
        val end = local(e.end)
        return EventDraft(
            title = e.summary.orEmpty(), location = e.location.orEmpty(), description = e.description.orEmpty(),
            date = sd, endDate = end?.first ?: sd, start = st, end = end?.second, allDay = st == null,
        )
    }
}
