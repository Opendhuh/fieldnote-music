package com.fieldnote.music.domain.source

import com.fieldnote.music.domain.model.AccountState
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.StreamInfo
import com.fieldnote.music.domain.model.Track

interface MusicSourceProvider {
    val source: SourceType
    suspend fun checkAuthStatus(): AccountState
    suspend fun search(keyword: String, page: Int = 1): Result<List<Track>>
    suspend fun resolveStream(track: Track): Result<StreamInfo>
}
