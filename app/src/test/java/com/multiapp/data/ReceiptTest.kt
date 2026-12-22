package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReceiptTest {
    private val now = LocalDate.of(2026, 12, 22)
    private fun line(vararg r: String) = Receipt.parse(r.toList(), now)?.let { "${it.shop}|${it.total}|${it.currency}|${it.date}|${it.category}|${it.sure}" }

    @Test fun rewe() = assertEquals("REWE|767|EUR|2026-12-21|Lebensmittel|true", line("REWE Markt GmbH", "Hauptstr. 5", "10115 Berlin", "UID Nr.: DE812706034", "EUR", "MILCH 3,5% 1,19 B", "BROT 2,49 B", "KÄSE 3,99 B",
        "SUMME EUR 7,67", "Geg. Mastercard EUR 7,67", "21.12.2026 18:04 Bon-Nr.:1234", "Steuer % Netto Steuer Brutto", "B= 7,0% 7,17 0,50 7,67", "Gesamtbetrag 7,17 0,50 7,67"))
    @Test fun cashAndChange() = assertEquals("Bäckerei Sonne|540|EUR|2026-12-20|Essen gehen|true", line("Bäckerei Sonne", "2 Brötchen 1,40", "Kaffee 4,00", "Total € 5,40", "Bar 20,00", "Rückgeld 14,60", "20.12.26", "MwSt 7% 0,35"))
    @Test fun fuel() = assertEquals("Shell|5400|EUR|2026-12-19|Auto und Bahn|true", line("Shell Station", "Kassenbon", "Diesel 31,60 L", "1,709 EUR/L", "Zu zahlen", "54,00 €", "2026-12-19"))
    @Test fun thousands() = assertEquals("IKEA|123450|EUR|null|Wohnen|true", line("IKEA Deutschland", "Rechnung", "Schrank 1.200,00", "Lieferung 34,50", "Gesamtsumme 1.234,50 EUR"))
    @Test fun abroad() = assertEquals("Tesco|1230|GBP|2026-12-01|Lebensmittel|true", line("TESCO Express", "Milk £1.30", "Wine £11.00", "Subtotal £12.30", "TOTAL £12.30", "01/12/2026", "VAT 2.05"))
    @Test fun unsure() = assertEquals("Kiosk am Eck|350|null|null|Sonstiges|false", line("Kiosk am Eck", "Quittung", "Wasser 1,50", "Eis 3,50"))
    @Test fun noReceipt() { assertNull(line("Sehr geehrte Damen und Herren", "wir laden Sie am 3.1.2027 ein", "Eintritt 5,00")); assertNull(line("Hallo")) }
    @Test fun rowsFromColumns() = assertEquals(listOf("SUMME EUR 7,67", "Danke"), Receipt.rows(listOf(Receipt.Piece("SUMME EUR", 10, 100, 120), Receipt.Piece("Danke", 10, 140, 160), Receipt.Piece("7,67", 300, 103, 123))))

    private fun sum(t: String, always: Boolean = false) = NoteSum.of(t.lines(), always)?.let { NoteSum.text(it) + " (${it.count})" }
    @Test fun noteSums() {
        assertEquals("83,67 (3)", sum("REWE 7,67\nTanken 54,00\nKino: 22,00"))
        assertEquals("50,00 € (3)", sum("- Miete 1.000 €\n- Zurück -1.000 €\nEssen 50€\nSumme 999 €"))
        assertEquals("12,50 (2)", sum("a 10.50\nb 2,00\nnur Text"))
        assertNull(sum("Bus 100\nWohnung 12\nRaum 7"))
        assertNull(sum("Termin 21.12.2026\nTel 0151 2345678\num 14:30"))
        assertNull(sum("a 5 €\nb 5 $"))
        assertEquals("112 (2)", sum("Bus 100\nWohnung 12", true))
        assertNull(sum("nichts", true))
        assertTrue(NoteSum.of(listOf("a 1,10", "b 2,20"))!!.total.toPlainString() == "3.30")
    }
}
