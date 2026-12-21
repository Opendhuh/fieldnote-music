package com.fieldnote.music.ui.player

import com.fieldnote.music.core.ui.deskQuiet
import com.fieldnote.music.data.source.LyricLine
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeskLogicTest {
    @Test fun timeFollowsLocalMidnightAndAlignsToNextSecond() {
        val late = LocalDateTime.of(2026, 12, 31, 23, 59, 59, 999_000_000)
        val before = deskTime(late)
        val after = deskTime(late.plusNanos(1_000_000))
        assertEquals("23:59:59", before.stamp)
        assertEquals(1L, before.nextTickMs)
        assertEquals("00:00:00", after.stamp)
        assertTrue(after.date.startsWith("01月01日"))
        assertEquals(1_000L, after.nextTickMs)
    }

    @Test fun windowAspectDeterminesLayoutEvenIfRotationIsNotHonored() {
        assertFalse(deskWide(390f, 844f))
        assertTrue(deskWide(844f, 390f))
        assertFalse(deskWide(610f, 600f))
        assertFalse(deskWide(610f, 0f))
    }

    @Test fun rotateDoesNotUnlockBeforeReplacementActivityExists() {
        assertNull(restoredOrientation(-1, 6, recreating = true, finishing = false))
        assertEquals(-1, restoredOrientation(-1, 6, recreating = false, finishing = false))
        assertEquals(1, restoredOrientation(1, 6, recreating = false, finishing = false))
        assertNull(restoredOrientation(-1, -1, recreating = false, finishing = false))
        assertNull(restoredOrientation(-1, 6, recreating = false, finishing = true))
    }

    @Test fun powerSaverBackgroundSettingsAndReducedMotionStopDecorations() {
        assertFalse(deskQuiet(reduced = false, saving = false, resumed = true, panelOpen = false))
        assertTrue(deskQuiet(true, false, true, false))
        assertTrue(deskQuiet(false, true, true, false))
        assertTrue(deskQuiet(false, false, false, false))
        assertTrue(deskQuiet(false, false, true, true))
    }

    @Test fun seekPreviewAndCommitUseBoundedMilliseconds() {
        assertNull(deskSeek(0L, .5f))
        assertNull(deskSeek(-1L, .5f))
        assertNull(deskSeek(10_000L, Float.NaN))
        assertNull(deskSeek(10_000L, Float.POSITIVE_INFINITY))
        assertEquals(0L, deskSeek(10_000L, -.02f))
        assertEquals(10_000L, deskSeek(10_000L, 1.05f))
        assertEquals(2_500L, deskSeek(10_000L, .25f))
        assertEquals(86_400_001L, deskSeek(86_400_001L, 1f))
    }

    @Test fun lyricsAdvanceAtThreeHundredMillisecondsAndAllowRewind() {
        val lines = listOf(LyricLine(1_000L, "潮"), LyricLine(2_000L, "汐"))
        assertEquals("" to "潮", deskVerses(lines, 699L))
        assertEquals("潮" to "汐", deskVerses(lines, 700L))
        assertEquals("汐" to "", deskVerses(lines, 1_700L))
        assertEquals("潮" to "汐", deskVerses(lines, 1_320L))
        assertEquals("" to "", deskVerses(emptyList(), 0L))
    }

    @Test fun simultaneousTimestampsUseLastLineAndNeverOverflow() {
        val lines = listOf(LyricLine(50L, "a"), LyricLine(50L, "b"), LyricLine(5_000L, "c"))
        assertEquals("b" to "c", deskVerses(lines, 0L))
        assertEquals("c" to "", deskVerses(lines, Long.MAX_VALUE))
    }
}
