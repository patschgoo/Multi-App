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
        val sd = date(e.start) ?: return null
        val st = time(e.start)
        return EventDraft(
            title = e.summary.orEmpty(), location = e.location.orEmpty(), description = e.description.orEmpty(),
            date = sd, endDate = date(e.end) ?: sd, start = st, end = time(e.end), allDay = st == null,
        )
    }
}
