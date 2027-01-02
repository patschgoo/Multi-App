package com.multiapp.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BorderStyle
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.multiapp.data.cut.CutBitmaps
import com.multiapp.data.cut.Sticker
import com.multiapp.data.cut.StickerArt
import com.multiapp.data.cut.StickerLook
import com.multiapp.data.cut.StickerPack
import com.multiapp.data.cut.StickerText
import com.multiapp.data.cut.Stickers
import com.multiapp.ui.Act
import com.multiapp.ui.AppSheet
import com.multiapp.ui.CellDrag
import com.multiapp.ui.Choice
import com.multiapp.ui.ChoiceAction
import com.multiapp.ui.ChoiceSheet
import com.multiapp.ui.ConfirmDialog
import com.multiapp.ui.DialogButtons
import com.multiapp.ui.EmptyState
import com.multiapp.ui.MenuLine
import com.multiapp.ui.SymbolRow
import com.multiapp.ui.anz
import com.multiapp.ui.cellDrag
import com.multiapp.ui.Undo
import com.multiapp.ui.rs
import com.multiapp.ui.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** A sticker being made: [cut] = the cut-out, [photo] = the whole picture for the shapes, [old] = the one that is changed, in the pack [oldPack]. */
class StickerDraft(val cut: Bitmap, val old: Sticker?, val oldPack: String? = null, val photo: Bitmap? = null, val name: String = "") {
    var look by mutableStateOf(old?.look ?: StickerLook())
    val pic get() = if (look.form != null && photo != null) photo else cut
}

private val EMOJIS = "😂 ❤️ 🎉 👍 🔥 😍 😎 🥳 😭 😱 🤔 🙈 💪 👏 🙏 😴 😡 🤣 🥰 😘 🤩 😇 🤯 💩 👀 ✨ ⭐ 💯 🌈 ☀️ 🌙 🍀 🌸 🍕 ☕ 🍺 🎂 🎁 🎈 🏆 ⚽ 🚗 ✈️ 🐶 🐱 🦄 🎅 🎄".split(' ')

