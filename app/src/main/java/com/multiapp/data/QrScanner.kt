package com.multiapp.data

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import java.time.LocalDate
import java.time.LocalTime

/**
 * QR and barcode scanner. Uses Google's code scanner, which runs in Play services:
 * no camera permission needed, and the photo never reaches the app.
 */
object QrScanner {
    /** The last scan result, shown by [com.multiapp.screens.QrResultDialog]. */
    var result by mutableStateOf<Barcode?>(null)

    fun start(activity: Activity, onError: (String) -> Unit = {}) {
        val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).enableAutoZoom().build()
        GmsBarcodeScanning.getClient(activity, opts).startScan()
            .addOnSuccessListener { result = it }
            .addOnFailureListener { onError(ErrorText.of(it).takeIf { m -> m != ErrorText.UNKNOWN } ?: "Scanner nicht verfügbar") }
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
