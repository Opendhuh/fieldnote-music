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

    @Query("SELECT * FROM diary_entries WHERE dateKey = :dateKey ORDER BY updatedAtMillis DESC")
    fun observeDiariesByDate(dateKey: String): Flow<List<DiaryEntryEntity>>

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