/** The sticker editor: outline, words, emojis, shapes (pick 11A+B+C). */
@Composable
internal fun StickerPage(j: CutStudio.Job, d: StickerDraft) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var on by remember { mutableIntStateOf(-1) }
    var body by remember { mutableStateOf<Bitmap?>(null) }
    var typing by remember { mutableStateOf<Int?>(null) }; var word by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf(false) }; var packs by remember { mutableStateOf(false) }
    val first = remember(d) { d.look }
    val look = d.look
    fun texts(f: (MutableList<StickerText>) -> Unit) { d.look = d.look.copy(texts = d.look.texts.toMutableList().also(f)) }
    val leave = {
        if (d.old != null && d.look == first) { j.draft = null; j.step = CutStudio.Step.PACKS } else ask = true
    }
    BackHandler { leave() }
    LaunchedEffect(d, look.edge, look.edgeColor, look.shadow, look.form) {
        if (body != null) delay(60)
        body = withContext(Dispatchers.Default) { runCatching { StickerArt.body(d.pic, look) }.getOrNull() }
    }
    fun save(pack: String) {
        j.busy = "Sticker wird gespeichert …"
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Stickers.make(ctx, d.pic, d.look, d.old).also { Stickers.toAlbum(ctx, it) } } }
            j.busy = null
            r.onSuccess {
                Stickers.place(ctx, pack, it); StickerPics.forget(it.id)
                toast(ctx, "Sticker in „${Stickers.pack(pack)?.name}“ gespeichert"); j.saved = true; j.draft = null; j.step = CutStudio.Step.PACKS
            }.onFailure { toast(ctx, "Der Sticker konnte nicht gespeichert werden") }
        }
    }
    Column(Modifier.fillMaxSize()) {
        CutBar("Sticker", { leave() }, "Fertig", enabled = body != null, onNext = {
            val to = d.oldPack ?: j.pack?.takeIf { p -> Stickers.pack(p)?.let { !it.moving && it.stickers.size < Stickers.MOST } == true }
            when {
                to != null -> save(to)
                Stickers.packs.none { !it.moving } -> save(Stickers.newPack(ctx, "Meine Sticker", false).id)
                else -> packs = true
            }
        })
        Box(Modifier.weight(1f).fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.aspectRatio(1f).fillMaxSize().clip(rs(16)).pointerInput(d) {
                awaitEachGesture {
                    val f = awaitFirstDown(); f.consume(); val s = size.width.toFloat()
                    val px = f.position.x / s; val py = f.position.y / s
                    // the topmost word or emoji under the finger
                    val hit = d.look.texts.indexOfLast { t ->
                        val a = Math.toRadians(-t.turn.toDouble()); val x = px - t.x; val y = py - t.y
                        val (hw, hh) = StickerArt.half(t)
                        abs(x * Math.cos(a) - y * Math.sin(a)) < hw + .02 && abs(x * Math.sin(a) + y * Math.cos(a)) < hh + .02
                    }
                    val was = on; on = hit
                    var moved = 0f
                    while (true) {
                        val ev = awaitPointerEvent(); if (ev.changes.none { it.pressed }) break
                        val pan = ev.calculatePan(); moved += pan.getDistance()
                        if (on in d.look.texts.indices && moved > viewConfiguration.touchSlop / 2) texts { l -> val t = l[on]
                            l[on] = t.copy(x = (t.x + pan.x / s).coerceIn(0f, 1f), y = (t.y + pan.y / s).coerceIn(0f, 1f), size = (t.size * ev.calculateZoom()).coerceIn(.05f, 1f), turn = t.turn + ev.calculateRotation()) }
                        ev.changes.forEach { it.consume() }
                    }
                    // tapping a chosen word again changes it
                    if (moved < viewConfiguration.touchSlop && hit >= 0) d.look.texts.getOrNull(hit)?.let { t -> tab = if (t.emoji) 2 else 1; if (hit == was && !t.emoji) { word = t.text; typing = hit } }
                }
            }) {
                drawIntoCanvas { cc ->
                    val c = cc.nativeCanvas; val r = RectF(0f, 0f, size.width, size.height)
                    CutPaint.ground(c, r, Under.DARK, 0, 9.dp.toPx())
                    body?.let { c.drawBitmap(it, null, r, CutPaint.smooth) }
                    StickerArt.texts(c, size.width, look)
                    look.texts.getOrNull(on)?.let { t ->
                        val (hw, hh) = StickerArt.half(t); val s = size.width
                        c.save(); c.translate(t.x * s, t.y * s); c.rotate(t.turn)
                        c.drawRoundRect(-hw * s - 8, -hh * s - 4, hw * s + 8, hh * s + 4, 12f, 12f, android.graphics.Paint(1).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = 1.5.dp.toPx(); color = -1
                            pathEffect = android.graphics.DashPathEffect(floatArrayOf(12f, 8f), 0f) })
                        c.restore()
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().heightIn(max = 250.dp).verticalScroll(rememberScrollState())) {
            val t = look.texts.getOrNull(on)
            when (tab) {
                0 -> {
                    SlideRow("Randstärke", look.edge.toFloat(), 0f..20f, "${look.edge}") { d.look = look.copy(edge = it.roundToInt()) }
                    ColorDots(STICKER_COLORS, look.edgeColor) { d.look = look.copy(edgeColor = it) }
                    SwitchLine("Schatten", look.shadow) { d.look = look.copy(shadow = it) }
                }
                1 -> {
                    val act = @Composable { com.multiapp.ui.ButtonRow(listOfNotNull(Act("Text dazu", Icons.Rounded.Add) { word = ""; typing = -1 },
                        if (t != null && !t.emoji) Act("Ändern", Icons.Rounded.Edit) { word = t.text; typing = on } else null,
                        if (t != null) Act("Entfernen", Icons.Rounded.Delete) { texts { it.removeAt(on) }; on = -1 } else null), Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) }
                    if (t != null && !t.emoji) {
                        ChoiceRow(StickerArt.FONTS, t.font, Modifier.padding(horizontal = 14.dp)) { f -> texts { it[on] = t.copy(font = f) } }
                        ColorDots(STICKER_COLORS, t.color) { c -> texts { it[on] = t.copy(color = c) } }
                    }
                    act()
                }
                2 -> {
                    LazyVerticalGrid(GridCells.Adaptive(44.dp), Modifier.fillMaxWidth().height(140.dp).padding(horizontal = 12.dp)) {
                        items(EMOJIS) { e -> Box(Modifier.height(46.dp).clip(rs(12)).clickable { texts { it += StickerText(e, true, x = .78f, y = .24f, size = .24f, turn = 12f) }; on = d.look.texts.lastIndex }, contentAlignment = Alignment.Center) { Text(e, fontSize = 27.sp) } }
                    }
                    com.multiapp.ui.ButtonRow(listOfNotNull(Act("Anderes Emoji", Icons.Rounded.Mood) { word = ""; typing = -2 },
                        if (t != null) Act("Entfernen", Icons.Rounded.Delete) { texts { it.removeAt(on) }; on = -1 } else null), Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                }
                else -> {
                    FormRow(look.form, none = true) { d.look = look.copy(form = it) }
                    Hint(if (look.form == null) "Ohne Form: nur das Motiv" else if (d.photo != null) "Das ganze Foto in dieser Form" else "Das Motiv in dieser Form")
                }
            }
            if (look.texts.isNotEmpty() && tab in 1..2) Hint("Schieben mit einem Finger, größer und drehen mit zwei")
        }
        ToolStrip(listOf(CutTool("Rand", Icons.Rounded.BorderStyle), CutTool("Text", Icons.Rounded.Title), CutTool("Emoji", Icons.Rounded.Mood), CutTool("Form", Icons.Rounded.Category)), tab) { i ->
            tab = i; if (i == 1 && look.texts.none { !it.emoji }) { word = ""; typing = -1 }
        }
    }
    typing?.let { i ->
        val emoji = i == -2
        AlertDialog(onDismissRequest = { typing = null }, title = { Text(if (emoji) "Anderes Emoji" else "Text") },
            text = { OutlinedTextField(word, { word = if (emoji) it.take(24) else it.take(60) }, label = { Text(if (emoji) "Emoji aus der Tastatur" else "Text") }, maxLines = 3) },
            confirmButton = { DialogButtons(Act("Übernehmen", enabled = word.isNotBlank()) {
                if (emoji) Stickers.split(word).firstOrNull()?.let { e -> texts { it += StickerText(e, true, x = .78f, y = .24f, size = .24f, turn = 12f) }; on = d.look.texts.lastIndex }
                else if (i >= 0) texts { it[i] = it[i].copy(text = word.trim()) }
                else {
                    // as wide as it fits at first
                    val t = StickerText(word.trim(), false); val hw = StickerArt.half(t).first
                    texts { it += t.copy(size = min(t.size, t.size * .46f / hw)) }; on = d.look.texts.lastIndex
                }
                typing = null
            }, Act("Abbrechen") { typing = null }) })
    }
    if (packs) PackSheet(false, { packs = false }) { packs = false; save(it) }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text("Änderungen verwerfen?") }, text = { Text("Der Sticker wird nicht gespeichert.") },
        confirmButton = { DialogButtons(Act("Verwerfen") {
            ask = false; j.draft = null
            when { d.old != null || j.fromPacks -> j.step = CutStudio.Step.PACKS; j.comp != null -> j.step = CutStudio.Step.BACK; j.doc != null -> j.step = CutStudio.Step.EDGES; else -> CutStudio.close() }
        }, Act("Weiter bearbeiten") { ask = false }) })
}

