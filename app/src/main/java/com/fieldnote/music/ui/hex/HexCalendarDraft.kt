package com.fieldnote.music.ui.hex

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fieldnote.music.data.local.entity.DiaryEntryEntity
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackUiState

/**
 * The face can stay on a draft while another face advances the queue. Keep the
 * first link stable, including an orphaned timestamp from an imported backup.
 */
internal class HexCalendarDraft(
    private val date: String,
    val original: DiaryEntryEntity?,
    current: Track?
) {
    private var linked by mutableStateOf<Track?>(null)
    val trackId: String? get() = original?.linkedTrackId ?: linked?.id
    val title: String? get() = original?.linkedTitle ?: linked?.title
    var mood by mutableStateOf(original?.moodTag ?: "深夜")
    var content by mutableStateOf(original?.content.orEmpty())
    var quote by mutableStateOf(original?.lyricQuote)
        private set
    var stamp by mutableStateOf(original?.lyricTimestampMs)
        private set

    init {
        link(current)
    }

    fun link(track: Track?) {
        if (trackId == null && original?.lyricTimestampMs == null) linked = track
    }

    fun capture(state: PlaybackUiState): Boolean {
        link(state.currentTrack)
        if (!state.canSeek || trackId.isNullOrBlank() || trackId != state.currentTrack?.id) return false
        stamp = state.positionMs.coerceAtLeast(0L)
        quote = state.currentLyricLine()?.text?.takeIf(String::isNotBlank) ?: "旋律切片"
        return true
    }

    fun entry(now: Long) = DiaryEntryEntity(
        id = original?.id ?: 0L,
        dateKey = date,
        linkedTrackId = trackId,
        linkedTitle = title,
        linkedArtist = original?.linkedArtist ?: linked?.artist,
        linkedSource = original?.linkedSource ?: linked?.source?.tag,
        linkedCoverUrl = original?.linkedCoverUrl ?: linked?.coverUrl,
        moodTag = mood,
        content = content,
        lyricQuote = quote,
        lyricTimestampMs = stamp,
        updatedAtMillis = now
    )
}
