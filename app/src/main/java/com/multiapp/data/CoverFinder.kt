package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.os.Build
import com.multiapp.data.formats.Book
import com.multiapp.data.formats.Comic
import com.multiapp.data.formats.CoverPick
import com.multiapp.data.formats.CoverPick.Px
import com.multiapp.data.formats.SevenZipOpen
import com.multiapp.data.formats.naturalOrder
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Covers for the library, found in the files themselves (see [CoverPick] for the picture maths):
 * 1. a real cover in the files (ComicInfo FrontCover page, cover.jpg inside the archive, cover.jpg / folder.jpg next to the series),
 * 2. optionally a cover from the internet ([OnlineCovers], off by default),
 * 3. else the best picture of the first chapter: note pages skipped, webtoon pieces joined, the biggest picture cut out.
 * Results are cached in cacheDir/smartcovers. Blocking; call off the main thread.
 */
object CoverFinder {
    private const val MAX_LOOK = 14

    // ------------------------------------------------------------------------------------------ pages of an archive

    private class Pages(val names: List<String>, private val zip: net.lingala.zip4j.ZipFile?, private val f: File, val comicInfo: String?) : Closeable {
        private val loaded = HashMap<Int, ByteArray>()
        private val zipNames: List<net.lingala.zip4j.model.FileHeader>? = zip?.fileHeaders?.associateBy { it.fileName }?.let { m -> names.map { m[it]!! } }
        private var idx7: List<Int> = emptyList()

        companion object {
            fun open(f: File): Pages? {
                val zipLike = runCatching { RandomAccessFile(f, "r").use { it.readInt() == 0x504B0304 } }.getOrDefault(false)
                if (zipLike) {
                    val z = net.lingala.zip4j.ZipFile(f)
                    if (z.isEncrypted) return null
                    val hs = z.fileHeaders.filter { !it.isDirectory }
                    val names = hs.map { it.fileName }.filter { isImg(it) }.sortedWith(naturalOrder)
                    val info = hs.firstOrNull { it.fileName.substringAfterLast('/').equals("ComicInfo.xml", true) && it.uncompressedSize < 2_000_000 }
                        ?.let { h -> runCatching { z.getInputStream(h).use { String(it.readBytes()) } }.getOrNull() }
                    return if (names.isEmpty()) null else Pages(names, z, f, info)
                }
                RandomAccessFile(f, "r").use { raf ->
                    val a = SevenZipOpen.open(raf) ?: return null
                    try {
                        val items = (0 until a.numberOfItems).mapNotNull { i ->
                            val p = a.getStringProperty(i, net.sf.sevenzipjbinding.PropID.PATH)?.replace('\\', '/') ?: return@mapNotNull null
                            if (a.getProperty(i, net.sf.sevenzipjbinding.PropID.IS_FOLDER) == true) null else i to p
                        }
                        val imgs = items.filter { isImg(it.second) }.sortedWith { x, y -> naturalOrder.compare(x.second, y.second) }
                        if (imgs.isEmpty()) return null
                        val infoIdx = items.firstOrNull { it.second.substringAfterLast('/').equals("ComicInfo.xml", true) }?.first
                        val info = infoIdx?.let { i -> val o = java.io.ByteArrayOutputStream(); a.extractSlow(i) { d -> if (o.size() < 2_000_000) o.write(d); d.size }; String(o.toByteArray()) }
                        return Pages(imgs.map { it.second }, null, f, info).also { it.idx7 = imgs.map { p -> p.first } }
                    } finally { runCatching { a.close() } }
                }
            }
            private fun isImg(p: String) = p.substringAfterLast('.', "").lowercase() in Comic.IMG && !p.substringAfterLast('/').startsWith(".") && !p.contains("__MACOSX")
        }

        val size get() = names.size