/** Into which pack; also a new one. */
@Composable
internal fun PackSheet(moving: Boolean, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    var fresh by remember { mutableStateOf(Stickers.packs.none { it.moving == moving }) }
    if (!fresh) ChoiceSheet("In welches Paket?", Stickers.packs.filter { it.moving == moving && it.stickers.size < Stickers.MOST }.map { Choice(it.id, it.name, Icons.Rounded.Folder, anz(it.stickers.size, "Sticker")) },
        Stickers.room(moving)?.id, onDismiss, listOf(ChoiceAction("Neues Paket …", Icons.Rounded.Add) { fresh = true })) { onPick(it) }
    else PackName("Neues Paket", "", onDismiss) { onPick(Stickers.newPack(ctx, it, moving).id) }
}

@Composable
private fun PackName(title: String, start: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var t by remember { mutableStateOf(start) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { OutlinedTextField(t, { t = it.take(60) }, label = { Text("Name") }, singleLine = true) },
        confirmButton = { DialogButtons(Act(if (start.isEmpty()) "Anlegen" else "Umbenennen", enabled = t.isNotBlank()) { onOk(t.trim()); onDismiss() }, Act("Abbrechen") { onDismiss() }) })
}

/** The finished pictures, kept small in memory. */
internal object StickerPics {
    private val cache = android.util.LruCache<String, Bitmap>(80)
    fun forget(id: String) { cache.remove(id) }
    fun get(ctx: Context, s: Sticker): Bitmap? = cache.get(s.id) ?: BitmapFactory.decodeFile(Stickers.file(ctx, s).path)?.let { CutBitmaps.scaled(it, 256) }?.also { cache.put(s.id, it) }
}

