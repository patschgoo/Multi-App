package com.multiapp.data.scan

import android.content.ContentValues
import android.content.Intent
import android.provider.ContactsContract

/**
 * Scanner mode „Visitenkarte“ (features 8B): reads name, company, phone numbers, e-mail and web address from the
 * text of a business card (read on the phone by ML Kit) and hands them to the phone's contacts app. Nothing is
 * saved without the person tapping „Speichern“ there.
 */
object BizCard {
    data class Info(
        val name: String = "", val company: String = "", val job: String = "",
        val phones: List<String> = emptyList(), val emails: List<String> = emptyList(), val web: String = "", val address: String = "",
    ) {
        val empty get() = name.isBlank() && company.isBlank() && phones.isEmpty() && emails.isEmpty()
    }

    private val mailRx = Regex("""[\w.+\-]+@[\w\-]+(\.[\w\-]+)+""")
    private val webRx = Regex("""(?i)\b((https?://)?(www\.)[\w\-]+(\.[\w\-]+)+(/\S*)?|https?://[\w\-]+(\.[\w\-]+)+(/\S*)?)""")
    private val phoneRx = Regex("""(?:\+|00)?\d[\d\s/().\-]{5,}\d""")
    private val companyRx = Regex("""(?i)\b(GmbH|AG|KG|SE|e\.\s?V\.|mbH|Ltd|Inc|OHG|UG|GbR|Co\.|Holding|Group|Verlag|Praxis|Kanzlei|Studio)\b""")
    private val jobRx = Regex("""(?i)\b(Geschäftsführer\w*|Inhaber\w*|Leiter\w*|Manager\w*|Berater\w*|Assistent\w*|Ingenieur\w*|Entwickler\w*|Vertrieb\w*|Direktor\w*|Rechtsanwalt|Rechtsanwältin|Dr\.\s*med\.|CEO|CTO|CFO|Sales|Engineer|Designer\w*|Consultant)\b""")
    /**
     * Addresses in any country (re-check 11A): postcodes of many countries („10115 Berlin“, „1012 AB Amsterdam“,
     * „SW1A 1AA“, „NY 10001“, „H2X 1Y4“, „00-950“, „1000-001“, „114 55“) and street lines in many languages, with the
     * house number in front or behind.
     */
    private val postRx = Regex(
        """\b\d{4,5}\s+\p{Lu}[\p{L}\-]+""" +                        // DE, AT, CH, FR, IT, ES, BE, DK, NO …: 10115 Berlin
        """|\b\d{4}\s?[A-Z]{2}\b""" +                                  // NL: 1012 AB
        """|\b[A-Z]{1,2}\d[A-Z\d]?\s*\d[A-Z]{2}\b""" +              // UK: SW1A 1AA
        """|\b[A-Z]{2}\s+\d{5}(-\d{4})?\b""" +                       // US: NY 10001
        """|\b[A-Z]\d[A-Z]\s?\d[A-Z]\d\b""" +                       // CA: H2X 1Y4
        """|\b\d{2}-\d{3}\s+\p{Lu}""" +                              // PL: 00-950 Warszawa
        """|\b\d{4}-\d{3}\b""" +                                      // PT: 1000-001
        """|\b\d{3}\s\d{2}\s+\p{Lu}""" +                            // SE, CZ, SK, GR: 114 55 Stockholm
        """|\b\d{3}-\d{4}\b(?=.*\p{L})""")                            // JP: 100-0001 Tokyo
    private const val STREET = "straße|strasse|str\\.|weg|platz|allee|gasse|ring|damm|ufer|chaussee|steig|" +
        "street|st\\.|road|rd\\.|avenue|ave\\.?|lane|ln\\.|drive|dr\\.|boulevard|blvd\\.?|way|square|place|" +
        "straat|laan|plein|gracht|kade|gade|vej|gata|gatan|vägen|väg|veien|gate|katu|tie|utca|út|ulica|ul\\.|ulice|cesta"
    private val streetRx = Regex(
        """(?i)[\p{L}\-]+(""" + STREET + """)\s*\d+""" +              // Hauptstraße 5, Kalverstraat 12
        """|(?i)\b[\p{L}\-.]+\s+(""" + STREET + """)\s+\d+""" +        // Unter den Linden weg 5 / Karl Johans gate 1
        """|(?i)\b\d+[a-z]?,?\s+(\p{L}[\p{L}\-.']*\s+){0,4}(""" + STREET + """)\b""" + // 221B Baker Street, 5 Main St.
        """|(?i)\b(rue|avenue|av\.|boulevard|bd|chemin|place|via|viale|piazza|corso|calle|avenida|av\.|plaza|paseo|rua|travessa|ul\.|ulica)\s+\S+""" + // 12 rue de Rivoli, Via Roma 1
        """|(?i)\b\d+[a-z]?,?\s+(rue|avenue|boulevard|chemin|place)\b""")
    private val labelRx = Regex("""(?i)^(tel(efon)?|fon|phone|mobil|mobile|handy|cell|fax|t|m|f|p)\.?\s*[:.]?\s*""")

