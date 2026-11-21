package com.fieldnote.music.data.source.qqmusic

import com.fieldnote.music.core.crypto.CookieVault
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.domain.model.*
import com.fieldnote.music.domain.source.MusicSourceProvider
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class QqSourceProvider(
    private val client: OkHttpClient,
    private val vault: CookieVault
) : MusicSourceProvider {

    override val source = SourceType.QQ
    private val json = Json { ignoreUnknownKeys = true }
    private val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/130.0.0.0 Safari/537.36"

    private fun baseHeaders(): Map<String, String> = buildMap {
        put("User-Agent", ua)
        put("Referer", "https://y.qq.com/")
        vault.getCookie(SourceType.QQ)?.let { put("Cookie", it) }
    }

    override suspend fun checkAuthStatus(): AccountState {
        val cookie = vault.getCookie(SourceType.QQ).orEmpty()
        return AccountState(
            source = SourceType.QQ,
            isLoggedIn = cookie.contains("qm_keyst="),
            cookieKeyHint = "qm_keyst · M4A / FLAC"
        )
    }

    override suspend fun search(keyword: String, page: Int): Result<List<Track>> = runCatching {
        FieldnoteLogger.i("QQ", "搜索关键字: $keyword (page=$page)")
        val payload = """
            {
              "comm": {"ct": "19", "cv": "1859", "uin": "0"},
              "req": {
                "method": "DoSearchForQQMusicDesktop",
                "module": "music.search.SearchCgiService",
                "param": {"query": ${JsonPrimitive(keyword)}, "num_per_page": 15, "page_num": $page, "search_type": 0}
              }
            }
        """.trimIndent()

        val req = Request.Builder()
            .url("https://u.y.qq.com/cgi-bin/musicu.fcg")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .apply { baseHeaders().forEach { (k, v) -> header(k, v) } }
            .build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) FieldnoteLogger.w("QQ", "搜索 HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
        val list = json.parseToJsonElement(body).jsonObject["req"]
            ?.jsonObject?.get("data")?.jsonObject?.get("body")
            ?.jsonObject?.get("song")?.jsonObject?.get("list")?.jsonArray
            ?: emptyList()

        list.mapNotNull { el ->
            val obj = el.jsonObject
            val mid = obj["mid"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: "未知歌曲"
            val singers = obj["singer"]?.jsonArray?.mapNotNull {
                it.jsonObject["name"]?.jsonPrimitive?.contentOrNull
            }?.joinToString(" / ").orEmpty().ifBlank { "未知歌手" }
            val albumMid = obj["album"]?.jsonObject?.get("mid")?.jsonPrimitive?.contentOrNull.orEmpty()
            val cover = if (albumMid.isNotBlank()) {
                "https://y.gtimg.cn/music/photo_new/T002R300x300M000$albumMid.jpg"
            } else ""
            val durationMs = (obj["interval"]?.jsonPrimitive?.longOrNull ?: 0L) * 1000L

            Track(
                id = "QQ:$mid",
                source = SourceType.QQ,
                sourceId = mid,
                title = name,
                artist = singers,
                coverUrl = cover,
                durationMs = durationMs,
                qualityTag = "QQ M4A"
            )
        }.also { FieldnoteLogger.i("QQ", "搜索返回 ${it.size} 条") }
    }.onFailure { FieldnoteLogger.e("QQ", "搜索异常", it) }

    override suspend fun resolveStream(track: Track): Result<StreamInfo> = runCatching {
        FieldnoteLogger.i("QQ", "解析音频流: ${track.title} (${track.sourceId})")
        val cookie = vault.getCookie(SourceType.QQ).orEmpty()
        val uin = Regex("""(?:^|;\s*)uin=o?(\d+)""").find(cookie)?.groupValues?.getOrNull(1) ?: "0"
        val payload = """
            {
              "req_0": {
                "module": "vkey.GetVkeyServer",
                "method": "CgiGetVkey",
                "param": {
                  "guid": "10000",
                  "songmid": ["${track.sourceId}"],
                  "songtype": [0],
                  "uin": "$uin",
                  "loginflag": 1,
                  "platform": "20"
                }
              }
            }
        """.trimIndent()

        val req = Request.Builder()
            .url("https://u.y.qq.com/cgi-bin/musicu.fcg")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .apply { baseHeaders().forEach { (k, v) -> header(k, v) } }
            .build()

        val body = client.newCall(req).execute().use { it.body?.string().orEmpty() }
        val data = json.parseToJsonElement(body).jsonObject["req_0"]?.jsonObject?.get("data")?.jsonObject
        val purl = data?.get("midurlinfo")?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("purl")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: error("QQ音乐未返回直链（可能需要登录 VIP Cookie）")

        val sip = data["sip"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.contentOrNull
            ?: "https://ws.stream.qqmusic.qq.com/"

        StreamInfo(
            url = "$sip$purl",
            headers = baseHeaders(),
            bitrateTag = "QQ AUDIO"
        )
    }.onFailure { FieldnoteLogger.e("QQ", "解析流失败: ${track.sourceId}", it) }
}
