package com.multiapp.data

/**
 * Pure rules for the library: chapter numbers and series names from file names, and parsing of the
 * series fields found inside comics and books. No Android here, so it is unit-tested on the JVM.
 */
object LibNames {
    private val SITE = Regex("^(?:www\\.)?[\\w-]+(?:\\.[\\w-]+)*\\.(?:com|net|org|io|me|to|cc|co|info|xyz|site|online|club|top|de|tv|ru|fun|link|app|lol|vip)[ _.-]+", RegexOption.IGNORE_CASE)
    private val HASH = Regex("[ _.-]+[0-9a-f]{5,10}$", RegexOption.IGNORE_CASE)
    private val CHAPTER = Regex("(?:chapter|chap|ch|kapitel|kap|episode|ep|issue|#|第)\\.?\\s*(\\d+(?:[.,-]\\d+)?)", RegexOption.IGNORE_CASE)
    private val CHAPTER_TAIL = Regex("[\\s_.-]*(?:chapter|chap|ch|kapitel|kap|episode|ep|issue|vol|volume|band|tome|#|第)\\.?\\s*\\d.*$", RegexOption.IGNORE_CASE)
    private val LAST_NUM = Regex("(\\d+(?:[.,]\\d+)?)(?!.*\\d)")

    /** Folder names that say nothing about the series (downloads, book folders, storage roots). */
    private val GENERIC = setOf(
        "download", "downloads", "documents", "dokumente", "books", "book", "bücher", "buecher", "ebooks", "ebook", "e-books", "e-book",
        "comics", "comic", "manga", "mangas", "webtoon", "webtoons", "telegram", "whatsapp documents", "documents telegram", "0",
        "emulated", "sdcard", "storage", "bluetooth", "readera", "moon+ reader", "library", "bibliothek", "lesen", "reading", "cbz", "epub",
    )

    fun isGenericFolder(name: String): Boolean {
        val n = name.trim().lowercase()
        return n.isEmpty() || n in GENERIC || Regex("^[0-9a-f]{4}-[0-9a-f]{4}$").matches(n) || n.startsWith(".")
    }

    /** "www.mangagoku.com_Chapter 87_f05a2b.cbz" → "Chapter 87" */
    fun clean(fileName: String): String {
        var n = fileName.substringBeforeLast('.').let { if (it.lowercase().endsWith(".fb2")) it.dropLast(4) else it }
        n = n.replace(SITE, "")
        n = n.replace(HASH, "")
        return n.replace('_', ' ').replace(Regex("\\s+"), " ").trim()
    }

    /** Text to number: "87", "11-1" → 11.1, "3,5" → 3.5 */
    fun num(s: String?): Double? {
        val t = s?.trim()?.replace(',', '.')?.replace('-', '.') ?: return null
        if (t.isEmpty()) return null
        return t.toDoubleOrNull() ?: Regex("\\d+(?:\\.\\d+)?").find(t)?.value?.toDoubleOrNull()
    }

    /** The chapter (or issue, volume) number in a file name, or null. */
    fun chapterNo(fileName: String): Double? {
        val n = clean(fileName)
        CHAPTER.find(n)?.let { return num(it.groupValues[1]) }
        return LAST_NUM.find(n)?.let { num(it.groupValues[1]) }
    }

    /** The series part of a file name ("One Piece - Chapter 12" → "One Piece"), or null when only a chapter is left. */
    fun seriesFromName(fileName: String): String? {
        var n = clean(fileName).replace(CHAPTER_TAIL, "")
        n = n.replace(Regex("[\\s_.-]+\\d+(?:[.,]\\d+)?$"), "")
        n = n.trim(' ', '-', '_', '.', '–', ',', '(', '[')
        return n.takeIf { it.length >= 2 && it.any { c -> c.isLetter() } }
    }

    /** "87" for 87.0, "11.1" for 11.1 */
    fun fmt(d: Double): String = if (d == Math.floor(d) && d < 1e9) d.toLong().toString() else d.toString().trimEnd('0')

    /** Normalised key, so "The Joseon Prince" and "the joseon prince " are one series. */
    fun key(title: String): String = "s:" + title.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { title.lowercase().trim() }

