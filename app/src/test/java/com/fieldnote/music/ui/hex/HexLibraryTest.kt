package com.fieldnote.music.ui.hex

import com.fieldnote.music.data.local.entity.PlaylistEntity
import com.fieldnote.music.data.local.entity.PlaylistTrackEntity
import com.fieldnote.music.domain.model.Artist
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.ui.home.RecommendationRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class HexLibraryTest {
    private fun track(source: SourceType, id: String = source.tag) =
        Track(id, source, "secret-stream-key", "Song", "Singer", "", 132_000)

    @Test fun sourceFailureIsIndependentAndNeverRelaysTheExceptionMessage() {
        val result = runBlocking {
            hexSongSearch(null) { source ->
                if (source == SourceType.NCM) throw IOException("secret-cookie")
                if (source == SourceType.BILI) yield()
                listOf(track(source))
            }
        }
        assertEquals(listOf(SourceType.BILI, SourceType.QQ, SourceType.LOCAL), result.songs.map { it.source })
        assertEquals(setOf(SourceType.NCM), result.errors.keys)
        assertFalse(result.errors.toString().contains("secret"))
    }

    @Test fun sourceFilterQueriesOnlyOneProviderAndRespectsCancellation() {
        val result = runBlocking {
            hexSongSearch(SourceType.LOCAL) { source ->
                assertEquals(SourceType.LOCAL, source)
                listOf(track(source))
            }
        }
        assertEquals(SourceType.LOCAL, result.songs.single().source)
        assertTrue(result.errors.isEmpty())
        assertThrows(CancellationException::class.java) {
            runBlocking { hexSongSearch(SourceType.QQ) { throw CancellationException() } }
        }
    }

    @Test fun selectedSongsSurviveReorderingAndRejectStaleConfirmations() {
        fun entry(id: String, list: Long = 8L) = PlaylistTrackEntity.fromTrack(list, track(SourceType.QQ, id))
        val selection = HexPlaylistSelection(8L, setOf("A", "B"))
        val rows = listOf(entry("C"), entry("B"), entry("A"), entry("B"))
        assertEquals(listOf("B", "A"), selection.selectedFrom(rows).map { it.id })
        assertThrows(IllegalStateException::class.java) {
            selection.selectedFrom(listOf(entry("A"), entry("B", 9L)))
        }
    }

    @Test fun systemListsCannotBeDeleted() {
        assertTrue(PlaylistEntity(name = "Likes", isFavorites = true).isProtectedList)
        assertTrue(PlaylistEntity(name = "Local", subtitle = "LOCAL AUDIO").isProtectedList)
        assertFalse(PlaylistEntity(name = "Custom").isProtectedList)
    }

    @Test fun backOnOldPanelDoesNotCancelAnotherFacesRecommendation() {
        var current: Job? = null
        var cancelled = 0
        fun requests() = RecommendationRequest({ current }, {
            current?.cancel()
            current = null
            cancelled++
        })
        val first = requests()
        val second = requests()
        val old = Job()
        val newer = Job()
        first.start { current = old }
        second.start { old.cancel(); current = newer }
        first.start { /* ignored while busy */ }
        first.close()
        assertTrue(newer.isActive)
        second.close()
        second.close()
        assertTrue(newer.isCancelled)
        assertEquals(1, cancelled)
    }

    @Test fun boundedPagesPreserveAbsoluteQueueIndicesAndClampAfterDeletion() {
        fun range(size: Int, request: Int) = HexLibraryRange(size, request) {}
        assertTrue(range(0, 2).indices.isEmpty())
        assertEquals(80..159, range(160, 2).indices)
        assertEquals(160..160, range(161, 3).indices)
        assertEquals(0..5, range(6, -1).indices)
        val all = (0..125).flatMap { range(10_001, it).indices }
        assertEquals((0..10_000).toList(), all)
    }

    @Test fun unverifiedCreditsNeverAcquireAnUnrelatedSourceIdentity() {
        val song = track(SourceType.NCM).copy(artistCredits = listOf(Artist(SourceType.QQ, "42", "Singer")))
        assertEquals(Artist(SourceType.NCM, "", "Singer"), hexFallbackCredits(song).single())
        assertTrue(hexFallbackCredits(song.copy(artist = "未知歌手")).isEmpty())
    }
}
