package com.fieldnote.music.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldnote.music.core.theme.FieldnoteColors
import com.fieldnote.music.core.theme.MonoFont
import com.fieldnote.music.core.theme.SansFont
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
    onOpenSearch: () -> Unit,
    onSearchSubmit: (String, SourceType?) -> Unit,
    onTrackClick: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onImportPlaylistClick: () -> Unit,
    onImportLocalClick: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    recommendationCards: @Composable () -> Unit,
    asciiImagePath: String? = null
) {
    var searchExpanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var showingResults by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val libraryScroll = rememberLazyListState()

    fun closeSearch() {
        focusManager.clearFocus()
        searchExpanded = false
        query = ""
        showingResults = false
        onFilterChange(null)
        onSearchSubmit("", null)
    }

    fun submitSearch(source: SourceType?) {
        if (query.isBlank()) return
        focusManager.clearFocus()
        showingResults = true
        onSearchSubmit(query.trim(), source)
    }

    BackHandler(enabled = searchExpanded) { closeSearch() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldnoteColors.CanvasBase)
            .systemBarsPadding()
    ) {
        SearchHeader(
            authMap = authMap,
            expanded = searchExpanded,
            query = query,
            selectedFilter = selectedFilter,
            onToggle = {
                if (searchExpanded) {
                    closeSearch()
                } else {
                    onOpenSearch()
                    searchExpanded = true
                }
            },
            onOpenAccounts = {
                if (searchExpanded) closeSearch()
                onOpenAccounts()
            },
            onQueryChange = { value ->
                query = value
                if (showingResults) {
                    showingResults = false
                    onSearchSubmit("", selectedFilter)
                }
            },
            onSelectFilter = { source ->
                if (source != selectedFilter) {
                    onFilterChange(source)
                    submitSearch(source)
                }
            },
            onSubmit = { submitSearch(selectedFilter) },
            onImportLocal = onImportLocalClick
        )

        if (showingResults) {
            key(query, selectedFilter) {
                SearchResults(
                    tracks = tracks,
                    isSearching = isSearching,
                    currentTrackId = playbackState.currentTrack?.id,
                    favoriteTrackIds = favoriteTrackIds,
                    onTrackClick = onTrackClick,
                    onToggleFavorite = onToggleFavorite,
                    onAddToPlaylistClick = onAddToPlaylistClick
                )
            }
            return@Column
        }

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            // 估计双卡的自然高度，给控制键、间距、半张合集和底栏留出空间。
            val cardHeight = (maxWidth - 18.dp * 2 - 12.dp) / 2f / 0.91f
            val reservedHeight = 50.dp + 14.dp * 3 + 72.dp + 84.dp
            val coverHeight = (maxHeight - cardHeight - reservedHeight).coerceIn(160.dp, 228.dp)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = libraryScroll,
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    PlayerDeck(
                        playbackState = playbackState,
                        asciiImagePath = asciiImagePath,
                        coverHeight = coverHeight,
                        onOpenPlayer = onOpenPlayer,
                        onTogglePlayPause = onTogglePlayPause,
                        onPrevious = onPrevious,
                        onNext = onNext
                    )
                }
                item { recommendationCards() }
                item {
                    PlaylistGallery(
                        playlists = playlists,
                        onOpenPlaylist = onOpenPlaylist,
                        onCreatePlaylistClick = onCreatePlaylistClick,
                        onImportPlaylistClick = onImportPlaylistClick
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerDeck(
    playbackState: PlaybackUiState,
    asciiImagePath: String?,
    coverHeight: Dp,
    onOpenPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val asciiBitmap = rememberAsciiBitmap(asciiImagePath)
    val current = playbackState.currentTrack
    val progress = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        EmbeddedScreen(
            cornerRadius = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(coverHeight)
                .clickable { onOpenPlayer() }
        ) {
            // 底层：流动的彩色 ASCII 画布（直接同步设置里选的图片）
            AsciiFlowCanvas(
                isPlaying = playbackState.isPlaying,
                sourceBitmap = asciiBitmap,
                cellSize = 10.dp,
                modifier = Modifier.fillMaxSize()
            )

            // 中层：上下边缘暗渐变，保证歌名和进度条清晰
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Mk1ScreenBlack.copy(alpha = 0.72f),
                            0.25f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1.0f to Mk1ScreenBlack.copy(alpha = 0.88f)
                        )
                    )
            )

            // 顶层：状态灯 + 曲名进度信息
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LedIndicator(
                            color = if (playbackState.isPlaying) FieldnoteColors.AccentLime else Mk1LedOrange,
                            isActive = current != null,
                            size = 6.dp
                        )
                        Text(
                            text = when {
                                current == null -> "STANDBY"
                                playbackState.isPlaying -> "PLAYING"
                                else -> "PAUSED"
                            },
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            letterSpacing = 1.sp,
                            color = if (playbackState.isPlaying) FieldnoteColors.AccentLime else Color(0xFFD0D4DC)
                        )
                    }
                    Text(
                        text = current?.source?.tag ?: "AUDIO DECK · 44.1kHz",
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        color = Color(0xFFB0B5BF)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = current?.title ?: "NO SIGNAL — 选择曲目开始播放",
                                fontFamily = SansFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = current?.artist ?: "MULTI-SOURCE DECK",
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                color = Color(0xFFB0B5BF),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (current != null) {
                                "${formatMillis(playbackState.positionMs)} / ${formatMillis(playbackState.durationMs)}"
                            } else {
                                "00:00 / 00:00"
                            },
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            color = Color(0xFFD0D4DC)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color(0xFF282C34))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .background(FieldnoteColors.AccentLime)
                        )
                    }
                }
            }
        }

        // 紧贴黑屏下方的 3 颗紧凑型长方体机械按键（酸绿灯条，按下变橙 + 明显下压）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Mk1TransportKey(
                icon = Icons.Rounded.SkipPrevious,
                contentDescription = "上一首",
                onClick = onPrevious,
                modifier = Modifier.weight(1f)
            )
            Mk1TransportKey(
                icon = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = "播放/暂停",
                onClick = onTogglePlayPause,
                modifier = Modifier.weight(1f)
            )
            Mk1TransportKey(
                icon = Icons.Rounded.SkipNext,
                contentDescription = "下一首",
                onClick = onNext,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PlaylistGallery(
    playlists: List<PlaylistSummary>,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onImportPlaylistClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "音乐合集 · %02d".format(playlists.size),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontFamily = MonoFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 0.8.sp,
                color = FieldnoteColors.TextSecondary
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TactileKey(
                    onClick = onImportPlaylistClick,
                    cornerRadius = 7.dp,
                    modifier = Modifier.height(28.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        LedIndicator(color = FieldnoteColors.AccentLime, isActive = true, size = 5.dp)
                        Text(
                            text = "导入歌单",
                            fontFamily = SansFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = FieldnoteColors.TextPrimary
                        )
                    }
                }

                TactileKey(
                    onClick = onCreatePlaylistClick,
                    cornerRadius = 7.dp,
                    modifier = Modifier.height(28.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        LedIndicator(color = Mk1LedOrange, isActive = true, size = 5.dp)
                        Text(
                            text = "+ 新建",
                            fontFamily = SansFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = FieldnoteColors.TextPrimary
                        )
                    }
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(playlists, key = { it.id }) { pl ->
                TactileKey(
                    onClick = { onOpenPlaylist(pl) },
                    cornerRadius = 10.dp,
                    modifier = Modifier.width(142.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LedIndicator(
                                color = if (pl.isFavorites) Mk1LedOrange else FieldnoteColors.AccentLime,
                                isActive = true,
                                size = 6.dp
                            )
                            Text(
                                text = "${pl.trackCount} TRK",
                                fontFamily = MonoFont,
                                fontSize = 10.sp,
                                color = FieldnoteColors.TextTertiary
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = pl.name,
                            fontFamily = SansFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = FieldnoteColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = pl.subtitle,
                            fontFamily = MonoFont,
                            fontSize = 9.sp,
                            color = FieldnoteColors.TextTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResults(
    tracks: List<Track>,
    isSearching: Boolean,
    currentTrackId: String?,
    favoriteTrackIds: Set<String>,
    onTrackClick: (List<Track>, Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onAddToPlaylistClick: (Track) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 96.dp)
    ) {
        item {
            Text(
                text = when {
                    isSearching -> "正在检索…"
                    tracks.isEmpty() -> "未找到歌曲，请更换关键词或音源再试"
                    else -> "检索结果 · %02d".format(tracks.size)
                },
                color = FieldnoteColors.TextSecondary,
                fontFamily = MonoFont,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
        if (!isSearching) {
            itemsIndexed(tracks) { index, track ->
                if (index > 0) {
                    HorizontalDivider(color = FieldnoteColors.BorderHairline, thickness = 0.6.dp)
                }
                TrackRow(
                    index = index + 1,
                    track = track,
                    isActive = currentTrackId == track.id,
                    isFav = track.id in favoriteTrackIds,
                    onClick = { onTrackClick(tracks, index) },
                    onToggleFav = { onToggleFavorite(track) },
                    onAddToPlaylist = { onAddToPlaylistClick(track) }
                )
            }
        }
    }
}

/**
 * 紧贴黑屏的紧凑型机械控制键：
 * 平时亮酸橙绿灯条，按下时明显机械下沉 (3.5dp) 且灯条瞬间变暖橙色
 */
@Composable
private fun Mk1TransportKey(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val isDark = FieldnoteColors.IsDark

    val pressOffset by animateDpAsState(
        targetValue = if (isPressed) 3.5.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "transportKeyPress"
    )
    val ledColor by animateColorAsState(
        targetValue = if (isPressed) Mk1LedOrange else FieldnoteColors.AccentLime,
        animationSpec = tween(durationMillis = 80),
        label = "transportLedColor"
    )

    val keyBg = if (isDark) FieldnoteColors.SurfaceRaised else Mk1KeySurface
    val keyBorder = if (isDark) Color(0x30FFFFFF) else Mk1BorderHard
    val shadowColor = if (isDark) Color(0xFF07080A) else Color(0xFFB8C0CA)
    val shape = RoundedCornerShape(7.dp)

    Box(
        modifier = modifier
            .height(42.dp)
            .padding(bottom = 3.5.dp)
            .drawBehind {
                val shadowHeight = (3.5.dp - pressOffset).coerceAtLeast(0.dp)
                if (shadowHeight > 0.dp) {
                    drawRoundRect(
                        color = shadowColor,
                        topLeft = Offset(0f, shadowHeight.toPx()),
                        size = size,
                        cornerRadius = CornerRadius(7.dp.toPx())
                    )
                }
            }
            .offset(y = pressOffset)
            .clip(shape)
            .background(keyBg)
            .border(1.dp, keyBorder, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                if (FieldnoteColors.HapticEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = FieldnoteColors.TextPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.height(3.dp))
            // 酸绿 -> 暖橙机械灯条
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(ledColor)
            )
        }
    }
}

@Composable
internal fun TrackRow(
    index: Int,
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
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isActive) {
            LedIndicator(
                color = FieldnoteColors.AccentLime,
                isActive = true,
                size = 7.dp,
                modifier = Modifier.padding(end = 10.dp)
            )
        } else {
            Text(
                text = "%02d".format(index),
                fontFamily = MonoFont,
                fontSize = 10.sp,
                color = FieldnoteColors.TextTertiary,
                modifier = Modifier.width(22.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                fontFamily = SansFont,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                fontSize = 14.sp,
                color = FieldnoteColors.TextPrimary,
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
                    fontFamily = MonoFont,
                    fontSize = 9.sp,
                    color = FieldnoteColors.TextSecondary,
                    modifier = Modifier
                        .border(0.8.dp, FieldnoteColors.BorderHairline, RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
                Text(
                    text = track.artist,
                    fontFamily = SansFont,
                    fontSize = 11.sp,
                    color = FieldnoteColors.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.width(8.dp))
        Text(
            text = formatMillis(track.durationMs),
            fontFamily = MonoFont,
            fontSize = 10.sp,
            color = FieldnoteColors.TextTertiary
        )
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "收藏",
            tint = if (isFav) Mk1LedOrange else FieldnoteColors.TextTertiary,
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onToggleFav)
                .padding(5.dp)
        )
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "加入歌单",
            tint = FieldnoteColors.TextSecondary,
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onAddToPlaylist)
                .padding(4.dp)
        )
    }
}
