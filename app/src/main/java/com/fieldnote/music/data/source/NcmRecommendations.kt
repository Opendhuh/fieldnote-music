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

class NcmLoginRequiredException(message: String = "请先在「账号」页登录网易云音乐") :
    IllegalStateException(message)

private enum class Endpoint(val label: String, val path: String) {
    DAILY("日推", "/api/v3/discovery/recommend/songs"),
    ACCOUNT("心动·账号", "/api/nuser/account/get"),
    WEB_ACCOUNT("心动·网页账号", "/api/w/nuser/account/get"),
    PLAYLISTS("心动·歌单", "/api/v1/user/playlist"),
    WEB_PLAYLISTS("心动·网页歌单", "/api/user/playlist"),
    SEED("心动·选曲", "/api/v6/playlist/detail"),
    PULSE("心动·推荐", "/api/playmode/intelligence/list")
}

private class NcmRequestFailure(val code: Int?, message: String) : IllegalStateException(message)

private fun JsonObject.payload() = (this["data"] as? JsonObject) ?: this

private fun JsonObject.accountUid(): String? {
    fun read(obj: JsonObject) = (obj["profile"] as? JsonObject)?.ncmId("userId")
        ?: (obj["account"] as? JsonObject)?.ncmId("id")
        ?: obj.ncmId("userId")
    return read(this) ?: read(payload())
}

private fun JsonObject.likedPlaylist(uid: String): String? {
    val items = (this["playlist"] ?: payload()["playlist"]) as? JsonArray ?: return null
    val owned = items.filterIsInstance<JsonObject>().filter { playlist ->
        val owner = playlist.ncmId("userId") ?: (playlist["creator"] as? JsonObject)?.ncmId("userId")
        owner == uid && playlist.ncmId("id") != null
    }
    val liked = owned.firstOrNull { (it["specialType"] as? JsonPrimitive)?.intOrNull == 5 }
        ?: owned.firstOrNull { (it["name"] as? JsonPrimitive)?.contentOrNull?.endsWith("喜欢的音乐") == true }
    return liked?.ncmId("id")
}

internal fun ncmSessionToken(cookie: String?): String? =
    cookie?.splitToSequence(';')?.map { it.trim() }
        ?.filter { it.startsWith("MUSIC_U=") }
        ?.map { it.substringAfter('=').trim() }?.firstOrNull { it.isNotEmpty() }

// A legacy WebView or a pasted header may contain the same cookie at multiple scopes.
// Send only the value used by ncmSessionKey, so server-side cookie order cannot switch users.
private fun String.singleSessionHeader(token: String): String {
    val parts = split(';').map { it.trim() }
    if (parts.count { it.startsWith("MUSIC_U=") } == 1) return this
    return (parts.filterNot { it.isEmpty() || it.startsWith("MUSIC_U=") } + "MUSIC_U=$token")
        .joinToString("; ")
}

internal fun JsonObject.ncmId(key: String): String? =
    (this[key] as? JsonPrimitive)?.longOrNull?.takeIf { it > 0 }?.toString()

private fun String.validNcmId() = toLongOrNull()?.let { it > 0 && it.toString() == this } == true

