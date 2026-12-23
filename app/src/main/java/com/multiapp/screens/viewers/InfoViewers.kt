package com.multiapp.screens.viewers

import com.multiapp.ui.anz

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.provider.ContactsContract
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.FileOps
import com.multiapp.data.formats.Certs
import com.multiapp.data.formats.Contact
import com.multiapp.data.formats.Geo
import com.multiapp.data.formats.Models
import com.multiapp.data.formats.PassField
import com.multiapp.data.formats.PkPass
import com.multiapp.data.formats.Bencode
import com.multiapp.data.formats.VCard
import com.multiapp.ui.fmtSize
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale

private fun copy(ctx: Context, label: String, s: String) {
    com.multiapp.ui.copyText(ctx, s, label, msg = "$label kopiert")
}

@Composable
private fun KV(k: String, v: String, mono: Boolean = false, onCopy: (() -> Unit)? = null) {
    if (v.isBlank()) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Column(Modifier.weight(1f)) {
            Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SelectionContainer { Text(v, fontFamily = if (mono) FontFamily.Monospace else null, fontSize = if (mono || v.length > 60) 13.sp else 15.sp) }
        }
        if (onCopy != null) IconButton(onClick = onCopy) { Icon(Icons.Rounded.ContentCopy, "Kopieren") }
    }
}

private val DATE = SimpleDateFormat("d. MMMM yyyy, HH:mm", Locale.GERMAN)

// ------------------------------------------------------------------------------------------------ contacts

