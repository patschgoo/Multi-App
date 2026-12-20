package com.multiapp.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.multiapp.data.ToolFiles
import com.multiapp.ui.LongChip
import com.multiapp.ui.Nav
import com.multiapp.ui.rs
import com.multiapp.ui.toast

/** What a QR code carries, as the standard text formats that phone cameras understand. */
object QrPayload {
    private fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:").replace("\"", "\\\"")

    fun wifi(ssid: String, pass: String, kind: Int, hidden: Boolean): String {
        val t = listOf("WPA", "WEP", "nopass")[kind.coerceIn(0, 2)]
        return "WIFI:T:$t;S:${esc(ssid)};" + (if (kind != 2) "P:${esc(pass)};" else "") + (if (hidden) "H:true;" else "") + ";"
    }

    fun vcard(name: String, phone: String, mail: String, org: String): String = buildString {
        append("BEGIN:VCARD\nVERSION:3.0\n")
        val parts = name.trim().split(Regex("\\s+"))
        val last = if (parts.size > 1) parts.last() else ""
        val first = if (parts.size > 1) parts.dropLast(1).joinToString(" ") else parts.firstOrNull().orEmpty()
        append("N:$last;$first;;;\nFN:${name.trim()}\n")
        if (phone.isNotBlank()) append("TEL:${phone.trim()}\n")
        if (mail.isNotBlank()) append("EMAIL:${mail.trim()}\n")
        if (org.isNotBlank()) append("ORG:${org.trim()}\n")
        append("END:VCARD")
    }

    fun link(u: String): String { val t = u.trim(); return if (t.isEmpty() || t.contains("://")) t else "https://$t" }
    fun phone(n: String) = "tel:" + n.filter { it.isDigit() || it == '+' }
    fun mail(to: String, subject: String, body: String): String {
        val q = listOfNotNull(subject.takeIf { it.isNotBlank() }?.let { "subject=" + android.net.Uri.encode(it) },
            body.takeIf { it.isNotBlank() }?.let { "body=" + android.net.Uri.encode(it) })
        return "mailto:${to.trim()}" + if (q.isEmpty()) "" else "?" + q.joinToString("&")
    }

    /** A QR code picture with a white border, [px] wide (ZXing, offline). */
    fun bitmap(text: String, px: Int = 800): Bitmap {
        val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, px, px,
            mapOf(com.google.zxing.EncodeHintType.MARGIN to 2, com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8",
                com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.M))
        val bmp = Bitmap.createBitmap(m.width, m.height, Bitmap.Config.ARGB_8888)
        val row = IntArray(m.width)
        for (y in 0 until m.height) {
            for (x in 0 until m.width) row[x] = if (m.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            bmp.setPixels(row, 0, m.width, 0, y, m.width, 1)
        }
        return bmp
    }
}