@Composable
internal fun StickerView(s: Sticker, modifier: Modifier = Modifier, large: Boolean = false) {
    val ctx = LocalContext.current
    if (large && s.moving && android.os.Build.VERSION.SDK_INT >= 28) {
        androidx.compose.ui.viewinterop.AndroidView({ c -> android.widget.ImageView(c).apply {
            runCatching { android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(Stickers.file(c, s))) }.getOrNull()?.let { setImageDrawable(it); (it as? android.graphics.drawable.Animatable)?.start() }
        } }, modifier)
        return
    }
    val b by produceState<Bitmap?>(null, s) { value = withContext(Dispatchers.IO) { StickerPics.get(ctx, s) } }
    b?.let { Image(it.asImageBitmap(), "Sticker", modifier, contentScale = ContentScale.Fit) }
}

private val WhatsAppGreen = Color(0xFF128C7E); private val TelegramBlue = Color(0xFF2A7FBF)

/** „Meine Sticker“ (picks 12A, 13A+B+C). */
@Composable
internal fun PacksPage(j: CutStudio.Job, onPhoto: (List<android.net.Uri>) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    BackHandler { CutStudio.close() }
    val photo = rememberMediaPicker(Pickers.Kind.IMAGES, 1, onPhoto)
    val clip = rememberMediaPicker(Pickers.Kind.VIDEOS, 1) { u -> scope.launch {
        val m = withContext(Dispatchers.IO) { com.multiapp.data.Gallery.mediaOf(ctx, u[0], com.multiapp.data.ToolFiles.displayName(ctx, u[0]), true) }
        VideoStudio.open(listOf(m), "sticker"); CutStudio.close()
    } }
    var menu by remember { mutableStateOf<String?>(null) }; var name by remember { mutableStateOf<StickerPack?>(null) }; var gone by remember { mutableStateOf<StickerPack?>(null) }
    var one by remember { mutableStateOf<Pair<String, Sticker>?>(null) }; var fresh by remember { mutableStateOf(false) }; var make by remember { mutableStateOf(false) }
    val wa = remember { Stickers.WHATSAPP.filter { Stickers.installed(ctx, it) } }; val tg = remember { Stickers.installed(ctx, Stickers.TELEGRAM) }
    var check by remember { mutableIntStateOf(0) }
    val there by produceState(emptySet<String>(), check, Stickers.packs.size) { value = withContext(Dispatchers.IO) { Stickers.packs.toList().filter { Stickers.inWhatsApp(ctx, it) }.map { it.id }.toSet() } }
    val send = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        check++; r.data?.getStringExtra("validation_error")?.let { toast(ctx, "WhatsApp hat das Paket nicht genommen: $it") }
    }
    fun whatsapp(p: StickerPack) {
        for (pkg in wa) try { send.launch(Stickers.toWhatsApp(ctx, p, pkg)); return } catch (_: ActivityNotFoundException) {} catch (_: SecurityException) {}
        toast(ctx, "WhatsApp konnte nicht geöffnet werden")
    }
    fun telegram(p: StickerPack) {
        j.busy = "Paket wird vorbereitet …"
        scope.launch {
            val i = withContext(Dispatchers.IO) { runCatching { Stickers.toTelegram(ctx, p) }.getOrNull() }; j.busy = null
            if (i == null || runCatching { ctx.startActivity(i) }.isFailure) toast(ctx, "Telegram konnte nicht geöffnet werden")
        }
    }
    var bin by remember { mutableStateOf(false) }
    if (bin) { AllBin(BinKind.STICKERS) { bin = false }; return }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            CutBar("Meine Sticker", { CutStudio.close() }) {
                if (binCount(BinKind.STICKERS) > 0) IconButton(onClick = { bin = true }) { Icon(Icons.Rounded.Delete, binLabel(BinKind.STICKERS)) }
                IconButton(onClick = { fresh = true }) { Icon(Icons.Rounded.Add, "Neues Paket") } }
            if (Stickers.packs.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                EmptyState(StickerIcon, CutPink, "Noch keine Sticker", "Aus einem Foto wird ein Sticker mit Rand, Text und Emoji, für WhatsApp, Telegram und jede andere App.")
            } else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 88.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Stickers.packs.forEach { p ->
                    Surface(shape = rs(22), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(anz(p.stickers.size, "Sticker") + (if (p.moving) " · bewegt" else "") + if (p.id in there) " · in WhatsApp" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Box {
                                    IconButton(onClick = { menu = p.id }) { Icon(Icons.Rounded.MoreVert, "Mehr") }
                                    DropdownMenu(menu == p.id, { menu = null }) {
                                        MenuLine("Umbenennen", Icons.Rounded.Edit) { menu = null; name = p }
                                        MenuLine("Löschen", Icons.Rounded.Delete) { menu = null; gone = p }
                                    }
                                }
                            }
                            PackGrid(p, onOpen = { one = p.id to it }) { j.pack = p.id; if (p.moving) clip() else photo() }
                            if (wa.isNotEmpty() || tg) Box(Modifier.padding(top = 10.dp)) {
                                val enough = p.stickers.size >= Stickers.LEAST
                                if (!enough && wa.isNotEmpty()) Text("WhatsApp nimmt Pakete ab 3 Stickern. Es fehlen noch ${Stickers.LEAST - p.stickers.size}.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (enough && wa.isNotEmpty()) com.multiapp.ui.ButtonRow(listOf(Act(if (p.id in there) "In WhatsApp aktualisieren" else "Zu WhatsApp hinzufügen", Icons.Rounded.Add, com.multiapp.ui.BtnLook.FILLED, color = WhatsAppGreen) { whatsapp(p) }))
                                    if (tg && p.stickers.isNotEmpty() && !p.moving && (enough || wa.isEmpty())) com.multiapp.ui.ButtonRow(listOf(Act("Zu Telegram hinzufügen", Icons.Rounded.Send, com.multiapp.ui.BtnLook.FILLED, color = TelegramBlue) { telegram(p) }))
                                }
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton({ Text("Sticker machen") }, { Icon(StickerIcon, null) }, { make = true }, Modifier.align(Alignment.BottomEnd).padding(18.dp))
    }
    if (make) ChoiceSheet("Sticker machen", listOf(Choice(0, "Aus einem Foto", Icons.Rounded.PhotoLibrary, "Motiv wird freigestellt"), Choice(1, "Aus einem Video", Icons.Rounded.Movie, "Bewegter Sticker, höchstens 10 Sekunden")), null, { make = false }) { j.pack = null; if (it == 0) photo() else clip() }
    if (fresh) PackName("Neues Paket", "", { fresh = false }) { Stickers.newPack(ctx, it, false) }
    name?.let { p -> PackName("Paket umbenennen", p.name, { name = null }) { Stickers.rename(ctx, p.id, it) } }
    gone?.let { p -> ConfirmDialog("Paket löschen?", "„${p.name}“ mit ${anz(p.stickers.size, "Sticker")} kommt für 30 Tage in den Papierkorb. Was schon in WhatsApp, Telegram oder im Album „Sticker“ ist, bleibt dort.", onDismiss = { gone = null }) {
        Stickers.removePack(ctx, p.id)?.let { bin -> Undo.show("Paket gelöscht") { com.multiapp.data.ItemTrash.find(bin)?.let { com.multiapp.data.ItemTrash.restore(ctx, it) } } }
    } }
    one?.let { (pid, s) -> StickerSheet(pid, s, onEdit = {
        one = null; j.busy = "Sticker wird geöffnet …"
        scope.launch {
            val b = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(Stickers.base(ctx, s).path) }
            j.busy = null
            if (b == null) toast(ctx, "Dieser Sticker kann nicht mehr geändert werden") else { j.draft = StickerDraft(b, s, pid); j.step = CutStudio.Step.STICKER }
        }
    }) { one = null } }
}

