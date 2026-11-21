package com.fieldnote.music.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.neumorphicPressed
import com.fieldnote.music.core.ui.*
import com.fieldnote.music.data.local.dao.PlaylistSummary
import com.fieldnote.music.domain.model.SourceType
import com.fieldnote.music.domain.model.Track
import com.fieldnote.music.player.PlaybackUiState

@Composable
fun HomeScreen(
    tracks: List<Track>,
    playlists: List<PlaylistSummary>,
    favoriteTrackIds: Set<String>,
    isSearching: Boolean,
    authMap: Map<SourceType, Boolean>,
    selectedFilter: SourceType?,
    playbackState: PlaybackUiState,
    onFilterChange: (SourceType?) -> Unit,
    onSearchSubmit: (String) -> Unit,
    onTrackClick: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onImportPlaylistClick: () -> Unit,
    onImportLocalClick: () -> Unit,
    onOpenAccounts: () -> Unit
) {
    var query by remember { mutableStateOf("迷星叫") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldnoteColors.CanvasBase)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("曲库总览", style = MaterialTheme.typography.titleLarge)
                    Text("FIELDNOTE · MULTI-SOURCE", style = MaterialTheme.typography.labelSmall)
                }
                Row(
                    modifier = Modifier
                        .neumorphicPressed(cornerRadius = 99.dp, depth = 2.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { onOpenAccounts() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusLed(isOnline = authMap[SourceType.BILI] == true)
                    StatusLed(isOnline = authMap[SourceType.NCM] == true)
                    StatusLed(isOnline = authMap[SourceType.QQ] == true)
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .neumorphicPressed(cornerRadius = 14.dp, depth = 3.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "搜索",
                    tint = FieldnoteColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    cursorBrush = SolidColor(FieldnoteColors.Charcoal),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchSubmit(query) }),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                "搜 B站 / 网易云 / QQ / 本地...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FieldnoteColors.TextTertiary
                            )
                        }
                        inner()
                    }
                )
                NeuButton(
                    onClick = { onSearchSubmit(query) },
                    isCharcoal = true,
                    cornerRadius = 10.dp,
                    modifier = Modifier.height(32.dp).padding(start = 6.dp)
                ) {
                    Text(
                        text = if (isSearching) "..." else "搜索",
                        style = MaterialTheme.typography.labelMedium,
                        color = FieldnoteColors.ShadowLight,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        }

        item {
            NeuCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("本地混合歌单", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NeuButton(
                            onClick = onImportLocalClick,
                            cornerRadius = 99.dp,
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("本地", style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.TextPrimary, modifier = Modifier.padding(horizontal = 9.dp))
                        }
                        NeuButton(
                            onClick = onImportPlaylistClick,
                            cornerRadius = 99.dp,
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("导入", style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.TextPrimary, modifier = Modifier.padding(horizontal = 9.dp))
                        }
                        NeuButton(
                            onClick = onCreatePlaylistClick,
                            isCharcoal = true,
                            cornerRadius = 99.dp,
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("+ 新建", style = MaterialTheme.typography.labelSmall, color = FieldnoteColors.ShadowLight, modifier = Modifier.padding(horizontal = 10.dp))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        Column(
                            modifier = Modifier
                                .width(142.dp)
                                .neumorphicPressed(cornerRadius = 14.dp, depth = 2.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenPlaylist(pl) }
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StatusLed(
                                    state = if (pl.isFavorites) LedState.OFFLINE else LedState.ONLINE,
                                    size = 6.dp
                                )
                                Text("${pl.trackCount}首", style = MaterialTheme.typography.labelSmall)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = pl.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = pl.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        item {
            val filters = listOf(
                null to "全部",
                SourceType.BILI to "B站",
                SourceType.NCM to "网易云",
                SourceType.QQ to "QQ",
                SourceType.LOCAL to "本地"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .neumorphicPressed(cornerRadius = 16.dp, depth = 2.dp)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                filters.forEach { (type, label) ->
                    val active = selectedFilter == type
                    NeuButton(
                        onClick = { onFilterChange(type) },
                        isCharcoal = active,
                        cornerRadius = 12.dp,
                        modifier = Modifier.weight(1f).height(34.dp)
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (active) FieldnoteColors.ShadowLight else FieldnoteColors.TextSecondary
                        )
                    }
                }
            }
        }

        item {
            val filtered = tracks.filter { selectedFilter == null || it.source == selectedFilter }
            NeuCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("搜索结果", style = MaterialTheme.typography.titleMedium)
                    Text("%02d".format(filtered.size), style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(12.dp))

                if (filtered.isEmpty()) {
                    Text(
                        text = if (isSearching) "正在聚合检索全端与本地曲库..." else "输入歌名点击搜索，支持三端在线与本地曲库聚合播放",
                        style = MaterialTheme.typography.bodyMedium,
                        color = FieldnoteColors.TextTertiary,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    filtered.forEachIndexed { idx, track ->
                        val isPlayingThis = playbackState.currentTrack?.id == track.id
                        TrackRow(
                            track = track,
                            isActive = isPlayingThis,
                            isFav = track.id in favoriteTrackIds,
                            onClick = { onTrackClick(filtered, idx) },
                            onToggleFav = { onToggleFavorite(track) },
                            onAddToPlaylist = { onAddToPlaylistClick(track) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(
    track: Track,
    isActive: Boolean,
    isFav: Boolean,
    onClick: () -> Unit,
    onToggleFav: () -> Unit,
    onAddToPlaylist: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StatusLed(
            state = if (isActive) LedState.ONLINE else LedState.IDLE,
            size = 7.dp,
            modifier = Modifier.padding(end = 10.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = track.source.tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = FieldnoteColors.TextSecondary,
                    modifier = Modifier
                        .neumorphicPressed(cornerRadius = 4.dp, depth = 1.dp)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(text = formatMillis(track.durationMs), style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "收藏",
            tint = if (isFav) FieldnoteColors.AccentCoral else FieldnoteColors.TextTertiary,
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onToggleFav)
                .padding(5.dp)
        )
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "加入歌单",
            tint = FieldnoteColors.TextSecondary,
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onAddToPlaylist)
                .padding(4.dp)
        )
    }
}