internal class NcmRecommendations(
    client: OkHttpClient,
    private val userAgent: String,
    private val trace: (String) -> Unit = {},
    private val readCookie: () -> String?
) {
    // 手动传递的 Cookie 只发送给网易云，不允许跟随跨站重定向。
    private val http = client.newBuilder().followRedirects(false).build()

    suspend fun daily(): Result<ImportedPlaylist> = withSession {
        val root = request(Endpoint.DAILY, FormBody.Builder().build())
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
                val token = ncmSessionToken(cookie) ?: throw NcmLoginRequiredException()
                val session = Session(cookie, cookie.singleSessionHeader(token))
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

    private inner class Session(private val original: String, private val cookie: String) {
        suspend fun checkActive() {
            currentCoroutineContext().ensureActive()
            check(readCookie() == original) { "网易云账号已切换，请重新获取" }
        }

        // Keep all lookups in this session. Never use another user's cached UID or a local Room ID.
        private suspend fun accountId(): String {
            var rejected = 0
            for (endpoint in listOf(Endpoint.ACCOUNT, Endpoint.WEB_ACCOUNT)) {
                val user = try {
                    request(endpoint, postForm().build())
                } catch (e: NcmRequestFailure) {
                    if (e.code == 301 || e.code == 401) rejected++
                    if (e.code == 429 || e.code == -462) throw e
                    continue
                }
                user.accountUid()?.let { return it }
                trace("${endpoint.label} 未识别用户 ID")
            }
            if (rejected == 2) {
                throw NcmLoginRequiredException("网易云账号验证失败，请在「账号」重新授权")
            }
            error("心动模式未能读取网易云账号信息，请稍后重试")
        }

        suspend fun findLikedPlaylist(): String {
            val uid = accountId()
            val primary = try {
                request(Endpoint.PLAYLISTS, query = "?uid=$uid&limit=100&offset=0")
            } catch (e: NcmRequestFailure) {
                if (e.code == 429 || e.code == -462) throw e
                null
            }
            primary?.likedPlaylist(uid)?.let { return it }

            // Some accounts expose their playlists only through the web variant.
            trace("心动·歌单 未确认本人喜欢歌单，尝试网页接口")
            val form = postForm()
                .add("uid", uid).add("limit", "100").add("offset", "0").add("includeVideo", "true")
                .build()
            return request(Endpoint.WEB_PLAYLISTS, form).likedPlaylist(uid)
                ?: error("未找到当前网易云账号的「我喜欢的音乐」歌单")
        }

        private fun postForm(): FormBody.Builder {
            val builder = FormBody.Builder()
            // Web login may provide a CSRF cookie. Keep it out of request URLs and diagnostics.
            cookie.splitToSequence(';').map { it.trim() }
                .firstOrNull { it.startsWith("__csrf=") }?.substringAfter('=')?.takeIf { it.isNotBlank() }
                ?.let { builder.add("csrf_token", it) }
            return builder
        }

        suspend fun randomLikedSong(playlistId: String): String? {
            val data = request(Endpoint.SEED, query = "?id=$playlistId&n=1000").payload()["playlist"] as? JsonObject
            val ids = (data?.get("trackIds") as? JsonArray).orEmpty()
                .ifEmpty { (data?.get("tracks") as? JsonArray).orEmpty() }
            return ids.filterIsInstance<JsonObject>().mapNotNull { it.ncmId("id") }.randomOrNull()
        }

        suspend fun fetchHeartbeat(seedSongId: String, playlistId: String): ImportedPlaylist {
            check(seedSongId.validNcmId() && playlistId.validNcmId()) { "无效的网易云歌曲或歌单 ID" }
            val form = postForm()
                .add("songId", seedSongId)
                .add("type", "fromPlayOne")
                .add("playlistId", playlistId)
                .add("startMusicId", seedSongId)
                .add("count", "30")
                .build()
            val songs = request(Endpoint.PULSE, form)["data"] as? JsonArray
            val tracks: List<Track> = songs.orEmpty().mapNotNull { item ->
                val song = (item as? JsonObject)?.get("songInfo") as? JsonObject
                song?.let(::parseNcmTrack)
            }
            check(tracks.isNotEmpty()) { "心动模式暂未返回可用歌曲，请换首歌重试" }
            return ImportedPlaylist("心动模式 · PULSE", "NCM HEARTBEAT · ${tracks.size} 首", tracks)
        }

        suspend fun request(
            endpoint: Endpoint,
            form: FormBody? = null,
            query: String = "",
            desktop: Boolean = false
        ): JsonObject {
            checkActive()
            val header = if (desktop) {
                cookie.split(';').map { it.trim() }.filterNot { it.startsWith("os=") || it.isEmpty() }
                    .plus("os=pc").joinToString("; ")
            } else cookie
            val apiRequest = Request.Builder().url("https://music.163.com${endpoint.path}$query")
                .header("User-Agent", userAgent)
                .header("Referer", "https://music.163.com/")
                .header("Cookie", header)
                .apply { if (form != null) post(form) }
                .build()
            // Only fixed labels and numeric status codes belong in logs. Never log the full request.
            val label = endpoint.label
            val (status, root) = try {
                http.newCall(apiRequest).execute().use { response ->
                    val json = if (response.isSuccessful) {
                        val text = response.body?.string().orEmpty()
                        try {
                            Json.parseToJsonElement(text) as? JsonObject
                        } catch (_: IllegalArgumentException) {
                            null
                        }
                    } else null
                    response.code to json
                }
            } catch (e: IOException) {
                trace("$label 网络异常")
                throw e
            }
            checkActive()
            val code = ((root?.get("code") ?: root?.payload()?.get("code")) as? JsonPrimitive)?.intOrNull
            trace("$label HTTP=$status code=${code ?: "-"}" + if (desktop) " pc" else "")
            val result = if (status in 200..299) code else status
            if (result == 200 && root != null) return root
            if ((result == -462 || result == 403) && !desktop && !cookie.split(';').any { it.trim() == "os=pc" }) {
                return request(endpoint, form, query, desktop = true)
            }
            val denied = status == 401 || code == 301 || code == 401
            if (denied && endpoint == Endpoint.DAILY) {
                throw NcmLoginRequiredException("网易云日推未通过验证，请检查账号授权")
            }
            val message = when {
                denied -> "$label 请求未通过验证（$result），请稍后重试"
                result == null -> "$label 返回的数据格式异常"
                else -> "$label 请求失败（$result）"
            }
            throw NcmRequestFailure(result, message)
        }
    }
}
