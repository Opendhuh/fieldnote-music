package com.fieldnote.music.data.source.bilibili

import com.fieldnote.music.core.crypto.CookieVault
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.domain.model.*
import com.fieldnote.music.domain.source.MusicSourceProvider
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

class BiliSourceProvider(
    private val client: OkHttpClient,
    private val vault: CookieVault
) : MusicSourceProvider {

    override val source = SourceType.BILI
    private val json = Json { ignoreUnknownKeys = true }
    private val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/130.0.0.0 Safari/537.36"

    private fun baseHeaders(): Map<String, String> = buildMap {
        put("User-Agent", ua)
        put("Referer", "https://www.bilibili.com/")
        vault.getCookie(SourceType.BILI)?.let { put("Cookie", it) }
    }

    override suspend fun checkAuthStatus(): AccountState {
        val cookie = vault.getCookie(SourceType.BILI).orEmpty()
        return AccountState(
            source = SourceType.BILI,
            isLoggedIn = cookie.contains("SESSDATA="),
            cookieKeyHint = "SESSDATA · 192K DASH"
        )
    }

    override suspend fun search(keyword: String, page: Int): Result<List<Track>> = runCatching {
        FieldnoteLogger.i("BILI", "搜索关键字: $keyword (page=$page)")
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val url = "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword=$encoded&page=$page"
        val req = Request.Builder().url(url).apply {
            baseHeaders().forEach { (k, v) -> header(k, v) }
        }.build()

        val body = client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) FieldnoteLogger.w("BILI", "搜索 HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }
        val results = json.parseToJsonElement(body).jsonObject["data"]
            ?.jsonObject?.get("result")?.jsonArray ?: emptyList()

        results.mapNotNull { el ->
            val obj = el.jsonObject
            val bvid = obj["bvid"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val rawTitle = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                .replace(Regex("<.*?>"), "")
            val author = obj["author"]?.jsonPrimitive?.contentOrNull ?: "UP主"
            val pic = obj["pic"]?.jsonPrimitive?.contentOrNull.orEmpty().let {
                if (it.startsWith("//")) "https:$it" else it
            }
            val durationMs = parseBiliDuration(obj["duration"]?.jsonPrimitive?.contentOrNull ?: "0:00")

            Track(
                id = "BILI:$bvid",
                source = SourceType.BILI,
                sourceId = bvid,
                title = rawTitle,
                artist = author,
                coverUrl = pic,
                durationMs = durationMs,
                qualityTag = "192K DASH"
            )
        }.also { FieldnoteLogger.i("BILI", "搜索返回 ${it.size} 条") }
    }.onFailure { FieldnoteLogger.e("BILI", "搜索异常", it) }

    override suspend fun resolveStream(track: Track): Result<StreamInfo> = runCatching {
        FieldnoteLogger.i("BILI", "解析 DASH 音频流: ${track.title} (${track.sourceId})")
        val viewReq = Request.Builder()
            .url("https://api.bilibili.com/x/web-interface/view?bvid=${track.sourceId}")
            .apply { baseHeaders().forEach { (k, v) -> header(k, v) } }
            .build()
        val viewBody = client.newCall(viewReq).execute().use { it.body?.string().orEmpty() }
        val cid = json.parseToJsonElement(viewBody).jsonObject["data"]
            ?.jsonObject?.get("cid")?.jsonPrimitive?.long
            ?: error("无法获取视频 cid")

        val playReq = Request.Builder()
            .url("https://api.bilibili.com/x/player/playurl?bvid=${track.sourceId}&cid=$cid&fnval=16")
            .apply { baseHeaders().forEach { (k, v) -> header(k, v) } }
            .build()
        val playBody = client.newCall(playReq).execute().use { it.body?.string().orEmpty() }
        val audioList = json.parseToJsonElement(playBody).jsonObject["data"]
            ?.jsonObject?.get("dash")?.jsonObject?.get("audio")?.jsonArray
            ?: error("未找到 DASH 音频流")

        val bestAudio = audioList.maxByOrNull {
            it.jsonObject["bandwidth"]?.jsonPrimitive?.longOrNull ?: 0L
        }?.jsonObject ?: error("音频轨为空")

        val audioUrl = bestAudio["baseUrl"]?.jsonPrimitive?.contentOrNull
            ?: bestAudio["base_url"]?.jsonPrimitive?.contentOrNull
            ?: error("音频直链为空")

        val bitrateTag = when (bestAudio["id"]?.jsonPrimitive?.intOrNull) {
            30280 -> "192K DASH"
            30232 -> "132K DASH"
            30216 -> "64K DASH"
            else -> "DASH AUDIO"
        }

        StreamInfo(url = audioUrl, headers = baseHeaders(), bitrateTag = bitrateTag)
    }.onFailure { FieldnoteLogger.e("BILI", "解析流失败: ${track.sourceId}", it) }

    private fun parseBiliDuration(text: String): Long {
        val parts = text.split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]) * 1000L
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000L
            else -> 0L
        }
    }
}