@Composable
private fun PackGrid(p: StickerPack, onOpen: (Sticker) -> Unit, onAdd: () -> Unit) {
    val ctx = LocalContext.current; val cs = MaterialTheme.colorScheme
    val drag = remember(p.id) { CellDrag<Sticker>() }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        val side = (maxWidth - 24.dp) / 4
        val cells: List<Sticker?> = drag.view(p.stickers) + (if (p.stickers.size < Stickers.MOST) listOf<Sticker?>(null) else emptyList<Sticker?>())
        Column(Modifier.cellDrag(drag, p.stickers, 4, side, 8.dp, { _, _ -> true }) { s, order -> Stickers.move(ctx, p.id, p.stickers.indexOfFirst { it.id == s.id }, order.indexOfFirst { it.id == s.id }) }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            cells.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { s ->
                        if (s == null) Box(Modifier.size(side).clip(rs(14)).border(1.5.dp, cs.outline, rs(14)).clickable(onClick = onAdd), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Sticker dazu", tint = cs.onSurfaceVariant) }
                        else Box(Modifier.size(side).clip(rs(14)).background(if (drag.item?.id == s.id) cs.secondaryContainer else cs.surfaceContainerHighest).clickable { onOpen(s) }.padding(5.dp)) { StickerView(s, Modifier.fillMaxSize()) }
                    }
                }
            }
        }
    }
}

