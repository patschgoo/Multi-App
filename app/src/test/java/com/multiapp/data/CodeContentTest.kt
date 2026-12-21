package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CodeContentTest {
    private fun p(raw: String, format: String = "QR_CODE") = CodeContent.parse(raw, format)

    @Test fun links() {
        assertEquals(CodeType.URL, p("https://example.org/a?b=c").type)
        assertEquals("https://example.org/a?b=c", p("https://example.org/a?b=c").url)
        assertEquals("https://www.example.org", p("www.example.org").url)
        assertEquals("http://x.de", p("URLTO:http://x.de").url)
        assertEquals("http://x.de", p("MEBKM:TITLE:X;URL:http\\://x.de;;").url)
        assertEquals(CodeType.TEXT, p("https://a b").type)
    }

    @Test fun wifi() {
        val w = p("WIFI:T:WPA;S:Mein Netz;P:geheim\\;1;H:false;;").wifi!!
        assertEquals("Mein Netz", w.ssid)
        assertEquals("geheim;1", w.password)
        assertEquals(CodeWifi.Enc.WPA, w.encryption)
        assertEquals(CodeWifi.Enc.WEP, p("WIFI:S:alt;T:WEP;P:12345;;").wifi!!.encryption)
        assertEquals(CodeWifi.Enc.OPEN, p("WIFI:S:Gast;T:nopass;;").wifi!!.encryption)
        assertEquals(CodeWifi.Enc.WPA, p("wifi:S:X;T:SAE;P:pw;;").wifi!!.encryption)
        assertEquals(CodeType.TEXT, p("WIFI:T:WPA;P:x;;").type)
    }

    @Test fun contacts() {
        val v = p("BEGIN:VCARD\r\nVERSION:3.0\r\nN:Muster;Lea;;;\r\nFN:Lea Muster\r\nORG:Firma GmbH;Abteilung\r\nTEL;TYPE=CELL:+49 170 1234567\r\nEMAIL:lea@example.org\r\nEND:VCARD").contact!!
        assertEquals("Lea Muster", v.name)
        assertEquals("Firma GmbH", v.organization)
        assertEquals("+49 170 1234567", v.phone)
        assertEquals("lea@example.org", v.email)
        assertEquals("Lea Muster", p("BEGIN:VCARD\nN:Muster;Lea\nEND:VCARD").contact!!.name)
        val m = p("MECARD:N:Muster,Tom;TEL:0301234;EMAIL:tom@example.org;;").contact!!
        assertEquals("Tom Muster", m.name)
        assertEquals("0301234", m.phone)
        assertEquals("tom@example.org", m.email)
    }

    @Test fun mailPhoneSmsGeo() {
        val e = p("mailto:a@b.de?subject=Hallo%20du&body=Text").email!!
        assertEquals("a@b.de", e.address); assertEquals("Hallo du", e.subject); assertEquals("Text", e.body)
        val mm = p("MATMSG:TO:x@y.de;SUB:Betreff;BODY:Inhalt;;").email!!
        assertEquals("x@y.de", mm.address); assertEquals("Betreff", mm.subject)
        assertEquals("+49301234", p("tel:+49301234").phone)
        assertEquals(CodeType.PHONE, p("TEL:0301234").type)
        val s = p("SMSTO:+4917012:Bin gleich da").sms!!
        assertEquals("+4917012", s.number); assertEquals("Bin gleich da", s.message)
        assertEquals("Hi", p("sms:0170?body=Hi").sms!!.message)
        val g = p("geo:52.52,13.405?q=Berlin")
        assertEquals(CodeType.GEO, g.type); assertEquals(52.52, g.lat!!, 1e-9); assertEquals(13.405, g.lng!!, 1e-9)
        assertEquals(CodeType.TEXT, p("geo:abc").type)
    }

    @Test fun event() {
        val e = p("BEGIN:VEVENT\nSUMMARY:Treffen\nLOCATION:Café\nDTSTART:20271224T170000Z\nDTEND:20271224T180000Z\nEND:VEVENT").event!!
        assertEquals("Treffen", e.summary); assertEquals("Café", e.location)
        assertEquals(CodeTime(2027, 12, 24, 17, 0, true), e.start)
        val d = p("BEGIN:VCALENDAR\nBEGIN:VEVENT\nSUMMARY:Urlaub\nDTSTART;VALUE=DATE:20270801\nEND:VEVENT\nEND:VCALENDAR").event!!
        assertEquals(CodeTime(2027, 8, 1, -1, -1, false), d.start)
        assertNull(d.end)
        assertEquals(CodeTime(2027, 1, 5, 18, 30, false), CodeContent.time("2027-01-05T18:30:00"))
        assertNull(CodeContent.time("hallo"))
    }

    @Test fun productsAndText() {
        assertEquals(CodeType.ISBN, p("9783161484100", "EAN_13").type)
        assertEquals(CodeType.PRODUCT, p("4006381333931", "EAN_13").type)
        assertEquals(CodeType.PRODUCT, p("01234565", "UPC_E").type)
        assertEquals(CodeType.TEXT, p("9783161484100", "QR_CODE").type)
        assertEquals(CodeType.TEXT, p("ABC-123", "CODE_128").type)
        assertEquals(CodeType.TEXT, p("Hallo Welt").type)
        assertEquals(true, Code("x", "QR_CODE").isQr)
        assertEquals(false, Code("x", "EAN_13").isQr)
        assertNotNull(Code("WIFI:S:a;;", "QR_CODE").content.wifi)
    }
}
