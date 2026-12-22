package com.multiapp.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Everything about how the app looks and feels (customization picks of 2026-12-17).
 * Stored as its own JSON object "look" in data.json; every field has a default, so old data loads.
 */
data class Look(
    // Colours
    /** take colours from the phone's wallpaper (Android 12+) */
    val dynamic: Boolean = false,
    /** 0 Lebhaft, 1 Pastell, 2 Neutral, 3 Mono */
    val colorStyle: Int = 0,
    /** let the phone's wallpaper show through the app */
    val seeThrough: Boolean = false,
    /** how much of the wallpaper shows, 0.1..0.9 */
    val seeAmount: Float = 0.5f,
    /** „Durchsichtig“: pages and sheets over the app blur what is behind (second check 18B) instead of being solid */
    val frost: Boolean = true,
    /** dark background colour from a design (0 = computed from the accent) */
    val bg: Int = 0,
    /** soft accent gradient at the top of the start page */
    val gradient: Boolean = false,
    // Shapes and text
    /** corner radius of cards and tiles in dp (default 20) */
    val corners: Int = 20,
    /** 0 System, 1 Rund, 2 Serif, 3 Mono */
    val font: Int = 0,
    /** text size just for this app, 0.8..1.4 */
    val textScale: Float = 1f,
    // Start page
    /** 0 neutral tiles, 1 tiles tinted in their colour */
    val tileStyle: Int = 0,
    /** own tile colours (Mod name -> ARGB) */
    val tileColors: Map<String, Int> = emptyMap(),
    /** own tile symbols (Mod name -> symbol key, see TileIcons) */
    val tileIcons: Map<String, String> = emptyMap(),
    /** 0 two columns, 1 three columns, 2 list */
    val homeLayout: Int = 0,
    /** 0 small, 1 medium, 2 large (two-column layout) */
    val tileSize: Int = 1,
    /** Heute card: 0 detailed, 1 compact */
    val cardStyle: Int = 0,
    /** order of the Heute card parts: ev (Termine), tk (Aufgaben), nt (Notiz), cd (Countdown), rd (Weiterlesen),
     *  hb (Gewohnheiten), al (Nächster Wecker), bd (Geburtstage) — the last three are switched in data.HomeExtras */
    val cardOrder: List<String> = listOf("we", "cd", "ev", "tk", "nt", "rd", "hb", "al", "bd", "mm"),
    val greet: Boolean = false,
    val name: String = "",
    // App icon (data.AppIcons)
    /** shape: 0 Kacheln, 1 Blüte, 2 Symbole, 3 Stapel, 4 Monogramm */
    val iconShape: Int = 2,
    /** background: 0 Farbe, 1 Dunkel, 2 Hell, 3 Verlauf, 4 Neon, 5 Transparent */
    val iconStyle: Int = 0,
    /** index into ui.Accents */
    val iconColor: Int = 0,
    // Calendar
    /** month view marks: 0 dots, 1 bars, 2 titles */
    val calMarks: Int = 0,
    val weekendTint: Boolean = false,
    val dimPast: Boolean = false,
    // Notes
    /** 0 tiles, 1 list, 2 large */
    val notesView: Int = 0,
    /** preview lines: 0 one, 1 three, 2 all */
    val notePreview: Int = 1,
    val noteColors: Boolean = true,
    /** 0 changed, 1 created, 2 A–Z */
    val noteSort: Int = 0,
    // Widgets
    /** widget background opacity 0.0..1.0 */
    val wAlpha: Float = 1f,
    /** 0 like the app, 1 light, 2 dark */
    val wTheme: Int = 0,
    /** 0 the app's colours (Hell/Dunkel and accent), 1 as before (phone's light/dark, blue) */
    val wColors: Int = 0,
    val wText: Float = 1f,
    /** default style of new widgets: 0 Fläche, 1 Glas, 2 Ohne Hintergrund, 3 Kontur, 4 Farben vom Hintergrundbild */
    val wStyle: Int = 1,
    /** corners of the widgets: -1 like Einstellungen › Aussehen › Ecken, else 0 Eckig, 2 Leicht, 4 Rund (pick 4A + note) */
    val wCorner: Int = -1,
    /** App-Widgets (1 × 1): 0 tile with the name below, 1 name inside, 2 round and see-through (default) */
    val wTile: Int = 2,
    /** App-Widgets: 0 dark or light like the app, 1 always light, 2 always dark */
    val wTileTheme: Int = 0,
    // Calculator
    /** 0 round, 1 square, 2 flat */
    val keyStyle: Int = 0,
    val keyVibrate: Boolean = false,
    val keySound: Boolean = false,
    val decimalPoint: Boolean = Tr.en,
    /** 0 auto, else fixed number of decimals */
    val decimals: Int = 0,
    // Feel
    /** 0 off, 1 fast, 2 normal, 3 playful */
    val anim: Int = 2,
    val haptics: Boolean = false,
    /** 0 light, 1 medium, 2 strong */
    val hapticStrength: Int = 1,
    val swipeModules: Boolean = false,
    val confetti: Boolean = false,
    /** list rows: 0 Flach (thin lines, default), 1 Karten */
    val listStyle: Int = 0,
    /** notification colour: 0 the area's tile colour, 1 the accent colour */
    val notifColor: Int = 0,
    /** coloured notes in dark mode: 0 Kräftig (pastels), 1 Dunkel, 2 Streifen, 3 Zart (default) */
    val noteDark: Int = 3,
    /** tapping a habit: 0 nothing new (default), 1 full detail page, 2 simple page */
    val habitTap: Int = 0,
    /** own saved designs */
    val designs: List<Design> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("dynamic", dynamic).put("colorStyle", colorStyle).put("seeThrough", seeThrough).put("seeAmount", seeAmount.toDouble()).put("frost", frost)
        .put("gradient", gradient).put("bg", bg).put("corners", corners).put("font", font).put("textScale", textScale.toDouble())
        .put("tileStyle", tileStyle).put("tileColors", JSONObject(tileColors as Map<*, *>)).put("tileIcons", JSONObject(tileIcons as Map<*, *>))
        .put("homeLayout", homeLayout).put("tileSize", tileSize).put("cardStyle", cardStyle).put("cardOrder", JSONArray(cardOrder))
        .put("greet", greet).put("name", name).put("iconShape", iconShape).put("iconStyle", iconStyle).put("iconColor", iconColor)
        .put("calMarks", calMarks).put("weekendTint", weekendTint).put("dimPast", dimPast)
        .put("notesView", notesView).put("notePreview", notePreview).put("noteColors", noteColors).put("noteSort", noteSort)
        .put("wAlpha", wAlpha.toDouble()).put("wTheme", wTheme).put("wColors", wColors).put("wText", wText.toDouble()).put("wStyle", wStyle).put("wCorner", wCorner).put("wTile", wTile).put("wTileTheme", wTileTheme)
        .put("keyStyle", keyStyle).put("keyVibrate", keyVibrate).put("keySound", keySound).put("decimalPoint", decimalPoint).put("decimals", decimals)
        .put("anim", anim).put("haptics", haptics).put("hapticStrength", hapticStrength).put("swipeModules", swipeModules).put("confetti", confetti)
        .put("listStyle", listStyle).put("notifColor", notifColor).put("noteDark", noteDark).put("habitTap", habitTap)
        .put("designs", JSONArray(designs.map { it.toJson() }))

    companion object {
        /** Highest "Wie viel durchscheint" value; saved values above it are lowered when read. */
        const val SEE_MAX = .7f

        fun from(o: JSONObject?): Look {
            if (o == null) return Look()
            val d = Look()
            fun f(k: String, def: Float) = o.optDouble(k, def.toDouble()).toFloat()
            fun ints(k: String) = o.optJSONObject(k)?.let { m -> m.keys().asSequence().associateWith { m.getInt(it) } }
            fun strs(k: String) = o.optJSONObject(k)?.let { m -> m.keys().asSequence().associateWith { m.getString(it) } }
            return Look(
                dynamic = o.optBoolean("dynamic", d.dynamic), colorStyle = o.optInt("colorStyle", d.colorStyle),
                seeThrough = o.optBoolean("seeThrough", d.seeThrough), seeAmount = f("seeAmount", d.seeAmount).coerceIn(.1f, SEE_MAX), frost = o.optBoolean("frost", d.frost),
                gradient = o.optBoolean("gradient", d.gradient), bg = o.optInt("bg", d.bg), corners = o.optInt("corners", d.corners),
                font = o.optInt("font", d.font), textScale = f("textScale", d.textScale),
                tileStyle = o.optInt("tileStyle", d.tileStyle), tileColors = ints("tileColors") ?: d.tileColors, tileIcons = strs("tileIcons") ?: d.tileIcons,
                homeLayout = o.optInt("homeLayout", d.homeLayout), tileSize = o.optInt("tileSize", d.tileSize),
                cardStyle = o.optInt("cardStyle", d.cardStyle),
                cardOrder = o.optJSONArray("cardOrder")?.let { a -> (0 until a.length()).map { a.getString(it) } }?.let { l -> (if ("we" in l) l else listOf("we") + l).let { x -> x + d.cardOrder.filter { it !in x } } } ?: d.cardOrder,
                greet = o.optBoolean("greet", d.greet), name = o.optString("name", d.name),
                // Before 2026-12 there was only the tile shape: a changed icon stays tiles, an untouched one gets the new default
                iconShape = o.optInt("iconShape", if (o.optInt("iconStyle", 0) != 0 || o.optInt("iconColor", 0) != 0) 0 else d.iconShape),
                iconStyle = o.optInt("iconStyle", d.iconStyle), iconColor = o.optInt("iconColor", d.iconColor),
                calMarks = o.optInt("calMarks", d.calMarks), weekendTint = o.optBoolean("weekendTint", d.weekendTint), dimPast = o.optBoolean("dimPast", d.dimPast),
                notesView = o.optInt("notesView", d.notesView), notePreview = o.optInt("notePreview", d.notePreview),
                noteColors = o.optBoolean("noteColors", d.noteColors), noteSort = o.optInt("noteSort", d.noteSort),
                wAlpha = f("wAlpha", d.wAlpha), wTheme = o.optInt("wTheme", d.wTheme), wColors = o.optInt("wColors", d.wColors), wText = f("wText", d.wText), wStyle = o.optInt("wStyle", d.wStyle), wCorner = o.optInt("wCorner", d.wCorner), wTile = o.optInt("wTile", d.wTile).coerceIn(0, 2), wTileTheme = o.optInt("wTileTheme", d.wTileTheme).coerceIn(0, 2),
                keyStyle = o.optInt("keyStyle", d.keyStyle), keyVibrate = o.optBoolean("keyVibrate", d.keyVibrate), keySound = o.optBoolean("keySound", d.keySound),
                decimalPoint = o.optBoolean("decimalPoint", d.decimalPoint), decimals = o.optInt("decimals", d.decimals),
                anim = o.optInt("anim", d.anim), haptics = o.optBoolean("haptics", d.haptics), hapticStrength = o.optInt("hapticStrength", d.hapticStrength),
                swipeModules = o.optBoolean("swipeModules", d.swipeModules), confetti = o.optBoolean("confetti", d.confetti),
                listStyle = o.optInt("listStyle", d.listStyle), notifColor = o.optInt("notifColor", d.notifColor),
                noteDark = o.optInt("noteDark", d.noteDark), habitTap = o.optInt("habitTap", d.habitTap),
                designs = o.optJSONArray("designs")?.let { a -> (0 until a.length()).mapNotNull { runCatching { Design.from(a.getJSONObject(it)) }.getOrNull() } } ?: d.designs,
            )
        }
    }
}

