package com.fieldnote.music.data.source

import com.fieldnote.music.core.crypto.CookieVault
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import kotlinx.serialization.json.*
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

data class ImportedPlaylist(
    val name: String,
    val subtitle: String,
    val tracks: List<Track>
)

data class BiliFavFolder(
    val id: String,
    val title: String,
    val count: Int
)

class PlaylistImporter(
    private val client: OkHttpClient,
    private val vault: CookieVault
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/130.0.0.0 Safari/537.36"

    private fun biliHeaders(builder: Request.Builder) {
        builder.header("User-Agent", ua)
        builder.header("Referer", "https://www.bilibili.com/")
        vault.getCookie(SourceType.BILI)?.let { builder.header("Cookie", it) }
    }

    /**
     * 一键拉取当前已登录 B 站账号下的所有收藏夹
     */
    suspend fun fetchMyBiliFavFolders(): Result<List<BiliFavFolder>> = runCatching {
        val cookie = vault.getCookie(SourceType.BILI).orEmpty()
        if (!cookie.contains("SESSDATA=")) error("请先在「账号」页登录 B 站")

        val navReq = Request.Builder()
            .url("https://api.bilibili.com/x/web-interface/nav")
            .apply { biliHeaders(this) }
            .build()
        val navBody = client.newCall(navReq).execute().use { it.body?.string().orEmpty() }
        val mid = json.parseToJsonElement(navBody).jsonObject["data"]
            ?.jsonObject?.get("mid")?.jsonPrimitive?.contentOrNull
            ?: error("未能获取 B 站 UID，请重新登录")

        val listReq = Request.Builder()
            .url("https://api.bilibili.com/x/v3/fav/folder/created/list-all?up_mid=$mid")
            .apply { biliHeaders(this) }
            .build()
        val listBody = client.newCall(listReq).execute().use { it.body?.string().orEmpty() }
        val list = json.parseToJsonElement(listBody).jsonObject["data"]
            ?.jsonObject?.get("list")?.jsonArray ?: emptyList()

        list.mapNotNull { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "未命名收藏夹"
            val count = obj["media_count"]?.jsonPrimitive?.intOrNull ?: 0
            BiliFavFolder(id = id, title = title, count = count)
        }.also { FieldnoteLogger.i("IMPORT", "拉取到 B 站收藏夹 ${it.size} 个") }
    }.onFailure { FieldnoteLogger.e("IMPORT", "拉取 B 站收藏夹列表失败", it) }

    suspend fun importBiliFavorites(rawInput: String): Result<ImportedPlaylist> = runCatching {
        var resolved = rawInput
        // 自动展开 b23.tv 短链
        val shortLink = Regex("""https?://b23\.tv/\S+""").find(rawInput)?.value
        if (shortLink != null) {
            FieldnoteLogger.i("IMPORT", "正在解析 b23.tv 短链: $shortLink")
            val req = Request.Builder().url(shortLink).header("User-Agent", ua).build()
            client.newCall(req).execute().use { resp ->
                resolved = resp.request.url.toString()
                FieldnoteLogger.i("IMPORT", "短链展开结果: $resolved")
            }
        }

        val fid = Regex("""(?:fid=|ml)(\d+)""").find(resolved)?.groupValues?.getOrNull(1)
            ?: Regex("""\d{5,}""").find(resolved)?.value
            ?: error("未能识别 B 站收藏夹 ID；如果这是个人空间链接，请直接点上方「拉取我的收藏夹」选择！")

        FieldnoteLogger.i("IMPORT", "开始导入 B 站收藏夹: $fid")
        val allTracks = mutableListOf<Track>()
        var title = "B站收藏夹 $fid"

        // 拉取前两页（最多 40 首）
        for (pn in 1..2) {
            val url = "https://api.bilibili.com/x/v3/fav/resource/list?media_id=$fid&pn=$pn&ps=20&platform=web"
            val req = Request.Builder().url(url).apply { biliHeaders(this) }.build()
            val body = client.newCall(req).execute().use { it.body?.string().orEmpty() }
            val data = json.parseToJsonElement(body).jsonObject["data"]?.jsonObject
                ?: if (pn == 1) error("B 站收藏夹接口返回为空（请确认收藏夹公开或已登录）") else break

            if (pn == 1) {
                title = data["info"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() } ?: title
            }
            val medias = data["medias"]?.jsonArray ?: break
            if (medias.isEmpty()) break

            medias.forEach { el ->
                val obj = el.jsonObject
                val bvid = obj["bvid"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val name = obj["title"]?.jsonPrimitive?.contentOrNull ?: "未知视频"
                val artist = obj["upper"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull ?: "UP主"
                val cover = obj["cover"]?.jsonPrimitive?.contentOrNull.orEmpty().replace("http://", "https://")
                val durationMs = (obj["duration"]?.jsonPrimitive?.longOrNull ?: 0L) * 1000L
                allTracks.add(
                    Track(
                        id = "BILI:$bvid",
                        source = SourceType.BILI,
                        sourceId = bvid,
                        title = name,
                        artist = artist,
                        coverUrl = cover,
                        durationMs = durationMs,
                        qualityTag = "192K DASH"
                    )
                )
            }
            val hasMore = data["has_more"]?.jsonPrimitive?.booleanOrNull ?: false
            if (!hasMore) break
        }

        FieldnoteLogger.i("IMPORT", "B 站收藏夹导入成功: $title (${allTracks.size} 首)")
        ImportedPlaylist(name = title, subtitle = "BILI FAV · $fid", tracks = allTracks)
    }.onFailure { FieldnoteLogger.e("IMPORT", "B 站收藏夹导入失败", it) }

    suspend fun importNcmPlaylist(rawInput: String): Result<ImportedPlaylist> = runCatching {
        val pid = Regex("""(?:id=|playlist/)(\d+)""").find(rawInput)?.groupValues?.getOrNull(1)
            ?: Regex("""\d{5,}""").find(rawInput)?.value
            ?: error("未能识别网易云歌单 ID，请粘贴歌单分享链接或纯数字 ID")

        FieldnoteLogger.i("IMPORT", "开始导入网易云歌单: $pid")
        val cookie = vault.getCookie(SourceType.NCM)
        val url = "https://music.163.com/api/v6/playlist/detail?id=$pid&n=1000"
        val req = Request.Builder().url(url).apply {
            header("User-Agent", ua)
            header("Referer", "https://music.163.com/")
            cookie?.let { header("Cookie", it) }
        }.build()

        val body = client.newCall(req).execute().use { it.body?.string().orEmpty() }
        val root = json.parseToJsonElement(body).jsonObject
        val playlist = root["playlist"]?.jsonObject ?: run {
            val code = root["code"]?.jsonPrimitive?.contentOrNull ?: "unknown"
            val msg = root["message"]?.jsonPrimitive?.contentOrNull
                ?: root["msg"]?.jsonPrimitive?.contentOrNull.orEmpty()
            FieldnoteLogger.e("IMPORT", "网易云歌单返回异常: code=$code, msg=$msg")
            error("网易云歌单解析失败（code=$code，请确认歌单公开或已登录网易云）")
        }

        val title = playlist["name"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() } ?: "网易云歌单 $pid"
        val rawTracks = playlist["tracks"]?.jsonArray ?: emptyList()
        val trackIds = playlist["trackIds"]?.jsonArray
            ?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }
            .orEmpty()

        val tracks = if (trackIds.size > rawTracks.size) {
            FieldnoteLogger.i("IMPORT", "检测到 tracks 被截断 (${rawTracks.size}/${trackIds.size})，按 trackIds 分批拉取完整曲目")
            val fullList = mutableListOf<Track>()
            // 网易云 v3/song/detail 单次建议不超过 200~500 首，按 200 分批最稳
            trackIds.chunked(200).forEach { batch ->
                val cParam = batch.joinToString(prefix = "[", postfix = "]") { """{"id":$it}""" }
                val form = FormBody.Builder().add("c", cParam).build()
                val detailReq = Request.Builder()
                    .url("https://music.163.com/api/v3/song/detail")
                    .post(form)
                    .apply {
                        header("User-Agent", ua)
                        header("Referer", "https://music.163.com/")
                        cookie?.let { header("Cookie", it) }
                    }.build()
                val detailBody = client.newCall(detailReq).execute().use { it.body?.string().orEmpty() }
                val songs = json.parseToJsonElement(detailBody).jsonObject["songs"]?.jsonArray
                    ?: emptyList()
                songs.mapNotNullTo(fullList) { parseNcmTrack(it.jsonObject) }
            }
            fullList
        } else {
            rawTracks.mapNotNull { parseNcmTrack(it.jsonObject) }
        }

        FieldnoteLogger.i("IMPORT", "网易云歌单导入成功: $title (${tracks.size} 首)")
        ImportedPlaylist(name = title, subtitle = "NCM LIST · $pid", tracks = tracks)
    }.onFailure { FieldnoteLogger.e("IMPORT", "网易云歌单导入失败", it) }

    private val recommendations = NcmRecommendations(
        client, ua,
        trace = { FieldnoteLogger.i("NCM", it) },
        readCookie = { vault.getCookie(SourceType.NCM) }
    )

    suspend fun fetchNcmDailyRecommend(): Result<ImportedPlaylist> = recommendations.daily()

    suspend fun fetchNcmHeartbeatMode(seedSongId: String, playlistId: String): Result<ImportedPlaylist> =
        recommendations.heartbeat(seedSongId, playlistId)

    suspend fun fetchNcmPulse(
        currentNcmSongId: String?,
        localFavoriteNcmSongIds: List<String> = emptyList()
    ): Result<ImportedPlaylist> = recommendations.pulse(currentNcmSongId, localFavoriteNcmSongIds)

    suspend fun importQqPlaylist(rawInput: String): Result<ImportedPlaylist> = runCatching {
        var resolved = rawInput
        // 自动展开 QQ 音乐短链 (c6.y.qq.com / i.y.qq.com 等)
        val shortLink = Regex("""https?://[a-zA-Z0-9.-]*y\.qq\.com/\S+""").find(rawInput)?.value
        if (shortLink != null && (shortLink.contains("c6.y.qq.com") || shortLink.contains("/base/fcgi-bin/u"))) {
            FieldnoteLogger.i("IMPORT", "正在展开 QQ 音乐短链: $shortLink")
            val req = Request.Builder().url(shortLink).header("User-Agent", ua).build()
            client.newCall(req).execute().use { resp ->
                resolved = resp.request.url.toString()
                FieldnoteLogger.i("IMPORT", "QQ 短链展开结果: $resolved")
            }
        }

        val disstid = Regex("""(?:id=|disstid=|playlist/|taoge\.html\?id=)(\d+)""")
            .find(resolved)?.groupValues?.getOrNull(1)
            ?: Regex("""\d{6,}""").find(resolved)?.value
            ?: error("未能识别 QQ 音乐歌单 ID，请粘贴歌单分享链接或纯数字 ID")

        FieldnoteLogger.i("IMPORT", "开始导入 QQ 音乐歌单: $disstid")
        val url = "https://c.y.qq.com/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg?type=1&json=1&utf8=1&onlysong=0&disstid=$disstid&format=json&inCharset=utf8&outCharset=utf-8"
        val req = Request.Builder().url(url).apply {
            header("User-Agent", ua)
            header("Referer", "https://y.qq.com/")
            vault.getCookie(SourceType.QQ)?.let { header("Cookie", it) }
        }.build()

        val body = client.newCall(req).execute().use { it.body?.string().orEmpty() }
        val cd = json.parseToJsonElement(body).jsonObject["cdlist"]
            ?.jsonArray?.firstOrNull()?.jsonObject
            ?: error("QQ 音乐歌单解析失败（请确认歌单公开或已在账号页登录 QQ 音乐）")

        val title = cd["dissname"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() } ?: "QQ音乐歌单 $disstid"
        val songList = cd["songlist"]?.jsonArray ?: emptyList()

        val tracks = songList.mapNotNull { el ->
            val obj = el.jsonObject
            val mid = obj["songmid"]?.jsonPrimitive?.contentOrNull
                ?: obj["mid"]?.jsonPrimitive?.contentOrNull
                ?: return@mapNotNull null
            val name = obj["songname"]?.jsonPrimitive?.contentOrNull
                ?: obj["name"]?.jsonPrimitive?.contentOrNull
                ?: "未知歌曲"
            val artists = obj["singer"]?.jsonArray?.mapNotNull {
                it.jsonObject["name"]?.jsonPrimitive?.contentOrNull
            }?.joinToString(" / ").orEmpty().ifBlank { "未知歌手" }
            val albumMid = obj["albummid"]?.jsonPrimitive?.contentOrNull
                ?: obj["album"]?.jsonObject?.get("mid")?.jsonPrimitive?.contentOrNull
                ?: ""
            val cover = if (albumMid.isNotBlank()) {
                "https://y.gtimg.cn/music/photo_new/T002R300x300M000${albumMid}.jpg"
            } else ""
            val durationMs = (obj["interval"]?.jsonPrimitive?.longOrNull ?: 0L) * 1000L
            Track(
                id = "QQ:$mid",
                source = SourceType.QQ,
                sourceId = mid,
                title = name,
                artist = artists,
                coverUrl = cover,
                durationMs = durationMs,
                qualityTag = "QQ 320K"
            )
        }
        FieldnoteLogger.i("IMPORT", "QQ 音乐歌单导入成功: $title (${tracks.size} 首)")
        ImportedPlaylist(name = title, subtitle = "QQ LIST · $disstid", tracks = tracks)
    }.onFailure { FieldnoteLogger.e("IMPORT", "QQ 音乐歌单导入失败", it) }
}

/** 普通歌单、日推和心动使用相同的曲目 ID 与元数据映射。 */
internal fun parseNcmTrack(obj: JsonObject): Track? {
    val id = obj.ncmId("id") ?: return null
    val artists = (obj["ar"] as? JsonArray) ?: (obj["artists"] as? JsonArray)
    val album = (obj["al"] as? JsonObject) ?: (obj["album"] as? JsonObject)
    val duration = (obj["dt"] as? JsonPrimitive)?.longOrNull
        ?: (obj["duration"] as? JsonPrimitive)?.longOrNull ?: 0L
    return Track(
        id = "NCM:$id",
        source = SourceType.NCM,
        sourceId = id,
        title = (obj["name"] as? JsonPrimitive)?.contentOrNull ?: "未知歌曲",
        artist = artists.orEmpty().mapNotNull { artist ->
            ((artist as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull
        }.joinToString(" / ").ifBlank { "未知歌手" },
        coverUrl = (album?.get("picUrl") as? JsonPrimitive)?.contentOrNull.orEmpty()
            .replace("http://", "https://"),
        durationMs = duration,
        qualityTag = "NCM 320K"
    )
}
