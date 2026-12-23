package com.fieldnote.music.ui.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.fieldnote.music.FieldnoteApp
import com.fieldnote.music.core.theme.FieldnoteColors as Colors
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.frameworkRadius
import com.fieldnote.music.core.ui.HardwarePanel
import com.fieldnote.music.core.ui.NeuButton
import com.fieldnote.music.core.ui.formatMillis
import com.fieldnote.music.data.local.dao.PlaylistDao
import com.fieldnote.music.data.local.dao.PlaylistSummary
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun SongSheet(label: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().systemBarsPadding().imePadding(), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = if (Colors.IsVoid) .26f else .55f)).clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClick = onDismiss
            ).clearAndSetSemantics {})
            val radius = frameworkRadius(18.dp)
            Surface(
                modifier = Modifier.widthIn(max = 620.dp).fillMaxWidth().semantics { paneTitle = label },
                border = if (Colors.IsVoid) null else BorderStroke(1.dp, Colors.BorderHairline),
                shape = RoundedCornerShape(topStart = radius, topEnd = radius),
                color = if (Colors.IsVoid) Colors.OriginalCanvasBase.copy(.80f) else Colors.OriginalCanvasBase,
                contentColor = Colors.TextPrimary,
                content = content
            )
        }
    }
}

@Composable
private fun SongThumbnail(track: Track, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(frameworkRadius(8.dp))).background(Colors.SurfaceRecessed),
        contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.MusicNote, null, tint = Colors.TextSecondary)
        if (track.coverUrl.isNotBlank()) {
            AsyncImage(track.coverUrl, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
private fun CloseSongSheet(onDismiss: () -> Unit) {
    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
        Icon(Icons.Rounded.Close, "关闭", tint = Colors.TextPrimary)
    }
}

@Composable
internal fun TrackActionsDialog(
    track: Track,
    current: Boolean,
    moving: Boolean,
    state: PlaybackUiState,
    favorite: Boolean,
    onImmediate: () -> Unit,
    onNext: () -> Unit,
    onTail: () -> Unit,
    onLike: () -> Unit,
    onPlaylist: () -> Unit,
    onDismiss: () -> Unit
) {
    SongSheet("歌曲操作", onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 22.dp, end = 12.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SongThumbnail(track, Modifier.size(64.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (current) "NOW PLAYING  /  当前曲目" else "TRACK  /  歌曲操作",
                        style = MaterialTheme.typography.labelSmall, color = Colors.AccentInk,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${track.artist}  ·  ${formatMillis(track.durationMs)}",
                        color = Colors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                CloseSongSheet(onDismiss)
            }
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = Colors.BorderHairline)
            val playLabel = when {
                !current -> "立即播放"
                state.isLoading -> "正在加载"
                state.isPlaying -> "正在播放"
                state.errorMessage != null -> "重试播放"
                else -> "继续播放"
            }
            SongAction(Icons.Rounded.PlayArrow, playLabel, onImmediate,
                hint = if (current) formatMillis(state.positionMs) else "",
                enabled = !current || (!state.isPlaying && !state.isLoading))
            val hint = when {
                current -> "选歌"
                moving -> "移动此项"
                else -> ""
            }
            SongAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "下一首播放", onNext, hint, forward = current)
            SongAction(Icons.Rounded.VerticalAlignBottom, "加入播放队尾", onTail, hint, forward = current)
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = Colors.BorderHairline)
            SongAction(if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (favorite) "取消喜欢" else "添加到我喜欢", onLike)
            SongAction(Icons.Rounded.LibraryAdd, "加入歌单", onPlaylist, forward = true)
        }
    }
}

@Composable
private fun SongAction(
    icon: ImageVector, label: String, onClick: () -> Unit,
    hint: String = "", enabled: Boolean = true, forward: Boolean = false
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 21.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (enabled) Colors.AccentInk else Colors.TextSecondary)
        Text(label, Modifier.weight(1f).padding(start = 15.dp), fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp, color = if (enabled) Colors.TextPrimary else Colors.TextSecondary)
        if (hint.isNotBlank()) Text(hint, fontSize = 12.sp, fontFamily = MonoFont, color = Colors.TextSecondary)
        if (forward) Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = Colors.TextSecondary)
    }
}

