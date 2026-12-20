package com.multiapp.data.scan

import org.json.JSONObject
import java.util.Locale

/** What leaves the scanner: file formats of the "Speichern und teilen" sheet. */
enum class ScanFormat(val label: String, val ext: String, val mime: String) {
    PDF("PDF", "pdf", "application/pdf"), JPG("JPG", "jpg", "image/jpeg"), PNG("PNG", "png", "image/png"),
    WORD("Word", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"), TEXT("Text", "txt", "text/plain"),
}

/** Formats for "Automatisch speichern" (as in Docs+). */
enum class AutoFormat(val label: String, val format: ScanFormat, val searchable: Boolean) {
    PDF("PDF", ScanFormat.PDF, false), PDF_TEXT("PDF mit Text", ScanFormat.PDF, true), JPG("JPG", ScanFormat.JPG, false), WORD("Word", ScanFormat.WORD, false),
}

/**
 * Scanner settings (Einstellungen › Dateien › Scanner). Every choice can also be "Wie zuletzt" (LAST),
 * then the value the person used last time is taken. Stored as "scan" inside the prefs JSON.
 */
data class ScanSet(
    val auto: Boolean = true,
    /** Preset name or LAST */
    val filter: String = Preset.AUTO.name,
    /** PaperSize name, LAST, or "" = by country (Letter in the USA/Canada …, A4 elsewhere) */
    val paper: String = "",
    /** ScanFormat name or LAST */
    val format: String = ScanFormat.PDF.name,
    /** ScanMode name or LAST */
    val mode: String = ScanMode.DOC.name,
    val searchable: Boolean = true,
    /** 0 Klein, 1 Mittel, 2 Hoch */
    val quality: Int = 1,
    /** Android folder (tree URI) for "Speichern"; "" = Dokumente/Scans */
    val dir: String = "",
    val dirName: String = "",
    val lastFilter: String = Preset.AUTO.name,
    val lastPaper: String = "",
    val lastFormat: String = ScanFormat.PDF.name,
    val lastMode: String = ScanMode.DOC.name,
    // p6-w3: "Automatisch speichern" (Docs+): every finished scan also goes to a folder by itself, off by default
    val autoSave: Boolean = false,
    /** Android folder (tree URI) for auto-save; "" = Dokumente/Scans */
    val autoDir: String = "",
    val autoDirName: String = "",
    /** AutoFormat name */
    val autoFormat: String = AutoFormat.PDF_TEXT.name,
    /** Page view in the review: 0 Raster, 1 Streifen, 2 Liste */
    val pageView: Int = 1,
) {
    fun autoFmt(): AutoFormat = runCatching { AutoFormat.valueOf(autoFormat) }.getOrDefault(AutoFormat.PDF_TEXT)

    private fun pick(v: String, last: String) = if (v == LAST) last else v

    fun startPreset(): Preset = runCatching { Preset.valueOf(pick(filter, lastFilter)) }.getOrDefault(Preset.AUTO)
    fun startPaper(country: String): PaperSize =
        runCatching { PaperSize.valueOf(pick(paper, lastPaper)) }.getOrElse { PaperSize.forCountry(country.ifBlank { Locale.getDefault().country }) }
    fun startFormat(): ScanFormat = runCatching { ScanFormat.valueOf(pick(format, lastFormat)) }.getOrDefault(ScanFormat.PDF)
    fun startMode(): ScanMode = runCatching { ScanMode.valueOf(pick(mode, lastMode)) }.getOrDefault(ScanMode.DOC)

    fun toJson(): JSONObject = JSONObject().put("auto", auto).put("filter", filter).put("paper", paper).put("format", format).put("mode", mode)
        .put("searchable", searchable).put("quality", quality).put("dir", dir).put("dirName", dirName)
        .put("lastFilter", lastFilter).put("lastPaper", lastPaper).put("lastFormat", lastFormat).put("lastMode", lastMode)
        .put("autoSave", autoSave).put("autoDir", autoDir).put("autoDirName", autoDirName).put("autoFormat", autoFormat).put("pageView", pageView)

    companion object {
        const val LAST = "LAST"
        /** Long side in pixels and JPEG quality for Klein, Mittel, Hoch. */
        val QUALITY = listOf(1400 to 70, 2200 to 82, 3000 to 92)
        fun from(o: JSONObject?): ScanSet {
            val d = ScanSet()
            if (o == null) return d
            return ScanSet(
                auto = o.optBoolean("auto", d.auto), filter = o.optString("filter", d.filter), paper = o.optString("paper", d.paper),
                format = o.optString("format", d.format), mode = o.optString("mode", d.mode), searchable = o.optBoolean("searchable", d.searchable),
                quality = o.optInt("quality", d.quality).coerceIn(0, 2), dir = o.optString("dir", d.dir), dirName = o.optString("dirName", d.dirName),
                lastFilter = o.optString("lastFilter", d.lastFilter), lastPaper = o.optString("lastPaper", d.lastPaper),
                lastFormat = o.optString("lastFormat", d.lastFormat), lastMode = o.optString("lastMode", d.lastMode),
                autoSave = o.optBoolean("autoSave", d.autoSave), autoDir = o.optString("autoDir", d.autoDir), autoDirName = o.optString("autoDirName", d.autoDirName),
                autoFormat = o.optString("autoFormat", d.autoFormat), pageView = o.optInt("pageView", d.pageView).coerceIn(0, 2),
            )
        }
    }
}
