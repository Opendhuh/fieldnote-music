package com.fieldnote.music.ui.hex

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HexMediaRangeTest {
    @Test fun acceptsWholeFileProbeAndSeekWithoutTruncatingLongLengths() {
        val size = 5_000_000_000L
        assertEquals(0L until size, mediaRange(null, size))
        assertEquals(0L..0L, mediaRange("bytes=0-0", size))
        assertEquals(4_999_999_950L until size, mediaRange("bytes=4999999950-", size))
        assertEquals(4_999_999_950L until size, mediaRange("bytes=-50", size))
        assertEquals(0L..5L, mediaRange("bytes=-12", 6))
        assertEquals(1L..5L, mediaRange("BYTES=1-15", 6))
    }

    @Test fun malformedMultiAndOutOfBoundsRangesAreRefused() {
        for (input in listOf("bytes=7-", "bytes=4-3", "bytes=-", "bytes=-0", "bytes=--9",
            "bytes=0-1,4-6", "bytes=x-1", "bytes=9223372036854775808-", "other=0-0")) {
            assertNull(input, mediaRange(input, 7))
        }
        assertNull(mediaRange(null, 0))
    }

    @Test fun byteWindowNeverReadsBeyondItsLastByteAndClosesProvider() {
        var closed = false
        val source = object : java.io.ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5, 6, 7)) {
            override fun close() { closed = true }
        }
        HexMediaBody(source, 4).use {
            assertEquals(1, it.read())
            assertEquals(1L, it.skip(1L))
            assertArrayEquals(byteArrayOf(3, 4), it.readBytes())
            assertEquals(-1, it.read())
        }
        assertTrue(closed)
        assertEquals(5, source.read())
    }
}
