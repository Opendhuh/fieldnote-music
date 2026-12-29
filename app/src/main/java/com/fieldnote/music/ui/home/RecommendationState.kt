package com.fieldnote.music.ui.home

import android.database.sqlite.SQLiteException
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.data.source.NcmDailyCache
import com.fieldnote.music.data.source.ncmSessionKey
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

/** Owned by the activity composition, not by a recycled card in the lazy list. */
internal class RecommendationState(
    private val app: FieldnoteApp,
    private val scope: CoroutineScope,
    private val onLoginRequired: () -> Unit,
    private val onOpenQueue: () -> Unit
) {
    private val cache = NcmDailyCache(app.noBackupFilesDir)
    private val player = app.playerController
    private val importer = app.playlistImporter
    private var session by mutableStateOf<String?>(null)
    val hasSession: Boolean get() = session != null
    private var restore: Job? = null
    private var request: Job? = null

    var date by mutableStateOf(LocalDate.now())
        private set
    var daily by mutableStateOf<List<Track>?>(null)
        private set
    var showDaily by mutableStateOf(false)
        private set
    var dailyLoading by mutableStateOf(false)
        private set
    var pulseLoading by mutableStateOf(false)
        private set
    private var pulseSession by mutableStateOf<Pair<Long, Int>?>(null)

    fun pulseCount(sessionId: Long): Int? = pulseSession?.takeIf { it.first == sessionId }?.second

    fun syncSessionAndDay() {
        val today = LocalDate.now()
        val key = ncmSessionKey(app.cookieVault.getCookie(SourceType.NCM))
        if (session == key && date == today) return
        if (session != key) pulseSession = null
        cancelPending()
        restore?.cancel()
        date = today
        session = key
        daily = null
        showDaily = false
        if (key != null) {
            restore = scope.launch {
                daily = withContext(Dispatchers.IO) { cache.read(key, today) }
            }
        }
    }

    fun cancelPending() {
        request?.cancel()
        request = null
        dailyLoading = false
        pulseLoading = false
    }

    // A flipped panel may outlive a newer request on another face. Its back
    // action may cancel only work that it started, never the newer operation.
    fun panelRequest() = RecommendationRequest({ request }, ::cancelPending)

    fun closeDaily() {
        cancelPending()
        showDaily = false
    }

    fun openDaily(refresh: Boolean = false) {
        syncSessionAndDay()
        val key = session ?: return requireLogin()
        if (dailyLoading) return
        cancelPending()
        if (!refresh && daily != null) {
            showDaily = true
            return
        }
        val today = date
        dailyLoading = true
        request = scope.launch {
            try {
                restore?.join()
                if (!refresh && daily != null) {
                    showDaily = true
                    return@launch
                }
                val response = importer.fetchNcmDailyRecommend()
                ensureActive()
                if (today != LocalDate.now()) {
                    syncSessionAndDay()
                    toast("日期已切换，请重新获取日推")
                    return@launch
                }
                val result = response.getOrElse { return@launch reportFailure("日推", it) }
                try {
                    withContext(Dispatchers.IO) { cache.write(key, today, result.tracks) }
                } catch (_: IOException) {
                    toast("日推已获取，本次未能保存到本机")
                }
                daily = result.tracks
                showDaily = true
            } finally {
                if (isActive) dailyLoading = false
            }
        }
    }

    fun startPulse() {
        syncSessionAndDay()
        if (session == null) return requireLogin()
        if (pulseLoading) return
        cancelPending()
        val revision = player.selectionRevision
        val current = player.state.value.currentTrack?.takeIf { it.source == SourceType.NCM }
        pulseLoading = true
        request = scope.launch {
            try {
                val favorites = if (current == null) localNcmFavorites() else emptyList()
                val response = importer.fetchNcmPulse(current?.sourceId, favorites)
                ensureActive()
                // A newer explicit song/queue selection wins over a slow recommendation.
                if (revision != player.selectionRevision) return@launch
                val result = response.getOrElse { return@launch reportFailure("心动", it) }
                player.playPulse(result.tracks)
                pulseSession = player.state.value.order.sessionId to result.tracks.size
                onOpenQueue()
            } finally {
                if (isActive) pulseLoading = false
            }
        }
    }

    private suspend fun localNcmFavorites(): List<String> {
        return try {
            val dao = app.database.playlistDao()
            val favorites = dao.getFavoritesPlaylist() ?: return emptyList()
            dao.getTracksByPlaylistOnce(favorites.id)
                .filter { it.source == SourceType.NCM.tag }
                .map { it.sourceId }
        } catch (_: SQLiteException) {
            // Local favorites are optional. The account's liked songs remain available.
            emptyList()
        }
    }

    private fun reportFailure(feature: String, error: Throwable) {
        // Only a missing local session at the time of a tap may navigate to Accounts.
        // An individual endpoint can reject a session that still works for daily songs.
        FieldnoteLogger.w("NCM", "$feature 获取失败 ${error.javaClass.simpleName}，保留当前页面和播放队列")
        toast(error.message ?: "网易云暂时不可用，请稍后重试")
    }

    private fun requireLogin() {
        FieldnoteLogger.w("NCM", "本机未保存可用的网易云登录凭证，打开账号页")
        closeDaily()
        toast("请先在「账号」页登录网易云音乐")
        onLoginRequired()
    }

    private fun toast(message: String) = Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
}

internal class RecommendationRequest(
    private val current: () -> Job?,
    private val cancel: () -> Unit
) {
    private var owned: Job? = null

    fun start(action: () -> Unit) {
        val before = current()
        action()
        val after = current()
        // A tap on a busy button is a no-op, not a transfer of ownership.
        if (before !== after) owned = after
    }

    fun close() {
        if (owned != null && current() === owned) cancel()
        owned = null
    }
}
