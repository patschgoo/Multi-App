package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.TimeUnit

/** What a downloaded forecast says (long-run 18). Pure, unit-tested. */
class Forecast(val zone: ZoneId?, val hours: List<Hour>, val days: Map<LocalDate, Day>) {
    class Hour(val at: LocalDateTime, val temp: Double, val code: Int, val chance: Int)
    class Day(val max: Double, val min: Double, val code: Int, val chance: Int)

    enum class Sky(val word: String, val emoji: String, val wet: Boolean = false) {
        SUN("sonnig", "☀️"), PARTLY("teils sonnig", "🌤️"), CLOUD("bewölkt", "☁️"), FOG("Nebel", "🌫️"),
        DRIZZLE("Nieselregen", "🌦️", true), RAIN("Regen", "🌧️", true), ICE("Glatteisregen", "🌧️", true), SNOW("Schnee", "🌨️", true), STORM("Gewitter", "⛈️", true);
    }

    /** „ab 15 Uhr Schnee“, „Regen bis 17 Uhr“ or just „bewölkt“ */
    fun outlook(now: LocalDateTime): String {
        val rest = hours.filter { !it.at.isBefore(now.withMinute(0).withSecond(0).withNano(0)) && it.at.isBefore(now.toLocalDate().plusDays(1).atStartOfDay()) }
        val first = rest.firstOrNull() ?: return days[now.toLocalDate()]?.let { sky(it.code).word } ?: ""
        fun wet(h: Hour) = sky(h.code).wet && h.chance >= 35
        if (wet(first)) {
            val s = sky(first.code)
            val dry = rest.firstOrNull { !wet(it) } ?: return if (rest.size > 3) "${s.word} bis zum Abend" else s.word
            return "${s.word} bis ${dry.at.hour} Uhr"
        }
        val w = rest.firstOrNull(::wet)
        if (w != null) return "ab ${w.at.hour} Uhr ${sky(w.code).word}"
        // the most common sky of the rest of the day
        return rest.groupingBy { sky(it.code).takeIf { s -> !s.wet } ?: Sky.CLOUD }.eachCount().maxByOrNull { it.value }!!.key.word
    }

    companion object {
        /** WMO weather codes as Open-Meteo uses them. */
        fun sky(code: Int): Sky = when (code) {
            0, 1 -> Sky.SUN; 2 -> Sky.PARTLY; 3 -> Sky.CLOUD; 45, 48 -> Sky.FOG
            51, 53, 55 -> Sky.DRIZZLE; 56, 57, 66, 67 -> Sky.ICE; 61, 63, 65, 80, 81, 82 -> Sky.RAIN
            71, 73, 75, 77, 85, 86 -> Sky.SNOW; 95, 96, 99 -> Sky.STORM
            else -> Sky.CLOUD
        }

        fun parse(o: JSONObject): Forecast {
            val h = o.getJSONObject("hourly"); val ht = h.getJSONArray("time")
            fun <T> arr(p: JSONObject, k: String, i: Int, f: (org.json.JSONArray) -> T, none: T): T { val a = p.optJSONArray(k) ?: return none; return if (a.isNull(i)) none else f(a) }
            val hours = (0 until ht.length()).mapNotNull { i ->
                val t = arr(h, "temperature_2m", i, { it.getDouble(i) }, Double.NaN); if (t.isNaN()) return@mapNotNull null
                Hour(LocalDateTime.parse(ht.getString(i)), t, arr(h, "weather_code", i, { it.getInt(i) }, 3), arr(h, "precipitation_probability", i, { it.getInt(i) }, 50))
            }
            val d = o.getJSONObject("daily"); val dt = d.getJSONArray("time")
            val days = (0 until dt.length()).mapNotNull { i ->
                val a = arr(d, "temperature_2m_max", i, { it.getDouble(i) }, Double.NaN); val b = arr(d, "temperature_2m_min", i, { it.getDouble(i) }, Double.NaN)
                if (a.isNaN() || b.isNaN()) null else LocalDate.parse(dt.getString(i)) to Day(a, b, arr(d, "weather_code", i, { it.getInt(i) }, 3), arr(d, "precipitation_probability_max", i, { it.getInt(i) }, 0))
            }.toMap()
            return Forecast(runCatching { ZoneId.of(o.optString("timezone")) }.getOrNull(), hours, days)
        }

        /** 3.6 → „4°“, −0.4 → „0°“, −1.2 → „−1°“ */
        fun deg(v: Double): String { val r = Math.round(v); return (if (r < 0) "−" else "") + Math.abs(r) + "°" }
        fun span(d: Day) = deg(d.max) + " / " + deg(d.min)
    }
}