    /** Fields of a ComicInfo.xml: series, number, title, volume, writer. */
    data class Info(val series: String = "", val number: Double? = null, val title: String = "", val volume: Int? = null, val author: String = "")

    private fun tag(xml: String, name: String): String =
        Regex("<$name(?:\\s[^>]*)?>([\\s\\S]*?)</$name>", RegexOption.IGNORE_CASE).find(xml)?.groupValues?.get(1)?.let(::unescape)?.trim() ?: ""

    private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'").replace("&#39;", "'").replace("&amp;", "&")

    fun comicInfo(xml: String): Info = Info(
        series = tag(xml, "Series"), number = num(tag(xml, "Number")), title = tag(xml, "Title"),
        volume = tag(xml, "Volume").toIntOrNull(), author = tag(xml, "Writer"),
    )

    /** Series from an EPUB's package file (Calibre meta or EPUB 3 belongs-to-collection). */
    fun epubInfo(opf: String): Info {
        fun metaContent(name: String): String {
            val m = Regex("<(?:\\w+:)?meta\\s[^>]*>", RegexOption.IGNORE_CASE).findAll(opf).map { it.value }
                .firstOrNull { Regex("name\\s*=\\s*\"$name\"", RegexOption.IGNORE_CASE).containsMatchIn(it) } ?: return ""
            return Regex("content\\s*=\\s*\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(m)?.groupValues?.get(1)?.let(::unescape)?.trim() ?: ""
        }
        var series = metaContent("calibre:series")
        var number = num(metaContent("calibre:series_index"))
        if (series.isEmpty()) {
            val coll = Regex("<(?:\\w+:)?meta\\s([^>]*property\\s*=\\s*\"belongs-to-collection\"[^>]*)>([^<]*)<", RegexOption.IGNORE_CASE).find(opf)
            if (coll != null) {
                series = unescape(coll.groupValues[2]).trim()
                val id = Regex("id\\s*=\\s*\"([^\"]+)\"").find(coll.groupValues[1])?.groupValues?.get(1)
                if (id != null) number = num(Regex("<(?:\\w+:)?meta\\s[^>]*refines\\s*=\\s*\"#$id\"[^>]*property\\s*=\\s*\"group-position\"[^>]*>([^<]*)<", RegexOption.IGNORE_CASE)
                    .find(opf)?.groupValues?.get(1))
            }
        }
        val title = Regex("<dc:title[^>]*>([\\s\\S]*?)</dc:title>", RegexOption.IGNORE_CASE).find(opf)?.groupValues?.get(1)?.let(::unescape)?.trim() ?: ""
        val author = Regex("<dc:creator[^>]*>([\\s\\S]*?)</dc:creator>", RegexOption.IGNORE_CASE).find(opf)?.groupValues?.get(1)?.let(::unescape)?.trim() ?: ""
        return Info(series, number, title, null, author)
    }

    /** Series from an FB2 book (&lt;sequence name="" number=""/&gt; in title-info). */
    fun fb2Info(xml: String): Info {
        val head = xml.substringBefore("</title-info>")
        val seq = Regex("<sequence\\s([^>]*)/?>", RegexOption.IGNORE_CASE).find(head)?.groupValues?.get(1) ?: ""
        val series = Regex("name\\s*=\\s*\"([^\"]*)\"").find(seq)?.groupValues?.get(1)?.let(::unescape)?.trim() ?: ""
        val number = num(Regex("number\\s*=\\s*\"([^\"]*)\"").find(seq)?.groupValues?.get(1))
        val title = tag(head, "book-title")
        val author = Regex("<author>([\\s\\S]*?)</author>", RegexOption.IGNORE_CASE).find(head)?.groupValues?.get(1)?.let { a ->
            listOf(tag(a, "first-name"), tag(a, "last-name")).filter { it.isNotBlank() }.joinToString(" ")
        } ?: ""
        return Info(series, number, title, null, author)
    }

    /** Letters and digits only, for comparing titles. */
    fun norm(s: String): String = s.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** Whether a title found online is the same series (equal after tidying, or nearly all words shared). */
    fun sameTitle(want: String, found: String): Boolean {
        val a = norm(want); val b = norm(found)
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val wa = a.split(' ').toSet(); val wb = b.split(' ').toSet()
        return wa.intersect(wb).size.toDouble() / wa.union(wb).size >= 0.8
    }
}
