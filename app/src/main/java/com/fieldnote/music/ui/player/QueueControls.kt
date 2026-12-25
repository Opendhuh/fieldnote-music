package com.fieldnote.music.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.theme.FieldnoteColors as Colors
import com.fieldnote.music.core.theme.frameworkRadius
import com.fieldnote.music.domain.model.LoopMode
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.*
import kotlinx.coroutines.delay

internal val LocalTrackMenu = staticCompositionLocalOf<(Track) -> Unit> { {} }

private data class MenuTarget(val track: Track, val entryId: Long?, val playingId: Long?) {
    val current get() = entryId != null && entryId == playingId
}

private data class Notice(val message: String, val edit: QueueEdit? = null, val picked: Boolean = false)

/** One owner for all entry points, including sheets opened from the desk and the library. */
internal class QueueControls(private val player: PlayerController) {
    private var menu by mutableStateOf<MenuTarget?>(null)
    private var pickingNext by mutableStateOf<Boolean?>(null)
    val showingSheet get() = menu != null || pickingNext != null
    private var count by mutableIntStateOf(0)
    private var notice by mutableStateOf<Notice?>(null)

    val openMenu: (Track) -> Unit = { track ->
        val current = player.state.value.order.current
        val entry = current?.takeIf { it.track.id == track.id && it.track.source == track.source }
        menu = MenuTarget(track, entry?.id, current?.id)
    }

    private fun pick(next: Boolean) {
        count = 0
        pickingNext = next
        notice = null
    }

    private fun enqueue(track: Track, next: Boolean, existing: Long? = null) {
        val edit = player.enqueue(track, next, existing)
        if (edit == null) {
            notice = Notice("播放顺序没有变化")
            return
        }
        val state = player.state.value
        val picked = pickingNext != null
        if (picked) count++
        val message = when {
            state.currentTrack == null -> "已加入队列，点「开始播放」收听"
            !next -> "已加入播放队尾"
            state.loopMode == LoopMode.SINGLE -> "已排队，单曲循环时请手动切歌"
            else -> {
                val n = state.entries.asSequence().drop(state.currentIndex + 1).takeWhile { it.kind == QueueKind.NEXT }.count()
                if (n == 1) "下一首播放" else "插播第 ${n} 首"
            }
        }
        notice = Notice("$message · ${track.title}", edit, picked)
    }

    @Composable
    private fun Feedback() {
        val info = notice ?: return
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp)
                .background(Colors.TextPrimary, RoundedCornerShape(frameworkRadius(10.dp)))
                .heightIn(min = 48.dp).padding(start = 12.dp, end = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(info.message, Modifier.weight(1f), color = Colors.OriginalCanvasBase,
                fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            info.edit?.let { edit ->
                Box(
                    Modifier.sizeIn(minWidth = 68.dp, minHeight = 48.dp).clickable(role = Role.Button) {
                        if (player.undo(edit)) {
                            if (info.picked && count > 0) count--
                            notice = Notice("已撤销")
                        } else notice = Notice("播放队列已变化")
                    },
                    contentAlignment = Alignment.Center
                ) { Text("撤销", color = Colors.OriginalCanvasBase) }
            }
        }
    }

    @Composable
    fun Dialogs(
        app: FieldnoteApp, state: PlaybackUiState, showQueue: Boolean, setQueue: (Boolean) -> Unit,
        favorites: Set<String>, onLike: (Track) -> Unit, onPlaylist: (Track) -> Unit
    ) {
        val currentId = state.order.current?.id
        val info = notice
        LaunchedEffect(info, state.order) {
            if (info == null) return@LaunchedEffect
            if (info.edit == null || info.edit.revision == player.selectionRevision) {
                delay(if (info.edit == null) 1700L else 5000L)
            }
            if (notice === info) notice = null
        }
        if (showQueue) {
            QueueDialog(state,
                onSelect = { id ->
                    val live = player.state.value
                    if (id != live.order.current?.id) player.playEntry(id)
                    else if (!live.isLoading && !live.isPlaying) player.togglePlayPause()
                    setQueue(false)
                },
                onDismiss = { setQueue(false) },
                onMore = { entry -> menu = MenuTarget(entry.track, entry.id, currentId) },
                onPick = { pick(true) },
                onNext = player::playNext,
                onMove = { id, target ->
                    if (player.state.value.order === state.order) {
                        player.moveEntry(id, target)?.let { notice = Notice("已调整播放顺序", it) }
                    }
                },
                feedback = {
                    if (pickingNext == null && info != null) Feedback()
                    else if (state.entries.size > 1) {
                        Text("长按歌曲拖动排序", color = Colors.TextSecondary, fontSize = 12.sp)
                    }
                }
            )
        }
        menu?.let { target ->
            if (target.playingId != currentId) {
                LaunchedEffect(target) { if (menu === target) menu = null }
            } else {
                fun action(block: () -> Unit) {
                    if (menu !== target) return
                    menu = null
                    if (player.state.value.order.current?.id == target.playingId) block()
                }
                fun queueAction(next: Boolean) = action {
                    if (target.current) pick(next) else {
                        enqueue(target.track, next, target.entryId)
                        if (player.state.value.currentTrack == null) setQueue(true)
                    }
                }
                TrackActionsDialog(target.track, target.current, target.entryId != null && !target.current,
                    state, target.track.id in favorites,
                    onImmediate = { action {
                        val live = player.state.value
                        when {
                            target.current -> if (!live.isPlaying && !live.isLoading) player.togglePlayPause()
                            target.entryId != null -> player.playEntry(target.entryId)
                            else -> player.playTrack(target.track)
                        }
                    } },
                    onNext = { queueAction(true) }, onTail = { queueAction(false) },
                    onLike = { action { onLike(target.track) } },
                    onPlaylist = { action { onPlaylist(target.track) } },
                    onDismiss = { menu = null }
                )
            }
        }
        pickingNext?.let { next ->
            QueuePickerDialog(app, state, next, count,
                onChoose = { enqueue(it, next) },
                onQueue = { pickingNext = null; setQueue(true) },
                onDismiss = {
                    pickingNext = null
                    if (player.state.value.currentTrack == null && count > 0) setQueue(true)
                },
                feedback = { Feedback() }
            )
        }
        if (info != null && !showQueue && pickingNext == null && menu == null) {
            Popup(alignment = Alignment.BottomCenter, properties = PopupProperties(
                dismissOnBackPress = false, dismissOnClickOutside = false
            )) {
                Box(Modifier.navigationBarsPadding().imePadding().padding(bottom = 82.dp).widthIn(max = 510.dp)) {
                    Feedback()
                }
            }
        }
    }
}
