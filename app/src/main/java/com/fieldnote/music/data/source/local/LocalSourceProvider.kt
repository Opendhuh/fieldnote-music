package com.fieldnote.music.data.source.local

import com.fieldnote.music.data.local.dao.PlaylistDao
import com.fieldnote.music.domain.model.AccountState
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.domain.model.StreamInfo
import com.fieldnote.music.domain.source.MusicSourceProvider

class LocalSourceProvider(
    private val playlistDao: PlaylistDao
) : MusicSourceProvider {
    override val source: SourceType = SourceType.LOCAL

    override suspend fun checkAuthStatus(): AccountState = AccountState(
        source = SourceType.LOCAL,
        isLoggedIn = true,
        userName = "本地离线曲库",
        cookieKeyHint = ""
    )

    override suspend fun search(keyword: String, page: Int): Result<List<Track>> = runCatching {
        val q = keyword.trim()
        if (q.isBlank()) return@runCatching emptyList()
        playlistDao.searchLocalTracks(q)
            .distinctBy { it.trackId }
            .map { it.toTrack() }
    }

    override suspend fun resolveStream(track: Track): Result<StreamInfo> = runCatching {
        val uri = track.sourceId.trim()
        require(uri.isNotBlank()) { "本地音频路径无效" }
        StreamInfo(
            url = uri,
            headers = emptyMap(),
            bitrateTag = track.qualityTag.ifBlank { "LOCAL" }
        )
    }
}
