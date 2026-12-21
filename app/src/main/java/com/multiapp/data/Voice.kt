package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/**
 * Settings for speaking to the app and having it read aloud (Einstellungen › Sprache und Vorlesen).
 * Everything is off until the person switches it on, and everything stays on the phone:
 * speech recognition only on the device, reading aloud with the phone's own speech engine.
 */
object Voice {
    private const val PREFS = "voice"

    // ---- speaking ----
    /** Mic button in the Aufgabe sheet, Termin title and the search fields */
    var micFields by mutableStateOf(false)
    /** „Sprechen“ at the top of the + menu */
    var speakAdd by mutableStateOf(false)
    /** Quick-settings tile „Sprechen“ (the tile itself is always listed by Android; it says when this is off) */
    var speakTile by mutableStateOf(false)
    /** Hold + on the start page, speak, let go: the app decides (Termin with a time, else Aufgabe), with „Rückgängig“ */
    var holdPlus by mutableStateOf(false)
    /** „Diktieren“ in the note editor: keeps listening until stopped; spoken „Punkt“, „Komma“ … become characters */
    var dictate by mutableStateOf(false)
    /** Punctuation added automatically where the speech engine supports it (Android 13+) */
    var autoPunct by mutableStateOf(false)
    /** Record a voice memo into a note, with the recognised text underneath */
    var voiceMemo by mutableStateOf(false)
    /** Mic in the Rechner top bar: a spoken calculation becomes the expression */
    var calcMic by mutableStateOf(false)

    // ---- reading aloud ----
    /** „Vorlesen“ in notes, text files, scanned text and help, with a player that keeps reading with the screen off */
    var readAloud by mutableStateOf(false)
    /** 🔊 on the Heute card */
    var dayButton by mutableStateOf(false)
    /** Small 🔊 action in the morning „Plane deinen Tag“ notification */
    var dayNotif by mutableStateOf(false)
    /** Read the day by itself at the first opening of the app each morning */
    var dayAuto by mutableStateOf(false)
    /** 🔊 next to the Rechner result */
    var calcSpeak by mutableStateOf(false)
    /** Say the title when a reminder rings (never on silent / Nicht stören) */
    var announce by mutableStateOf(false)
    /** 0 = only with headphones, 1 = always */
    var announceMode by mutableIntStateOf(0)
    /** „Vorlesen“ in the text menu, inside Multi-App and in other apps */
    var selectRead by mutableStateOf(false)

    // ---- voice ----
    /** Name of the chosen TTS voice ("" = the engine's default German voice) */
    var voiceName by mutableStateOf("")
    /** Speech rate, 1.0 = normal */
    var rate by mutableFloatStateOf(1.0f)
    /** Recognition only on the phone; true by default and kept true unless the person turns it off on purpose */
    var onDeviceOnly by mutableStateOf(true)

    /** Is any speaking feature on? (then the offline check matters) */
    val anySpeaking get() = micFields || speakAdd || speakTile || holdPlus || dictate || voiceMemo || calcMic
    val anyReading get() = readAloud || dayButton || dayNotif || dayAuto || calcSpeak || announce || selectRead

    private var loaded = false

    @Synchronized fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val t = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("json", null) ?: return
        runCatching { fromJson(JSONObject(t)) }
    }

    fun save(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("json", toJson().toString()).apply()
    }

    /** Change a setting and store it: Voice.set(ctx) { dictate = true } */
    fun set(ctx: Context, change: Voice.() -> Unit) { change(); save(ctx) }

    fun toJson(): JSONObject = JSONObject()
        .put("micFields", micFields).put("speakAdd", speakAdd).put("speakTile", speakTile).put("holdPlus", holdPlus)
        .put("dictate", dictate).put("autoPunct", autoPunct).put("voiceMemo", voiceMemo).put("calcMic", calcMic)
        .put("readAloud", readAloud).put("dayButton", dayButton).put("dayNotif", dayNotif).put("dayAuto", dayAuto)
        .put("calcSpeak", calcSpeak).put("announce", announce).put("announceMode", announceMode).put("selectRead", selectRead)
        .put("voiceName", voiceName).put("rate", rate.toDouble()).put("onDeviceOnly", onDeviceOnly)

    fun fromJson(o: JSONObject) {
        micFields = o.optBoolean("micFields"); speakAdd = o.optBoolean("speakAdd"); speakTile = o.optBoolean("speakTile")
        holdPlus = o.optBoolean("holdPlus"); dictate = o.optBoolean("dictate"); autoPunct = o.optBoolean("autoPunct")
        voiceMemo = o.optBoolean("voiceMemo"); calcMic = o.optBoolean("calcMic"); readAloud = o.optBoolean("readAloud")
        dayButton = o.optBoolean("dayButton"); dayNotif = o.optBoolean("dayNotif"); dayAuto = o.optBoolean("dayAuto")
        calcSpeak = o.optBoolean("calcSpeak"); announce = o.optBoolean("announce"); announceMode = o.optInt("announceMode", 0)
        selectRead = o.optBoolean("selectRead"); voiceName = o.optString("voiceName", "")
        rate = o.optDouble("rate", 1.0).toFloat().coerceIn(0.5f, 2.0f); onDeviceOnly = o.optBoolean("onDeviceOnly", true)
    }
}
