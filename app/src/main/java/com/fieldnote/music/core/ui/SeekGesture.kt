package com.fieldnote.music.core.ui

/**
 * Pointer updates preview the time. Only releasing an active drag commits to Media3, so a
 * drag cannot trigger decoder seeks and system widget broadcasts at display refresh rate.
 */
internal class SeekGesture {
    private var candidate: Float? = null

    fun move(position: Float, width: Int, preview: (Float?) -> Unit) {
        if (width <= 0 || !position.isFinite()) return
        candidate = (position / width).coerceIn(0f, 1f)
        preview(candidate)
    }

    fun finish(commit: (Float) -> Unit, preview: (Float?) -> Unit) {
        val value = candidate ?: return
        candidate = null
        commit(value)
        preview(null)
    }

    fun cancel(preview: (Float?) -> Unit) {
        candidate = null
        preview(null)
    }
}
