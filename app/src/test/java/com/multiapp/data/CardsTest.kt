package com.multiapp.data

import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import org.junit.Assert.assertEquals
import org.junit.Test

class CardsTest {
    @Test fun formats() = assertEquals(listOf("QR_CODE", "EAN_13", "PDF_417", "CODE_128", "AZTEC", "CODE_39", "", "DATA_MATRIX", "UPC_A"),
        listOf("QRCode", "EAN_13", "PDF417", "DataBar", "Aztec", "CODE_39", "", "DATA_MATRIX", "UPC-A").map(Cards::norm))
    @Test fun numbers() {
        assertEquals("4 006381 333931", Cards.spaced("4006381333931")); assertEquals("1234 5678 9", Cards.spaced("123456789")); assertEquals("AB12", Cards.spaced("AB12"))
    }
    @Test fun everyKindCanBeWritten() = Cards.KINDS.filter { it.first.isNotEmpty() }.forEach { MultiFormatWriter().encode("4006381333931", BarcodeFormat.valueOf(it.first), 300, 100) }
}
