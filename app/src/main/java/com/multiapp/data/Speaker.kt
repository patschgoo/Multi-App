package com.multiapp.data

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * Reading aloud with the phone's own speech engine (Text-to-Speech), German, offline voices only.
 * One engine for the whole app, started once. A text is read sentence by sentence, so the player can
 * pause, go to the previous or next sentence and show (or highlight) the current one. Long texts keep
 * reading with the screen off: [ReadService] holds a notification with lock-screen controls (media session).
 */
object Speaker {
    /** One spoken piece: its text and its place in the source text ([start] = -1: not part of it, e.g. the title). */
    data class Piece(val text: String, val start: Int, val end: Int)

    // ---- player state, shown by the player bar ----
    var title by mutableStateOf("")
        private set
    /** What is read, e.g. "note:12", "file:/path", "help:notes", "day", "select": for highlighting at the source */
    var source by mutableStateOf<String?>(null)
        private set
    var pieces by mutableStateOf<List<Piece>>(emptyList())
        private set
    var index by mutableIntStateOf(0)
        private set
    var playing by mutableStateOf(false)
        private set
    /** A text is loaded in the player (playing or paused). */
    val active: Boolean get() = pieces.isNotEmpty()
    val current: Piece? get() = pieces.getOrNull(index)

    /** Place of the sentence being read in the text of [src], or null when something else is read. */
    fun highlight(src: String): IntRange? {
        if (source != src) return null
        val p = current ?: return null
        return if (p.start < 0) null else p.start until p.end
    }

