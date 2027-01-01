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

/** Lower star density before reducing resolution. Freeze only under sustained load. */
internal class GlassClock(initialMs: Double = 0.0) {
    // TextureView snapshots the phase on the UI thread before replacing a surface.
    @Volatile var elapsedMs = initialMs
        private set
    var quality = 1f
        private set
    var frozen = false
        private set
    // stardust.vert groups 8 distant stars, a splinter and 24 dust grains.
    var particles = 28 * 33
        private set
    private var coastMs = 0.0
    val coasting get() = coastMs > 0.0
    private var last = -1L
    private var pressure = 0
    fun resetTiming(easePause: Boolean = false) {
        last = -1
        pressure = 0
        frozen = false
        coastMs = if (easePause) 280.0 else 0.0
    }
    fun frame(ns: Long) {
        if (frozen) return
        val dt = if (last < 0) 0.0 else (ns - last).coerceAtLeast(0L) / 1e6
        last = ns
        val step = dt.coerceAtMost(80.0)
        if (coasting) {
            // Integrate linearly falling speed so the stopping distance is independent of refresh rate.
            val next = (coastMs - step).coerceAtLeast(0.0)
            elapsedMs = (elapsedMs + (coastMs * coastMs - next * next) / 560.0) % PrismMesh.PERIOD_MS
            coastMs = next
            return
        }
        elapsedMs = (elapsedMs + step) % PrismMesh.PERIOD_MS
        pressure = (pressure + if (dt > 35) 2 else -1).coerceAtLeast(0)
        if (pressure >= 80) {
            when {
                particles > 12 * 33 -> particles = 12 * 33
                quality > .65f -> quality *= .78f
                else -> frozen = true
            }
            last = -1
            pressure = 0
        }
    }
}

internal fun coverKeys(current: String?, recent: List<String>): List<String> =
    (listOfNotNull(current) + recent).asSequence().map(String::trim)
        .filter { it.isNotEmpty() }.distinct().take(PrismMesh.MAX_COVERS).toList()

internal fun shardImageKeys(
    current: String?,
    recent: List<String>,
    customImages: List<String>,
    keepCurrentCover: Boolean
): List<String> {
    val custom = customImages.asSequence().map(String::trim)
        .filter { it.isNotEmpty() }.distinct().take(PrismMesh.MAX_COVERS).toList()
    if (custom.isEmpty()) return coverKeys(current, recent)
    val active = current?.trim()?.takeIf { it.isNotEmpty() }
    return if (keepCurrentCover && active != null) {
        (listOf(active) + custom).distinct().take(PrismMesh.MAX_COVERS)
    } else custom
}

internal fun isSingleShatter(
    current: String?,
    customImages: List<String>,
    keepCurrentCover: Boolean
): Boolean {
    val custom = customImages.asSequence().map(String::trim).filter { it.isNotEmpty() }.distinct().take(2).toList()
    if (custom.size != 1) return false
    return !keepCurrentCover || current.isNullOrBlank()
}
