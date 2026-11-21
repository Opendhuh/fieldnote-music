package com.fieldnote.music.data.source.local

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import java.io.File

object LocalMusicScanner {

    fun scanMediaStore(context: Context, minDurationMs: Long = 30_000L): List<Track> {
        val result = mutableListOf<Track>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(minDurationMs.toString())
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val displayName = cursor.getString(nameCol).orEmpty()
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast('.').ifBlank { "本地曲目" }
                    val rawArtist = cursor.getString(artistCol).orEmpty()
                    val artist = if (rawArtist.isBlank() || rawArtist.equals("<unknown>", ignoreCase = true)) {
                        "本地音乐"
                    } else rawArtist
                    val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)
                    val albumId = cursor.getLong(albumCol)
                    val mime = cursor.getString(mimeCol).orEmpty()

                    val coverUrl = if (albumId > 0L) {
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        ).toString()
                    } else ""

                    val qualityTag = detectFormatTag(displayName, mime)
                    result.add(
                        Track(
                            id = "LOCAL:$id",
                            source = SourceType.LOCAL,
                            sourceId = uri.toString(),
                            title = title,
                            artist = artist,
                            coverUrl = coverUrl,
                            durationMs = durationMs,
                            qualityTag = qualityTag
                        )
                    )
                }
            }
        }.onFailure {
            FieldnoteLogger.e("LOCAL", "扫描手机本地音频失败", it)
        }
        FieldnoteLogger.i("LOCAL", "MediaStore 扫描完成，发现 ${result.size} 首本地音乐 (>=${minDurationMs / 1000}s)")
        return result
    }

    fun importPickedUris(context: Context, uris: List<Uri>): List<Track> {
        val result = mutableListOf<Track>()
        val coverDir = File(context.filesDir, "local_covers").apply { mkdirs() }

        uris.forEach { uri ->
            runCatching {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }

                var displayName = ""
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) displayName = c.getString(0).orEmpty()
                }
                val mime = context.contentResolver.getType(uri).orEmpty()

                val mmr = MediaMetadataRetriever()
                var title = displayName.substringBeforeLast('.').ifBlank { "本地音频" }
                var artist = "本地音乐"
                var durationMs = 0L
                var coverUrl = ""

                try {
                    mmr.setDataSource(context, uri)
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?.takeIf { it.isNotBlank() }?.let { title = it.trim() }
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?.takeIf { it.isNotBlank() }?.let { artist = it.trim() }
                    durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L

                    val artBytes = mmr.embeddedPicture
                    if (artBytes != null && artBytes.isNotEmpty()) {
                        val artFile = File(coverDir, "cov_${uri.toString().hashCode().toUInt()}.jpg")
                        artFile.writeBytes(artBytes)
                        coverUrl = Uri.fromFile(artFile).toString()
                    }
                } finally {
                    runCatching { mmr.release() }
                }

                val qualityTag = detectFormatTag(displayName, mime)
                val stableId = "LOCAL:URI:${uri.toString().hashCode().toUInt()}"
                result.add(
                    Track(
                        id = stableId,
                        source = SourceType.LOCAL,
                        sourceId = uri.toString(),
                        title = title,
                        artist = artist,
                        coverUrl = coverUrl,
                        durationMs = durationMs,
                        qualityTag = qualityTag
                    )
                )
            }.onFailure {
                FieldnoteLogger.w("LOCAL", "解析本地音频失败: $uri (${it.message})")
            }
        }
        FieldnoteLogger.i("LOCAL", "手动挑选导入完成，解析成功 ${result.size} 首")
        return result
    }

    private fun detectFormatTag(displayName: String, mime: String): String {
        val ext = displayName.substringAfterLast('.', "").uppercase()
        return when {
            ext == "FLAC" || mime.contains("flac", ignoreCase = true) -> "FLAC"
            ext == "WAV" || mime.contains("wav", ignoreCase = true) -> "WAV"
            ext == "ALAC" -> "ALAC"
            ext == "M4A" || ext == "AAC" || mime.contains("mp4", ignoreCase = true) -> "M4A"
            ext == "OGG" || ext == "OPUS" || mime.contains("ogg", ignoreCase = true) -> "OGG"
            ext == "MP3" || mime.contains("mpeg", ignoreCase = true) -> "MP3"
            ext.isNotBlank() && ext.length <= 4 -> ext
            else -> "LOCAL"
        }
    }
}
