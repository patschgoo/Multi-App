package com.multiapp.data

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * "Neues Handy": Multi-App itself (the APK to install) and a complete Sicherung in one ZIP file, plus a short
 * how-to. On the new phone the APK is installed from the ZIP, and the same ZIP is picked under
 * "Aus Sicherung wiederherstellen": [Backup.parse] finds the Sicherung inside it ([Backup.NESTED]) and skips the rest.
 * Works without internet; how the file travels (Quick Share, Bluetooth, cable, USB stick, mail) is up to the person.
 */
object PhoneMove {
    /** Sorted first in file managers, and says what to do with it. */
    const val APK = "1-Multi-App-installieren.apk"
    const val README = "LIESMICH.txt"

    fun fileName() = "Multi-App-Umzug-${java.time.LocalDate.now()}.zip"

    /** The installed Multi-App APK. Release builds are one APK (no splits), so this file installs on its own. */
    fun ownApk(ctx: Context) = File(ctx.applicationInfo.sourceDir)

    fun version(ctx: Context): String =
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"

    /**
     * Builds the Umzug file into [dest] (a complete Sicherung, encrypted when [pw] is given) and checks it.
     * Slow (copies the whole app): call off the main thread. Deletes [dest] when anything went wrong.
     */
    fun build(ctx: Context, pw: String?, dest: File) {
        val inner = Backup.build(ctx, pw)
        try {
            FileOutputStream(dest).use { o ->
                write(o, ownApk(ctx), inner, readme(version(ctx), !pw.isNullOrEmpty()))
                o.fd.sync()
            }
            verify(dest)
        } catch (e: Throwable) {
            dest.delete()
            throw e
        } finally { inner.delete() }
    }

    /** Writes the Umzug ZIP to [out] (not closed): the APK, the Sicherung and the how-to. Pure JVM. */
    fun write(out: OutputStream, apk: File, backup: File, readme: String) {
        val z = ZipOutputStream(out)
        // APK and Sicherung are compressed already: the fastest level keeps building quick on big apps
        z.setLevel(Deflater.BEST_SPEED)
        z.putNextEntry(ZipEntry(APK)); apk.inputStream().use { it.copyTo(z) }; z.closeEntry()
        z.putNextEntry(ZipEntry(Backup.NESTED)); backup.inputStream().use { it.copyTo(z) }; z.closeEntry()
        z.putNextEntry(ZipEntry(README)); z.write(readme.replace("\n", "\r\n").toByteArray()); z.closeEntry()
        z.finish()
        z.flush()
    }

    /** Throws when the built file is not complete. */
    fun verify(f: File) {
        ZipFile(f).use { z ->
            val apk = z.getEntry(APK) ?: throw IllegalStateException("Umzug-Datei unvollständig (App fehlt)")
            if (apk.size <= 0) throw IllegalStateException("Umzug-Datei unvollständig (App leer)")
            z.getEntry(Backup.NESTED) ?: throw IllegalStateException("Umzug-Datei unvollständig (Daten fehlen)")
        }
    }

    fun readme(version: String, protected: Boolean): String = """
        Multi-App: Umzug auf ein neues Handy (Version $version)

        Diese Datei enthält Multi-App selbst und alle deine Daten: Aufgaben, Notizen mit Fotos,
        Termine im Multi-App-Kalender, Vorlagen, Server, Einstellungen, Bibliothek (Regale, Favoriten),
        Lese-Positionen, Playlists, Dokumente-Schlagwörter, QR-Verlauf und den Tresor.
        Der Tresor bleibt verschlüsselt und öffnet sich auf dem neuen Handy mit deinem Tresor-Passwort.

        So geht's auf dem neuen Handy:
        1. Diese ZIP-Datei öffnen, z. B. in der App „Dateien“, und „$APK“ antippen.
           Android fragt einmal, ob die Installation erlaubt ist: erlauben.
           (Geht das Antippen nicht, die ZIP-Datei zuerst entpacken.)
        2. Multi-App öffnen und gleich auf der ersten Seite „Aus Sicherung wiederherstellen“ tippen.
        3. Genau diese ZIP-Datei wählen${if (protected) " und das Passwort eingeben" else ""}.
        4. Sperre (Fingerabdruck/Passwort) und Berechtigungen neu einrichten.
           Die Sperre reist aus Sicherheitsgründen nicht mit.

        Später in der App: Einstellungen › Sicherung › Wiederherstellen, dieselbe Datei wählen.
        ${if (protected) "Die Daten sind mit deinem Passwort verschlüsselt (AES-256)." else "Achtung: Die Daten sind nicht verschlüsselt. Datei nach dem Umzug löschen."}
    """.trimIndent() + "\n"
}
