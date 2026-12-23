package com.fieldnote.music.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueDragTest {
    @Test fun previewAlwaysMatchesOneRemoveThenInsertEvenWithDuplicateTracks() {
        val ids = (1L..9L).toList()
        for (from in ids.indices) for (to in ids.indices) {
            val drag = QueueDrag(from, 9f, 9f, 66)
            val preview = ids.indices.map { slot ->
                ids[drag.sourceAt(slot, to) ?: from]
            }
            val expected = ids.toMutableList().apply { add(to, removeAt(from)) }
            assertEquals(expected, preview)
            assertEquals(1, ids.indices.count { drag.sourceAt(it, to) == null })
        }
    }

    @Test fun holdPointAndPartialFirstRowAreRespectedAcrossScroll() {
        // Slot #5 (zero-based) begins at 180px. Finger grabs 95px down its 100px row.
        val drag = QueueDrag(5, 275f, 95f, 100)
        assertEquals(5, drag.destination(275f, 3, 20, 100))
        assertEquals(5, drag.destination(324f, 3, 20, 100))
        assertEquals(6, drag.destination(325f, 3, 20, 100))
        assertEquals(4, drag.destination(224f, 3, 20, 100))
        assertEquals(52, drag.destination(275f, 50, 20, 100))
        assertEquals(0, drag.destination(-400f, 0, 0, 100))
        assertEquals(99, drag.destination(900f, 97, 0, 100))
    }

    @Test fun edgeMotionIsBoundedAndDoesNotStartOnStationaryLongPress() {
        val drag = QueueDrag(0, 11f, 11f, 100)
        assertEquals(0f, drag.edgeVelocity(11f, 400), 0f)
        assertEquals(0f, drag.edgeVelocity(200f, 400), 0f)
        assertTrue(drag.edgeVelocity(30f, 400) < 0f)
        assertTrue(drag.edgeVelocity(350f, 400) > 0f)
        assertEquals(900f, drag.edgeVelocity(900f, 400), 0f)
        assertEquals(-900f, drag.edgeVelocity(-900f, 400), 0f)
    }
}
