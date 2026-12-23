package com.fieldnote.music.ui.voidglass

import kotlin.math.exp
import kotlin.math.sin

internal data class Impulse(val start: Long = -1L, val strength: Float = 0f) {
    private fun seconds(now: Long) = (now - start).coerceAtLeast(0) / 1_000_000_000f
    fun flash(now: Long): Float {
        if (start < 0 || now < start) return 0f
        val t = seconds(now)
        if (t >= .24f) return 0f
        val s = ((.24f - t) / .05f).coerceIn(0f, 1f)
        return strength * exp(-12f * t) * s * s * (3 - 2 * s)
    }
    fun kick(now: Long): Float = flash(now) * sin(45f * seconds(now))
    fun fire(now: Long, intensity: Float): Impulse {
        if (!intensity.isFinite() || intensity <= 0 || (start >= 0 && now - start < 150_000_000L)) return this
        return Impulse(now, intensity.coerceAtMost(1f))
    }
}

/** The GL clock advances only while visible. Scale down first, freeze only under sustained load. */
internal class GlassClock {
    var elapsedMs = 0.0
        private set
    var quality = 1f
        private set
    var frozen = false
        private set
    private var last = -1L
    private var pressure = 0
    fun resetTiming() { last = -1; pressure = 0; frozen = false }
    fun frame(ns: Long) {
        if (frozen) return
        val dt = if (last < 0) 0.0 else (ns - last).coerceAtLeast(0L) / 1e6
        last = ns
        elapsedMs = (elapsedMs + dt.coerceAtMost(80.0)) % PrismMesh.PERIOD_MS
        pressure = (pressure + if (dt > 35) 2 else -1).coerceAtLeast(0)
        if (pressure >= 80) {
            if (quality > .65f) quality *= .78f else frozen = true
            last = -1
            pressure = 0
        }
    }
}

internal fun coverKeys(current: String?, recent: List<String>): List<String> =
    (listOfNotNull(current) + recent).asSequence().map(String::trim)
        .filter { it.isNotEmpty() }.distinct().take(PrismMesh.MAX_COVERS).toList()