/**
 * A design: background tone, accent and shape in one bundle (Einstellungen › Designs).
 * [bg] is the dark background colour (0 = computed from the accent).
 */
data class Design(
    val name: String,
    val accent: Int,
    val black: Boolean = false,
    val bg: Int = 0,
    val colorStyle: Int = 0,
    val corners: Int = 20,
    val font: Int = 0,
    val tileStyle: Int = 0,
    val gradient: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject().put("n", name).put("a", accent).put("k", black).put("bg", bg).put("s", colorStyle)
        .put("r", corners).put("f", font).put("t", tileStyle).put("g", gradient)

    /** Short text to share: MA-THEME-<base64 json> */
    fun code(): String = "MA-THEME-" + android.util.Base64.encodeToString(toJson().toString().toByteArray(), android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE)

    companion object {
        fun from(o: JSONObject) = Design(
            o.getString("n"), o.getInt("a"), o.optBoolean("k"), o.optInt("bg"), o.optInt("s"),
            o.optInt("r", 20).coerceIn(0, 32), o.optInt("f").coerceIn(0, 3), o.optInt("t").coerceIn(0, 1), o.optBoolean("g"),
        )

        fun fromCode(text: String): Design? = runCatching {
            val raw = text.trim().substringAfter("MA-THEME-")
            from(JSONObject(String(android.util.Base64.decode(raw, android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE))))
        }.getOrNull()

        /** Built-in designs. */
        val builtins = listOf(
            Design("Standard", 0xFF3755C3.toInt()),
            Design("Ozean", 0xFF00838F.toInt(), bg = 0xFF0B1A22.toInt(), gradient = true),
            Design("Wald", 0xFF2E7D32.toInt(), bg = 0xFF0F1A12.toInt(), corners = 24),
            Design("Abendrot", 0xFFE65100.toInt(), bg = 0xFF1D1214.toInt(), gradient = true, tileStyle = 1),
            Design("Graphit", 0xFF757575.toInt(), black = true, colorStyle = 3, corners = 12),
            Design("Lavendel", 0xFF6A3FB5.toInt(), bg = 0xFF17131F.toInt(), colorStyle = 1, font = 1, corners = 28),
        )
    }
}
