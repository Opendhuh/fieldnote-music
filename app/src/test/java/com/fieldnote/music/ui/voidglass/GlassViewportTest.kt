package com.fieldnote.music.ui.voidglass

import org.junit.Assert.*
import org.junit.Test

class GlassViewportTest {
    private fun fullscreen() = GlassViewport().apply {
        window(1080, 2400)
        assertTrue(prepare(1f))
        assertEquals(805, sceneWidth)
        assertEquals(1789, sceneHeight)
        assertTrue(output(805, 1789))
    }

    @Test fun sameViewCanAcquireANativeBufferWithoutAResizeEvent() {
        val v = fullscreen()
        assertFalse(v.mismatch)
        assertFalse(v.prepare(1f))
        assertTrue(v.output(1080, 2400))
        assertTrue(v.mismatch)
        assertEquals(1080, v.outputWidth)
        assertEquals(2400, v.outputHeight)
        assertEquals(805, v.sceneWidth)
        assertEquals(1789, v.sceneHeight)
        assertTrue(v.output(805, 1789))
        assertFalse(v.mismatch)
    }

    @Test fun pausedSameSizeResumeRenewsHintAndSettlesAfterSwap() {
        val v = fullscreen()
        assertTrue(v.needsRedraw(805, 1789))
        assertFalse(v.needsRedraw(805, 1789))
        v.window(1080, 2400)
        assertTrue(v.prepare(1f))
        assertTrue(v.output(1080, 2400))
        assertTrue(v.needsRedraw(805, 1789))
        assertTrue(v.output(805, 1789))
        assertFalse(v.needsRedraw(805, 1789))
        assertFalse(v.prepare(1f))
    }

    @Test fun ignoredSizeHintDoesNotSpinWhilePlaybackIsPaused() {
        val v = fullscreen()
        v.output(1080, 2400)
        assertTrue(v.needsRedraw(1080, 2400))
        assertTrue(v.needsRedraw(1080, 2400))
        repeat(10) { assertFalse(v.needsRedraw(1080, 2400)) }
        assertEquals(1080, v.outputWidth)
    }

    @Test fun rotationSmallWindowAndSlowFramesKeepViewAndOutputSeparate() {
        val v = fullscreen()
        v.window(2400, 1080)
        assertTrue(v.prepare(1f))
        assertEquals(1789, v.sceneWidth)
        assertEquals(805, v.sceneHeight)
        v.output(2400, 1080)
        assertTrue(v.prepare(.78f))
        assertEquals(2400, v.outputWidth)
        assertEquals(1080, v.outputHeight)
        assertTrue(v.sceneHeight < 805)
        v.window(360, 695)
        assertTrue(v.prepare(1f))
        assertEquals(360, v.sceneWidth)
        assertEquals(695, v.sceneHeight)
        assertTrue(v.output(360, 695))
        assertFalse(v.mismatch)
    }

    @Test fun zeroDimensionsNeverBecomeDrawableAndCanRecover() {
        val v = fullscreen()
        v.window(0, 0)
        assertFalse(v.drawable)
        assertFalse(v.prepare(1f))
        assertFalse(v.output(0, 2400))
        assertFalse(v.output(1080, 0))
        v.window(1080, 2400)
        assertTrue(v.drawable)
        assertTrue(v.prepare(1f))
        assertTrue(v.output(1080, 2400))
        assertTrue(v.describe().contains("viewport=1080x2400"))
    }

    @Test fun delayedWindowRecoveryIsBoundedAndResetsOnSuccessOrNewWindow() {
        val v = fullscreen()
        for (delay in listOf(0L, 0L, 0L, 80L, 200L, 480L, 900L)) {
            assertFalse(v.output(0, 0))
            assertEquals(delay, v.retryDelayMs())
        }
        repeat(5) { assertNull(v.retryDelayMs()) }
        assertTrue(v.output(1080, 2400))
        assertEquals(0L, v.retryDelayMs())
        repeat(6) { v.retryDelayMs() }
        assertNull(v.retryDelayMs())
        v.window(2400, 1080)
        assertEquals(0L, v.retryDelayMs())
    }

    @Test fun recreatedSurfaceKeepsPhaseWithoutCountingTimeInBackground() {
        val old = GlassClock()
        repeat(1201) { old.frame(it * 10_000_000L) }
        val resumed = GlassClock(old.elapsedMs)
        resumed.frame(301_000_000_000L)
        assertEquals(.25f, PrismMesh.phase(resumed.elapsedMs), 0f)
        resumed.frame(301_010_000_000L)
        assertEquals(12_010.0, resumed.elapsedMs, 0.0)
    }
}
