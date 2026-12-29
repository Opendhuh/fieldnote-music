package com.fieldnote.music.ui.hex

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.data.local.entity.DiaryEntryEntity
import com.fieldnote.music.ui.calendar.ListeningWindow
import com.fieldnote.music.ui.calendar.WEEK_COUNT
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import java.time.Instant
import java.time.ZoneId

@Composable
internal fun rememberHexMemory(app: FieldnoteApp): HexMemory {
    val scope = rememberCoroutineScope()
    val memory = remember(app, scope) { HexMemory(app, scope) }
    var window by remember { mutableStateOf(ListeningWindow.current()) }
    DisposableEffect(app) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                window = ListeningWindow.current()
            }
        }
        val filter = IntentFilter(Intent.ACTION_DATE_CHANGED).apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { app.unregisterReceiver(receiver) }
    }
    LaunchedEffect(memory, window) { memory.observe(window) }
    return memory
}

// A confirmed mark survives leaving the screen, but navigation and pending
// playback commands remain scoped to the composition that requested them.
private object HexWrites {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun save(app: FieldnoteApp, entry: DiaryEntryEntity) {
        scope.launch {
            val message = try {
                app.database.diaryCalendarDao().insertSlice(entry)
                "切片已记入音乐日记"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "切片保存失败，请重试"
            }
            Toast.makeText(app, message, Toast.LENGTH_SHORT).show()
        }
    }
}

internal class HexMemory(private val app: FieldnoteApp, private val scope: CoroutineScope) {
    private val dao = app.database.diaryCalendarDao()
    private val player = app.playerController
    private var model by mutableStateOf(hexMemoryData(ListeningWindow.current(), emptyList(), emptyList()))
    val json: String get() = model.json
    var lastMove by mutableStateOf<com.fieldnote.music.player.QueueEdit?>(null)
    private var pending: Job? = null

    private fun notice(message: String) = Toast.makeText(app, message, Toast.LENGTH_SHORT).show()

    suspend fun observe(window: ListeningWindow) {
        val start = window.today.minusDays(WEEK_COUNT - 1L).atStartOfDay(window.zone).toInstant()
        try {
            combine(
                dao.observeCalendarPlays(start.toEpochMilli(), window.endExclusiveMillis),
                dao.observeRecentSlices(),
                dao.observeHexRecent()
            ) { plays, notes, recent -> hexMemoryData(window, plays, notes, recent) }
                .flowOn(Dispatchers.Default)
                .collect { model = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            notice("听歌记录暂时无法读取")
        }
    }

    fun bookmark(trackId: String, positionMs: Long) {
        val entry = hexBookmark(player.state.value, trackId, positionMs, Instant.now(), ZoneId.systemDefault())
            ?: return notice("当前歌曲已变化或尚未就绪，请重新标记")
        HexWrites.save(app, entry)
    }

    fun recall(key: String) {
        val cue = model.cues[key] ?: return notice("这条记录已更新，请重新选择")
        recall(cue, key)
    }

    fun recall(cue: HexCue, key: String? = null) {
        pending?.cancel()
        val expected = player.selectionRevision
        pending = scope.launch {
            try {
                replay(key, cue, expected)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notice("暂时无法回听，请稍后重试")
            }
        }
    }

    private suspend fun replay(key: String?, cue: HexCue, expected: Long) {
        val initial = player.state.value
        if (expected != player.selectionRevision) return
        val alreadySelected = initial.currentTrack?.id == cue.trackId && initial.errorMessage == null
        if (!alreadySelected) {
            val existing = initial.entries.firstOrNull { it.track.id == cue.trackId }
            if (existing != null) {
                player.playEntry(existing.id)
            } else {
                val track = dao.replayTrack(cue.trackId)?.playable()
                if (expected != player.selectionRevision || (key != null && model.cues[key] != cue)) return
                if (track == null) return notice("找不到关联的音源，请先播放这首歌")
                player.playTrack(track)
            }
        }
        val target = HexSelection(player.selectionRevision, player.state.value.order.current?.id, cue.trackId)
        val ready = withTimeoutOrNull(45_000L) {
            player.state.first { !it.isLoading || !target.matches(it, player.selectionRevision) }
        } ?: return notice("歌曲加载超时，请重新选择切片")
        if (!target.matches(player.state.value, player.selectionRevision)) return
        if (!ready.canSeek) return notice("关联歌曲暂时无法播放")
        if (cue.positionMs > 0 || alreadySelected) player.seekTo(cue.positionMs)
        // A new selection has already invoked Media3 play(). Its listener can
        // still report false during preparation, so never toggle that selection.
        if (alreadySelected && !initial.isLoading && !ready.isPlaying) player.togglePlayPause()
    }
}
