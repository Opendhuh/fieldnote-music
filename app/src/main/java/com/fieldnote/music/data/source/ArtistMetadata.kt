package com.fieldnote.music.data.source

import com.fieldnote.music.domain.model.Artist
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import kotlinx.serialization.json.*

private val tags = Regex("<[^>]*>")
private val musicMid = Regex("[A-Za-z0-9]{1,64}")

internal fun JsonObject.text(vararg keys: String): String =
    keys.firstNotNullOfOrNull { key ->
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }.orEmpty()

internal fun JsonObject.obj(key: String) = this[key] as? JsonObject
internal fun JsonObject.objects(key: String) = (this[key] as? JsonArray)?.filterIsInstance<JsonObject>()

private fun String.imageUrl(): String = when {
    startsWith("//") -> "https:$this"
    startsWith("http://") -> "https:" + removePrefix("http:")
    startsWith("https://") -> this
    else -> ""
}

private fun String.plain() = replace(tags, "").replace("&amp;", "&").trim()

internal fun String.validArtistId(source: SourceType): Boolean = when (source) {
    SourceType.NCM, SourceType.BILI -> (toLongOrNull() ?: 0) > 0 && all { it in '0'..'9' }
    SourceType.QQ -> musicMid.matches(this) && this != "0"
    SourceType.LOCAL -> isNotBlank()
}

internal fun JsonObject.artist(source: SourceType): Artist? {
    val name = text("name", "singerName", "singer_name", "singername", "uname", "author").plain()
    if (name.isEmpty()) return null
    val rawId = when (source) {
        SourceType.QQ -> text("mid", "singerMID", "singerMid", "singer_mid", "singermid")
        SourceType.NCM -> text("id")
        SourceType.BILI -> text("mid")
        SourceType.LOCAL -> return null
    }
    val id = rawId.takeIf { it.validArtistId(source) }.orEmpty()
    val aliases = (this["alias"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        ?.joinToString(" · ").orEmpty()
    val portrait = text("picUrl", "img1v1Url", "singerPic", "singer_pic", "upic", "face").imageUrl()
        .ifBlank {
            if (source == SourceType.QQ && id.isNotEmpty())
                "https://y.gtimg.cn/music/photo_new/T001R300x300M000$id.jpg"
            else ""
        }
    return Artist(
        source, id, name, portrait,
        aliases.ifBlank { text("alias", "trans", "foreign_name", "singerAlias") }.plain(),
        text("briefDesc", "description", "singerDesc", "sign", "usign").plain(),
        text("musicSize", "songNum", "song_num", "videos").toIntOrNull()?.takeIf { it >= 0 }
    )
}

/** Never split the display text. A slash can also be part of an artist's name. */
internal fun JsonObject.credits(source: SourceType): List<Artist> = when (source) {
    SourceType.NCM -> (objects("ar")?.takeIf { it.isNotEmpty() } ?: objects("artists")).orEmpty()
    SourceType.QQ -> objects("singer").orEmpty()
    SourceType.BILI -> listOf(obj("owner") ?: obj("upper") ?: this)
    SourceType.LOCAL -> emptyList()
}.mapNotNull { it.artist(source) }

internal fun JsonObject.qqTrack(quality: String): Track? {
    val mid = text("songmid", "mid").takeIf { it.validArtistId(SourceType.QQ) } ?: return null
    val people = credits(SourceType.QQ)
    val albumMid = text("albummid").ifBlank { obj("album")?.text("mid").orEmpty() }
    return Track(
        id = "QQ:$mid",
        source = SourceType.QQ,
        sourceId = mid,
        title = text("songname", "name", "title").ifBlank { "未知歌曲" },
        artist = people.joinToString(" / ") { it.name }.ifBlank { "未知歌手" },
        coverUrl = if (musicMid.matches(albumMid))
            "https://y.gtimg.cn/music/photo_new/T002R300x300M000$albumMid.jpg" else "",
        durationMs = (text("interval").toLongOrNull() ?: 0L) * 1000L,
        qualityTag = quality,
        artistCredits = people
    )
}

internal fun JsonObject.biliTrack(): Track? {
    val bvid = text("bvid", "bv_id").takeIf { it.matches(Regex("BV[A-Za-z0-9]+")) } ?: return null
    val people = credits(SourceType.BILI)
    val seconds = text("duration", "length").split(":").fold(0L) { time, part ->
        time * 60 + (part.toLongOrNull() ?: 0L)
    }
    return Track(
        id = "BILI:$bvid",
        source = SourceType.BILI,
        sourceId = bvid,
        title = text("title").plain(),
        artist = people.firstOrNull()?.name ?: "UP主",
        coverUrl = text("pic", "cover").imageUrl(),
        durationMs = seconds * 1000L,
        qualityTag = "192K DASH",
        artistCredits = people
    )
}
