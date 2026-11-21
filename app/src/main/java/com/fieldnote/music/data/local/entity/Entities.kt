package com.fieldnote.music.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track

@Entity(tableName = "play_history")
data class PlayHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackId: String,
    val source: String,
    val sourceId: String,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val durationMs: Long,
    val playedAtMillis: Long,
    val dateKey: String,
    val hourOfDay: Int,
    val isCompleted: Boolean = true
)

@Entity(tableName = "diary_entries")
data class DiaryEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dateKey: String,
    val linkedTrackId: String?,
    val linkedTitle: String?,
    val linkedArtist: String?,
    val linkedSource: String?,
    val linkedCoverUrl: String?,
    val moodTag: String,
    val content: String,
    val lyricQuote: String?,
    val lyricTimestampMs: Long?,
    val updatedAtMillis: Long
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val subtitle: String = "MIXED PLAYLIST",
    val isFavorites: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlist_tracks")
data class PlaylistTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val trackId: String,
    val source: String,
    val sourceId: String,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val durationMs: Long,
    val qualityTag: String,
    val addedAtMillis: Long = System.currentTimeMillis()
) {
    fun toTrack(): Track {
        val src = SourceType.entries.firstOrNull { it.tag == source || it.name == source } ?: SourceType.BILI
        return Track(
            id = trackId,
            source = src,
            sourceId = sourceId,
            title = title,
            artist = artist,
            coverUrl = coverUrl,
            durationMs = durationMs,
            qualityTag = qualityTag
        )
    }

    companion object {
        fun fromTrack(playlistId: Long, track: Track): PlaylistTrackEntity = PlaylistTrackEntity(
            playlistId = playlistId,
            trackId = track.id,
            source = track.source.tag,
            sourceId = track.sourceId,
            title = track.title,
            artist = track.artist,
            coverUrl = track.coverUrl,
            durationMs = track.durationMs,
            qualityTag = track.qualityTag
        )
    }
}
