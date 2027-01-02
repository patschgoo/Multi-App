package com.multiapp.data

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The backup file format: written piece by piece, read back without loading everything, old files still readable. */
class BackupFormatTest {
    private val dir: File = Files.createTempDirectory("backup").toFile()
    private val json = """{"v":2,"tasks":[]}"""

    @After fun cleanUp() { dir.deleteRecursively() }

    private fun photo(name: String, size: Int) = File(dir, name).apply { writeBytes(ByteArray(size) { (it % 251).toByte() }) }

    private fun backup(pw: String?, images: List<File> = emptyList()): ByteArray =
        ByteArrayOutputStream().also { Backup.write(it, pw, json, """{"1":[]}""", """{"setup":{"done":true}}""", images) }.toByteArray()

    @Test fun plainRoundTripWithPhotosNoteHistoryAndSettings() {
        val p = photo("1.jpg", 300_000)
        val stage = File(dir, "stage")
        val c = Backup.parse(ByteArrayInputStream(backup(null, listOf(p))), null, stage)
        assertEquals(json, c.json)
        assertEquals("""{"1":[]}""", c.versions)
        assertEquals("""{"setup":{"done":true}}""", c.settings)
        assertArrayEquals(p.readBytes(), File(stage, "images/1.jpg").readBytes())
    }

    @Test fun protectedNeedsTheRightPassword() {
        val raw = backup("geheim", listOf(photo("2.jpg", 1000)))
        assertTrue(String(raw, 0, 14) == "MULTIAPP-ENC2\n")
        for (pw in listOf(null, "falsch")) {
            try { Backup.parse(ByteArrayInputStream(raw), pw, null); fail("no password error for $pw") } catch (_: Backup.NeedPassword) {}
        }
        val c = Backup.parse(ByteArrayInputStream(raw), "geheim", File(dir, "s"))
        assertEquals(json, c.json)
        assertEquals(1000L, File(dir, "s/images/2.jpg").length())
    }

    @Test fun protectedBackupLargerThanOnePieceRoundTrips() {
        // written in 1 MB pieces, so a password backup has no size limit (p6 5A)
        val p = File(dir, "big.jpg").apply { writeBytes(ByteArray(3_500_000).also { java.util.Random(1).nextBytes(it) }) }
        val raw = backup("geheim", listOf(p))
        val c = Backup.parse(ByteArrayInputStream(raw), "geheim", File(dir, "big"))
        assertEquals(json, c.json)
        assertArrayEquals(p.readBytes(), File(dir, "big/images/big.jpg").readBytes())
    }

    @Test fun protectedBackupCutOffIsNoticed() {
        val raw = backup("geheim", listOf(File(dir, "3.jpg").apply { writeBytes(ByteArray(2_500_000).also { java.util.Random(2).nextBytes(it) }) }))
        val cut = raw.copyOf(raw.size - 2_000_000)
        try { Backup.parse(ByteArrayInputStream(cut), "geheim", File(dir, "cut")); fail("cut backup read") }
        catch (e: Backup.NeedPassword) { fail("cut backup taken for a wrong password") }
        catch (_: Exception) {}
    }

