package com.fieldnote.music.ui.hex

import com.fieldnote.music.data.source.LyricLine
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackQueue
import com.fieldnote.music.player.PlaybackUiState
import com.fieldnote.music.player.QueueKind
import org.junit.Assert.*
import org.junit.Test

class HexPlayerPagesTest {
    private val song = Track("local-001", SourceType.LOCAL, "content://tracks/1", "记录", "现场", "", 120_000L)
    private val other = song.copy(id = "local-002", title = "另一首", sourceId = "content://tracks/2")
    private val listening = PlaybackUiState(
        currentTrack = song, positionMs = 7_654L,
        lyrics = listOf(LyricLine(100L, "A"), LyricLine(7_000L, "B"))
    )
    private val day = "2026-12-25"

    @Test fun orderLabelsStayAbsoluteAcrossPageBoundaries() {
        assertEquals("01", queueBadge(0, QueueKind.NORMAL))
        assertEquals("81 插播", queueBadge(80, QueueKind.NEXT))
        assertEquals("151 心动", queueBadge(150, QueueKind.PULSE))
        assertEquals("1001 队尾", queueBadge(1000, QueueKind.TAIL))
    }

    @Test fun menuUsesOccurrenceForDuplicatesAndRejectsABorrowedQueue() {
        val queue = PlaybackQueue.start(listOf(song, other, song), 0)
        val last = queue.entries.last()
        val selected = checkNotNull(HexTrackTarget.capture(last, queue))
        assertEquals(last.id, selected.entry)
        assertNotEquals(queue.current?.id, selected.entry)
        assertFalse(selected.stale(queue.move(last.id, queue.entries[1].id)))
        assertTrue(selected.stale(PlaybackQueue.start(queue.tracks, 0)))
    }

    @Test fun menuFromCatalogNeitherMovesAnotherSourceNorDuplicatesCurrentSong() {
        val queue = PlaybackQueue.start(listOf(song), 0)
        assertEquals(queue.current?.id, HexTrackTarget.capture(song, queue)?.entry)
        assertEquals(queue.current?.id, HexTrackTarget.capture(null, queue)?.entry)
        assertNull(HexTrackTarget.capture(song.copy(source = SourceType.NCM), queue)?.entry)
        assertNull(HexTrackTarget.capture(null, PlaybackQueue()))
    }

    @Test fun draftStaysBoundToFirstPlaybackEvenWhenAnotherFaceChangesTrack() {
        val draft = HexCalendarDraft(day, null, null)
        draft.content = "一个冒号:一条竖线|\n下一行"
        draft.mood = "雨夜"
        assertTrue(draft.capture(listening))
        draft.link(other)
        assertFalse(draft.capture(listening.copy(currentTrack = other, positionMs = 20L)))
        val note = draft.entry(8000L)
        assertEquals(song.id, note.linkedTrackId)
        assertEquals(song.title, note.linkedTitle)
        assertEquals("B", note.lyricQuote)
        assertEquals(7_654L, note.lyricTimestampMs)
        assertEquals(day, note.dateKey)
        assertEquals("雨夜", note.moodTag)
        assertEquals("一个冒号:一条竖线|\n下一行", note.content)
    }

    @Test fun importedOrphanedSlicesKeepTheirOriginalMetadata() {
        val known = HexCalendarDraft(day, null, song)
        assertTrue(known.capture(listening))
        val orphan = known.entry(80L).copy(id = 3L, linkedTrackId = null)
        val edit = HexCalendarDraft(day, orphan, other)
        assertFalse(edit.capture(listening))
        assertEquals(orphan.copy(updatedAtMillis = 90L), edit.entry(90L))
    }

    @Test fun editPreservesSliceWhenSourceIsNotReady() {
        val known = HexCalendarDraft(day, null, song)
        assertTrue(known.capture(listening))
        val note = known.entry(80L).copy(id = 6L)
        val edit = HexCalendarDraft(day, note, other)
        assertFalse(edit.capture(listening.copy(positionMs = 0, isLoading = true)))
        assertFalse(edit.capture(listening.copy(positionMs = 0, errorMessage = "unavailable")))
        edit.content = "修改记录"
        assertEquals(note.copy(content = "修改记录", updatedAtMillis = 100L), edit.entry(100L))
    }
}
