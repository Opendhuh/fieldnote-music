package com.fieldnote.music.ui.hex

import androidx.compose.runtime.*
import com.fieldnote.music.domain.model.Artist
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackQueue
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.format.DateTimeFormatter

internal val hexLibraryRoutes = setOf(
    "LIBRARY", "DAILY", "PULSE", "FAVORITES", "LOCAL", "SEARCH", "ARTIST", "PLAYLIST",
    "LIST_NEW", "LIST_IMPORT", "LIST_LOCAL", "LIST_DELETE", "LIST_EDIT"
)

// A selection opened from the insertion picker must not replace the playing queue,
// even after going through an artist profile or a search result.
private data class PickFrom(val target: Any?, val next: Boolean)
internal fun HexPanel.browse(route: String, target: Any?, next: Boolean?) {
    push(route, if (next == null) target else PickFrom(target, next))
}

@Composable
internal fun HexPanel.LibraryPage() {
    val pick = arg as? PickFrom
    val next = pick?.next ?: arg as? Boolean
    val target = if (pick == null) arg else pick.target
    when (route) {
        "LIBRARY" -> Collections(next)
        "DAILY", "PULSE" -> Recommendations(next)
        "SEARCH" -> SearchMusic(target, next)
        "ARTIST" -> {
            val person = target as? Artist
            val track = remember { target as? Track ?: app.playerController.state.value.currentTrack }
            ArtistInfo(person, track, next)
        }
        "PLAYLIST", "FAVORITES", "LOCAL" -> Playlist(
            when (route) {
                "FAVORITES" -> favoritesId
                "LOCAL" -> localId
                else -> target as? Long
            }, next
        )
        "LIST_DELETE" -> DeleteList(target as Long)
        "LIST_EDIT" -> EditList(target as HexPlaylistSelection)
        "LIST_NEW" -> NewList()
        "LIST_IMPORT" -> ImportList()
        "LIST_LOCAL" -> LocalFiles()
    }
}

@Composable
private fun HexPanel.Collections(next: Boolean?) {
    val picker = rememberQueuePicker(next)
    val range = rememberHexRange(playlists.size)
    page(if (picker == null) "曲库总览" else "选择歌单", "LIBRARY  /  ${playlists.size}", range.number.toString()) {
        pickerHeader(picker)
        actions {
            key("搜索") { browse("SEARCH", null, next) }
            key("日推") { browse("DAILY", null, next) }
            if (picker == null) key("心动") { push("PULSE") }
        }
        if (picker == null) {
            actions {
                key("新建") { push("LIST_NEW") }
                key("导入") { push("LIST_IMPORT") }
                key("本地") { push("LIST_LOCAL") }
            }
        }
        section("音乐合集")
        range.controls(this)
        for (index in range.indices) {
            val list = playlists[index]
            row(list.name, list.subtitle, "${list.trackCount} 首") { browse("PLAYLIST", list.id, next) }
        }
        range.controls(this)
    }
}

@Composable
internal fun HexPanel.currentSongId(): String? {
    val player = app.playerController
    val id by remember(player) { player.state.map { it.currentTrack?.id }.distinctUntilChanged() }
        .collectAsState(initial = player.state.value.currentTrack?.id)
    return id
}

