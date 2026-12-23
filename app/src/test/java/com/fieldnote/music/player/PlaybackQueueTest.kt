package com.fieldnote.music.player

import com.fieldnote.music.data.source.LyricLine
import com.fieldnote.music.domain.model.LoopMode
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.ui.player.OpticalAction
import com.fieldnote.music.ui.player.opticalAction
import org.junit.Assert.*
import org.junit.Test

class PlaybackQueueTest {
    private fun song(name: String) = Track(name, SourceType.NCM, name, name, "林澈", "", 252000)
    private val songs = listOf("潮汐", "离岸", "北纬三十度").map(::song)
    private val base = PlaybackQueue.start(songs, 0, pulse = true)
    private val d = song("回声")
    private val e = song("橙色公路")
    private fun PlaybackQueue.skip(mode: LoopMode = LoopMode.LIST) = select(entries[nextIndex(mode)].id)

    @Test fun insertedSongsPlayInOrderThenRejoinPulseWithoutReplacingSession() {
        val requests = base.enqueue(d, true).enqueue(e, true)
        assertEquals(listOf(songs.first(), d, e) + songs.drop(1), requests.tracks)
        val first = requests.skip()
        assertEquals(d, first.current?.track)
        assertEquals(e, first.skip().current?.track)
        assertEquals(songs[1], first.skip().skip().current?.track)
        assertEquals(base.sessionId, first.skip().skip().sessionId)
        assertNotEquals(base.sessionId, PlaybackQueue.start(songs, 0).sessionId)
    }

    @Test fun duplicateSongInTailAndAsRequestHasDistinctOccurrenceIds() {
        val repeat = songs.first()
        val q = base.enqueue(repeat, false).enqueue(repeat, true)
        assertEquals(5, q.entries.map { it.id }.distinct().size)
        val after = q.skip()
        assertEquals(repeat, after.current?.track)
        assertNotEquals(q.current?.id, after.current?.id)
        assertEquals(1, after.currentIndex)
        assertEquals(QueueKind.TAIL, after.entries.last().kind)
        assertEquals(songs[1], after.skip().current?.track)
    }

    @Test fun movingAPreviousOccurrenceDoesNotShiftActiveSongOrAddADuplicate() {
        val start = PlaybackQueue.start(songs, 1, pulse = true)
        val first = start.entries.first()
        val queued = start.enqueue(first.track, true, first.id)
        assertEquals(start.current, queued.current)
        assertEquals(0, queued.currentIndex)
        assertEquals(3, queued.entries.size)
        assertEquals(first.id, queued.entries[1].id)
        assertEquals(QueueKind.PULSE, queued.skip().current?.kind)
        val tail = queued.enqueue(first.track, false, first.id)
        assertEquals(listOf(songs[1], songs[2], songs[0]), tail.tracks)
        assertEquals(first.id, tail.entries.last().id)
        assertSame(tail, tail.enqueue(first.track, true, -1))
        assertSame(tail, tail.enqueue(songs[1], true, tail.current!!.id))
    }

    @Test fun allDirectionsAcrossCurrentAndSameSongMatchVisibleDropOrder() {
        val tracks = songs + songs + songs
        for (active in tracks.indices) {
            val q = PlaybackQueue.start(tracks, active)
            val ids = q.entries.map { it.id }
            for (from in ids.indices) for (to in ids.indices) {
                val expected = ids.toMutableList().apply { add(to, removeAt(from)) }
                val moved = q.move(ids[from], ids[to])
                assertEquals(expected, moved.entries.map { it.id })
                assertEquals(ids[active], moved.current?.id)
                assertEquals(expected[(moved.currentIndex + 1) % expected.size], moved.skip().current?.id)
            }
        }
    }

    @Test fun staleDragIsHarmlessAfterReplacingTheQueue() {
        val current = PlaybackQueue.start(songs, 2)
        assertSame(current, current.move(base.entries[0].id, current.entries[1].id))
        assertSame(current, current.move(current.entries[0].id, base.entries[1].id))
        assertSame(current, current.select(base.entries[1].id))
    }

