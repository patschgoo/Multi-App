package com.multiapp.data.scan

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.time.LocalDate

/** On-device text recognition (ML Kit, Latin script incl. German umlauts). Call from a background thread. */
object Ocr {
    data class Line(val text: String, val box: Rect)
    data class Page(val text: String, val lines: List<Line>)

    private val client by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    fun read(b: Bitmap): Page {
        val r = Tasks.await(client.process(InputImage.fromBitmap(b, 0)))
        val lines = r.textBlocks.flatMap { blk -> blk.lines.mapNotNull { l -> l.boundingBox?.let { Line(l.text, it) } } }
        return Page(r.text, lines)
    }

    private val kinds = listOf(
        "Rechnung", "Gutschrift", "Mahnung", "Vertrag", "Kündigung", "Kündigungsbestätigung", "Bescheid", "Steuerbescheid", "Angebot",
        "Auftragsbestätigung", "Lieferschein", "Quittung", "Kassenbon", "Kontoauszug", "Gehaltsabrechnung", "Lohnabrechnung",
        "Versicherungsschein", "Police", "Bescheinigung", "Zeugnis", "Attest", "Rezept", "Überweisung", "Beitragsrechnung", "Abrechnung",
    )
    private val companyRx = Regex("""\b([A-ZÄÖÜ][\wÄÖÜäöüß&.\-]+(?:\s+[A-ZÄÖÜ][\wÄÖÜäöüß&.\-]+){0,3})\s+(GmbH|AG|KG|SE|e\.\s?V\.|mbH|Ltd|Inc|OHG|UG)\b""")
    private val brands = listOf("Telekom", "Vodafone", "O2", "1&1", "Amazon", "PayPal", "Sparkasse", "Volksbank", "ING", "DKB", "Commerzbank",
        "Deutsche Bank", "Allianz", "HUK", "AOK", "TK", "Barmer", "DAK", "Finanzamt", "Stadtwerke", "E.ON", "Vattenfall", "EnBW", "IKEA",
        "MediaMarkt", "Saturn", "Otto", "Zalando", "Deutsche Bahn", "Lufthansa", "ADAC", "GEZ", "Rundfunkbeitrag", "Netflix", "Spotify")
    private val dateRx = Regex("""\b(\d{1,2})\.\s?(\d{1,2})\.\s?(\d{2,4})\b""")

    /** "Rechnung Telekom 2026-12" from the first page; null when nothing useful was found. */
    fun suggestName(text: String): String? {
        val kind = kinds.firstOrNull { Regex("\\b$it\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) }
        val who = brands.firstOrNull { Regex("(?<![\\wÄÖÜäöü])" + Regex.escape(it) + "(?![\\wÄÖÜäöü])").containsMatchIn(text) }
            ?: companyRx.find(text)?.let { it.groupValues[1].split(Regex("\\s+")).takeLast(2).joinToString(" ") }
        val date = dateRx.findAll(text).mapNotNull { m ->
            val (d, mo, y) = m.destructured
            val year = y.toInt().let { if (it < 100) 2000 + it else it }
            runCatching { LocalDate.of(year, mo.toInt(), d.toInt()) }.getOrNull()
        }.filter { it.year in 1990..LocalDate.now().year + 1 }.maxOrNull()
        if (kind == null && who == null) return null
        return listOfNotNull(kind ?: "Dokument", who, date?.let { "%d-%02d".format(it.year, it.monthValue) }).joinToString(" ")
    }
}
