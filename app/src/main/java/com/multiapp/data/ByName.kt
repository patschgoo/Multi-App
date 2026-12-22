package com.multiapp.data

import java.text.Collator
import java.util.Locale

/** Sorting names as in a German dictionary: Ä next to A, Ö next to O, Ü next to U (not after Z). Pure (unit-tested). */
object ByName {
    private val german = object : ThreadLocal<Collator>() {
        override fun initialValue(): Collator = Collator.getInstance(Locale.GERMAN).apply { strength = Collator.SECONDARY }
    }

    val order: Comparator<String> = Comparator { a, b -> german.get()!!.compare(a, b).let { if (it != 0) it else a.lowercase().compareTo(b.lowercase()) } }

    fun <T> by(name: (T) -> String): Comparator<T> = Comparator { a, b -> order.compare(name(a), name(b)) }

    /** For long lists: the name is turned into a sort key once per item, not again for every comparison. */
    fun <T> sort(list: List<T>, name: (T) -> String): List<T> {
        val c = german.get()!!
        return list.map { c.getCollationKey(name(it)) to it }.sortedWith { a, b -> a.first.compareTo(b.first) }.map { it.second }
    }
}