    @Test fun shuffleHonorsReorderedRequestsAndReturnsToRandomWhenConsumed() {
        val q = base.enqueue(d, true).enqueue(e, true)
        val swapped = q.move(q.entries[2].id, q.entries[1].id)
        val first = swapped.skip(LoopMode.SHUFFLE)
        assertEquals(e, first.current?.track)
        val second = first.skip(LoopMode.SHUFFLE)
        assertEquals(d, second.current?.track)
        assertTrue(second.entries.none { it.kind == QueueKind.NEXT })
        assertNotEquals(second.currentIndex, second.nextIndex(LoopMode.SHUFFLE))
    }

    @Test fun droppingIntoRequestsPreservesTheRunButDroppingOutsideReleasesPriority() {
        val q = base.enqueue(d, true).enqueue(e, true)
        val inserted = q.move(q.entries[4].id, q.entries[1].id)
        assertEquals(listOf(songs[2], d, e), inserted.entries.filter { it.kind == QueueKind.NEXT }.map { it.track })
        val restored = inserted.move(inserted.entries[1].id, inserted.entries.last().id)
        assertEquals(q, restored)
        val moved = q.move(q.entries[1].id, q.entries.last().id)
        assertEquals(QueueKind.NORMAL, moved.entries.last().kind)
        assertEquals(e, moved.skip(LoopMode.SHUFFLE).current?.track)
    }

    @Test fun undoRestoresOnlyOrderNeverRollsBackProgressLyricsOrPlayback() {
        for ((playing, loading) in listOf(true to false, false to false, false to true)) {
            val state = PlaybackUiState(
                order = base, currentTrack = songs.first(), isPlaying = playing, isLoading = loading,
                positionMs = 84000, durationMs = 252000, lyrics = listOf(LyricLine(83000, "海风"))
            )
            val newOrder = base.enqueue(d, true)
            val edited = state.copy(order = newOrder)
            val token = QueueEdit(state.order, 5)
            val live = edited.copy(positionMs = 86000)
            assertEquals(state.copy(positionMs = 86000), token.restore(live, 5))
            assertNull(token.restore(live, 6))
            assertNull(token.restore(live.copy(order = newOrder.skip()), 5))
        }
    }

    @Test fun prefetchAndSkipShareTheSameChoiceUntilEdited() {
        val selection = NextSelection()
        val prediction = selection.peek(base, LoopMode.SHUFFLE)
        repeat(100) { assertEquals(prediction, selection.peek(base, LoopMode.SHUFFLE)) }
        val queued = base.enqueue(d, true)
        assertEquals(1, selection.peek(queued, LoopMode.SHUFFLE))
        assertEquals(1, selection.peek(queued, LoopMode.SINGLE)) // explicit skip
        val moved = queued.move(queued.current!!.id, queued.entries.last().id)
        assertEquals(0, selection.peek(moved, LoopMode.LIST))
    }

    @Test fun idleQueueWaitsForExplicitStartAndRespectsFifo() {
        val empty = PlaybackQueue()
        assertEquals(-1, empty.nextIndex(LoopMode.SHUFFLE))
        val ordered = empty.enqueue(d, true).enqueue(e, true)
        assertNull(ordered.current)
        assertEquals(-1, ordered.currentIndex)
        assertEquals(d, ordered.skip().current?.track)
        assertEquals(e, ordered.skip().skip().current?.track)
        assertEquals(0, empty.playNow(d).nextIndex(LoopMode.SHUFFLE))
    }

    @Test fun playNowKeepsAlreadyQueuedRequests() {
        val q = base.enqueue(d, true).playNow(e)
        assertEquals(e, q.current?.track)
        assertEquals(d, q.skip().current?.track)
        assertEquals(songs[1], q.skip().skip().current?.track)
    }

    @Test fun newTitleMustNotControlAnOldMediaItemWhileResolving() {
        val waiting = PlaybackUiState(order = base, currentTrack = songs.first(), isPlaying = true, isLoading = true)
        assertFalse(PlaybackUiState().canSeek)
        assertFalse(waiting.canSeek)
        assertEquals(OpticalAction.WAIT, waiting.opticalAction)
        val ready = waiting.copy(isLoading = false)
        assertTrue(ready.canSeek)
        assertEquals(OpticalAction.PAUSE, ready.opticalAction)
        assertEquals(OpticalAction.PLAY, ready.copy(isPlaying = false).opticalAction)
        val failure = ready.copy(errorMessage = "offline")
        assertFalse(failure.canSeek)
        assertEquals(OpticalAction.RETRY, failure.opticalAction)
    }
}