/** Contacts from a .vcf file: look at them, add one, or hand all to the phone's contacts app. */
@Composable
fun ContactsViewer(file: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val res = loadResult(file) { VCard.parse(com.multiapp.data.TextCodec.decode(file.readBytes()).text) }
    val list = res?.getOrNull()
    ViewerScaffold(file.name, list?.let { "${it.size} Kontakte" }, onClose) { m ->
        when {
            res == null -> Loading(m)
            list == null -> OpenError(file, errText(res.exceptionOrNull()!!), null, m)
            list.isEmpty() -> OpenError(file, "In dieser Datei sind keine Kontakte.", null, m)
            else -> LazyColumn(m, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Button(onClick = {
                        // the phone's contacts app imports the whole file and asks where to save
                        val u = FileOps.uri(ctx, file)
                        val i = Intent(Intent.ACTION_VIEW).setDataAndType(u, "text/x-vcard").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        i.clipData = ClipData.newRawUri("", u)
                        runCatching { ctx.startActivity(Intent.createChooser(i, "Alle importieren mit")) }.onFailure { toast(ctx, "Keine Kontakte-App gefunden") }
                    }, modifier = Modifier.fillMaxWidth()) { Text(if (list.size == 1) "In Kontakte importieren" else "Alle ${list.size} in Kontakte importieren") }
                    Text("Die Kontakte-App deines Handys übernimmt das Speichern. Multi-App ändert deine Kontakte nicht selbst.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
                items(list) { c -> ContactCard(c) }
            }
        }
    }
}

@Composable
private fun ContactCard(c: Contact) {
    val ctx = LocalContext.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val photo = remember(c) { c.photo?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() } }
                if (photo != null) Image(photo.asImageBitmap(), null, Modifier.size(44.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                else Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Person, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(c.name, fontWeight = FontWeight.Medium)
                    listOf(c.title, c.org).filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = {
                    val i = Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE)
                        .putExtra(ContactsContract.Intents.Insert.NAME, c.name)
                    if (c.org.isNotBlank()) i.putExtra(ContactsContract.Intents.Insert.COMPANY, c.org)
                    if (c.title.isNotBlank()) i.putExtra(ContactsContract.Intents.Insert.JOB_TITLE, c.title)
                    c.phones.getOrNull(0)?.let { i.putExtra(ContactsContract.Intents.Insert.PHONE, it.second) }
                    c.phones.getOrNull(1)?.let { i.putExtra(ContactsContract.Intents.Insert.SECONDARY_PHONE, it.second) }
                    c.phones.getOrNull(2)?.let { i.putExtra(ContactsContract.Intents.Insert.TERTIARY_PHONE, it.second) }
                    c.emails.getOrNull(0)?.let { i.putExtra(ContactsContract.Intents.Insert.EMAIL, it.second) }
                    c.emails.getOrNull(1)?.let { i.putExtra(ContactsContract.Intents.Insert.SECONDARY_EMAIL, it.second) }
                    c.addresses.firstOrNull()?.let { i.putExtra(ContactsContract.Intents.Insert.POSTAL, it) }
                    val note = listOfNotNull(c.note.takeIf { it.isNotBlank() }, c.birthday.takeIf { it.isNotBlank() }?.let { "Geburtstag: $it" }, c.url.takeIf { it.isNotBlank() })
                    if (note.isNotEmpty()) i.putExtra(ContactsContract.Intents.Insert.NOTES, note.joinToString("\n"))
                    runCatching { ctx.startActivity(i) }.onFailure { toast(ctx, "Keine Kontakte-App gefunden") }
                }) { Icon(Icons.Rounded.PersonAdd, "Zu Kontakten hinzufügen") }
            }
            c.phones.forEach { (t, n) -> Text("☎ $n" + if (t.isNotBlank()) "  ($t)" else "", style = MaterialTheme.typography.bodyMedium) }
            c.emails.forEach { (_, e) -> Text("✉ $e", style = MaterialTheme.typography.bodyMedium) }
            c.addresses.forEach { Text("⌂ $it", style = MaterialTheme.typography.bodySmall) }
            if (c.birthday.isNotBlank()) Text("🎂 ${c.birthday}", style = MaterialTheme.typography.bodySmall)
            if (c.note.isNotBlank()) Text(c.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ------------------------------------------------------------------------------------------------ fonts

/** Reads the family and full name from a TrueType/OpenType "name" table. */
private fun fontNames(f: File): Pair<String?, String?> = runCatching {
    RandomAccessFile(f, "r").use { r ->
        r.seek(4); val n = r.readUnsignedShort()
        var off = -1L
        for (i in 0 until n) { r.seek(12L + i * 16); val tag = ByteArray(4).also { r.readFully(it) }; if (String(tag) == "name") { r.seek(12L + i * 16 + 8); off = r.readInt().toLong() and 0xffffffffL } }
        if (off < 0) return@use null to null
        r.seek(off + 2); val count = r.readUnsignedShort(); val strOff = off + r.readUnsignedShort()
        val found = HashMap<Int, String>()
        for (i in 0 until count) {
            r.seek(off + 6 + i * 12L)
            val platform = r.readUnsignedShort(); r.readUnsignedShort(); r.readUnsignedShort(); val id = r.readUnsignedShort(); val len = r.readUnsignedShort(); val o = r.readUnsignedShort()
            if (id != 1 && id != 4) continue
            r.seek(strOff + o); val b = ByteArray(len).also { r.readFully(it) }
            val s = if (platform == 0 || platform == 3) String(b, Charsets.UTF_16BE) else String(b, Charsets.ISO_8859_1)
            if (s.isNotBlank() && (id !in found || platform == 3)) found[id] = s
        }
        found[1] to found[4]
    }
}.getOrDefault(null to null)

/** A font file: sample text in several sizes, your own text, the name inside the file. */
@Composable
fun FontViewer(file: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val res = loadResult(file) { android.graphics.Typeface.createFromFile(file) to fontNames(file) }
    var sample by remember { mutableStateOf("Falsches Üben von Xylophonmusik quält jeden größeren Zwerg") }
    var size by remember { mutableFloatStateOf(28f) }
    val tf = res?.getOrNull()
    ViewerScaffold(tf?.second?.second ?: file.nameWithoutExtension, "Schriftart · ${fmtSize(file.length())}", onClose) { m ->
        when {
            res == null -> Loading(m)
            tf == null -> OpenError(file, "Diese Schriftdatei kann nicht gelesen werden.", null, m)
            else -> {
                val fam = FontFamily(androidx.compose.ui.text.font.Typeface(tf.first))
                Column(m.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(sample, { sample = it }, Modifier.fillMaxWidth(), label = { Text("Eigener Text") })
                    Text("Größe ${size.toInt()}", style = MaterialTheme.typography.labelMedium)
                    Slider(size, { size = it }, valueRange = 10f..96f)
                    Text(sample, fontFamily = fam, fontSize = size.sp, lineHeight = (size * 1.25f).sp)
                    HorizontalDivider()
                    Text("ABCDEFGHIJKLMNOPQRSTUVWXYZ ÄÖÜ\nabcdefghijklmnopqrstuvwxyz äöüß\n0123456789 €$%&@#?!.,:;()[]{}+-*/=", fontFamily = fam, fontSize = 20.sp, lineHeight = 28.sp)
                    listOf(12, 16, 24, 36, 48).forEach { s -> Text("$s · Der schnelle braune Fuchs", fontFamily = fam, fontSize = s.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    HorizontalDivider()
                    KV("Familie", tf.second.first ?: "")
                    KV("Voller Name", tf.second.second ?: "")
                    Text("Android kann Schriften nicht für das ganze Handy installieren. Apps wie Notizen oder Office-Programme können die Datei aber oft selbst einbinden.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = { FileOps.share(ctx, listOf(file)) }) { Text("Teilen") }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ GPS tracks

private fun km(m: Double) = if (m >= 1000) "%.2f km".format(Locale.GERMAN, m / 1000) else "%.0f m".format(m)
private fun dur(ms: Long): String { val s = ms / 1000; return if (s >= 3600) "%d:%02d h".format(s / 3600, s / 60 % 60) else "%d:%02d min".format(s / 60, s % 60) }

/** GPX/KML/KMZ tracks drawn on a plain background (no map from the internet), with distance, time and height profile. */
@Composable
fun TrackViewer(file: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val res = loadResult(file) { Geo.open(file) }
    val t = res?.getOrNull()
    ViewerScaffold(t?.name ?: file.nameWithoutExtension, "Strecke · ohne Karte (offline)", onClose) { m ->
        when {
            res == null -> Loading(m)
            t == null -> OpenError(file, errText(res.exceptionOrNull()!!), null, m)
            else -> Column(m.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val pts = t.points
                val all = pts.map { it.lat to it.lon } + t.waypoints.map { it.lat to it.lon }
                val minLat = all.minOf { it.first }; val maxLat = all.maxOf { it.first }
                val minLon = all.minOf { it.second }; val maxLon = all.maxOf { it.second }
                val k = Math.cos(Math.toRadians((minLat + maxLat) / 2))
                var scale by remember { mutableFloatStateOf(1f) }
                var pan by remember { mutableStateOf(Offset.Zero) }
                val line = MaterialTheme.colorScheme.primary
                val grid = MaterialTheme.colorScheme.outlineVariant
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
                    Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
                        detectTransformGestures { _, p, z, _ -> scale = (scale * z).coerceIn(1f, 40f); pan += p }
                    }) {
                        val w = size.width; val h = size.height
                        val spanX = ((maxLon - minLon) * k).coerceAtLeast(1e-6); val spanY = (maxLat - minLat).coerceAtLeast(1e-6)
                        val s = minOf(w / spanX, h / spanY) * 0.9 * scale
                        val cx = w / 2 + pan.x; val cy = h / 2 + pan.y
                        val midLon = (minLon + maxLon) / 2; val midLat = (minLat + maxLat) / 2
                        fun xy(lat: Double, lon: Double) = Offset((cx + (lon - midLon) * k * s).toFloat(), (cy - (lat - midLat) * s).toFloat())
                        for (i in 1..3) { drawLine(grid, Offset(w * i / 4, 0f), Offset(w * i / 4, h)); drawLine(grid, Offset(0f, h * i / 4), Offset(w, h * i / 4)) }
                        t.segments.forEach { seg ->
                            val path = Path()
                            seg.forEachIndexed { i, p -> val o = xy(p.lat, p.lon); if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
                            drawPath(path, line, style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                        pts.firstOrNull()?.let { drawCircle(Color(0xFF2E7D32), 12f, xy(it.lat, it.lon)) }
                        pts.lastOrNull()?.let { drawCircle(Color(0xFFC62828), 12f, xy(it.lat, it.lon)) }
                        t.waypoints.forEach { drawCircle(Color(0xFFF59E0B), 9f, xy(it.lat, it.lon)) }
                    }
                }
                Text("Grün = Start, Rot = Ziel, Gelb = Wegpunkte. Mit zwei Fingern zoomen und verschieben.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                val (up, down) = t.climb
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp)) {
                        KV("Strecke", km(t.distance))
                        t.durationMs?.let { d -> KV("Dauer", dur(d)); if (d > 0) KV("Durchschnitt", "%.1f km/h".format(Locale.GERMAN, t.distance / 1000 / (d / 3_600_000.0))) }
                        if (pts.any { it.ele != null }) {
                            KV("Bergauf / bergab", "%.0f m / %.0f m".format(up, down))
                            KV("Höchster / tiefster Punkt", "%.0f m / %.0f m".format(pts.mapNotNull { it.ele }.max(), pts.mapNotNull { it.ele }.min()))
                        }
                        KV("Punkte", "${pts.size}" + if (t.waypoints.isNotEmpty()) " · ${t.waypoints.size} Wegpunkte" else "")
                        pts.firstOrNull()?.time?.let { KV("Start", DATE.format(java.util.Date(it))) }
                    }
                }
                val eles = pts.mapNotNull { it.ele }
                if (eles.size > 2) {
                    Text("Höhenprofil", style = MaterialTheme.typography.titleSmall)
                    val fill = MaterialTheme.colorScheme.primary.copy(alpha = .25f)
                    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                        val mn = eles.min(); val mx = eles.max().coerceAtLeast(mn + 1)
                        val path = Path()
                        eles.forEachIndexed { i, e ->
                            val x = size.width * i / (eles.size - 1); val y = (size.height * (1 - (e - mn) / (mx - mn))).toFloat()
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        val area = Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
                        drawPath(area, fill)
                        drawPath(path, line, style = Stroke(3f))
                    }
                }
                if (t.waypoints.isNotEmpty()) {
                    Text("Wegpunkte", style = MaterialTheme.typography.titleSmall)
                    t.waypoints.take(100).forEach { w -> Text("• ${w.name.ifBlank { "%.5f, %.5f".format(Locale.US, w.lat, w.lon) }}", style = MaterialTheme.typography.bodyMedium) }
                }
                pts.firstOrNull()?.let { p ->
                    OutlinedButton(onClick = {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:${p.lat},${p.lon}?q=${p.lat},${p.lon}(Start)"))) }
                            .onFailure { toast(ctx, "Keine Karten-App gefunden") }
                    }) { Text("Start in Karten-App zeigen") }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ wallet tickets

/** Boarding passes and tickets (.pkpass) with their barcode; the screen gets bright for the scanner. */
@Composable
fun PassViewer(file: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val res = loadResult(file) { PkPass.open(file) }
    val p = res?.getOrNull()
    // full brightness while the code is shown
    DisposableEffect(p) {
        val w = ctx.activity()?.window
        val old = w?.attributes?.screenBrightness
        if (w != null && p?.barcodeMessage != null) w.attributes = w.attributes.apply { screenBrightness = 1f }
        onDispose { if (w != null && old != null) w.attributes = w.attributes.apply { screenBrightness = old } }
    }
    ViewerScaffold(p?.description?.ifBlank { null } ?: file.nameWithoutExtension, p?.org, onClose) { m ->
        when {
            res == null -> Loading(m)
            p == null -> OpenError(file, errText(res.exceptionOrNull()!!), null, m)
            else -> Column(m.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val bg = p.bg?.let { Color(it) } ?: MaterialTheme.colorScheme.primaryContainer
                val fg = p.fg?.let { Color(it) } ?: MaterialTheme.colorScheme.onPrimaryContainer
                val lab = p.label?.let { Color(it) } ?: fg.copy(alpha = .75f)
                @Composable fun fields(l: List<PassField>, big: Boolean = false) {
                    if (l.isEmpty()) return
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        l.forEach { f ->
                            Column(Modifier.weight(1f), horizontalAlignment = if (l.size > 1 && f == l.last()) Alignment.End else Alignment.Start) {
                                Text(f.label.uppercase(), color = lab, fontSize = 11.sp, maxLines = 1)
                                Text(f.value, color = fg, fontSize = if (big) 28.sp else 16.sp, fontWeight = if (big) FontWeight.Bold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                Surface(color = bg, shape = RoundedCornerShape(18.dp), shadowElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val logo = remember(p) { p.logo?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
                            logo?.let { Image(it.asImageBitmap(), null, Modifier.height(32.dp)) }
                            Text(p.logoText, color = fg, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                            p.header.firstOrNull()?.let { h -> Column(horizontalAlignment = Alignment.End) { Text(h.label.uppercase(), color = lab, fontSize = 11.sp); Text(h.value, color = fg) } }
                        }
                        val strip = remember(p) { p.strip?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
                        strip?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
                        fields(p.primary, big = true)
                        fields(p.secondary)
                        fields(p.auxiliary)
                        val code = remember(p) { p.barcodeMessage?.let { msg -> runCatching { barcode(msg, p.barcodeFormat ?: "") }.getOrNull() } }
                        code?.let { b ->
                            Surface(color = Color.White, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Image(b.asImageBitmap(), "Code", Modifier.fillMaxWidth(if (b.width == b.height) .7f else 1f), contentScale = ContentScale.FillWidth)
                                    p.barcodeAlt?.let { Text(it, color = Color.Black, fontSize = 13.sp, textAlign = TextAlign.Center) }
                                }
                            }
                        }
                    }
                }
                p.back.forEach { f -> KV(f.label.ifBlank { "Info" }, f.value) }
                OutlinedButton(onClick = { if (!FileOps.open(ctx, file)) toast(ctx, "Keine Wallet-App gefunden") }) { Text("Zu einer Wallet-App hinzufügen") }
            }
        }
    }
}

/** QR, PDF417, Aztec or Code 128 as a picture (ZXing, offline). */
private fun barcode(msg: String, format: String): android.graphics.Bitmap {
    val fmt = when {
        format.contains("PDF417") -> com.google.zxing.BarcodeFormat.PDF_417
        format.contains("Aztec") -> com.google.zxing.BarcodeFormat.AZTEC
        format.contains("Code128") -> com.google.zxing.BarcodeFormat.CODE_128
        else -> com.google.zxing.BarcodeFormat.QR_CODE
    }
    val square = fmt == com.google.zxing.BarcodeFormat.QR_CODE || fmt == com.google.zxing.BarcodeFormat.AZTEC
    val m = com.google.zxing.MultiFormatWriter().encode(msg, fmt, if (square) 600 else 900, if (square) 600 else 300,
        mapOf(com.google.zxing.EncodeHintType.MARGIN to 1, com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8"))
    val bmp = android.graphics.Bitmap.createBitmap(m.width, m.height, android.graphics.Bitmap.Config.ARGB_8888)
    val px = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
    bmp.setPixels(px, 0, m.width, 0, 0, m.width, m.height)
    return bmp
}

// ------------------------------------------------------------------------------------------------ torrents

/** What a .torrent file contains. Nothing is downloaded; a torrent app can be opened from here. */
@Composable
fun TorrentViewer(file: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val res = loadResult(file) { Bencode.torrent(file.readBytes()) }
    val t = res?.getOrNull()
    ViewerScaffold(t?.name ?: file.name, t?.let { "${anz(it.files.size, "Datei")} · ${fmtSize(it.total)}" }, onClose) { m ->
        when {
            res == null -> Loading(m)
            t == null -> OpenError(file, errText(res.exceptionOrNull()!!), null, m)
            else -> LazyColumn(m, contentPadding = PaddingValues(16.dp)) {
                item {
                    KV("Name", t.name)
                    KV("Größe", fmtSize(t.total))
                    KV("Info-Hash", t.infoHash, mono = true) { copy(ctx, "Info-Hash", t.infoHash) }
                    if (t.comment.isNotBlank()) KV("Kommentar", t.comment)
                    if (t.createdBy.isNotBlank()) KV("Erstellt mit", t.createdBy)
                    t.created?.let { KV("Erstellt am", DATE.format(java.util.Date(it))) }
                    KV("Stückgröße", fmtSize(t.pieceLength) + if (t.private) " · privat" else "")
                    com.multiapp.ui.WrapRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                        OutlinedButton(onClick = { copy(ctx, "Magnet-Link", t.magnet) }) { Text("Magnet-Link kopieren") }
                        OutlinedButton(onClick = { if (!FileOps.open(ctx, file)) toast(ctx, "Keine Torrent-App gefunden") }) { Text("Torrent-App") }
                    }
                    if (t.trackers.isNotEmpty()) Text("Tracker: " + t.trackers.take(5).joinToString(", ") + if (t.trackers.size > 5) " …" else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Dateien", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
                }
                items(t.files.take(5000)) { (p, s) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(p, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(fmtSize(s), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ certificates

/** X.509 certificates: who it is for, who issued it, how long it is valid, fingerprints. */
@Composable
fun CertViewer(file: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val res = loadResult(file) { Certs.open(file) }
    val l = res?.getOrNull()
    ViewerScaffold(file.name, l?.let { if (it.size > 1) "${it.size} Zertifikate (Kette)" else "Zertifikat" }, onClose) { m ->
        when {
            res == null -> Loading(m)
            l == null -> OpenError(file, errText(res.exceptionOrNull()!!), null, m)
            else -> LazyColumn(m, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(l) { c ->
                    val now = java.util.Date()
                    val (state, col) = when {
                        now.after(c.until) -> "Abgelaufen" to MaterialTheme.colorScheme.error
                        now.before(c.from) -> "Noch nicht gültig" to com.multiapp.ui.Status.ACHTUNG.fg()
                        else -> "Gültig, noch ${((c.until.time - now.time) / 86_400_000L)} Tage" to com.multiapp.ui.Status.GUT.fg()
                    }
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            val cn = Regex("CN=([^,]+)").find(c.subject)?.groupValues?.get(1) ?: c.subject
                            Text(cn, style = MaterialTheme.typography.titleMedium)
                            Text(state + if (c.isCa) " · Zertifizierungsstelle" else "", color = col, fontWeight = FontWeight.Medium)
                            KV("Ausgestellt für", c.subject)
                            KV("Ausgestellt von", c.issuer)
                            KV("Gültig", "${DATE.format(c.from)} bis ${DATE.format(c.until)}")
                            if (c.altNames.isNotEmpty()) KV("Weitere Namen", c.altNames.take(20).joinToString(", "))
                            KV("Schlüssel", c.keyAlg + (c.keyBits?.let { " $it Bit" } ?: "") + " · " + c.sigAlg)
                            KV("Seriennummer", c.serial, mono = true)
                            KV("SHA-256", c.sha256, mono = true) { copy(ctx, "SHA-256", c.sha256) }
                            KV("SHA-1", c.sha1, mono = true) { copy(ctx, "SHA-1", c.sha1) }
                        }
                    }
                }
                item {
                    Text("Installieren geht unter Einstellungen › Sicherheit › Verschlüsselung und Anmeldedaten › Zertifikat installieren.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ bytes and checksums

private val MAGIC = listOf(
    "89504E47" to "PNG-Bild", "FFD8FF" to "JPEG-Bild", "47494638" to "GIF-Bild", "25504446" to "PDF-Dokument", "504B0304" to "ZIP-Archiv (auch DOCX, APK, EPUB …)",
    "52617221" to "RAR-Archiv", "377ABCAF271C" to "7z-Archiv", "1F8B" to "GZIP", "425A68" to "BZIP2", "FD377A585A00" to "XZ", "7F454C46" to "ELF-Programm (Linux/Android)",
    "4D5A" to "Windows-Programm (EXE/DLL)", "CAFEBABE" to "Java-Klasse", "53514C69746520666F726D61742033" to "SQLite-Datenbank", "D0CF11E0A1B11AE1" to "Altes Office-Format (DOC/XLS/MSG)",
    "4F676753" to "Ogg-Audio", "664C6143" to "FLAC-Audio", "494433" to "MP3-Audio", "52494646" to "RIFF (WAV/AVI/WebP)", "1A45DFA3" to "Matroska/WebM-Video",
    "000000" to "", "00010000" to "TrueType-Schrift", "4F54544F" to "OpenType-Schrift", "774F4646" to "WOFF-Schrift", "41542654464F524D" to "DjVu-Dokument",
    "3C3F786D6C" to "XML-Text", "7B" to "Vermutlich JSON-Text", "EFBBBF" to "Text (UTF-8 mit BOM)", "2D2D2D2D2D424547494E" to "PEM (Zertifikat oder Schlüssel)",
)

private fun guess(head: ByteArray): String {
    val hex = head.joinToString("") { "%02X".format(it) }
    if (hex.length >= 16 && hex.substring(8, 16) == "66747970") return "MP4/MOV/HEIC (ISO-Medien)"
    return MAGIC.firstOrNull { it.second.isNotEmpty() && hex.startsWith(it.first) }?.second
        ?: if (head.isNotEmpty() && head.take(512).all { it in 9..13 || it in 32..126 || it < 0 }) "Vermutlich Text" else "Unbekannt"
}

/** Any file: its first bytes as hex and text, what it probably is, and checksums to compare with a download page. */
@Composable
fun HexViewer(file: File, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val len = file.length()
    val rows = ((len + 15) / 16).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val head by produceState(ByteArray(0), file) { value = withContext(Dispatchers.IO) { runCatching { file.inputStream().use { i -> ByteArray(64).let { b -> b.copyOf(i.read(b).coerceAtLeast(0)) } } }.getOrDefault(ByteArray(0)) } }
    var sums by remember { mutableStateOf<Map<String, String>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var compare by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val raf = remember(file) { runCatching { RandomAccessFile(file, "r") }.getOrNull() }
    DisposableEffect(raf) { onDispose { runCatching { raf?.close() } } }
    val cache = remember { android.util.LruCache<Int, ByteArray>(64) }
    fun chunk(n: Int): ByteArray = cache.get(n) ?: synchronized(cache) {
        val b = ByteArray(4096)
        val r = raf?.let { it.seek(n * 4096L); it.read(b) } ?: -1
        (if (r <= 0) ByteArray(0) else b.copyOf(r)).also { cache.put(n, it) }
    }
    ViewerScaffold(file.name, "${fmtSize(len)} · ${guess(head)}", onClose) { m ->
        LazyColumn(m, contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Vermutlich: ${guess(head)}", fontWeight = FontWeight.Medium)
                    val s = sums
                    if (s == null) OutlinedButton(enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                        busy = true
                        scope.launch {
                            sums = withContext(Dispatchers.IO) {
                                val algos = listOf("MD5", "SHA-1", "SHA-256").associateWith { MessageDigest.getInstance(it) }
                                file.inputStream().use { i -> val b = ByteArray(1 shl 16); while (true) { val n = i.read(b); if (n < 0) break; algos.values.forEach { it.update(b, 0, n) } } }
                                algos.mapValues { (_, d) -> d.digest().joinToString("") { "%02x".format(it) } }
                            }
                            busy = false
                        }
                    }) { Text(if (busy) "Wird berechnet …" else "Prüfsummen berechnen") }
                    if (s == null) Text("MD5, SHA-1 und SHA-256", Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else {
                        s.forEach { (k, v) -> KV(k, v, mono = true) { copy(ctx, k, v) } }
                        OutlinedTextField(compare, { compare = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Prüfsumme zum Vergleichen einfügen") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii))
                        if (compare.length >= 32) {
                            val hit = s.entries.firstOrNull { it.value.equals(compare.replace(" ", "").replace(":", ""), true) }
                            Text(if (hit != null) "✓ Stimmt überein (${hit.key})" else "✗ Stimmt nicht überein", fontWeight = FontWeight.Bold,
                                color = if (hit != null) com.multiapp.ui.Status.GUT.fg() else com.multiapp.ui.Status.FEHLER.fg())
                        }
                    }
                    HorizontalDivider(Modifier.padding(top = 6.dp))
                }
            }
            items(rows) { r ->
                val off = r * 16L
                val c = chunk((off / 4096).toInt())
                val start = (off % 4096).toInt()
                val bytes = if (start < c.size) c.copyOfRange(start, minOf(c.size, start + 16)) else ByteArray(0)
                val hex = bytes.joinToString(" ") { "%02x".format(it) }.padEnd(47)
                val asc = bytes.map { val v = it.toInt() and 0xff; if (v in 32..126) v.toChar() else '·' }.joinToString("")
                Text("%08x  %s  %s".format(off, hex, asc), fontFamily = FontFamily.Monospace, fontSize = 11.sp, maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp))
            }
        }
    }
}
