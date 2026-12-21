package com.multiapp.data

/**
 * A QR or barcode read on the phone (zxing-cpp, offline). [format] is zxing-cpp's format name ("QR_CODE", "EAN_13" …).
 * What the text means (link, WLAN, contact …) is worked out here from the text itself ([content]), so nothing depends on
 * the reading library.
 */
data class Code(val raw: String, val format: String) {
    val content: CodeContent by lazy { CodeContent.parse(raw, format) }
    val type: CodeType get() = content.type
    val isQr: Boolean get() = format.contains("QR")
}

enum class CodeType { TEXT, URL, WIFI, CONTACT, EVENT, PHONE, EMAIL, SMS, GEO, ISBN, PRODUCT }

/** A date/time from a calendar code; [hours] is -1 for a whole day. */
data class CodeTime(val year: Int, val month: Int, val day: Int, val hours: Int, val minutes: Int, val isUtc: Boolean)

data class CodeWifi(val ssid: String, val password: String, val encryption: Enc) {
    enum class Enc { OPEN, WPA, WEP }
}

data class CodeContact(val name: String?, val organization: String?, val phone: String?, val email: String?)
data class CodeEvent(val summary: String?, val location: String?, val description: String?, val start: CodeTime?, val end: CodeTime?)
data class CodeEmail(val address: String, val subject: String?, val body: String?)
data class CodeSms(val number: String, val message: String?)

