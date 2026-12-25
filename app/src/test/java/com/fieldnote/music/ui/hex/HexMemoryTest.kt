package com.fieldnote.music.ui.hex

import com.fieldnote.music.data.local.dao.CalendarPlay
import com.fieldnote.music.data.local.dao.CalendarSlice
import com.fieldnote.music.data.local.dao.ReplayTrack
import com.fieldnote.music.data.source.LyricLine
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackQueue
import com.fieldnote.music.player.PlaybackUiState
import com.fieldnote.music.ui.calendar.ListeningWindow
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class HexMemoryTest {
    private val track = Track("LOCAL:27", SourceType.LOCAL, "content://private/27", "录音", "作者", "", 90_000)
    private val window = ListeningWindow(LocalDate.parse("2026-11-01"), ZoneId.of("America/New_York"))
    private fun utc(time: String) = Instant.parse(time).toEpochMilli()
    private fun play(id: Long, time: String) =
        CalendarPlay(id, track.id, track.title, track.artist, "LOCAL", utc(time))

    @Test fun recentIsIndependentOfTheSevenDayGridAndLimitedToSixEntries() {
        val old = List(9) { play(it + 1L, "2026-09-04T05:00:00Z") }
        val model = hexMemoryData(window, emptyList(), emptyList(), old)
        val recent = Json.parseToJsonElement(model.json).jsonObject.getValue("recent").jsonArray
        assertEquals(6, recent.size)
        assertEquals(HexCue(track.id, 0L), model.cues["h1"])
        assertFalse(model.cues.containsKey("h7"))
        assertFalse(model.json.contains(track.sourceId))
    }

    @Test fun sevenCivilDaysIncludeRepeatedHourAndCountMoreThanTwoPlays() {
        val plays = listOf(
            play(6, "2026-11-02T05:00:00Z"), // tomorrow
            play(5, "2026-11-02T04:59:59Z"),
            play(4, "2026-11-01T06:43:00Z"),
            play(3, "2026-11-01T05:08:00Z"),
            play(2, "2026-10-26T04:00:00Z"),
            play(1, "2026-10-26T03:59:59Z")
        )
        val model = hexMemoryData(window, plays, emptyList())
        val days = Json.parseToJsonElement(model.json).jsonObject.getValue("days").jsonArray
        assertEquals(7, days.size)
        assertEquals("2026-10-26", days.first().jsonObject.getValue("date").jsonPrimitive.content)
        assertTrue(days.all { it.jsonObject.getValue("counts").jsonArray.size == 12 })
        val today = days.last().jsonObject
        assertEquals(2, today.getValue("counts").jsonArray[0].jsonPrimitive.int)
        assertEquals(1, today.getValue("counts").jsonArray[11].jsonPrimitive.int)
        assertEquals(listOf("23:59", "01:43"),
            today.getValue("rows").jsonArray.map { it.jsonObject.getValue("time").jsonPrimitive.content })
        assertEquals(setOf("h2", "h4", "h5"), model.cues.keys)
    }

    @Test fun slicesAndHistoryHaveSeparateKeysAndOnlyNativeCodeKnowsTheLocator() {
        val notes = List(32) { CalendarSlice(it + 1L, track.sourceId, track.title, track.artist, 32_123, 0) }
        val view = hexMemoryData(window, listOf(play(1, "2026-11-01T05:08:00Z")), notes)
        val array = Json.parseToJsonElement(view.json).jsonObject.getValue("notes").jsonArray
        assertEquals(30, array.size)
        assertEquals(setOf("key", "title", "artist", "pos", "time"), array[0].jsonObject.keys)
        assertEquals(32, array[0].jsonObject.getValue("pos").jsonPrimitive.int)
        assertEquals(HexCue(track.sourceId, 32_123), view.cues["n1"])
        assertEquals(HexCue(track.id, 0), view.cues["h1"])
        assertFalse(view.json.contains("content://"))
        assertFalse(view.json.contains(track.id))
    }

    @Test fun markerIsANewRowAtTheCapturedPointAndRejectsAStaleSelection() {
        val now = Instant.parse("2026-11-02T00:23:00Z")
        val playback = PlaybackUiState(
            currentTrack = track, durationMs = track.durationMs, positionMs = 15_000,
            lyrics = listOf(LyricLine(0, "A"), LyricLine(9_000, "B"))
        )
        fun create(p: PlaybackUiState = playback, id: String = track.id, pos: Long = 8_003) =
            hexBookmark(p, id, pos, now, window.zone)
        val note = checkNotNull(create())
        assertEquals(0L, note.id)
        assertEquals("2026-11-01", note.dateKey)
        assertEquals(track.id, note.linkedTrackId)
        assertEquals(8_003L, note.lyricTimestampMs ?: -1L)
        assertEquals("A", note.lyricQuote)
        assertEquals(track.durationMs, create(pos = 95_000)?.lyricTimestampMs ?: -1L)
        assertNull(create(id = "LOCAL:28"))
        assertNull(create(pos = -1))
        assertNull(create(playback.copy(isLoading = true)))
        assertNull(create(playback.copy(errorMessage = "error")))
    }

    @Test fun delayedRecallCannotSeekAnotherSessionOrSameSongOccurrence() {
        val queue = PlaybackQueue.start(listOf(track, track), 0)
        val state = PlaybackUiState(currentTrack = track, order = queue)
        val pending = HexSelection(5, queue.current?.id, track.id)
        assertTrue(pending.matches(state, 5))
        assertFalse(pending.matches(state, 6))
        assertFalse(pending.matches(state.copy(order = queue.select(queue.entries.last().id)), 5))
        assertFalse(pending.matches(state.copy(order = PlaybackQueue.start(listOf(track), 0)), 5))
        assertFalse(pending.matches(state.copy(currentTrack = null), 5))
    }

    @Test fun importedUnknownSourcesAreNotPassedToAnUnrelatedProvider() {
        val item = ReplayTrack(track.id, track.source.tag, track.sourceId, "录音", "作者", "", 180)
        assertEquals(track.sourceId, item.playable()?.sourceId)
        assertNull(item.copy(sourceId = "").playable())
        assertNull(item.copy(sourceId = "https://example.com").playable())
        assertNull(item.copy(source = "unknown").playable())
    }
}