/** One sticker: share, copy, change (pick 13C). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StickerSheet(packId: String, s0: Sticker, onEdit: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val s = Stickers.pack(packId)?.stickers?.firstOrNull { it.id == s0.id } ?: s0
    var emoji by remember { mutableStateOf<String?>(null) }; var gone by remember { mutableStateOf(false) }; var to by remember { mutableStateOf(false) }
    AppSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            StickerView(s, Modifier.size(170.dp), large = true)
            Spacer(Modifier.height(10.dp))
            SymbolRow(listOfNotNull(
                Act("Teilen", Icons.Rounded.Share) { scope.launch { val u = withContext(Dispatchers.IO) { Stickers.shareUri(ctx, s) }; CutOut.share(ctx, u, "image/webp") } },
                Act("Kopieren", Icons.Rounded.ContentCopy) { scope.launch { val u = withContext(Dispatchers.IO) { Stickers.shareUri(ctx, s, png = !s.moving) }; CutOut.copy(ctx, u) } },
                if (!s.moving) Act("Bearbeiten", Icons.Rounded.Edit) { onEdit() } else null))
            SymbolRow(listOf(
                Act("Emoji", Icons.Rounded.Mood) { emoji = s.emoji },
                Act("Verschieben", Icons.Rounded.SwapHoriz) { to = true },
                Act("Löschen", Icons.Rounded.Delete, color = MaterialTheme.colorScheme.error) { gone = true }))
        }
    }
    emoji?.let { e -> AlertDialog(onDismissRequest = { emoji = null }, title = { Text("Emoji zum Sticker") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("Danach findet der Messenger den Sticker. Höchstens drei."); OutlinedTextField(e, { emoji = it.take(40) }, singleLine = true) } },
        confirmButton = { DialogButtons(Act("Übernehmen") { Stickers.setEmoji(ctx, packId, s, Stickers.split(e).take(3).joinToString("")); emoji = null }, Act("Abbrechen") { emoji = null }) }) }
    if (gone) ConfirmDialog("Sticker löschen?", "Er verschwindet aus dem Paket und bleibt 30 Tage im Papierkorb. Die Kopie im Album „Sticker“ bleibt.", onDismiss = { gone = false }) {
        Stickers.remove(ctx, packId, s)?.let { bin -> Undo.show("Sticker gelöscht") { com.multiapp.data.ItemTrash.find(bin)?.let { com.multiapp.data.ItemTrash.restore(ctx, it) } } }
        onDismiss()
    }
    if (to) PackSheet(s.moving, { to = false }) { p -> if (p != packId) Stickers.shift(ctx, packId, p, s); onDismiss() }
}

/** Choose one of the own stickers, for notes and drawings (pick 19B). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerPick(onDismiss: () -> Unit, canMake: Boolean = true, onPick: (Sticker) -> Unit) {
    val ctx = LocalContext.current
    remember { Stickers.load(ctx); true }
    val all = Stickers.packs.flatMap { it.stickers }
    AppSheet(onDismissRequest = onDismiss) {
        Text("Sticker einfügen", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp))
        if (all.isEmpty()) Column(Modifier.fillMaxWidth().padding(20.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (canMake) "Noch keine Sticker. Mach dir den ersten aus einem Foto." else "Noch keine Sticker. Den ersten machst du unter Werkzeuge › Freistellen.")
            if (canMake) com.multiapp.ui.ButtonRow(listOf(Act("Sticker machen", StickerIcon) { onDismiss(); CutStudio.open(CutStudio.Kind.PACKS) }))
        } else LazyVerticalGrid(GridCells.Fixed(5), Modifier.fillMaxWidth().heightIn(max = 420.dp).padding(12.dp).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(all, key = { it.id }) { s -> Box(Modifier.aspectRatio(1f).clip(rs(12)).clickable { onPick(s); onDismiss() }.padding(4.dp)) { StickerView(s, Modifier.fillMaxSize()) } }
        }
    }
}
