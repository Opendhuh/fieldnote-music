package com.fieldnote.music.data.local

import com.fieldnote.music.BuildConfig
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.fieldnote.music.core.crypto.CookieVault
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.data.local.entity.DiaryEntryEntity
import com.fieldnote.music.data.local.entity.PlayHistoryEntity
import com.fieldnote.music.data.local.entity.PlaylistEntity
import com.fieldnote.music.data.local.entity.PlaylistTrackEntity
import com.fieldnote.music.data.source.ncmSessionToken
import com.fieldnote.music.domain.model.SourceType
import kotlinx.serialization.json.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class BackupManager(
    private val context: Context,
    private val db: AppDatabase,
    private val cookieVault: CookieVault
) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun buildSourceStatusSummary(): String {
        return SourceType.entries.filter { it != SourceType.LOCAL }.joinToString(" | ") { src ->
            val cookie = cookieVault.getCookie(src)
            val status = when {
                src == SourceType.NCM -> if (ncmSessionToken(cookie) != null) "SAVED" else "GUEST"
                cookie.isNullOrBlank() -> "GUEST"
                else -> "ONLINE"
            }
            "${src.tag}:$status"
        }
    }

    fun shareLogAsTxt(onlyErrors: Boolean = false): Result<File> = runCatching {
        val dir = File(context.cacheDir, "logs").apply { mkdirs() }
        val file = File(dir, FieldnoteLogger.defaultLogFileName())
        val content = FieldnoteLogger.exportReportText(
            appVersion = BuildConfig.VERSION_NAME,
            sourceStatus = buildSourceStatusSummary(),
            onlyErrors = onlyErrors
        )
        file.writeText(content, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "分享 Fieldnote 运行日志 (.txt)").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
        FieldnoteLogger.i("SYS", "已生成并分享日志文本: ${file.name}")
        file
    }.onFailure { FieldnoteLogger.e("SYS", "导出日志 .txt 失败", it) }

    suspend fun exportBackupJsonString(): String {
        val plDao = db.playlistDao()
        val dcDao = db.diaryCalendarDao()

        val allPlaylists = plDao.getAllPlaylistsOnce()
        val playlistTracksMap = allPlaylists.associate { pl -> pl.id to plDao.getTracksByPlaylistOnce(pl.id) }
        val favPl = allPlaylists.firstOrNull { it.isFavorites }
        val favTracks = if (favPl != null) playlistTracksMap[favPl.id].orEmpty() else emptyList()
        val history = dcDao.getAllHistoryOnce()
        val diaries = dcDao.getAllDiariesOnce()

        val rootObj = buildJsonObject {
            put("schema", "fieldnote-backup-v1")
            put("exported_at", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date()))
            put("platform", "android-${BuildConfig.VERSION_NAME}")

            // 兼容桌面端 favorites 字段
            putJsonArray("favorites") {
                favTracks.forEach { t ->
                    addJsonObject {
                        put("id", t.trackId)
                        put("source", t.source)
                        put("source_id", t.sourceId)
                        put("title", t.title)
                        put("artist", t.artist)
                        put("cover_url", t.coverUrl)
                        put("duration_ms", t.durationMs)
                        put("quality_tag", t.qualityTag)
                    }
                }
            }

            // 完整歌单结构
            putJsonArray("playlists") {
                allPlaylists.forEach { pl ->
                    val tracks = playlistTracksMap[pl.id].orEmpty()
                    addJsonObject {
                        put("name", pl.name)
                        put("subtitle", pl.subtitle)
                        put("is_favorites", pl.isFavorites)
                        putJsonArray("tracks") {
                            tracks.forEach { t ->
                                addJsonObject {
                                    put("id", t.trackId)
                                    put("source", t.source)
                                    put("source_id", t.sourceId)
                                    put("title", t.title)
                                    put("artist", t.artist)
                                    put("cover_url", t.coverUrl)
                                    put("duration_ms", t.durationMs)
                                    put("quality_tag", t.qualityTag)
                                }
                            }
                        }
                    }
                }
            }

            // 听歌历史
            putJsonArray("history") {
                history.forEach { h ->
                    addJsonObject {
                        put("track_id", h.trackId)
                        put("source", h.source)
                        put("source_id", h.sourceId)
                        put("title", h.title)
                        put("artist", h.artist)
                        put("cover_url", h.coverUrl)
                        put("duration_ms", h.durationMs)
                        put("played_at", h.playedAtMillis)
                        put("date_key", h.dateKey)
                        put("hour", h.hourOfDay)
                    }
                }
            }

            // 音乐日记
            putJsonArray("diaries") {
                diaries.forEach { d ->
                    addJsonObject {
                        put("date_key", d.dateKey)
                        put("mood_tag", d.moodTag)
                        put("content", d.content)
                        if (d.linkedTrackId != null) put("track_id", d.linkedTrackId)
                        if (d.linkedTitle != null) put("track_title", d.linkedTitle)
                        if (d.linkedArtist != null) put("track_artist", d.linkedArtist)
                        if (d.linkedSource != null) put("track_source", d.linkedSource)
                        if (d.linkedCoverUrl != null) put("track_cover", d.linkedCoverUrl)
                        if (d.lyricQuote != null) put("lyric_quote", d.lyricQuote)
                        if (d.lyricTimestampMs != null) put("lyric_ms", d.lyricTimestampMs)
                        put("updated_at", d.updatedAtMillis)
                    }
                }
            }
        }
        return json.encodeToString(JsonObject.serializer(), rootObj)
    }

    suspend fun importBackupJsonString(raw: String): Result<String> = runCatching {
        val obj = json.parseToJsonElement(raw).jsonObject
        val plDao = db.playlistDao()
        val dcDao = db.diaryCalendarDao()

        var importedTracks = 0
        var importedDiaries = 0
        var importedHistory = 0

        // 1. 导入收藏 favorites -> 我喜欢的音乐
        val favPl = plDao.getFavoritesPlaylist()
            ?: run {
                val id = plDao.insertPlaylist(PlaylistEntity(name = "我喜欢的音乐", subtitle = "FAVORITES", isFavorites = true))
                PlaylistEntity(id = id, name = "我喜欢的音乐", subtitle = "FAVORITES", isFavorites = true)
            }

        obj["favorites"]?.jsonArray?.forEach { el ->
            val t = el.jsonObject
            val tid = t["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            if (plDao.countTrackInPlaylist(favPl.id, tid) == 0) {
                plDao.insertTrack(
                    PlaylistTrackEntity(
                        playlistId = favPl.id,
                        trackId = tid,
                        source = t["source"]?.jsonPrimitive?.contentOrNull ?: "BILI",
                        sourceId = t["source_id"]?.jsonPrimitive?.contentOrNull ?: tid.substringAfter(":"),
                        title = t["title"]?.jsonPrimitive?.contentOrNull ?: "未知曲目",
                        artist = t["artist"]?.jsonPrimitive?.contentOrNull ?: "未知歌手",
                        coverUrl = t["cover_url"]?.jsonPrimitive?.contentOrNull ?: "",
                        durationMs = t["duration_ms"]?.jsonPrimitive?.longOrNull ?: 0L,
                        qualityTag = t["quality_tag"]?.jsonPrimitive?.contentOrNull ?: "AUDIO"
                    )
                )
                importedTracks++
            }
        }

        // 2. 导入自定义歌单 playlists
        obj["playlists"]?.jsonArray?.forEach { el ->
            val plObj = el.jsonObject
            val isFav = plObj["is_favorites"]?.jsonPrimitive?.booleanOrNull ?: false
            if (isFav) return@forEach
            val name = plObj["name"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val subtitle = plObj["subtitle"]?.jsonPrimitive?.contentOrNull ?: "IMPORTED"
            val newPlId = plDao.insertPlaylist(PlaylistEntity(name = name, subtitle = subtitle))
            plObj["tracks"]?.jsonArray?.forEach { tel ->
                val t = tel.jsonObject
                val tid = t["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                plDao.insertTrack(
                    PlaylistTrackEntity(
                        playlistId = newPlId,
                        trackId = tid,
                        source = t["source"]?.jsonPrimitive?.contentOrNull ?: "BILI",
                        sourceId = t["source_id"]?.jsonPrimitive?.contentOrNull ?: tid.substringAfter(":"),
                        title = t["title"]?.jsonPrimitive?.contentOrNull ?: "未知曲目",
                        artist = t["artist"]?.jsonPrimitive?.contentOrNull ?: "未知歌手",
                        coverUrl = t["cover_url"]?.jsonPrimitive?.contentOrNull ?: "",
                        durationMs = t["duration_ms"]?.jsonPrimitive?.longOrNull ?: 0L,
                        qualityTag = t["quality_tag"]?.jsonPrimitive?.contentOrNull ?: "AUDIO"
                    )
                )
                importedTracks++
            }
        }

        // 3. 导入听歌历史
        obj["history"]?.jsonArray?.forEach { el ->
            val h = el.jsonObject
            val title = h["title"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val dateKey = h["date_key"]?.jsonPrimitive?.contentOrNull
                ?: SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
            dcDao.insertHistory(
                PlayHistoryEntity(
                    trackId = h["track_id"]?.jsonPrimitive?.contentOrNull ?: "IMP:$title",
                    source = h["source"]?.jsonPrimitive?.contentOrNull ?: "BILI",
                    sourceId = h["source_id"]?.jsonPrimitive?.contentOrNull ?: "",
                    title = title,
                    artist = h["artist"]?.jsonPrimitive?.contentOrNull ?: "",
                    coverUrl = h["cover_url"]?.jsonPrimitive?.contentOrNull ?: "",
                    durationMs = h["duration_ms"]?.jsonPrimitive?.longOrNull ?: 0L,
                    playedAtMillis = h["played_at"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis(),
                    dateKey = dateKey,
                    hourOfDay = h["hour"]?.jsonPrimitive?.intOrNull ?: 12
                )
            )
            importedHistory++
        }

        // 4. 导入音乐日记
        obj["diaries"]?.jsonArray?.forEach { el ->
            val d = el.jsonObject
            val content = d["content"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val dateKey = d["date_key"]?.jsonPrimitive?.contentOrNull
                ?: SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
            dcDao.upsertDiary(
                DiaryEntryEntity(
                    dateKey = dateKey,
                    linkedTrackId = d["track_id"]?.jsonPrimitive?.contentOrNull,
                    linkedTitle = d["track_title"]?.jsonPrimitive?.contentOrNull,
                    linkedArtist = d["track_artist"]?.jsonPrimitive?.contentOrNull,
                    linkedSource = d["track_source"]?.jsonPrimitive?.contentOrNull,
                    linkedCoverUrl = d["track_cover"]?.jsonPrimitive?.contentOrNull,
                    moodTag = d["mood_tag"]?.jsonPrimitive?.contentOrNull ?: "静谧",
                    content = content,
                    lyricQuote = d["lyric_quote"]?.jsonPrimitive?.contentOrNull,
                    lyricTimestampMs = d["lyric_ms"]?.jsonPrimitive?.longOrNull,
                    updatedAtMillis = d["updated_at"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
                )
            )
            importedDiaries++
        }

        val summary = "导入完成：曲目 $importedTracks 首 · 历史 $importedHistory 条 · 日记 $importedDiaries 篇"
        FieldnoteLogger.i("BACKUP", summary)
        summary
    }.onFailure { FieldnoteLogger.e("BACKUP", "导入 JSON 备份失败", it) }

    fun calculateCacheSizeLabel(): String {
        val bytes = dirSize(context.cacheDir)
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb < 0.1) "${bytes / 1024} KB" else String.format(Locale.US, "%.1f MB", mb)
    }

    fun clearTempCache(): String {
        runCatching {
            context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        }
        FieldnoteLogger.i("SYS", "已清理临时缓存（歌单/账号/日记均已保留）")
        return calculateCacheSizeLabel()
    }

    private fun dirSize(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }
}
