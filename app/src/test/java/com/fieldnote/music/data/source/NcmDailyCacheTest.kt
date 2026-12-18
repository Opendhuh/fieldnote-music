package com.fieldnote.music.data.source

import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class NcmDailyCacheTest {
    @get:Rule val folder = TemporaryFolder()
    private val date = LocalDate.of(2026, 12, 31)
    private val tracks = listOf("70", "15").map {
        Track("NCM:$it", SourceType.NCM, it, "第 $it 首", "歌手", "https://example.org/$it", 5000)
    }

    @Test fun persistedOrderIsScopedToSessionAndCalendarDay() {
        val session = ncmSessionKey("os=pc; MUSIC_U=test-token")!!
        val cache = NcmDailyCache(folder.root)
        cache.write(session, date, tracks)
        val reopened = NcmDailyCache(folder.root)
        assertEquals(tracks, reopened.read(ncmSessionKey("MUSIC_U=test-token; other=2")!!, date))
        assertNull(reopened.read(session, date.plusDays(1)))
        assertNull(reopened.read(ncmSessionKey("MUSIC_U=other-account")!!, date))
        assertFalse(folder.root.listFiles()!!.single().readText().contains("test-token"))
        assertNull(ncmSessionKey("MUSIC_U=  ; foo=bar"))
    }

    @Test fun badRefreshKeepsOldSnapshotAndValidRefreshReplacesIt() {
        val cache = NcmDailyCache(folder.root)
        cache.write("a", date, tracks)
        assertThrows(IllegalArgumentException::class.java) { cache.write("a", date, emptyList()) }
        assertEquals(tracks, cache.read("a", date))
        cache.write("a", date, tracks.reversed())
        assertEquals(tracks.reversed(), cache.read("a", date))
        assertEquals(1, folder.root.listFiles()!!.size)
    }

    @Test fun damagedCacheIsARecoverableMiss() {
        val cache = NcmDailyCache(folder.root)
        cache.write("a", date, tracks)
        folder.root.listFiles()!!.single().writeText("{")
        assertNull(cache.read("a", date))
        cache.write("a", date, tracks)
        assertEquals(tracks, cache.read("a", date))
    }
}
