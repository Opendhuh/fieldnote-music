package com.fieldnote.music.data.source

import com.fieldnote.music.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.time.LocalDate

class NcmLoginRequiredException : IllegalStateException("请先在「账号」页登录网易云音乐")

internal fun ncmSessionToken(cookie: String?): String? =
    cookie?.splitToSequence(';')?.map { it.trim() }
        ?.firstOrNull { it.startsWith("MUSIC_U=") }
        ?.substringAfter('=')?.trim()?.takeIf { it.isNotEmpty() }

internal fun JsonObject.ncmId(key: String): String? =
    (this[key] as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 }?.toString()

private fun String.validNcmId() = toLongOrNull()?.let { it > 0 && it.toString() == this } == true

internal class NcmRecommendations(
    client: OkHttpClient,
    private val userAgent: String,
    private val readCookie: () -> String?
) {
    // 手动传递的 Cookie 只发送给网易云，不允许跟随跨站重定向。
    private val http = client.newBuilder().followRedirects(false).build()

    suspend fun daily(): Result<ImportedPlaylist> = withSession {
        val root = request("/api/v3/discovery/recommend/songs", FormBody.Builder().build())
        val songs = (root["data"] as? JsonObject)?.get("dailySongs") as? JsonArray
        val tracks = songs.orEmpty().filterIsInstance<JsonObject>().mapNotNull(::parseNcmTrack)
        check(tracks.isNotEmpty()) { "网易云暂未返回可用的每日推荐" }
        ImportedPlaylist("网易云日推 · ${LocalDate.now()}", "NCM DAILY · ${tracks.size} 首", tracks)
    }

    suspend fun heartbeat(seedSongId: String, playlistId: String): Result<ImportedPlaylist> =
        withSession { fetchHeartbeat(seedSongId, playlistId) }

    suspend fun pulse(currentNcmSongId: String?, localFavoriteNcmSongIds: List<String>): Result<ImportedPlaylist> =
        withSession {
            val playlistId = findLikedPlaylist()
            val seed = currentNcmSongId?.takeIf { it.validNcmId() }
                ?: localFavoriteNcmSongIds.filter { it.validNcmId() }.randomOrNull()
                ?: randomLikedSong(playlistId)
                ?: error("请先播放一首网易云歌曲，或在网易云收藏歌曲后重试")
            fetchHeartbeat(seed, playlistId)
        }

    private suspend fun withSession(block: suspend Session.() -> ImportedPlaylist): Result<ImportedPlaylist> =
        withContext(Dispatchers.IO) {
            try {
                val cookie = readCookie().orEmpty()
                if (ncmSessionToken(cookie) == null) throw NcmLoginRequiredException()
                val session = Session(cookie)
                val result = session.block()
                session.checkActive()
                Result.success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                Result.failure(e)
            } catch (_: IOException) {
                Result.failure(IOException("网易云连接失败，请检查网络后重试"))
            } catch (_: Exception) {
                // 解码或请求构造异常的原文可能含有凭证或响应正文。
                Result.failure(IllegalStateException("网易云返回的数据无法识别，请稍后重试"))
            }
        }

    private inner class Session(private val cookie: String) {
        suspend fun checkActive() {
            currentCoroutineContext().ensureActive()
            check(readCookie() == cookie) { "网易云账号已切换，请重新获取" }
        }

        suspend fun findLikedPlaylist(): String {
            val user = request("/api/nuser/account/get", FormBody.Builder().build())
            val uid = (user["profile"] as? JsonObject)?.ncmId("userId")
                ?: (user["account"] as? JsonObject)?.ncmId("id")
                ?: throw NcmLoginRequiredException()
            val playlists = request("/api/v1/user/playlist?uid=$uid&limit=30")["playlist"] as? JsonArray
            val owned = playlists.orEmpty().filterIsInstance<JsonObject>().filter { playlist ->
                val owner = playlist.ncmId("userId") ?: (playlist["creator"] as? JsonObject)?.ncmId("userId")
                owner == uid && playlist.ncmId("id") != null
            }
            val liked = owned.firstOrNull { (it["specialType"] as? JsonPrimitive)?.intOrNull == 5 }
                ?: owned.firstOrNull { (it["name"] as? JsonPrimitive)?.contentOrNull?.endsWith("喜欢的音乐") == true }
            return liked?.ncmId("id") ?: error("未找到当前网易云账号的「我喜欢的音乐」歌单")
        }

        suspend fun randomLikedSong(playlistId: String): String? {
            val data = request("/api/v6/playlist/detail?id=$playlistId&n=1000")["playlist"] as? JsonObject
            val ids = (data?.get("trackIds") as? JsonArray).orEmpty()
                .ifEmpty { (data?.get("tracks") as? JsonArray).orEmpty() }
            return ids.filterIsInstance<JsonObject>().mapNotNull { it.ncmId("id") }.randomOrNull()
        }

        suspend fun fetchHeartbeat(seedSongId: String, playlistId: String): ImportedPlaylist {
            check(seedSongId.validNcmId() && playlistId.validNcmId()) { "无效的网易云歌曲或歌单 ID" }
            val form = FormBody.Builder()
                .add("songId", seedSongId)
                .add("type", "fromPlayOne")
                .add("playlistId", playlistId)
                .add("startMusicId", seedSongId)
                .add("count", "30")
                .build()
            val songs = request("/api/playmode/intelligence/list", form)["data"] as? JsonArray
            val tracks: List<Track> = songs.orEmpty().mapNotNull { item ->
                val song = (item as? JsonObject)?.get("songInfo") as? JsonObject
                song?.let(::parseNcmTrack)
            }
            check(tracks.isNotEmpty()) { "心动模式暂未返回可用歌曲，请换首歌重试" }
            return ImportedPlaylist("心动模式 · PULSE", "NCM HEARTBEAT · ${tracks.size} 首", tracks)
        }

        suspend fun request(path: String, form: FormBody? = null, desktop: Boolean = false): JsonObject {
            checkActive()
            val header = if (desktop) {
                cookie.split(';').map { it.trim() }.filterNot { it.startsWith("os=") || it.isEmpty() }
                    .plus("os=pc").joinToString("; ")
            } else cookie
            val apiRequest = Request.Builder().url("https://music.163.com$path")
                .header("User-Agent", userAgent)
                .header("Referer", "https://music.163.com/")
                .header("Cookie", header)
                .apply { if (form != null) post(form) }
                .build()
            val root = http.newCall(apiRequest).execute().use { response ->
                if (response.code == 401) throw NcmLoginRequiredException()
                // Some responses carry 403 as the HTTP status instead of a JSON code.
                if (response.code == 403) return@use buildJsonObject { put("code", 403) }
                check(response.isSuccessful) { "网易云请求失败（HTTP ${response.code}）" }
                Json.parseToJsonElement(response.body?.string().orEmpty()) as? JsonObject
                    ?: error("网易云返回的数据格式异常")
            }
            val code = (root["code"] as? JsonPrimitive)?.intOrNull
            if (code == 301 || code == 401) throw NcmLoginRequiredException()
            if ((code == -462 || code == 403) && !desktop && !cookie.split(';').any { it.trim() == "os=pc" }) {
                return request(path, form, desktop = true)
            }
            check(code == 200) { "网易云请求失败（${code ?: "响应格式异常"}）" }
            return root
        }
    }
}
