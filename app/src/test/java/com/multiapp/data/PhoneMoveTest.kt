package com.multiapp.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

/** The "Neues Handy" file: APK + Sicherung + how-to, and the normal restore reads the Sicherung out of it. */
class PhoneMoveTest {
    private val dir: File = Files.createTempDirectory("move").toFile()
    private val json = """{"v":2,"tasks":[]}"""

    @After fun cleanUp() { dir.deleteRecursively() }

    private fun moveFile(pw: String?): File {
        val apk = File(dir, "base.apk").apply { writeBytes(ByteArray(500_000) { (it % 253).toByte() }) }
        val backup = File(dir, "inner.zip").apply {
            writeBytes(ByteArrayOutputStream().also { Backup.write(it, pw, json, null, """{"setup":{"done":true}}""", emptyList()) }.toByteArray())
        }
        val f = File(dir, "Multi-App-Umzug.zip")
        f.outputStream().use { PhoneMove.write(it, apk, backup, PhoneMove.readme("1.0.1", pw != null)) }
        return f
    }

    @Test fun holdsTheAppTheDataAndTheHowTo() {
        val f = moveFile(null)
        PhoneMove.verify(f)
        ZipFile(f).use { z ->
            assertEquals(500_000L, z.getEntry(PhoneMove.APK).size)
            assertTrue(z.getEntry(PhoneMove.README) != null)
        }
    }

    @Test fun restoreReadsTheDataOutOfIt() {
        val c = read(moveFile(null), null)
        assertEquals(json, c.json)
        assertEquals("""{"setup":{"done":true}}""", c.settings)
    }

    @Test fun protectedNeedsThePassword() {
        val f = moveFile("geheim")
        try { read(f, null); fail("no password asked") } catch (_: Backup.NeedPassword) {}
        try { read(f, "falsch"); fail("wrong password accepted") } catch (_: Backup.NeedPassword) {}
        assertEquals(json, read(f, "geheim").json)
    }

    @Test fun incompleteFileIsRejected() {
        val f = File(dir, "x.zip")
        java.util.zip.ZipOutputStream(f.outputStream()).use { z -> z.putNextEntry(java.util.zip.ZipEntry(PhoneMove.APK)); z.write(1); z.closeEntry() }
        try { PhoneMove.verify(f); fail("accepted without data") } catch (_: IllegalStateException) {}
    }

    private fun read(file: File, pw: String?) = file.inputStream().use { Backup.parse(it, pw, File(dir, "stage")) }
}
