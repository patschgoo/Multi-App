package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** One thing that was paid (long-run 15A). [cents] in the smallest unit of [cur]; [read] = taken from a receipt. */
data class Expense(
    val id: Long, val cents: Long, val cur: String, val shop: String, val cat: String, val day: Long,
    val note: String = "", val read: Boolean = false,
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(day)
}

/** Werkzeuge › Ausgaben: kept in one file on the phone, goes along in the backup. */
object Expenses {
    const val FILE = "expenses.json"
    val list = mutableStateListOf<Expense>()
    /** own categories besides [Receipt.CATEGORIES] */
    val ownCats = mutableStateListOf<String>()
    private var loaded = false

    /** An expense waiting to be looked over (from the scanner); shown when Ausgaben opens. */
    var draft by mutableStateOf<Expense?>(null)

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val o = SideFiles.readObject(File(ctx.filesDir, FILE), "Ausgaben", ctx) ?: return
        o.optJSONArray("e")?.let { a ->
            for (i in 0 until a.length()) runCatching {
                val x = a.getJSONObject(i)
                list += Expense(x.getLong("id"), x.getLong("c"), x.optString("cur", "EUR"), x.optString("s"), Tr.load(x.optString("k", Receipt.OTHER)), x.getLong("d"), x.optString("n"), x.optBoolean("r"))
            }
        }
        o.optJSONArray("cats")?.let { a -> for (i in 0 until a.length()) ownCats += a.getString(i) }
    }

    fun reload(ctx: Context) { list.clear(); ownCats.clear(); loaded = false; load(ctx) }

    private fun save(ctx: Context) {
        val o = JSONObject().put("e", JSONArray(list.map { JSONObject().put("id", it.id).put("c", it.cents).put("cur", it.cur).put("s", it.shop).put("k", Tr.store(it.cat)).put("d", it.day)
            .put("n", it.note).apply { if (it.read) put("r", true) } })).put("cats", JSONArray(ownCats.toList()))
        SideFiles.write(File(ctx.filesDir, FILE), o.toString())
    }

    fun put(ctx: Context, e: Expense) {
        load(ctx)
        val v = if (e.id == 0L) e.copy(id = System.nanoTime()) else e
        val i = list.indexOfFirst { it.id == v.id }
        if (i >= 0) list[i] = v else list += v
        if (v.cat !in Receipt.CATEGORIES && v.cat !in ownCats) ownCats += v.cat
        save(ctx)
    }

    fun remove(ctx: Context, id: Long) { list.removeAll { it.id == id }; save(ctx) }

    fun cats(): List<String> = Receipt.CATEGORIES.dropLast(1) + ownCats + Receipt.OTHER

    /** The category last used for this shop, so a correction is remembered. */
    fun catOf(shop: String): String? = list.filter { it.shop.equals(shop.trim(), true) }.maxByOrNull { it.id }?.cat ?: Receipt.categoryFor(shop)

    /** The currency used last, at first the phone's. */
    fun currency(): String = list.maxByOrNull { it.id }?.cur ?: runCatching { java.util.Currency.getInstance(Locale.getDefault()).currencyCode }.getOrDefault("EUR")

    fun of(m: YearMonth): List<Expense> = list.filter { YearMonth.from(it.date) == m }.sortedWith(compareByDescending<Expense> { it.day }.thenByDescending { it.id })

    /** What an expense from a read receipt looks like before it is saved. */
    fun from(i: Receipt.Info): Expense = Expense(0, i.total, i.currency ?: currency(), i.shop, catOf(i.shop) ?: i.category, (i.date ?: LocalDate.now()).toEpochDay(), read = true)

    private val signs = mapOf("EUR" to "€", "USD" to "$", "GBP" to "£", "PLN" to "zł", "CZK" to "Kč", "TRY" to "₺")
    fun money(cents: Long, cur: String): String = Tr.num(Money.format(BigDecimal(cents).movePointLeft(2))) + " " + (signs[cur] ?: cur)

    fun csv(l: List<Expense>): String = buildString {
        fun q(s: String) = if (s.any { it == ';' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s.let { if (it.firstOrNull() in setOf('=', '+', '@')) "'$it" else it }
        append("\uFEFFDatum;Geschäft;Kategorie;Betrag;Währung;Notiz\r\n")
        l.sortedBy { it.day }.forEach { e -> append("${e.date};${q(e.shop)};${q(e.cat)};${BigDecimal(e.cents).movePointLeft(2).toPlainString().replace('.', ',')};${e.cur};${q(e.note)}\r\n") }
    }
}
