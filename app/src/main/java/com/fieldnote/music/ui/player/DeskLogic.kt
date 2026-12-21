package com.fieldnote.music.ui.player

import com.fieldnote.music.data.source.LyricLine
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

// The path atlas accepts 0..9 irrespective of the device's numbering system.
private val clockFormat = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)
private val dateFormat = DateTimeFormatter.ofPattern("MM月dd日   ·   EEEE", Locale.CHINA)

internal data class DeskTime(val stamp: String, val date: String, val nextTickMs: Long)

internal fun deskTime(now: LocalDateTime) = DeskTime(
    stamp = now.format(clockFormat),
    date = now.format(dateFormat),
    nextTickMs = 1_000L - now.nano / 1_000_000
)

// A forced orientation may still yield a narrow freeform/split-screen window.
// Choose the column count from the available size, not the requested lock.
internal fun deskWide(width: Float, height: Float) = width > 0 && height > 0 && width >= height * 1.15f

internal fun restoredOrientation(
    original: Int, requested: Int, recreating: Boolean, finishing: Boolean
): Int? = original.takeIf { !recreating && !finishing && requested != original }

/**
 * parseLrc returns ordered timestamps. Upper bound keeps the last matching line
 * when multiple entries share a timestamp, including after a backward seek.
 */
internal fun deskVerses(lines: List<LyricLine>, positionMs: Long): Pair<String, String> {
    val target = positionMs.coerceIn(0L, Long.MAX_VALUE - 300L) + 300L
    var lo = 0
    var hi = lines.size
    while (lo < hi) {
        val middle = (lo + hi) ushr 1
        if (lines[middle].timeMs <= target) lo = middle + 1 else hi = middle
    }
    return lines.getOrNull(lo - 1)?.text.orEmpty() to lines.getOrNull(lo)?.text.orEmpty()
}

internal fun deskSeek(durationMs: Long, fraction: Float): Long? {
    if (durationMs <= 0 || !fraction.isFinite()) return null
    return (durationMs * fraction.coerceIn(0f, 1f).toDouble()).roundToLong().coerceIn(0L, durationMs)
}