    @Test fun oldBackupWithoutHistoryStillReads() {
        // what the earlier versions wrote: only the data and the photos
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("multiapp-data.json")); z.write(json.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("images/a.jpg")); z.write(byteArrayOf(1, 2, 3)); z.closeEntry()
        }
        val c = Backup.parse(ByteArrayInputStream(out.toByteArray()), null, File(dir, "s"))
        assertEquals(json, c.json)
        assertNull(c.versions)
        assertNull(c.settings)
        assertEquals(3L, File(dir, "s/images/a.jpg").length())
    }

    @Test fun oldProtectedFormatStillReads() {
        // earlier: MAGIC + Crypto.encrypt(pw, zip) — the same layout the new writer uses
        val zip = ByteArrayOutputStream().also { ZipOutputStream(it).use { z -> z.putNextEntry(ZipEntry("multiapp-data.json")); z.write(json.toByteArray()); z.closeEntry() } }
        val raw = "MULTIAPP-ENC1\n".toByteArray() + Crypto.encrypt("pw", zip.toByteArray())
        assertEquals(json, Backup.parse(ByteArrayInputStream(raw), "pw", null).json)
    }

    @Test fun cloudBackupWithFoldersSkipsTheFolderFiles() {
        val inner = backup("pw")
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry(Backup.NESTED)); z.write(inner); z.closeEntry()
            z.putNextEntry(ZipEntry("Dateien/Fotos/groß.jpg")); z.write(ByteArray(2_000_000)); z.closeEntry()
        }
        val stage = File(dir, "s")
        val c = Backup.parse(ByteArrayInputStream(out.toByteArray()), "pw", stage)
        assertEquals(json, c.json)
        assertTrue(File(stage, "images").listFiles().orEmpty().isEmpty())
        try { Backup.parse(ByteArrayInputStream(out.toByteArray()), null, null); fail() } catch (_: Backup.NeedPassword) {}
    }

    @Test fun photoNamesCannotLeaveTheFolder() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("multiapp-data.json")); z.write(json.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("images/../../evil.txt")); z.write(byteArrayOf(1)); z.closeEntry()
        }
        val stage = File(dir, "s")
        Backup.parse(ByteArrayInputStream(out.toByteArray()), null, stage)
        assertTrue(!File(dir, "evil.txt").exists())
        assertTrue(File(stage, "images").listFiles().orEmpty().all { it.parentFile == File(stage, "images") })
    }

    @Test fun notABackup() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z -> z.putNextEntry(ZipEntry("x.txt")); z.write(1); z.closeEntry() }
        assertTrue(runCatching { Backup.parse(ByteArrayInputStream(out.toByteArray()), null, null) }.exceptionOrNull() is IllegalStateException)
    }
}

/** The note lock keeps the derived key: encrypting with it must stay readable with the password (same format as before). */
class NoteCryptoTest {
    @Test fun cachedKeyMatchesPasswordFormat() {
        val salt = Crypto.newSalt()
        val key = Crypto.key("pw", salt)
        val a = Crypto.encryptWith(key, salt, "Hallo".toByteArray())
        val b = Crypto.encryptWith(key, salt, "Hallo".toByteArray())
        assertTrue(!a.contentEquals(b)) // fresh iv every time
        assertEquals("Hallo", String(Crypto.decrypt("pw", a)!!))
        assertEquals("Hallo", String(Crypto.decryptWith(key, a)!!))
        // a key only fits data with its own salt
        assertNull(Crypto.decryptWith(key, Crypto.encrypt("pw", "Hallo".toByteArray())))
        assertNull(Crypto.decrypt("falsch", a))
        assertNull(Crypto.decrypt("pw", ByteArray(5)))
    }

    @Test fun recordingsComeAlongOnlyWhenAsked() {
        val r = photo("Aufnahme 1.m4a", 50_000).apply { setLastModified(1_700_000_000_000) }
        fun raw(l: List<File>) = ByteArrayOutputStream().also { Backup.write(it, null, json, null, null, emptyList(), sound = l) }.toByteArray()
        val c = Backup.parse(ByteArrayInputStream(raw(listOf(r))), null, File(dir, "snd"))
        assertArrayEquals(r.readBytes(), File(c.sound, "Aufnahme 1.m4a").readBytes())
        // the day it was recorded stays (ZIP keeps two-second steps)
        assertTrue(kotlin.math.abs(File(c.sound, "Aufnahme 1.m4a").lastModified() - 1_700_000_000_000) < 3000)
        assertTrue(Backup.contents(c).contains("Aufnahmen" to "1"))
        assertNull(Backup.parse(ByteArrayInputStream(raw(emptyList())), null, File(dir, "none")).sound)
        // nothing but sound files is taken, and never outside the folder
        val bad = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z ->
            z.putNextEntry(ZipEntry("multiapp-data.json")); z.write(json.toByteArray()); z.closeEntry()
            listOf("recordings/../x.m4a", "recordings/a.apk").forEach { z.putNextEntry(ZipEntry(it)); z.write(1); z.closeEntry() }
        } }.toByteArray()
        assertNull(Backup.parse(ByteArrayInputStream(bad), null, File(dir, "bad")).sound)
    }
}
