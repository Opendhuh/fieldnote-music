package com.fieldnote.music.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
    onSearchSubmit: (String) -> Unit,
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
    asciiImagePath: String? = null
) {
    var query by remember { mutableStateOf("迷星叫") }
    val isDark = FieldnoteColors.IsDark
    val recessedBg = if (isDark) Color(0xFF101215) else Color(0xFFDCE1E8)
    val recessedBorder = if (isDark) Color(0xFF282C34) else Color(0xFFC4CCD6)
    val asciiBitmap = rememberAsciiBitmap(asciiImagePath)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FieldnoteColors.CanvasBase)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 顶部 MK-I 机身铭牌 + 三端状态灯
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "FIELDNOTE // MK-I",
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.4.sp,
                        color = FieldnoteColors.TextTertiary
                    )
                    Text(
                        text = "曲库总览",
                        fontFamily = SansFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = FieldnoteColors.TextPrimary
                    )
                }
                HardwarePanel(
                    cornerRadius = 8.dp,
                    modifier = Modifier.clickable { onOpenAccounts() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SRC",
                            fontFamily = MonoFont,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = FieldnoteColors.TextTertiary
                        )
                        LedIndicator(isActive = authMap[SourceType.BILI] == true, size = 6.dp)
                        LedIndicator(isActive = authMap[SourceType.NCM] == true, size = 6.dp)
                        LedIndicator(isActive = authMap[SourceType.QQ] == true, size = 6.dp)
                    }
                }
            }
        }

        // 2. 拉高版嵌入式黑屏主控台（预留 ASCII 艺术画布） + 紧贴底部的 3 颗机械控制键
        item {
            val current = playbackState.currentTrack
            val progress = if (playbackState.durationMs > 0L) {
                (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
            } else 0f

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EmbeddedScreen(
                    cornerRadius = 12.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(172.dp)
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
                                    0.28f to Color.Transparent,
                                    0.62f to Color.Transparent,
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

        // 3. 扁平双联功能键（本地扫描 + 导入歌单）
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TactileKey(
                    onClick = onImportLocalClick,
                    cornerRadius = 9.dp,
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            LedIndicator(color = FieldnoteColors.AccentLime, isActive = true, size = 6.dp)
                            Text(
                                text = "本地扫描",
                                fontFamily = SansFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = FieldnoteColors.TextPrimary
                            )
                        }
                        Text(
                            text = "LOCAL",
                            fontFamily = MonoFont,
                            fontSize = 9.sp,
                            color = FieldnoteColors.TextTertiary
                        )
                    }
                }

                TactileKey(
                    onClick = onImportPlaylistClick,
                    cornerRadius = 9.dp,
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            LedIndicator(color = FieldnoteColors.AccentLime, isActive = true, size = 6.dp)
                            Text(
                                text = "导入歌单",
                                fontFamily = SansFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = FieldnoteColors.TextPrimary
                            )
                        }
                        Text(
                            text = "IMPORT",
                            fontFamily = MonoFont,
                            fontSize = 9.sp,
                            color = FieldnoteColors.TextTertiary
                        )
                    }
                }
            }
        }

        // 4. 音乐合集区（标题 + 右侧「+ 新建」小键帽 + 横向合集卡槽）
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "音乐合集 · %02d".format(playlists.size),
                        fontFamily = MonoFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                        color = FieldnoteColors.TextSecondary
                    )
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

        // 5. 音源过滤档位条
        item {
            val filters = listOf(
                null to "全部",
                SourceType.BILI to "B站",
                SourceType.NCM to "网易云",
                SourceType.QQ to "QQ",
                SourceType.LOCAL to "本地"
            )
            val barShape = RoundedCornerShape(10.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(barShape)
                    .background(recessedBg)
                    .border(1.dp, recessedBorder, barShape)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                filters.forEach { (type, label) ->
                    val active = selectedFilter == type
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(32.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (active) Mk1ScreenBlack else Color.Transparent)
                            .clickable { onFilterChange(type) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontFamily = SansFont,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp,
                            color = if (active) FieldnoteColors.AccentLime else FieldnoteColors.TextSecondary
                        )
                    }
                }
            }
        }

        // 6. 检索结果面板（顶行嵌入紧凑型搜索框）
        item {
            val filtered = tracks.filter { selectedFilter == null || it.source == selectedFilter }
            HardwarePanel(
                cornerRadius = 10.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "检索结果",
                                fontFamily = SansFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = FieldnoteColors.TextPrimary
                            )
                            Text(
                                text = "%02d".format(filtered.size),
                                fontFamily = MonoFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = FieldnoteColors.TextTertiary
                            )
                        }

                        // 紧凑型内陷搜索框（支持任意长度输入）
                        val searchShape = RoundedCornerShape(8.dp)
                        Row(
                            modifier = Modifier
                                .width(196.dp)
                                .height(34.dp)
                                .clip(searchShape)
                                .background(recessedBg)
                                .border(1.dp, recessedBorder, searchShape)
                                .padding(start = 10.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    fontFamily = SansFont,
                                    fontSize = 12.sp,
                                    color = FieldnoteColors.TextPrimary
                                ),
                                cursorBrush = SolidColor(FieldnoteColors.AccentLime),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onSearchSubmit(query) }),
                                modifier = Modifier.weight(1f),
                                decorationBox = { inner ->
                                    if (query.isEmpty()) {
                                        Text(
                                            text = "搜歌名...",
                                            fontFamily = SansFont,
                                            fontSize = 12.sp,
                                            color = FieldnoteColors.TextTertiary
                                        )
                                    }
                                    inner()
                                }
                            )
                            Spacer(Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Mk1ScreenBlack)
                                    .clickable { onSearchSubmit(query) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "搜索",
                                    tint = if (isSearching) Mk1LedOrange else FieldnoteColors.AccentLime,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    if (filtered.isEmpty()) {
                        Text(
                            text = if (isSearching) "正在聚合检索全端与本地曲库..." else "在右上角输入歌名搜索，支持三端在线与本地曲库聚合播放",
                            fontFamily = SansFont,
                            fontSize = 12.sp,
                            color = FieldnoteColors.TextTertiary,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    } else {
                        filtered.forEachIndexed { idx, track ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = FieldnoteColors.BorderHairline,
                                    thickness = 0.6.dp
                                )
                            }
                            val isPlayingThis = playbackState.currentTrack?.id == track.id
                            TrackRow(
                                index = idx + 1,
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
private fun TrackRow(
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