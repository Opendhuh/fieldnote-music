package com.fieldnote.music.ui.voidglass

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.exp
import kotlin.math.sin

class GlassMotionTest {
    @Test fun quarterFramesAndRelayCloseExactly() {
        assertEquals(0f, PrismMesh.phase(0.0), 0f)
        assertEquals(.25f, PrismMesh.phase(12_000.0), 0f)
        assertEquals(.50f, PrismMesh.phase(24_000.0), 0f)
        assertEquals(PrismMesh.phase(0.0).toBits(), PrismMesh.phase(48_000.0).toBits())
        for (step in 0..3) {
            assertEquals(step.toFloat(), PrismMesh.phase(16_000.0 * step) * 3f + (if (step == 3) 3f else 0f), 1e-6f)
        }
        assertEquals(PrismMesh.phase(3_730.5), PrismMesh.phase(51_730.5), 0f)
    }

    @Test fun deterministicFragmentsRespectMotionAndAtlasBounds() {
        val data = PrismMesh.vertices()
        assertEquals(data, PrismMesh.vertices())
        val stride = PrismMesh.STRIDE
        val faces = mutableMapOf<Pair<Float,Float>,Int>()
        for (i in 0 until data.limit() step 3 * stride) {
            val center = data[i + 4] to data[i + 5]
            faces[center] = faces.getOrDefault(center, 0) + 1
            assertTrue(data[i + 6] in .16f..1f)
            assertTrue(data[i + 7].toInt() in 0 until PrismMesh.MAX_COVERS)
            assertTrue(data[i + 10] in .018f.. .055f)
            assertTrue(data[i + 11] in .040f.. .145f)
            assertTrue(kotlin.math.abs(data[i + 15]) <= .80f)
            for (j in 16..17) assertTrue(data[i+j] in setOf(1f, 2f, 3f))
        }
        assertEquals(34, faces.size)
        assertTrue(faces.values.all { it in 3..5 })
        assertTrue(faces.values.count { it == 3 } >= 10)
        assertTrue(faces.values.count { it >= 4 } >= 10)
    }

    @Test fun pulseClampsRejectsReentryAndComesToRest() {
        val pulse = Impulse().fire(0L, 5f)
        assertEquals(1f, pulse.strength, 0f)
        assertEquals(exp(-12f * .03f) * sin(45f * .03f), pulse.kick(30_000_000L), 1e-6f)
        assertSame(pulse, pulse.fire(149_999_999L, .2f))
        assertEquals(.2f, pulse.fire(150_000_000L, .2f).strength, 0f)
        assertSame(pulse, pulse.fire(500_000_000L, Float.NaN))
        assertEquals(0f, pulse.flash(240_000_000L), 0f)
        assertEquals(0f, pulse.kick(250_000_000L), 0f)
    }

    @Test fun clockUsesFrameTimeWithoutBackgroundCatchUp() {
        val clock = GlassClock()
        repeat(4801) { clock.frame(it * 10_000_000L) }
        assertEquals(0.0, clock.elapsedMs, 0.0)
        clock.frame(50_000_000_000L)
        assertEquals(80.0, clock.elapsedMs, 0.0)
        clock.resetTiming()
        clock.frame(160_000_000_000L)
        assertEquals(80.0, clock.elapsedMs, 0.0)
        assertEquals(1f, clock.quality, 0f)
    }

    @Test fun slowRenderingThinsTheExistingStarFieldBeforeScalingThenFreezing() {
        val clock = GlassClock()
        assertEquals(924, clock.particles)
        repeat(41) { clock.frame(it * 50_000_000L) }
        assertEquals(396, clock.particles)
        assertEquals(1f, clock.quality, 0f)
        assertFalse(clock.frozen)
        for (i in 41..82) clock.frame(i * 50_000_000L)
        assertEquals(.78f, clock.quality, 1e-5f)
        assertFalse(clock.frozen)
        for (i in 83..123) clock.frame(i * 50_000_000L)
        assertEquals(.6084f, clock.quality, 1e-5f)
        assertFalse(clock.frozen)
        for (i in 124..171) clock.frame(i * 50_000_000L)
        assertTrue(clock.frozen)
        val frozenTime = clock.elapsedMs
        clock.frame(50_000_000_000L)
        assertEquals(frozenTime, clock.elapsedMs, 0.0)
        clock.resetTiming()
        clock.frame(80_000_000_000L)
        assertFalse(clock.frozen)
        assertEquals(frozenTime, clock.elapsedMs, 0.0)
    }

    @Test fun albumSelectionIsBoundedAndCurrentFirst() {
        assertTrue(coverKeys(null, listOf("  ")).isEmpty())
        val urls = (1..20).map { "cover-$it" }
        assertEquals(listOf("now") + urls.take(11), coverKeys(" now ", listOf("now", "", "cover-1") + urls))
    }

    @Test fun customShardGalleryOverridesCoversAndTriggersSingleShatter() {
        val recent = listOf("r1", "r2")
        // Empty custom list falls back to track covers.
        assertEquals(listOf("now", "r1", "r2"), shardImageKeys("now", recent, emptyList(), false))
        assertFalse(isSingleShatter("now", emptyList(), false))

        // Single custom image without keepCurrentCover triggers single-shatter mode.
        assertEquals(listOf("/img/a.jpg"), shardImageKeys("now", recent, listOf("/img/a.jpg"), false))
        assertTrue(isSingleShatter("now", listOf("/img/a.jpg"), false))

        // Keeping current cover prepends slot 0 and disables single-shatter when a cover exists.
        assertEquals(listOf("now", "/img/a.jpg"), shardImageKeys("now", recent, listOf("/img/a.jpg"), true))
        assertFalse(isSingleShatter("now", listOf("/img/a.jpg"), true))
        assertTrue(isSingleShatter(null, listOf("/img/a.jpg"), true))

        // Multiple custom images cap at MAX_COVERS and disable single-shatter.
        val many = (1..15).map { "/img/$it.jpg" }
        assertEquals(many.take(12), shardImageKeys("now", recent, many, false))
        assertEquals(listOf("now") + many.take(11), shardImageKeys("now", recent, many, true))
        assertFalse(isSingleShatter("now", many, false))
    }

    @Test fun pauseGlidesToRestAtSamePhaseAcrossRefreshRates() {
        for (fps in listOf(30, 60, 90, 120)) {
            val clock = GlassClock()
            clock.resetTiming(easePause = true)
            var n = 0
            while (clock.coasting && n < fps) clock.frame(n++ * 1_000_000_000L / fps)
            assertFalse(clock.coasting)
            assertEquals(140.0, clock.elapsedMs, .0001)
            assertEquals(924, clock.particles)
        }
    }

    @Test fun backgroundOrReducedMotionCancelsPauseGlideImmediately() {
        val clock = GlassClock()
        clock.resetTiming(easePause = true)
        clock.frame(0)
        clock.frame(16_666_666)
        assertTrue(clock.coasting)
        val stop = clock.elapsedMs
        clock.resetTiming()
        assertFalse(clock.coasting)
        clock.frame(10_000_000_000)
        assertEquals(stop, clock.elapsedMs, 0.0)
    }
}
