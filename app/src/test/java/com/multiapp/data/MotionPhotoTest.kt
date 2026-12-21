package com.multiapp.data

import com.multiapp.data.formats.MotionPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MotionPhotoTest {
    private val mp4 = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()) + ByteArray(100) { 7 }

    private fun file(xmp: String?, still: Int = 2000, video: ByteArray = mp4, between: ByteArray = ByteArray(0), make: String = "Google"): ByteArray {
        val head = byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + make.toByteArray(Charsets.ISO_8859_1) + (xmp?.let { "http://ns.adobe.com/xap/1.0/\u0000$it".toByteArray(Charsets.ISO_8859_1) } ?: ByteArray(0))
        return head + ByteArray(still) { 1 } + between + video
    }

    private fun locate(b: ByteArray) = MotionPhoto.locate(b.size.toLong()) { pos, len ->
        if (pos < 0 || pos >= b.size) null else b.copyOfRange(pos.toInt(), minOf(b.size, pos.toInt() + len))
    }

    @Test fun googleMotionPhotoAttributes() {
        val x = """<x:xmpmeta xmlns:x="adobe:ns:meta/"><rdf:RDF><rdf:Description Camera:MotionPhoto="1" Camera:MotionPhotoVersion="1"
            Camera:MotionPhotoPresentationTimestampUs="1234567"><Container:Directory><rdf:Seq>
            <rdf:li rdf:parseType="Resource"><Container:Item Item:Mime="image/jpeg" Item:Semantic="Primary" Item:Length="0" Item:Padding="0"/></rdf:li>
            <rdf:li rdf:parseType="Resource"><Container:Item Item:Mime="video/mp4" Item:Semantic="MotionPhoto" Item:Length="${mp4.size}"/></rdf:li>
            </rdf:Seq></Container:Directory></rdf:Description></rdf:RDF></x:xmpmeta>"""
        val b = file(x)
        val c = locate(b)!!
        assertEquals((b.size - mp4.size).toLong(), c.offset)
        assertEquals(mp4.size.toLong(), c.length)
        assertEquals(1234567L, c.stillUs)
    }

    @Test fun gContainerElements() {
        val x = """<x:xmpmeta><rdf:RDF><rdf:Description GCamera:MotionPhoto="1"><GContainer:Directory><rdf:Seq>
            <rdf:li><GContainerItem:Item><GContainerItem:Mime>image/jpeg</GContainerItem:Mime></GContainerItem:Item></rdf:li>
            <rdf:li><GContainerItem:Item><GContainerItem:Mime>video/mp4</GContainerItem:Mime><GContainerItem:Length>${mp4.size}</GContainerItem:Length></GContainerItem:Item></rdf:li>
            </rdf:Seq></GContainer:Directory></rdf:Description></rdf:RDF></x:xmpmeta>"""
        val b = file(x)
        assertEquals((b.size - mp4.size).toLong(), locate(b)!!.offset)
    }

    @Test fun microVideo() {
        val x = """<x:xmpmeta><rdf:RDF><rdf:Description GCamera:MicroVideo="1" GCamera:MicroVideoVersion="1" GCamera:MicroVideoOffset="${mp4.size}"
            GCamera:MicroVideoPresentationTimestampUs="500000"/></rdf:RDF></x:xmpmeta>"""
        val b = file(x)
        val c = locate(b)!!
        assertEquals((b.size - mp4.size).toLong(), c.offset)
        assertEquals(500000L, c.stillUs)
    }

    @Test fun samsungMarker() {
        val b = file(null, between = "MotionPhoto_Data".toByteArray(Charsets.ISO_8859_1), make = "samsung SM-S911B")
        val c = locate(b)!!
        assertEquals((b.size - mp4.size).toLong(), c.offset)
        // the same bytes from another camera: not searched
        assertNull(locate(file(null, between = "MotionPhoto_Data".toByteArray(Charsets.ISO_8859_1))))
    }

    @Test fun notMotion() {
        assertNull(locate(file(null, video = ByteArray(50) { 3 })))
        // XMP says motion, but no MP4 where it points
        val x = """<x:xmpmeta><rdf:RDF><rdf:Description GCamera:MicroVideo="1" GCamera:MicroVideoOffset="40"/></rdf:RDF></x:xmpmeta>"""
        assertNull(locate(file(x, video = ByteArray(80) { 3 })))
        assertNull(MotionPhoto.xmpOf("kein xmp".toByteArray()))
        assertNotNull(MotionPhoto.xmpOf("..<x:xmpmeta a='1'></x:xmpmeta>..".toByteArray()))
    }
}