    // ---- engine ----
    private lateinit var app: Context
    private var tts: TextToSpeech? = null
    private var ready = false
    private val waiting = mutableListOf<(Boolean) -> Unit>()
    private val main = Handler(Looper.getMainLooper())
    /** id of the utterance whose end moves the player on; older ones (stopped, skipped) are ignored */
    private var currentId: String? = null
    private var sayId: String? = null
    private var sayDone: (() -> Unit)? = null
    private var seq = 0
    private var serviceOn = false
    /** what comes after the last sentence (the book reader: the next chapter); null = stop */
    private var onEnd: (() -> Unit)? = null

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(id: String?) {}
        override fun onDone(id: String?) { main.post { finished(id) } }
        @Deprecated("Deprecated in Java")
        override fun onError(id: String?) { main.post { finished(id) } }
        override fun onError(id: String?, errorCode: Int) { main.post { finished(id) } }
    }

    private fun finished(id: String?) {
        if (id != null && id == sayId) {
            sayId = null; abandonFocus()
            sayDone?.let { sayDone = null; it() }
            return
        }
        if (id == null || id != currentId || !playing) return
        if (index < pieces.lastIndex) { index++; speakCurrent() }
        else onEnd?.let { e -> onEnd = null; e() } ?: stop()
    }

    /** Starts the engine once; [then] gets false when there is no speech engine or no German voice. */
    fun init(ctx: Context, then: (Boolean) -> Unit) {
        app = ctx.applicationContext
        if (ready && tts != null) { then(germanOk()); return }
        waiting += then
        if (tts != null) return
        tts = runCatching { TextToSpeech(app) { status -> main.post { onInit(status) } } }.getOrNull()
        if (tts == null) onInit(TextToSpeech.ERROR)
    }

    private fun onInit(status: Int) {
        val t = tts
        val ok = status == TextToSpeech.SUCCESS && t != null
        if (ok) {
            ready = true
            t!!.setOnUtteranceProgressListener(listener)
            t.setAudioAttributes(attrs)
            applyVoice()
        } else {
            runCatching { tts?.shutdown() }; tts = null; ready = false
        }
        val w = waiting.toList(); waiting.clear()
        w.forEach { it(ok && germanOk()) }
    }

    /** Voices in the language of the app that work without internet, best first (Germany before Austria/Switzerland). */
    fun germanVoices(): List<android.speech.tts.Voice> {
        val t = tts ?: return emptyList()
        return runCatching { t.voices }.getOrNull().orEmpty()
            .filter { it.locale.language == Tr.speech.language && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
            .sortedWith(compareBy<android.speech.tts.Voice>({ it.locale.country != Tr.speech.country }, { -it.quality }, { it.name }))
    }

    /** Is a voice for the language of the app installed and usable offline? */
    fun germanOk(): Boolean {
        val t = tts ?: return false
        val lang = runCatching { t.isLanguageAvailable(Tr.speech) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
        if (lang < TextToSpeech.LANG_AVAILABLE) return false
        // engines that list no voices at all: the language check has to do
        if (runCatching { t.voices }.getOrNull().isNullOrEmpty()) return true
        return germanVoices().isNotEmpty()
    }

    /** Voice and speed from Einstellungen › Sprache und Vorlesen. */
    fun applyVoice() {
        val t = tts ?: return
        runCatching { t.setSpeechRate(Voice.rate) }
        val offline = germanVoices()
        val chosen = offline.firstOrNull { it.name == Voice.voiceName }
        if (chosen != null) { runCatching { t.setVoice(chosen) }; return }
        runCatching { t.setLanguage(Tr.speech) }
        // the engine's default voice may need the internet: take an offline one instead
        val cur = runCatching { t.voice }.getOrNull()
        if (cur == null || cur.isNetworkConnectionRequired || cur.locale.language != Tr.speech.language) offline.firstOrNull()?.let { v -> runCatching { t.setVoice(v) } }
    }

    // ---- audio focus: music pauses, calls and navigation prompts pause the reading ----
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private var focus: AudioFocusRequest? = null
    private var resumeOnGain = false
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> { resumeOnGain = false; if (playing) pause() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> if (playing) { resumeOnGain = true; pause() }
            AudioManager.AUDIOFOCUS_GAIN -> if (resumeOnGain) { resumeOnGain = false; resume() }
        }
    }

    private fun requestFocus(kind: Int): Boolean {
        val am = app.getSystemService(AudioManager::class.java) ?: return true
        abandonFocus()
        val r = AudioFocusRequest.Builder(kind).setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(focusListener, main).setWillPauseWhenDucked(true).build()
        focus = r
        return am.requestAudioFocus(r) != AudioManager.AUDIOFOCUS_REQUEST_FAILED
    }

    private fun abandonFocus() {
        val f = focus ?: return
        focus = null
        if (::app.isInitialized) runCatching { app.getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(f) }
    }

    /** headphones unplugged or Bluetooth gone: pause instead of reading out loud */
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { if (i.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY && playing) pause() }
    }
    private var noisyOn = false
    private fun setNoisy(on: Boolean) {
        if (on == noisyOn || !::app.isInitialized) return
        noisyOn = on
        runCatching {
            if (on) ContextCompat.registerReceiver(app, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
            else app.unregisterReceiver(noisy)
        }
    }

    // ---- reading with the player ----
    /**
     * Reads [text] sentence by sentence with the player. [intro] (e.g. a note's title) is read first and is not
     * part of the highlight. [title] is shown in the player and on the lock screen, so it must not give away
     * locked content. [screenOff]: keep reading with the screen off (notification with controls);
     * [fromService]: called by [ReadService] itself, which is already in the foreground.
     * [startAt]: begin with the sentence at this place of [text]. [onEnd]: runs after the last sentence instead of
     * stopping (the book reader reads on with the next chapter and calls [read] again, the notification stays).
     */
    fun read(ctx: Context, text: String, title: String, source: String? = null, intro: String? = null,
             screenOff: Boolean = true, fromService: Boolean = false, startAt: Int = 0, onEnd: (() -> Unit)? = null) {
        app = ctx.applicationContext
        val list = buildList {
            intro?.takeIf { it.isNotBlank() }?.let { i -> ReadText.split(i).forEach { add(Piece(i.substring(it.start, it.end), -1, -1)) } }
            ReadText.split(text).forEach { add(Piece(text.substring(it.start, it.end), it.start, it.end)) }
        }
        // the next chapter of a book while the notification is up: keep it, don't start it again
        val chained = !fromService && serviceOn && active && this.onEnd == null && onEnd != null && source != null && source == this.source
        if (list.isEmpty()) {
            if (onEnd != null) { stop(keepService = chained); this.onEnd = null; onEnd(); return }
            com.multiapp.ui.toast(app, "Nichts zum Vorlesen"); return
        }
        stop(keepService = fromService || chained)
        this.title = title.ifBlank { "Vorlesen" }
        this.source = source
        this.onEnd = onEnd
        pieces = list
        index = if (startAt > 0) list.indexOfFirst { it.start >= 0 && it.end > startAt }.coerceAtLeast(0) else 0
        playing = true
        // music from Dateien pauses (it does not start again by itself)
        if (Music.playing) Music.toggle()
        if (screenOff) {
            ensureSession()
            if (fromService || chained) serviceOn = true
            else serviceOn = runCatching { app.startForegroundService(Intent(app, ReadService::class.java)); true }.getOrDefault(false)
        }
        val myPieces = list
        init(app) { ok ->
            if (pieces !== myPieces) return@init
            if (!ok) { stop(); com.multiapp.ui.toast(app, noVoiceText); return@init }
            if (!requestFocus(AudioManager.AUDIOFOCUS_GAIN)) { playing = false; refresh(); return@init }
            setNoisy(true)
            speakCurrent()
        }
    }

    const val noVoiceText = "Keine deutsche Stimme auf dem Gerät. Einstellungen › Sprache und Vorlesen"

    private fun speakCurrent() {
        val t = tts ?: return
        val p = current ?: return stop()
        val id = "r${++seq}"
        currentId = id
        playing = true
        runCatching { t.setSpeechRate(Voice.rate) }
        t.speak(p.text, TextToSpeech.QUEUE_FLUSH, null, id)
        refresh()
    }

    fun pause() {
        if (!active) return
        playing = false
        currentId = null
        runCatching { tts?.stop() }
        setNoisy(false)
        refresh()
    }

    fun resume() {
        if (!active || !ready) return
        resumeOnGain = false
        if (!requestFocus(AudioManager.AUDIOFOCUS_GAIN)) return
        if (Music.playing) Music.toggle()
        setNoisy(true)
        speakCurrent()
    }

    fun toggle() { if (playing) pause() else resume() }

    fun next() {
        if (index >= pieces.lastIndex) return
        index++
        if (playing) speakCurrent() else refresh()
    }

    fun previous() {
        if (!active) return
        index = (index - 1).coerceAtLeast(0)
        if (playing) speakCurrent() else refresh()
    }

    /** Speed from the player: stored like the slider in Einstellungen; the next sentence uses it. */
    fun setRate(ctx: Context, r: Float) {
        Voice.set(ctx) { rate = r.coerceIn(0.5f, 2.0f) }
        runCatching { tts?.setSpeechRate(Voice.rate) }
        if (playing) speakCurrent()
    }

    fun stop(keepService: Boolean = false) {
        currentId = null
        onEnd = null
        pieces = emptyList(); index = 0; playing = false; source = null; resumeOnGain = false
        if (sayId == null) runCatching { tts?.stop() }
        setNoisy(false)
        if (sayId == null) abandonFocus()
        session?.let { runCatching { it.isActive = false; it.release() } }; session = null
        if (serviceOn && !keepService && ::app.isInitialized) runCatching { app.stopService(Intent(app, ReadService::class.java)) }
        if (!keepService) serviceOn = false
    }

    // ---- short texts without the player (Rechner result, „Probe hören“, reminders) ----
    /** Says [text] once; the player pauses meanwhile. [onDone] runs when it is over or could not be said. */
    fun say(ctx: Context, text: String, silentFail: Boolean = false, onDone: (() -> Unit)? = null) {
        app = ctx.applicationContext
        if (text.isBlank()) { onDone?.invoke(); return }
        if (playing) pause()
        init(app) { ok ->
            if (!ok) { if (!silentFail) com.multiapp.ui.toast(app, noVoiceText); onDone?.invoke(); return@init }
            val t = tts ?: run { onDone?.invoke(); return@init }
            sayDone?.invoke()
            sayDone = onDone
            val id = "s${++seq}"
            sayId = id
            requestFocus(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            runCatching { t.setSpeechRate(Voice.rate) }
            if (t.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) finished(id)
        }
    }

    /** Is the phone on silent, vibrate or Nicht stören? (then nothing is said by itself) */
    fun quiet(ctx: Context): Boolean {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return true
        if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return true
        if (am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION || am.mode == AudioManager.MODE_RINGTONE) return true
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
        val f = nm.currentInterruptionFilter
        return f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
    }

    /** Headphones or a headset connected (wired, USB or Bluetooth)? */
    fun headphones(ctx: Context): Boolean {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return false
        val kinds = mutableSetOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
        if (Build.VERSION.SDK_INT >= 31) kinds += AudioDeviceInfo.TYPE_BLE_HEADSET
        return runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in kinds } }.getOrDefault(false)
    }

    /**
     * „Erinnerungen ansagen“: says [text] when a reminder rings, if switched on, never on silent, vibrate or Nicht stören,
     * and with „Nur mit Kopfhörern“ only when headphones are connected. Not while the player reads.
     * [done] always runs (the receiver ends its work there).
     */
    fun announce(ctx: Context, text: String, done: () -> Unit) {
        Voice.load(ctx)
        if (!Voice.announce || quiet(ctx) || (Voice.announceMode == 0 && !headphones(ctx)) || playing) { done(); return }
        var over = false
        val finish = { if (!over) { over = true; done() } }
        // after the notification sound; at most about 9 seconds (a receiver may not take longer)
        main.postDelayed({ say(ctx, text, silentFail = true) { finish() } }, 1500)
        main.postDelayed({ finish() }, 9000)
    }

    // ---- lock screen and headset buttons ----
    var session: MediaSessionCompat? = null
        private set

    private fun ensureSession(): MediaSessionCompat = session ?: MediaSessionCompat(app, "Multi-App Vorlesen").apply {
        setCallback(object : MediaSessionCompat.Callback() {
            override fun onPlay() { resume() }
            override fun onPause() { pause() }
            override fun onSkipToNext() { next() }
            override fun onSkipToPrevious() { previous() }
            override fun onStop() { stop() }
        })
        isActive = true
    }.also { session = it }

    private fun refresh() {
        session?.let { s ->
            s.setMetadata(MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, "Satz ${index + 1} von ${pieces.size}")
                .putLong(MediaMetadataCompat.METADATA_KEY_NUM_TRACKS, pieces.size.toLong())
                .putLong(MediaMetadataCompat.METADATA_KEY_TRACK_NUMBER, (index + 1).toLong()).build())
            s.setPlaybackState(PlaybackStateCompat.Builder()
                .setActions(PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_PLAY_PAUSE or
                    PlaybackStateCompat.ACTION_SKIP_TO_NEXT or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or PlaybackStateCompat.ACTION_STOP)
                .setState(if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED, PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, 1f).build())
        }
        if (serviceOn && ::app.isInitialized) ReadService.update(app)
    }

    // ---- „Vorlesen“ in other apps' text menus ----
    /** Turns the „Vorlesen“ entry in the text menus (ACTION_PROCESS_TEXT) on or off with the setting. */
    fun syncSelectRead(ctx: Context) {
        val c = ComponentName(ctx, com.multiapp.ReadTextActivity::class.java)
        runCatching {
            // "default" is the manifest's android:enabled="false"
            val on = ctx.packageManager.getComponentEnabledSetting(c) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            if (on != Voice.selectRead) ctx.packageManager.setComponentEnabledSetting(c,
                if (Voice.selectRead) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP)
        }
    }
}
