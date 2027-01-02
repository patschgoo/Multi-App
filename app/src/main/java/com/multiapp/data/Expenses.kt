package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** One thing that was paid (long-run 15A). [cents] in the smallest unit of [cur]; [read] = taken from a receipt; [fix] = the [FixCost] that entered it. */
data class Expense(
    val id: Long, val cents: Long, val cur: String, val shop: String, val cat: String, val day: Long,
    val note: String = "", val read: Boolean = false, val fix: Long = 0,
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(day)

    fun json(): JSONObject = JSONObject().put("id", id).put("c", cents).put("cur", cur).put("s", shop).put("k", Tr.store(cat)).put("d", day)
        .put("n", note).apply { if (read) put("r", true); if (fix != 0L) put("f", fix) }

    companion object {
        fun from(x: JSONObject) = Expense(x.getLong("id"), x.getLong("c"), x.optString("cur", "EUR"), x.optString("s"), Tr.load(x.optString("k", Receipt.OTHER)),
            x.getLong("d"), x.optString("n"), x.optBoolean("r"), x.optLong("f"))
    }
}

/** Werkzeuge › Ausgaben: kept in one file on the phone, goes along in the backup. */
object Expenses {
    const val FILE = "expenses.json"
    val list = mutableStateListOf<Expense>()
    /** own categories besides [Receipt.CATEGORIES] */
    val ownCats = mutableStateListOf<String>()
    /** what is paid again and again (pick 7A) */
    val fixed = mutableStateListOf<FixCost>()
    /** category -> cents a month (7B); [ALL] = the whole month. All in [budgetCur]. */
    val budgets = mutableStateMapOf<String, Long>()
    var budgetCur by mutableStateOf("")
        private set
    /** say so when 80 % of a budget, or all of it, is used up; off at first */
    var warn by mutableStateOf(false)
        private set
    const val ALL = "*"
    private var loaded = false

    /** An expense waiting to be looked over (from the scanner); shown when Ausgaben opens. */
    var draft by mutableStateOf<Expense?>(null)

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val o = SideFiles.readObject(File(ctx.filesDir, FILE), "Ausgaben", ctx) ?: return
        o.optJSONArray("e")?.let { a ->
            for (i in 0 until a.length()) runCatching { list += Expense.from(a.getJSONObject(i)) }
        }
        o.optJSONArray("fix")?.let { a -> for (i in 0 until a.length()) runCatching { fixed += FixCost.from(a.getJSONObject(i)) } }
        o.optJSONObject("bud")?.let { b -> b.keys().forEach { k -> val v = b.optLong(k); if (v > 0) budgets[if (k == ALL) ALL else Tr.load(k)] = v } }
        budgetCur = o.optString("bcur")
        warn = o.optBoolean("bwarn")
        o.optJSONArray("cats")?.let { a -> for (i in 0 until a.length()) ownCats += a.getString(i) }
    }

    fun reload(ctx: Context) { list.clear(); ownCats.clear(); fixed.clear(); budgets.clear(); loaded = false; load(ctx) }

    private fun save(ctx: Context) {
        val o = JSONObject().put("e", JSONArray(list.map { it.json() })).put("cats", JSONArray(ownCats.toList()))
        if (fixed.isNotEmpty()) o.put("fix", JSONArray(fixed.map { it.json() }))
        if (budgets.isNotEmpty()) o.put("bud", JSONObject().apply { budgets.forEach { (k, v) -> put(if (k == ALL) ALL else Tr.store(k), v) } }).put("bcur", budgetCur).put("bwarn", warn)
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

    fun putFix(ctx: Context, f: FixCost) {
        load(ctx)
        val v = if (f.id == 0L) f.copy(id = System.nanoTime()) else f
        val i = fixed.indexOfFirst { it.id == v.id }
        if (i >= 0) fixed[i] = v else fixed += v
        if (v.cat !in Receipt.CATEGORIES && v.cat !in ownCats) ownCats += v.cat
        save(ctx); addDue(ctx)
    }
    /** What it entered so far stays. */
    fun removeFix(ctx: Context, id: Long) { fixed.removeAll { it.id == id }; save(ctx) }

    /** Enters the fixed costs whose day has come. Main thread. */
    fun addDue(ctx: Context, today: LocalDate = LocalDate.now()) {
        var any = false
        fixed.toList().forEachIndexed { i, f ->
            val l = FixCosts.due(f, today)
            if (l.isEmpty()) return@forEachIndexed
            l.forEach { d -> list += Expense(System.nanoTime(), f.cents, f.cur, f.name, f.cat, d.toEpochDay(), f.note, fix = f.id) }
            fixed[i] = f.copy(till = FixCosts.no(YearMonth.from(l.last()))); any = true
        }
        if (any) save(ctx)
    }

    fun setBudgets(ctx: Context, m: Map<String, Long>, cur: String, say: Boolean) {
        budgets.clear(); budgets.putAll(m.filterValues { it > 0 }); budgetCur = cur; warn = say; save(ctx)
    }
    /** What was spent on [cat] ([ALL] = everything) in [m], in the currency of the budgets. */
    fun spent(cat: String, m: YearMonth): Long = spentIn(cat, m, budgetCur)
    fun spentIn(cat: String, m: YearMonth, cur: String): Long = list.filter { it.cur == cur && (cat == ALL || it.cat == cat) && YearMonth.from(it.date) == m }.sumOf { it.cents }

    /** One sentence when [e] has just pushed a budget over 80 % or over all of it; null otherwise or when not wanted. Call after [put]. */
    fun warning(e: Expense, before: Long = 0): String? {
        if (!warn || e.cur != budgetCur) return null
        val m = YearMonth.from(e.date)
        for (k in listOf(ALL, e.cat)) {
            val b = budgets[k] ?: continue
            val now = spent(k, m); val s = BudgetState.of(now, b)
            if (s == BudgetState.OK || s == BudgetState.of(now - e.cents + before, b)) continue
            val what = if (k == ALL) "Monatsbudget" else "Budget „$k“"
            return if (s == BudgetState.OVER) "$what um ${money(now - b, budgetCur)} überschritten" else "$what: noch ${money(b - now, budgetCur)} übrig"
        }
        return null
    }

    /** The twelve months of [year] in [cur]. */
    fun year(year: Int, cur: String): List<Long> = LongArray(12).also { a -> list.forEach { if (it.cur == cur && it.date.year == year) a[it.date.monthValue - 1] += it.cents } }.toList()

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

    /** Without cents, for the year: „13.970 €“. */
    fun round(cents: Long, cur: String): String = Tr.num(Money.format(BigDecimal(Math.round(cents / 100.0))).substringBefore(',')) + " " + (signs[cur] ?: cur)

    fun csv(l: List<Expense>): String = buildString {
        fun q(s: String) = if (s.any { it == ';' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s.let { if (it.firstOrNull() in setOf('=', '+', '@')) "'$it" else it }
        append("\uFEFFDatum;Geschäft;Kategorie;Betrag;Währung;Notiz\r\n")
        l.sortedBy { it.day }.forEach { e -> append("${e.date};${q(e.shop)};${q(e.cat)};${BigDecimal(e.cents).movePointLeft(2).toPlainString().replace('.', ',')};${e.cur};${q(e.note)}\r\n") }
    }
}
