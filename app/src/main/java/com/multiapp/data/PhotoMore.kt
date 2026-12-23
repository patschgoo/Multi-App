package com.multiapp.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * More from the photos (features 16A, 17C, 18 A+B), all offline:
 * „Vor 1 Jahr / 3 Jahren“ memories, search by place, date, text and things, „Ähnliche Fotos“ and „Unscharfe Fotos“.
 * The switches live in files/photo_more.json (part of the backup).
 */
object PhotoMore {
    const val FILE = "photo_more.json"

    data class Settings(
        /** memories on top of Galerie › Fotos (16A) */
        val memGallery: Boolean = true,
        /** a memory line on the Heute card (16A) */
        val memHeute: Boolean = true,
        /** „Ähnliche Fotos“ (18A, on from the start) */
        val similar: Boolean = true,
        /** „Unscharfe Fotos“ (18B, switchable, off at the start) */
        val blurry: Boolean = false,
        /** read while charging: places from GPS data, text, things (17C) */
        val places: Boolean = true,
        val text: Boolean = true,
        val things: Boolean = true,
        /** „Gleiche Person“: group faces of the same person (17 follow-up B), off until switched on */
        val faces: Boolean = false,
    )

    var settings by mutableStateOf(Settings())
        private set
    private var loaded = false

    fun load(ctx: Context): Settings {
        if (loaded) return settings
        loaded = true
        runCatching {
            val f = File(ctx.filesDir, FILE)
            if (f.exists()) {
                val o = JSONObject(f.readText()); val d = Settings()
                settings = Settings(o.optBoolean("memGallery", d.memGallery), o.optBoolean("memHeute", d.memHeute), o.optBoolean("similar", d.similar),
                    o.optBoolean("blurry", d.blurry), o.optBoolean("places", d.places), o.optBoolean("text", d.text), o.optBoolean("things", d.things), o.optBoolean("faces", d.faces))
            }
        }
        return settings
    }

    /** Reads photo_more.json again, e.g. after a backup was restored (re-check 3A). */
    fun reload(ctx: Context) { loaded = false; load(ctx) }

    fun set(ctx: Context, s: Settings) {
        load(ctx)
        val before = settings
        settings = s
        val o = JSONObject().put("memGallery", s.memGallery).put("memHeute", s.memHeute).put("similar", s.similar).put("blurry", s.blurry)
            .put("places", s.places).put("text", s.text).put("things", s.things).put("faces", s.faces)
        runCatching { SafeFile.write(File(ctx.filesDir, FILE), o.toString().toByteArray()) }
        // switched on: photos read while it was off are read again (re-check 7A)
        if ((s.text && !before.text) || (s.things && !before.things)) PhotoIndex.markUnread(ctx, s.text && !before.text, s.things && !before.things)
        PhotoIndex.schedule(ctx)
        // switched off: the faces and names are forgotten (nothing about faces stays on the phone)
        if (!s.faces) Faces.forget(ctx)
    }

    private fun day(m: Media): LocalDate = Instant.ofEpochMilli(m.time).atZone(ZoneId.systemDefault()).toLocalDate()

    // ------------------------------------------------------------------------------------------------ memories (16A)

    data class Memory(val years: Int, val day: LocalDate, val items: List<Media>) {
        val title: String get() = if (years == 1) "Vor 1 Jahr" else "Vor $years Jahren"
    }

    /** Photos from this day (±3 days) one, two … fifteen years ago; a year needs at least three photos. Newest year first. */
    fun memories(all: List<Media>, today: LocalDate): List<Memory> {
        val photos = all.filter { !it.video && !Gallery.isScreenshot(it) }
        if (photos.isEmpty()) return emptyList()
        val byYear = HashMap<Int, MutableList<Media>>()
        photos.forEach { m ->
            val d = day(m)
            // the ±3 days can cross New Year: 30 Dec 2024 is „vor 1 Jahr“ on 1 Jan 2026 (re-check 9A)
            for (years in (today.year - d.year - 1)..(today.year - d.year + 1)) {
                if (years !in 1..15) continue
                val target = runCatching { today.minusYears(years.toLong()) }.getOrNull() ?: continue
                if (Math.abs(ChronoUnit.DAYS.between(target, d)) <= 3) { byYear.getOrPut(years) { mutableListOf() }.add(m); break }
            }
        }
        return byYear.filter { it.value.size >= 3 }.map { (y, l) -> Memory(y, today.minusYears(y.toLong()), l.sortedBy { it.time }) }.sortedBy { it.years }
    }