@Composable
private fun HexPanel.Recommendations(next: Boolean?) {
    val pulse = route == "PULSE"
    val rec = recommendations
    val request = remember(rec) { rec.panelRequest() }
    val day = rec.date
    val authenticated = rec.hasSession
    var startOnOpen by remember { mutableStateOf(authenticated) }
    val title = if (pulse) "心动模式" else "每日推荐"
    if (!authenticated) {
        page(title, "NCM  /  SIGN IN") {
            text("登录网易云音乐后可以使用此功能。")
            row("登录网易云音乐", "完成后返回这里", "登录") { login(SourceType.NCM) }
        }
        return
    }

    // Start Pulse only on a deliberate visit. Completing a login elsewhere or
    // returning from a deeper layer must never restart the current queue.
    LaunchedEffect(if (pulse) null else day) {
        if (!pulse) request.start { rec.openDaily() }
        else if (startOnOpen) {
            startOnOpen = false
            request.start { rec.startPulse() }
        }
    }
    DisposableEffect(request) { onDispose { request.close() } }
    if (pulse) {
        val player = app.playerController
        val order by remember(player) { player.state.map { it.order }.distinctUntilChanged() }
            .collectAsState(initial = player.state.value.order)
        PulseQueue(order) { request.start { rec.startPulse() } }
        return
    }
    val songs = rec.daily.orEmpty()
    val current = currentSongId()
    val picker = rememberQueuePicker(next)
    val range = rememberHexRange(songs.size)
    val date = day.format(DateTimeFormatter.ofPattern("MM.dd"))
    page(title, "DAILY  /  $date  /  ${songs.size}", range.number.toString()) {
        pickerHeader(picker)
        actions {
            if (songs.isNotEmpty() && picker == null) key("播放全部", true) { app.playerController.playFromQueue(songs, 0) }
            key(if (rec.dailyLoading) "读取中…" else "刷新") { request.start { rec.openDaily(refresh = true) } }
        }
        if (songs.isEmpty()) {
            text(if (rec.dailyLoading) "正在获取今日推荐…" else "暂无推荐，轻触刷新重试。")
        } else {
            librarySongs(this, songs, current, picker, range)
        }
    }
}

@Composable
private fun HexPanel.PulseQueue(order: PlaybackQueue, regenerate: () -> Unit) {
    val rec = recommendations
    val activeSession = rec.pulseCount(order.sessionId) != null
    val rows = if (activeSession) order.entries else emptyList()
    val range = rememberHexRange(rows.size, order.sessionId, order.currentIndex)
    page("心动模式", "PULSE  /  ${rows.size}", range.number.toString()) {
        actions {
            key(if (rec.pulseLoading) "生成中…" else if (activeSession) "重新生成" else "生成并播放", true, regenerate)
            key("播放目录") { push("QUEUE") }
        }
        if (!activeSession) text(
            if (rec.pulseLoading) "正在根据你的偏好生成曲目…"
            else "根据当前曲目或收藏生成心动队列。"
        )
        range.controls(this)
        for (index in range.indices) {
            val entry = rows[index]
            queueSong(entry.track, entry.id, order.current?.id == entry.id, onMenu = { push("MENU", entry) }) {
                val player = app.playerController
                val state = player.state.value
                if (state.order.current?.id != entry.id) player.playEntry(entry.id)
                else if (!state.isLoading && !state.isPlaying) player.togglePlayPause()
            }
        }
        range.controls(this)
    }
}

internal fun HexPanel.librarySongs(
    rows: HexRows,
    tracks: List<Track>,
    currentId: String?,
    picker: HexQueuePicker?,
    range: HexLibraryRange
) {
    range.controls(rows)
    for (index in range.indices) {
        val track = tracks[index]
        rows.song(track, track.id == currentId, onMenu = { push("MENU", track) }) {
            if (picker == null) app.playerController.playFromQueue(tracks, index)
            else picker.add(track)
        }
    }
    range.controls(rows)
}

// A page of bounded, non-secret presentation data keeps a 10k-song local
// collection off the WebMessage channel. Playback indices are absolute.
private const val BATCH = 80
internal class HexLibraryRange(size: Int, requested: Int, private val change: (Int) -> Unit) {
    private val last = ((size - 1) / BATCH).coerceAtLeast(0)
    val number = requested.coerceIn(0, last)
    val indices = number * BATCH until minOf(size, (number + 1) * BATCH)

    fun controls(rows: HexRows) {
        if (last == 0) return
        rows.actions {
            if (number > 0) key("上一页") { change(number - 1) }
            key("${number + 1} / ${last + 1}", true) { change(0) }
            if (number < last) key("下一页") { change(number + 1) }
        }
    }
}

@Composable
internal fun rememberHexRange(size: Int, reset: Any? = null, initialIndex: Int = 0): HexLibraryRange {
    var number by remember(reset) { mutableIntStateOf(initialIndex.coerceAtLeast(0) / BATCH) }
    return HexLibraryRange(size, number) { number = it }
}
