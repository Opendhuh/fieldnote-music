package com.fieldnote.music.data.source

import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class LyricLine(
    val timeMs: Long,
    val text: String
)

class LyricRepository(private val client: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, List<LyricLine>>()
    private val ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/130.0.0.0 Safari/537.36"

    suspend fun fetchLyrics(track: Track): List<LyricLine> {
        cache[track.id]?.let { return it }

        val ncmSongId = when (track.source) {
            SourceType.NCM -> track.sourceId
            else -> matchNcmSongId(track.title, track.artist)
        } ?: return emptyList()

        val lrc = runCatching {
            val req = Request.Builder()
                .url("https://music.163.com/api/song/lyric?id=$ncmSongId&lv=1&tv=-1")
                .header("User-Agent", ua)
                .header("Referer", "https://music.163.com/")
                .build()
            val body = client.newCall(req).execute().use { it.body?.string().orEmpty() }
            val rawLrc = json.parseToJsonElement(body).jsonObject["lrc"]
                ?.jsonObject?.get("lyric")?.jsonPrimitive?.contentOrNull.orEmpty()
            parseLrc(rawLrc)
        }.onFailure {
            FieldnoteLogger.w("LYRIC", "歌词拉取失败: ${track.title}")
        }.getOrDefault(emptyList())

        if (lrc.isNotEmpty()) {
            cache[track.id] = lrc
            FieldnoteLogger.i("LYRIC", "已加载歌词: ${track.title} (${lrc.size} 行)")
        }
        return lrc
    }

    private fun matchNcmSongId(rawTitle: String, artist: String): String? = runCatching {
        val cleaned = rawTitle
            .replace(Regex("""【.*?】|\[.*?]|（.*?）|\(.*?\)"""), " ")
            .replace(Regex("""Official Music Video|MV|Full ver\.?|Hi-?Res|4K|60fps|Live""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { rawTitle }

        val encoded = URLEncoder.encode(cleaned, "UTF-8")
        val req = Request.Builder()
            .url("https://music.163.com/api/search/get/web?s=$encoded&type=1&limit=3&offset=0")
            .header("User-Agent", ua)
            .header("Referer", "https://music.163.com/")
            .build()
        val body = client.newCall(req).execute().use { it.body?.string().orEmpty() }
        json.parseToJsonElement(body).jsonObject["result"]
            ?.jsonObject?.get("songs")?.jsonArray
            ?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    companion object {
        private val lineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")

        fun parseLrc(raw: String): List<LyricLine> {
            val result = mutableListOf<LyricLine>()
            raw.lineSequence().forEach { line ->
                val matches = lineRegex.findAll(line).toList()
                if (matches.isEmpty()) return@forEach
                val text = line.replace(lineRegex, "").trim()
                if (text.isBlank()) return@forEach
                matches.forEach { m ->
                    val min = m.groupValues[1].toLongOrNull() ?: 0L
                    val sec = m.groupValues[2].toLongOrNull() ?: 0L
                    val fracStr = m.groupValues[3]
                    val ms = when (fracStr.length) {
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        3 -> fracStr.toLongOrNull() ?: 0L
                        else -> 0L
                    }
                    result.add(LyricLine(min * 60_000L + sec * 1_000L + ms, text))
                }
            }
            return result.sortedBy { it.timeMs }
        }
    }
}
