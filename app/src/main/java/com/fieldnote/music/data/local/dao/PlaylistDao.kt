package com.fieldnote.music.data.local.dao

import androidx.room.*
import com.fieldnote.music.data.local.entity.PlaylistEntity
import com.fieldnote.music.data.local.entity.PlaylistTrackEntity
import kotlinx.coroutines.flow.Flow

data class PlaylistSummary(
    val id: Long,
    val name: String,
    val subtitle: String,
    val isFavorites: Boolean,
    val trackCount: Int
)

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.id, p.name, p.subtitle, p.isFavorites, COUNT(pt.id) as trackCount
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId
        GROUP BY p.id
        ORDER BY p.isFavorites DESC, p.createdAtMillis DESC
        """
    )
    fun observePlaylistSummaries(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlists WHERE isFavorites = 1 LIMIT 1")
    suspend fun getFavoritesPlaylist(): PlaylistEntity?

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId AND isFavorites = 0")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun deleteTracksByPlaylist(playlistId: Long)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY addedAtMillis DESC")
    fun observeTracksInPlaylist(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT trackId FROM playlist_tracks WHERE playlistId = :playlistId")
    fun observeTrackIdsInPlaylist(playlistId: Long): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun countTrackInPlaylist(playlistId: Long, trackId: String): Int

    @Insert
    suspend fun insertTrack(track: PlaylistTrackEntity)

    @Insert
    suspend fun insertTracks(tracks: List<PlaylistTrackEntity>)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String)

    @Query("SELECT * FROM playlists ORDER BY isFavorites DESC, createdAtMillis DESC")
    suspend fun getAllPlaylistsOnce(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY addedAtMillis DESC")
    suspend fun getTracksByPlaylistOnce(playlistId: Long): List<PlaylistTrackEntity>

    @Query("SELECT * FROM playlists WHERE subtitle = 'LOCAL AUDIO' LIMIT 1")
    suspend fun getLocalPlaylist(): PlaylistEntity?

    @Query("SELECT * FROM playlist_tracks WHERE source = 'LOCAL' AND (title LIKE '%' || :keyword || '%' OR artist LIKE '%' || :keyword || '%') ORDER BY addedAtMillis DESC")
    suspend fun searchLocalTracks(keyword: String): List<PlaylistTrackEntity>
}