@Composable
internal fun QueuePickerDialog(
    app: FieldnoteApp,
    state: PlaybackUiState,
    next: Boolean,
    count: Int,
    onChoose: (Track) -> Unit,
    onQueue: () -> Unit,
    onDismiss: () -> Unit,
    feedback: @Composable () -> Unit
) {
    val dao = remember(app) { app.database.playlistDao() }
    val summaries by remember(dao) { dao.observePlaylistSummaries() }.collectAsState(initial = emptyList())
    val playlists = remember(summaries) { summaries.filter { it.trackCount > 0 } }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var query by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    val heading = when {
        state.currentTrack == null -> "选择歌曲"
        next -> "下一首播放"
        else -> "加入播放队尾"
    }
    SongSheet(heading, onDismiss) {
        val focus = LocalFocusManager.current
        fun submit() {
            if (query.isBlank()) return
            focus.clearFocus()
            submitted = true
            attempt++
        }
        BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight(.92f)) {
            val compact = maxHeight < 360.dp
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (!compact) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(heading, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        CloseSongSheet(onDismiss)
                    }
                    state.currentTrack?.let { playing ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)
                            .background(if (Colors.IsVoid) Color.Transparent else Colors.SurfaceRaised, RoundedCornerShape(frameworkRadius(8.dp)))
                            .padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.GraphicEq, null, Modifier.size(18.dp), tint = Colors.AccentInk)
                            val status = when {
                                state.isLoading -> "正在加载"
                                state.isPlaying -> "正在播放"
                                state.errorMessage != null -> "播放失败"
                                else -> "已暂停"
                            }
                            Text("$status · ${playing.title}", Modifier.weight(1f).padding(horizontal = 7.dp),
                                fontWeight = FontWeight.Medium, fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatMillis(state.positionMs), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                PickerSearchField(query, { query = it; submitted = false }, ::submit)
                val choose: (Track) -> Unit = { focus.clearFocus(); onChoose(it) }
                if (submitted) {
                    key(attempt) {
                        PickerSearchResults(app, query.trim(), Modifier.weight(1f), choose, ::submit)
                    }
                } else {
                    PickerLibrary(dao, playlists, selectedId, { selectedId = it }, state.queue,
                        query.trim(), choose, Modifier.weight(1f))
                }
                feedback()
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeuButton(onQueue, Modifier.weight(1f).heightIn(min = 48.dp), cornerRadius = 8.dp) {
                        Text("查看队列", style = MaterialTheme.typography.titleMedium)
                    }
                    Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(frameworkRadius(8.dp)))
                        .background(if (Colors.IsVoid) Color.Transparent else Colors.AccentLime)
                            .clickable(role = Role.Button, onClick = onDismiss),
                        contentAlignment = Alignment.Center) {
                        Text(if (count > 0) "完成 · $count" else "完成",
                            style = MaterialTheme.typography.titleMedium, color = if (Colors.IsVoid) Colors.AccentInk else Colors.OnAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerSearchField(query: String, onChange: (String) -> Unit, submit: () -> Unit) {
    HardwarePanel(Modifier.fillMaxWidth(), backgroundColor = Colors.SurfaceRecessed) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = submit, enabled = query.isNotBlank()) {
                Icon(Icons.Rounded.Search, "搜索全部音源", tint = Colors.TextSecondary)
            }
            BasicTextField(
                value = query, onValueChange = onChange, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                singleLine = true, cursorBrush = SolidColor(Colors.AccentInk),
                textStyle = MaterialTheme.typography.bodyMedium,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
                decorationBox = { field ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text("搜索歌曲或歌手", fontSize = 15.sp, color = Colors.TextSecondary)
                        field()
                    }
                }
            )
            if (query.isNotEmpty()) IconButton(onClick = { onChange("") }) {
                Icon(Icons.Rounded.Close, "清空搜索", tint = Colors.TextSecondary)
            }
        }
    }
}

