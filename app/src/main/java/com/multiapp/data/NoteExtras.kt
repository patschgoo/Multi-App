package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

/**
 * Notes extras (features 6, 8): the formatting mode and the text read from note photos.
 * Kept in filesDir/notes_extra.json (part of the Sicherung). Everything here works offline:
 * the text is read on the phone by ML Kit (the scanner's text recognition).
 *
 * Photos of locked notes are never read in the background, and their text is never kept here.
 */
object NoteExtras {
    const val FILE = "notes_extra.json"
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "notes-extra").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }

    /** 0 = „Beim Schreiben formatieren“ (Markdown, ★ default), 1 = „Volle Formatierung“ (+ unterstrichen, Farben, Größen) */
    var format by mutableIntStateOf(0)
        private set
    /** read the text in note photos so the search finds it (8A ★ on); off = photos stay pictures (8 Today) */
    var photoText by mutableStateOf(true)
        private set
    /** photo file name → recognised text ("" = nothing found) */
    private val texts = HashMap<String, String>()
    /** bumped whenever [texts] changes (so the search recomputes) */
    var version by mutableIntStateOf(0)
        private set

    private var file: File? = null
    private var stamp = 0L

    @Synchronized
    fun load(ctx: Context) {
        val f = File(ctx.filesDir, FILE)
        // a restored backup writes the file again: read it again then
        if (file != null && f.lastModified() == stamp) return
        file = f
        stamp = f.lastModified()
        texts.clear()
        val o = runCatching { JSONObject(f.readText()) }.getOrNull() ?: JSONObject()
        format = o.optInt("format", 0).coerceIn(0, 1)
        photoText = o.optBoolean("photoText", true)
        o.optJSONObject("texts")?.let { t -> t.keys().forEach { k -> texts[k] = t.optString(k) } }
        version++
    }

    @Synchronized
    private fun save() {
        val f = file ?: return
        val t = JSONObject(); texts.forEach { (k, v) -> t.put(k, v) }
        val o = JSONObject().put("format", format).put("photoText", photoText).put("texts", t)
        runCatching { SafeFile.write(f, o.toString().toByteArray()) }
        stamp = f.lastModified()
    }

    fun setFormat(ctx: Context, v: Int) { load(ctx); format = v; save() }
    fun setPhotoText(ctx: Context, v: Boolean) { load(ctx); photoText = v; save(); if (v) indexAll(ctx) }

    /** The text found in this note photo, or null (not read yet, or the note is locked). */
    fun textOf(path: String): String? = synchronized(this) { texts[File(path).name] }

    /** All recognised text of a note's photos, for the search. */
    fun textOf(n: Note): String = if (n.locked || !photoText) "" else n.photos.mapNotNull { textOf(it) }.joinToString(" ")

    /** Reads the text of one photo now (for „Text übernehmen“). Not on the main thread. */
    fun read(ctx: Context, n: Note, path: String): String? {
        load(ctx)
        val bmp: Bitmap = NotePhotos.load(n.id, path, 2560) ?: return null
        val text = runCatching { com.multiapp.data.scan.Ocr.read(bmp).text }.getOrNull()
        bmp.recycle()
        if (text != null && !n.locked) synchronized(this) { texts[File(path).name] = text.trim(); save() }
        if (text != null) version++
        return text?.trim()
    }

    /** Reads the photos of all open notes that were not read yet, one after the other, in the background. */
    fun indexAll(ctx: Context) {
        val app = ctx.applicationContext
        io.execute {
            runCatching {
                load(app)
                if (!photoText) return@runCatching
                var changed = false
                val names = HashSet<String>()
                Store.notes.filter { !it.locked && it.drawing == null }.forEach { n ->
                    n.photos.forEach { p ->
                        val name = File(p).name
                        names += name
                        if (synchronized(this) { texts.containsKey(name) }) return@forEach
                        val bmp = NotePhotos.load(n.id, p, 1800) ?: return@forEach
                        val t = runCatching { com.multiapp.data.scan.Ocr.read(bmp).text.trim() }.getOrNull()
                        bmp.recycle()
                        if (t != null) { synchronized(this) { texts[name] = t }; changed = true }
                    }
                }
                // photos that are gone (or now locked) lose their text
                synchronized(this) { if (texts.keys.retainAll(names)) changed = true }
                if (changed) { save(); version++ }
            }
        }
    }
}
