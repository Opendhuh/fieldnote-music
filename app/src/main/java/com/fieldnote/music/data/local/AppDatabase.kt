package com.fieldnote.music.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fieldnote.music.data.local.dao.DiaryCalendarDao
import com.fieldnote.music.data.local.dao.PlaylistDao
import com.fieldnote.music.data.local.entity.DiaryEntryEntity
import com.fieldnote.music.data.local.entity.PlayHistoryEntity
import com.fieldnote.music.data.local.entity.PlaylistEntity
import com.fieldnote.music.data.local.entity.PlaylistTrackEntity

@Database(
    entities = [
        PlayHistoryEntity::class,
        DiaryEntryEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun diaryCalendarDao(): DiaryCalendarDao
    abstract fun playlistDao(): PlaylistDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS diary_entries_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        dateKey TEXT NOT NULL,
                        linkedTrackId TEXT,
                        linkedTitle TEXT,
                        linkedArtist TEXT,
                        linkedSource TEXT,
                        linkedCoverUrl TEXT,
                        moodTag TEXT NOT NULL,
                        content TEXT NOT NULL,
                        lyricQuote TEXT,
                        lyricTimestampMs INTEGER,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO diary_entries_new (
                        dateKey, linkedTrackId, linkedTitle, linkedArtist, linkedSource,
                        linkedCoverUrl, moodTag, content, lyricQuote, lyricTimestampMs, updatedAtMillis
                    )
                    SELECT dateKey, linkedTrackId, linkedTitle, linkedArtist, linkedSource,
                           linkedCoverUrl, moodTag, content, lyricQuote, lyricTimestampMs, updatedAtMillis
                    FROM diary_entries
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE diary_entries")
                db.execSQL("ALTER TABLE diary_entries_new RENAME TO diary_entries")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlists (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        subtitle TEXT NOT NULL,
                        isFavorites INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlist_tracks (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        playlistId INTEGER NOT NULL,
                        trackId TEXT NOT NULL,
                        source TEXT NOT NULL,
                        sourceId TEXT NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        coverUrl TEXT NOT NULL,
                        durationMs INTEGER NOT NULL,
                        qualityTag TEXT NOT NULL,
                        addedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "fieldnote_music.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .fallbackToDestructiveMigration()
                .build()
    }
}
