package com.multiapp.data

import java.time.ZoneId

/** Places for the world clock, offline: well-known cities with German names, plus every time zone of the phone. */
object Cities {
    private val RAW = """
        Abu Dhabi|Asia/Dubai, Accra|Africa/Accra, Addis Abeba|Africa/Addis_Ababa, Adelaide|Australia/Adelaide, Algier|Africa/Algiers,
        Almaty|Asia/Almaty, Amman|Asia/Amman, Amsterdam|Europe/Amsterdam, Anchorage|America/Anchorage, Ankara|Europe/Istanbul,
        Antalya|Europe/Istanbul, Athen|Europe/Athens, Atlanta|America/New_York, Auckland|Pacific/Auckland, Bagdad|Asia/Baghdad,
        Baku|Asia/Baku, Bali|Asia/Makassar, Bangkok|Asia/Bangkok, Barcelona|Europe/Madrid, Basel|Europe/Zurich, Peking|Asia/Shanghai,
        Beirut|Asia/Beirut, Belgrad|Europe/Belgrade, Berlin|Europe/Berlin, Bern|Europe/Zurich, Bogotá|America/Bogota, Boston|America/New_York,
        Brasília|America/Sao_Paulo, Bratislava|Europe/Bratislava, Brisbane|Australia/Brisbane, Brüssel|Europe/Brussels, Budapest|Europe/Budapest,
        Buenos Aires|America/Argentina/Buenos_Aires, Bukarest|Europe/Bucharest, Kairo|Africa/Cairo, Calgary|America/Edmonton,
        Kapstadt|Africa/Johannesburg, Caracas|America/Caracas, Casablanca|Africa/Casablanca, Chicago|America/Chicago, Colombo|Asia/Colombo,
        Dakar|Africa/Dakar, Dallas|America/Chicago, Damaskus|Asia/Damascus, Daressalam|Africa/Dar_es_Salaam, Darwin|Australia/Darwin,
        Delhi|Asia/Kolkata, Denver|America/Denver, Detroit|America/Detroit, Dhaka|Asia/Dhaka, Doha|Asia/Qatar, Dubai|Asia/Dubai,
        Dublin|Europe/Dublin, Düsseldorf|Europe/Berlin, Edinburgh|Europe/London, Frankfurt|Europe/Berlin, Genf|Europe/Zurich,
        Graz|Europe/Vienna, Guatemala-Stadt|America/Guatemala, Hamburg|Europe/Berlin, Hanoi|Asia/Bangkok, Havanna|America/Havana,
        Helsinki|Europe/Helsinki, Ho-Chi-Minh-Stadt|Asia/Ho_Chi_Minh, Hongkong|Asia/Hong_Kong, Honolulu|Pacific/Honolulu, Houston|America/Chicago,
        Innsbruck|Europe/Vienna, Islamabad|Asia/Karachi, Istanbul|Europe/Istanbul, Jakarta|Asia/Jakarta, Jerusalem|Asia/Jerusalem,
        Johannesburg|Africa/Johannesburg, Kabul|Asia/Kabul, Kampala|Africa/Kampala, Karatschi|Asia/Karachi, Kathmandu|Asia/Kathmandu,
        Khartum|Africa/Khartoum, Kiew|Europe/Kyiv, Kinshasa|Africa/Kinshasa, Köln|Europe/Berlin, Kopenhagen|Europe/Copenhagen,
        Kuala Lumpur|Asia/Kuala_Lumpur, Kuwait|Asia/Kuwait, Lagos|Africa/Lagos, Las Vegas|America/Los_Angeles, Lima|America/Lima,
        Lissabon|Europe/Lisbon, Ljubljana|Europe/Ljubljana, London|Europe/London, Los Angeles|America/Los_Angeles, Luxemburg|Europe/Luxembourg,
        Madrid|Europe/Madrid, Mallorca|Europe/Madrid, Malé|Indian/Maldives, Manila|Asia/Manila, Marrakesch|Africa/Casablanca,
        Mauritius|Indian/Mauritius, Mekka|Asia/Riyadh, Melbourne|Australia/Melbourne, Mexiko-Stadt|America/Mexico_City, Miami|America/New_York,
        Mailand|Europe/Rome, Minsk|Europe/Minsk, Montevideo|America/Montevideo, Montréal|America/Toronto, Moskau|Europe/Moscow,
        Mumbai|Asia/Kolkata, München|Europe/Berlin, Muscat|Asia/Muscat, Nairobi|Africa/Nairobi, New Orleans|America/Chicago,
        New York|America/New_York, Nizza|Europe/Paris, Nuuk|America/Nuuk, Osaka|Asia/Tokyo, Oslo|Europe/Oslo, Ottawa|America/Toronto,
        Palma|Europe/Madrid, Panama-Stadt|America/Panama, Paris|Europe/Paris, Perth|Australia/Perth, Philadelphia|America/New_York,
        Phoenix|America/Phoenix, Phuket|Asia/Bangkok, Prag|Europe/Prague, Punta Cana|America/Santo_Domingo, Quito|America/Guayaquil,
        Reykjavík|Atlantic/Reykjavik, Riad|Asia/Riyadh, Riga|Europe/Riga, Rio de Janeiro|America/Sao_Paulo, Rom|Europe/Rome,
        Salzburg|Europe/Vienna, San Francisco|America/Los_Angeles, San José (Costa Rica)|America/Costa_Rica, Santiago de Chile|America/Santiago,
        Santo Domingo|America/Santo_Domingo, São Paulo|America/Sao_Paulo, Sarajevo|Europe/Sarajevo, Seattle|America/Los_Angeles,
        Seoul|Asia/Seoul, Shanghai|Asia/Shanghai, Singapur|Asia/Singapore, Skopje|Europe/Skopje, Sofia|Europe/Sofia,
        Stockholm|Europe/Stockholm, Stuttgart|Europe/Berlin, Sydney|Australia/Sydney, Taipeh|Asia/Taipei, Tallinn|Europe/Tallinn,
        Taschkent|Asia/Tashkent, Tiflis|Asia/Tbilisi, Teheran|Asia/Tehran, Tel Aviv|Asia/Jerusalem, Teneriffa|Atlantic/Canary,
        Tirana|Europe/Tirane, Tokio|Asia/Tokyo, Toronto|America/Toronto, Tunis|Africa/Tunis, Ulan Bator|Asia/Ulaanbaatar,
        Vancouver|America/Vancouver, Vilnius|Europe/Vilnius, Warschau|Europe/Warsaw, Washington|America/New_York, Wellington|Pacific/Auckland,
        Wien|Europe/Vienna, Windhuk|Africa/Windhoek, Winnipeg|America/Winnipeg, Eriwan|Asia/Yerevan, Zagreb|Europe/Zagreb, Zürich|Europe/Zurich
    """

