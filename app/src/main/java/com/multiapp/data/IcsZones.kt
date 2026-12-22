package com.multiapp.data

import java.time.ZoneId
import java.time.ZoneOffset

/** Time zone names in calendar files that Java doesn't know: Outlook's Windows names, paths, „(UTC+01:00) …“. Pure (unit-tested). */
object IcsZones {
    private val WINDOWS = """
        dateline standard time=Etc/GMT+12;samoa standard time=Pacific/Apia;hawaiian standard time=Pacific/Honolulu;alaskan standard time=America/Anchorage
        pacific standard time=America/Los_Angeles;pacific standard time (mexico)=America/Tijuana;us mountain standard time=America/Phoenix
        mountain standard time=America/Denver;mountain standard time (mexico)=America/Mazatlan;central standard time=America/Chicago
        central standard time (mexico)=America/Mexico_City;canada central standard time=America/Regina;central america standard time=America/Guatemala
        eastern standard time=America/New_York;eastern standard time (mexico)=America/Cancun;us eastern standard time=America/Indianapolis
        sa pacific standard time=America/Bogota;cuba standard time=America/Havana;venezuela standard time=America/Caracas;atlantic standard time=America/Halifax
        sa western standard time=America/La_Paz;pacific sa standard time=America/Santiago;paraguay standard time=America/Asuncion;newfoundland standard time=America/St_Johns
        e. south america standard time=America/Sao_Paulo;argentina standard time=America/Buenos_Aires;sa eastern standard time=America/Cayenne
        greenland standard time=America/Godthab;montevideo standard time=America/Montevideo;bahia standard time=America/Bahia
        azores standard time=Atlantic/Azores;cape verde standard time=Atlantic/Cape_Verde;utc=UTC;greenwich standard time=Atlantic/Reykjavik
        gmt standard time=Europe/London;morocco standard time=Africa/Casablanca;w. europe standard time=Europe/Berlin;romance standard time=Europe/Paris
        central europe standard time=Europe/Budapest;central european standard time=Europe/Warsaw;w. central africa standard time=Africa/Lagos
        gtb standard time=Europe/Bucharest;e. europe standard time=Europe/Chisinau;fle standard time=Europe/Kiev;middle east standard time=Asia/Beirut
        egypt standard time=Africa/Cairo;syria standard time=Asia/Damascus;south africa standard time=Africa/Johannesburg;israel standard time=Asia/Jerusalem
        jordan standard time=Asia/Amman;kaliningrad standard time=Europe/Kaliningrad;libya standard time=Africa/Tripoli;turkey standard time=Europe/Istanbul
        arabic standard time=Asia/Baghdad;arab standard time=Asia/Riyadh;belarus standard time=Europe/Minsk;russian standard time=Europe/Moscow
        e. africa standard time=Africa/Nairobi;iran standard time=Asia/Tehran;arabian standard time=Asia/Dubai;azerbaijan standard time=Asia/Baku
        russia time zone 3=Europe/Samara;mauritius standard time=Indian/Mauritius;georgian standard time=Asia/Tbilisi;caucasus standard time=Asia/Yerevan
        afghanistan standard time=Asia/Kabul;west asia standard time=Asia/Tashkent;ekaterinburg standard time=Asia/Yekaterinburg;pakistan standard time=Asia/Karachi
        india standard time=Asia/Calcutta;sri lanka standard time=Asia/Colombo;nepal standard time=Asia/Katmandu;central asia standard time=Asia/Almaty
        bangladesh standard time=Asia/Dhaka;n. central asia standard time=Asia/Novosibirsk;myanmar standard time=Asia/Rangoon;se asia standard time=Asia/Bangkok
        north asia standard time=Asia/Krasnoyarsk;china standard time=Asia/Shanghai;north asia east standard time=Asia/Irkutsk;singapore standard time=Asia/Singapore
        w. australia standard time=Australia/Perth;taipei standard time=Asia/Taipei;ulaanbaatar standard time=Asia/Ulaanbaatar;tokyo standard time=Asia/Tokyo
        korea standard time=Asia/Seoul;yakutsk standard time=Asia/Yakutsk;cen. australia standard time=Australia/Adelaide;aus central standard time=Australia/Darwin
        e. australia standard time=Australia/Brisbane;aus eastern standard time=Australia/Sydney;west pacific standard time=Pacific/Port_Moresby
        tasmania standard time=Australia/Hobart;vladivostok standard time=Asia/Vladivostok;central pacific standard time=Pacific/Guadalcanal
        magadan standard time=Asia/Magadan;new zealand standard time=Pacific/Auckland;fiji standard time=Pacific/Fiji;tonga standard time=Pacific/Tongatapu
    """.split(';', '\n').mapNotNull { l -> l.trim().split('=').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()

    /** The zone [tzid] means, or null when nobody can tell. */
    fun of(tzid: String): ZoneId? {
        val t = tzid.trim().trim('"')
        fun id(s: String) = runCatching { ZoneId.of(s) }.getOrNull()
        id(t)?.let { return it }
        WINDOWS[t.lowercase()]?.let { id(it) }?.let { return it }
        // "/freeassociation.sourceforge.net/Europe/Berlin", "/citadel.org/20210210_1/America/Argentina/Salta"
        val p = t.split('/').filter { it.isNotBlank() }
        for (n in 3 downTo 2) if (p.size > n) id(p.takeLast(n).joinToString("/"))?.let { return it }
        // "(UTC+01:00) Amsterdam, Berlin …", "GMT+0100": at least the offset
        val m = Regex("""(?:UTC|GMT)\s*([+-])(\d{1,2}):?(\d{2})?""").find(t) ?: return null
        val h = m.groupValues[2].toInt(); val min = m.groupValues[3].ifEmpty { "0" }.toInt()
        val s = if (m.groupValues[1] == "-") -1 else 1
        return runCatching { ZoneOffset.ofHoursMinutes(s * h, s * min) }.getOrNull()
    }
}