    fun parse(text: String): Info {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val emails = mailRx.findAll(text).map { it.value.trimEnd('.') }.distinct().toList()
        val web = webRx.find(text)?.value.orEmpty()
        val phones = mutableListOf<String>()
        lines.forEach { l ->
            if (mailRx.containsMatchIn(l) || webRx.containsMatchIn(l)) return@forEach
            val isFax = Regex("""(?i)^\s*(fax|f)\b""").containsMatchIn(l)
            if (isFax) return@forEach
            phoneRx.findAll(labelRx.replace(l, "")).forEach { m ->
                val digits = m.value.count { it.isDigit() }
                // postal codes and dates are shorter; numbers longer than 15 digits are not phone numbers
                if (digits in 7..15) phones += m.value.trim()
            }
        }
        val company = lines.firstOrNull { companyRx.containsMatchIn(it) && !mailRx.containsMatchIn(it) }.orEmpty()
        val job = lines.firstOrNull { jobRx.containsMatchIn(it) && it != company }.orEmpty()
        // a line is an address line when it has a street or a postcode and isn't a phone number once the postcode is gone
        fun notPhone(l: String) = !phoneRx.containsMatchIn(postRx.replace(l, "").replace(Regex("""\b\d{4,5}\b"""), ""))
        val okLine = { l: String -> !mailRx.containsMatchIn(l) && !webRx.containsMatchIn(l) && notPhone(l) }
        val streetI = lines.indexOfFirst { streetRx.containsMatchIn(it) && okLine(it) }
        val postI = lines.indexOfFirst { postRx.containsMatchIn(it) && okLine(it) }
        val parts = mutableListOf<Int>()
        if (streetI >= 0) parts += streetI
        if (postI >= 0 && postI != streetI) parts += postI
        // no street word found: the line just before the postcode is usually the street (with a number)
        if (streetI < 0 && postI > 0) lines[postI - 1].takeIf { l -> l.any { it.isDigit() } && okLine(l) && l != lines.getOrNull(postI) }?.let { parts.add(0, postI - 1) }
        val address = parts.distinct().sorted().joinToString(", ") { lines[it] }
        // the name: a line of 2–4 words starting with capitals, no digits, not the company or job
        val name = lines.firstOrNull { l ->
            val words = l.split(Regex("""\s+"""))
            l != company && l != job && !l.any { it.isDigit() } && !l.contains('@') && words.size in 2..4 &&
                words.all { w -> w.firstOrNull()?.let { it.isUpperCase() || w.lowercase() in setOf("von", "van", "de", "zu", "der") } == true || w.endsWith(".") }
        } ?: emails.firstOrNull()?.substringBefore('@')?.split('.', '_', '-')?.filter { it.length > 1 }
            ?.takeIf { it.size >= 2 }?.joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }.orEmpty()
        return Info(name, company, job, phones.distinct().take(3), emails.take(2), web, address)
    }

    /** The phone's contacts app with everything filled in, ready to save. */
    fun intent(i: Info): Intent = Intent(ContactsContract.Intents.Insert.ACTION).apply {
        type = ContactsContract.RawContacts.CONTENT_TYPE
        if (i.name.isNotBlank()) putExtra(ContactsContract.Intents.Insert.NAME, i.name)
        if (i.company.isNotBlank()) putExtra(ContactsContract.Intents.Insert.COMPANY, i.company)
        if (i.job.isNotBlank()) putExtra(ContactsContract.Intents.Insert.JOB_TITLE, i.job)
        if (i.address.isNotBlank()) putExtra(ContactsContract.Intents.Insert.POSTAL, i.address)
        val data = ArrayList<ContentValues>()
        i.phones.forEach { p ->
            data += ContentValues().apply {
                put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
                put(ContactsContract.CommonDataKinds.Phone.NUMBER, p)
                put(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_WORK)
            }
        }
        i.emails.forEach { e ->
            data += ContentValues().apply {
                put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE)
                put(ContactsContract.CommonDataKinds.Email.ADDRESS, e)
                put(ContactsContract.CommonDataKinds.Email.TYPE, ContactsContract.CommonDataKinds.Email.TYPE_WORK)
            }
        }
        if (i.web.isNotBlank()) data += ContentValues().apply {
            put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE)
            put(ContactsContract.CommonDataKinds.Website.URL, i.web)
        }
        if (data.isNotEmpty()) putParcelableArrayListExtra(ContactsContract.Intents.Insert.DATA, data)
    }
}