/** Werkzeuge › QR erstellen (picked 15A): text, link, WLAN, contact, phone, e-mail; save to Bilder or share. */
@Composable
fun QrMakeTool(nav: Nav, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var kind by rememberSaveable { mutableIntStateOf(0) }
    val kinds = listOf("Text", "Link", "WLAN", "Kontakt", "Telefon", "E-Mail")
    var a by rememberSaveable { mutableStateOf("") }
    var b by rememberSaveable { mutableStateOf("") }
    var c by rememberSaveable { mutableStateOf("") }
    var d by rememberSaveable { mutableStateOf("") }
    var wifiKind by rememberSaveable { mutableIntStateOf(0) }
    var hidden by rememberSaveable { mutableStateOf(false) }
    var saved by remember { mutableStateOf<List<ToolFiles.Saved>>(emptyList()) }

    val payload = when (kind) {
        0 -> a
        1 -> QrPayload.link(a)
        2 -> if (a.isBlank()) "" else QrPayload.wifi(a, b, wifiKind, hidden)
        3 -> if (a.isBlank() && b.isBlank()) "" else QrPayload.vcard(a, b, c, d)
        4 -> if (a.isBlank()) "" else QrPayload.phone(a)
        else -> if (a.isBlank()) "" else QrPayload.mail(a, b, c)
    }
    val bmp = remember(payload) { if (payload.isBlank()) null else runCatching { QrPayload.bitmap(payload) }.getOrNull() }

    fun save(): ToolFiles.Saved? = bmp?.let { img ->
        runCatching {
            ToolFiles.save(ctx, true, "QR", "QR-${kinds[kind]}-${System.currentTimeMillis() / 1000}.png", "image/png") { img.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onFailure { toast(ctx, "Speichern nicht möglich") }.getOrNull()
    }

    Scaffold(topBar = { ToolBar("QR erstellen", nav, onBack) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                kinds.forEachIndexed { i, k -> item(k) { LongChip(kind == i, k) { if (kind != i) { kind = i; a = ""; b = ""; c = ""; d = "" } } } }
            }
            when (kind) {
                0 -> OutlinedTextField(a, { a = it }, Modifier.fillMaxWidth(), label = { Text("Text") }, minLines = 3)
                1 -> OutlinedTextField(a, { a = it }, Modifier.fillMaxWidth(), label = { Text("Adresse (z. B. beispiel.de)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                2 -> {
                    OutlinedTextField(a, { a = it }, Modifier.fillMaxWidth(), label = { Text("WLAN-Name (SSID)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("WPA/WPA2/WPA3", "WEP", "Offen").forEachIndexed { i, t -> LongChip(wifiKind == i, t) { wifiKind = i } }
                    }
                    if (wifiKind != 2) OutlinedTextField(b, { b = it }, Modifier.fillMaxWidth(), label = { Text("Passwort") }, singleLine = true,
                        visualTransformation = if (b.isEmpty()) VisualTransformation.None else PasswordVisualTransformation())
                    SwitchRow("Verstecktes Netz", hidden) { hidden = it }
                }
                3 -> {
                    OutlinedTextField(a, { a = it }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(b, { b = it }, Modifier.fillMaxWidth(), label = { Text("Telefon") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    OutlinedTextField(c, { c = it }, Modifier.fillMaxWidth(), label = { Text("E-Mail") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                    OutlinedTextField(d, { d = it }, Modifier.fillMaxWidth(), label = { Text("Firma") }, singleLine = true)
                }
                4 -> OutlinedTextField(a, { a = it }, Modifier.fillMaxWidth(), label = { Text("Telefonnummer") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                else -> {
                    OutlinedTextField(a, { a = it }, Modifier.fillMaxWidth(), label = { Text("An (E-Mail-Adresse)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
                    OutlinedTextField(b, { b = it }, Modifier.fillMaxWidth(), label = { Text("Betreff") }, singleLine = true)
                    OutlinedTextField(c, { c = it }, Modifier.fillMaxWidth(), label = { Text("Text") }, minLines = 2)
                }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(260.dp).background(Color.White, rs(16)).padding(10.dp), contentAlignment = Alignment.Center) {
                    if (bmp != null) Image(bmp.asImageBitmap(), "QR-Code", Modifier.fillMaxSize(), filterQuality = FilterQuality.None)
                    else Text(if (payload.isBlank()) "Oben ausfüllen, der Code erscheint hier." else "Zu viel Text für einen QR-Code.",
                        color = Color.DarkGray, style = MaterialTheme.typography.bodySmall)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(enabled = bmp != null, onClick = { save()?.let { saved = listOf(it) } }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("In Bilder speichern")
                }
                FilledTonalButton(enabled = bmp != null, onClick = { save()?.let { ToolFiles.share(ctx, listOf(it)) } }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Teilen")
                }
            }
            SavedCard(saved) { saved = emptyList() }
            Text("Der Code wird auf dem Handy erzeugt, ohne Internet. Die Handy-Kamera öffnet Links, verbindet sich mit dem WLAN oder legt den Kontakt an.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
