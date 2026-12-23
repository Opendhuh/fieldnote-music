package com.fieldnote.music.ui.player

/**
 * Keeps gestures in list coordinates even when the original cell scrolls off screen.
 * All queue rows have the same measured height, including at larger font scales.
 */
internal data class QueueDrag(val from: Int, val startY: Float, val grabY: Float, val rowPx: Int) {
    fun destination(y: Float, firstIndex: Int, firstOffset: Int, count: Int): Int {
        val center = y - grabY + rowPx * .5f
        // The offset is the clipped portion of the first visible cell.
        val index = firstIndex + kotlin.math.floor((center + firstOffset) / rowPx).toInt()
        return index.coerceIn(0, count - 1)
    }

    /** The slot at 'to' is vacant. Render the lifted entry separately, above the list. */
    fun sourceAt(slot: Int, to: Int): Int? = when {
        slot == to -> null
        slot in from until to -> slot + 1
        slot > to && slot <= from -> slot - 1
        else -> slot
    }

    /** Return a signed speed in pixels/second. Holding still near the edge must not reorder. */
    fun edgeVelocity(y: Float, viewport: Int): Float {
        val zone = minOf(rowPx * .8f, viewport * .25f)
        if (zone <= 0f || kotlin.math.abs(startY - y) < rowPx * .06f) return 0f
        val intensity = when {
            y < zone -> (y - zone) / zone
            y > viewport - zone -> (y - viewport + zone) / zone
            else -> 0f
        }
        return intensity.coerceIn(-1f, 1f) * rowPx * 9f
    }
}
