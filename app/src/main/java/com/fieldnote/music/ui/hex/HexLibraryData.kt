package com.fieldnote.music.ui.hex

import androidx.room.withTransaction
import com.fieldnote.music.data.local.AppDatabase
import com.fieldnote.music.data.local.entity.PlaylistEntity
import com.fieldnote.music.data.local.entity.PlaylistTrackEntity
import com.fieldnote.music.data.source.artistReason
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

internal data class HexSongResults(val songs: List<Track>, val errors: Map<SourceType, String>)

/** Keep source order, even when a later source answers first. Do not relay provider
 * exceptions, URLs or cookies through the renderer. */
internal suspend fun hexSongSearch(
    filter: SourceType?,
    search: suspend (SourceType) -> List<Track>
): HexSongResults = withContext(Dispatchers.IO) {
    val targets = filter?.let { listOf(it) } ?: SourceType.entries
    val results = targets.map { source ->
        async {
            try {
                source to Result.success(search(source))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                source to Result.failure<List<Track>>(e)
            }
        }
    }.awaitAll()
    HexSongResults(
        results.flatMap { it.second.getOrNull().orEmpty() },
        results.mapNotNull { (source, result) ->
            result.exceptionOrNull()?.let { source to it.artistReason() }
        }.toMap()
    )
}

internal val PlaylistEntity.isProtectedList get() = isFavorites || subtitle == "LOCAL AUDIO"

/** Snapshot checked again inside the write transaction. A playlist can change on a
 * different face while a confirmation sits on screen. */
internal data class HexPlaylistSelection(val sourceId: Long, val ids: Set<String>) {
    fun selectedFrom(entries: List<PlaylistTrackEntity>): List<Track> {
        val selected = entries.filter { it.playlistId == sourceId && it.trackId in ids }.distinctBy { it.trackId }
        check(ids.isNotEmpty() && selected.size == ids.size)
        return selected.map { it.toTrack() }
    }
}

internal class HexPlaylistStore(private val db: AppDatabase) {
    private val dao = db.playlistDao()

    suspend fun create(playlist: PlaylistEntity, tracks: List<Track>) = db.withTransaction {
        val id = dao.insertPlaylist(playlist)
        // PlaylistDao reads newest first. Keep the source order without timestamps in the future.
        val now = System.currentTimeMillis()
        dao.insertTracks(tracks.mapIndexed { index, song ->
            PlaylistTrackEntity.fromTrack(id, song).copy(addedAtMillis = now - index)
        })
    }

    suspend fun add(target: Long, track: Track): Boolean = db.withTransaction {
        check(dao.getAllPlaylistsOnce().any { it.id == target })
        if (dao.countTrackInPlaylist(target, track.id) > 0) false else {
            dao.insertTrack(PlaylistTrackEntity.fromTrack(target, track))
            true
        }
    }

    suspend fun delete(id: Long) = db.withTransaction {
        val list = dao.getAllPlaylistsOnce().first { it.id == id }
        check(!list.isProtectedList)
        dao.deleteTracksByPlaylist(id)
        dao.deletePlaylist(id)
    }

    suspend fun edit(selection: HexPlaylistSelection, target: Long?, removeFromSource: Boolean) = db.withTransaction {
        val playlists = dao.getAllPlaylistsOnce()
        val source = selection.sourceId
        check(playlists.any { it.id == source } && target != source)
        val songs = selection.selectedFrom(dao.getTracksByPlaylistOnce(source))
        if (target != null) {
            check(playlists.any { it.id == target })
            val existing = dao.getTracksByPlaylistOnce(target).mapTo(hashSetOf()) { it.trackId }
            val now = System.currentTimeMillis()
            dao.insertTracks(songs.filterNot { it.id in existing }.mapIndexed { index, song ->
                PlaylistTrackEntity.fromTrack(target, song).copy(addedAtMillis = now - index)
            })
        }
        if (removeFromSource) songs.forEach { dao.removeTrackFromPlaylist(source, it.id) }
    }
}
