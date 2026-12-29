package com.fieldnote.music.ui.hex

import androidx.compose.runtime.*
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.data.local.entity.PlaylistEntity
import com.fieldnote.music.domain.model.LoopMode
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackQueue
import com.fieldnote.music.player.PlaybackUiState
import com.fieldnote.music.player.PlayerController
import com.fieldnote.music.player.QueueEdit
import com.fieldnote.music.player.QueueEntry
import com.fieldnote.music.player.QueueKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal val hexPlayerRoutes = setOf(
    "PLAYER", "LYRICS", "QUEUE", "MENU", "ADD", "CALENDAR", "DIARY", "NOTES", "NOTE", "DELETE_NOTE"
)

@Composable
internal fun HexPanel.PlayerPage() {
    when (route) {
        "PLAYER", "LYRICS" -> PlaybackPage()
        "QUEUE" -> DirectoryPage()
        "MENU" -> TrackPage()
        "ADD" -> AddPage()
        else -> CalendarPage()
    }
}

/** The clock and active lyric are animated locally, never resend the whole list per tick. */
@Composable
private fun HexPanel.playbackSnapshot(): PlaybackUiState {
    val flow = app.playerController.state
    val frozen = remember { mutableStateOf(flow.value.copy(positionMs = 0)) }
    LaunchedEffect(flow, top) {
        if (top) flow.map { it.copy(positionMs = 0) }.distinctUntilChanged().collect { frozen.value = it }
    }
    return frozen.value
}

@Composable
private fun HexPanel.PlaybackPage() {
    val player = app.playerController
    val state = playbackSnapshot()
    val track = state.currentTrack
    val id = state.order.current?.id
    if (track == null || id == null) {
        page("等待播放", "STANDBY") {
            row("打开曲库", "选择歌曲") { push("LIBRARY") }
            if (state.entries.isNotEmpty()) row("播放目录", end = "${state.entries.size}") { push("QUEUE") }
        }
        return
    }
    val liked = track.id in favorites
    val lines = route == "LYRICS"
    page(if (lines) "同步歌词" else "正在播放", "${track.source.tag}  /  ${track.qualityTag}", id.toString()) {
        row(track.title, track.artist, if (liked) "♥" else "♡", liked) { favorite(track) }
        seek(id)
        actions {
            key("上一首") { player.playPrevious() }
            key(when {
                state.isLoading -> "载入中"
                state.errorMessage != null -> "重试"
                state.isPlaying -> "暂停"
                else -> "播放"
            }, true) { player.togglePlayPause() }
            key("下一首") { player.playNext() }
        }
        if (lines) {
            if (state.lyrics.isEmpty()) text(if (state.isLoading) "正在载入…" else "此曲目暂无同步歌词")
            for (line in state.lyrics) {
                lyric(line.text, timeMs = line.timeMs) {
                    val live = player.state.value
                    if (live.order.current?.id == id && live.canSeek) player.seekTo(line.timeMs)
                }
            }
        } else {
            actions {
                key(state.loopMode.label) { player.cycleLoopMode() }
                key("歌词", true) { push("LYRICS") }
                key("+15 S") { if (player.state.value.order.current?.id == id) player.fastForward15s() }
            }
            row("歌曲操作", "插播 · 收藏 · 加入歌单", "⋯") { push("MENU", state.order.current) }
            row(track.artist, "歌手详情", "↗") { push("ARTIST", track) }
            row("播放目录", end = "${state.currentIndex + 1} / ${state.entries.size}") { push("QUEUE") }
            row("桌搭模式", "时钟与屏幕", "↗") { push("DESK") }
        }
    }
}

internal fun queueBadge(index: Int, kind: QueueKind): String {
    val number = (index + 1).toString().padStart(2, '0')
    return when (kind) {
        QueueKind.NORMAL -> number
        QueueKind.PULSE -> "$number 心动"
        QueueKind.NEXT -> "$number 插播"
        QueueKind.TAIL -> "$number 队尾"
    }
}