    /** "Weihnachtsmarkt · 23 Fotos": an event that day, else the place, else the date. */
    fun memorySub(ctx: Context, m: Memory, events: List<Ev>): String {
        val ev = events.firstOrNull { e -> m.items.any { it.time in e.begin..e.end } }?.title?.trim()
        val place = if (ev == null) m.items.mapNotNull { PhotoIndex.info(ctx, it)?.place?.takeIf { p -> p >= 0 } }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key?.let { PhotoIndex.placeName(ctx, it)?.substringBefore(',') } else null
        return (ev ?: place ?: dateOf(m)) + " · " + com.multiapp.ui.anz(m.items.size, "Foto")
    }

    /** "23. Dez. 2025 · 23 Fotos": shown at once while [memorySub] looks for the place (it reads the photo index). */
    fun memoryDateSub(m: Memory): String = dateOf(m) + " · " + com.multiapp.ui.anz(m.items.size, "Foto")

    private fun dateOf(m: Memory) = if (Tr.en) "%2\$s %1\$d, %3\$d".format(m.day.dayOfMonth, MONTHS[m.day.monthValue - 1].take(3), m.day.year) else "%d. %s %d".format(m.day.dayOfMonth, MONTHS[m.day.monthValue - 1].take(3) + ".", m.day.year)

    // ------------------------------------------------------------------------------------------------ search (17C)

    val MONTHS = listOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")
    private val MONTH_ALIAS = mapOf("maerz" to 3, "jän" to 1, "jänner" to 1, "january" to 1, "february" to 2, "march" to 3, "may" to 5,
        "june" to 6, "july" to 7, "oct" to 10, "october" to 10, "dec" to 12, "december" to 12)

    /** A date the words describe: „Mai 2024“, „Sommer 2023“, „2022“, „Dezember“, „Weihnachten 2021“. Pure JVM. */
    data class DateQuery(val label: String, val test: (LocalDate) -> Boolean)

