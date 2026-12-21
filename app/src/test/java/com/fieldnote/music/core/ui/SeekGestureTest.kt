package com.fieldnote.music.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeekGestureTest {
    @Test fun draggingPreviewsButOnlyOneReleaseSeeksThePlayer() {
        val gesture = SeekGesture()
        var preview: Float? = null
        val seeks = mutableListOf<Float>()
        repeat(81) { x -> gesture.move(x.toFloat(), 100) { preview = it } }
        assertEquals(.80f, preview)
        gesture.finish({ seeks.add(it) }, { preview = it })
        gesture.finish({ seeks.add(it) }, { preview = it })
        assertEquals(listOf(.80f), seeks)
        assertNull(preview)
    }

    @Test fun cancellingAnInterruptedDragDoesNotSeekTheNextTrack() {
        val gesture = SeekGesture()
        var preview: Float? = null
        gesture.move(33f, 100) { preview = it }
        gesture.cancel { preview = it }
        gesture.finish({ error("stale seek") }, { preview = it })
        assertNull(preview)
    }

    @Test fun edgesClampAndInvalidCoordinatesAreIgnored() {
        val gesture = SeekGesture()
        val positions = mutableListOf<Float?>()
        for (position in listOf(-2f, 10f, 31f, Float.NaN)) {
            gesture.move(position, 20) { positions.add(it) }
        }
        gesture.move(0f, 0) { positions.add(it) }
        assertEquals(listOf(0f, .5f, 1f), positions)
    }
}