@Composable
private fun HexPanel.DirectoryPage() {
    val state = playbackSnapshot()
    val player = app.playerController
    val selected = state.order.current
    val range = rememberHexRange(state.entries.size, state.order.sessionId, state.currentIndex)
    val move = memory.lastMove
    if (move != null && player.selectionRevision != move.revision) {
        LaunchedEffect(move) { if (move === memory.lastMove) memory.lastMove = null }
    }
    page("播放目录", "${state.entries.size}  TRACKS", "${state.order.sessionId}:${range.number}") {
        actions {
            key("插歌", true) { push("LIBRARY", true) }
            key("加到队尾") { push("LIBRARY", false) }
            if (state.entries.isNotEmpty()) key(if (selected == null) "开始播放" else "下一首") { player.playNext() }
        }
        when {
            state.entries.isEmpty() -> text("队列为空，从曲库或搜索挑选歌曲。")
            state.entries.size > 1 -> section("长按拖动排序  /  ⋯ 歌曲操作")
        }
        if (move != null && player.selectionRevision == move.revision) {
            row("已调整播放顺序", end = "撤销") {
                toast(if (player.undo(move)) "已撤销" else "播放队列已变化")
                memory.lastMove = null
            }
        }
        range.controls(this)
        for (index in range.indices) {
            val entry = state.entries[index]
            queueSong(
                entry.track, entry.id, entry.id == selected?.id,
                onMenu = { push("MENU", entry) }, badge = queueBadge(index, entry.kind)
            ) {
                val live = player.state.value
                if (live.order.current?.id != entry.id) player.playEntry(entry.id)
                else if (!live.isLoading && !live.isPlaying) player.togglePlayPause()
            }
        }
        range.controls(this)
    }
}

/** Pin an occurrence, not a title. Even equal songs can coexist in one queue. */
internal data class HexTrackTarget(val track: Track, val entry: Long?) {
    fun stale(order: PlaybackQueue) = entry != null && order.index(entry) < 0

    companion object {
        fun capture(value: Any?, order: PlaybackQueue): HexTrackTarget? = when (value) {
            is QueueEntry -> HexTrackTarget(value.track, value.id)
            is Track -> HexTrackTarget(value, order.current?.takeIf {
                it.track.id == value.id && it.track.source == value.source
            }?.id)
            else -> order.current?.let { HexTrackTarget(it.track, it.id) }
        }
    }
}

@Composable
private fun HexPanel.TrackPage() {
    val player = app.playerController
    val state = playbackSnapshot()
    val target = remember { HexTrackTarget.capture(arg, state.order) }
    if (target == null || target.stale(state.order)) {
        page("歌曲操作", "TRACK") { text("队列已更新，请返回重新选择。") }
        return
    }
    val track = target.track
    val active = target.entry != null && target.entry == state.order.current?.id
    val liked = track.id in favorites
    var edit by remember { mutableStateOf<QueueEdit?>(null) }

    fun insert(next: Boolean) {
        val live = player.state.value
        if (target.stale(live.order) || live.order.current?.id != state.order.current?.id) {
            toast("播放队列已变化，请重新选择")
        } else if (active) {
            push("LIBRARY", next)
        } else {
            val changed = player.enqueue(track, next, target.entry)
            if (changed != null) edit = changed
            toast(queueNotice(changed, player.state.value, next))
        }
    }

    page("歌曲操作", "${track.source.tag}  /  ${formatMillis(track.durationMs)}") {
        row(track.title, track.artist, "歌手") { push("ARTIST", track) }
        actions {
            key(if (!active) "立即播放" else if (state.isPlaying) "暂停" else "继续播放", true) {
                val live = player.state.value
                when {
                    target.stale(live.order) -> toast("队列已更新")
                    target.entry == null -> player.playTrack(track)
                    target.entry == live.order.current?.id -> if (!live.isLoading) player.togglePlayPause()
                    else -> player.playEntry(target.entry)
                }
            }
            key("播放目录") { push("QUEUE") }
        }
        val hint = when {
            active -> "选歌"
            target.entry != null -> "移动此项"
            else -> "+"
        }
        row("下一首播放", end = hint) { insert(true) }
        row("加入播放队尾", end = hint) { insert(false) }
        if (target.entry != null && state.entries.size > 1) {
            // Drag within this page. A numerical target also works across large queue pages.
            input("移动到第几首（1–${state.entries.size}）", submit = "移动") { raw ->
                val index = raw.trim().toIntOrNull()?.takeIf { it in 1..state.entries.size }
                when {
                    index == null -> toast("请输入有效的曲目序号")
                    player.state.value.order !== state.order -> toast("播放队列已变化，请重新选择")
                    else -> {
                        val moved = player.moveEntry(target.entry, state.entries[index - 1].id)
                        if (moved != null) edit = moved
                        toast(if (moved == null) "播放顺序没有变化" else "已移动到第 $index 首")
                    }
                }
            }
        }
        edit?.let { pending ->
            row("撤销本次调整", end = "↶") {
                toast(if (player.undo(pending)) "已撤销" else "播放队列已变化")
                edit = null
            }
        }
        row(if (liked) "取消喜欢" else "添加到我喜欢", end = if (liked) "♥" else "♡", active = liked) { favorite(track) }
        row("加入歌单", end = "+") { push("ADD", track) }
    }
}