        /** Unpacks [want] pages in one go (RAR/7z are often solid: one pass instead of one per page). */
        fun preload(want: Collection<Int>) {
            if (zip != null) return
            val todo = want.filter { it in names.indices && it !in loaded }
            if (todo.isEmpty()) return
            RandomAccessFile(f, "r").use { raf ->
                val a = SevenZipOpen.open(raf) ?: return
                try {
                    val byArchive = todo.associateBy { idx7[it] }
                    var cur: java.io.ByteArrayOutputStream? = null
                    var curPage = -1
                    a.extract(byArchive.keys.sorted().toIntArray(), false, object : net.sf.sevenzipjbinding.IArchiveExtractCallback {
                        override fun getStream(index: Int, mode: net.sf.sevenzipjbinding.ExtractAskMode): net.sf.sevenzipjbinding.ISequentialOutStream? {
                            if (mode != net.sf.sevenzipjbinding.ExtractAskMode.EXTRACT) return null
                            val o = java.io.ByteArrayOutputStream(); cur = o; curPage = byArchive[index] ?: return null
                            return net.sf.sevenzipjbinding.ISequentialOutStream { d -> if (o.size() < 60_000_000) o.write(d); d.size }
                        }
                        override fun prepareOperation(mode: net.sf.sevenzipjbinding.ExtractAskMode) {}
                        override fun setOperationResult(r: net.sf.sevenzipjbinding.ExtractOperationResult) {
                            val o = cur
                            if (o != null && curPage >= 0) loaded[curPage] = o.toByteArray()
                            cur = null; curPage = -1
                        }
                        override fun setTotal(t: Long) {}
                        override fun setCompleted(c: Long) {}
                    })
                } finally { runCatching { a.close() } }
            }
        }

        fun bytes(i: Int): ByteArray? {
            loaded[i]?.let { return it }
            val z = zip
            if (z != null) return runCatching { z.getInputStream(zipNames!![i]).use { it.readBytes() } }.getOrNull()
            preload(listOf(i))
            return loaded[i]
        }

        /** The page that ComicInfo.xml marks as front cover, or one named cover/folder/front inside the archive. */
        fun realCover(): Int? {
            comicInfo?.let { x ->
                Regex("""<Page\b[^>]*>""", RegexOption.IGNORE_CASE).findAll(x).forEach { m ->
                    val t = m.value
                    if (Regex("""Type\s*=\s*"FrontCover"""", RegexOption.IGNORE_CASE).containsMatchIn(t))
                        Regex("""Image\s*=\s*"(\d+)"""", RegexOption.IGNORE_CASE).find(t)?.groupValues?.get(1)?.toIntOrNull()?.let { if (it in names.indices) return it }
                }
            }
            return names.indexOfFirst { Regex("""^(cover|folder|front|poster)\b""", RegexOption.IGNORE_CASE).containsMatchIn(it.substringAfterLast('/')) }.takeIf { it >= 0 }
        }

        override fun close() { loaded.clear() }
    }

    // ------------------------------------------------------------------------------------------ decoding

    /** A small copy of a picture [w] wide, and its real size. */
    private class Look(val page: Int, val px: Px, val ow: Int, val oh: Int) {
        val hash = CoverPick.dhash(px)
        val stats = CoverPick.stats(px)
    }

    private fun small(bytes: ByteArray, w: Int = CoverPick.W): Triple<Px, Int, Int>? = runCatching {
        var ow = 0; var oh = 0
        val bmp = ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))) { d, info, _ ->
            ow = info.size.width; oh = info.size.height
            val h = max(1, (oh.toLong() * w / max(1, ow)).toInt()).coerceAtMost(w * 60)
            d.setTargetSize(w, h); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val b = if (bmp.config != Bitmap.Config.ARGB_8888) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
        val p = IntArray(b.width * b.height); b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
        Triple(Px(b.width, b.height, p), ow, oh)
    }.getOrNull()

