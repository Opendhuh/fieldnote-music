package com.fieldnote.music.ui.voidglass

import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Three sizes are intentionally separate: the Android view, the capped artwork texture,
 * and the buffer actually dequeued by EGL. The last one can change on a swap without
 * any change to the view. Only the rendering thread touches this state.
 */
internal class GlassViewport {
    var viewWidth = 0
        private set
    var viewHeight = 0
        private set
    var sceneWidth = 0
        private set
    var sceneHeight = 0
        private set
    var scale = 1f
        private set
    var outputWidth = 0
        private set
    var outputHeight = 0
        private set
    val drawable get() = viewWidth > 0 && viewHeight > 0
    val mismatch get() = outputWidth != sceneWidth || outputHeight != sceneHeight
    private var dirty = true
    private var settlement = 0
    private var retries = 0

    // Three frame callbacks cover the common case. Switching tasks can take much
    // longer than three vsyncs at 120 Hz, so allow a bounded series of delayed probes.
    fun retryDelayMs(): Long? {
        val delay = when (retries) {
            0, 1, 2 -> 0L
            3 -> 80L
            4 -> 200L
            5 -> 480L
            6 -> 900L
            else -> return null
        }
        retries++
        return delay
    }


    fun window(width: Int, height: Int) {
        retries = 0
        viewWidth = width
        viewHeight = height
        // A resumed TextureView may have restored its own default buffer size.
        dirty = true
    }

    /** True when the buffer-size hint should be renewed, even for same-size re-entry. */
    fun prepare(quality: Float): Boolean {
        if (!drawable) return false
        val factor = minOf(1f, sqrt(1_440_000f / (viewWidth.toFloat() * viewHeight))) * quality
        if (!dirty && factor == scale) return false
        scale = factor
        sceneWidth = (viewWidth * factor).roundToInt().coerceAtLeast(1)
        sceneHeight = (viewHeight * factor).roundToInt().coerceAtLeast(1)
        dirty = false
        settlement = 3
        return true
    }

    fun output(width: Int, height: Int): Boolean {
        if (width <= 0 || height <= 0) return false
        retries = 0
        outputWidth = width
        outputHeight = height
        return true
    }

    /** BufferQueue picks up a size hint on a subsequent dequeue. Even a still image
     * needs a follow-up draw, but a driver ignoring the hint must not cause a loop. */
    fun needsRedraw(afterWidth: Int, afterHeight: Int): Boolean {
        if (settlement == 0) return false
        val changed = afterWidth != outputWidth || afterHeight != outputHeight
        val first = settlement == 3
        --settlement
        if (!first && !changed && !mismatch) settlement = 0
        return settlement > 0
    }

    fun describe() = "view=${viewWidth}x$viewHeight fbo=${sceneWidth}x$sceneHeight " +
        "egl=${outputWidth}x$outputHeight viewport=${outputWidth}x$outputHeight"
}
