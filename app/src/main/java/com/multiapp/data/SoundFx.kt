package com.multiapp.data

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer

/**
 * „Klang“ for the music player (features 17A): Android's equalizer with its presets or five own band levels,
 * „Bass“ (BassBoost) and „Lauter“ (LoudnessEnhancer), all on the player's audio session.
 * The choices live in audio.json (AudioLib.User: eq, eqBands, bass, loud) and are put on again whenever the
 * player gets a new audio session ([attach]).
 */
object SoundFx {
    data class Band(val index: Int, val hz: Int, val min: Int, val max: Int)

    private var session = 0
    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var loud: LoudnessEnhancer? = null

    /** A fresh audio session id for a player (so the effects can be made before the first sound). 0 if Android gives none. */
    fun newSession(ctx: Context): Int =
        runCatching { ctx.getSystemService(AudioManager::class.java)?.generateAudioSessionId() ?: 0 }.getOrDefault(0).takeIf { it > 0 } ?: 0

    /** The player now plays on [id]: the effects move there. */
    fun attach(id: Int) {
        if (id == session && id != 0) { apply(); return }
        release()
        session = id
        apply()
    }

    fun release() {
        runCatching { eq?.release() }; runCatching { bass?.release() }; runCatching { loud?.release() }
        eq = null; bass = null; loud = null; session = 0
    }

    /** Puts the saved choices on the current session (or takes the effects off). */
    fun apply() {
        val id = session
        if (id == 0) return
        val u = AudioLib.user
        runCatching {
            if (u.eq == -1) { eq?.enabled = false }
            else {
                val e = eq ?: Equalizer(0, id).also { eq = it }
                if (u.eq >= 0 && u.eq < e.numberOfPresets) e.usePreset(u.eq.toShort())
                else if (u.eq == -2) u.eqBands.forEachIndexed { i, mb ->
                    if (i < e.numberOfBands) {
                        val r = e.bandLevelRange
                        e.setBandLevel(i.toShort(), mb.coerceIn(r[0].toInt(), r[1].toInt()).toShort())
                    }
                }
                e.enabled = true
            }
        }
        runCatching {
            if (u.bass <= 0) { bass?.enabled = false }
            else {
                val b = bass ?: BassBoost(0, id).also { bass = it }
                if (b.strengthSupported) { b.setStrength(u.bass.coerceIn(0, 1000).toShort()); b.enabled = true }
            }
        }
        runCatching {
            if (u.loud <= 0) { loud?.enabled = false }
            else {
                val l = loud ?: LoudnessEnhancer(id).also { loud = it }
                l.setTargetGain(u.loud.coerceIn(0, 1000)); l.enabled = true
            }
        }
    }

    /** What the phone's equalizer offers: presets and bands. Uses the player's session, else a short-lived one. */
    data class Info(val presets: List<String>, val bands: List<Band>, val levels: List<Int>, val bassOk: Boolean)

    fun info(ctx: Context): Info? = runCatching {
        val own = eq
        val e = own ?: Equalizer(0, session.takeIf { it != 0 } ?: newSession(ctx).takeIf { it != 0 } ?: return null)
        try {
            val r = e.bandLevelRange
            val bands = (0 until e.numberOfBands).map { i ->
                Band(i, e.getCenterFreq(i.toShort()) / 1000, r[0].toInt(), r[1].toInt())
            }
            Info((0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) }, bands, levels(e, bands), bassOk = true)
        } finally { if (own == null) runCatching { e.release() } }
    }.getOrNull()

    private fun levels(e: Equalizer, bands: List<Band>): List<Int> {
        val u = AudioLib.user
        return when {
            u.eq == -2 && u.eqBands.size == bands.size -> u.eqBands
            u.eq >= 0 && u.eq < e.numberOfPresets -> runCatching { e.usePreset(u.eq.toShort()); bands.map { e.getBandLevel(it.index.toShort()).toInt() } }.getOrNull()
            else -> null
        } ?: bands.map { 0 }
    }

    /** Band levels of preset [p] (to show the sliders when a preset chip is tapped). */
    fun presetLevels(ctx: Context, p: Int): List<Int>? = runCatching {
        val e = Equalizer(0, newSession(ctx).takeIf { it != 0 } ?: return null)
        try { e.usePreset(p.toShort()); (0 until e.numberOfBands).map { e.getBandLevel(it.toShort()).toInt() } } finally { runCatching { e.release() } }
    }.getOrNull()

    // ---- changes from the „Klang“ sheet: saved, then put on at once
    fun setPreset(p: Int) { AudioLib.changeQuiet { it.copy(eq = p) }; apply() }
    fun setBands(levels: List<Int>) { AudioLib.changeQuiet { it.copy(eq = -2, eqBands = levels) }; apply() }
    fun setBass(v: Int) { AudioLib.changeQuiet { it.copy(bass = v.coerceIn(0, 1000)) }; apply() }
    fun setLoud(v: Int) { AudioLib.changeQuiet { it.copy(loud = v.coerceIn(0, 1000)) }; apply() }

    /** Something in „Klang“ is on (for the button in the player). */
    val on: Boolean get() = AudioLib.user.let { it.eq != -1 || it.bass > 0 || it.loud > 0 }
}
