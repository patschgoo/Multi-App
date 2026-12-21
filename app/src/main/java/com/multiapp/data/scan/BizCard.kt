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
    private val addrRx = Regex("""(?i)\b\d{4,5}\s+[A-ZÄÖÜ][\wäöüß\-]+|\b[\wäöüß\-]+(straße|str\.|weg|platz|allee|gasse|ring)\s*\d+""")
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
        val address = lines.filter { addrRx.containsMatchIn(it) && !phoneRx.containsMatchIn(it.replace(Regex("""\b\d{4,5}\b"""), "")) }.take(2).joinToString(", ")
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
