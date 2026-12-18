package com.fieldnote.music.ui.accounts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebLoginSessionTest {
    private fun netease() = WebLoginSession("https://music.163.com", "MUSIC_U")

    @Test
    fun waitsForBothCookieExpirationsAndRejectsStaleTokensEvenIfDeletionFailed() {
        val session = netease()
        val deletions = mutableListOf<String>()
        val callbacks = mutableListOf<() -> Unit>()
        var loads = 0
        session.prepare(
            readCookies = { "MUSIC_U=old; os=pc; MUSIC_U=older" },
            expire = { deletion, done ->
                deletions.add(deletion)
                callbacks.add(done)
            },
            load = { loads++ }
        )
        assertEquals(1, deletions.size)
        assertEquals(0, loads)
        assertNull(session.capture("MUSIC_U=during_cleanup"))
        callbacks[0]()
        assertEquals(2, deletions.size)
        assertTrue(deletions.all { it.startsWith("MUSIC_U=; Max-Age=0; Path=/;") })
        assertFalse(deletions.first().contains("Domain="))
        assertTrue(deletions.last().endsWith("Domain=music.163.com"))
        assertEquals(0, loads)
        callbacks[1]()
        assertEquals(1, loads)
        assertNull(session.capture("MUSIC_U=old"))
        assertNull(session.capture("MUSIC_U=older; os=pc"))
        assertEquals(
            "os=pc; MUSIC_U=fresh==",
            session.capture("MUSIC_U=old; os=pc; MUSIC_U=fresh==; MUSIC_U=older")
        )
        assertNull(session.capture("MUSIC_U=another"))
    }

    @Test
    fun freshSessionRequiresAnExactNonemptyToken() {
        val session = netease()
        var loads = 0
        session.prepare(
            readCookies = { "X_MUSIC_U=value; MUSIC_U= " },
            expire = { _, _ -> error("No valid session to expire") },
            load = { loads++ }
        )
        assertEquals(1, loads)
        assertNull(session.capture("X_MUSIC_U=value; MUSIC_U= ; music_u=wrong_case"))
        assertEquals("MUSIC_U=first==", session.capture("MUSIC_U=first=="))
    }

    @Test
    fun closingBeforeEitherCallbackPreventsFurtherCleanupLoadingAndCapture() {
        for (completed in 0..1) {
            val session = netease()
            val callbacks = mutableListOf<() -> Unit>()
            session.prepare(
                readCookies = { "MUSIC_U=old" },
                expire = { _, done -> callbacks.add(done) },
                load = { error("Must not load a released WebView") }
            )
            if (completed == 1) callbacks[0]()
            session.close()
            callbacks[completed]()
            assertEquals(completed + 1, callbacks.size)
            assertNull(session.capture("MUSIC_U=new"))
        }
    }

    @Test
    fun closingAfterLoadRejectsLatePageFinished() {
        val session = netease()
        session.prepare({ null }, { _, _ -> error("Unexpected cleanup") }, {})
        session.close()
        assertNull(session.capture("MUSIC_U=late"))
    }

    @Test
    fun otherLoginsSkipCleanupAndKeepTheirOriginalHeaders() {
        for ((domain, key) in listOf(
            "https://www.bilibili.com" to "SESSDATA",
            "https://y.qq.com" to "qm_keyst",
            "https://music.163.com.example.org" to "MUSIC_U",
            "https://music.163.com" to "OTHER"
        )) {
            val session = WebLoginSession(domain, key)
            var loads = 0
            session.prepare(
                readCookies = { error("Unexpected cookie read") },
                expire = { _, _ -> error("Unexpected cleanup") },
                load = { loads++ }
            )
            assertEquals(1, loads)
            val header = "first=1; $key=existing; last=2"
            assertEquals(header, session.capture(header))
        }
    }
}