@Composable
private fun PickerLibrary(
    dao: PlaylistDao,
    playlists: List<PlaylistSummary>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
    queue: List<Track>,
    term: String,
    onChoose: (Track) -> Unit,
    modifier: Modifier
) {
    val id = playlists.find { it.id == selectedId }?.id ?: playlists.firstOrNull()?.id
    val list = rememberLazyListState()
    LaunchedEffect(id, term) { list.scrollToItem(0) }
    // Keep the Room observer and horizontal playlist scroller alive while the filter changes.
    val library = if (id == null) {
        remember(queue) { queue.distinctBy { it.id } }
    } else key(id) {
        val tracks by remember(dao) {
            dao.observeTracksInPlaylist(id).map { rows -> rows.map { it.toTrack() } }.flowOn(Dispatchers.Default)
        }.collectAsState(initial = null)
        tracks
    }
    val matches = remember(library, term) {
        if (term.isEmpty()) library.orEmpty()
        else library.orEmpty().filter { it.title.contains(term, true) || it.artist.contains(term, true) }
    }
    LazyColumn(modifier, state = list) {
        if (playlists.isNotEmpty()) item {
            PickerPlaylists(playlists, id, onSelect)
        }
        item {
            PickerHint(when {
                library == null -> "正在读取歌单…"
                term.isNotBlank() -> "当前列表匹配 ${matches.size} 首，点放大镜搜索全部音源"
                matches.isEmpty() -> "输入歌曲名或歌手名，点放大镜搜索"
                else -> "按点选顺序加入，支持连续选歌"
            })
        }
        items(matches) { PickerTrack(it, onChoose) }
    }
}

@Composable
private fun PickerPlaylists(playlists: List<PlaylistSummary>, selectedId: Long?, select: (Long) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(playlists, key = { it.id }) { playlist ->
            val active = playlist.id == selectedId
            Box(Modifier.heightIn(min = 48.dp).widthIn(max = 180.dp)
                .selectable(selected = active, role = Role.Tab) { select(playlist.id) },
                contentAlignment = Alignment.Center) {
                Text(playlist.name, Modifier.background(
                    if (Colors.IsVoid) Color.Transparent else if (active) Colors.AccentLime else Colors.SurfaceRaised,
                    RoundedCornerShape(frameworkRadius(10.dp))
                ).padding(horizontal = 10.dp, vertical = 6.dp),
                    color = if (active && Colors.IsVoid) Colors.AccentInk else if (active) Colors.OnAccent else Colors.TextPrimary,
                    fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PickerHint(label: String) {
    Text(label, Modifier.padding(vertical = 8.dp), color = Colors.TextSecondary, fontSize = 12.sp)
}

@Composable
private fun PickerTrack(track: Track, onChoose: (Track) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 66.dp)
        .clickable(role = Role.Button, onClickLabel = "加入队列") { onChoose(track) }
        .padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        SongThumbnail(track, Modifier.size(44.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(track.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${track.source.tag} · ${track.artist} · ${formatMillis(track.durationMs)}",
                color = Colors.TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.Add, null, Modifier.size(24.dp), tint = Colors.AccentInk)
    }
}

// Each request belongs to this picker. A slow provider cannot block local results or replace a later search.
@Composable
private fun PickerSearchResults(
    app: FieldnoteApp, keyword: String, modifier: Modifier,
    onChoose: (Track) -> Unit, retry: () -> Unit
) {
    var tracks by remember { mutableStateOf(emptyList<Track>()) }
    var failures by remember { mutableStateOf(emptyList<String>()) }
    var pending by remember { mutableIntStateOf(app.providers.size) }
    LaunchedEffect(app, keyword) {
        app.providers.forEach { (source, provider) ->
            launch {
                val result = try {
                    withContext(Dispatchers.IO) { provider.search(keyword).getOrThrow() }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                ensureActive()
                if (result == null) failures = failures + source.tag
                else tracks = tracks + result.distinctBy { it.id }
                pending--
            }
        }
    }
    LazyColumn(modifier) {
        item {
            PickerHint(when {
                pending > 0 -> "正在搜索…  已找到 ${tracks.size} 首"
                tracks.isNotEmpty() -> "找到 ${tracks.size} 首，按点选顺序加入"
                failures.isEmpty() -> "未找到歌曲，换个关键词试试"
                else -> "暂未找到歌曲，部分音源连接失败"
            })
        }
        if (failures.isNotEmpty()) item {
            Text("${failures.joinToString(" / ")} 暂不可用 · 点此重试",
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = retry)
                    .padding(vertical = 10.dp), fontSize = 13.sp, color = Colors.AccentCoral)
        }
        items(tracks) { PickerTrack(it, onChoose) }
    }
}
