package com.fieldnote.music.data.source

import com.fieldnote.music.domain.model.Artist
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

internal data class ArtistPage(val artist: Artist, val tracks: List<Track>)
internal data class ArtistMatches(
    val people: List<Artist>,
    val errors: Map<SourceType, String> = emptyMap()
)

private class ArtistServiceException(val reason: String) : IOException(reason)
internal fun Throwable.artistReason() = when (this) {
    is ArtistServiceException -> reason
    is IOException -> "网络连接失败"
    else -> "暂时无法读取"
}

/** Kept separate from song search. PlayerController's automatic fallback must always receive tracks. */
internal class ArtistDirectory(
    client: OkHttpClient,
    private val cookie: (SourceType) -> String?,
    private val localSearch: suspend (String) -> List<Track>
) {
    private val http = client.newBuilder().followRedirects(false).callTimeout(12, TimeUnit.SECONDS).build()

    suspend fun search(query: String, filter: SourceType?): ArtistMatches = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext ArtistMatches(emptyList())
        val sources = filter?.let { listOf(it) } ?: listOf(
            SourceType.NCM, SourceType.QQ, SourceType.BILI, SourceType.LOCAL
        )
        val results = sources.map { src ->
            async {
                try {
                    src to Result.success(findArtists(q, src))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    src to Result.failure<List<Artist>>(e)
                }
            }
        }.awaitAll()
        val people = results.flatMap { it.second.getOrNull().orEmpty() }
            .distinctBy { it.source to it.artistId }
            .sortedByDescending { it.name.equals(q, ignoreCase = true) }
        ArtistMatches(people, results.mapNotNull { (source, response) ->
            response.exceptionOrNull()?.let { source to it.artistReason() }
        }.toMap())
    }

    private suspend fun findArtists(query: String, source: SourceType): List<Artist> {
        val rows = when (source) {
            SourceType.NCM -> {
                val body = netease("search/get/web", "s" to query, "type" to "100", "limit" to "24", "offset" to "0")
                val result = body.obj("result") ?: if (body.text("abroad") == "true") {
                    throw ArtistServiceException("当前地区暂不可用")
                } else error("Missing artist search result")
                result.objects("artists") ?: if (result.text("artistCount") == "0") emptyList() else error("Missing artists")
            }
            SourceType.QQ -> {
                val body = qq("music.search.SearchCgiService", "DoSearchForQQMusicDesktop", buildJsonObject {
                    put("query", query)
                    put("num_per_page", 24)
                    put("page_num", 1)
                    put("search_type", 1)
                })
                val result = body.obj("body")
                result?.obj("singer")?.objects("list") ?: result?.obj("artist")?.objects("list")
                    ?: if (body.obj("meta")?.text("sum") == "0") emptyList() else error("Missing singers")
            }
            SourceType.BILI -> biliSearch(query, "bili_user")
            SourceType.LOCAL -> return localTracks(query)
                .filter { it.artist.contains(query, ignoreCase = true) && knownName(it.artist) }
                .groupBy { it.artist.trim() }
                .map { (name, tracks) -> Artist(source, name, name, workCount = tracks.size) }
        }
        val artists = rows.mapNotNull { it.artist(source) }.filter { it.artistId.isNotEmpty() }
        check(rows.isEmpty() || artists.isNotEmpty())
        return artists
    }

    private suspend fun localTracks(query: String) = localSearch(query)
        .filter { it.source == SourceType.LOCAL }.distinctBy { it.sourceId }

    /** Old playlists and histories retain the song ID but not the original array of artists. */
    suspend fun credits(track: Track): List<Artist> = withContext(Dispatchers.IO) {
        val id = track.sourceId
        val source = track.source
        if (source == SourceType.LOCAL) {
            val name = track.artist.trim()
            return@withContext if (knownName(name)) listOf(Artist(source, name, name)) else emptyList()
        }
        val supplied = track.artistCredits.filter { it.source == source && it.name.isNotBlank() }
        if (supplied.isNotEmpty() && supplied.all { it.artistId.validArtistId(source) }) return@withContext supplied
        val song = when (source) {
            SourceType.NCM -> {
                require(id.validArtistId(source))
                netease("song/detail", "id" to id, "ids" to "[$id]").objects("songs")
                    ?.firstOrNull { it.text("id") == id }
            }
            SourceType.QQ -> {
                require(id.validArtistId(source))
                qq("music.pf_song_detail_svr", "get_song_detail_yqq", buildJsonObject {
                    put("song_mid", id)
                }).obj("track_info")?.takeIf { it.text("mid", "songmid") == id }
            }
            SourceType.BILI -> {
                require(id.matches(Regex("BV[A-Za-z0-9]+")))
                bili("view", "bvid" to id).takeIf { it.text("bvid") == id }
            }
            SourceType.LOCAL -> error("Local metadata handled above")
        }
        song?.credits(source).orEmpty().ifEmpty { error("Missing song credits") }
    }

    suspend fun profile(person: Artist): ArtistPage = withContext(Dispatchers.IO) {
        val id = person.artistId
        require(id.validArtistId(person.source))
        when (person.source) {
            SourceType.NCM -> {
                val response = netease("v1/artist/$id")
                val artist = response.obj("artist")?.artist(person.source)
                check(artist?.artistId == id)
                val songs = response.objects("hotSongs") ?: error("Missing songs")
                ArtistPage(person.enrich(artist), songs.mapNotNull(::parseNcmTrack))
            }
            SourceType.QQ -> {
                val response = qq("musichall.song_list_server", "GetSingerSongList", buildJsonObject {
                    put("singerMid", id)
                    put("begin", 0)
                    put("num", 30)
                    put("order", 1)
                })
                val artist = (response.obj("singerInfo") ?: response.obj("singer"))?.artist(person.source)
                val songs = response.objects("songList") ?: response.objects("list") ?: error("Missing songs")
                val profile = person.enrich(artist)
                val total = response.text("totalNum").toIntOrNull()?.takeIf { it >= 0 }
                ArtistPage(profile.copy(workCount = total ?: profile.workCount),
                    songs.mapNotNull { (it.obj("songInfo") ?: it).qqTrack("QQ M4A") })
            }
            SourceType.BILI -> {
                val uploads = biliSearch(person.name, "video").filter { it.text("mid") == id }
                ArtistPage(person, uploads.mapNotNull { it.biliTrack() })
            }
            SourceType.LOCAL -> {
                val songs = localTracks(person.name).filter { it.artist.trim() == id }
                ArtistPage(person.copy(workCount = songs.size), songs)
            }
        }.let { page ->
            // A scoped playlist may omit credits. Never accept a conflicting explicit attribution.
            val tracks = page.tracks.distinctBy { it.id }.filter { track ->
                val ids = track.artistCredits.map { it.artistId }.filter { it.isNotBlank() }
                ids.isEmpty() || id in ids
            }
            page.copy(tracks = tracks)
        }
    }

    private fun Artist.enrich(other: Artist?): Artist {
        if (other == null || other.artistId != artistId) return this
        return other.copy(
            avatarUrl = other.avatarUrl.ifEmpty { avatarUrl },
            biography = other.biography.ifEmpty { biography },
            alias = other.alias.ifEmpty { alias },
            workCount = other.workCount ?: workCount
        )
    }

    private suspend fun netease(path: String, vararg query: Pair<String, String>): JsonObject =
        get(SourceType.NCM, "https://music.163.com/api/$path", *query).apply {
            check(text("code") == "200")
        }

    private suspend fun bili(path: String, vararg query: Pair<String, String>): JsonObject {
        val response = get(SourceType.BILI, "https://api.bilibili.com/x/web-interface/$path", *query)
        check(response.text("code") == "0")
        return response.obj("data") ?: error("Missing Bilibili response")
    }

    private suspend fun biliSearch(query: String, type: String): List<JsonObject> {
        val result = bili("search/type", "search_type" to type, "keyword" to query, "page" to "1")
        return result.objects("result") ?: if (result.text("numResults") == "0") emptyList() else error("Missing results")
    }

    private suspend fun qq(module: String, method: String, param: JsonObject): JsonObject {
        val payload = buildJsonObject {
            putJsonObject("comm") { put("ct", "19"); put("cv", "1859"); put("uin", "0") }
            putJsonObject("req") { put("method", method); put("module", module); put("param", param) }
        }
        val request = Request.Builder().url("https://u.y.qq.com/cgi-bin/musicu.fcg")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
        val response = send(SourceType.QQ, request)
        val result = response.obj("req") ?: error("Missing QQ response")
        check(response.text("code") in listOf("0", "") && result.text("code") == "0")
        return result.obj("data") ?: error("Missing QQ data")
    }

    private suspend fun get(source: SourceType, url: String, vararg query: Pair<String, String>): JsonObject {
        val target = url.toHttpUrl().newBuilder()
        query.forEach { (key, value) -> target.addQueryParameter(key, value) }
        return send(source, Request.Builder().url(target.build()))
    }

    private suspend fun send(source: SourceType, request: Request.Builder): JsonObject {
        val referer = when (source) {
            SourceType.NCM -> "https://music.163.com/"
            SourceType.QQ -> "https://y.qq.com/"
            SourceType.BILI -> "https://www.bilibili.com/"
            SourceType.LOCAL -> error("Local artists never use the network")
        }
        val call = http.newCall(request.apply {
            header("Referer", referer)
            header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/130.0.0.0 Safari/537.36")
            cookie(source)?.takeIf { it.isNotBlank() }?.let { header("Cookie", it) }
        }.build())
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWith(Result.failure(e))
                }
                override fun onResponse(call: Call, response: Response) {
                    continuation.resumeWith(runCatching {
                        response.use {
                            if (!it.isSuccessful) throw ArtistServiceException("请求失败（HTTP ${it.code}）")
                            Json.parseToJsonElement(it.body?.string().orEmpty()).jsonObject
                        }
                    })
                }
            })
        }
    }
}

internal fun knownName(raw: String) = raw.trim().lowercase() !in
    setOf("", "未知歌手", "未知艺术家", "unknown", "<unknown>", "本地音乐", "up主")
