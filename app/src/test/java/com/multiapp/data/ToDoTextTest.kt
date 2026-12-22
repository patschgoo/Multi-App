package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ToDoTextTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val copy = "Aufgaben\n\n  ❏ Lebenslauf aktualisieren ✭\n  ❏ C64 fixen\n  ❏ NDS / NDSL\n   ❏ DSL pink - nicht aufladbar\n   ✔ DSL neues Gehäuse (weiß)\n" +
        "  ❏ Zahnarzt (Morgen) ✭\n  ✔ Alt (Mi., 24. Dez.)\n"

    @Test fun tasksStepsAndSigns() {
        val c = ToDoText.parse(copy, today)!!
        assertEquals("Aufgaben", c.name)
        assertEquals(listOf("Lebenslauf aktualisieren", "C64 fixen", "NDS / NDSL", "Zahnarzt", "Alt"), c.items.map { it.title })
        assertTrue(c.items[0].important); assertFalse(c.items[1].important)
        assertEquals(listOf(Step("DSL pink - nicht aufladbar"), Step("DSL neues Gehäuse (weiß)", true)), c.items[2].steps)
        assertEquals(LocalDate.of(2026, 12, 23), c.items[3].due); assertTrue(c.items[3].important)
        assertTrue(c.items[4].done); assertEquals(LocalDate.of(2026, 12, 24), c.items[4].due)
    }

    @Test fun listNamesInMyDay() {
        val c = ToDoText.parse("Mein Tag\n\nEinkauf\n  ❏ Milch\nMorgen\n  ❏ Brief (Post)\n", today)!!
        assertEquals(listOf("Einkauf", null), c.items.map { it.list })
        assertEquals("Brief (Post)", c.items[1].title)
    }

    @Test fun days() {
        assertEquals(LocalDate.of(2025, 12, 24), ToDoText.day("Wed, Dec 24, 2025", today))
        assertEquals(LocalDate.of(2026, 3, 5), ToDoText.day("Do., 5. März", today))
        assertNull(ToDoText.day("weiß", today))
    }

    @Test fun otherText() { assertNull(ToDoText.parse("- Milch\n- Brot")); assertNull(ToDoText.parse("✔ Milch")) }

    @Test fun oldImportIsFound() {
        val old = listOf("Aufgaben", "❏ Lebenslauf aktualisieren ✭", "❏ DSL pink - nicht aufladbar", "DSL neues Gehäuse (weiß)")
            .mapIndexed { i, t -> Task(id = i + 1L, title = t, created = 1000L + i) }
        val own = listOf(Task(id = 90, title = "C64 fixen", created = 90_000), Task(id = 91, title = "❏ etwas anderes", created = 1001))
        assertEquals(listOf(1L, 2L, 3L, 4L), ToDoText.leftovers(old + own, ToDoText.parse(copy, today)!!).map { it.id })
    }
}
