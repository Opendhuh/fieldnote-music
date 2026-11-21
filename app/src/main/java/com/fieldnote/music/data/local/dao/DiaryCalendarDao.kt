package com.fieldnote.music.data.local.dao

import androidx.room.*
import com.fieldnote.music.data.local.entity.DiaryEntryEntity
import com.fieldnote.music.data.local.entity.PlayHistoryEntity
import kotlinx.coroutines.flow.Flow

data class DailyPlayCount(
    val dateKey: String,
    val count: Int
)

@Dao
interface DiaryCalendarDao {
    @Insert
    suspend fun insertHistory(item: PlayHistoryEntity)

    @Query("SELECT * FROM play_history WHERE dateKey = :dateKey ORDER BY playedAtMillis DESC")
    fun observeHistoryByDate(dateKey: String): Flow<List<PlayHistoryEntity>>

    @Query("SELECT dateKey, COUNT(*) as count FROM play_history WHERE dateKey >= :startDateKey GROUP BY dateKey ORDER BY dateKey ASC")
    fun observeDailyCounts(startDateKey: String): Flow<List<DailyPlayCount>>

    @Query("SELECT COUNT(*) FROM play_history WHERE dateKey >= :startDateKey")
    fun observeTotalPlaysSince(startDateKey: String): Flow<Int>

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

    @Query("SELECT * FROM diary_entries ORDER BY updatedAtMillis DESC")
    suspend fun getAllDiariesOnce(): List<DiaryEntryEntity>
}