    /** Part [r] (in original pixels) of a picture, at most [maxW] wide. */
    private fun region(bytes: ByteArray, r: android.graphics.Rect, maxW: Int): Bitmap? {
        var sample = 1
        while (r.width() / (sample * 2) >= maxW) sample *= 2
        runCatching {
            @Suppress("DEPRECATION")
            val dec = if (Build.VERSION.SDK_INT >= 31) BitmapRegionDecoder.newInstance(bytes, 0, bytes.size) else BitmapRegionDecoder.newInstance(bytes, 0, bytes.size, false)
            try { return dec?.decodeRegion(r, BitmapFactory.Options().apply { inSampleSize = sample }) } finally { dec?.recycle() }
        }
        // formats the region decoder can't read (AVIF, GIF): decode smaller and cut
        return runCatching {
            var ow = 1
            val full = ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes))) { d, info, _ ->
                ow = info.size.width
                var s = 1; while (info.size.width / (s * 2) >= maxW * 2 && info.size.height / (s * 2) > 4000) s *= 2
                while (info.size.height / s > 16000) s *= 2
                d.setTargetSampleSize(s); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val k = full.width.toFloat() / ow
            val x = (r.left * k).toInt().coerceIn(0, full.width - 1); val y = (r.top * k).toInt().coerceIn(0, full.height - 1)
            Bitmap.createBitmap(full, x, y, (r.width() * k).toInt().coerceIn(1, full.width - x), (r.height() * k).toInt().coerceIn(1, full.height - y))
        }.getOrNull()
    }

    // ------------------------------------------------------------------------------------------ note pages seen before

    /** Hashes of the first and last pages of chapters. A page seen in two or more chapters (or series) is a note. */
    private object Seen {
        private var file: File? = null
        private val list = ArrayList<Pair<Long, Int>>()
        @Synchronized fun load(ctx: Context) {
            if (file != null) return
            val f = File(ctx.filesDir, "cover-notes.txt").also { file = it }
            runCatching { f.readLines().forEach { l -> l.split(' ').takeIf { it.size == 2 }?.let { list += it[0].toULong(16).toLong() to it[1].toInt() } } }
        }
        @Synchronized fun add(h: Long, chapter: File) {
            val id = chapter.absolutePath.hashCode()
            if (list.any { it.first == h && it.second == id }) return
            list += h to id
            while (list.size > 4000) list.removeAt(0)
        }
        @Synchronized fun known(h: Long): Boolean = list.filter { CoverPick.same(it.first, h) }.map { it.second }.distinct().size >= 2
        @Synchronized fun save() { runCatching { file?.writeText(list.joinToString("\n") { "${it.first.toULong().toString(16)} ${it.second}" }) } }
    }

    /** Remembers the first and last pages of [f], so pages that repeat across chapters are known as notes. */
    private fun remember(ctx: Context, f: File) {
        Seen.load(ctx)
        val pages = runCatching { Pages.open(f) }.getOrNull() ?: return
        pages.use { p ->
            val idx = edges(p.size)
            p.preload(idx)
            idx.forEach { i -> p.bytes(i)?.let { b -> small(b, 48)?.let { Seen.add(CoverPick.dhash(it.first), f) } } }
        }
    }

    private fun edges(n: Int) = ((0 until min(4, n)) + (max(0, n - 3) until n)).distinct()

    // ------------------------------------------------------------------------------------------ one chapter

    private class Chapter(val pages: Pages, val looks: List<Look>, val notes: Set<Int>, val strip: Boolean)

    private fun analyse(ctx: Context, f: File): Chapter? {
        Seen.load(ctx)
        val p = runCatching { Pages.open(f) }.getOrNull() ?: return null
        val idx = ((0 until min(MAX_LOOK, p.size)) + (max(0, p.size - 3) until p.size)).distinct()
        p.preload(idx)
        val looks = idx.mapNotNull { i -> p.bytes(i)?.let { b -> small(b)?.let { (px, ow, oh) -> Look(i, px, ow, oh) } } }
        // hashes are compared at the size remember() uses
        val h48 = looks.map { l -> p.bytes(l.page)?.let { b -> small(b, 48)?.first?.let { CoverPick.dhash(it) } } ?: l.hash }
        val edge = edges(p.size)
        looks.forEachIndexed { k, l -> if (l.page in edge) Seen.add(h48[k], f) }
        Seen.save()
        val notesIdx = CoverPick.notes(h48, looks.map { it.stats }, { Seen.known(it) }, total = p.size).map { looks[it].page }.toSet()
        // only notes at the very start or end; a note page in the middle is unusual and kept
        val strip = CoverPick.isStrip(looks.filter { it.page !in notesIdx }.map { it.ow to it.oh })
        return Chapter(p, looks, notesIdx, strip)
    }

    /** A place for a cover: parts of pages (original pixels) drawn below each other. */
    data class Spot(val parts: List<Pair<Int, android.graphics.Rect>>, val score: Double)

    /** Every good place in a chapter, best first. */
    private fun spots(c: Chapter): List<Spot> {
        val usable = c.looks.filter { it.page !in c.notes }.sortedBy { it.page }
        if (usable.isEmpty()) return emptyList()
        if (c.strip) {
            // the pages from the first real one on, joined into one strip (only pages that follow each other;
            // mostly white pieces in between belong to the strip even if they look like notes)
            val all = c.looks.sortedBy { it.page }
            val run = ArrayList<Look>()
            for (l in all.dropWhile { it.page != usable.first().page }) { if (run.isNotEmpty() && l.page != run.last().page + 1) break; run += l }
            val strip = CoverPick.Strip.join(run.map { it.page to it.px })
            val ps = CoverPick.panels(strip.px).ifEmpty { listOf(0 until strip.px.h) }
            return ps.map { r ->
                val (rect, s) = CoverPick.bestWindow(strip.px, r.first, r.last)
                val size = min(1.0, (r.last - r.first + 1).toDouble() / (strip.px.w * 1.5)).let { Math.pow(it, 0.75) }
                Spot(mapStrip(strip, run, rect), s * size)
            }.sortedByDescending { it.score }
        }
        return usable.map { l ->
            val pick = CoverPick.pickInPage(l.px)
            Spot(listOf(l.page to scaleRect(pick.rect, l)), pick.score)
        }.sortedByDescending { it.score }
    }

    private fun scaleRect(r: CoverPick.Rect, l: Look): android.graphics.Rect {
        val k = l.ow.toDouble() / l.px.w
        return android.graphics.Rect((r.x * k).roundToInt(), (r.y * k).roundToInt(), min(l.ow, ((r.x + r.w) * k).roundToInt()), min(l.oh, ((r.y + r.h) * k).roundToInt()))
    }

    private fun mapStrip(strip: CoverPick.Strip, run: List<Look>, r: CoverPick.Rect): List<Pair<Int, android.graphics.Rect>> =
        strip.pieces.mapNotNull { piece ->
            val y0 = max(r.y, piece.y); val y1 = min(r.y + r.h, piece.y + piece.h)
            if (y1 <= y0) return@mapNotNull null
            val l = run.first { it.page == piece.page }
            piece.page to scaleRect(CoverPick.Rect(r.x, y0 - piece.y, r.w, y1 - y0), l)
        }

    /** Draws a [Spot] [w] pixels wide. */
    private fun render(p: Pages, s: Spot, w: Int): Bitmap? {
        val parts = s.parts.mapNotNull { (page, r) -> p.bytes(page)?.let { b -> region(b, r, w) }?.let { it to r } }
        if (parts.isEmpty()) return null
        val srcW = parts.maxOf { it.second.width() }.coerceAtLeast(1)
        val k = w.toFloat() / srcW
        val h = parts.sumOf { (it.second.height() * k).roundToInt() }.coerceAtLeast(1)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out); val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        var y = 0
        for ((b, r) in parts) {
            val ph = (r.height() * k).roundToInt()
            cv.drawBitmap(b, null, android.graphics.Rect(0, y, w, y + ph), paint)
            y += ph
        }
        return out
    }

    /** A whole page; a long strip page only from its top, as tall as a cover. */
    private fun wholePage(p: Pages, i: Int, w: Int): Bitmap? = p.bytes(i)?.let { b ->
        runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(b))) { d, info, _ ->
                var s = 1; while (info.size.width / (s * 2) >= w) s *= 2
                while (info.size.height / s > 8000) s *= 2
                d.setTargetSampleSize(s); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }.getOrNull()?.let { bmp -> if (bmp.height > bmp.width * 16 / 10) Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.width * 16 / 10) else bmp }
    }

    // ------------------------------------------------------------------------------------------ caching

    private val gate = java.util.concurrent.Semaphore(2)

    private fun cached(ctx: Context, key: String, make: () -> Bitmap?): Bitmap? {
        val h = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).take(10).joinToString("") { "%02x".format(it) }
        val dir = File(ctx.cacheDir, "smartcovers").apply { mkdirs() }
        val f = File(dir, "$h.webp"); val none = File(dir, "$h.none")
        if (f.exists()) BitmapFactory.decodeFile(f.path)?.let { return it }
        if (none.exists()) return null
        // at most two at once: each one holds several pages in memory
        gate.acquire()
        val b = try {
            if (f.exists()) BitmapFactory.decodeFile(f.path) ?: runCatching { make() }.getOrNull() else runCatching { make() }.getOrNull()
        } finally { gate.release() }
        if (b == null) { runCatching { none.createNewFile() }; return null }
        runCatching {
            @Suppress("DEPRECATION")
            f.outputStream().use { b.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 85, it) }
        }
        return b
    }

    /** Forgets every found cover (after "Titelbilder neu suchen"). */
    fun clear(ctx: Context) {
        File(ctx.cacheDir, "smartcovers").deleteRecursively()
        File(ctx.cacheDir, "covers").deleteRecursively()
        version++
    }

    /** bumps when covers were cleared, so pictures reload */
    @Volatile var version = 0
        private set

    private fun sig(f: File) = "${f.absolutePath}:${f.length()}:${f.lastModified()}"

    // ------------------------------------------------------------------------------------------ public

    /** Cover of a comic series; null when nothing was found (a designed cover is shown then). */
    fun series(ctx: Context, s: Library.Series, w: Int = 400): Bitmap? {
        val chapters = s.items.filter { it.meta.comic }.map { it.file }
        if (chapters.isEmpty()) return null
        return cached(ctx, "series2:${s.key}:${sig(chapters.first())}:${chapters.size.coerceAtMost(3)}:${Store.prefs.coverWeb}:$w") {
            // 1. a real cover in the files
            for (f in chapters.take(2)) Pages.open(f)?.use { p -> p.realCover()?.let { i -> wholePage(p, i, w)?.let { return@cached it } } }
            folderCover(chapters, w)?.let { return@cached it }
            // 2. from the internet, when switched on
            OnlineCovers.auto(ctx, s.title, true)?.let { return@cached it }
            // 3. the best picture of the first chapters; other chapters' first and last pages show which pages are notes
            (listOf(chapters.getOrNull(1), chapters.getOrNull(2), chapters.lastOrNull()).filterNotNull().distinct() - chapters.first()).forEach { remember(ctx, it) }
            // look through the first three chapters and keep the best-scoring picture of all of them
            var best: Pair<Double, Bitmap>? = null
            for (f in chapters.take(3)) {
                val c = analyse(ctx, f) ?: continue
                c.pages.use { p ->
                    spots(c).firstOrNull()?.let { sp ->
                        if (best == null || sp.score > best!!.first) render(p, sp, w)?.let { b -> best?.second?.recycle(); best = sp.score to b }
                    }
                }
            }
            best?.second
        }
    }

    /** Picture of one chapter for lists and the chapter grid: the best picture cut out, or the first real page. */
    fun chapter(ctx: Context, f: File, w: Int = 256): Bitmap? {
        val firstReal = Store.prefs.chapterPic == 1
        return cached(ctx, "chapter2:${sig(f)}:$firstReal:$w") {
            // neighbouring chapters show which pages repeat
            Library.seriesOf(f)?.let { s ->
                val i = s.items.indexOfFirst { it.file.absolutePath == f.absolutePath }
                listOfNotNull(s.items.getOrNull(i - 1), s.items.getOrNull(i + 1)).forEach { remember(ctx, it.file) }
            }
            val c = analyse(ctx, f) ?: return@cached null
            c.pages.use { p ->
                if (firstReal) {
                    val i = (0 until p.size).firstOrNull { it !in c.notes } ?: 0
                    wholePage(p, i, w)
                } else spots(c).firstOrNull()?.let { render(p, it, w) } ?: wholePage(p, 0, w)
            }
        }
    }

    /** cover.jpg / folder.jpg next to the chapters, when that folder holds only this series. */
    private fun folderCover(chapters: List<File>, w: Int): Bitmap? {
        val dir = chapters.first().parentFile ?: return null
        if (chapters.any { it.parentFile != dir }) return null
        val files = dir.listFiles() ?: return null
        val pic = files.firstOrNull { it.isFile && it.nameWithoutExtension.lowercase() in setOf("cover", "folder", "poster", "front") && it.extension.lowercase() in Comic.IMG } ?: return null
        val books = files.count { it.isFile && (it.extension.lowercase() in Comic.EXT || it.extension.lowercase() in Book.EXT || it.extension.equals("pdf", true)) }
        if (books > chapters.size) return null
        return com.multiapp.data.formats.Images.decode(pic, w * 2)
    }

    /** Cover of a book: its own cover, else (if switched on) the first picture inside, else a PDF's first page if it is a picture; null = designed cover. */
    fun book(ctx: Context, f: File, title: String, w: Int = 400): Bitmap? {
        val pics = Store.prefs.bookPics
        return cached(ctx, "book:${sig(f)}:$pics:${Store.prefs.coverWeb}:$w") {
            val e = f.extension.lowercase()
            val own = runCatching { Book.open(f) }.getOrNull()?.use { b -> b.listedCover() }?.let { decodeBytes(it, w) }
            if (own != null) return@cached own
            OnlineCovers.auto(ctx, title, false)?.let { return@cached it }
            when {
                e == "pdf" -> com.multiapp.data.formats.Covers.load(ctx, f, w)?.takeIf { b ->
                    val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
                    !CoverPick.noteLike(CoverPick.stats(Px(b.width, b.height, px)))
                }
                e in Book.EXT || f.name.lowercase().endsWith(".fb2.zip") -> if (!pics) null else runCatching { Book.open(f) }.getOrNull()?.use { b ->
                    b.cover()?.let { bytes -> decodeBytes(bytes, w) }
                }
                else -> com.multiapp.data.formats.Covers.load(ctx, f, w)
            }
        }
    }

    private fun decodeBytes(b: ByteArray, w: Int): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(b))) { d, info, _ ->
            var s = 1; while (info.size.width / (s * 2) >= w) s *= 2
            d.setTargetSampleSize(s); d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }.getOrNull()

    // ------------------------------------------------------------------------------------------ picking by hand

    /** A suggestion for "Titelbild ändern": a small picture, where it is from, and how to get the bigger picture around it. */
    class Suggestion(val preview: Bitmap, val label: String, val file: File, val spot: Spot)

    /** The best places in a few chapters (first, second, middle, last), best first. */
    fun suggestions(ctx: Context, s: Library.Series, n: Int = 8): List<Suggestion> {
        val items = s.items.filter { it.meta.comic }
        val pick = listOfNotNull(items.getOrNull(0), items.getOrNull(1), items.getOrNull(items.size / 2), items.lastOrNull()).distinctBy { it.file.absolutePath }
        val out = ArrayList<Suggestion>()
        for (it in pick) {
            val c = analyse(ctx, it.file) ?: continue
            c.pages.use { p ->
                spots(c).take(3).forEach { sp ->
                    render(p, sp, 200)?.let { b ->
                        val ch = it.number?.let { n -> "Kap. " + LibNames.fmt(n) } ?: it.name
                        out += Suggestion(b, "$ch · S. ${sp.parts.first().first + 1}", it.file, sp)
                    }
                }
            }
        }
        return out.sortedByDescending { it.spot.score }.take(n)
    }

    /** The picture around a suggestion, for cutting out by hand: the whole page, or a piece of the strip. Returns the picture and the suggestion's place in it (0…1). */
    fun around(ctx: Context, sg: Suggestion, w: Int = 900): Pair<Bitmap, android.graphics.RectF>? {
        val p = Pages.open(sg.file) ?: return null
        p.use {
            val parts = sg.spot.parts
            if (parts.size == 1) {
                val (page, r) = parts.first()
                val b = p.bytes(page) ?: return null
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o)
                val ow = if (o.outWidth > 0) o.outWidth else r.right; val oh = if (o.outHeight > 0) o.outHeight else r.bottom
                // a tall strip page: only the part around the picture
                val top = if (oh > ow * 3) max(0, r.top - ow / 2) else 0
                val bottom = if (oh > ow * 3) min(oh, r.bottom + ow / 2) else oh
                val bmp = region(b, android.graphics.Rect(0, top, ow, bottom), w) ?: return null
                return bmp to android.graphics.RectF(r.left.toFloat() / ow, (r.top - top).toFloat() / (bottom - top), r.right.toFloat() / ow, (r.bottom - top).toFloat() / (bottom - top))
            }
            // across pieces: the pieces it touches, whole
            val whole = parts.map { (page, r) ->
                val b = p.bytes(page) ?: return null
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeByteArray(b, 0, b.size, o)
                page to android.graphics.Rect(0, 0, max(o.outWidth, r.right), max(o.outHeight, r.bottom))
            }
            val bmp = render(p, Spot(whole, 0.0), w) ?: return null
            val totalH = whole.sumOf { it.second.height() }.toFloat()
            val ww = whole.first().second.width().toFloat()
            var y0 = 0f; var start = 0f; var end = 0f
            whole.forEachIndexed { i, (_, full) ->
                val r = parts[i].second
                if (i == 0) start = y0 + r.top
                if (i == whole.lastIndex) end = y0 + r.bottom
                y0 += full.height()
            }
            val r0 = parts.first().second
            return bmp to android.graphics.RectF(r0.left / ww, start / totalH, r0.right / ww, end / totalH)
        }
    }
}
