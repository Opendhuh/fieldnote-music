package com.fieldnote.music.data.source.netease

import com.fieldnote.music.core.crypto.CookieVault
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.data.source.ncmSessionToken
import com.fieldnote.music.domain.model.*
import com.fieldnote.music.domain.source.MusicSourceProvider
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

class NcmSourceProvider(
    private val client: OkHttpClient,
    private val vault: CookieVault
) : MusicSourceProvider {

    override val source = SourceType.NCM
    private val json = Json { ignoreUnknownKeys = true }
    private val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/130.0.0.0 Safari/537.36"

    private fun baseHeaders(): Map<String, String> = buildMap {
        put("User-Agent", ua)
        put("Referer", "https://music.163.com/")
        vault.getCookie(SourceType.NCM)?.let { put("Cookie", it) }
    }

    override suspend fun checkAuthStatus(): AccountState {
        val cookie = vault.getCookie(SourceType.NCM).orEmpty()
        return AccountState(
            source = SourceType.NCM,
            isLoggedIn = ncmSessionToken(cookie) != null,
            cookieKeyHint = "MUSIC_U · 320K / FLAC"
        )
    }

    override suspend fun search(keyword: String, page: Int): Result<List<Track>> = runCatching {
        FieldnoteLogger.i("NCM", "搜索关键字: $keyword (page=$page)")
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val offset = (page - 1) * 15
        val url = "https://music.163.com/api/search/get/web?s=$encoded&type=1&limit=15&offset=$offset"
        val req = Request.Builder().url(url).apply {
            baseHeaders().forEach { (k, v) -> header(k, v) }
        }.build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) FieldnoteLogger.w("NCM", "搜索 HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
        val songs = json.parseToJsonElement(body).jsonObject["result"]
            ?.jsonObject?.get("songs")?.jsonArray ?: emptyList()

        songs.mapNotNull { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: "未知歌曲"
            val artists = obj["artists"]?.jsonArray?.mapNotNull {
                it.jsonObject["name"]?.jsonPrimitive?.contentOrNull
            }?.joinToString(" / ").orEmpty().ifBlank { "未知歌手" }
            val cover = obj["album"]?.jsonObject?.get("picUrl")?.jsonPrimitive?.contentOrNull
                ?: obj["artists"]?.jsonArray?.firstOrNull()?.jsonObject?.get("img1v1Url")?.jsonPrimitive?.contentOrNull
                ?: ""
            val durationMs = obj["duration"]?.jsonPrimitive?.longOrNull ?: 0L

            Track(
                id = "NCM:$id",
                source = SourceType.NCM,
                sourceId = id,
                title = name,
                artist = artists,
                coverUrl = cover.replace("http://", "https://"),
                durationMs = durationMs,
                qualityTag = "NCM 320K"
            )
        }.also { FieldnoteLogger.i("NCM", "搜索返回 ${it.size} 条") }
    }.onFailure { FieldnoteLogger.e("NCM", "搜索异常", it) }

    override suspend fun resolveStream(track: Track): Result<StreamInfo> = runCatching {
        FieldnoteLogger.i("NCM", "解析音频流: ${track.title} (${track.sourceId})")
        val url = "https://music.163.com/api/song/enhance/player/url?ids=[${track.sourceId}]&br=320000"
        val req = Request.Builder().url(url).apply {
            baseHeaders().forEach { (k, v) -> header(k, v) }
        }.build()

        val body = client.newCall(req).execute().use { it.body?.string().orEmpty() }
        val item = json.parseToJsonElement(body).jsonObject["data"]
            ?.jsonArray?.firstOrNull()?.jsonObject

        val streamUrl = item?.get("url")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: error("网易云无直链(VIP/版权受限)")

        val br = item["br"]?.jsonPrimitive?.intOrNull ?: 128000
        val tag = when {
            br >= 999000 -> "NCM FLAC"
            br >= 320000 -> "NCM 320K"
            else -> "NCM 128K"
        }

        StreamInfo(
            url = streamUrl.replace("http://", "https://"),
            headers = baseHeaders(),
            bitrateTag = tag
        )
    }.onFailure { FieldnoteLogger.w("NCM", "官方直链受限 (${track.title}): ${it.message}") }
}