    /** Well-known cities (zones this phone does not know are left out). */
    val known: List<Place> by lazy {
        val zones = ZoneId.getAvailableZoneIds()
        RAW.split(',').map { it.trim() }.filter { it.contains('|') }.mapNotNull { e ->
            val (n, z) = e.split('|').map { it.trim() }
            val zone = when { z in zones -> z; z == "Europe/Kyiv" && "Europe/Kiev" in zones -> "Europe/Kiev"; z == "America/Nuuk" && "America/Godthab" in zones -> "America/Godthab"; else -> null }
            zone?.let { Place(EnglishWords.city(n), it) }
        }.let { l -> ByName.sort(l) { it.name } }
    }

    /** Every time zone of the phone as a place ("America/Argentina/Cordoba" → "Cordoba"). */
    val zones: List<Place> by lazy {
        ZoneId.getAvailableZoneIds().filter { it.contains('/') && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }
            .map { Place(it.substringAfterLast('/').replace('_', ' '), it) }
            .filter { p -> known.none { it.zone == p.zone && it.name.equals(p.name, true) } }
            .let { l -> ByName.sort(l) { it.name } }
    }

    fun search(q: String): List<Place> {
        val s = q.trim().lowercase()
        val all = known + zones
        if (s.isEmpty()) return known
        return all.filter { it.name.lowercase().contains(s) || it.zone.lowercase().replace('_', ' ').contains(s) }
            .sortedBy { if (it.name.lowercase().startsWith(s)) 0 else 1 }
    }

    /** „+2 Std.“, „−5,5 Std.“, „gleiche Zeit“ compared with the phone's zone. */
    fun offsetText(zone: String, now: java.time.Instant = java.time.Instant.now()): String {
        val here = ZoneId.systemDefault().rules.getOffset(now).totalSeconds
        val there = runCatching { ZoneId.of(zone).rules.getOffset(now).totalSeconds }.getOrDefault(here)
        val diff = there - here
        if (diff == 0) return "Gleiche Zeit"
        val h = diff / 3600.0
        val txt = if (diff % 3600 == 0) "${kotlin.math.abs(diff / 3600)}" else "%.1f".format(java.util.Locale.GERMANY, kotlin.math.abs(h)).removeSuffix(",0")
        return (if (diff > 0) "+" else "−") + txt + " Std."
    }
}
