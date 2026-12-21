package com.fieldnote.music.domain.model

import kotlinx.serialization.Serializable

enum class SourceType(val tag: String, val displayName: String) {
    BILI("BILI", "Bilibili 音频"),
    NCM("NCM", "网易云音乐"),
    QQ("QQ", "QQ 音乐"),
    LOCAL("LOCAL", "本地音乐")
}

enum class LoopMode(val label: String) {
    LIST("列表循环"),
    SINGLE("单曲循环"),
    SHUFFLE("随机播放")
}

@Serializable
data class Track(
    val id: String,
    val source: SourceType,
    val sourceId: String,
    val title: String,
    val artist: String,
    val coverUrl: String,
    val durationMs: Long,
    val qualityTag: String = "192K DASH",
    // Older Room rows and daily snapshots still carry the original display string.
    val artistCredits: List<Artist> = emptyList()
)

data class StreamInfo(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val bitrateTag: String = "192K"
)

data class AccountState(
    val source: SourceType,
    val isLoggedIn: Boolean,
    val userName: String? = null,
    val cookieKeyHint: String
)
