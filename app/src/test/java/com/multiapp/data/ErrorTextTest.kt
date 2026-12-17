package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ErrorTextTest {
    @Test fun noSpace() {
        assertEquals("Kein Speicherplatz mehr frei", ErrorText.of(java.io.IOException("write failed: ENOSPC (No space left on device)")))
        assertEquals("Kein Speicherplatz mehr frei", ErrorText.of(RuntimeException("x", java.io.IOException("ENOSPC"))))
    }

    @Test fun permissionBeforeNotFound() {
        // Android wraps "Permission denied" in a FileNotFoundException
        assertEquals("Kein Zugriff – Berechtigung fehlt", ErrorText.of(java.io.FileNotFoundException("/x: open failed: EACCES (Permission denied)")))
        assertEquals("Datei oder Ordner nicht gefunden", ErrorText.of(java.io.FileNotFoundException("/x: open failed: ENOENT (No such file or directory)")))
    }

    @Test fun network() {
        assertEquals("Server nicht gefunden – Adresse oder Internet prüfen", ErrorText.of(java.net.UnknownHostException("nas.local")))
        assertEquals("Keine Verbindung zum Server", ErrorText.of(java.net.ConnectException("failed to connect")))
        assertEquals("Zeitüberschreitung – keine Antwort", ErrorText.of(java.net.SocketTimeoutException("Read timed out")))
    }

    @Test fun ownGermanMessagesKept() {
        assertEquals("Das ist keine Multi-App-Sicherung", ErrorText.of(IllegalStateException("Das ist keine Multi-App-Sicherung")))
        assertEquals("Server antwortet 404", ErrorText.of(IllegalStateException("Server antwortet 404")))
        assertEquals("Falsches Passwort", ErrorText.of(Exception("Falsches Passwort")))
    }

    @Test fun englishOrEmptyBecomesUnknown() {
        assertEquals("Unbekannter Fehler", ErrorText.of(IllegalStateException("Unexpected end of stream")))
        assertEquals("Unbekannter Fehler", ErrorText.of(NullPointerException()))
        assertEquals("Unbekannter Fehler", ErrorText.of(null))
    }
}
