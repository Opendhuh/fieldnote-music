package com.fieldnote.music.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.fieldnote.music.core.log.FieldnoteLogger
import com.fieldnote.music.data.local.dao.DiaryCalendarDao
import com.fieldnote.music.data.local.entity.PlayHistoryEntity
import com.fieldnote.music.data.source.LyricLine
import com.fieldnote.music.data.source.LyricRepository
import com.fieldnote.music.domain.model.LoopMode
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.StreamInfo
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.domain.source.MusicSourceProvider
import com.fieldnote.music.widget.FieldnoteWidgetProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.*

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val order: PlaybackQueue = PlaybackQueue(),
    val loopMode: LoopMode = LoopMode.LIST,
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val lyrics: List<LyricLine> = emptyList(),
    val errorMessage: String? = null
) {
    val entries get() = order.entries
    val currentIndex get() = order.currentIndex
    val queue get() = order.tracks
    // The controller still holds the old MediaItem until resolution of the new stream completes.
    val canSeek get() = currentTrack != null && !isLoading && errorMessage == null

    fun currentLyricLine(): LyricLine? {
        if (lyrics.isEmpty()) return null
        return lyrics.lastOrNull { it.timeMs <= positionMs + 300L } ?: lyrics.firstOrNull()
    }
}

class PlayerController(
    private val appContext: Context,
    private val providers: Map<SourceType, MusicSourceProvider>,
    private val historyDao: DiaryCalendarDao,
    private val lyricRepository: LyricRepository,
    private val isAutoFallbackEnabled: () -> Boolean = { true }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var mediaController: MediaController? = null
    private var selectionJob: Job? = null
    var selectionRevision: Long = 0
        private set
    private var lastWidgetPushMs: Long = 0L
    private val preResolvedCache = java.util.concurrent.ConcurrentHashMap<String, Pair<StreamInfo, Long>>()
    private val nextSelection = NextSelection()
    private var prefetchJob: Job? = null
    private var prefetchId: Long? = null

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    init {
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            runCatching {
                mediaController = future.get().also { controller ->
                    controller.addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            _state.value = _state.value.copy(isPlaying = isPlaying)
                            pushWidgetUpdate(force = true)
                        }

                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_ENDED) {
                                handleTrackEnded()
                            }
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            val msg = "播放异常 (${error.errorCodeName})"
                            FieldnoteLogger.e("PLAYER", msg, error)
                            _state.value = _state.value.copy(
                                isLoading = false,
                                isPlaying = false,
                                errorMessage = msg
                            )
                            pushWidgetUpdate(force = true)
                        }
                    })
                    startProgressTicker()
                    FieldnoteLogger.i("PLAYER", "Media3 Controller 已就绪")
                }
            }.onFailure {
                FieldnoteLogger.e("PLAYER", "MediaController 初始化失败", it)
            }
        }, ContextCompat.getMainExecutor(appContext))
    }

    fun playFromQueue(tracks: List<Track>, startIndex: Int) {
        if (startIndex !in tracks.indices) return
        start(PlaybackQueue.start(tracks, startIndex))
    }

    fun playPulse(tracks: List<Track>) {
        if (tracks.isNotEmpty()) start(PlaybackQueue.start(tracks, 0, pulse = true))
    }

    fun playTrack(track: Track) = start(_state.value.order.playNow(track))

    fun playEntry(id: Long) {
        val order = _state.value.order
        if (order.index(id) >= 0) start(order.select(id))
    }

    private fun start(order: PlaybackQueue) {
        val track = order.current?.track ?: return
        if (track.source !in providers) return
        stopPrefetch()
        selectionRevision++
        selectionJob?.cancel()
        _state.value = _state.value.copy(
            order = order, currentTrack = track, isLoading = true, errorMessage = null,
            positionMs = 0L, durationMs = track.durationMs, lyrics = emptyList()
        )
        mediaController?.pause()
        pushWidgetUpdate(force = true)
        selectionJob = scope.launch {
            // 异步拉取同步歌词
            launch(Dispatchers.IO) {
                val loaded = lyricRepository.fetchLyrics(track)
                withContext(Dispatchers.Main) {
                    if (_state.value.currentTrack?.id == track.id) {
                        _state.value = _state.value.copy(lyrics = loaded)
                    }
                }
            }

            // 优先命中熄屏前 25 秒预解析缓存（有效期内 10 分钟），否则带重试解析 + B站换源兜底
            val cached = preResolvedCache.remove(track.id)
            val result: Result<StreamInfo> = if (cached != null && System.currentTimeMillis() - cached.second < 600_000L) {
                FieldnoteLogger.i("PLAYER", "命中预解析缓存，零延迟切歌: ${track.title}")
                Result.success(cached.first)
            } else {
                resolveWithRetryAndFallback(track)
            }

            ensureActive()
            result.onSuccess { stream ->
                HeaderRegistry.register(stream.url, stream.headers)
                val item = MediaItem.Builder()
                    .setUri(stream.url)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(track.title)
                            .setArtist(track.artist)
                            .setArtworkUri(Uri.parse(track.coverUrl))
                            .build()
                    )
                    .build()

                mediaController?.apply {
                    setMediaItem(item)
                    prepare()
                    play()
                }
                _state.value = _state.value.copy(
                    currentTrack = track.copy(qualityTag = stream.bitrateTag),
                    isLoading = false,
                    durationMs = track.durationMs
                )
                FieldnoteLogger.i("PLAYER", "开始播放: ${track.title} [${stream.bitrateTag}]")
                recordHistory(track)
                pushWidgetUpdate(force = true)
            }.onFailure { err ->
                val msg = err.message ?: "音源解析失败"
                FieldnoteLogger.e("PLAYER", "播放失败: ${track.title}", err)
                _state.value = _state.value.copy(
                    isLoading = false,
                    errorMessage = msg
                )
                pushWidgetUpdate(force = true)
            }
        }
    }

    // Only the upcoming order changes here. Never cancel selectionJob or touch Media3, lyrics or history.
    fun enqueue(track: Track, next: Boolean, existing: Long? = null): QueueEdit? =
        commitEdit(_state.value.order.enqueue(track, next, existing))

    fun moveEntry(id: Long, target: Long): QueueEdit? = commitEdit(_state.value.order.move(id, target))

    private fun commitEdit(order: PlaybackQueue): QueueEdit? {
        val state = _state.value
        if (order == state.order) return null
        selectionRevision++
        _state.value = state.copy(order = order)
        updatePrefetch()
        return QueueEdit(state.order, selectionRevision)
    }

    fun undo(edit: QueueEdit): Boolean {
        val restored = edit.restore(_state.value, selectionRevision) ?: return false
        selectionRevision++
        _state.value = restored
        updatePrefetch()
        return true
    }

    private fun stopPrefetch() {
        prefetchJob?.cancel()
        prefetchJob = null
        prefetchId = null
    }

    private fun updatePrefetch() {
        val state = _state.value
        if (state.isLoading || state.currentTrack == null || state.loopMode == LoopMode.SINGLE) {
            stopPrefetch()
            return
        }
        if (prefetchId != null &&
            state.entries.getOrNull(nextSelection.peek(state.order, state.loopMode))?.id != prefetchId
        ) stopPrefetch()
        maybePreResolveNext(state.positionMs, state.durationMs)
    }

    private suspend fun resolveWithRetryAndFallback(track: Track): Result<StreamInfo> {
        val provider = providers[track.source] ?: return Result.failure(Exception("未知音源"))
        var result: Result<StreamInfo> = Result.failure(Exception("未解析"))
        // 遇到后台断网/DNS 瞬断时，自动延迟重试最多 2 次
        for (attempt in 1..3) {
            result = withContext(Dispatchers.IO) { provider.resolveStream(track) }
            if (result.isSuccess) break
            val err = result.exceptionOrNull()
            val isNetworkErr = err is java.net.UnknownHostException || err is java.io.IOException
            if (isNetworkErr && attempt < 3) {
                FieldnoteLogger.i("PLAYER", "网络/DNS 瞬断，1.5s 后第 ${attempt + 1} 次重试: ${track.title}")
                delay(1_500L)
            } else {
                break
            }
        }

        if (result.isFailure && track.source != SourceType.BILI && track.source != SourceType.LOCAL && isAutoFallbackEnabled()) {
            val biliProvider = providers[SourceType.BILI]
            if (biliProvider != null) {
                FieldnoteLogger.i("PLAYER", "${track.source.tag} 受限，自动尝试 B 站换源: ${track.title}")
                val fallback = withContext(Dispatchers.IO) {
                    val keyword = "${track.title} ${track.artist}".trim()
                    val candidates = biliProvider.search(keyword).getOrDefault(emptyList())
                    val best = candidates.firstOrNull()
                    if (best != null) {
                        biliProvider.resolveStream(best).map { info ->
                            info.copy(bitrateTag = "BILI 换源")
                        }
                    } else {
                        Result.failure(Exception("B站未找到可替换音源"))
                    }
                }
                if (fallback.isSuccess) {
                    result = fallback
                }
            }
        }
        return result
    }

    private fun maybePreResolveNext(posMs: Long, durMs: Long) {
        if (durMs <= 30_000L || durMs - posMs > 25_000L) return
        val s = _state.value
        if (s.isLoading || s.currentIndex < 0 || s.entries.size <= 1 || s.loopMode == LoopMode.SINGLE) return
        val entry = s.entries.getOrNull(nextSelection.peek(s.order, s.loopMode)) ?: return
        val nextTrack = entry.track
        if (prefetchId == entry.id) return
        stopPrefetch()
        val cached = preResolvedCache[nextTrack.id]
        if (cached != null && System.currentTimeMillis() - cached.second < 600_000L) return
        prefetchId = entry.id
        prefetchJob = scope.launch {
            val res = resolveWithRetryAndFallback(nextTrack)
            ensureActive()
            res.onSuccess { info ->
                preResolvedCache[nextTrack.id] = info to System.currentTimeMillis()
                FieldnoteLogger.i("PLAYER", "已提前预解析下一首: ${nextTrack.title}")
            }
        }
    }

    private fun handleTrackEnded() {
        val s = _state.value
        // An old item can finish while a manual skip is resolving the new stream.
        if (s.isLoading || s.errorMessage != null) return
        if (s.loopMode == LoopMode.SINGLE) {
            seekTo(0L)
            mediaController?.play()
        } else {
            playNext()
        }
    }

    fun playNext() {
        val s = _state.value
        val next = nextSelection.peek(s.order, s.loopMode)
        s.entries.getOrNull(next)?.let { playEntry(it.id) }
    }

    fun playPrevious() {
        val s = _state.value
        if (s.entries.isEmpty()) return
        if (s.positionMs > 4_000L) {
            seekTo(0L)
            return
        }
        val prevIndex = if (s.currentIndex <= 0) s.entries.lastIndex else s.currentIndex - 1
        playEntry(s.entries[prevIndex].id)
    }

    fun cycleLoopMode() {
        val next = when (_state.value.loopMode) {
            LoopMode.LIST -> LoopMode.SINGLE
            LoopMode.SINGLE -> LoopMode.SHUFFLE
            LoopMode.SHUFFLE -> LoopMode.LIST
        }
        _state.value = _state.value.copy(loopMode = next)
        updatePrefetch()
        FieldnoteLogger.i("PLAYER", "循环模式切换为: ${next.label}")
        pushWidgetUpdate(force = true)
    }

    private fun recordHistory(track: Track) {
        scope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val cal = Calendar.getInstance().apply { timeInMillis = now }
            val dateKey = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(now))
            historyDao.insertHistory(
                PlayHistoryEntity(
                    trackId = track.id,
                    source = track.source.tag,
                    sourceId = track.sourceId,
                    title = track.title,
                    artist = track.artist,
                    coverUrl = track.coverUrl,
                    durationMs = track.durationMs,
                    playedAtMillis = now,
                    dateKey = dateKey,
                    hourOfDay = cal.get(Calendar.HOUR_OF_DAY)
                )
            )
        }
    }

    fun togglePlayPause() {
        val state = _state.value
        if (state.isLoading) return
        if (state.currentTrack == null && state.entries.isNotEmpty()) return playNext()
        if (state.errorMessage != null) state.order.current?.let { return playEntry(it.id) }
        mediaController?.let { if (it.isPlaying) it.pause() else it.play() }
        pushWidgetUpdate(force = true)
    }

    fun seekTo(ms: Long) {
        val state = _state.value
        if (!state.canSeek) return
        val position = ms.coerceIn(0L, state.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE)
        mediaController?.seekTo(position)
        _state.value = _state.value.copy(positionMs = position)
        pushWidgetUpdate(force = true)
    }

    fun fastForward15s() {
        val next = (_state.value.positionMs + 15_000L).coerceAtMost(_state.value.durationMs.coerceAtLeast(1L))
        seekTo(next)
    }

    fun pushWidgetUpdate(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force) {
            val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && !pm.isInteractive) return
            if (now - lastWidgetPushMs < 1_000L) return
        }
        lastWidgetPushMs = now
        runCatching {
            FieldnoteWidgetProvider.updateAllWidgets(appContext, _state.value)
        }.onFailure {
            FieldnoteLogger.e("WIDGET", "刷新桌面组件失败", it)
        }
    }

    private fun startProgressTicker() {
        scope.launch {
            while (isActive) {
                mediaController?.let { c ->
                    if (c.isPlaying && !_state.value.isLoading) {
                        val pos = c.currentPosition.coerceAtLeast(0L)
                        val dur = c.duration.takeIf { it > 0 } ?: _state.value.durationMs
                        _state.value = _state.value.copy(
                            positionMs = pos,
                            durationMs = dur
                        )
                        maybePreResolveNext(pos, dur)
                        pushWidgetUpdate(force = false)
                    }
                }
                delay(100)
            }
        }
    }
}
