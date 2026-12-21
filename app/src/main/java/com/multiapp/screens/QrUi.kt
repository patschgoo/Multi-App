package com.multiapp.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.provider.ContactsContract
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.barcode.common.Barcode
import com.multiapp.data.BookingParser
import com.multiapp.data.EventDraft
import com.multiapp.data.QrScanner
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.toast

/** What a scanned QR or barcode contains, with the fitting actions. */
@Composable
fun QrResultDialog(b: Barcode, nav: Nav) {
    val ctx = LocalContext.current
    val raw = b.rawValue ?: b.displayValue ?: ""
    fun done() { QrScanner.result = null }
    fun open(i: Intent) { runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { toast(ctx, "Keine passende App gefunden") }; done() }

    // picked together 21A: a Multi-App note label opens its note at once
    com.multiapp.data.Convert.labelNote(raw)?.let { id ->
        androidx.compose.runtime.LaunchedEffect(raw) {
            done()
            if (com.multiapp.data.Store.notes.any { it.id == id }) nav.jump(Mod.NOTIZEN, "open:$id")
            else toast(ctx, "Diese Notiz gibt es auf diesem Handy nicht (mehr)")
        }
        return
    }

    val (kind, text) = when (b.valueType) {
        Barcode.TYPE_URL -> "Link" to (b.url?.url ?: raw)
        Barcode.TYPE_WIFI -> "WLAN" to "Netz: ${b.wifi?.ssid.orEmpty()}\nPasswort: ${b.wifi?.password.orEmpty()}"
        Barcode.TYPE_CONTACT_INFO -> "Kontakt" to listOfNotNull(
            b.contactInfo?.name?.formattedName, b.contactInfo?.organization,
            b.contactInfo?.phones?.firstOrNull()?.number, b.contactInfo?.emails?.firstOrNull()?.address,
        ).joinToString("\n")
        Barcode.TYPE_CALENDAR_EVENT -> "Termin" to (b.calendarEvent?.summary ?: raw)
        Barcode.TYPE_PHONE -> "Telefonnummer" to (b.phone?.number ?: raw)
        Barcode.TYPE_EMAIL -> "E-Mail" to (b.email?.address ?: raw)
        Barcode.TYPE_SMS -> "SMS" to "${b.sms?.phoneNumber.orEmpty()}\n${b.sms?.message.orEmpty()}"
        Barcode.TYPE_GEO -> "Ort" to "${b.geoPoint?.lat}, ${b.geoPoint?.lng}"
        Barcode.TYPE_ISBN -> "Buch (ISBN)" to raw
        Barcode.TYPE_PRODUCT -> "Produkt" to raw
        else -> (if (b.format == Barcode.FORMAT_QR_CODE) "QR-Code" else "Barcode") to raw
    }

    AlertDialog(
        onDismissRequest = { done() },
        title = { Text(kind) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SelectionContainer(Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                    Text(text.ifBlank { raw }, style = MaterialTheme.typography.bodyLarge)
                }
                when (b.valueType) {
                    Barcode.TYPE_URL -> Action("Öffnen") { open(Intent(Intent.ACTION_VIEW, Uri.parse(b.url?.url ?: raw))) }
                    Barcode.TYPE_WIFI -> {
                        val w = b.wifi
                        // Android can add open and WPA networks; WEP only by hand in the Wi-Fi settings (with the copied password)
                        if (w != null && Build.VERSION.SDK_INT >= 30 && w.encryptionType != Barcode.WiFi.TYPE_WEP) Action("Mit WLAN verbinden") {
                            val list = ArrayList<WifiNetworkSuggestion>()
                            if (w.encryptionType == Barcode.WiFi.TYPE_WPA) {
                                // the code says only "WPA": offer WPA2 and WPA3, Android uses the one the network has
                                list += WifiNetworkSuggestion.Builder().setSsid(w.ssid.orEmpty()).setWpa2Passphrase(w.password.orEmpty()).build()
                                list += WifiNetworkSuggestion.Builder().setSsid(w.ssid.orEmpty()).setWpa3Passphrase(w.password.orEmpty()).build()
                            } else list += WifiNetworkSuggestion.Builder().setSsid(w.ssid.orEmpty()).build()
                            open(Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, list))
                        }
                        if (w != null && w.encryptionType == Barcode.WiFi.TYPE_WEP) Action("WLAN-Einstellungen öffnen") {
                            if (!w.password.isNullOrEmpty()) copy(ctx, w.password.orEmpty())
                            open(Intent(Settings.ACTION_WIFI_SETTINGS))
                        }
                        if (!w?.password.isNullOrEmpty()) Action("Passwort kopieren") { copy(ctx, w?.password.orEmpty()); done() }
                    }
                    Barcode.TYPE_CONTACT_INFO -> Action("Als Kontakt speichern") {
                        val c = b.contactInfo
                        open(Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE)
                            .putExtra(ContactsContract.Intents.Insert.NAME, c?.name?.formattedName)
                            .putExtra(ContactsContract.Intents.Insert.COMPANY, c?.organization)
                            .putExtra(ContactsContract.Intents.Insert.PHONE, c?.phones?.firstOrNull()?.number)
                            .putExtra(ContactsContract.Intents.Insert.EMAIL, c?.emails?.firstOrNull()?.address))
                    }
                    Barcode.TYPE_PHONE -> Action("Anrufen") { open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + (b.phone?.number ?: raw)))) }
                    Barcode.TYPE_EMAIL -> Action("E-Mail schreiben") {
                        open(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + b.email?.address.orEmpty()))
                            .putExtra(Intent.EXTRA_SUBJECT, b.email?.subject).putExtra(Intent.EXTRA_TEXT, b.email?.body))
                    }
                    Barcode.TYPE_SMS -> Action("SMS schreiben") {
                        open(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + b.sms?.phoneNumber.orEmpty())).putExtra("sms_body", b.sms?.message))
                    }
                    Barcode.TYPE_GEO -> Action("Auf der Karte zeigen") { open(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${b.geoPoint?.lat},${b.geoPoint?.lng}"))) }
                    Barcode.TYPE_ISBN, Barcode.TYPE_PRODUCT -> Action("Im Web suchen") {
                        open(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(raw))))
                    }
                }
                Action("Als Notiz speichern") { done(); nav.jump(Mod.NOTIZEN, "text:" + (if (b.valueType == Barcode.TYPE_WIFI) text else raw)) }
                Action("Als Termin") {
                    EventDraft.pending = QrScanner.eventDraft(b) ?: BookingParser.parse(raw)
                    done(); nav.jump(Mod.KALENDER, "draft")
                }
                Action("Kopieren") { copy(ctx, raw, sensitive = false); done() }
            }
        },
        confirmButton = { TextButton(onClick = { done() }) { Text("Schließen") } },
        dismissButton = {
            TextButton(onClick = {
                done()
                (ctx as? android.app.Activity)?.let { a -> QrScanner.start(a) { toast(ctx, it) } }
            }) { Text("Noch einmal") }
        },
    )
}

@Composable
private fun Action(label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(label) }
}

/** Wi-Fi passwords and „WIFI:…“ codes are copied as secret (dots in Android's preview, not in keyboard history). */
private fun copy(ctx: Context, text: String, sensitive: Boolean = true) =
    com.multiapp.ui.copyText(ctx, text, "QR", sensitive = sensitive || text.startsWith("WIFI:", true))