    fun dateQuery(q: String): DateQuery? {
        val words = q.lowercase().split(Regex("[\\s,./-]+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return null
        val year = words.mapNotNull { it.toIntOrNull() }.firstOrNull { it in 1900..2200 }
        val rest = words.filter { it.toIntOrNull() == null }
        if (rest.size > 1) return null
        val w = rest.firstOrNull()
        fun y(d: LocalDate) = year == null || d.year == year
        val ys = year?.let { " $it" } ?: ""
        if (w == null) return year?.let { yy -> DateQuery("$yy") { it.year == yy } }
        if (w.length >= 3) {
            val mo = MONTHS.indexOfFirst { it.lowercase().startsWith(w) }.takeIf { it >= 0 }?.plus(1) ?: MONTH_ALIAS[w]
            if (mo != null) return DateQuery(MONTHS[mo - 1] + ys) { it.monthValue == mo && y(it) }
        }
        return when {
            w.startsWith("frühling") || w.startsWith("fruehling") || w.startsWith("frühjahr") || w == "spring" -> DateQuery("Frühling$ys") { it.monthValue in 3..5 && y(it) }
            w.startsWith("sommer") || w == "summer" -> DateQuery("Sommer$ys") { it.monthValue in 6..8 && y(it) }
            w.startsWith("herbst") || w == "autumn" || w == "fall" -> DateQuery("Herbst$ys") { it.monthValue in 9..11 && y(it) }
            // winter 2023 = December 2023 to February 2024
            w.startsWith("winter") -> DateQuery("Winter$ys") { d ->
                (d.monthValue == 12 && (year == null || d.year == year)) || (d.monthValue <= 2 && (year == null || d.year == year + 1))
            }
            w.startsWith("weihnacht") || w == "christmas" || w == "xmas" -> DateQuery("Weihnachten$ys") { it.monthValue == 12 && it.dayOfMonth in 24..26 && y(it) }
            w.startsWith("silvester") -> DateQuery("Silvester$ys") { (it.monthValue == 12 && it.dayOfMonth == 31 || it.monthValue == 1 && it.dayOfMonth == 1) && (year == null || it.year == year || it.year == year + 1 && it.monthValue == 1) }
            w == "ostern" || w == "easter" -> DateQuery("Ostern$ys") { d -> val e = easter(d.year); Math.abs(ChronoUnit.DAYS.between(e, d)) <= 2 && y(d) }
            else -> null
        }
    }

    private fun easter(y: Int): LocalDate {
        val a = y % 19; val b = y / 100; val c = y % 100; val d = b / 4; val e = b % 4; val f = (b + 8) / 25; val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30; val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31; val dd = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(y, month, dd)
    }

    /** kinds of search hits; the chips of the search are built from these in [searchChips] */
    enum class Kind(val chip: String) {
        NAME("📁 Name"), PERSON("👤 Personen"), ANIMAL("🐾 Tiere"), THING("📦 Dinge"), PLACE("📍 Orte"), DATE("📅 Datum"), TEXT("🔤 Text")
    }

    data class Hit(val kind: Kind, val title: String, val items: List<Media>)

    /**
     * The chips over the search results. One place, so the follow-up about Personen/Tiere/Dinge only has to change this
     * (and [labelGroup]).
     */
    fun searchChips(hits: List<Hit>): List<Kind> = listOf(Kind.PERSON, Kind.ANIMAL, Kind.THING, Kind.PLACE, Kind.DATE, Kind.TEXT).filter { k -> hits.any { it.kind == k } }
        .let { if (hits.any { it.kind == Kind.NAME } && it.isNotEmpty()) listOf(Kind.NAME) + it else it }

    /** Everything [q] finds in [all]: names and albums, places, a date, text in photos, things in photos. */
    fun search(ctx: Context, q: String, all: List<Media>): List<Hit> {
        val query = q.trim()
        if (query.isEmpty()) return emptyList()
        val low = fold(query)
        val out = mutableListOf<Hit>()
        all.filter { it.name.contains(query, true) || it.bucket.contains(query, true) }.takeIf { it.isNotEmpty() }?.let { out += Hit(Kind.NAME, "Name oder Album", it) }
        dateQuery(query)?.let { dq -> all.filter { dq.test(day(it)) }.takeIf { it.isNotEmpty() }?.let { out += Hit(Kind.DATE, dq.label, it) } }
        if (low.length >= 2) {
            val idx = PhotoIndex.load(ctx)
            val photos = all.filter { !it.video }
            // places: town or country
            val byPlace = HashMap<Int, MutableList<Media>>()
            photos.forEach { m -> idx[m.id]?.place?.takeIf { it >= 0 }?.let { byPlace.getOrPut(it) { mutableListOf() }.add(m) } }
            val placeHits = byPlace.mapNotNull { (p, l) ->
                val name = PhotoIndex.placeName(ctx, p) ?: return@mapNotNull null
                if (fold(name).contains(low)) name to l else null
            }.groupBy({ it.first }, { it.second }).map { (n, ls) -> Hit(Kind.PLACE, n, ls.flatten().sortedByDescending { it.time }) }.sortedByDescending { it.items.size }
            out += placeHits.take(8)
            if (low.length >= 3) {
                photos.filter { m -> idx[m.id]?.text?.let { fold(it).contains(low) } == true }.takeIf { it.isNotEmpty() }
                    ?.let { out += Hit(Kind.TEXT, "Text: „$query“", it.sortedByDescending { x -> x.time }) }
                // things: German or English names of the labels
                val byLabel = HashMap<String, MutableList<Media>>()
                photos.forEach { m -> idx[m.id]?.labels?.forEach { (l, _) ->
                    val de = labelDe(l)
                    if (fold(EnglishWords.thing(de)).contains(low) || fold(l).contains(low)) byLabel.getOrPut(de) { mutableListOf() }.add(m)
                } }
                byLabel.entries.sortedByDescending { it.value.size }.take(8).forEach { (de, l) ->
                    val g = labelGroup(de)
                    out += Hit(kindOf(g), "${groupName(g)}: ${EnglishWords.thing(de)}", l.distinct().sortedByDescending { it.time })
                }
            }
            // „Personen“, „Tiere“, „Dinge“ as words find the whole group (17 follow-up A)
            WORDS[low]?.let { g -> groupPhotos(ctx, photos, g).takeIf { it.isNotEmpty() }?.let { out += Hit(kindOf(g), groupName(g), it) } }
            // named people (17 follow-up B, only when switched on)
            if (settings.faces) Faces.people(ctx, photos).filter { it.name.isNotBlank() && fold(it.name).contains(low) }.forEach { p ->
                out.add(0, Hit(Kind.PERSON, p.name, p.photos))
            }
        }
        return out
    }

    private val WORDS = mapOf("personen" to Group.PEOPLE, "person" to Group.PEOPLE, "menschen" to Group.PEOPLE, "leute" to Group.PEOPLE,
        "tiere" to Group.ANIMALS, "tier" to Group.ANIMALS, "dinge" to Group.THINGS, "people" to Group.PEOPLE, "persons" to Group.PEOPLE,
        "animals" to Group.ANIMALS, "animal" to Group.ANIMALS, "things" to Group.THINGS)

    fun kindOf(g: Group): Kind = when (g) { Group.PEOPLE -> Kind.PERSON; Group.ANIMALS -> Kind.ANIMAL; Group.THINGS -> Kind.THING }

    /** All photos of one group: people also from found faces when „Gleiche Person“ is on. */
    fun groupPhotos(ctx: Context, photos: List<Media>, g: Group): List<Media> {
        val idx = PhotoIndex.load(ctx)
        val faceIds = if (g == Group.PEOPLE && settings.faces) Faces.withFaces(ctx) else emptySet()
        return photos.filter { m -> m.id in faceIds || idx[m.id]?.labels?.any { labelGroup(labelDe(it.first)) == g } == true }.sortedByDescending { it.time }
    }

    /** For „Entdecken“: the kinds in one group (Hund, Katze …) with their photos, most photos first. */
    fun labelsOf(ctx: Context, photos: List<Media>, g: Group): List<Pair<String, List<Media>>> {
        val idx = PhotoIndex.load(ctx)
        val by = HashMap<String, MutableList<Media>>()
        photos.forEach { m -> idx[m.id]?.labels?.forEach { (l, _) ->
            val de = labelDe(l)
            if (labelGroup(de) == g) by.getOrPut(de) { mutableListOf() }.add(m)
        } }
        return by.map { (k, v) -> EnglishWords.thing(k) to v.distinctBy { it.id }.sortedByDescending { it.time } }.sortedByDescending { it.second.size }
    }

    private fun fold(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        .replace("ß", "ss")

    // ------------------------------------------------------------------------------------------------ labels

    /**
     * German names for the English labels of ML Kit's model, used up to index version 2 (photos read before keep them
     * until read again). New labels come in German from [ImageLabels] and [MlLabels] and pass through unchanged.
     */
    private val DE = mapOf(
        "Dog" to "Hund", "Cat" to "Katze", "Bird" to "Vogel", "Horse" to "Pferd", "Fish" to "Fisch", "Insect" to "Insekt", "Butterfly" to "Schmetterling",
        "Bear" to "Bär", "Cattle" to "Rind", "Pet" to "Haustier", "Duck" to "Ente", "Turtle" to "Schildkröte", "Shell" to "Muschel", "Bee" to "Biene",
        "Food" to "Essen", "Cake" to "Kuchen", "Bread" to "Brot", "Pizza" to "Pizza", "Fruit" to "Obst", "Vegetable" to "Gemüse", "Cookie" to "Keks",
        "Coffee" to "Kaffee", "Drink" to "Getränk", "Wine" to "Wein", "Beer" to "Bier", "Juice" to "Saft", "Dessert" to "Nachtisch", "Pasta" to "Nudeln",
        "Hot dog" to "Hotdog", "Sushi" to "Sushi", "Cheeseburger" to "Burger", "Hamburger" to "Burger", "Salad" to "Salat", "Egg" to "Ei", "Soup" to "Suppe",
        "Car" to "Auto", "Bicycle" to "Fahrrad", "Motorcycle" to "Motorrad", "Bus" to "Bus", "Train" to "Zug", "Airplane" to "Flugzeug", "Boat" to "Boot",
        "Vehicle" to "Fahrzeug", "Wheel" to "Rad", "Tire" to "Reifen", "Truck" to "Lastwagen", "Ship" to "Schiff",
        "Flower" to "Blume", "Plant" to "Pflanze", "Tree" to "Baum", "Grass" to "Gras", "Garden" to "Garten", "Forest" to "Wald", "Leaf" to "Blatt",
        "Beach" to "Strand", "Sea" to "Meer", "Lake" to "See", "River" to "Fluss", "Mountain" to "Berg", "Snow" to "Schnee", "Sky" to "Himmel",
        "Cloud" to "Wolken", "Sunset" to "Sonnenuntergang", "Waterfall" to "Wasserfall", "Desert" to "Wüste", "Rainbow" to "Regenbogen", "Ice" to "Eis",
        "Building" to "Gebäude", "Bridge" to "Brücke", "Church" to "Kirche", "Tower" to "Turm", "Skyscraper" to "Hochhaus", "Castle" to "Burg",
        "Monument" to "Denkmal", "Road" to "Straße", "Room" to "Zimmer", "Kitchen" to "Küche", "Bathroom" to "Bad", "Bed" to "Bett", "Couch" to "Sofa",
        "Chair" to "Stuhl", "Table" to "Tisch", "Desk" to "Schreibtisch", "Shelf" to "Regal", "Curtain" to "Vorhang", "Lampshade" to "Lampe",
        "Christmas" to "Weihnachten", "Fireworks" to "Feuerwerk", "Balloon" to "Luftballon", "Party" to "Party", "Wedding" to "Hochzeit", "Concert" to "Konzert",
        "Stadium" to "Stadion", "Swimming" to "Schwimmen", "Pool" to "Pool", "Skiing" to "Skifahren", "Surfing" to "Surfen", "Sports" to "Sport",
        "Musical instrument" to "Instrument", "Guitar" to "Gitarre", "Piano" to "Klavier", "Toy" to "Spielzeug", "Teddy bear" to "Teddy",
        "Computer" to "Computer", "Mobile phone" to "Handy", "Television" to "Fernseher", "Screenshot" to "Bildschirmfoto", "Clock" to "Uhr",
        "Glasses" to "Brille", "Sunglasses" to "Sonnenbrille", "Hat" to "Hut", "Shoe" to "Schuh", "Bag" to "Tasche", "Jacket" to "Jacke", "Jeans" to "Jeans",
        "Paper" to "Papier", "Poster" to "Plakat", "Receipt" to "Kassenzettel", "Menu" to "Speisekarte", "Book" to "Buch", "Flag" to "Fahne", "Map" to "Karte",
        "Selfie" to "Selfie", "Smile" to "Lächeln", "Baby" to "Baby", "Crowd" to "Menschenmenge", "Team" to "Gruppe", "Bride" to "Braut", "Beard" to "Bart",
        "Hair" to "Haare", "Hand" to "Hand", "Eyelash" to "Wimpern", "Ear" to "Ohr", "Child" to "Kind", "Person" to "Person", "Dance" to "Tanz",
    )

    fun labelDe(en: String): String = DE[en] ?: en

    /** back to English, for [EnglishWords.thing] */
    fun labelEn(de: String): String? = DE.entries.firstOrNull { it.value == de }?.key ?: MlLabels.english(de)

    /** People, animals or things: the follow-up for the person's note on 17 can split the „Dinge“ chip with this. */
    enum class Group { PEOPLE, ANIMALS, THINGS }

    private val PEOPLE = setOf("Selfie", "Lächeln", "Baby", "Menschenmenge", "Gruppe", "Braut", "Bart", "Haare", "Wimpern", "Ohr", "Kind", "Person", "Tanz", "Hand")
    private val ANIMALS = setOf("Hund", "Katze", "Vogel", "Pferd", "Fisch", "Insekt", "Schmetterling", "Bär", "Rind", "Haustier", "Ente", "Schildkröte", "Biene")

    fun labelGroup(de: String): Group = when (de) { in PEOPLE, in MlLabels.people -> Group.PEOPLE; in ANIMALS, in MlLabels.animals, in ImageLabels.animals -> Group.ANIMALS; else -> Group.THINGS }

    /** Personen, Tiere, Dinge (17 follow-up A) */
    fun groupName(g: Group): String = when (g) { Group.PEOPLE -> "Personen"; Group.ANIMALS -> "Tiere"; Group.THINGS -> "Dinge" }

    // ------------------------------------------------------------------------------------------------ similar and blurry (18)

    data class Similar(val items: List<Media>, val keep: Media) {
        val spanSec: Long get() = (items.last().time - items.first().time) / 1000
    }

    /**
     * Photos taken within 10 seconds of each other in the same folder that look alike (difference hash), the sharpest
     * one marked to keep. Reads small pictures of the candidates only.
     */
    fun similar(ctx: Context, all: List<Media>, stop: () -> Boolean = { false }): List<Similar> {
        val photos = all.filter { !it.video && !Gallery.isScreenshot(it) }.sortedBy { it.time }
        val runs = mutableListOf<MutableList<Media>>()
        var cur = mutableListOf<Media>()
        photos.forEach { m ->
            val last = cur.lastOrNull()
            if (last != null && m.time - last.time <= 10_000 && m.bucketId == last.bucketId) cur.add(m)
            else { if (cur.size > 1) runs += cur; cur = mutableListOf(m) }
        }
        if (cur.size > 1) runs += cur
        val out = mutableListOf<Similar>()
        for (run in runs.asReversed()) {
            if (stop()) break
            val shots = run.mapNotNull { m ->
                val b = runCatching { ctx.contentResolver.loadThumbnail(m.uri, android.util.Size(320, 320), null) }.getOrNull() ?: return@mapNotNull null
                try { Triple(m, PhotoIndex.dHash(b), PhotoIndex.info(ctx, m)?.sharp?.takeIf { it >= 0 } ?: PhotoIndex.sharpness(b)) } finally { b.recycle() }
            }
            // split the run where a picture stops looking like the one before
            var group = mutableListOf<Triple<Media, Long, Float>>()
            fun flush() {
                if (group.size > 1) out += Similar(group.map { it.first }, group.maxByOrNull { it.third }!!.first)
                group = mutableListOf()
            }
            shots.forEach { s ->
                val prev = group.lastOrNull()
                if (prev != null && java.lang.Long.bitCount(prev.second xor s.second) > 14) flush()
                group.add(s)
            }
            flush()
        }
        return out
    }

    /** below this the photo counts as blurry (variance of the Laplacian on 320 px) */
    const val BLUR_LIMIT = 30f

    /** Blurry photos among those the phone has read already (see [PhotoIndex]). */
    fun blurry(ctx: Context, all: List<Media>): List<Media> {
        val idx = PhotoIndex.load(ctx)
        return all.filter { m -> !m.video && !Gallery.isScreenshot(m) && idx[m.id]?.let { it.mtime == m.time && it.sharp in 0f..BLUR_LIMIT } == true }
            .sortedByDescending { it.time }
    }
}
