package com.fieldnote.music.ui.hex

import com.fieldnote.music.data.local.dao.CalendarPlay
import com.fieldnote.music.data.local.dao.CalendarSlice
import com.fieldnote.music.data.local.dao.ReplayTrack
import com.fieldnote.music.data.local.entity.DiaryEntryEntity
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackUiState
import com.fieldnote.music.ui.calendar.ListeningWindow
import com.fieldnote.music.ui.calendar.WEEK_COUNT
import kotlinx.serialization.json.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal data class HexCue(val trackId: String, val positionMs: Long)
internal data class HexMemoryData(val json: String, val cues: Map<String, HexCue>)

private val wallClock = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/** The bridge only gets row keys, never track identifiers, URIs, or raw diary contents. */
internal fun hexMemoryData(
    window: ListeningWindow,
    plays: List<CalendarPlay>,
    slices: List<CalendarSlice>,
    recent: List<CalendarPlay> = emptyList()
): HexMemoryData {
    val cues = mutableMapOf<String, HexCue>()
    val week = window.dates.takeLast(WEEK_COUNT)
    val grouped = window.group(plays).takeLast(WEEK_COUNT)
    val result = buildJsonObject {
        putJsonArray("days") {
            grouped.forEachIndexed { index, day ->
                addJsonObject {
                    put("date", week[index].toString())
                    putJsonArray("counts") {
                        for (hour in 0..22 step 2) add(day.at(hour).size + day.at(hour + 1).size)
                    }
                    putJsonArray("rows") {
                        day.plays.take(2).forEach { row ->
                            val key = "h${row.item.id}"
                            cues[key] = HexCue(row.item.trackId, 0L)
                            addJsonObject {
                                put("key", key)
                                put("title", row.item.title.take(180))
                                put("artist", row.item.artist.take(180))
                                put("time", row.time.format(wallClock))
                            }
                        }
                    }
                }
            }
        }
        putJsonArray("recent") {
            recent.take(6).forEach { play ->
                val key = "h${play.id}"
                cues[key] = HexCue(play.trackId, 0L)
                addJsonObject {
                    put("key", key)
                    put("title", play.title.take(180))
                    put("artist", play.artist.take(180))
                    put("time", Instant.ofEpochMilli(play.playedAtMillis).atZone(window.zone).format(wallClock))
                }
            }
        }
        putJsonArray("notes") {
            slices.take(30).forEach { note ->
                val key = "n${note.id}"
                val saved = Instant.ofEpochMilli(note.updatedAtMillis).atZone(window.zone)
                cues[key] = HexCue(note.linkedTrackId, note.lyricTimestampMs)
                addJsonObject {
                    put("key", key)
                    put("title", note.linkedTitle.orEmpty().ifBlank { "未知曲目" }.take(180))
                    put("artist", note.linkedArtist.orEmpty().take(180))
                    put("time", saved.format(wallClock))
                    put("pos", note.lyricTimestampMs / 1000)
                }
            }
        }
    }
    return HexMemoryData(result.toString(), cues)
}

/** Capture the selected timestamp and metadata together before Room suspends. */
internal fun hexBookmark(
    state: PlaybackUiState,
    trackId: String,
    positionMs: Long,
    now: Instant,
    zone: ZoneId
): DiaryEntryEntity? {
    val track = state.currentTrack ?: return null
    if (!state.canSeek || trackId.isBlank() || track.id != trackId || positionMs < 0) return null
    val duration = state.durationMs.takeIf { it > 0 } ?: track.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
    val ms = positionMs.coerceAtMost(duration)
    val tolerance = ms.coerceAtMost(Long.MAX_VALUE - 300L) + 300L
    val quote = state.lyrics.lastOrNull { it.timeMs <= tolerance }?.text?.takeIf { it.isNotBlank() }
    return DiaryEntryEntity(
        dateKey = now.atZone(zone).toLocalDate().toString(),
        linkedTrackId = track.id, linkedTitle = track.title, linkedArtist = track.artist,
        linkedSource = track.source.tag, linkedCoverUrl = track.coverUrl,
        moodTag = "切片", content = "记忆刻盘 · ${track.title}",
        lyricQuote = quote ?: "旋律切片", lyricTimestampMs = ms, updatedAtMillis = now.toEpochMilli()
    )
}

internal fun ReplayTrack.playable(): Track? {
    val provider = SourceType.entries.firstOrNull { it.tag == source } ?: return null
    if (sourceId.isBlank()) return null
    // Never guess a local path from an imported ID or treat it as a network stream.
    if (provider == SourceType.LOCAL && !sourceId.startsWith("content://")) return null
    return Track(trackId, provider, sourceId, title, artist, coverUrl, durationMs.coerceAtLeast(0), "")
}

/** Even selecting another occurrence of the same track invalidates the outstanding seek. */
internal data class HexSelection(val revision: Long, val entryId: Long?, val trackId: String) {
    fun matches(state: PlaybackUiState, currentRevision: Long): Boolean =
        revision == currentRevision && entryId == state.order.current?.id && trackId == state.currentTrack?.id
}
