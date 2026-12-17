package com.multiapp.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneOffset

/** Contact birthdays, read live from the phone's contacts and shown as yearly all-day entries. */
object Birthdays {
    const val COLOR = 0xFFE5A100.toInt()
    private const val PREFS = "birthdays"

    fun allowed(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun enabled(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("on", true)

    fun setEnabled(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("on", on).apply()
        Store.calVersion++
    }

    private data class B(val name: String, val day: MonthDay, val year: Int?)

    private var cache: List<B>? = null
    private var cacheAt = 0L

    private fun load(ctx: Context): List<B> {
        cache?.takeIf { System.currentTimeMillis() - cacheAt < 60_000 }?.let { return it }
        val out = mutableListOf<B>()
        runCatching {
            ctx.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.DISPLAY_NAME, ContactsContract.CommonDataKinds.Event.START_DATE),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Event.TYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()),
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0) ?: continue
                    parse(c.getString(1) ?: continue)?.let { (d, y) -> out += B(name, d, y) }
                }
            }
        }
        return out.distinctBy { it.name to it.day }.also { cache = it; cacheAt = System.currentTimeMillis() }
    }

    /** "1990-05-17", "--05-17", "19900517", "17.05.1990" → (day, year?) */
    private fun parse(s: String): Pair<MonthDay, Int?>? = runCatching {
        val t = s.trim()
        when {
            t.startsWith("--") -> MonthDay.of(t.substring(2, 4).toInt(), t.substring(5, 7).toInt()) to null
            Regex("""\d{4}-\d{2}-\d{2}.*""").matches(t) -> MonthDay.of(t.substring(5, 7).toInt(), t.substring(8, 10).toInt()) to t.take(4).toInt()
            Regex("""\d{8}""").matches(t) -> MonthDay.of(t.substring(4, 6).toInt(), t.substring(6, 8).toInt()) to t.take(4).toInt()
            Regex("""\d{1,2}\.\d{1,2}\.\d{4}""").matches(t) -> t.split('.').let { MonthDay.of(it[1].toInt(), it[0].toInt()) to it[2].toInt() }
            else -> null
        }
    }.getOrNull()

    /** Contacts whose name contains [q], with their next birthday (for the search on the start page). */
    fun search(ctx: Context, q: String): List<Pair<String, LocalDate>> {
        if (!enabled(ctx) || !allowed(ctx)) return emptyList()
        val today = LocalDate.now()
        return load(ctx).filter { it.name.contains(q, true) }.map { b ->
            val d = b.day.atYear(today.year)
            b.name to (if (d.isBefore(today)) b.day.atYear(today.year + 1) else d)
        }.sortedBy { it.second }
    }

    /** Birthdays between [from] and [toExclusive] as all-day events (ids are negative). */
    fun events(ctx: Context, from: LocalDate, toExclusive: LocalDate): List<Ev> {
        if (!enabled(ctx) || !allowed(ctx)) return emptyList()
        val list = load(ctx)
        if (list.isEmpty()) return emptyList()
        val out = mutableListOf<Ev>()
        var d = from
        while (d.isBefore(toExclusive)) {
            list.forEach { b ->
                val match = b.day.atYear(d.year) == d // Feb 29 falls on Feb 28 in other years
                if (match && (b.year == null || b.year <= d.year)) {
                    val age = b.year?.let { d.year - it }?.takeIf { it > 0 }
                    val start = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                    out += Ev(-(b.name.hashCode().toLong() and 0xFFFFFFF) - 1, "🎂 ${b.name}" + (age?.let { " ($it)" } ?: ""),
                        start, start + 86_400_000L, true, "Geburtstag", COLOR)
                }
            }
            d = d.plusDays(1)
        }
        return out
    }
}
