package com.fieldnote.music.ui.hex

import com.fieldnote.music.core.log.LogEntry
import com.fieldnote.music.core.log.LogLevel
import org.junit.Assert.*
import org.junit.Test

class HexSettingsTest {
    @Test fun allSettingsEntrypointsResolveInsideThePanel() {
        assertTrue(hexSettingsRoutes.containsAll(listOf(
            "ACCOUNTS", "SOURCE", "DIAGNOSTICS", "SETTINGS", "DESK",
            "VERSION", "CACHE", "KITS", "SYSTEM", "DATA", "VIEWPORT", "PROGRESS",
            "ASCII", "WALL", "LOOK", "BASE", "ACCENT"
        )))
    }

    @Test fun exportUsesOnlyTheSelectedLevelAndMasksPrivateLocations() {
        val original = listOf(
            LogEntry("00:10", LogLevel.WARN, "SYNC", "music https://example.com/?q=hidden"),
            LogEntry("00:08", LogLevel.INFO, "FILE", "not selected"),
            LogEntry("00:06", LogLevel.WARN, "MEDIA", "content://example/hidden", "file:///hidden")
        )
        val snapshot = hexLogSelection(original, LogLevel.WARN)
        assertEquals(listOf("00:10", "00:06"), snapshot.map { it.timestamp })
        assertFalse(snapshot.joinToString { it.formatLine() }.contains("hidden"))
        assertEquals(3, hexLogSelection(original, null).size)
        assertTrue(original.first().message.contains("hidden"))
    }

    @Test fun simulatedAuthFailuresCannotPassCredentialsToTheRenderer() {
        for (key in listOf("sessData=", "MUSIC_U = ", "qm_keyst=", "Authorization: Bearer ", "cookie: ", "access_token=")) {
            val message = "request failed\n${key}hidden\nretry"
            val clean = hexDiagnosticMessage(message)
            assertFalse(clean.contains("hidden"))
            assertTrue(clean.startsWith("request failed\n"))
            assertTrue(clean.endsWith("\nretry"))
        }
    }
}
