package com.multiapp.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import java.io.File
import java.io.FileOutputStream

/**
 * Speaking to the app: speech recognition on the phone in the language of the app.
 *
 * Android 12+: the on-device recogniser ([SpeechRecognizer.createOnDeviceSpeechRecognizer]) when it exists.
 * Otherwise the phone's normal recogniser with [RecognizerIntent.EXTRA_PREFER_OFFLINE]; when „Nur auf dem Gerät“
 * ([Voice.onDeviceOnly]) is on and Android 12+ has no on-device recogniser, nothing is started (the mic explains why).
 * All calls on the main thread.
 */
object SpeechIn {
    val LANG: String get() = Tr.speech.toLanguageTag()

    /** Result of the last check whether the language is installed for on-device recognition (Android 13+); null = not known. */
    @Volatile var germanInstalled: Boolean? = null
        private set

    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Android 12+ and the phone has an on-device recogniser. */
    fun hasOnDeviceRecognizer(ctx: Context): Boolean =
        Build.VERSION.SDK_INT >= 31 && runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx) }.getOrDefault(false)

    /**
     * Can German speech be recognised on the phone, without internet? Android 12+: there is an on-device
     * recogniser and German was not found missing ([checkGerman] on Android 13+). Android 10–11 cannot tell
     * before trying: true when a recogniser exists (it is asked to stay offline).
     */
    fun offlineAvailable(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 31) hasOnDeviceRecognizer(ctx) && germanInstalled != false
        else runCatching { SpeechRecognizer.isRecognitionAvailable(ctx) }.getOrDefault(false)

    /** Can the mic be used now? With „Nur auf dem Gerät“ only when [offlineAvailable]. */
    fun usable(ctx: Context): Boolean =
        if (Voice.onDeviceOnly) offlineAvailable(ctx)
        else offlineAvailable(ctx) || runCatching { SpeechRecognizer.isRecognitionAvailable(ctx) }.getOrDefault(false)

    /** Short text for the mic when it can't be used. */
    fun unusableText(ctx: Context): String = when {
        !Voice.onDeviceOnly -> "Auf diesem Handy ist keine Spracherkennung installiert."
        Build.VERSION.SDK_INT >= 31 && hasOnDeviceRecognizer(ctx) ->
            "Deutsch ist für die Spracherkennung auf dem Gerät noch nicht installiert. Laden kannst du es unter Einstellungen › Sprache und Vorlesen (einmal mit Internet)."
        else -> "Dieses Handy hat keine Spracherkennung, die ohne Internet arbeitet. Weil „Nur auf dem Gerät“ eingeschaltet ist, bleibt das Mikrofon aus (Einstellungen › Sprache und Vorlesen)."
    }

    /**
     * Android 13+: asks the on-device recogniser whether the language is installed. [done] runs on the main thread with
     * true/false, or null when it can't be told (older Android, no on-device recogniser).
     */
    fun checkGerman(ctx: Context, done: (Boolean?) -> Unit) {
        if (Build.VERSION.SDK_INT < 33 || !hasOnDeviceRecognizer(ctx)) { done(null); return }
        val r = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) }.getOrNull() ?: run { done(null); return }
        var answered = false
        fun answer(v: Boolean?) {
            if (answered) return
            answered = true
            if (v != null) germanInstalled = v
            runCatching { r.destroy() }
            done(v)
        }
        runCatching {
            r.checkRecognitionSupport(intent(ctx, partial = false, punct = false), ContextCompat.getMainExecutor(ctx),
                object : android.speech.RecognitionSupportCallback {
                    override fun onSupportResult(s: android.speech.RecognitionSupport) {
                        answer(s.installedOnDeviceLanguages.any { it.lowercase().startsWith(Tr.speech.language) })
                    }
                    override fun onError(error: Int) { answer(null) }
                })
        }.onFailure { answer(null) }
        Handler(Looper.getMainLooper()).postDelayed({ answer(null) }, 5000)
    }

    fun intent(ctx: Context, partial: Boolean, punct: Boolean, continuous: Boolean = false): Intent {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANG)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, partial)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
        if (continuous) i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        if (punct && Build.VERSION.SDK_INT >= 33)
            i.putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
        return i
    }

    /** True when automatic punctuation is asked for and this Android can do it. */
    fun autoPunctActive(): Boolean = Voice.autoPunct && Build.VERSION.SDK_INT >= 33

    /** The recogniser to use, or null when none may be used. Sets [Session.offline]. */
    private fun create(ctx: Context): Pair<SpeechRecognizer, Boolean>? = runCatching {
        when {
            Build.VERSION.SDK_INT >= 31 && hasOnDeviceRecognizer(ctx) && (germanInstalled != false || Voice.onDeviceOnly) ->
                SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) to true
            Build.VERSION.SDK_INT >= 31 && Voice.onDeviceOnly -> null
            SpeechRecognizer.isRecognitionAvailable(ctx) -> SpeechRecognizer.createSpeechRecognizer(ctx) to Voice.onDeviceOnly
            else -> null
        }
    }.getOrNull()

    fun errorText(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Nichts verstanden. Bitte noch einmal sprechen."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
            "Deutsch ist für die Spracherkennung ohne Internet nicht installiert (Einstellungen › Sprache und Vorlesen)."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Kein Zugriff auf das Mikrofon."
        SpeechRecognizer.ERROR_AUDIO -> "Das Mikrofon ist gerade nicht verfügbar."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Die Spracherkennung ist gerade beschäftigt. Bitte gleich noch einmal."
        12, 13 -> "Deutsch ist für die Spracherkennung auf dem Gerät nicht installiert (Einstellungen › Sprache und Vorlesen)."
        else -> "Spracherkennung nicht möglich (Fehler $code)."
    }

    class Callbacks(
        /** text recognised so far for the current piece (grey, may still change) */
        val onPartial: (String) -> Unit = {},
        /** a finished piece */
        val onFinal: (String) -> Unit = {},
        /** true while listening; false once at the end (after the last [onFinal]) */
        val onListening: (Boolean) -> Unit = {},
        val onError: (String) -> Unit = {},
        /** loudness 0..1 */
        val onLevel: (Float) -> Unit = {},
    )

    private var active: Session? = null

    /** Starts listening. [continuous]: keeps listening after each piece until [Session.stop] (dictation). */
    fun start(ctx: Context, continuous: Boolean, punct: Boolean, cb: Callbacks): Session? {
        active?.cancel()
        val (rec, offline) = create(ctx) ?: run { cb.onError(unusableText(ctx)); return null }
        return Session(ctx.applicationContext, rec, offline, continuous, punct, cb).also { active = it; it.begin() }
    }

    class Session internal constructor(
        private val ctx: Context, private var rec: SpeechRecognizer?, val offline: Boolean,
        private val continuous: Boolean, private val punct: Boolean, private val cb: Callbacks,
    ) {
        private val main = Handler(Looper.getMainLooper())
        /** false after [stop]/[cancel]: no new round is started */
        private var running = true
        private var ended = false
        var listening = false; private set

        internal fun begin() {
            rec?.setRecognitionListener(listener)
            listen()
        }

        private fun listen() {
            val r = rec ?: return
            runCatching { r.startListening(intent(ctx, partial = true, punct = punct, continuous = continuous)) }
                .onFailure { cb.onError(errorText(-1)); finish() }
        }

        /** Stops listening; what was said so far still arrives as [Callbacks.onFinal]. */
        fun stop() {
            if (ended) return
            running = false
            runCatching { rec?.stopListening() }
            // some recognisers say nothing more after a stop: end anyway
            main.postDelayed({ finish() }, 4000)
        }

        /** Stops at once, nothing more is delivered. */
        fun cancel() {
            if (ended) return
            running = false
            runCatching { rec?.cancel() }
            finish()
        }

        private fun finish() {
            if (ended) return
            ended = true
            main.removeCallbacksAndMessages(null)
            runCatching { rec?.destroy() }
            rec = null
            if (active === this) active = null
            listening = false
            cb.onListening(false)
        }

        private fun text(b: Bundle?): String =
            b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()

        private val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (ended) return
                if (!listening) { listening = true; cb.onListening(true) }
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { if (!ended) cb.onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f)) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {
                if (ended) return
                val t = text(partialResults)
                if (t.isNotEmpty()) cb.onPartial(t)
            }
            override fun onResults(results: Bundle?) {
                if (ended) return
                val t = text(results)
                cb.onPartial("")
                if (t.isNotEmpty()) cb.onFinal(t)
                if (continuous && running) main.post { if (!ended) listen() } else finish()
            }
            override fun onError(error: Int) {
                if (ended) return
                if (error == 12 || error == 13) germanInstalled = false
                cb.onPartial("")
                val quiet = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                when {
                    !running -> finish()
                    continuous && quiet -> main.post { if (!ended) listen() }
                    continuous && error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> main.postDelayed({ if (!ended) listen() }, 400)
                    else -> { cb.onError(errorText(error)); finish() }
                }
            }
        }
    }

    // ---------------------------------------------------------------- recognised text of a recorded voice memo

    /**
     * Android 13+: the text of a recorded audio file (voice memo), recognised on the phone. [done] runs on the main
     * thread with the text, or null when it could not be recognised (older Android, no recogniser, nothing said).
     */
    fun transcribeFile(ctx: Context, audio: File, done: (String?) -> Unit) {
        if (Build.VERSION.SDK_INT < 33) { done(null); return }
        val app = ctx.applicationContext
        val main = Handler(Looper.getMainLooper())
        Thread {
            val pcm = File(app.cacheDir, "memo_pcm_${System.nanoTime()}.raw")
            val fmt = runCatching { decodeToPcm(audio, pcm) }.getOrNull()
            main.post {
                if (fmt == null) { pcm.delete(); done(null); return@post }
                recognisePcm(app, pcm, fmt.first, fmt.second) { t, _ -> pcm.delete(); done(t) }
            }
        }.start()
    }

    /** [deviceOnly]: never the phone's online recogniser, whatever the settings say. [done] gets the text and the error (0 = none). */
    private fun recognisePcm(ctx: Context, pcm: File, rate: Int, channels: Int, deviceOnly: Boolean = false, done: (String?, Int) -> Unit) {
        if (Build.VERSION.SDK_INT < 33) { done(null, NO_RECOGNISER); return }
        val rec = (if (deviceOnly) runCatching { if (hasOnDeviceRecognizer(ctx)) SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx) else null }.getOrNull() else create(ctx)?.first)
            ?: run { done(null, NO_RECOGNISER); return }
        val pfd = runCatching { ParcelFileDescriptor.open(pcm, ParcelFileDescriptor.MODE_READ_ONLY) }.getOrNull() ?: run { rec.destroy(); done(null, SpeechRecognizer.ERROR_CLIENT); return }
        val main = Handler(Looper.getMainLooper())
        val parts = mutableListOf<String>()
        var over = false
        fun end(error: Int = 0) {
            if (over) return
            over = true
            main.removeCallbacksAndMessages(null)
            runCatching { rec.destroy() }
            runCatching { pfd.close() }
            done(parts.joinToString(" ").trim().ifEmpty { null }, error)
        }
        fun add(b: Bundle?) { b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += it } }
        rec.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onResults(results: Bundle?) { add(results); end() }
            override fun onSegmentResults(segmentResults: Bundle) { add(segmentResults) }
            override fun onEndOfSegmentedSession() { end() }
            override fun onError(error: Int) { end(error) }
        })
        val i = intent(ctx, partial = false, punct = Voice.autoPunct)
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pfd)
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, channels)
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, rate)
            // one session for the whole file, delivered piece by piece, ending with the file
            .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
        runCatching { rec.startListening(i) }.onFailure { end(SpeechRecognizer.ERROR_CLIENT); return }
        // at most as long as the recording plus a margin
        val seconds = pcm.length() / (2L * channels.coerceAtLeast(1) * rate.coerceAtLeast(1))
        main.postDelayed({ end(SpeechRecognizer.ERROR_CLIENT) }, (seconds + 20) * 1000)
    }

    /** Decodes an audio file to 16-bit PCM. Returns (sample rate, channels). Background thread. */
    private fun decodeToPcm(src: File, out: File): Pair<Int, Int>? {
        var fmt: Pair<Int, Int>? = null
        java.io.BufferedOutputStream(FileOutputStream(out)).use { os ->
            var bytes = ByteArray(0)
            decode(src, 0) { pcm, n, rate, ch, _ ->
                fmt = rate to ch
                if (bytes.size < n * 2) bytes = ByteArray(n * 2)
                java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm, 0, n)
                os.write(bytes, 0, n * 2)
                true
            }
        }
        return fmt.takeIf { out.length() > 0 }
    }

    /**
     * Decodes the sound of a file bit by bit from [fromMs] on: samples, how many of them count, rate, channels and the
     * time of the first one; return false to stop. Background thread.
     */
    fun decode(src: File, fromMs: Long, onPcm: (pcm: ShortArray, count: Int, rate: Int, channels: Int, atMs: Long) -> Boolean) {
        val ex = MediaExtractor()
        try {
            ex.setDataSource(src.absolutePath)
            val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return
            ex.selectTrack(track)
            if (fromMs > 0) ex.seekTo(fromMs * 1000, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val fmt = ex.getTrackFormat(track)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return
            var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val codec = MediaCodec.createDecoderByType(mime)
            try {
                codec.configure(fmt, null, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                var inDone = false
                var outDone = false
                var idle = 0
                var arr = ShortArray(0)
                while (!outDone && idle < 500) {
                    if (!inDone) {
                        val i = codec.dequeueInputBuffer(10_000)
                        if (i >= 0) {
                            val b = codec.getInputBuffer(i)
                            val n = if (b == null) -1 else ex.readSampleData(b, 0)
                            if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                            else { codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                        }
                    }
                    val o = codec.dequeueOutputBuffer(info, 10_000)
                    when {
                        o >= 0 -> {
                            idle = 0
                            val b = codec.getOutputBuffer(o)
                            var more = true
                            if (b != null && info.size > 1) {
                                b.position(info.offset); b.limit(info.offset + info.size)
                                val s = b.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer()
                                val n = s.remaining()
                                if (arr.size < n) arr = ShortArray(n)
                                s.get(arr, 0, n)
                                more = onPcm(arr, n, rate, ch, info.presentationTimeUs / 1000)
                            }
                            codec.releaseOutputBuffer(o, false)
                            if (!more || (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true
                        }
                        o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val f = codec.outputFormat
                            rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        else -> if (inDone) idle++
                    }
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }
        } finally {
            ex.release()
        }
    }

    /**
     * The words of one spoken piece (16 kHz, mono) of a long recording (picked 11A); null when nothing was understood.
     * Blocks (background thread). Throws [RecTexts.Cannot] when the phone can't do it at all.
     */
    fun recognisePiece(ctx: Context, pcm: ShortArray): String? {
        val f = File(ctx.cacheDir, "rec_pcm_${System.nanoTime()}.raw")
        try {
            // a little silence at the end, so the last word is not cut
            val b = java.nio.ByteBuffer.allocate(pcm.size * 2 + SpeechCut.RATE).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            b.asShortBuffer().put(pcm)
            f.writeBytes(b.array())
            for (attempt in 0..3) {
                val done = java.util.concurrent.CountDownLatch(1)
                var text: String? = null
                var error = 0
                Handler(Looper.getMainLooper()).post { recognisePcm(ctx, f, SpeechCut.RATE, 1, deviceOnly = true) { t, e -> text = t; error = e; done.countDown() } }
                if (!done.await(pcm.size / SpeechCut.RATE + 40L, java.util.concurrent.TimeUnit.SECONDS)) error = SpeechRecognizer.ERROR_CLIENT
                when {
                    !text.isNullOrBlank() || error == 0 || error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> return text
                    error == 12 || error == 13 -> { germanInstalled = false; throw RecTexts.Cannot(errorText(error)) }
                    error == NO_RECOGNISER -> throw RecTexts.Cannot(unusableText(ctx))
                    error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> throw RecTexts.Cannot("Android erlaubt das gerade nicht. Öffne Multi-App und versuche es noch einmal.")
                    attempt == 3 -> throw RecTexts.Cannot(errorText(error))
                    else -> Thread.sleep(800L * (attempt + 1)) // busy with someone else
                }
            }
            return null
        } finally { f.delete() }
    }

    private const val NO_RECOGNISER = -77
}