/** The meaning of a code's text. Pure Kotlin (unit-tested). */
data class CodeContent(
    val type: CodeType,
    val url: String? = null,
    val wifi: CodeWifi? = null,
    val contact: CodeContact? = null,
    val event: CodeEvent? = null,
    val phone: String? = null,
    val email: CodeEmail? = null,
    val sms: CodeSms? = null,
    val lat: Double? = null,
    val lng: Double? = null,
) {
    companion object {
        private val PRODUCT_FORMATS = setOf("EAN_13", "EAN_8", "UPC_A", "UPC_E", "ISBN", "EAN_UPC")

        fun parse(raw: String, format: String = "QR_CODE"): CodeContent {
            val t = raw.trim()
            val up = t.uppercase()
            if (format in PRODUCT_FORMATS && t.all { it.isDigit() }) {
                return CodeContent(if (t.length == 13 && (t.startsWith("978") || t.startsWith("979"))) CodeType.ISBN else CodeType.PRODUCT)
            }
            return when {
                up.startsWith("WIFI:") -> wifi(t.substring(5))
                up.startsWith("BEGIN:VCARD") -> vcard(t)
                up.startsWith("MECARD:") -> mecard(t.substring(7))
                up.startsWith("BEGIN:VEVENT") || (up.startsWith("BEGIN:VCALENDAR") && up.contains("BEGIN:VEVENT")) -> vevent(t)
                up.startsWith("MATMSG:") -> matmsg(t.substring(7))
                up.startsWith("MAILTO:") -> mailto(t.substring(7))
                up.startsWith("TEL:") -> t.substring(4).trim().takeIf { it.isNotEmpty() }?.let { CodeContent(CodeType.PHONE, phone = it) } ?: text()
                up.startsWith("SMSTO:") || up.startsWith("MMSTO:") -> smsto(t.substring(6))
                up.startsWith("SMS:") -> sms(t.substring(4))
                up.startsWith("GEO:") -> geo(t.substring(4))
                up.startsWith("URLTO:") -> CodeContent(CodeType.URL, url = t.substring(6).trim())
                up.startsWith("MEBKM:") -> fields(t.substring(6))["URL"]?.let { CodeContent(CodeType.URL, url = it) } ?: text()
                up.startsWith("HTTP://") || up.startsWith("HTTPS://") -> if (t.any { it.isWhitespace() }) text() else CodeContent(CodeType.URL, url = t)
                up.startsWith("WWW.") && t.none { it.isWhitespace() } -> CodeContent(CodeType.URL, url = "https://$t")
                else -> text()
            }
        }

        private fun text() = CodeContent(CodeType.TEXT)

        /** "K:value;K2:value;;" with backslash escapes (WIFI:, MECARD:, MATMSG:, MEBKM:). First value of a key wins. */
        internal fun fields(s: String): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            var i = 0
            while (i < s.length) {
                val colon = s.indexOf(':', i)
                if (colon < 0) break
                val key = s.substring(i, colon).trim().uppercase()
                val v = StringBuilder()
                var j = colon + 1
                while (j < s.length && s[j] != ';') {
                    if (s[j] == '\\' && j + 1 < s.length) { v.append(s[j + 1]); j += 2 } else { v.append(s[j]); j++ }
                }
                if (key.isNotEmpty() && key !in out) out[key] = v.toString()
                i = j + 1
            }
            return out
        }

        private fun wifi(s: String): CodeContent {
            val f = fields(s)
            val ssid = f["S"] ?: return text()
            val enc = when (f["T"]?.uppercase().orEmpty()) {
                "WEP" -> CodeWifi.Enc.WEP
                "", "NOPASS", "NONE", "OPEN" -> if (f["P"].isNullOrEmpty()) CodeWifi.Enc.OPEN else CodeWifi.Enc.WPA
                else -> CodeWifi.Enc.WPA
            }
            return CodeContent(CodeType.WIFI, wifi = CodeWifi(ssid, f["P"].orEmpty(), enc))
        }

        private fun mecard(s: String): CodeContent {
            val f = fields(s)
            // N:Last,First
            val name = f["N"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.reversed()?.joinToString(" ")
            return CodeContent(CodeType.CONTACT, contact = CodeContact(name?.ifEmpty { null }, f["ORG"]?.ifEmpty { null },
                f["TEL"]?.ifEmpty { null }, f["EMAIL"]?.ifEmpty { null }))
        }

        private fun matmsg(s: String): CodeContent {
            val f = fields(s)
            val to = f["TO"].orEmpty().removePrefix("mailto:").trim()
            if (to.isEmpty()) return text()
            return CodeContent(CodeType.EMAIL, email = CodeEmail(to, f["SUB"]?.ifEmpty { null }, f["BODY"]?.ifEmpty { null }))
        }

        private fun decode(s: String): String = runCatching { java.net.URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrDefault(s)

        private fun query(s: String): Map<String, String> = s.split('&').mapNotNull { p ->
            val k = p.substringBefore('=', "").lowercase()
            if (k.isEmpty()) null else k to decode(p.substringAfter('='))
        }.toMap()

        private fun mailto(s: String): CodeContent {
            val addr = decode(s.substringBefore('?')).trim()
            val q = if ('?' in s) query(s.substringAfter('?')) else emptyMap()
            val to = addr.ifEmpty { q["to"].orEmpty() }
            if (to.isEmpty()) return text()
            return CodeContent(CodeType.EMAIL, email = CodeEmail(to, q["subject"], q["body"]))
        }

        /** SMSTO:number:message */
        private fun smsto(s: String): CodeContent {
            val n = s.substringBefore(':').trim()
            if (n.isEmpty()) return text()
            return CodeContent(CodeType.SMS, sms = CodeSms(n, if (':' in s) s.substringAfter(':') else null))
        }

        /** sms:number?body=message */
        private fun sms(s: String): CodeContent {
            val n = decode(s.substringBefore('?')).trim()
            if (n.isEmpty()) return text()
            val q = if ('?' in s) query(s.substringAfter('?')) else emptyMap()
            return CodeContent(CodeType.SMS, sms = CodeSms(n, q["body"]))
        }

        private fun geo(s: String): CodeContent {
            val p = s.substringBefore('?').substringBefore(';').split(',')
            val lat = p.getOrNull(0)?.trim()?.toDoubleOrNull()
            val lng = p.getOrNull(1)?.trim()?.toDoubleOrNull()
            if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) return text()
            return CodeContent(CodeType.GEO, lat = lat, lng = lng)
        }

        /** Lines of a vCard/iCalendar, folded lines joined, as (NAME, params, value). */
        private fun props(s: String): List<Triple<String, String, String>> {
            val lines = ArrayList<String>()
            s.replace("\r\n", "\n").replace('\r', '\n').split('\n').forEach { l ->
                if ((l.startsWith(" ") || l.startsWith("\t")) && lines.isNotEmpty()) lines[lines.lastIndex] = lines.last() + l.substring(1)
                else if (l.isNotBlank()) lines += l
            }
            return lines.mapNotNull { l ->
                val c = l.indexOf(':')
                if (c <= 0) return@mapNotNull null
                val head = l.substring(0, c)
                Triple(head.substringBefore(';').substringAfterLast('.').uppercase(), head.substringAfter(';', ""), l.substring(c + 1))
            }
        }

        private fun unescape(v: String) = v.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

        private fun vcard(s: String): CodeContent {
            val p = props(s)
            fun first(n: String) = p.firstOrNull { it.first == n }?.third?.let(::unescape)?.trim()?.ifEmpty { null }
            // N:Last;First;Middle;Prefix;Suffix
            val n = p.firstOrNull { it.first == "N" }?.third?.split(';')?.map { unescape(it).trim() }
            val fromN = n?.let { listOfNotNull(it.getOrNull(3), it.getOrNull(1), it.getOrNull(2), it.getOrNull(0), it.getOrNull(4)) }
                ?.filter { it.isNotEmpty() }?.joinToString(" ")?.ifEmpty { null }
            val org = first("ORG")?.split(';')?.firstOrNull()?.trim()?.ifEmpty { null }
            return CodeContent(CodeType.CONTACT, contact = CodeContact(first("FN") ?: fromN, org,
                first("TEL")?.removePrefix("tel:"), first("EMAIL")?.removePrefix("mailto:")))
        }

        private fun vevent(s: String): CodeContent {
            val p = props(s.substring(s.uppercase().indexOf("BEGIN:VEVENT")))
            fun first(n: String) = p.firstOrNull { it.first == n }?.third?.let(::unescape)?.trim()?.ifEmpty { null }
            fun time(n: String): CodeTime? {
                val e = p.firstOrNull { it.first == n } ?: return null
                return time(e.third.trim(), e.second.uppercase().contains("VALUE=DATE") && !e.second.uppercase().contains("DATE-TIME"))
            }
            return CodeContent(CodeType.EVENT, event = CodeEvent(first("SUMMARY"), first("LOCATION"), first("DESCRIPTION"), time("DTSTART"), time("DTEND")))
        }

        /** "20241224", "20241224T180000", "20241224T170000Z" (also with dashes and colons). */
        internal fun time(v: String, dateOnly: Boolean = false): CodeTime? {
            val s = v.replace("-", "").replace(":", "")
            if (s.length < 8 || !s.take(8).all { it.isDigit() }) return null
            val y = s.substring(0, 4).toInt(); val mo = s.substring(4, 6).toInt(); val d = s.substring(6, 8).toInt()
            if (mo !in 1..12 || d !in 1..31) return null
            val t = s.substringAfter('T', "")
            if (dateOnly || t.length < 4 || !t.take(4).all { it.isDigit() }) return CodeTime(y, mo, d, -1, -1, false)
            val h = t.substring(0, 2).toInt(); val mi = t.substring(2, 4).toInt()
            if (h !in 0..23 || mi !in 0..59) return CodeTime(y, mo, d, -1, -1, false)
            return CodeTime(y, mo, d, h, mi, t.endsWith("Z", ignoreCase = true))
        }
    }
}
