package com.fieldnote.music.data.local.dao

import androidx.room.*
import com.fieldnote.music.data.local.entity.DiaryEntryEntity
import com.fieldnote.music.data.local.entity.PlayHistoryEntity
import kotlinx.coroutines.flow.Flow

/** Compact 30-day timeline projection; artwork and audio metadata are not needed by the grid. */
data class CalendarPlay(
    val id: Long,
    val trackId: String,
    val title: String,
    val artist: String,
    val source: String,
    val playedAtMillis: Long
)

/** A slice can be shown without reading the user's diary text or lyric quote. */
data class CalendarSlice(
    val id: Long,
    val linkedTrackId: String,
    val linkedTitle: String?,
    val linkedArtist: String?,
    val lyricTimestampMs: Long,
    val updatedAtMillis: Long
)

data class ReplayTrack(
    val trackId: String,
    val source: String,
    val sourceId: String,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val durationMs: Long
)

@Dao
interface DiaryCalendarDao {
    @Insert
    suspend fun insertHistory(item: PlayHistoryEntity)

    @Query(
        """SELECT id, trackId, title, artist, source, playedAtMillis FROM play_history
           WHERE playedAtMillis >= :startMillis AND playedAtMillis < :endExclusiveMillis
           ORDER BY playedAtMillis DESC, id DESC"""
    )
    fun observeCalendarPlays(startMillis: Long, endExclusiveMillis: Long): Flow<List<CalendarPlay>>

    @Query("""SELECT id, trackId, title, artist, source, playedAtMillis FROM play_history
        ORDER BY playedAtMillis DESC, id DESC LIMIT 6""")
    fun observeHexRecent(): Flow<List<CalendarPlay>>

    @Query("""SELECT id, linkedTrackId, linkedTitle, linkedArtist, lyricTimestampMs, updatedAtMillis
        FROM diary_entries WHERE lyricTimestampMs >= 0 AND TRIM(linkedTrackId) != ''
        ORDER BY updatedAtMillis DESC, id DESC LIMIT 30""")
    fun observeRecentSlices(): Flow<List<CalendarSlice>>

    // A restored diary may outlive the history retained in its backup.
    @Query("""SELECT trackId, source, sourceId, title, artist, coverUrl, durationMs FROM (
        SELECT trackId, source, sourceId, title, artist, coverUrl, durationMs, playedAtMillis AS seen
        FROM play_history WHERE trackId = :trackId AND sourceId != ''
        UNION ALL
        SELECT trackId, source, sourceId, title, artist, coverUrl, durationMs, addedAtMillis AS seen
        FROM playlist_tracks WHERE trackId = :trackId AND sourceId != ''
    ) ORDER BY seen DESC LIMIT 1""")
    suspend fun replayTrack(trackId: String): ReplayTrack?

    @Insert
    suspend fun insertSlice(entry: DiaryEntryEntity)

    @Query("SELECT * FROM diary_entries WHERE dateKey = :dateKey ORDER BY updatedAtMillis DESC")
    fun observeDiariesByDate(dateKey: String): Flow<List<DiaryEntryEntity>>

    @Query("SELECT * FROM diary_entries WHERE id = :id LIMIT 1")
    suspend fun getDiaryById(id: Long): DiaryEntryEntity?

    @Query("SELECT DISTINCT dateKey FROM diary_entries")
    fun observeAllDiaryDates(): Flow<List<String>>

    @Upsert
    suspend fun upsertDiary(entry: DiaryEntryEntity)

    @Query("DELETE FROM diary_entries WHERE id = :id")
    suspend fun deleteDiaryById(id: Long)

    @Query("SELECT * FROM play_history ORDER BY playedAtMillis DESC LIMIT 500")
    suspend fun getAllHistoryOnce(): List<PlayHistoryEntity>

    // Fetch only artwork. A repeated play should not evict a distinct album.
    @Query("""SELECT coverUrl FROM play_history WHERE coverUrl != ''
        GROUP BY coverUrl ORDER BY MAX(playedAtMillis) DESC, MAX(id) DESC LIMIT 12""")
    fun observeRecentCovers(): Flow<List<String>>

    @Query("SELECT * FROM diary_entries ORDER BY updatedAtMillis DESC")
    suspend fun getAllDiariesOnce(): List<DiaryEntryEntity>
}
