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
import com.multiapp.data.Code
import com.multiapp.data.CodeType
import com.multiapp.data.CodeWifi
import com.multiapp.data.BookingParser
import com.multiapp.data.EventDraft
import com.multiapp.data.QrScanner
import com.multiapp.ui.Mod
import com.multiapp.ui.Nav
import com.multiapp.ui.toast

/** What a scanned QR or barcode contains, with the fitting actions. */
@Composable
fun QrResultDialog(b: Code, nav: Nav) {
    val ctx = LocalContext.current
    val raw = b.raw
    val c = b.content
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

    val kind = QrScanner.kindOf(b)
    val text = when (c.type) {
        CodeType.URL -> c.url ?: raw
        CodeType.WIFI -> "Netz: ${c.wifi?.ssid.orEmpty()}\nPasswort: ${c.wifi?.password.orEmpty()}"
        CodeType.CONTACT -> listOfNotNull(c.contact?.name, c.contact?.organization, c.contact?.phone, c.contact?.email).joinToString("\n")
        CodeType.EVENT -> c.event?.summary ?: raw
        CodeType.PHONE -> c.phone ?: raw
        CodeType.EMAIL -> c.email?.address ?: raw
        CodeType.SMS -> "${c.sms?.number.orEmpty()}\n${c.sms?.message.orEmpty()}"
        CodeType.GEO -> "${c.lat}, ${c.lng}"
        else -> raw
    }

    AlertDialog(
        onDismissRequest = { done() },
        title = { Text(kind) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SelectionContainer(Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())) {
                    Text(text.ifBlank { raw }, style = MaterialTheme.typography.bodyLarge)
                }
                when (c.type) {
                    CodeType.URL -> Action("Öffnen") { open(Intent(Intent.ACTION_VIEW, Uri.parse(c.url ?: raw))) }
                    CodeType.WIFI -> {
                        val w = c.wifi
                        // Android can add open and WPA networks; WEP only by hand in the Wi-Fi settings (with the copied password)
                        if (w != null && Build.VERSION.SDK_INT >= 30 && w.encryption != CodeWifi.Enc.WEP) Action("Mit WLAN verbinden") {
                            val list = ArrayList<WifiNetworkSuggestion>()
                            if (w.encryption == CodeWifi.Enc.WPA) {
                                // the code says only "WPA": offer WPA2 and WPA3, Android uses the one the network has
                                list += WifiNetworkSuggestion.Builder().setSsid(w.ssid).setWpa2Passphrase(w.password).build()
                                list += WifiNetworkSuggestion.Builder().setSsid(w.ssid).setWpa3Passphrase(w.password).build()
                            } else list += WifiNetworkSuggestion.Builder().setSsid(w.ssid).build()
                            open(Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, list))
                        }
                        if (w != null && w.encryption == CodeWifi.Enc.WEP) Action("WLAN-Einstellungen öffnen") {
                            if (w.password.isNotEmpty()) copy(ctx, w.password)
                            open(Intent(Settings.ACTION_WIFI_SETTINGS))
                        }
                        if (!w?.password.isNullOrEmpty()) Action("Passwort kopieren") { copy(ctx, w?.password.orEmpty()); done() }
                    }
                    CodeType.CONTACT -> Action("Als Kontakt speichern") {
                        val p = c.contact
                        open(Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE)
                            .putExtra(ContactsContract.Intents.Insert.NAME, p?.name)
                            .putExtra(ContactsContract.Intents.Insert.COMPANY, p?.organization)
                            .putExtra(ContactsContract.Intents.Insert.PHONE, p?.phone)
                            .putExtra(ContactsContract.Intents.Insert.EMAIL, p?.email))
                    }
                    CodeType.PHONE -> Action("Anrufen") { open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + (c.phone ?: raw)))) }
                    CodeType.EMAIL -> Action("E-Mail schreiben") {
                        open(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + c.email?.address.orEmpty()))
                            .putExtra(Intent.EXTRA_SUBJECT, c.email?.subject).putExtra(Intent.EXTRA_TEXT, c.email?.body))
                    }
                    CodeType.SMS -> Action("SMS schreiben") {
                        open(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + c.sms?.number.orEmpty())).putExtra("sms_body", c.sms?.message))
                    }
                    CodeType.GEO -> Action("Auf der Karte zeigen") { open(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${c.lat},${c.lng}"))) }
                    CodeType.ISBN, CodeType.PRODUCT -> Action("Im Web suchen") {
                        open(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(raw))))
                    }
                    else -> {}
                }
                Action("Als Notiz speichern") { done(); nav.jump(Mod.NOTIZEN, "text:" + (if (c.type == CodeType.WIFI) text else raw)) }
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
