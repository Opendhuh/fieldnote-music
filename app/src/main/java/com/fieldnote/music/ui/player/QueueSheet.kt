package com.fieldnote.music.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.fieldnote.music.core.theme.FieldnoteColors as Colors
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.frameworkRadius
import com.fieldnote.music.core.ui.NeuButton
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.player.PlaybackUiState
import com.fieldnote.music.player.QueueEntry
import com.fieldnote.music.player.QueueKind
import kotlin.math.roundToInt

@Composable
fun QueueDialog(
    state: PlaybackUiState,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
    onMore: (QueueEntry) -> Unit,
    onPick: () -> Unit,
    onNext: () -> Unit,
    onMove: (Long, Long) -> Unit,
    feedback: @Composable () -> Unit
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = if (Colors.IsVoid) .26f else .55f))
                .clickable(onClick = onDismiss).clearAndSetSemantics {})
            val compact = maxHeight < 480.dp
            val radius = frameworkRadius(18.dp)
            val shape = RoundedCornerShape(topStart = radius, topEnd = radius)
            Column(
                Modifier.widthIn(max = 620.dp).fillMaxWidth()
                    .heightIn(max = if (compact) maxHeight else maxHeight * .9f)
                    .clip(shape).background(if (Colors.IsVoid) Colors.OriginalCanvasBase.copy(.80f) else Colors.OriginalCanvasBase)
                    .then(if (Colors.IsVoid) Modifier else Modifier.border(1.dp, Colors.BorderHairline, shape))
                    .pointerInput(Unit) {} // Empty panel space must not dismiss via the scrim.
                    .semantics { paneTitle = "播放目录" }
                    .padding(vertical = if (compact) 2.dp else 10.dp)
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("播放目录", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${state.entries.size} TRACKS", fontFamily = MonoFont,
                        fontSize = 11.sp, color = Colors.TextSecondary, maxLines = 1)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, "关闭播放目录", tint = Colors.TextPrimary)
                    }
                }
                if (state.entries.isEmpty()) {
                    Text("当前播放队列为空", modifier = Modifier.padding(18.dp),
                        style = MaterialTheme.typography.bodyMedium)
                } else {
                    val status = when {
                        state.currentIndex < 0 -> "待播放"
                        state.isLoading -> "正在加载"
                        state.isPlaying -> "正在播放"
                        state.errorMessage != null -> "播放失败"
                        else -> "已暂停"
                    }
                    if (!compact) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()
                            .background(if (Colors.IsVoid) Color.Transparent else Colors.SurfaceRaised, RoundedCornerShape(frameworkRadius(8.dp)))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            val upcoming = state.currentIndex < 0
                            Icon(if (upcoming) Icons.Rounded.PlayArrow else Icons.Rounded.GraphicEq,
                                null, Modifier.size(18.dp), tint = Colors.AccentInk)
                            val shown = state.entries.getOrNull(state.currentIndex) ?: state.entries.first()
                            Text("$status · ${shown.track.title}",
                                Modifier.padding(horizontal = 8.dp).weight(1f), fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatMillis(if (upcoming) shown.track.durationMs else state.positionMs),
                                style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    QueueRows(state.entries, state.currentIndex, status, onSelect, onMore, onMove,
                        Modifier.weight(1f, fill = false))
                    // Swapping the hint for Undo must not move the list under a second drag.
                    Box(Modifier.fillMaxWidth().heightIn(min = if (compact) 24.dp else 54.dp),
                        contentAlignment = Alignment.Center) {
                        feedback()
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeuButton(onPick, Modifier.weight(1f).heightIn(min = 48.dp), cornerRadius = 8.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(20.dp), tint = Colors.TextPrimary)
                            Text(if (state.entries.isEmpty()) "选歌" else "插歌",
                                style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    if (state.entries.isNotEmpty()) {
                        Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(frameworkRadius(8.dp)))
                            .background(if (Colors.IsVoid) Color.Transparent else Colors.AccentLime)
                            .clickable(role = Role.Button, onClick = onNext),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            val start = state.currentIndex < 0
                            Icon(if (start) Icons.Rounded.PlayArrow else Icons.Rounded.SkipNext, null,
                                Modifier.size(20.dp), tint = if (Colors.IsVoid) Colors.AccentInk else Colors.OnAccent)
                            Text(if (start) "开始播放" else "下一首", color = if (Colors.IsVoid) Colors.AccentInk else Colors.OnAccent,
                                style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}

// Each change of queue order or playing entry invalidates the current gesture.
// Progress ticks and asynchronous artwork updates must leave it intact.
private class QueueGesture(val entries: List<QueueEntry>) {
    var lifted by mutableStateOf<QueueDrag?>(null)
    var y by mutableFloatStateOf(0f)

    fun target(drag: QueueDrag, list: LazyListState) = drag.destination(
        y, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, entries.size
    )
}

@Composable
private fun QueueRows(
    entries: List<QueueEntry>, currentIndex: Int, status: String,
    onSelect: (Long) -> Unit, onMore: (QueueEntry) -> Unit, onMove: (Long, Long) -> Unit,
    modifier: Modifier
) {
    val activeId = entries.getOrNull(currentIndex)?.id
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (currentIndex - 1).coerceAtLeast(0))
    val rowHeight = maxOf(66.dp, with(LocalDensity.current) { 42.sp.toDp() + 12.dp })
    val gesture = remember(entries, activeId, rowHeight) { QueueGesture(entries) }
    val liveGesture by rememberUpdatedState(gesture)
    val move by rememberUpdatedState(onMove)
    val haptic = LocalHapticFeedback.current
    val lifted = gesture.lifted
    val target by remember(gesture, lifted) {
        derivedStateOf { lifted?.let { gesture.target(it, list) } }
    }

    LaunchedEffect(activeId) {
        if (currentIndex >= 0 && list.layoutInfo.visibleItemsInfo.none { it.key == activeId }) {
            list.scrollToItem((currentIndex - 1).coerceAtLeast(0))
        }
    }

    // Keep scrolling while the finger is held at the edge, even without new pointer events.
    LaunchedEffect(gesture, lifted) {
        if (lifted == null) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (gesture.lifted != null) {
            val now = withFrameNanos { it }
            val speed = lifted.edgeVelocity(gesture.y, list.layoutInfo.viewportSize.height)
            if (speed != 0f && gesture.lifted != null) {
                list.scrollBy(speed * ((now - previous) / 1e9f).coerceAtMost(.04f))
            }
            previous = now
        }
    }

    // Listen on the viewport: lazy recycling of the original row must not cancel an edge drag.
    Box(modifier.fillMaxWidth().clipToBounds().pointerInput(list) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val session = liveGesture
            if (session.entries.size < 2 || down.position.x >= size.width - 48.dp.toPx()) return@awaitEachGesture
            val row = list.layoutInfo.visibleItemsInfo.firstOrNull {
                down.position.y >= it.offset && down.position.y < it.offset + it.size
            } ?: return@awaitEachGesture
            val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            if (session !== liveGesture || row.key != session.entries.getOrNull(row.index)?.id ||
                list.isScrollInProgress || row.size <= 0) return@awaitEachGesture
            val drag = QueueDrag(row.index, held.position.y, held.position.y - row.offset, row.size)
            session.y = held.position.y
            session.lifted = drag
            if (Colors.HapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            try {
                while (true) {
                    // Consume release before a child's click handler can start a track.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull() ?: break
                    if (change.id != held.id || change.isConsumed) break
                    change.consume()
                    if (liveGesture !== session) {
                        if (!change.pressed) break
                        continue
                    }
                    session.y = change.position.y
                    if (!change.pressed) {
                        val to = session.target(drag, list)
                        if (to != drag.from) {
                            // Moving the first visible row should not cause the whole list to jump.
                            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
                            move(session.entries[drag.from].id, session.entries[to].id)
                        }
                        break
                    }
                }
            } finally {
                session.lifted = null
            }
        }
    }) {
        LazyColumn(state = list, modifier = Modifier.fillMaxWidth()) {
            itemsIndexed(entries, key = { _, item -> item.id }) { slot, _ ->
                val source = if (lifted == null) slot else lifted.sourceAt(slot, target ?: lifted.from)
                if (source == null) {
                    Spacer(Modifier.fillMaxWidth().height(rowHeight).background(Colors.SurfaceRecessed))
                } else {
                    val entry = entries[source]
                    val actions = buildList {
                        if (slot > 0) add(CustomAccessibilityAction("上移一位") {
                            onMove(entry.id, entries[slot - 1].id); true
                        })
                        if (slot < entries.lastIndex) add(CustomAccessibilityAction("下移一位") {
                            onMove(entry.id, entries[slot + 1].id); true
                        })
                    }
                    QueueRow(entry, slot, if (activeId == entry.id) status else null,
                        Modifier.height(rowHeight), actions, { onSelect(entry.id) }, { onMore(entry) })
                }
            }
        }
        if (lifted != null) {
            val entry = entries[lifted.from]
            QueueRow(entry, target ?: lifted.from, if (activeId == entry.id) status else null,
                Modifier.offset {
                    val bottom = (list.layoutInfo.viewportSize.height - lifted.rowPx).coerceAtLeast(0)
                    IntOffset(0, (gesture.y - lifted.grabY).roundToInt().coerceIn(0, bottom))
                }.height(rowHeight).background(Colors.SurfaceRaised)
                    .border(1.dp, Colors.AccentInk).clearAndSetSemantics {},
                emptyList(), {}, {})
        }
    }
}

@Composable
private fun QueueRow(
    entry: QueueEntry, slot: Int, status: String?, modifier: Modifier,
    actions: List<CustomAccessibilityAction>, onClick: () -> Unit, onMore: () -> Unit
) {
    val track = entry.track
    val tag = status ?: when (entry.kind) {
        QueueKind.NEXT -> "插播"
        QueueKind.PULSE -> "心动推荐"
        QueueKind.TAIL -> "队尾"
        else -> ""
    }
    Row(modifier.fillMaxWidth().background(if (status == null) Color.Transparent
        else Colors.AccentLime.copy(alpha = .12f)), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).fillMaxHeight().semantics {
            selected = status != null
            customActions = actions
        }.clickable(onClick = onClick).padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(28.dp)) {
                if (status != null) Icon(Icons.Rounded.GraphicEq, null, Modifier.size(18.dp), tint = Colors.AccentInk)
                else Text((slot + 1).toString().padStart(2, '0'), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(frameworkRadius(6.dp)))
                .background(Colors.SurfaceRecessed), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MusicNote, null, Modifier.size(20.dp), tint = Colors.TextTertiary)
                AsyncImage(track.coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(track.title, style = MaterialTheme.typography.titleMedium,
                    color = if (status != null) Colors.AccentInk else Colors.TextPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(track.artist, Modifier.weight(1f, fill = false), fontSize = 12.sp,
                        color = Colors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(" · ${formatMillis(track.durationMs)}", fontFamily = MonoFont,
                        color = Colors.TextSecondary, fontSize = 11.sp, maxLines = 1)
                }
            }
            if (tag.isNotEmpty()) Text(tag, color = Colors.AccentInk,
                fontWeight = FontWeight.SemiBold, fontSize = 11.sp, maxLines = 1)
        }
        IconButton(onClick = onMore, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Rounded.MoreVert, "更多操作，${track.title}", tint = Colors.TextSecondary)
        }
    }
}
