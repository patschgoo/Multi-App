package com.multiapp.data

import android.content.Context
import android.content.res.Resources
import java.util.Locale

/**
 * The language of the app (long-run 7B): German as written in the code, or English.
 *
 * The code keeps its German texts. Before compiling, tools/lang/weave.py turns every text that tools/lang/en.json knows into
 * tr("Speichern", "Save") or trf("noch {0} Tage", "{0} days left", n), so a new text needs one line there (CI names missing ones).
 */
object Tr {
    enum class Pick { AUTO, DE, EN }

    /** Fixed while the app runs, because many texts are built once: changing the language starts the app anew. */
    @Volatile var en = false; private set
    var pick = Pick.AUTO; private set

    /** For dates and numbers: the phone's own English (or English for its country), or German. */
    var locale: Locale = Locale.GERMANY; private set

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("language", Context.MODE_PRIVATE)
    private fun phone(): Locale = Resources.getSystem().configuration.locales.get(0) ?: Locale.GERMANY
    private fun picked(ctx: Context) = runCatching { Pick.valueOf(prefs(ctx).getString("pick", null) ?: "AUTO") }.getOrDefault(Pick.AUTO)
    private fun english(p: Pick) = when (p) { Pick.DE -> false; Pick.EN -> true; Pick.AUTO -> phone().language != "de" }

    /** First thing of the process (App.attachBaseContext). */
    fun start(ctx: Context) {
        pick = picked(ctx); en = english(pick)
        val p = phone()
        locale = if (!en) Locale.GERMANY else if (p.language == "en") p else Locale("en", p.country)
        // "%.1f".format(x) and the names of months follow the app too, not only the phone
        if (Locale.getDefault(Locale.Category.FORMAT).language != locale.language) Locale.setDefault(Locale.Category.FORMAT, locale)
    }

    /** A German number text ("1.234,5") as English writes it, for what is only shown. The calculator has its own setting for it. */
    fun num(s: String): String = if (!en) s else s.map { when (it) { ',' -> '.'; '.' -> ','; else -> it } }.joinToString("")

    /** The language to speak and to listen in, with a country that phones have voices for. */
    val speech: Locale get() = if (!en) Locale.GERMANY
        else if (locale.country in setOf("US", "GB", "AU", "CA", "IN", "IE", "NZ", "ZA")) Locale("en", locale.country) else Locale.US

    /** Unit tests only. */
    internal fun test(english: Boolean, l: Locale = if (english) Locale.US else Locale.GERMANY) { en = english; locale = l }

    /** "12/24" (USA) or "24/12" */
    val monthFirst get() = locale.country in setOf("US", "PH", "BZ")

    /** The phone's language changed while the app was running. */
    fun stale(ctx: Context) = english(picked(ctx)) != en

    /**
     * For every activity (attachBaseContext): Android's own parts, such as the calendar for picking a day, in the app's language
     * even when the phone has another one.
     */
    fun dress(a: android.app.Activity) {
        if (phone().language == locale.language) return
        a.applyOverrideConfiguration(android.content.res.Configuration().apply { fontScale = 0f; setLocale(locale) })
    }

    /** True once after the language changed: widgets, shortcuts and the like are then written again. */
    fun changed(ctx: Context): Boolean {
        val now = locale.language; val sp = prefs(ctx)
        if (sp.getString("shown", "de") == now) return false
        sp.edit().putString("shown", now).apply()
        return true
    }

    /** Stored at once, because the app restarts right after. */
    fun set(ctx: Context, p: Pick) { pick = p; prefs(ctx).edit().putString("pick", p.name).commit() }

    private val toEn by lazy { SavedWords.pairs.toMap() }
    private val toDe by lazy { SavedWords.pairs.associate { (d, e) -> e to d } }

    /** The app's own words are always saved in German: [load] gives them in the app's language, [store] back. Own words stay as they are. */
    fun load(s: String): String = if (en) toEn[s] ?: s else s
    fun store(s: String): String = if (en) toDe[s] ?: s else s
}

fun tr(de: String, en: String): String = if (Tr.en) en else de

/** {0} {1} … are the values. */
fun trf(de: String, en: String, vararg v: Any?): String {
    val t = if (Tr.en) en else de
    val out = StringBuilder(t.length + 16 * v.size)
    var i = 0
    while (i < t.length) {
        if (t[i] == '{') {
            var j = i + 1; var n = 0
            while (j < t.length && t[j].isDigit()) { n = n * 10 + (t[j] - '0'); j++ }
            if (j > i + 1 && j < t.length && t[j] == '}' && n < v.size) { out.append(v[n]); i = j + 1; continue }
        }
        out.append(t[i]); i++
    }
    return out.toString()
}