private fun queueNotice(edit: QueueEdit?, state: PlaybackUiState, next: Boolean): String {
    if (edit == null) return "播放顺序没有变化"
    if (state.currentTrack == null) return "已加入队列，点「开始播放」收听"
    if (!next) return "已加入播放队尾"
    if (state.loopMode == LoopMode.SINGLE) return "已排队，单曲循环时请手动切歌"
    val n = state.entries.asSequence().drop(state.currentIndex + 1).takeWhile { it.kind == QueueKind.NEXT }.count()
    return if (n == 1) "下一首播放" else "插播第 $n 首"
}

/** Picker-mode library rows append without replacing playback or advancing a cursor. */
internal class HexQueuePicker(
    val next: Boolean,
    private val player: PlayerController,
    private val feedback: (String) -> Unit,
    val showQueue: () -> Unit
) {
    var count by mutableIntStateOf(0)
        private set
    private var pending by mutableStateOf<QueueEdit?>(null)
    val canUndo get() = pending != null

    fun add(track: Track) {
        val edit = player.enqueue(track, next)
        if (edit != null) {
            pending = edit
            count++
        }
        feedback(queueNotice(edit, player.state.value, next))
    }

    fun undo() {
        val edit = pending ?: return
        if (player.undo(edit)) {
            count--
            feedback("已撤销")
        } else feedback("播放队列已变化")
        pending = null
    }
}

@Composable
internal fun HexPanel.rememberQueuePicker(next: Boolean?): HexQueuePicker? {
    val panel = rememberUpdatedState(this)
    return remember(next) {
        next?.let {
            HexQueuePicker(it, app.playerController, { message -> panel.value.toast(message) }) {
                panel.value.push("QUEUE")
            }
        }
    }
}

internal fun HexRows.pickerHeader(picker: HexQueuePicker?) {
    if (picker == null) return
    section(if (picker.next) "连续点选插播" else "连续点选加入队尾")
    actions {
        key(if (picker.count == 0) "播放目录" else "队列 +${picker.count}", true, picker.showQueue)
        if (picker.canUndo) key("撤销") { picker.undo() }
    }
}

@Composable
private fun HexPanel.AddPage() {
    val track = arg as? Track
    val store = remember { HexPlaylistStore(app.database) }
    val range = rememberHexRange(playlists.size)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val panel = rememberUpdatedState(this)
    fun add(id: Long?, name: String) {
        val song = track ?: return
        if (busy) return
        busy = true
        scope.launch {
            try {
                val added = if (id == null) {
                    store.create(PlaylistEntity(name = name), listOf(song))
                    true
                } else store.add(id, song)
                panel.value.toast(if (added) "已加入《$name》" else "该歌曲已在歌单中")
                if (panel.value.top) panel.value.back()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                panel.value.toast("写入失败，请检查歌单后重试")
            } finally {
                busy = false
            }
        }
    }
    page("加入歌单", "ADD TRACK", range.number.toString()) {
        if (track == null) text("请重新选择歌曲")
        else {
            section(track.title)
            input("新歌单名称", submit = "新建并加入") {
                val name = it.trim()
                if (name.isBlank()) toast("请填写歌单名称")
                else add(null, name)
            }
            section(if (busy) "写入中…" else "现有歌单")
            range.controls(this)
            for (i in range.indices) {
                val list = playlists[i]
                row(list.name, end = "${list.trackCount} 首") { add(list.id, list.name) }
            }
            range.controls(this)
        }
    }
}
