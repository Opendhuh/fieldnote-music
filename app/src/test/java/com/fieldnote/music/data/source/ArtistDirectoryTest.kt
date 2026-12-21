package com.fieldnote.music.data.source

import com.fieldnote.music.domain.model.Artist
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class ArtistDirectoryTest {
    private val calls = CopyOnWriteArrayList<Request>()
    private fun track(name: String, source: SourceType = SourceType.NCM, id: String = "42") =
        Track("$source:$id", source, id, "AC/DC", name, "", 10_000)

    private fun directory(
        local: List<Track> = emptyList(),
        reply: (Request) -> String = { error("Unexpected network request") }
    ): ArtistDirectory {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            calls += request
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200)
                .message("OK").body(reply(request).toResponseBody()).build()
        }.build()
        return ArtistDirectory(client, { "test=" + it.tag }) { local }
    }

    private fun Request.payload() = Buffer().let { buffer ->
        body!!.writeTo(buffer)
        Json.parseToJsonElement(buffer.readUtf8()).jsonObject["req"]!!.jsonObject
    }

    @Test fun independentSearchKeepsHomonymsAndIsolatesSources() = runBlocking {
        val api = directory {
            when (it.url.host) {
                "music.163.com" -> """{"code":200,"result":{"artists":[{"id":11,"name":"A&B"},{"id":11,"name":"A&B"},{"id":12,"name":"A&B"}]}}"""
                "u.y.qq.com" -> """{"code":0,"req":{"code":0,"data":{"body":{"singer":{"list":[{"singerMID":"11","singerName":"A&B","songNum":31}]}}}}}"""
                else -> """{"code":-412}"""
            }
        }
        val matches = api.search(" A&B ", null)
        assertEquals(listOf("11", "12", "11"), matches.people.map { it.artistId })
        assertEquals(listOf(SourceType.BILI), matches.errors.keys.toList())
        assertEquals(31, matches.people.last().workCount)
        assertEquals(3, calls.size)
        val ncm = calls.single { it.url.host == "music.163.com" }
        assertEquals("100", ncm.url.queryParameter("type"))
        assertEquals("A&B", ncm.url.queryParameter("s"))
        assertEquals("test=NCM", ncm.header("Cookie"))
        val qq = calls.single { it.url.host == "u.y.qq.com" }
        assertEquals("1", qq.payload().obj("param")!!.text("search_type"))
        assertEquals("test=QQ", qq.header("Cookie"))
        val bili = calls.single { it.url.host == "api.bilibili.com" }
        assertEquals("bili_user", bili.url.queryParameter("search_type"))
        assertEquals("test=BILI", bili.header("Cookie"))
    }

    @Test fun localTagSearchIgnoresSongNamesDuplicatesAndUnknownArtists() = runBlocking {
        val song = track("AC/DC", SourceType.LOCAL)
        val api = directory(listOf(song, song, track("AC/DC Band", SourceType.LOCAL, "1"),
            track("本地音乐", SourceType.LOCAL, "2"), track("Other", SourceType.LOCAL, "3")))
        val result = api.search("ac/dc", SourceType.LOCAL)
        assertEquals(listOf("AC/DC", "AC/DC Band"), result.people.map { it.name })
        assertEquals(listOf(song), api.profile(result.people.first()).tracks)
        assertTrue(api.search("本地", SourceType.LOCAL).people.isEmpty())
        assertTrue(api.credits(track("本地音乐", SourceType.LOCAL)).isEmpty())
        assertTrue(calls.isEmpty())
    }

    @Test fun structuredDuetPreservesSlashesAndOrderAndNeedsNoLookup() = runBlocking {
        val json = """{"id":42,"name":"Stage","ar":[{"id":67,"name":"AC/DC"},{"id":89,"name":"AC/DC"}]}"""
        val song = parseNcmTrack(Json.parseToJsonElement(json).jsonObject)!!
        assertEquals("AC/DC / AC/DC", song.artist)
        assertEquals(listOf("67", "89"), directory().credits(song).map { it.artistId })
        assertEquals(song, Json.decodeFromString<Track>(Json.encodeToString(song)))
        assertTrue(calls.isEmpty())
    }

    @Test fun oldSnapshotQueriesExactSongAndDoesNotGuessByName() = runBlocking {
        val old = """{"id":"NCM:42","source":"NCM","sourceId":"42","title":"T","artist":"AC/DC","coverUrl":"","durationMs":10}"""
        val song = Json.decodeFromString<Track>(old)
        val api = directory {
            """{"code":200,"songs":[{"id":904,"artists":[{"id":1,"name":"AC/DC"}]},{"id":42,"artists":[{"id":9,"name":"AC/DC"}]}]}"""
        }
        assertTrue(song.artistCredits.isEmpty())
        assertEquals("9", api.credits(song).single().artistId)
        assertEquals("[42]", calls.single().url.queryParameter("ids"))
        assertTrue(runCatching { api.credits(song.copy(sourceId = "55")) }.isFailure)
    }

    @Test fun artistIdIsValidatedBeforeFetchingPageAndCreditsBeforeQueuing() = runBlocking {
        val api = directory {
            """{"code":200,"artist":{"id":2,"name":"Singer","briefDesc":"About","alias":["Alias"]},"hotSongs":[
                {"id":9,"ar":[{"id":3,"name":"Singer"}]},{"id":12,"ar":[{"id":2,"name":"Singer"}]},
                {"id":12,"ar":[{"id":2,"name":"Singer"}]}]}"""
        }
        val person = Artist(SourceType.NCM, "2", "Singer")
        assertTrue(runCatching { api.profile(person.copy(artistId = "2/../3")) }.isFailure)
        assertTrue(calls.isEmpty())
        val result = api.profile(person)
        assertEquals("/api/v1/artist/2", calls.single().url.encodedPath)
        assertEquals("Alias", result.artist.alias)
        assertEquals("About", result.artist.biography)
        assertEquals("12", result.tracks.single().sourceId)
        assertTrue(runCatching { api.profile(person.copy(artistId = "7")) }.isFailure)
    }

    @Test fun qqUsesMidForBothSongAndArtist() = runBlocking {
        val api = directory {
            if (it.payload().text("method") == "get_song_detail_yqq") {
                """{"req":{"code":0,"data":{"track_info":{"mid":"xyz","singer":[{"id":100,"mid":"AB3","name":"A"}]}}}}"""
            } else {
                """{"req":{"code":0,"data":{"songList":[{"songInfo":{"mid":"xyz","name":"Track","singer":[{"mid":"AB3","name":"A"}]}}]}}}"""
            }
        }
        val credits = api.credits(track("A", SourceType.QQ, "xyz"))
        val result = api.profile(credits.single())
        assertEquals("AB3", result.artist.artistId)
        assertEquals("AB3", calls.last().payload().obj("param")!!.text("singerMid"))
        assertEquals("QQ:xyz", result.tracks.single().id)
    }

    @Test fun biliMatchesOnlyTheSelectedUploader() = runBlocking {
        val api = directory {
            if (it.url.queryParameter("search_type") == "bili_user") {
                """{"code":0,"data":{"result":[{"mid":12,"uname":"UP","upic":"//i.test/p","usign":"Hello"}]}}"""
            } else {
                """{"code":0,"data":{"result":[{"mid":13,"author":"UP","bvid":"BV1x"},{"mid":12,"author":"UP","bvid":"BV2x","duration":"2:55"}]}}"""
            }
        }
        val person = api.search("UP", SourceType.BILI).people.single()
        assertEquals("https://i.test/p", person.avatarUrl)
        val song = api.profile(person).tracks.single()
        assertEquals("BILI:BV2x", song.id)
        assertEquals(175000L, song.durationMs)
        assertEquals(person.artistId, api.credits(song).single().artistId)
    }

    @Test fun emptyResultsAreDifferentFromInvalidServiceResponses() = runBlocking {
        val api = directory { """{"code":200,"result":{"artistCount":0}}""" }
        assertEquals(ArtistMatches(emptyList()), api.search("no result", SourceType.NCM))
        assertEquals(ArtistMatches(emptyList()), api.search("   ", null))
        assertEquals(1, calls.size)
        val overseas = directory { """{"code":200,"result":"","abroad":true}""" }
        assertEquals("当前地区暂不可用", overseas.search("x", SourceType.NCM).errors[SourceType.NCM])
        val invalid = directory { """{"code":200,"result":{"songs":[]}}""" }
        assertEquals(listOf(SourceType.NCM), invalid.search("something", SourceType.NCM).errors.keys.toList())
    }
}