/**
 * Weather for one town (long-run 18A+B): off until switched on; one small download from open-meteo.com for the start
 * page and the calendar together, at most every hour. Only the town's rounded coordinates are sent, never where the phone is.
 */
object Weather {
    class Town(val name: String, val lat: Double, val lon: Double, val more: String = "")

    var now by mutableStateOf<Forecast?>(null)
        private set
    private var at = 0L
    private var tried = 0L
    private var of = ""
    private val http by lazy { OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build() }

    val town: Town? get() = Store.prefs.weatherTown.split('|').takeIf { it.size >= 3 }?.let { Town(it[0], it[1].toDoubleOrNull() ?: return null, it[2].toDoubleOrNull() ?: return null) }
    val on: Boolean get() = Store.prefs.weather && town != null
    fun fahrenheit() = Locale.getDefault().country in setOf("US", "BS", "BZ", "KY", "PW", "LR", "FM", "MH")

    private fun file(ctx: Context) = File(ctx.cacheDir, "weather.json")
    private fun key(t: Town) = "${"%.2f".format(Locale.ROOT, t.lat)},${"%.2f".format(Locale.ROOT, t.lon)}" + if (fahrenheit()) "F" else ""

    /** The stored forecast at once, then a new one when it is older than an hour. */
    suspend fun refresh(ctx: Context) {
        val t = town
        if (!on || t == null) { now = null; of = ""; return }
        val k = key(t)
        if (of != k) {
            of = k; at = 0L; tried = 0L; now = null
            val got = withContext(Dispatchers.IO) { runCatching { JSONObject(file(ctx).readText()).takeIf { it.optString("k") == k } }.getOrNull() }
            if (got != null) { at = got.optLong("t"); now = runCatching { Forecast.parse(got.getJSONObject("f")) }.getOrNull() }
        }
        val ms = System.currentTimeMillis()
        if (now != null && ms - at in 0..3_600_000L || ms - tried in 0..300_000L) return
        tried = ms
        val body = withContext(Dispatchers.IO) { runCatching {
            get("https://api.open-meteo.com/v1/forecast?latitude=${"%.2f".format(Locale.ROOT, t.lat)}&longitude=${"%.2f".format(Locale.ROOT, t.lon)}" +
                "&hourly=temperature_2m,weather_code,precipitation_probability&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=14" +
                if (fahrenheit()) "&temperature_unit=fahrenheit" else "")
        }.getOrNull() } ?: run {
            // a forecast from the day before yesterday helps nobody
            if (ms - at > 2 * 86_400_000L) now = null
            return
        }
        val f = runCatching { Forecast.parse(body) }.getOrNull() ?: return
        if (of != k) return
        now = f; at = ms
        withContext(Dispatchers.IO) { runCatching { SideFiles.write(file(ctx), JSONObject().put("k", k).put("t", ms).put("f", body).toString()) } }
    }

    private fun get(url: String): JSONObject? = http.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { r ->
        val b = r.body?.string().orEmpty()
        if (r.isSuccessful) JSONObject(b) else null
    }

    /** Towns by name; null = no internet. */
    suspend fun find(name: String): List<Town>? = withContext(Dispatchers.IO) { runCatching {
        val o = get("https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(name.trim(), "UTF-8")}&count=8&language=${Locale.getDefault().language}&format=json") ?: return@runCatching null
        val a = o.optJSONArray("results") ?: return@runCatching emptyList<Town>()
        (0 until a.length()).map { a.getJSONObject(it) }.map { x ->
            Town(x.getString("name").replace("|", " "), x.getDouble("latitude"), x.getDouble("longitude"), listOf(x.optString("admin1"), x.optString("country")).filter { it.isNotBlank() }.joinToString(", "))
        }
    }.getOrNull() }

    fun clear(ctx: Context) { now = null; of = ""; at = 0L; tried = 0L; file(ctx).delete() }

    fun day(d: LocalDate): Forecast.Day? = if (on) now?.days?.get(d) else null
}
